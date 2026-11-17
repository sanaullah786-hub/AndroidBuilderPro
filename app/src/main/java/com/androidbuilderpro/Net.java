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
}
