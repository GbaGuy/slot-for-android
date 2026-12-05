#!/usr/bin/env bash
# Reproducible libretro melonDS build for Android arm64 (Nintendo DS), with
# its AArch64 JIT. No BIOS or ROMs: without the player's own BIOS and
# firmware in the system folder, melonDS uses its built-in FreeBIOS.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
NDK="${ANDROID_NDK_HOME:-${ANDROID_SDK_ROOT:?Set ANDROID_NDK_HOME or ANDROID_SDK_ROOT}/ndk/27.2.12479018}"
[ -x "$NDK/ndk-build" ] || { echo "Android NDK ndk-build not found in $NDK" >&2; exit 1; }
LLVM="$(echo "$NDK"/toolchains/llvm/prebuilt/*/bin)"
# Pinned upstream libretro melonds commit (2026-11-15).
PIN="4081e8358e66f1ea11879560be6b813dfeaab75a"
OUT="$ROOT/.build/melonds"
SRC="$OUT/source"
mkdir -p "$OUT"
if [ ! -d "$SRC/.git" ]; then
  git init -q "$SRC"
  git -C "$SRC" remote add origin https://github.com/libretro/melonds.git
fi
if [ "$(git -C "$SRC" rev-parse HEAD 2>/dev/null || true)" != "$PIN" ]; then
  git -C "$SRC" fetch --depth=1 origin "$PIN"
  git -C "$SRC" checkout --detach -q FETCH_HEAD
fi
# 01: Android's strerror_r is the GNU one. 02: the game by its path (slot.
# then reads no 512 MB ROM into memory beside melonDS's own copy). Strictly.
PATCHES=(01-android-strerror.patch 02-fullpath.patch)
for patch in "${PATCHES[@]}"; do
  patch_file="$ROOT/cores/melonds/$patch"
  if git -C "$SRC" apply --reverse --check "$patch_file" >/dev/null 2>&1; then
    echo "Already applied: $patch"
  elif git -C "$SRC" apply --check "$patch_file"; then
    git -C "$SRC" apply "$patch_file"
    echo "Applied: $patch"
  else
    echo "Patch mismatch (refusing to use unsafe melonDS source): $patch" >&2
    exit 1
  fi
done
# Upstream's own Android recipe (jni/Android.mk): JIT on arm64, static libc++.
"$NDK/ndk-build" -C "$SRC/jni" -j"$(nproc)" \
  APP_ABI=arm64-v8a APP_PLATFORM=android-31 \
  NDK_OUT="$OUT/obj" NDK_LIBS_OUT="$OUT/libs"
CORE="$OUT/libs/arm64-v8a/libretro.so"
[ -s "$CORE" ] || { echo "Missing melonDS libretro library" >&2; exit 1; }
SYMBOLS="$("$LLVM/llvm-nm" -D --defined-only "$CORE")"
for symbol in retro_run retro_serialize retro_get_memory_data; do
  grep -q " $symbol$" <<< "$SYMBOLS" || {
    echo "Missing libretro symbol in melonDS: $symbol" >&2
    exit 1
  }
done
if "$LLVM/llvm-readelf" -d "$CORE" | grep -F 'libc++_shared.so'; then
  echo "melonDS must link libc++ statically" >&2
  exit 1
fi
DEST="$ROOT/android/app/src/main/jniLibs/arm64-v8a"
mkdir -p "$DEST"
cp "$CORE" "$DEST/libmelonds_libretro.so"
mkdir -p "$ROOT/android/app/src/main/assets/licenses"
cp "$SRC/LICENSE" "$ROOT/android/app/src/main/assets/licenses/melonds-LICENSE.txt"
cat > "$ROOT/android/app/src/main/assets/core-build-melonds.json" <<JSON
{"core":"melonds","revision":"$PIN","patches":["01-android-strerror.patch","02-fullpath.patch"]}
JSON
echo "melonDS arm64 core: $DEST/libmelonds_libretro.so"
