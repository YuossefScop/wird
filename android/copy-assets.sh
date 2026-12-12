#!/bin/bash
# ينقل الواجهة والأصوات من مجلد بناء الويب إلى assets/ قبل البناء.
# الاستخدام: ./copy-assets.sh /path/to/web-build
set -e
SRC="${1:?pass the web build folder, e.g. ./copy-assets.sh ../web}"
HERE="$(cd "$(dirname "$0")" && pwd)"
DST="$HERE/assets"

if [ ! -f "$SRC/index.html" ]; then
  echo "index.html not found in $SRC"
  exit 1
fi

mkdir -p "$DST"
rm -rf "$DST"/*
cp "$SRC/index.html" "$DST/"
for f in manifest.webmanifest sw.js; do
  [ -f "$SRC/$f" ] && cp "$SRC/$f" "$DST/"
done
for d in icons fonts bg audio adhan ibtihat rare; do
  if [ -d "$SRC/$d" ]; then
    cp -r "$SRC/$d" "$DST/$d"
  fi
done

echo "assets ready in $DST"
du -sh "$DST"
