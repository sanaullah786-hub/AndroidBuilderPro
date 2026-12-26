package com.androidbuilderpro;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

/** Minimal blocking HTTP client (call from a background thread only). */
public final class Net {

    public static final class Response {
        public int code;
        public String body = "";
    }

    private Net() {
    }

    public static Response request(String method, String url, Map<String, String> headers, String body, int timeoutMs)
            throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        Tls12.apply(c);
        try {
            c.setRequestMethod(method);
            c.setConnectTimeout(timeoutMs);
            c.setReadTimeout(timeoutMs);
            c.setRequestProperty("Accept", "application/json");
            if (headers != null) {
                for (Map.Entry<String, String> e : headers.entrySet()) c.setRequestProperty(e.getKey(), e.getValue());
            }
            if (body != null) {
                c.setDoOutput(true);
                byte[] data = body.getBytes(FileUtil.UTF8);
                c.setFixedLengthStreamingMode(data.length);
                OutputStream o = c.getOutputStream();
                try {
                    o.write(data);
                } finally {
                    FileUtil.close(o);
                }
            }
            Response r = new Response();
            r.code = c.getResponseCode();
            InputStream in = r.code >= 400 ? c.getErrorStream() : c.getInputStream();
            if (in != null) {
                try {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    int total = 0;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        if (total > 4 * 1024 * 1024) throw new IOException("Response too large");
                        out.write(buf, 0, n);
                    }
                    r.body = new String(out.toByteArray(), FileUtil.UTF8);
                } finally {
                    FileUtil.close(in);
                }
            }
            return r;
        } finally {
            c.disconnect();
        }
    }

    /**
     * Downloads url into dest. Redirects are followed manually (up to 5) and the Authorization header is only sent to
     * the original host, so a token is never leaked to a storage/CDN host (GitHub artifact downloads redirect).
     */
    public static void download(String url, Map<String, String> headers, java.io.File dest, long maxBytes) throws IOException {
        String cur = url;
        URL first = new URL(url);
        String firstHost = first.getHost().toLowerCase(java.util.Locale.US) + ":" + first.getPort();
        for (int hop = 0; hop < 6; hop++) {
            HttpURLConnection c = (HttpURLConnection) new URL(cur).openConnection();
            Tls12.apply(c);
            try {
                c.setInstanceFollowRedirects(false);
                c.setConnectTimeout(20000);
                c.setReadTimeout(60000);
                URL cu = new URL(cur);
                boolean same = (cu.getHost().toLowerCase(java.util.Locale.US) + ":" + cu.getPort()).equals(firstHost)
                        && cu.getProtocol().equals(first.getProtocol());
                if (headers != null) {
                    for (Map.Entry<String, String> e : headers.entrySet()) {
                        if (!same && e.getKey().equalsIgnoreCase("Authorization")) continue;
                        c.setRequestProperty(e.getKey(), e.getValue());
                    }
                }
                int code = c.getResponseCode();
                if (code >= 300 && code < 400) {
                    String loc = c.getHeaderField("Location");
                    if (loc == null) throw new IOException("Redirect without Location (HTTP " + code + ")");
                    cur = new URL(new URL(cur), loc).toString();
                    continue;
                }
                if (code >= 400) throw new IOException("Download failed: HTTP " + code);
                InputStream in = c.getInputStream();
                java.io.File tmp = new java.io.File(dest.getPath() + ".part");
                java.io.FileOutputStream out = new java.io.FileOutputStream(tmp);
                try {
                    byte[] buf = new byte[16384];
                    long total = 0;
                    int n;
                    while ((n = in.read(buf)) != -1) {
                        total += n;
                        if (total > maxBytes) throw new IOException("Download too large");
                        out.write(buf, 0, n);
                    }
                } finally {
                    FileUtil.close(in);
                    FileUtil.close(out);
                }
                if (dest.exists() && !dest.delete()) throw new IOException("Cannot replace " + dest.getName());
                if (!tmp.renameTo(dest)) throw new IOException("Cannot save " + dest.getName());
                return;
            } finally {
                c.disconnect();
            }
        }
        throw new IOException("Too many redirects");
    }
}
