#!/usr/bin/env python3
"""Writes assets/roots.der: the certificates of the authorities that Mozilla trusts, one after the other.

The crate webpki-roots has only names and keys as data, which is enough to check a chain. Apps may ask for the
certificates themselves, and the crate has them in the comments of its source. After an update of the crate:

    tools/roots.py ~/.cargo/registry/src/*/webpki-roots-VERSION/src/lib.rs

A test in src/net/x509.rs says when the two do not fit together."""
import base64, pathlib, re, sys

text = pathlib.Path(sys.argv[1]).read_text()
found = re.findall(r"-----BEGIN CERTIFICATE-----(.*?)-----END CERTIFICATE-----", text, re.S)
der = [base64.b64decode(re.sub(r"[\s*]", "", c), validate=True) for c in found]
out = pathlib.Path(__file__).resolve().parent.parent / "assets" / "roots.der"
out.write_bytes(b"".join(der))
print(f"{len(der)} certificates, {out.stat().st_size} bytes")
