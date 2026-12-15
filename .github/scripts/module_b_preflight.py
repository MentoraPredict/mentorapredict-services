"""Validate the non-secret inputs and external authority for a future Module B deployment.

This module does not connect to AWS, deploy resources or prove network reachability. The caller
must fetch the authority from Secrets Manager without logging it, then validate actual IAM, images,
database TLS and infrastructure before applying anything.
"""

import base64
import ipaddress
import re
import uuid
from urllib.parse import urlsplit


class PreflightError(ValueError):
    pass


SECRET = re.compile(r"arn:aws(?:-[a-z]+)*:secretsmanager:[a-z0-9-]+:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+")
ROLE = re.compile(r"arn:aws(?:-[a-z]+)*:iam::[0-9]{12}:role/[A-Za-z0-9_+=,.@/-]+")
DIGEST = re.compile(r"sha256:[a-f0-9]{64}")
DNS = re.compile(r"(?=.{1,253}$)(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\.)+[a-z0-9-]{2,63}")


def https(value):
    if not isinstance(value, str):
        return False
    try:
        url = urlsplit(value)
        return url.scheme == "https" and bool(url.hostname) and not url.username and not url.password and not url.fragment
    except (ValueError, TypeError):
        return False


def validate_config(config, lab_account=None):
    """Validate non-secret infrastructure inputs before provisioning."""
    if not isinstance(config, dict):
        raise PreflightError("Module B configuration must be an object")
    secrets = config.get("service_secret_arns")
    if not isinstance(secrets, dict) or set(secrets) != {"PEO", "ACA"}:
        raise PreflightError("Module B requires separate PEO and ACA database secrets")
    try:
        arns = [secrets[code][kind] for code in ("PEO", "ACA") for kind in ("runtime", "migration")]
        arns += [config["master_secret_arn"], config["crypto_secret_arn"]]
        roles = [config["task_role_arns"][code] for code in ("PEO", "ACA")]
        execution = [config["execution_role_arns"][code] for code in ("PEO", "ACA")]
        images = [config["image_digests"][code] for code in ("PEO", "ACA")]
    except (KeyError, TypeError):
        raise PreflightError("Incomplete Module B configuration") from None
    if not all(isinstance(arn, str) and SECRET.fullmatch(arn) for arn in arns) or len(set(arns)) != 6:
        raise PreflightError("Module B requires six distinct full secret ARNs")
    if not all(isinstance(role, str) and ROLE.fullmatch(role) for role in roles + execution):
        raise PreflightError("Invalid ECS role ARN")
    if lab_account is not None and (not re.fullmatch(r"[0-9]{12}", lab_account) or
                                    set(roles + execution) != {f"arn:aws:iam::{lab_account}:role/LabRole"}):
        raise PreflightError("Lab QA requires the account's LabRole for all ECS roles")
    if lab_account is None and len(set(roles + execution)) != 4:
        raise PreflightError("Module B requires distinct task and execution roles")
    if not all(isinstance(digest, str) and DIGEST.fullmatch(digest) for digest in images):
        raise PreflightError("Module B images require SHA-256 digests")
    host = config.get("database_host", "")
    if not isinstance(host, str) or not DNS.fullmatch(host):
        raise PreflightError("Database writer must be a DNS name for TLS verification")
    try:
        ipaddress.ip_address(host)
    except ValueError:
        pass
    else:
        raise PreflightError("Database writer must be a DNS name for TLS verification")
    if not all(https(config.get(name)) for name in ("oidc_issuer_uri", "oidc_jwk_set_uri")):
        raise PreflightError("PEO issuer and JWKS must use HTTPS")
    if not isinstance(config.get("oidc_audience"), str) or not config["oidc_audience"].strip():
        raise PreflightError("PEO audience is required")
    try:
        cidr = ipaddress.ip_network(config["https_egress_cidr"], strict=True)
    except (ValueError, KeyError, TypeError):
        raise PreflightError("Invalid HTTPS egress CIDR") from None
    if cidr.version != 4 or cidr.prefixlen == 0:
        raise PreflightError("HTTPS egress must use an explicitly scoped IPv4 CIDR")


def validate_authority(authority):
    """Validate the live authority immediately before permitting application writes."""
    if not isinstance(authority, dict):
        raise PreflightError("Module B authority must be an object")
    if authority.get("write_enabled") is not True:
        raise PreflightError("PEO encryption authority is not enabled for writing")
    name, version, limit = authority.get("active_id"), authority.get("active_version"), authority.get("max_encryptions")
    if not isinstance(name, str) or not re.fullmatch(r"[A-Za-z0-9_-]{1,64}", name):
        raise PreflightError("Invalid active key reference")
    if type(version) is not int or not 1 <= version <= 2_147_483_647 or type(limit) is not int or not 1 <= limit <= 1_000_000:
        raise PreflightError("Invalid key version or usage limit")
    try:
        uuid.UUID(authority["epoch"])
        key = base64.b64decode(authority["keys"][f"{name}:{version}"], validate=True)
        if len(key) != 32:
            raise ValueError()
    except (KeyError, TypeError, ValueError):
        raise PreflightError("Invalid encryption authority") from None


def validate(config, authority, lab_account=None):
    """Validate both inputs without exposing secret material."""
    validate_config(config, lab_account=lab_account)
    validate_authority(authority)
