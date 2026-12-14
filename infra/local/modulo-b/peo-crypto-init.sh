#!/bin/sh
set -eu
umask 077

prepare_strict_ca() {
  if [ -e /keys/ca-strict.crt ]; then
    [ -s /keys/ca-strict.crt ] || { echo 'Incomplete strict CA certificate.' >&2; exit 1; }
    openssl verify -x509_strict -CAfile /keys/ca-strict.crt -verify_hostname localhost /keys/server.crt >/dev/null
    return
  fi
  work=$(mktemp -d /tmp/peo-ca-XXXXXX)
  trap 'rm -rf "$work"' EXIT
  openssl x509 -x509toreq -in /ca/ca.crt -signkey /ca/ca.key -out "$work/ca.csr" 2>/dev/null
  printf '%s\n' 'basicConstraints=critical,CA:TRUE' 'keyUsage=critical,keyCertSign,cRLSign' \
    'subjectKeyIdentifier=hash' 'authorityKeyIdentifier=keyid:always' > "$work/ca.ext"
  openssl x509 -req -in "$work/ca.csr" -signkey /ca/ca.key -days 3650 \
    -extfile "$work/ca.ext" -out "$work/ca.crt" 2>/dev/null
  openssl verify -x509_strict -CAfile "$work/ca.crt" -verify_hostname localhost /keys/server.crt >/dev/null
  # Create a new public certificate only; never replace the original CA or key.
  cp -n "$work/ca.crt" /keys/ca-strict.crt
  chown 10001:10001 /keys/ca-strict.crt
  chmod 400 /keys/ca-strict.crt
}

# Never recreate only part of an existing key/counter set.
if [ -e /keys/local.1.key ] || [ -e /usage/local.1.usage ] || [ -e /ca/ca.key ] || [ -e /ca/ca.crt ] || [ -e /keys/server.crt ] || [ -e /keys/server.key ] || [ -e /keys/ca.crt ]; then
  for file in /keys/local.1.key /usage/local.1.usage /ca/ca.key /ca/ca.crt /keys/server.crt /keys/server.key /keys/ca.crt; do
    [ -s "$file" ] || { echo 'Incomplete crypto state; stop and recover or rotate.' >&2; exit 1; }
  done
  prepare_strict_ca
  exit 0
fi

openssl rand -base64 32 > /keys/local.1.key
printf 0 > /usage/local.1.usage
openssl req -x509 -newkey rsa:3072 -nodes -days 3650 -subj '/CN=Mentora Local CA' \
  -keyout /ca/ca.key -out /ca/ca.crt -addext 'basicConstraints=critical,CA:TRUE' \
  -addext 'keyUsage=critical,keyCertSign,cRLSign' 2>/dev/null
openssl req -new -newkey rsa:3072 -nodes -subj '/CN=localhost' \
  -keyout /keys/server.key -out /ca/server.csr 2>/dev/null
printf '%s\n' 'basicConstraints=critical,CA:FALSE' 'keyUsage=critical,digitalSignature,keyEncipherment' \
  'extendedKeyUsage=serverAuth' 'subjectAltName=DNS:localhost,DNS:people-service' > /ca/server.ext
openssl x509 -req -in /ca/server.csr -CA /ca/ca.crt -CAkey /ca/ca.key -CAcreateserial \
  -days 365 -extfile /ca/server.ext -out /keys/server.crt 2>/dev/null
cp /ca/ca.crt /keys/ca.crt
chown 10001:10001 /keys/local.1.key /keys/server.key /keys/server.crt /keys/ca.crt /usage/local.1.usage
chmod 400 /keys/local.1.key /keys/server.key /keys/server.crt /keys/ca.crt
chmod 600 /usage/local.1.usage
prepare_strict_ca
