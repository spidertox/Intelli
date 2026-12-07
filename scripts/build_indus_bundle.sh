#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
ABI="arm64"
TARGET_SDK="35"
NETCAP_MODE="bundle"

while [[ $# -gt 0 ]]; do
    case "$1" in
        --abi) ABI="$2"; shift 2 ;;
        --target-sdk) TARGET_SDK="$2"; shift 2 ;;
        --netcap) NETCAP_MODE="$2"; shift 2 ;;
        *) echo "Usage: $0 [--abi arm64|x86_64] [--target-sdk 30|34|35] [--netcap bundle|download]"; exit 1 ;;
    esac
done

case "${ABI}" in
    arm64)
        SUFFIX=""
        ARCHIVE="intelli"
        ;;
    x86_64)
        SUFFIX="-x86_64"
        ARCHIVE="intelli-x86_64"
        ;;
    *)
        echo "Unsupported ABI: ${ABI} (expected arm64 or x86_64)" >&2
        exit 1
        ;;
esac

if [[ ! -f "${ROOT_DIR}/app/release.jks" ]]; then
    echo "Missing ${ROOT_DIR}/app/release.jks (release signing keystore required)." >&2
    exit 1
fi

VERSION_NAME="$(python3 "${ROOT_DIR}/scripts/release_version.py" name "${ROOT_DIR}/version.json")"
VERSION_CODE="$(python3 "${ROOT_DIR}/scripts/release_version.py" code "${ROOT_DIR}/version.json")"

OUT_DIR="${ROOT_DIR}/output/indus"
mkdir -p "${OUT_DIR}"

echo "Building Indus Appstore bundle: version=${VERSION_NAME} (${VERSION_CODE}), abi=${ABI}, targetSdk=${TARGET_SDK}, netcap=${NETCAP_MODE}"
(
    cd "${ROOT_DIR}"
    ./gradlew --no-daemon \
        "-Pabi=${ABI}" \
        "-PtargetSdk=${TARGET_SDK}" \
        -Pobb=true \
        "-Pnetcap=${NETCAP_MODE}" \
        :app:assembleRelease :app:packageReleaseObb
)

APK_SRC="${ROOT_DIR}/app/build/outputs/apk/release/${ARCHIVE}-release.apk"
OBB_SRC="${ROOT_DIR}/app/build/outputs/obb/release/main.${VERSION_CODE}.ai.intelli.obb"

APK_OUT="${OUT_DIR}/Intelli-v${VERSION_NAME}${SUFFIX}-indus-sdk${TARGET_SDK}.apk"
OBB_OUT="${OUT_DIR}/main.${VERSION_CODE}.ai.intelli.obb"

cp -f "${APK_SRC}" "${APK_OUT}"
cp -f "${OBB_SRC}" "${OBB_OUT}"

# Verify APK metadata, 32/64-bit ABIs, and signature using Android SDK build-tools when present.
SDK_ROOT="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
if [[ -n "${SDK_ROOT}" && -d "${SDK_ROOT}/build-tools" ]]; then
    BUILD_TOOLS="$(find "${SDK_ROOT}/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n 1)"
    if [[ -x "${BUILD_TOOLS}/aapt2" ]]; then
        BADGING="$("${BUILD_TOOLS}/aapt2" dump badging "${APK_OUT}")"
        echo "${BADGING}" | grep -E "package:|sdkVersion:|targetSdkVersion:|native-code:"
        if ! echo "${BADGING}" | grep -q "targetSdkVersion:'${TARGET_SDK}'"; then
            echo "ERROR: APK targetSdkVersion does not match ${TARGET_SDK}" >&2
            exit 1
        fi
        if [[ "${ABI}" == "arm64" ]]; then
            if ! echo "${BADGING}" | grep -q "arm64-v8a" || ! echo "${BADGING}" | grep -q "armeabi-v7a"; then
                echo "ERROR: Indus APK must declare both arm64-v8a and armeabi-v7a native-code support" >&2
                exit 1
            fi
        fi
    fi
    if [[ -x "${BUILD_TOOLS}/apksigner" ]]; then
        "${BUILD_TOOLS}/apksigner" verify --print-certs "${APK_OUT}"
    fi
fi

# Verify expansion asset split between APK and OBB.
python3 - "${APK_OUT}" "${OBB_OUT}" "${ABI}" "${NETCAP_MODE}" <<'PY'
import sys
import zipfile

apk_path, obb_path, abi, netcap_mode = sys.argv[1:5]

with zipfile.ZipFile(apk_path, "r") as apk:
    apk_names = set(apk.namelist())
with zipfile.ZipFile(obb_path, "r") as obb:
    obb_infos = obb.infolist()
    obb_names = {i.filename for i in obb_infos}
    non_stored = [i.filename for i in obb_infos if i.compress_type != zipfile.ZIP_STORED]
    if non_stored:
        raise SystemExit(f"OBB contains compressed entries (must be ZIP_STORED): {non_stored[:5]}")

must_stay_in_apk = [
    "assets/i18n/en.json",
    "assets/bin/am.apk",
    "assets/chroot/chrootctl.sh",
    "assets/mini-apps/README.md",
]
for item in must_stay_in_apk:
    if item not in apk_names:
        raise SystemExit(f"Missing core asset in APK: {item}")

must_move_to_obb = [
    f"glibc-min-{abi}.tar.xz",
    "bin/agy_ide_bridge.xz",
    "eruda/eruda.js",
    "browser-mcp/page-agent.js",
    "render/GUIDE.md",
    "miniapp-sdk/core.js",
    "extension-docs/README.md",
    "mini-app-docs/README.md",
]
if netcap_mode == "bundle":
    must_move_to_obb.append("bin/netcap.xz")

for item in must_move_to_obb:
    if item not in obb_names:
        raise SystemExit(f"Missing expansion asset in OBB: {item}")
    if f"assets/{item}" in apk_names:
        raise SystemExit(f"Expansion asset unexpectedly duplicated inside APK: assets/{item}")

print(f"Verified APK ({len(apk_names)} entries) and OBB ({len(obb_names)} STORED entries)")
PY

(
    cd "${OUT_DIR}"
    sha256sum "$(basename "${APK_OUT}")" "$(basename "${OBB_OUT}")" > SHA256SUMS.txt
)

ls -lh "${APK_OUT}" "${OBB_OUT}" "${OUT_DIR}/SHA256SUMS.txt"
