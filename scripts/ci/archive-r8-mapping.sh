#!/usr/bin/env bash
# Never copy plaintext mapping into an upload directory or print it.
set -euo pipefail
umask 077
variant="$1"
mapping="$2"
apk="$3"
out="$4"
[[ "$variant" == staging || "$variant" == release ]]
test -s "$mapping"
test -s "$apk"
mkdir -p "$out"
map_id="$(awk '/^# pg_map_id: / {print $3; exit}' "$mapping")"
map_hash="$(awk '/^# pg_map_hash: / {print $3; exit}' "$mapping")"
# R8 headers are informational only; permit a missing header across R8 versions.
[[ "$map_id" =~ ^[[:xdigit:]]+$ ]] || map_id=unknown
[[ "$map_hash" =~ ^[[:xdigit:]]+$ ]] || map_hash=unknown
printf 'variant=%s\ncommit=%s\nrun=%s\nattempt=%s\napk_sha256=%s\nmapping_sha256=%s\nr8_map_id=%s\nr8_map_hash=%s\n' \
    "$variant" "$GITHUB_SHA" "$GITHUB_RUN_ID" "$GITHUB_RUN_ATTEMPT" \
    "$(sha256sum "$apk" | cut -d' ' -f1)" "$(sha256sum "$mapping" | cut -d' ' -f1)" \
    "$map_id" "$map_hash" > "$out/provenance.txt"
if [[ -z "${POSTILLA_R8_RECIPIENT_CERT_PEM:-}" ]]; then
    echo "mapping_retained=no" >> "$out/provenance.txt"
    echo "::warning::R8 recipient certificate is not configured; no plaintext mapping will be uploaded."
    exit 0
fi
cert="$(mktemp "${RUNNER_TEMP:-/tmp}/postilla-r8-cert.XXXXXXXX")"
trap 'rm -f -- "$cert"' EXIT
printf '%s\n' "$POSTILLA_R8_RECIPIENT_CERT_PEM" > "$cert"
openssl x509 -in "$cert" -noout
# CMS authenticated encryption; only the offline recipient private key decrypts it.
openssl cms -encrypt -binary -aes-256-gcm -in "$mapping" -outform DER \
    -out "$out/mapping.cms" "$cert"
test -s "$out/mapping.cms"
printf 'mapping_retained=encrypted\nencrypted_mapping_sha256=%s\n' \
    "$(sha256sum "$out/mapping.cms" | cut -d' ' -f1)" >> "$out/provenance.txt"
