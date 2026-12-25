#!/usr/bin/env python3
"""Run the test app "web" (OkHttp, Retrofit, WebSocket ...) against a server of this computer that speaks TLS and HTTP/2.
Usage: tests/web.py [PICTURE]    Needs tests/apps/build.sh web to have run, node, and openssl 3.4 or later.
Nothing leaves the computer: the servers listen on 127.0.0.1, with certificates made here for this one run."""
import json, os, re, subprocess, sys, tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
AZZROID = os.environ.get("AZZROID", f"{ROOT}/target/fast/azzroid")
APP = f"{ROOT}/tests/apps/out/web.apk"
EC = ["-newkey", "ec", "-pkeyopt", "ec_paramgen_curve:P-256"]


def certificate(d, name, key, *more):
    subprocess.run(["openssl", "req", "-x509", "-nodes", *key, "-keyout", f"{d}/{name}.key", "-out", f"{d}/{name}.pem", *more], check=True, capture_output=True)


def server_certificate(d, name, host, key=EC, *more):
    certificate(d, name, key, "-CA", f"{d}/ca.pem", "-CAkey", f"{d}/ca.key", "-subj", f"/CN={host}", "-addext", f"subjectAltName=DNS:{host}",
                "-addext", "basicConstraints=critical,CA:FALSE", *(more or ["-days", "30"]))


def main():
    with tempfile.TemporaryDirectory() as d:
        certificate(d, "ca", EC, "-subj", "/CN=Azzroid test authority", "-days", "30", "-addext", "keyUsage=critical,keyCertSign,cRLSign")
        server_certificate(d, "h2", "localhost", ["-newkey", "rsa:2048"])
        server_certificate(d, "other", "other.example")
        server_certificate(d, "expired", "localhost", EC, "-not_before", "20200101000000Z", "-not_after", "20210101000000Z")
        node = subprocess.Popen(["node", f"{ROOT}/tests/web.js", d, "h2", "other", "expired"], stdout=subprocess.PIPE, text=True)
        try:
            ports = json.loads(node.stdout.readline())
            files = f"{d}/data/id.azzura.test.web/data/files"
            os.makedirs(files)
            with open(f"{files}/ports.json", "w") as f:
                json.dump(ports, f)
            with open(f"{d}/ca.pem") as a, open(f"{files}/ca.pem", "w") as b:
                b.write(a.read())
            shot = [f"shot {os.path.abspath(sys.argv[1])}"] if len(sys.argv) > 1 else []
            p = subprocess.run([AZZROID, "--data", f"{d}/data", "--lang", "en", "--verbose", "--do", "; ".join([f"until {os.environ.get('LIMIT', 60000)} ticks", "tree", *shot]), APP], capture_output=True, text=True)
        finally:
            node.kill()
    print(p.stderr, end="", file=sys.stderr)
    text = "\n".join(re.findall(r'TextView [^"]*"(.*)"', p.stdout))
    print(text)
    sys.exit(0 if "CHECKS PASS" in text else 1)


if __name__ == "__main__":
    main()
