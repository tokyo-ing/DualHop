#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

HEV_VERSION="2.21.0"
HEV_URL="https://github.com/heiher/hev-socks5-tunnel/releases/download/${HEV_VERSION}/hev-socks5-tunnel.aar"
HEV_DEST="${REPO_ROOT}/app/libs/hev-socks5-tunnel.aar"
HEV_SHA256="1bbdf035cf1185bcff63a3c8396b4949cff8cf385023d3f4d16dff786902ad34"

sha256_file() {
    local file="$1"
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$file" | awk '{print tolower($1)}'
    elif command -v shasum >/dev/null 2>&1; then
        shasum -a 256 "$file" | awk '{print tolower($1)}'
    else
        echo "Error: neither sha256sum nor shasum is installed" >&2
        exit 1
    fi
}

verify_sha256() {
    local file="$1"
    local expected="$2"
    [[ -f "$file" ]] || return 1
    local actual
    actual="$(sha256_file "$file")"
    [[ "$actual" == "$expected" ]]
}

TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT
if [[ ${1:-} != --aar-only ]]; then
    python3 "$REPO_ROOT/scripts/build-singbox.py"
fi

# 2. hev-socks5-tunnel.aar
if verify_sha256 "$HEV_DEST" "$HEV_SHA256"; then
    echo "[OK] hev-socks5-tunnel ${HEV_VERSION} already present and verified: ${HEV_DEST}"
else
    echo "[DL] Downloading hev-socks5-tunnel ${HEV_VERSION}..."
    mkdir -p "$(dirname "$HEV_DEST")"
    HEV_TMP="${TMP_DIR}/hev-socks5-tunnel.aar"
    curl -fsSL "$HEV_URL" -o "$HEV_TMP"
    ACTUAL="$(sha256_file "$HEV_TMP")"
    if [[ "$ACTUAL" != "$HEV_SHA256" ]]; then
        echo "Error: SHA-256 mismatch for hev-socks5-tunnel ${HEV_VERSION}: expected ${HEV_SHA256}, got ${ACTUAL}" >&2
        exit 1
    fi
    mv -f "$HEV_TMP" "$HEV_DEST"
    echo "[OK] Verified hev-socks5-tunnel ${HEV_VERSION} -> ${HEV_DEST}"
fi

echo "Requested native dependencies are ready."
