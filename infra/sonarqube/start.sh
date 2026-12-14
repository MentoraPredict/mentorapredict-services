#!/usr/bin/env bash
# Starts SonarQube on an Ubuntu server and loads its configuration. Run it again after a change in
# this folder, or to get a new analysis token. The address is https://<public IP>.sslip.io unless
# SONAR_DOMAIN says another one.
set -euo pipefail
cd "$(dirname "$0")"

if [ "$(id -u)" -ne 0 ]; then
  exec sudo SONAR_DOMAIN="${SONAR_DOMAIN:-}" "$(pwd)/start.sh"
fi

if ! docker compose version >/dev/null 2>&1; then
  apt-get update
  apt-get install -y docker.io docker-compose-v2 openssl curl python3
  systemctl enable --now docker
fi

# The search engine inside SonarQube does not start with the default of the system.
echo 'vm.max_map_count=524288' >/etc/sysctl.d/99-sonarqube.conf
sysctl --quiet -w vm.max_map_count=524288

public_ip() {
  local token
  token=$(curl -sf -X PUT http://169.254.169.254/latest/api/token \
    -H 'X-aws-ec2-metadata-token-ttl-seconds: 60')
  curl -sf -H "X-aws-ec2-metadata-token: $token" http://169.254.169.254/latest/meta-data/public-ipv4
}

# The passwords are created once and stay on this server, never in Git.
if [ ! -f .env ]; then
  (
    umask 077
    printf 'SONAR_DB_PASSWORD=%s\nSONAR_ADMIN_PASSWORD=Aa1-%s\n' \
      "$(openssl rand -hex 24)" "$(openssl rand -hex 16)" >.env
  )
fi

# The domain follows the address of the server: a new one only needs this script again.
domain=${SONAR_DOMAIN:-$(public_ip).sslip.io}
sed -i '/^SONAR_DOMAIN=/d' .env
echo "SONAR_DOMAIN=$domain" >>.env

docker compose --profile https up -d

set -a
# shellcheck disable=SC1091
. ./.env
set +a
python3 configure.py --token

cat <<EOF

SonarQube: https://$domain  (user admin; the password: sudo grep ADMIN $(pwd)/.env)
In each GitHub environment (MOD-A-QA, MOD-B-QA, MOD-C-QA):
  variable SONAR_HOST_URL = https://$domain
  secret   SONAR_TOKEN    = the token printed above, the same in both repositories
EOF
