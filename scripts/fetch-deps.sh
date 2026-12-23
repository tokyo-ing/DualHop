#!/usr/bin/env bash
set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

SING_BOX_VERSION="1.14.10"
SING_BOX_URL="https://github.com/SagerNet/sing-box/releases/download/v${SING_BOX_VERSION}/sing-box-${SING_BOX_VERSION}-android-arm64.tar.gz"
SING_BOX_DEST="${REPO_ROOT}/app/src/main/jniLibs/arm64-v8a/libsingbox.so"
SING_BOX_SHA256="e20d40b6e17b0e78fe73fbc9df48b508e5a6bc83cf648925d01205b507180b17"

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

# 1. sing-box (arm64-v8a)
if verify_sha256 "$SING_BOX_DEST" "$SING_BOX_SHA256"; then
    echo "[OK] sing-box v${SING_BOX_VERSION} already present and verified: ${SING_BOX_DEST}"
else
    echo "[DL] Downloading sing-box v${SING_BOX_VERSION}..."
    ARCHIVE="${TMP_DIR}/sing-box.tar.gz"
    EXTRACT_DIR="${TMP_DIR}/sing-box-extract"
    mkdir -p "$EXTRACT_DIR" "$(dirname "$SING_BOX_DEST")"
    curl -fsSL "$SING_BOX_URL" -o "$ARCHIVE"
    tar -xzf "$ARCHIVE" -C "$EXTRACT_DIR"
    BINARY="$(find "$EXTRACT_DIR" -type f -name 'sing-box' | head -n 1)"
    if [[ -z "$BINARY" ]]; then
        echo "Error: could not find 'sing-box' binary inside ${ARCHIVE}" >&2
        exit 1
    fi
    cp -f "$BINARY" "$SING_BOX_DEST"
    ACTUAL="$(sha256_file "$SING_BOX_DEST")"
    if [[ "$ACTUAL" != "$SING_BOX_SHA256" ]]; then
        echo "Error: SHA-256 mismatch for sing-box v${SING_BOX_VERSION}: expected ${SING_BOX_SHA256}, got ${ACTUAL}" >&2
        exit 1
    fi
    chmod 0755 "$SING_BOX_DEST"
    echo "[OK] Verified sing-box v${SING_BOX_VERSION} -> ${SING_BOX_DEST}"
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

echo "All native dependencies are ready."
