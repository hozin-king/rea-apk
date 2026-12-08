#!/bin/bash
# Vendor rea-agents into app/src/main/assets/rea (CI step).
#
# Usage: vendor-rea.sh <rea-agents-dir> [dest]
#   <rea-agents-dir>  installed rea-agents package dir
#                     (e.g. /tmp/rea-pkg/node_modules/rea-agents after
#                      `npm install --prefix /tmp/rea-pkg rea-agents@7.0.0`)
#   [dest]            default: app/src/main/assets/rea
#
# What is kept: package.json, scripts/, dist/, skills/, assets/,
# bridge/, mcp.json, LICENSE — the compiled CLI plus its runtime deps.
#
# What is pruned (cannot run on Android arm64, only bloats the APK):
#   - node_modules/frida (113 MB): live instrumentation, needs a
#     frida-server on the target device; dynamically imported only.
#   - node_modules/playwright-core (14 MB): browser capture needs a
#     desktop browser binary that does not exist on Android.
#   - win32/darwin/linux-x64/musl native prebuilds in @lydell/node-pty
#     and @napi-rs/lzma (keeps linux-arm64-gnu only).
#
# Verified 2026-12-08 on the installed 7.0.0 package: pruned copy is
# 177 MB (from 336 MB) and still runs `rea --version`, `rea doctor`,
# and `rea extract-artifact` on a real APK.
set -e
SRC="${1:?usage: vendor-rea.sh <rea-agents-dir> [dest]}"
DST="${2:-app/src/main/assets/rea}"
# DST relatif harus dimutlakkan sebelum cd ke $SRC/node_modules di bawah,
# kalau tidak cp/du/find sesudah cd resolve dari direktori yang salah.
case "$DST" in /*) ;; *) DST="$PWD/$DST" ;; esac
rm -rf "$DST" && mkdir -p "$DST"
cp "$SRC/package.json" "$DST/"
cp -r "$SRC/scripts" "$DST/"
cp -r "$SRC/dist" "$DST/"
cp -r "$SRC/skills" "$DST/"
cp -r "$SRC/assets" "$DST/"
cp -r "$SRC/bridge" "$DST/"
cp "$SRC/mcp.json" "$DST/" 2>/dev/null || true
cp "$SRC/LICENSE" "$DST/" 2>/dev/null || true
mkdir -p "$DST/node_modules"
cd "$SRC/node_modules"
for d in */; do
  case "$d" in
    frida/|playwright-core/) continue ;;
  esac
  [ -d "$d" ] && cp -r "$d" "$DST/node_modules/" 2>/dev/null || true
done
find "$DST/node_modules/@lydell" "$DST/node_modules/@napi-rs" -maxdepth 1 -type d \
  \( -iname "*win32*" -o -iname "*darwin*" -o -iname "*linux-x64*" -o -iname "*musl*" \) \
  -exec rm -rf {} + 2>/dev/null || true
du -sh "$DST"
echo "VENDOR_OK"
