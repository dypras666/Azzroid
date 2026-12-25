#!/usr/bin/env python3
"""Writes assets/suffixes.gz: the names below which everybody can have one, for src/net/suffix.rs.

    python3 tools/suffixes.py public_suffix_list.dat

The list comes from https://publicsuffix.org/list/public_suffix_list.dat and is under the Mozilla Public License 2.0.
Here it is without its comments, with all names in ASCII and sorted.
"""
import gzip, pathlib, sys

names = set()
for line in pathlib.Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
    line = line.split()[0] if line.strip() else ""
    if not line or line.startswith("//"): continue
    mark = "!" if line[0] == "!" else ""
    names.add(mark + ".".join(p if p == "*" else p.encode("idna").decode() for p in line[len(mark):].lower().split(".")))
# A single name is always one of them.
text = "\n".join(sorted(n for n in names if "." in n))
out = pathlib.Path(__file__).resolve().parent.parent / "assets" / "suffixes.gz"
out.write_bytes(gzip.compress(text.encode(), 9, mtime=0))
print(len(names), "names,", out.stat().st_size, "bytes")
