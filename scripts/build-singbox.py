"""Build the Android executable with 16 KiB ELF alignment."""
import os
from pathlib import Path
import struct
import subprocess
import tempfile

REV = "b6687472371b340a3eb800beeba34d899c5df659"  # v1.14.10
TAGS = "with_gvisor,with_quic,with_dhcp,with_wireguard,with_utls,with_acme,with_clash_api,with_tailscale,with_cloudflared,with_usbip,with_openvpn,with_openconnect,http2legacy,badlinkname,tfogo_checklinkname0"
DEST = Path(__file__).resolve().parents[1] / "app/src/main/jniLibs/arm64-v8a/libsingbox.so"


def verify(path):
    with path.open("rb") as f:
        header = f.read(64)
        if header[:6] != b"\x7fELF\x02\x01" or struct.unpack_from("<H", header, 18)[0] != 183:
            raise ValueError("Expected arm64 ELF")
        f.seek(struct.unpack_from("<Q", header, 32)[0])
        size, count = struct.unpack_from("<HH", header, 54)
        loads = 0
        for _ in range(count):
            kind, _, offset, addr, _, _, _, align = struct.unpack("<II6Q", f.read(size))
            if kind == 1:
                loads += 1
                if align < 16384 or (offset - addr) % 16384:
                    raise ValueError("Invalid PT_LOAD alignment")
        if not loads:
            raise ValueError("Missing PT_LOAD")


def build():
    sdk = Path(os.environ.get("ANDROID_HOME", os.environ.get("ANDROID_SDK_ROOT", ".")))
    ndk = Path(os.environ.get("ANDROID_NDK_HOME", sdk / "ndk/26.1.10909125"))
    clang = "clang.exe" if os.name == "nt" else "clang"
    cc = next((ndk / "toolchains/llvm/prebuilt").glob("*/bin/" + clang), None)
    if not cc:
        raise SystemExit("Set ANDROID_NDK_HOME to the Android NDK directory")
    target = "--target=aarch64-linux-android29"
    align = "-Wl,-z,max-page-size=16384"
    env = dict(os.environ, GOOS="android", GOARCH="arm64", CGO_ENABLED="1",
               CC='"' + cc.resolve().as_posix() + '"', CGO_CFLAGS=target,
               CGO_LDFLAGS=f"{target} {align}", GOTOOLCHAIN="local", GOWORK="off")
    DEST.parent.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["git", "clone", "--depth", "1", "--branch", "v1.14.10",
                        "https://github.com/SagerNet/sing-box.git", tmp], check=True)
        if subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=tmp).decode().strip() != REV:
            raise ValueError("Unexpected sing-box revision")
        flags = f"-s -w -checklinkname=0 -X github.com/sagernet/sing-box/constant.Version=1.14.10 -extldflags={align}"
        with tempfile.TemporaryDirectory(dir=DEST.parent) as stage:
            binary = Path(stage).resolve() / DEST.name
            subprocess.run(["go", "build", "-mod=readonly", "-trimpath", "-tags", TAGS,
                            "-ldflags", flags, "-o", str(binary), "./cmd/sing-box"],
                           cwd=tmp, env=env, check=True)
            verify(binary)
            binary.replace(DEST)


if __name__ == "__main__":
    build()
