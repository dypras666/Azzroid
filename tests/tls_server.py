#!/usr/bin/env python3
"""Servers that speak TLS with OpenSSL, for the test app "tls": each on a port of its own on 127.0.0.1, with the keys in tests/keys.

    tests/tls_server.py [--until-eof]     prints the ports as JSON

Every one answers HTTP: what it knows about the connection, as many bytes as asked for, or what it was sent."""
import hashlib, json, os, socket, ssl, sys, threading, time

KEYS = os.path.dirname(os.path.abspath(__file__)) + '/keys/'


def context(cert, versions=None, client=None, alpn=(), ciphers=None):
    c = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    c.load_cert_chain(KEYS + cert + '.pem', KEYS + cert + '.key.pem')
    if versions:
        c.minimum_version, c.maximum_version = versions
    if client is not None:
        c.verify_mode = client
        c.load_verify_locations(KEYS + 'ca.pem')
    if alpn:
        c.set_alpn_protocols(list(alpn))
    if ciphers:
        c.set_ciphers(ciphers)
    names = {}
    c.sni_callback = lambda s, name, _: names.__setitem__(s, name)
    c.names = names
    return c


def lines(f):
    head = []
    while True:
        s = f.readline().decode('latin-1').rstrip('\r\n')
        if not s:
            return head
        head.append(s)


def answer(s, c):
    f = s.makefile('rwb')
    while True:
        head = lines(f)
        if not head:
            break
        length = next((int(h.split(':')[1]) for h in head if h.lower().startswith('content-length:')), 0)
        body = f.read(length)
        path = head[0].split(' ')[1]
        if path.startswith('/bytes/'):
            out = bytes(range(251)) * (int(path[7:]) // 251 + 1)
            out = out[:int(path[7:])]
        elif path == '/upload':
            out = hashlib.sha256(body).hexdigest().encode()
        elif path == '/cut':
            f.write(b'HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nonly this')
            f.flush()
            socket.socket(fileno=s.detach()).close()  # without a goodbye
            return
        else:
            peer = s.getpeercert()
            out = json.dumps({'sni': c.names.get(s), 'version': s.version(), 'cipher': s.cipher()[0], 'alpn': s.selected_alpn_protocol(), 'resumed': s.session_reused, 'client': peer and peer['subject'][0][0][1]}).encode()
        f.write(b'HTTP/1.1 200 OK\r\nContent-Length: %d\r\n\r\n' % len(out) + out)
        f.flush()
        if 'connection: close' in [h.lower() for h in head]:
            break
    try:
        s.unwrap()
    except (OSError, ValueError):
        pass


def serve(c, how=answer):
    listener = socket.create_server(('127.0.0.1', 0), backlog=100)

    def one(s):
        try:
            s.settimeout(30)
            if c is None:
                how(s)
            else:
                with c.wrap_socket(s, server_side=True) as t:
                    how(t, c)
        except (OSError, ssl.SSLError):
            pass
        finally:
            s.close()

    def loop():
        while True:
            threading.Thread(target=one, args=(listener.accept()[0],), daemon=True).start()
    threading.Thread(target=loop, daemon=True).start()
    return listener.getsockname()[1]


def main():
    v = ssl.TLSVersion
    ports = {
        'good': serve(context('server', alpn=['h2', 'http/1.1'])), 'rsa': serve(context('rsa')),
        'tls12': serve(context('server', (v.TLSv1_2, v.TLSv1_2))), 'tls13': serve(context('server', (v.TLSv1_3, v.TLSv1_3))),
        'other': serve(context('other')), 'expired': serve(context('expired')), 'own': serve(context('own')),
        'want': serve(context('server', client=ssl.CERT_OPTIONAL)), 'need': serve(context('server', client=ssl.CERT_REQUIRED)), 'need12': serve(context('server', (v.TLSv1_2, v.TLSv1_2), client=ssl.CERT_REQUIRED)),
        'cbc': serve(context('server', (v.TLSv1_2, v.TLSv1_2), ciphers='ECDHE-ECDSA-AES128-SHA')),
        'silent': serve(None, lambda s: time.sleep(20)), 'gone': serve(None, lambda s: s.recv(100)),
        'plain': serve(None, lambda s: (s.recv(5000), s.sendall(b'HTTP/1.1 200 OK\r\nContent-Length: 5\r\nConnection: close\r\n\r\nplain'))),
    }
    print(json.dumps(ports), flush=True)
    if '--until-eof' in sys.argv:
        sys.stdin.read()
    else:
        threading.Event().wait()


main()
