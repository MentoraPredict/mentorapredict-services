#!/usr/bin/env bash
# Creates the server of SonarQube in the laboratory of the analysis: one EC2 with a static address
# and only this folder of the repository. Run it in the CloudShell of that laboratory, never in the
# one of QA or production. Running it again shows the server that exists.
set -euo pipefail

name=mentora-sonarqube
here=$(cd "$(dirname "$0")" && pwd)
repository=${REPOSITORY:-$(git -C "$here" remote get-url origin)}
ref=${REF:-$(git -C "$here" rev-parse --abbrev-ref HEAD)}
instance_type=${INSTANCE_TYPE:-t3.large}

text() { aws "$@" --output text; }

account=$(text sts get-caller-identity --query Account)
echo "Account $account, region ${AWS_REGION:-$(aws configure get region)}."

instance=$(text ec2 describe-instances \
  --filters "Name=tag:Name,Values=$name" Name=instance-state-name,Values=pending,running,stopping,stopped \
  --query 'Reservations[0].Instances[0].InstanceId')

if [ "$instance" = None ]; then
  vpc=$(text ec2 describe-vpcs --filters Name=is-default,Values=true --query 'Vpcs[0].VpcId')
  group=$(text ec2 describe-security-groups \
    --filters "Name=group-name,Values=$name" "Name=vpc-id,Values=$vpc" --query 'SecurityGroups[0].GroupId')
  if [ "$group" = None ]; then
    group=$(text ec2 create-security-group --group-name "$name" --vpc-id "$vpc" \
      --description "SonarQube: HTTPS only, administered with Session Manager" --query GroupId)
    # 80 is only for the certificate and the redirect to 443. There is no SSH.
    for port in 80 443; do
      aws ec2 authorize-security-group-ingress --group-id "$group" --protocol tcp --port "$port" \
        --cidr 0.0.0.0/0 >/dev/null
    done
  fi
  ami=$(text ssm get-parameter \
    --name /aws/service/canonical/ubuntu/server/24.04/stable/current/amd64/hvm/ebs-gp3/ami-id \
    --query Parameter.Value)
  user_data=$(mktemp)
  cat >"$user_data" <<EOF
#!/bin/bash
set -e
apt-get update
apt-get install -y git
git clone --depth 1 --filter=blob:none --sparse --branch "$ref" "$repository" /opt/mentora
git -C /opt/mentora sparse-checkout set infra/sonarqube
EOF
  instance=$(text ec2 run-instances --image-id "$ami" --instance-type "$instance_type" \
    --security-group-ids "$group" --iam-instance-profile Name=LabInstanceProfile \
    --metadata-options HttpTokens=required \
    --block-device-mappings 'DeviceName=/dev/sda1,Ebs={VolumeSize=40,VolumeType=gp3,Encrypted=true}' \
    --tag-specifications "ResourceType=instance,Tags=[{Key=Name,Value=$name}]" \
    --user-data "file://$user_data" --query 'Instances[0].InstanceId')
  rm -f "$user_data"
  echo "Instance $instance created."
fi

aws ec2 wait instance-running --instance-ids "$instance"

address=$(text ec2 describe-addresses --filters "Name=tag:Name,Values=$name" --query 'Addresses[0].AllocationId')
if [ "$address" = None ]; then
  address=$(text ec2 allocate-address --domain vpc \
    --tag-specifications "ResourceType=elastic-ip,Tags=[{Key=Name,Value=$name}]" --query AllocationId)
fi
aws ec2 associate-address --instance-id "$instance" --allocation-id "$address" >/dev/null
ip=$(text ec2 describe-addresses --allocation-ids "$address" --query 'Addresses[0].PublicIp')

cat <<EOF

Server: $instance at $ip
Next, in EC2 > the instance > Connect > Session Manager:
  cloud-init status --wait
  sudo /opt/mentora/infra/sonarqube/start.sh
EOF
