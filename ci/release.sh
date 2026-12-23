#!/bin/bash
# release.sh <unsigned.apk> <avartan-release.jks> <file holding its password> "What changed" ["More" ...]
# Signs a build and puts it in dist/ with the version.json that the update button reads.
# Needs zipalign and apksigner (Android build-tools).
set -euo pipefail
cd "$(dirname "$0")/.."
in=$1 key=$2 pass=$3; shift 3
mkdir -p dist
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
zipalign -p -f 4 "$in" "$tmp/a.apk"
apksigner sign --ks "$key" --ks-key-alias avartan --ks-pass "file:$pass" --out "$tmp/Avartan.apk" "$tmp/a.apk"
apksigner verify --min-sdk-version 26 "$tmp/Avartan.apk"
mv "$tmp/Avartan.apk" dist/Avartan.apk
python3 - "$@" <<'P'
import json, os, re, sys
g = open("app/build.gradle.kts").read()
json.dump({
    "versionCode": int(re.search(r"versionCode = (\d+)", g)[1]),
    "versionName": re.search(r'versionName = "([^"]+)"', g)[1],
    "sizeBytes": os.path.getsize("dist/Avartan.apk"),
    "changes": sys.argv[1:],
}, open("dist/version.json", "w"), ensure_ascii=False, indent=2)
P
cat dist/version.json
