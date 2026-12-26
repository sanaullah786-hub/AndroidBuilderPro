package com.androidbuilderpro;

import android.os.Build;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Socket;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.SSLSocketFactory;

/**
 * Android 4.1-4.4 (API 16-20) supports TLS 1.2 but leaves it disabled by default. GitHub and most AI APIs require it,
 * so on those versions HTTPS connections get a socket factory that enables it explicitly.
 */
final class Tls12 {

    private static SSLSocketFactory factory;

    private Tls12() {
    }

    static void apply(HttpURLConnection c) {
        if (Build.VERSION.SDK_INT >= 21 || !(c instanceof HttpsURLConnection)) return;
        try {
            if (factory == null) {
                SSLContext ctx = SSLContext.getInstance("TLSv1.2");
                ctx.init(null, null, null);
                factory = new Enabling(ctx.getSocketFactory());
            }
            ((HttpsURLConnection) c).setSSLSocketFactory(factory);
        } catch (Exception ignored) {
            // API 14/15 have no TLS 1.2; the connection falls back to the platform default.
        }
    }

    private static final class Enabling extends SSLSocketFactory {
        private final SSLSocketFactory d;

        Enabling(SSLSocketFactory d) {
            this.d = d;
        }

        private Socket fix(Socket s) {
            if (s instanceof SSLSocket) ((SSLSocket) s).setEnabledProtocols(new String[]{"TLSv1.2", "TLSv1.1", "TLSv1"});
            return s;
        }

        public String[] getDefaultCipherSuites() { return d.getDefaultCipherSuites(); }

        public String[] getSupportedCipherSuites() { return d.getSupportedCipherSuites(); }

        public Socket createSocket(Socket s, String host, int port, boolean auto) throws IOException {
            return fix(d.createSocket(s, host, port, auto));
        }

        public Socket createSocket(String host, int port) throws IOException {
            return fix(d.createSocket(host, port));
        }

        public Socket createSocket(String host, int port, InetAddress la, int lp) throws IOException {
            return fix(d.createSocket(host, port, la, lp));
        }

        public Socket createSocket(InetAddress host, int port) throws IOException {
            return fix(d.createSocket(host, port));
        }

        public Socket createSocket(InetAddress a, int port, InetAddress la, int lp) throws IOException {
            return fix(d.createSocket(a, port, la, lp));
        }
    }
}
