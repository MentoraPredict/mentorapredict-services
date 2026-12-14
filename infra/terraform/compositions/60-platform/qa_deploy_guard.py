"""Validate QA deployment inputs and Terraform plans without logging values."""

import argparse
import json
import re
import sys
from pathlib import Path


SERVICE = re.compile(r"^[a-z][a-z0-9-]{0,30}$")
IMAGE = re.compile(
    r"^(?P<account>[0-9]{12})\.dkr\.ecr\.(?P<region>[a-z0-9-]+)\.amazonaws\.com/"
    r"(?P<repository>[a-z0-9]+(?:[._/-][a-z0-9]+)*)@sha256:(?P<digest>[a-f0-9]{64})$"
)

# What a deployment of an image must leave as it is.
SERVICE_SETTINGS = (
    "network_configuration", "desired_count", "load_balancer", "deployment_controller",
    "deployment_circuit_breaker", "deployment_minimum_healthy_percent",
    "deployment_maximum_percent", "capacity_provider_strategy", "launch_type",
    "platform_version", "health_check_grace_period_seconds", "enable_execute_command",
    "enable_ecs_managed_tags", "propagate_tags", "service_registries", "tags", "tags_all",
    "scheduling_strategy", "service_connect_configuration", "volume_configuration",
    "placement_constraints", "ordered_placement_strategy", "alarms",
)
TASK_SETTINGS = (
    "family", "cpu", "memory", "network_mode", "execution_role_arn", "task_role_arn",
    "requires_compatibilities", "runtime_platform", "ephemeral_storage", "volume",
    "placement_constraints", "pid_mode", "ipc_mode", "proxy_configuration",
    "inference_accelerator", "enable_fault_injection", "track_latest", "skip_destroy",
    "tags", "tags_all",
)


def state_images(state):
    modules = [state.get("values", {}).get("root_module", {})]
    images = {}
    while modules:
        module = modules.pop()
        modules.extend(module.get("child_modules", []))
        for resource in module.get("resources", []):
            if (module.get("address") == "module.ecs" and
                    resource.get("type") == "aws_ecs_task_definition" and resource.get("name") == "service"):
                name = resource.get("index")
                containers = json.loads(resource.get("values", {}).get("container_definitions") or "[]")
                if not isinstance(name, str) or len(containers) != 1 or containers[0].get("name") != name:
                    raise ValueError("Terraform state has an unsupported ECS task definition.")
                images[name] = containers[0]["image"]
    return images


def check_request(config, service, image, account, region):
    if not SERVICE.fullmatch(service):
        raise ValueError("Invalid service name.")
    match = IMAGE.fullmatch(image)
    if not match or match.group("account") != account or match.group("region") != region:
        raise ValueError("Image must be an immutable digest in the selected account and region.")
    if config.get("region") != region:
        raise ValueError("Terraform variables do not match the selected region.")


def configured_services(config, service):
    services = config.get("services")
    if not isinstance(services, dict) or service not in services:
        raise ValueError("Service must already exist in the complete QA configuration.")
    if not isinstance(services[service], dict) or services[service].get("desired_count", 1) < 1:
        raise ValueError("The selected service must have at least one desired task.")
    alb = config.get("alb")
    if not isinstance(alb, dict) or service not in alb.get("routes", {}):
        raise ValueError("The selected service must already have an ALB route.")
    return services


def prepare(config, service, image, account, region, state):
    check_request(config, service, image, account, region)
    services = configured_services(config, service)
    current_images = state_images(state)
    if set(services) != set(current_images):
        raise ValueError("QA configuration must describe exactly the services already in Terraform state.")
    for name, current_image in current_images.items():
        services[name]["image"] = current_image
    services[service]["image"] = image
    return config


def differs(detail, settings):
    before = detail.get("before") or {}
    after = detail.get("after") or {}
    return any(before.get(key) != after.get(key) or detail.get("after_unknown", {}).get(key)
               for key in settings)


def containers(detail, side):
    return json.loads((detail.get(side) or {}).get("container_definitions") or "[]")


def check_service_change(detail):
    if differs(detail, SERVICE_SETTINGS):
        raise ValueError("Plan changes ECS service settings beyond the task revision.")


def check_task_change(detail, service, image):
    if not image:
        raise ValueError("Expected image is required to check the task definition.")
    previous = containers(detail, "before")
    proposed = containers(detail, "after")
    if len(previous) != 1 or len(proposed) != 1:
        raise ValueError("Expected exactly one application container.")
    if proposed[0].get("name") != service or proposed[0].get("image") != image:
        raise ValueError("Task definition does not use the selected image and service.")
    previous[0].pop("image", None)
    proposed[0].pop("image", None)
    if previous != proposed:
        raise ValueError("Task definition changes settings beyond the image.")
    if differs(detail, TASK_SETTINGS):
        raise ValueError("Plan changes task settings beyond the image.")


def check_plan(plan, service, image):
    if not SERVICE.fullmatch(service):
        raise ValueError("Invalid service name.")
    allowed = {
        f'module.ecs.aws_ecs_task_definition.service["{service}"]': [
            ["create", "delete"], ["delete", "create"], ["update"]
        ],
        f'module.ecs.aws_ecs_service.service["{service}"]': [["update"]],
    }
    if plan.get("errored") or not plan.get("complete", True):
        raise ValueError("Terraform did not produce a complete plan.")
    for change in plan.get("resource_changes", []):
        actions = change.get("change", {}).get("actions", [])
        if change.get("mode") != "managed" or actions == ["no-op"]:
            continue
        if actions not in allowed.get(change.get("address"), []):
            raise ValueError("Plan contains changes outside the selected ECS deployment.")
        if change["address"].startswith("module.ecs.aws_ecs_service."):
            check_service_change(change["change"])
        else:
            check_task_change(change["change"], service, image)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("operation", choices=["prepare", "check-plan"])
    parser.add_argument("--file", required=True)
    parser.add_argument("--service", required=True)
    parser.add_argument("--image")
    parser.add_argument("--account")
    parser.add_argument("--region")
    parser.add_argument("--state")
    parser.add_argument("--output")
    args = parser.parse_args()
    try:
        with open(args.file, encoding="utf-8") as source:
            data = json.load(source)
        if args.operation == "prepare":
            if not all((args.image, args.account, args.region, args.output, args.state)):
                raise ValueError("Image, account, region, state and output are required.")
            with open(args.state, encoding="utf-8") as source:
                state = json.load(source)
            config = prepare(data, args.service, args.image, args.account, args.region, state)
            Path(args.output).write_text(json.dumps(config), encoding="utf-8")
        else:
            check_plan(data, args.service, args.image)
    except (ValueError, TypeError, OSError, json.JSONDecodeError) as error:
        print(f"QA deployment rejected: {error}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
