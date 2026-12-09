"""Validate the Module C Avro payload contracts, envelope metadata and topic ACLs.

The check is deliberately dependency-free: it runs with the Python interpreter that
the shared CI already has. It is a pre-registration gate, not a replacement for the
Module A Schema Registry, which remains the authority for BACKWARD_TRANSITIVE.
"""

from __future__ import annotations

import json
import re
import sys
from collections import defaultdict
from pathlib import Path
from typing import Any

ROOT = Path(__file__).resolve().parents[2]
SCHEMA_ROOT = ROOT / "libs" / "contracts" / "avro" / "module-c"
EVENTS_ROOT = ROOT / "libs" / "contracts" / "events"
OPENAPI_ROOT = ROOT / "libs" / "contracts" / "openapi"
CATALOG_PATH = EVENTS_ROOT / "module-c-topics.json"
SERVICE_MATRIX_PATH = EVENTS_ROOT / "module-c-service-topics.json"

SERVICE_CODES = {"aul", "cnt", "asg", "cue", "grd", "att", "atc", "anl", "rpt", "rsk"}
TOPIC_PATTERN = re.compile(
    r"^mp\.(?P<producer>aul|cnt|asg|cue|grd|att|atc|anl|rpt|rsk)"
    r"\.(?P<aggregate>[a-z][a-z0-9]*)\.v(?P<version>[1-9][0-9]*)$"
)
SCHEMA_FILE_PATTERN = re.compile(
    r"^(?P<topic>mp\.[a-z]+\.[a-z0-9]+\.v(?P<version>[1-9][0-9]*))\.avsc$"
)
NAMESPACE_PATTERN = re.compile(
    r"^ec\.mentora\.modulec\.(?P<service>aul|cnt|asg|cue|grd|att|atc|anl|rpt|rsk)"
    r"\.v(?P<version>[1-9][0-9]*)$"
)

PRIMITIVES = {"null", "boolean", "int", "long", "float", "double", "bytes", "string"}
LOGICAL_TYPES = {
    "uuid",
    "date",
    "time-millis",
    "time-micros",
    "timestamp-millis",
    "timestamp-micros",
    "decimal",
    "duration",
}
PROMOTIONS = {
    "int": {"long", "float", "double"},
    "long": {"float", "double"},
    "float": {"double"},
    "string": {"bytes"},
    "bytes": {"string"},
}
ENVELOPE_FIELDS = {
    "id",
    "type",
    "source",
    "time",
    "specversion",
    "datacontenttype",
    "dataschema",
    "tenantid",
    "subject",
    "aggregateversion",
    "correlationid",
    "causationid",
    "traceparent",
    "actor",
    "data",
}
REQUIRED_ENVELOPE_ATTRIBUTES = {
    "id",
    "type",
    "source",
    "time",
    "specversion",
    "datacontenttype",
    "dataschema",
    "tenantid",
    "subject",
    "correlationid",
    "causationid",
    "traceparent",
}
CONDITIONAL_ENVELOPE_ATTRIBUTES = {"aggregateversion", "actor"}
DATA_CLASSIFICATIONS = {"identifiers", "references", "academic", "aggregated"}
SCHEMA_STATUSES = {"registered", "pending-owner-schema"}
PUBLIC_FACADES = {"classroom-service"}
INTERNAL_FRAGMENTS = {"attendance-service"}


class ContractError(ValueError):
    """A Module C contract violates the shared conventions."""


def require(condition: bool, message: str) -> None:
    if not condition:
        raise ContractError(message)


def load_json(path: Path) -> Any:
    try:
        return json.loads(path.read_text(encoding="utf-8"))
    except (OSError, json.JSONDecodeError) as error:
        raise ContractError(f"Cannot read {path}: {error}") from error


def parse_topic(topic: str) -> re.Match[str]:
    match = TOPIC_PATTERN.fullmatch(topic) if isinstance(topic, str) else None
    if match is None:
        raise ContractError(
            f"invalid topic name {topic!r}; expected mp.<svc>.<aggregate>.v<N>"
        )
    return match


def validate_envelope(envelope: Any) -> None:
    require(isinstance(envelope, dict), "catalogue.envelope must be an object")
    require(
        envelope.get("standard") == "CloudEvents 1.0",
        "catalogue.envelope.standard must be CloudEvents 1.0",
    )
    require(
        envelope.get("contentType") == "application/avro",
        "catalogue.envelope.contentType must be application/avro",
    )
    require(
        envelope.get("transport") == "Kafka headers and envelope",
        "catalogue.envelope.transport must keep the attributes in headers and envelope",
    )
    require(
        envelope.get("schemaSubjectSuffix") == "-value",
        "catalogue.envelope.schemaSubjectSuffix must be -value",
    )
    require(
        set(envelope.get("requiredAttributes", [])) == REQUIRED_ENVELOPE_ATTRIBUTES,
        "catalogue.envelope.requiredAttributes is missing or adds CloudEvents attributes",
    )
    require(
        set(envelope.get("conditionalAttributes", []))
        == CONDITIONAL_ENVELOPE_ATTRIBUTES,
        "catalogue.envelope.conditionalAttributes is missing or adds attributes",
    )


def collect_names(
    node: Any,
    default_namespace: str,
    names: set[str],
    definitions: dict[str, dict[str, Any]],
) -> None:
    if isinstance(node, list):
        for branch in node:
            collect_names(branch, default_namespace, names, definitions)
        return
    if not isinstance(node, dict):
        return

    kind = node.get("type")
    if isinstance(kind, (list, dict)):
        collect_names(kind, default_namespace, names, definitions)
        return
    if kind == "record":
        namespace = node.get("namespace", default_namespace)
        require(namespace, "nested Avro record is missing its namespace")
        require(node.get("name"), "Avro record is missing its name")
        full_name = f"{namespace}.{node['name']}"
        names.add(full_name)
        definitions[full_name] = node
        for field in node.get("fields", []):
            collect_names(field.get("type"), namespace, names, definitions)
        return
    if kind in {"enum", "fixed"}:
        namespace = node.get("namespace", default_namespace)
        require(namespace, f"Avro {kind} is missing its namespace")
        require(node.get("name"), f"Avro {kind} is missing its name")
        full_name = f"{namespace}.{node['name']}"
        names.add(full_name)
        definitions[full_name] = node
        return
    if kind == "array":
        collect_names(node.get("items"), default_namespace, names, definitions)
        return
    if kind == "map":
        collect_names(node.get("values"), default_namespace, names, definitions)


def validate_field(
    field: Any, names: set[str], location: str, definitions: dict[str, dict[str, Any]]
) -> None:
    require(isinstance(field, dict), f"{location} must be an object")
    name = field.get("name")
    require(isinstance(name, str) and name, f"{location}.name must be a non-empty string")
    require("type" in field, f"{location}.type is required")
    validate_type(field["type"], names, f"{location}.type", definitions)


def validate_type(
    node: Any, names: set[str], location: str, definitions: dict[str, dict[str, Any]]
) -> None:
    if isinstance(node, str):
        if node in PRIMITIVES:
            return
        require(
            node in names,
            f"{location} references the unknown Avro type {node!r}",
        )
        return

    if isinstance(node, list):
        require(node, f"{location} cannot be an empty union")
        for index, branch in enumerate(node):
            require(
                not isinstance(branch, list),
                f"{location}[{index}] is a nested union, which Avro does not allow",
            )
            validate_type(branch, names, f"{location}[{index}]", definitions)
        return

    require(isinstance(node, dict), f"{location} must be a string, object or union")
    kind = node.get("type")
    if isinstance(kind, (list, dict)):
        validate_type(kind, names, f"{location}.type", definitions)
        return
    if kind in PRIMITIVES:
        logical_type = node.get("logicalType")
        if logical_type is not None:
            require(
                logical_type in LOGICAL_TYPES,
                f"{location}.logicalType {logical_type!r} is not a known Avro logical type",
            )
        return
    if kind == "record":
        require(node.get("name"), f"{location} record is missing its name")
        for index, field in enumerate(node.get("fields", [])):
            validate_field(field, names, f"{location}.fields[{index}]", definitions)
        return
    if kind == "enum":
        symbols = node.get("symbols")
        require(
            isinstance(symbols, list) and symbols,
            f"{location} enum must declare its symbols",
        )
        require(len(symbols) == len(set(symbols)), f"{location} enum has duplicate symbols")
        if "default" in node:
            require(
                node["default"] in symbols,
                f"{location} enum default must be one of its symbols",
            )
        return
    if kind == "array":
        validate_type(node.get("items"), names, f"{location}.items", definitions)
        return
    if kind == "map":
        validate_type(node.get("values"), names, f"{location}.values", definitions)
        return
    if kind == "fixed":
        size = node.get("size")
        require(
            isinstance(size, int) and not isinstance(size, bool) and size > 0,
            f"{location}.size must be a positive integer",
        )
        return
    raise ContractError(f"{location} declares the unknown Avro type {kind!r}")


def validate_record(
    record: Any,
    topic: str,
    entry: dict[str, Any],
    file_version: int,
    names: set[str],
    full_names: set[str],
    definitions: dict[str, dict[str, Any]],
) -> str:
    require(isinstance(record, dict), f"{topic}: each union branch must be an object")
    require(record.get("type") == "record", f"{topic}: each union branch must be a record")
    namespace = record.get("namespace")
    require(
        isinstance(namespace, str) and namespace,
        f"{topic}: every event record needs an explicit namespace",
    )
    match = NAMESPACE_PATTERN.fullmatch(namespace)
    require(match is not None, f"{topic}: invalid event namespace {namespace!r}")
    require(
        match.group("service") == entry["producer"],
        f"{topic}: namespace service must match the catalogue producer",
    )
    require(
        int(match.group("version")) == file_version,
        f"{topic}: namespace version must match the file major version",
    )
    require(record.get("name"), f"{topic}: every event record needs a name")

    full_name = f"{namespace}.{record['name']}"
    require(full_name not in full_names, f"duplicate Avro record name: {full_name}")
    full_names.add(full_name)

    fields = record.get("fields")
    require(isinstance(fields, list) and fields, f"{full_name} must declare fields")
    field_names: list[str] = []
    has_timestamp = False
    for index, field in enumerate(fields):
        validate_field(field, names, f"{full_name}.fields[{index}]", definitions)
        name = field["name"]
        require(name not in field_names, f"{full_name} has duplicate field {name!r}")
        field_names.append(name)
        require(
            name.casefold() not in ENVELOPE_FIELDS,
            f"{full_name} redeclares the CloudEvents attribute {name!r}; "
            "envelope attributes belong to the shared Module A envelope",
        )
        field_type = field["type"]
        if (
            isinstance(field_type, dict)
            and field_type.get("logicalType") == "timestamp-millis"
        ):
            has_timestamp = True

    require(has_timestamp, f"{full_name} must carry a UTC timestamp-millis field")
    require(
        entry["partitionKey"] in field_names,
        f"{full_name} does not contain the catalogue partition key "
        f"{entry['partitionKey']!r}",
    )
    return record["name"]


def schema_versions() -> dict[str, list[tuple[int, Path, Any]]]:
    versions: dict[str, list[tuple[int, Path, Any]]] = defaultdict(list)
    for path in sorted(SCHEMA_ROOT.glob("*/*.avsc")):
        match = SCHEMA_FILE_PATTERN.fullmatch(path.name)
        require(match is not None, f"{path}: invalid Avro schema file name")
        versions[match.group("topic")].append(
            (int(match.group("version")), path, load_json(path))
        )
    for topic_versions in versions.values():
        topic_versions.sort(key=lambda item: item[0])
        numbers = [item[0] for item in topic_versions]
        require(
            numbers == list(range(1, len(numbers) + 1)),
            f"{topic_versions[0][1]}: versions must be contiguous from v1",
        )
    return versions


def validate_catalog(
    catalog: Any, versions: dict[str, list[tuple[int, Path, Any]]]
) -> tuple[dict[str, dict[str, Any]], set[str]]:
    require(isinstance(catalog, dict), "catalogue root must be an object")
    require(
        "DOC-ARQ-05" in str(catalog.get("sourceDocument", "")),
        "catalogue.sourceDocument must cite DOC-ARQ-05",
    )
    validate_envelope(catalog.get("envelope"))

    topics = catalog.get("topics")
    require(isinstance(topics, list) and topics, "catalogue.topics must be non-empty")

    entries: dict[str, dict[str, Any]] = {}
    registered: set[str] = set()
    for index, entry in enumerate(topics):
        location = f"topics[{index}]"
        require(isinstance(entry, dict), f"{location} must be an object")
        topic = entry.get("topic")
        match = parse_topic(topic)
        require(topic not in entries, f"duplicate topic name: {topic}")
        entries[topic] = entry

        require(
            entry.get("producer") == match.group("producer"),
            f"{location}.producer does not match the topic producer",
        )
        require(
            entry.get("aggregate") == match.group("aggregate"),
            f"{location}.aggregate does not match the topic aggregate",
        )
        partition_key = entry.get("partitionKey")
        require(
            isinstance(partition_key, str) and partition_key,
            f"{location}.partitionKey must be a non-empty string",
        )
        require(
            partition_key.casefold() != "tenantid",
            f"{location}.partitionKey cannot be tenantId; use the aggregate identifier",
        )
        for field in ("partitions", "retentionDays"):
            value = entry.get(field)
            require(
                isinstance(value, int) and not isinstance(value, bool) and value > 0,
                f"{location}.{field} must be a positive integer",
            )

        event_types = entry.get("eventTypes")
        require(
            isinstance(event_types, list) and event_types,
            f"{location}.eventTypes must be a non-empty list",
        )
        require(
            all(isinstance(name, str) and name for name in event_types),
            f"{location}.eventTypes must contain event names",
        )
        require(
            len(event_types) == len(set(event_types)),
            f"{location}.eventTypes contains duplicates",
        )
        require(
            entry.get("compatibility") == "BACKWARD_TRANSITIVE",
            f"{location}.compatibility must be BACKWARD_TRANSITIVE",
        )
        require(
            entry.get("dataClassification") in DATA_CLASSIFICATIONS,
            f"{location}.dataClassification is not a known classification",
        )
        sensitive = entry.get("sensitiveFields")
        require(
            isinstance(sensitive, list)
            and all(isinstance(field, str) and field for field in sensitive),
            f"{location}.sensitiveFields must be a list of field names",
        )
        require(
            len(sensitive) == len(set(sensitive)),
            f"{location}.sensitiveFields contains duplicates",
        )

        status = entry.get("schemaStatus")
        require(status in SCHEMA_STATUSES, f"{location}.schemaStatus is invalid")
        schema = entry.get("schema")
        if status == "pending-owner-schema":
            require(
                schema is None,
                f"{location}.schema must be null while no producer contract exists",
            )
            require(
                topic not in versions,
                f"{topic}: a placeholder schema exists; do not register a schema "
                "before the owning producer defines its payload",
            )
        else:
            registered.add(topic)
            require(
                isinstance(schema, str) and schema,
                f"{location}.schema must point to the registered Avro file",
            )
            schema_path = (ROOT / schema).resolve()
            require(
                schema_path.exists(),
                f"{location}.schema does not exist: {schema}",
            )
            require(
                schema_path.parent == (SCHEMA_ROOT / entry["producer"]).resolve(),
                f"{location}.schema must live under the producer directory",
            )
            require(topic in versions, f"{layer(topic)}: no Avro file was found")
            latest = versions[topic][-1][1].resolve()
            require(
                schema_path == latest,
                f"{location}.schema must point to the latest schema version {latest.name}",
            )

    unexpected = set(versions).difference(entries)
    require(not unexpected, f"schemas without a catalogue topic: {sorted(unexpected)}")
    return entries, registered


def layer(topic: str) -> str:
    return topic


def validate_schemas(
    entries: dict[str, dict[str, Any]],
    versions: dict[str, list[tuple[int, Path, Any]]],
) -> tuple[int, int]:
    record_count = 0
    full_names: set[str] = set()
    for topic, topic_versions in versions.items():
        entry = entries[topic]
        require(
            entry["schemaStatus"] == "registered",
            f"{topic}: schema exists for a topic without an approved producer",
        )
        latest_version = topic_versions[-1][0]
        for file_version, path, schema in topic_versions:
            require(
                isinstance(schema, list) and schema,
                f"{path}: the Avro schema must be a non-empty top-level union",
            )
            names: set[str] = set()
            definitions: dict[str, dict[str, Any]] = {}
            for branch in schema:
                collect_names(branch, "", names, definitions)
            record_names = [
                validate_record(
                    branch,
                    topic,
                    entry,
                    file_version,
                    names,
                    full_names,
                    definitions,
                )
                for branch in schema
            ]
            if file_version == latest_version:
                require(
                    set(record_names) == set(entry["eventTypes"]),
                    f"{topic}: the latest Avro records {sorted(record_names)} do not "
                    f"match eventTypes {sorted(entry['eventTypes'])}",
                )
            record_count += len(record_names)

        for previous_version, previous_path, previous_schema in topic_versions:
            for current_version, current_path, current_schema in topic_versions:
                if current_version <= previous_version:
                    continue
                assert_backward_compatible(
                    topic,
                    previous_version,
                    previous_schema,
                    current_version,
                    current_schema,
                    previous_path,
                    current_path,
                )
    return len(versions), record_count


def assert_backward_compatible(
    topic: str,
    previous_version: int,
    previous_schema: Any,
    current_version: int,
    current_schema: Any,
    previous_path: Path,
    current_path: Path,
) -> None:
    writer_records = records_by_name(previous_schema)
    reader_records = records_by_name(current_schema)
    writer_defs = definitions(previous_schema)
    reader_defs = definitions(current_schema)

    for full_name, writer_record in writer_records.items():
        require(
            full_name in reader_records,
            f"{topic}: v{current_version} removes the event record {full_name} "
            f"published by v{previous_version}; BACKWARD_TRANSITIVE would break readers",
        )
        _record_compatible(
            writer_record,
            reader_records[full_name],
            writer_defs,
            reader_defs,
            f"{topic} v{previous_version}->v{current_version} {full_name}",
        )


def records_by_name(schema: Any) -> dict[str, dict[str, Any]]:
    records: dict[str, dict[str, Any]] = {}
    for branch in schema:
        if isinstance(branch, dict) and branch.get("type") == "record":
            namespace = branch.get("namespace", "")
            records[f"{namespace}.{branch.get('name')}"] = branch
    return records


def definitions(schema: Any) -> dict[str, dict[str, Any]]:
    found: dict[str, dict[str, Any]] = {}
    names: set[str] = set()
    for branch in schema:
        collect_names(branch, "", names, found)
    return found


def resolve(node: Any, defs: dict[str, dict[str, Any]]) -> Any:
    if isinstance(node, str) and node in defs:
        return defs[node]
    return node


def _base_type(node: Any) -> Any:
    if isinstance(node, dict):
        return node.get("type")
    return node


def _record_compatible(
    writer: dict[str, Any],
    reader: dict[str, Any],
    writer_defs: dict[str, dict[str, Any]],
    reader_defs: dict[str, dict[str, Any]],
    location: str,
) -> None:
    writer_fields = {field["name"]: field for field in writer.get("fields", [])}
    reader_fields = {field["name"]: field for field in reader.get("fields", [])}

    for name, field in reader_fields.items():
        if name not in writer_fields:
            require(
                "default" in field,
                f"{location}: the new required field {name!r} needs a default",
            )

    for name, writer_field in writer_fields.items():
        reader_field = reader_fields.get(name)
        if reader_field is None:
            continue
        _type_compatible(
            writer_field["type"],
            reader_field["type"],
            writer_defs,
            reader_defs,
            f"{location}.{name}",
        )


def _type_compatible(
    writer: Any,
    reader: Any,
    writer_defs: dict[str, dict[str, Any]],
    reader_defs: dict[str, dict[str, Any]],
    location: str,
) -> None:
    writer = resolve(writer, writer_defs)
    reader = resolve(reader, reader_defs)

    if isinstance(writer, list):
        for index, branch in enumerate(writer):
            _type_compatible(branch, reader, writer_defs, reader_defs, f"{location}[{index}]")
        return
    if isinstance(reader, list):
        for index, branch in enumerate(reader):
            try:
                _type_compatible(writer, branch, writer_defs, reader_defs, location)
                return
            except ContractError:
                if index == len(reader) - 1:
                    raise
        return

    writer_kind = _base_type(writer)
    reader_kind = _base_type(reader)
    if writer_kind == reader_kind:
        if isinstance(writer, dict) and isinstance(reader, dict):
            if writer_kind == "record":
                _record_compatible(writer, reader, writer_defs, reader_defs, location)
            elif writer_kind == "enum":
                missing = set(writer.get("symbols", [])) - set(reader.get("symbols", []))
                require(
                    not missing or "default" in reader,
                    f"{location}: the enum no longer accepts {sorted(missing)}",
                )
            elif writer_kind == "array":
                _type_compatible(
                    writer.get("items"),
                    reader.get("items"),
                    writer_defs,
                    reader_defs,
                    f"{location}.items",
                )
            elif writer_kind == "map":
                _type_compatible(
                    writer.get("values"),
                    reader.get("values"),
                    writer_defs,
                    reader_defs,
                    f"{location}.values",
                )
            elif writer_kind == "fixed":
                require(
                    writer.get("size") == reader.get("size"),
                    f"{location}: the fixed size changed",
                )
        return

    if isinstance(writer_kind, str) and isinstance(reader_kind, str):
        if writer_kind in PROMOTIONS and reader_kind in PROMOTIONS[writer_kind]:
            return
    raise ContractError(
        f"{location}: the type {writer_kind!r} is not readable as {reader_kind!r}"
    )


def validate_service_matrix(matrix: Any, entries: dict[str, dict[str, Any]]) -> None:
    require(isinstance(matrix, dict), "service matrix root must be an object")
    services = matrix.get("services")
    require(isinstance(services, dict), "service matrix must define services")
    require(
        set(services) == SERVICE_CODES,
        f"service matrix must cover exactly the ten Module C services: "
        f"{sorted(set(services).symmetric_difference(SERVICE_CODES))}",
    )

    producers: dict[str, str] = {}
    consumers: dict[str, set[str]] = defaultdict(set)
    for code, service in services.items():
        require(isinstance(service, dict), f"services.{code} must be an object")
        require(service.get("name"), f"services.{code}.name is required")
        produces = service.get("produces")
        consumes = service.get("consumes")
        require(
            isinstance(produces, list) and produces,
            f"services.{code}.produces must be a non-empty list",
        )
        require(
            isinstance(consumes, list),
            f"services.{code}.consumes must be a list",
        )
        require(
            len(produces) == len(set(produces)),
            f"services.{code}.produces contains duplicates",
        )
        require(
            len(consumes) == len(set(consumes)),
            f"services.{code}.consumes contains duplicates",
        )
        for topic in produces:
            require(
                topic in entries,
                f"services.{code} produces {topic}, which is not in the catalogue",
            )
            require(
                entries[topic]["producer"] == code,
                f"services.{code} cannot produce {topic}: owned by "
                f"{entries[topic]['producer']}",
            )
            require(
                topic not in producers,
                f"{topic} has more than one producer: "
                f"{producers.get(topic)} and {code}",
            )
            producers[topic] = code
        for topic in consumes:
            if topic in entries:
                consumers[topic].add(code)
            else:
                require(
                    any(
                        topic.startswith(prefix)
                        for prefix in matrix.get("allowedExternalPrefixes", [])
                    ),
                    f"services.{code} consumes the unknown topic {topic}",
                )

    missing = set(entries).difference(producers)
    require(not missing, f"catalogue topics without a producer: {sorted(missing)}")

    restricted = matrix.get("restrictedReads", {})
    require(isinstance(restricted, dict), "restrictedReads must be an object")
    for topic, allowed in restricted.items():
        require(topic in entries, f"restrictedReads names the unknown topic {topic}")
        require(
            isinstance(allowed, list),
            f"restrictedReads.{topic} must be a list of service codes",
        )
        unexpected = consumers[topic].difference(allowed)
        require(
            not unexpected,
            f"{topic} has restricted read access; remove {sorted(unexpected)} "
            f"or add them to an approved ACL",
        )

    lake = matrix.get("lakeIngestion", {})
    require(isinstance(lake, dict), "lakeIngestion must be an object")
    for code, topics in lake.items():
        require(code in services, f"lakeIngestion names the unknown service {code}")
        for topic in topics:
            require(topic in entries, f"lakeIngestion names the unknown topic {topic}")
            require(
                topic not in services[code]["consumes"],
                f"services.{code} cannot consume {topic} directly and through the lake",
            )


def validate_openapi() -> None:
    for name in PUBLIC_FACADES | INTERNAL_FRAGMENTS:
        path = OPENAPI_ROOT / f"{name}.yaml"
        require(path.exists(), f"{path}: the {name} OpenAPI fragment is missing")
        header = path.read_text(encoding="utf-8")[:120]
        require(
            re.search(r"^openapi:\s*3\.1\.", header, re.MULTILINE) is not None,
            f"{path}: OpenAPI 3.1 is required",
        )

    for service_name in (
        "content-service",
        "assignment-service",
        "quiz-service",
        "grading-service",
        "attendance-compliance-service",
        "analytics-service",
        "reporting-service",
        "risk-service",
    ):
        require(
            not (OPENAPI_ROOT / f"{service_name}.yaml").exists(),
            f"{service_name} must not own a public OpenAPI facade; publish it through AUL",
        )


def acl_summary(
    entries: dict[str, dict[str, Any]],
    matrix: dict[str, Any],
) -> list[str]:
    reads: dict[str, set[str]] = defaultdict(set)
    for code, service in matrix["services"].items():
        for topic in service["consumes"]:
            if topic in entries:
                reads[topic].add(code)
    lines = []
    for topic in sorted(entries):
        producer = entries[topic]["producer"]
        consumers = ", ".join(sorted(reads[topic])) or "lake/no direct consumer"
        lines.append(f"  {topic}: write={producer} read={consumers}")
    return lines


def main() -> int:
    try:
        catalog = load_json(CATALOG_PATH)
        matrix = load_json(SERVICE_MATRIX_PATH)
        versions = schema_versions()
        entries, registered = validate_catalog(catalog, versions)
        schema_count, record_count = validate_schemas(entries, versions)
        validate_service_matrix(matrix, entries)
        validate_openapi()
    except ContractError as error:
        print(f"Module C contract validation failed: {error}", file=sys.stderr)
        return 1

    pending = len(entries) - len(registered)
    print(
        f"Validated {len(entries)} Module C topics: "
        f"{schema_count} registered Avro schemas, {record_count} event records, "
        f"{pending} topics pending an owner schema."
    )
    print("ACL derived from the service matrix:")
    for line in acl_summary(entries, matrix):
        print(line)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
