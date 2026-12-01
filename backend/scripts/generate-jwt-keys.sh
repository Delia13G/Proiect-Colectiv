#!/usr/bin/env bash
set -euo pipefail

# Generates local RSA-2048 JWT signing/verification keys in gitignored .certs/
# Run from the backend/ directory: ./scripts/generate-jwt-keys.sh

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
CERT_DIR="${SCRIPT_DIR}/../.certs"

mkdir -p "${CERT_DIR}"

openssl genrsa -out "${CERT_DIR}/privateKey.pem" 2048
openssl pkcs8 -topk8 -nocrypt -inform PEM -outform PEM \
  -in "${CERT_DIR}/privateKey.pem" \
  -out "${CERT_DIR}/privateKey.pkcs8.pem"
openssl rsa -in "${CERT_DIR}/privateKey.pem" -pubout -out "${CERT_DIR}/publicKey.pem"
rm -f "${CERT_DIR}/privateKey.pem"
chmod 600 "${CERT_DIR}/privateKey.pkcs8.pem"

echo "Generated local JWT keys in ${CERT_DIR}:"
echo "  - ${CERT_DIR}/privateKey.pkcs8.pem"
echo "  - ${CERT_DIR}/publicKey.pem"
