#!/usr/bin/env python3
"""Pack the time zone tables of this computer into assets/zones.z, for src/rt/zones.rs.

    python3 tools/zones.py [/usr/share/zoneinfo]

What is packed: for each table the length of its names (2 bytes, the lowest first), the names with a space between
them, the length of the table (4 bytes) and the table: the 64-bit part of a TZif file, as RFC 8536 describes it.
"""
import os, struct, sys, zlib

root = sys.argv[1] if len(sys.argv) > 1 else '/usr/share/zoneinfo'
tables = {}
for folder, folders, files in os.walk(root):
    folders[:] = [d for d in folders if d not in ('posix', 'right')]
    for f in files:
        path = os.path.join(folder, f)
        name = os.path.relpath(path, root)
        data = open(path, 'rb').read()
        if data[:4] != b'TZif' or name in ('localtime', 'posixrules', 'Factory'): continue
        utc, std, leap, times, kinds, chars = struct.unpack('>6l', data[20:44])
        tables.setdefault(data[44 + times * 5 + kinds * 6 + chars + leap * 8 + std + utc:], []).append(name)
out = b''
for table, names in sorted(tables.items(), key=lambda t: min(t[1])):
    n = ' '.join(sorted(names)).encode()
    out += struct.pack('<H', len(n)) + n + struct.pack('<L', len(table)) + table
packed = zlib.compress(out, 9)
target = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', 'assets', 'zones.z')
open(target, 'wb').write(packed)
print(f'{sum(map(len, tables.values()))} zones in {len(tables)} tables, {len(out)} bytes, packed {len(packed)}')
