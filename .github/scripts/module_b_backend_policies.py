"""Render reviewable IAM, S3 and KMS policies for the isolated 79 backend; no AWS calls."""
import argparse
import json
from pathlib import Path
import re


def render(account, region, bucket, key, deploy_role, state_role, recovery_role):
    role = rf"arn:aws:iam::{re.escape(account)}:role/[A-Za-z0-9_+=,.@/-]+"
    if (not re.fullmatch(r"[0-9]{12}", account) or region not in ("us-east-1", "us-west-2") or
            not re.fullmatch(r"[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]", bucket) or ".." in bucket or
            not re.fullmatch(rf"arn:aws:kms:{re.escape(region)}:{account}:key/[A-Za-z0-9-]+", key) or
            not all(re.fullmatch(role, item) for item in (deploy_role, state_role, recovery_role)) or
            len({deploy_role, state_role, recovery_role}) != 3):
        raise ValueError("Invalid or non-distinct backend identifiers")
    b = f"arn:aws:s3:::{bucket}"
    state = b + "/79-modulo-b-databases/terraform.tfstate"
    allow = lambda actions, resource: {"Effect": "Allow", "Action": actions, "Resource": resource}
    deny = lambda actions, resource, condition: {"Effect": "Deny", "Principal": "*", "Action": actions,
                                                  "Resource": resource, "Condition": condition}
    isolation = {"StringNotEquals": {"aws:PrincipalArn": [state_role, recovery_role]}}
    policy = lambda statements: {"Version": "2012-10-17", "Statement": statements}
    return {
        "trust-state.json": policy([{"Effect": "Allow", "Principal": {"AWS": deploy_role},
                                     "Action": "sts:AssumeRole"}]),
        "deploy-assume.json": policy([allow("sts:AssumeRole", state_role)]),
        "bucket.json": policy([deny("s3:*", [b, b + "/*"], isolation),
                               deny("s3:*", [b, b + "/*"], {"Bool": {"aws:SecureTransport": "false"}})]),
        "kms.json": policy([{"Effect": "Allow", "Principal": {"AWS": recovery_role},
                             "Action": "kms:*", "Resource": "*"},
                            {"Effect": "Allow", "Principal": {"AWS": state_role},
                             "Action": ["kms:DescribeKey", "kms:GetKeyPolicy", "kms:Encrypt", "kms:Decrypt", "kms:GenerateDataKey"],
                             "Resource": "*"}, deny("kms:*", "*", isolation)]),
        "state-role.json": policy([
            allow(["s3:ListBucket", "s3:GetBucketLocation", "s3:GetBucketVersioning",
                   "s3:GetBucketPublicAccessBlock", "s3:GetEncryptionConfiguration", "s3:GetBucketPolicy"], b),
            allow(["s3:GetObject", "s3:PutObject"], state),
            allow(["s3:GetObject", "s3:PutObject", "s3:DeleteObject"], state + ".tflock"),
            allow(["kms:DescribeKey", "kms:GetKeyPolicy", "kms:Encrypt", "kms:Decrypt", "kms:GenerateDataKey"], key)]),
        "recovery-role.json": policy([allow("s3:*", [b, b + "/*"]), allow("kms:*", key)]),
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for name in ("account", "region", "bucket", "key", "deploy-role", "state-role", "recovery-role", "out"):
        parser.add_argument("--" + name, required=True)
    args = parser.parse_args()
    try:
        documents = render(args.account, args.region, args.bucket, args.key, args.deploy_role,
                           args.state_role, args.recovery_role)
        directory = Path(args.out)
        directory.mkdir(parents=True, exist_ok=False)
        for name, document in documents.items():
            (directory / name).write_text(json.dumps(document, indent=2) + "\n", encoding="utf-8")
    except (ValueError, OSError) as error:
        parser.error(str(error))
    print("Policies generated for review; no AWS resources changed.")


if __name__ == "__main__":
    main()
