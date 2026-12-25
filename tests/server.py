#!/usr/bin/env python3
"""A server to test network code against. Everything is on 127.0.0.1 and nothing leaves this computer.

    tests/server.py                    prints one line of JSON with its ports and runs until it is stopped
    tests/server.py --tls CERT KEY     the same over TLS too, as "https" (PEM files)
    tests/server.py --until-eof        ends when its standard input does, so that it never outlives a test
    tests/server.py --log              prints every request to standard error

The ports:
    http, https    the paths below
    proxy          an HTTP proxy, for whole addresses and for CONNECT; names that end in .invalid lead to 127.0.0.1
    proxyauth      the same with a password: user "user", password "secret"
    socks          a SOCKS proxy, versions 4, 4a and 5
    silent         accepts and says nothing
    reset          accepts and resets
    nowhere        [address, port] where connecting takes for ever
    closed         nobody listens
    udp            sends every packet back

The paths (parameters after ?; every answer has a Content-Length and keeps the connection, unless it says otherwise):
    /echo                      the request as text
    /connection                which connection this is, and which request on it: "5 2"
    /seen?path=/x              how often this path was asked for
    /status/404?message=x      this status; 204 and 304 without a body
    /redirect/3?code=302       so many redirects, then /echo; /redirect-to?url=U&code=302
    /headers?a=b&c=d           answers with these headers
    /raw?b=...&close=1&ms=0    exactly these bytes (%0d%0a...), then closes, or after so long
    /at/N                      the first N bytes of a good answer, then closes
    /chunked?n=3&size=10       pieces, with extensions and trailers
    /slow?ms=500               waits before the answer; /slow-body?ms=500 between head and body
    /drip?n=10&ms=50           a piece now and then
    /big?n=1000000&chunked=0   so many bytes, which can be asked for in ranges; byte i is i * 7 + i / 256 mod 251
    /cut?n=100&at=50           promises more than it sends; /cut-chunk; /cut-gzip
    /gzip?chunked=1&all=1      compressed if the request allows it, or always; /bomb?mb=100
    /close                     no length: the body ends with the connection; /http10?keep=1
    /stale                     a good answer after which the connection is closed without a word
    /cookies/set?a=b           sets cookies; /cookies shows what came; /cookies/raw?c=a%3Db sends this text
    /basic-auth/user/secret    wants this name and password; /proxy-auth says 407
    /etag, /dates              answers 304 to If-None-Match "x"; headers with dates
    /early                     103 and 100 before the answer
    /upload                    how many bytes came, how, and their SHA-256
    /endless/KIND              headers, line, 1xx, body, chunks, extension, trailers, redirect
    /image.png?w=8&h=8         a picture; /page.html, /page2.html, /missing.html
    /ws?deflate=1&push=0       a WebSocket that sends everything back; close=1000 closes, ping=1 pings first
"""
import base64, gzip, hashlib, json, os, select, socket, ssl, struct, sys, threading, time, zlib
from urllib.parse import parse_qsl, unquote, unquote_plus, unquote_to_bytes

HOST = '127.0.0.1'
REASONS = {200: 'OK', 204: 'No Content', 206: 'Partial Content', 301: 'Moved Permanently', 302: 'Found', 303: 'See Other', 304: 'Not Modified', 307: 'Temporary Redirect', 308: 'Permanent Redirect', 400: 'Bad Request', 401: 'Unauthorized', 404: 'Not Found', 407: 'Proxy Authentication Required', 416: 'Range Not Satisfiable', 500: 'Internal Server Error', 502: 'Bad Gateway', 503: 'Service Unavailable'}
PAGE = '''<!DOCTYPE html><html><head><title>A test &amp; a page</title><style>p { color: red }</style><script>document.title = "never";</script></head>
<body><h1>Heading</h1><p>Some <b>bold</b> text and <a href="page2.html">the second page</a>.</p><p><a href="/redirect-to?url=/page2.html">A redirect</a>, <a href="/missing.html">nothing</a>, <a href="http://127.0.0.1:1/">nobody</a></p><img src="/image.png"></body></html>'''
PAGE2 = '<html><head><title>Second</title></head><body><p>The second page.</p><p><a href="page.html">Back to the first</a></p></body></html>'


def pattern(start, end):
    """The bytes of /big from start to end."""
    block = bytearray(end - start)
    at = start
    while at < end:
        high = at >> 8
        n = min(end, (high + 1) << 8) - at
        low = at & 255
        block[at - start:at - start + n] = ROWS[high % 251][low:low + n]
        at += n
    return bytes(block)


ROWS = [bytes(((high * 256 + low) * 7 + high) % 251 for low in range(256)) for high in range(251)]


def png(w, h):
    rows = b''.join(b'\0' + bytes(v for x in range(w) for v in (255 * x // max(w - 1, 1), 255 * y // max(h - 1, 1), 128)) for y in range(h))
    part = lambda kind, data: struct.pack('>I', len(data)) + kind + data + struct.pack('>I', zlib.crc32(kind + data))
    return b'\x89PNG\r\n\x1a\n' + part(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + part(b'IDAT', zlib.compress(rows)) + part(b'IEND', b'')


class Gone(Exception):
    """The client has closed the connection, or it is not worth going on with it."""


class Connection:
    count = 0
    seen = {}
    lock = threading.Lock()

    def __init__(self, sock, log):
        self.sock, self.log, self.buffer, self.requests = sock, log, b'', 0
        with Connection.lock:
            Connection.count += 1
            self.number = Connection.count

    # What comes in.

    def more(self):
        try:
            data = self.sock.recv(65536)
        except OSError:
            raise Gone()
        if not data:
            raise Gone()
        self.buffer += data

    def line(self):
        while b'\n' not in self.buffer:
            if len(self.buffer) > 1 << 20:
                raise Gone()
            self.more()
        line, self.buffer = self.buffer.split(b'\n', 1)
        return line.rstrip(b'\r')

    def take(self, n):
        while len(self.buffer) < n:
            self.more()
        data, self.buffer = self.buffer[:n], self.buffer[n:]
        return data

    def pieces(self):
        """The body of the request."""
        if self.header('transfer-encoding').lower() == 'chunked':
            while True:
                n = int(self.line().split(b';')[0], 16)
                if n == 0:
                    while self.line():
                        pass
                    return
                while n:
                    if not self.buffer:
                        self.more()
                    data = self.take(min(n, len(self.buffer)))
                    n -= len(data)
                    yield data
                self.line()
        left = int(self.header('content-length') or 0)
        while left:
            if not self.buffer:
                self.more()
            data = self.take(min(left, len(self.buffer)))
            left -= len(data)
            yield data

    def header(self, name):
        return next((v for k, v in self.headers if k.lower() == name), '')

    # What goes out.

    def send(self, data):
        try:
            self.sock.sendall(data)
        except OSError:
            raise Gone()

    def head(self, status, headers, version='1.1', reason=None):
        lines = ['HTTP/%s %d %s' % (version, status, REASONS.get(status, 'Status') if reason is None else reason)] + ['%s: %s' % h for h in headers]
        return ('\r\n'.join(lines) + '\r\n\r\n').encode('utf-8')

    def answer(self, body=b'', status=200, headers=(), kind='text/plain; charset=utf-8', reason=None):
        if isinstance(body, str):
            body = body.encode('utf-8')
        h = [] if status in (204, 304) else [('Content-Type', kind), ('Content-Length', len(body))]
        out = self.head(status, h + list(headers), reason=reason)
        self.send(out if self.method == 'HEAD' or status in (204, 304) else out + body)

    def chunk(self, data, extension=''):
        self.send(b'%x%s\r\n%s\r\n' % (len(data), extension.encode(), data))

    # The requests.

    def run(self):
        try:
            while True:
                line = self.line()
                if not line:
                    continue
                self.requests += 1
                first = line.decode('latin-1')
                self.method, self.target, _ = first.split(' ', 2)
                self.text, self.headers = [first], []
                while True:
                    line = self.line().decode('utf-8', 'replace')
                    if not line:
                        break
                    self.text.append(line)
                    name, _, value = line.partition(':')
                    self.headers.append((name, value.strip()))
                path, _, query = self.target.partition('?')
                self.query = dict(parse_qsl(query, keep_blank_values=True))
                self.raw = dict(p.partition('=')[::2] for p in query.split('&'))
                if self.log:
                    print('%d.%d %s' % (self.number, self.requests, first), file=sys.stderr, flush=True)
                with Connection.lock:
                    Connection.seen[path] = Connection.seen.get(path, 0) + 1
                if not self.handle(unquote(path)):
                    break
                if self.header('connection').lower() == 'close':
                    break
        except (Gone, ValueError, struct.error):
            pass
        finally:
            finish(self.sock)

    def number_of(self, name, default):
        return int(self.query.get(name, default))

    def handle(self, path):
        """Answer. True if the connection stays."""
        q, n = self.query, self.number_of
        if self.header('expect').lower() == '100-continue':
            self.send(b'HTTP/1.1 100 Continue\r\n\r\n')
        if path == '/ws':
            return self.websocket()
        if path == '/upload':
            started, size, sha, parts = time.time(), 0, hashlib.sha256(), 0
            for data in self.pieces():
                size += len(data)
                parts += 1
                sha.update(data)
            how = 'chunked' if self.header('transfer-encoding') else 'length' if self.header('content-length') else 'none'
            self.answer(json.dumps({'bytes': size, 'how': how, 'sha256': sha.hexdigest(), 'method': self.method}), kind='application/json')
            return True
        body = b''.join(self.pieces())
        part = path.split('/')[1:]
        if path == '/':
            self.answer(__doc__)
        elif path == '/echo':
            self.answer('\n'.join(self.text).encode('utf-8') + b'\n\n' + body)
        elif path == '/connection':
            self.answer('%d %d' % (self.number, self.requests))
        elif path == '/seen':
            self.answer(str(Connection.seen.get(q.get('path'), 0)))
        elif part[0] == 'status':
            self.answer('status ' + part[1], int(part[1]), reason=q.get('message'))
        elif part[0] == 'redirect':
            left = int(part[1])
            self.answer('redirect', n('code', 302), [('Location', '/redirect/%d?code=%d' % (left - 1, n('code', 302)) if left > 1 else '/echo')])
        elif path == '/redirect-to':
            self.answer('redirect', n('code', 302), [('Location', q['url'])])
        elif path == '/headers':
            self.answer('headers', headers=list(q.items()))
        elif path == '/raw':
            self.send(unquote_to_bytes(self.raw.get('b', '')))
            time.sleep(n('ms', 0) / 1000)
            return q.get('close', '1') != '1'
        elif part[0] == 'at':
            good = self.head(200, [('Content-Type', 'text/plain'), ('Transfer-Encoding', 'chunked')]) + b'5\r\nhello\r\n6;x=y\r\n world\r\n0\r\nTrailer: 1\r\n\r\n'
            self.send(good[:int(part[1])])
            return int(part[1]) >= len(good)
        elif path == '/chunked':
            self.send(self.head(200, [('Content-Type', 'text/plain'), ('Transfer-Encoding', 'chunked')]))
            for i in range(n('n', 3)):
                self.chunk(bytes([97 + i % 26]) * n('size', 10), ';name="a b"; x' if i % 2 else '')
            self.send(b'0\r\nTrailer: value\r\nOther: 1\r\n\r\n')
        elif path == '/slow':
            time.sleep(n('ms', 500) / 1000)
            self.answer('slow')
        elif path == '/slow-body':
            self.send(self.head(200, [('Content-Type', 'text/plain'), ('Content-Length', 9)]) + b'slow')
            time.sleep(n('ms', 500) / 1000)
            self.send(b' body')
        elif path == '/drip':
            self.send(self.head(200, [('Content-Type', 'text/plain'), ('Transfer-Encoding', 'chunked')]))
            for i in range(n('n', 10)):
                self.chunk(b'%d\n' % i)
                time.sleep(n('ms', 50) / 1000)
            self.send(b'0\r\n\r\n')
        elif path == '/big':
            self.big()
        elif path == '/cut':
            self.send(self.head(200, [('Content-Length', n('n', 100))]) + b'x' * n('at', 50))
            return False
        elif path == '/cut-chunk':
            self.send(self.head(200, [('Transfer-Encoding', 'chunked')]) + b'5\r\nhello\r\n64\r\nonly this')
            return False
        elif path == '/cut-gzip':
            data = gzip.compress(os.urandom(5000))
            self.send(self.head(200, [('Content-Encoding', 'gzip'), ('Content-Length', len(data) // 2)]) + data[:len(data) // 2])
        elif path == '/gzip':
            self.compressed(('gzip ' * 1000).encode())
        elif path == '/bomb':
            z = zlib.compressobj(9, zlib.DEFLATED, 31)
            self.send(self.head(200, [('Content-Encoding', 'gzip'), ('Transfer-Encoding', 'chunked')]))
            for _ in range(n('mb', 100)):
                data = z.compress(bytes(1 << 20))
                if data:
                    self.chunk(data)
            self.chunk(z.flush())
            self.send(b'0\r\n\r\n')
        elif path == '/close':
            self.send(self.head(200, [('Content-Type', 'text/plain')]) + b'until the end')
            return False
        elif path == '/http10':
            keep = [('Connection', 'keep-alive')] if q.get('keep') == '1' else []
            self.send(self.head(200, [('Content-Length', 3)] + keep, '1.0') + b'old')
            return bool(keep)
        elif path == '/stale':
            self.answer('stale')
            return False
        elif path == '/cookies/set':
            self.answer('set', headers=[('Set-Cookie', '%s=%s; Path=/' % c) for c in q.items()])
        elif path == '/cookies/raw':
            self.answer('set', headers=[('Set-Cookie', c) for c in [unquote_plus(v) for k, v in (p.partition('=')[::2] for p in self.target.partition('?')[2].split('&'))]])
        elif path == '/cookies':
            self.answer(' | '.join(v for k, v in self.headers if k.lower() == 'cookie'))
        elif part[0] == 'basic-auth':
            good = base64.b64encode((part[1] + ':' + part[2]).encode()).decode()
            if self.header('authorization') == 'Basic ' + good:
                self.answer('welcome ' + part[1])
            else:
                self.answer('who are you?', 401, [('WWW-Authenticate', 'Digest realm="other", nonce="1"'), ('WWW-Authenticate', 'Basic realm="test realm"')])
        elif path == '/proxy-auth':
            self.answer('no', 407, [('Proxy-Authenticate', 'Basic realm="proxy"')])
        elif path == '/etag':
            if self.header('if-none-match') == '"x"':
                self.answer(status=304, headers=[('ETag', '"x"')])
            else:
                self.answer('etag', headers=[('ETag', '"x"'), ('Cache-Control', 'max-age=60')])
        elif path == '/dates':
            self.answer('dates', headers=[('Date', 'Sun, 06 Nov 1994 08:49:37 GMT'), ('Last-Modified', 'Sunday, 06-Nov-94 08:49:37 GMT'), ('Expires', 'Sun Nov  6 08:49:37 1994'), ('Bad', 'yesterday')])
        elif path == '/early':
            self.send(b'HTTP/1.1 103 Early Hints\r\nLink: </a>\r\n\r\nHTTP/1.1 100 Continue\r\n\r\n')
            self.answer('at last')
        elif part[0] == 'endless':
            self.endless(part[1])
        elif path == '/image.png':
            self.answer(png(n('w', 8), n('h', 8)), kind='image/png')
        elif path == '/page.html':
            self.answer(PAGE, kind='text/html; charset=utf-8')
        elif path == '/page2.html':
            self.answer(PAGE2, kind='text/html')
        else:
            self.answer('<html><head><title>Nothing</title></head><body>There is no %s here.</body></html>' % path.replace('<', '&lt;'), 404, kind='text/html')
        return True

    def big(self):
        size = self.number_of('n', 1000000)
        start, end, status, headers = 0, size, 200, [('Accept-Ranges', 'bytes'), ('ETag', '"big-%d"' % size)]
        wanted = self.header('range')
        if wanted.startswith('bytes=') and ',' not in wanted and self.header('if-range') in ('', '"big-%d"' % size):
            a, _, b = wanted[6:].partition('-')
            start, end = (max(size - int(b), 0), size) if a == '' else (int(a), min(int(b) + 1, size) if b else size)
            if start >= size:
                return self.answer('', 416, [('Content-Range', 'bytes */%d' % size)])
            status = 206
            headers.append(('Content-Range', 'bytes %d-%d/%d' % (start, end - 1, size)))
        chunked = self.query.get('chunked') == '1'
        headers += [('Content-Type', 'application/octet-stream'), ('Transfer-Encoding', 'chunked') if chunked else ('Content-Length', end - start)]
        self.send(self.head(status, headers))
        if self.method == 'HEAD':
            return
        wait = self.number_of('ms', 0) / 1000
        # The pattern repeats after 251 rows, so one long piece is enough.
        cycle = 251 * 256
        block = pattern(0, cycle) * 2
        while start < end:
            k = min(cycle, end - start)
            data = block[start % cycle:start % cycle + k]
            self.chunk(data) if chunked else self.send(data)
            start += k
            if wait:
                time.sleep(wait)
        if chunked:
            self.send(b'0\r\n\r\n')

    def compressed(self, body):
        headers = [('Content-Type', 'text/plain'), ('Vary', 'Accept-Encoding')]
        if 'gzip' in self.header('accept-encoding') or self.query.get('all') == '1':
            body = gzip.compress(body)
            headers.append(('Content-Encoding', 'gzip'))
        if self.query.get('chunked') == '1':
            self.send(self.head(200, headers + [('Transfer-Encoding', 'chunked')]))
            for i in range(0, len(body), 20):
                self.chunk(body[i:i + 20])
            self.send(b'0\r\n\r\n')
        else:
            self.send(self.head(200, headers + [('Content-Length', len(body))]) + (b'' if self.method == 'HEAD' else body))

    def endless(self, kind):
        """Until the client has had enough."""
        ok = b'HTTP/1.1 200 OK\r\n'
        chunked = ok + b'Transfer-Encoding: chunked\r\n\r\n'
        if kind == 'redirect':
            return self.answer('again', 302, [('Location', '/endless/redirect')])
        first, again = {
            'headers': (ok, b'X-Header: ' + b'x' * 1000 + b'\r\n'), 'line': (ok + b'X-Line: ', b'x' * 1000), '1xx': (b'', b'HTTP/1.1 102 Processing\r\nA: ' + b'b' * 1000 + b'\r\n\r\n'), 'body': (ok + b'\r\n', b'x' * 1000),
            'chunks': (chunked, b'a\r\n0123456789\r\n'), 'extension': (chunked + b'1;', b'x' * 1000), 'trailers': (chunked + b'0\r\n', b'T: ' + b'x' * 1000 + b'\r\n'), 'digits': (chunked, b'0' * 1000),
        }[kind]
        self.send(first)
        while True:
            self.send(again * 16)

    # WebSocket, RFC 6455 and 7692.

    def websocket(self):
        key = self.header('sec-websocket-key')
        if 'websocket' not in self.header('upgrade').lower() or not key:
            self.answer('This is for WebSockets.', 400)
            return True
        out = [('Upgrade', 'websocket'), ('Connection', 'Upgrade'), ('Sec-WebSocket-Accept', base64.b64encode(hashlib.sha1((key + '258EAFA5-E914-47DA-95CA-C5AB0DC85B11').encode()).digest()).decode())]
        offers = [[p.strip() for p in o.split(';')] for o in self.header('sec-websocket-extensions').split(',')]
        offer = next((o for o in offers if o[0] == 'permessage-deflate'), None) if self.query.get('deflate', '1') == '1' else None
        fresh = {}
        if offer:
            names = [p.partition('=')[0] for p in offer[1:]]
            fresh = {side: side + '_no_context_takeover' in names for side in ('server', 'client')}
            out.append(('Sec-WebSocket-Extensions', '; '.join(['permessage-deflate'] + [side + '_no_context_takeover' for side in fresh if fresh[side]])))
        if self.header('sec-websocket-protocol'):
            out.append(('Sec-WebSocket-Protocol', self.header('sec-websocket-protocol').split(',')[0].strip()))
        self.send(self.head(101, out, reason='Switching Protocols'))
        deflate = zlib.compressobj(6, zlib.DEFLATED, -15)
        inflate = zlib.decompressobj(-15)

        def frame(opcode, data, compressed=False):
            nonlocal deflate
            if compressed:
                data = (deflate.compress(data) + deflate.flush(zlib.Z_SYNC_FLUSH))[:-4]
                if fresh['server']:
                    deflate = zlib.compressobj(6, zlib.DEFLATED, -15)
            n = len(data)
            size = bytes([n]) if n < 126 else b'\x7e' + struct.pack('>H', n) if n < 65536 else b'\x7f' + struct.pack('>Q', n)
            self.send(bytes([128 | (64 if compressed else 0) | opcode]) + size + data)

        if self.query.get('ping') == '1':
            frame(9, b'are you there')
        for i in range(self.number_of('push', 0)):
            frame(1, b'pushed %d' % i, bool(offer))
        if 'close' in self.query:
            frame(8, struct.pack('>H', self.number_of('close', 1000)) + b'as you wish')
        message, kind, packed = b'', 0, False
        while True:
            a, b = self.take(2)
            n = b & 127
            if n > 125:
                n = struct.unpack('>H', self.take(2))[0] if n == 126 else struct.unpack('>Q', self.take(8))[0]
            if not b & 128 or n > 64 << 20:
                frame(8, struct.pack('>H', 1002))
                return False
            mask = self.take(4)
            data = self.take(n)
            if n:
                data = (int.from_bytes(data, 'big') ^ int.from_bytes((mask * (n // 4 + 1))[:n], 'big')).to_bytes(n, 'big')
            opcode = a & 15
            if opcode == 8:
                if 'close' not in self.query:
                    frame(8, data)
                return False
            if opcode == 9:
                frame(10, data)
                continue
            if opcode == 10:
                continue
            if opcode:
                message, kind, packed = b'', opcode, bool(a & 64)
            message += data
            if a & 128:
                if packed:
                    message = inflate.decompress(message + b'\0\0\xff\xff')
                    if fresh['client']:
                        inflate = zlib.decompressobj(-15)
                frame(kind, message, bool(offer))


def finish(sock):
    """Close so that everything that was sent still arrives."""
    try:
        if not isinstance(sock, ssl.SSLSocket):
            sock.shutdown(socket.SHUT_WR)
            sock.settimeout(1)
            while sock.recv(65536):
                pass
    except OSError:
        pass
    sock.close()


def join(a, b):
    """Carry bytes both ways until one side has enough."""
    pairs = {a: b, b: a}
    try:
        while pairs:
            for s in select.select(list(pairs), [], [])[0]:
                data = s.recv(65536)
                if data:
                    (b if s is a else a).sendall(data)
                else:
                    (b if s is a else a).shutdown(socket.SHUT_WR)
                    del pairs[s]
    except OSError:
        pass
    a.close()
    b.close()


def reach(host, port):
    """Only this computer can be reached."""
    if host not in ('127.0.0.1', 'localhost', '::1') and not host.endswith('.invalid'):
        raise OSError('Only .invalid and 127.0.0.1')
    return socket.create_connection((HOST, int(port)), 5)


def proxy(password):
    def run(sock):
        try:
            sock.settimeout(30)
            while True:
                head = b''
                while b'\r\n\r\n' not in head:
                    data = sock.recv(65536)
                    if not data:
                        return sock.close()
                    head += data
                head, rest = head.split(b'\r\n\r\n', 1)
                lines = head.decode('latin-1').split('\r\n')
                method, target, _ = lines[0].split(' ')
                fields = {k.lower(): v.strip() for k, _, v in (x.partition(':') for x in lines[1:])}
                if not password or fields.get('proxy-authorization') == 'Basic ' + base64.b64encode(password.encode()).decode():
                    break
                # The body is not wanted, but the next request comes after it.
                left = int(fields.get('content-length', 0)) - len(rest)
                while left > 0:
                    left -= len(sock.recv(min(left, 65536)))
                sock.sendall(b'HTTP/1.1 407 Proxy Authentication Required\r\nProxy-Authenticate: Basic realm="proxy"\r\nContent-Length: 5\r\n\r\nwho?\n')
            sock.settimeout(None)
            if method == 'CONNECT':
                host, _, port = target.rpartition(':')
            else:
                host, _, path = target.partition('://')[2].partition('/')
                host, _, port = host.partition(':')
            try:
                there = reach(host.strip('[]'), port or 80)
            except (OSError, ValueError) as e:
                text = str(e).encode()
                sock.sendall(b'HTTP/1.1 502 Bad Gateway\r\nConnection: close\r\nContent-Length: %d\r\n\r\n%s' % (len(text), text))
                return finish(sock)
            if method == 'CONNECT':
                sock.sendall(b'HTTP/1.1 200 Connection established\r\n\r\n')
            else:
                keep = [x for x in lines[1:] if not x.lower().startswith('proxy-') and not x.lower().startswith('connection:')]
                there.sendall('\r\n'.join(['%s /%s HTTP/1.1' % (method, path)] + keep + ['Via: 1.1 test', 'Connection: close', '', '']).encode('latin-1'))
            there.sendall(rest)
            join(sock, there)
        except (OSError, ValueError):
            sock.close()
    return run


def socks(sock):
    def take(n):
        data = b''
        while len(data) < n:
            more = sock.recv(n - len(data))
            if not more:
                raise OSError()
            data += more
        return data

    def word():
        data = b''
        while not data.endswith(b'\0'):
            data += take(1)
        return data[:-1].decode()
    try:
        version = take(1)[0]
        if version == 4:
            _, port, address = struct.unpack('>BH4s', take(7))
            word()
            host = word() if address[:3] == b'\0\0\0' and address[3] else socket.inet_ntoa(address)
        else:
            take(take(1)[0])
            sock.sendall(b'\5\0')
            kind = take(4)[3]
            host = socket.inet_ntoa(take(4)) if kind == 1 else socket.inet_ntop(socket.AF_INET6, take(16)) if kind == 4 else take(take(1)[0]).decode()
            port = struct.unpack('>H', take(2))[0]
        try:
            there = reach(host, port)
        except OSError:
            sock.sendall(b'\0\x5b' + bytes(6) if version == 4 else b'\5\5\0\1' + bytes(6))
            return finish(sock)
        sock.sendall(b'\0\x5a' + bytes(6) if version == 4 else b'\5\0\0\1' + bytes(6))
        join(sock, there)
    except (OSError, ValueError):
        sock.close()


def reset(sock):
    sock.setsockopt(socket.SOL_SOCKET, socket.SO_LINGER, struct.pack('ii', 1, 0))
    sock.close()


def serve(run):
    """Listen, and give every connection a thread. The port."""
    s = socket.socket()
    s.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    s.bind((HOST, 0))
    s.listen(128)

    def loop():
        while True:
            c = s.accept()[0]
            c.setsockopt(socket.IPPROTO_TCP, socket.TCP_NODELAY, 1)
            threading.Thread(target=run, args=(c,), daemon=True).start()
    threading.Thread(target=loop, daemon=True).start()
    return s.getsockname()[1]


def udp():
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
    s.bind((HOST, 0))

    def loop():
        while True:
            data, sender = s.recvfrom(65535)
            s.sendto(data, sender)
    threading.Thread(target=loop, daemon=True).start()
    return s.getsockname()[1]


kept = []


def nowhere():
    if sys.platform == 'darwin':
        # Only 127.0.0.1 is an address of this computer. What is sent to its neighbours stays here and is lost.
        return ['127.0.0.2', 9]
    # Elsewhere they are all there, but a full queue lets nobody in.
    s = socket.socket()
    s.bind((HOST, 0))
    s.listen(0)
    kept.append(s)
    for _ in range(4):
        c = socket.socket()
        c.setblocking(False)
        c.connect_ex(s.getsockname())
        kept.append(c)
    return list(s.getsockname())


def closed():
    s = socket.socket()
    s.bind((HOST, 0))
    port = s.getsockname()[1]
    s.close()
    return port


def main(args):
    log = '--log' in args
    ports = {'http': serve(lambda c: Connection(c, log).run()), 'proxy': serve(proxy(None)), 'proxyauth': serve(proxy('user:secret')), 'socks': serve(socks), 'silent': serve(kept.append), 'reset': serve(reset), 'nowhere': nowhere(), 'closed': closed(), 'udp': udp()}
    if '--tls' in args:
        cert, key = args[args.index('--tls') + 1:][:2]
        context = ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
        context.load_cert_chain(cert, key)

        def secure(c):
            try:
                c = context.wrap_socket(c, server_side=True)
            except OSError:
                return c.close()
            Connection(c, log).run()
        ports['https'] = serve(secure)
    print(json.dumps(ports), flush=True)
    if '--until-eof' in args:
        sys.stdin.read()
    else:
        while True:
            time.sleep(3600)


if __name__ == '__main__':
    if '-h' in sys.argv or '--help' in sys.argv:
        print(__doc__)
    else:
        try:
            main(sys.argv[1:])
        except KeyboardInterrupt:
            pass
