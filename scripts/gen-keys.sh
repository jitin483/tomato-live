#!/usr/bin/env bash
# Development keys only. Production keys belong in a secret manager.
set -euo pipefail
cd "$(dirname "$0")/.."
[ -e keys/private.pem ] && { echo "keys already exist"; exit 0; }
mkdir -p keys
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out keys/private.pem
openssl pkey -in keys/private.pem -pubout -out keys/public.pem
chmod 644 keys/*.pem  # the container user must be able to read the mounted files
