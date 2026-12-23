#!/usr/bin/env python3
"""Writes values/strings.xml and values-mr/strings.xml from strings.txt, and checks the code's keys against it."""
import pathlib, re, sys
root = pathlib.Path(__file__).resolve().parent.parent
main = root / "app/src/main"

def esc(t):
    # Always %s, even for numbers: %d would turn into Devanagari digits in Marathi while amounts and
    # dates stay in Latin ones.
    t = re.sub(r"\{(\d)([sd])\}", r"%\1$s", t.replace("%", "%%") if re.search(r"\{\d[sd]\}", t) else t)
    return t.replace("&", "&amp;").replace("<", "&lt;").replace("'", r"\'").replace('"', r"\"")

rows, plurals = {}, {}
for n, line in enumerate((root / "ci/strings.txt").read_text().splitlines(), 1):
    if not line.strip() or line.startswith("#"): continue
    parts = [p.strip() for p in line.split(" | ")]
    if len(parts) != 3 or not all(parts): sys.exit(f"strings.txt:{n}: want key | English | Marathi: {line}")
    key, en, mr = parts
    a, b = (sorted(re.findall(r"\{\d[sd]\}", t)) for t in (en, mr))
    if set(b) - set(a): sys.exit(f"strings.txt:{n}: Marathi uses a value English lacks: {key}")
    if a != b and "#" not in key: sys.exit(f"strings.txt:{n}: values differ: {key}")
    if "#" in key:
        k, q = key.split("#"); plurals.setdefault(k, {})[q] = (en, mr)
    elif key in rows: sys.exit(f"strings.txt:{n}: twice: {key}")
    else: rows[key] = (en, mr)

used = {"string": set(), "plurals": set()}
for f in list(main.rglob("*.kt")) + list(main.rglob("*.xml")):
    if f.name == "strings.xml": continue
    for kind, k in re.findall(r"R\.(string|plurals)\.(\w+)|@string/(\w+)", f.read_text()) and [(m[0] or "string", m[1] or m[2]) for m in re.findall(r"R\.(string|plurals)\.(\w+)|@string/(\w+)", f.read_text())]:
        used[kind].add(k)
missing = sorted(used["string"] - rows.keys()) + sorted(used["plurals"] - plurals.keys())
unused = sorted((rows.keys() - used["string"]) | (plurals.keys() - used["plurals"]))
if unused: print("unused:", " ".join(unused))
if missing: sys.exit("missing: " + " ".join(missing))

for i, d in enumerate(("values", "values-mr")):
    out = ['<?xml version="1.0" encoding="utf-8"?>', "<!-- Written by ci/strings.py from ci/strings.txt. Edit that file. -->", "<resources>"]
    out += [f'    <string name="{k}">{esc(v[i])}</string>' for k, v in rows.items()]
    for k, q in plurals.items():
        out.append(f'    <plurals name="{k}">')
        out += [f'        <item quantity="{n}">{esc(v[i])}</item>' for n, v in q.items()]
        out.append("    </plurals>")
    out.append("</resources>")
    (main / "res" / d).mkdir(parents=True, exist_ok=True)
    (main / "res" / d / "strings.xml").write_text("\n".join(out) + "\n")
print(len(rows), "strings,", len(plurals), "plurals")
