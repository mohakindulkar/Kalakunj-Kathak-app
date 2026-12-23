#!/bin/bash
# keep.sh <folder in the repo> <build output>: replaces the folder with the output's pictures (as webp) and APKs, and commits it.
set -e
shopt -s globstar nullglob
to=$1 from=$2
# A build that broke early made nothing; keep what is there.
found=("$from"/**/*.png "$from"/**/*.apk)
[ ${#found[@]} -gt 0 ] || exit 0
rm -rf "$to"; mkdir -p "$to"
for f in "$from"/**/*.png; do
  command -v cwebp >/dev/null || sudo apt-get install -y -q webp >/dev/null
  cwebp -quiet -q 78 "$f" -o "$to/$(basename "${f%.png}").webp"
done
for f in "$from"/**/*.apk; do cp "$f" "$to/"; done
git config user.name "github-actions[bot]"
git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
git add -A "$to"
git diff --cached --quiet && exit 0
git commit -qm "Refresh $to"
# Several jobs may be handing things back at once.
for i in 1 2 3 4 5 6 7 8; do git pull -q --rebase --autostash && git push -q && exit 0; sleep $((i * 3)); done
exit 1
