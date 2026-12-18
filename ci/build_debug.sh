#!/bin/sh
set -eu

if [ "$#" -ne 1 ]; then
    echo "Usage: ci/build_debug.sh OUTPUT_APK" >&2
    exit 2
fi
output_apk=$1
repo_root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
sdk_root=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
if [ -z "$sdk_root" ]; then
    echo "ANDROID_HOME or ANDROID_SDK_ROOT must point to the Android SDK" >&2
    exit 2
fi
build_tools="$sdk_root/build-tools/35.0.0"
for executable in zipalign apksigner; do
    if [ ! -x "$build_tools/$executable" ]; then
        echo "Missing $build_tools/$executable" >&2
        exit 2
    fi
done
export SOURCE_DATE_EPOCH=0
export TZ=UTC
export LC_ALL=C
umask 022
(cd "$repo_root/android" && ./gradlew --no-daemon --no-build-cache --no-configuration-cache clean assembleDebug)
set -- "$repo_root"/android/build/outputs/apk/debug/*-debug.apk
if [ "$#" -ne 1 ] || [ ! -f "$1" ]; then
    echo "Expected exactly one AGP debug APK" >&2
    exit 1
fi
python3 "$repo_root/ci/reproducible_apk.py" \
    --input "$1" \
    --output "$output_apk" \
    --build-tools "$build_tools" \
    --keystore "$repo_root/android/tools/sign/lab-debug.p12"
