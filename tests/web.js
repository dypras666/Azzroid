// The servers that tests/web.py starts for the test app "web": TLS with HTTP/2 and HTTP/1.1.
//   node tests/web.js DIR    DIR has NAME.pem and NAME.key for each server; the ports are printed as JSON.
const http2 = require('http2'), fs = require('fs'), crypto = require('crypto')
const dir = process.argv[2]

function answer(q, a) {
  const u = new URL(q.url, 'https://localhost'), n = Number(u.searchParams.get('n') || 0)
  const send = (b, code = 200) => { a.writeHead(code, { 'content-type': 'text/plain', 'content-length': b.length }); a.end(b) }
  if (u.pathname === '/hello') send(Buffer.from(q.httpVersionMajor === 2 ? 'hello from h2' : 'hello from h1'))
  else if (u.pathname === '/slow') setTimeout(() => send(Buffer.from('slow')), Number(u.searchParams.get('ms')))
  // The same bytes as the app's class Pattern.
  else if (u.pathname === '/big') { const b = Buffer.alloc(n); for (let i = 0; i < n; i++) b[i] = i * 31 + (i >> 8); send(b) }
  else if (u.pathname === '/upload') {
    const h = crypto.createHash('sha256'); let size = 0
    q.on('data', d => { h.update(d); size += d.length })
    q.on('end', () => send(Buffer.from(size + ' ' + h.digest('hex').slice(0, 12))))
  } else send(Buffer.from('nothing here'), 404)
}

const ports = {}, names = process.argv.slice(3)
let left = names.length
for (const name of names) {
  const s = http2.createSecureServer({ allowHTTP1: true, key: fs.readFileSync(`${dir}/${name}.key`), cert: fs.readFileSync(`${dir}/${name}.pem`) }, answer)
  s.on('sessionError', () => {}); s.on('error', e => { console.error(e); process.exit(1) })
  s.listen(0, '127.0.0.1', () => { ports[name] = s.address().port; if (--left === 0) console.log(JSON.stringify(ports)) })
}
