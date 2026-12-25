package id.azzura.test.pages;

import java.io.*;
import java.net.*;
import java.security.*;
import java.security.cert.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.*;
import javax.net.ssl.*;

/** A web server on this computer. What is asked of it says what it answers: /to?ADDRESS leads there, /html?TEXT is a page. */
final class Server {
    final ServerSocket socket = new ServerSocket(0, 20, InetAddress.getByName("127.0.0.1"));
    /** The requests, each with its headers. */
    final List<String> asked = Collections.synchronizedList(new ArrayList<>());
    /** What new connections are encrypted with; null for none. */
    volatile SSLContext tls;

    Server(SSLContext tls) throws IOException {
        this.tls = tls;
        Thread t = new Thread(() -> { while (true) try { Socket s = socket.accept(); Thread u = new Thread(() -> { try (Socket c = secure(s)) { while (answer(c)); } catch (IOException e) { } }); u.setDaemon(true); u.start(); } catch (IOException e) { return; } });
        t.setDaemon(true);
        t.start();
    }
    String at(String host, String path) { return (tls == null ? "http://" : "https://") + host + ":" + socket.getLocalPort() + path; }
    private Socket secure(Socket s) throws IOException {
        if (tls == null) return s;
        SSLSocket t = (SSLSocket) tls.getSocketFactory().createSocket(s, "localhost", s.getPort(), true);
        t.setUseClientMode(false);
        return t;
    }
    private boolean answer(Socket s) throws IOException {
        StringBuilder b = new StringBuilder();
        InputStream in = s.getInputStream();
        for (int c; b.indexOf("\r\n\r\n") < 0; b.append((char) c)) if ((c = in.read()) < 0) return false;
        asked.add(b.toString());
        String path = b.substring(b.indexOf(" ") + 1, b.indexOf(" HTTP")), say = path.indexOf('?') < 0 ? "" : URLDecoder.decode(path.substring(path.indexOf('?') + 1), "UTF-8");
        byte[] body = (path.startsWith("/html?") ? say : "<title>" + path + "</title><p>text").getBytes("UTF-8");
        String head = path.startsWith("/to?") ? "HTTP/1.1 302 Found\r\nLocation: " + say : "HTTP/1.1 200 OK\r\nContent-Type: text/html";
        s.getOutputStream().write((head + "\r\nContent-Length: " + body.length + "\r\n\r\n").getBytes("UTF-8"));
        s.getOutputStream().write(body);
        return true;
    }

    /** With the certificates in one file and the key in another. */
    static SSLContext with(InputStream chain, InputStream key) throws Exception {
        java.security.cert.Certificate[] c = CertificateFactory.getInstance("X.509").generateCertificates(chain).toArray(new java.security.cert.Certificate[0]);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        for (int x; (x = key.read()) >= 0; ) b.write(x);
        KeyStore k = KeyStore.getInstance(KeyStore.getDefaultType());
        k.load(null, null);
        k.setKeyEntry("key", KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(b.toByteArray())), new char[0], c);
        KeyManagerFactory f = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        f.init(k, new char[0]);
        SSLContext x = SSLContext.getInstance("TLS");
        x.init(f.getKeyManagers(), null, null);
        return x;
    }
}
