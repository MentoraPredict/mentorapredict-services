"""Generate reviewable, single-operator QA policies without contacting AWS."""
import argparse
import json
from pathlib import Path
import re


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--account", required=True)
    parser.add_argument("--bucket", required=True)
    parser.add_argument("--operator-role", required=True)
    parser.add_argument("--out", required=True)
    args = parser.parse_args()
    if (not re.fullmatch(r"[0-9]{12}", args.account) or
            not re.fullmatch(r"[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]", args.bucket) or
            ".." in args.bucket or
            not re.fullmatch(rf"arn:aws:iam::{args.account}:role/[A-Za-z0-9_+=,.@-]+", args.operator_role) or
            args.operator_role.endswith(":role/LabRole")):
        parser.error("Invalid bucket or operator role; LabRole cannot access the backend")
    directory = Path(args.out)
    directory.mkdir(mode=0o700, parents=False, exist_ok=False)
    condition = {"StringNotEquals": {"aws:PrincipalArn": [args.operator_role]}}
    resources = [f"arn:aws:s3:::{args.bucket}", f"arn:aws:s3:::{args.bucket}/*"]
    deny = lambda action, resource, cond: {"Effect": "Deny", "Principal": "*", "Action": action,
                                           "Resource": resource, "Condition": cond}
    bucket = {"Version": "2012-10-17", "Statement": [
        deny("s3:*", resources, condition),
        deny("s3:*", resources, {"Bool": {"aws:SecureTransport": "false"}})]}
    key = {"Version": "2012-10-17", "Statement": [
        {"Effect": "Allow", "Principal": {"AWS": args.operator_role}, "Action": "kms:*", "Resource": "*"},
        deny("kms:*", "*", condition)]}
    for name, policy in (("bucket.json", bucket), ("kms.json", key)):
        (directory / name).write_text(json.dumps(policy, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
