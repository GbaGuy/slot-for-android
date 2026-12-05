#!/usr/bin/env bash
# FullDex 1.8.0 (mamesj/fulldex, pokemon-ds-wide-android.apk) with
# cores/fulldex/*.patch: its --game starts a 3DS title id as its own Play
# does (stock FullDex loads it as a DS game, all 2 GB in memory). Signed with
# the given keystore (default: the Android debug key), so the stock FullDex
# has to be uninstalled first; its saves in the ROMs folder stay.
# Usage: patch-fulldex-apk.sh FULLDEX.apk OUT.apk   (APKTOOL=path/to/apktool.jar)
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
IN="$1"; OUT="$2"
SHA=cb4c23d207a5a5f38e524b8d96b46dcb15fcfb2b70ed6b9b2bbacf3e6dd09e34
echo "$SHA  $IN" | sha256sum -c - >/dev/null || { echo "Not FullDex 1.8.0's APK: $IN" >&2; exit 1; }
: "${APKTOOL:?Set APKTOOL to the apktool jar}"
BT="$(ls -d "${ANDROID_SDK_ROOT:-$HOME/Android/Sdk}"/build-tools/* | tail -1)"
KS="${FULLDEX_KEYSTORE:-$HOME/.android/debug.keystore}"
WORK="$(mktemp -d)"
java -jar "$APKTOOL" d -f -r -o "$WORK/src" "$IN" >/dev/null
for patch in "$ROOT"/cores/fulldex/*.patch; do
  patch -d "$WORK/src" -p1 --forward < "$patch"
done
java -jar "$APKTOOL" b -o "$WORK/unsigned.apk" "$WORK/src" >/dev/null
"$BT/zipalign" -f -p 4 "$WORK/unsigned.apk" "$WORK/aligned.apk"
"$BT/apksigner" sign --ks "$KS" --ks-pass "pass:${FULLDEX_KS_PASS:-android}" --out "$OUT" "$WORK/aligned.apk"
echo "Patched FullDex: $OUT"
