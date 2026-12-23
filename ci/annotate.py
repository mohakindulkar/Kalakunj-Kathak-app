"""Turns a failed Gradle log into check annotations, so the cause shows on the commit itself."""
import re, sys

log = open(sys.argv[1], errors="replace").read()
lines = log.splitlines()
errors = [l for l in lines if re.match(r"^(e: |.*error: |ERROR:|AAPT:)", l)]
if not errors:
    keep = [i for i, l in enumerate(lines) if re.search(r"What went wrong|FAILED|Exception|Error:|AssertionError", l)]
    seen = sorted({j for i in keep for j in range(i, min(i + 6, len(lines)))})
    errors = [lines[j] for j in seen]
errors = [e.replace("file:///home/runner/work/", "")[:400] for e in dict.fromkeys(errors)] or lines[-60:]
chunk, size = [], 0
out = []
for e in errors:
    if size + len(e) > 3500:
        out.append(chunk); chunk, size = [], 0
    chunk.append(e); size += len(e) + 1
out.append(chunk)
for c in out[:9]:
    body = "\n".join(c).replace("%", "%25").replace("\r", "").replace("\n", "%0A")
    print(f"::error title={len(errors)} problems::{body}")
