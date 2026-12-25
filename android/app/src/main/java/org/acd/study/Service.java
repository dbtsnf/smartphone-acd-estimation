package org.acd.study;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class Service {
    static boolean configured(String address, String token) {
        try {
            URI uri = new URI(address);
            return "https".equals(uri.getScheme()) && uri.getHost() != null
                    && uri.getUserInfo() == null && uri.getQuery() == null && uri.getFragment() == null
                    && uri.getRawPath().endsWith("/v1/estimate") && uri.getPort() <= 65535
                    && token.matches("[!-~]{1,4096}");
        } catch (URISyntaxException e) { return false; }
    }

    private static void text(OutputStream out, String value) throws IOException {
        out.write(value.getBytes(StandardCharsets.UTF_8));
    }

    static void multipart(OutputStream out, String boundary, String eye, byte[] front, byte[] side)
            throws IOException {
        if (!"left".equals(eye) && !"right".equals(eye)) throw new IllegalArgumentException();
        String prefix = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"";
        text(out, prefix + "eye\"\r\n\r\n" + eye + "\r\n");
        for (String view : new String[]{"front", "side"}) {
            text(out, prefix + view + "\"; filename=\"" + view
                    + ".jpg\"\r\nContent-Type: image/jpeg\r\n\r\n");
            out.write("front".equals(view) ? front : side);
            text(out, "\r\n");
        }
        text(out, "--" + boundary + "--\r\n");
    }

    static JSONObject send(String address, String token, String eye, byte[] front, byte[] side)
            throws IOException, JSONException {
        if (!configured(address, token)) throw new IllegalArgumentException();
        String boundary = UUID.randomUUID().toString();
        HttpsURLConnection request = (HttpsURLConnection)new URL(address).openConnection();
        try {
            request.setConnectTimeout(12000);
            request.setReadTimeout(35000);
            request.setDoOutput(true);
            request.setRequestMethod("POST");
            request.setInstanceFollowRedirects(false);
            request.setUseCaches(false);
            request.setChunkedStreamingMode(16384);
            request.setRequestProperty("Authorization", "Bearer " + token);
            request.setRequestProperty("Content-Type", "multipart/form-data; boundary=" + boundary);
            try (OutputStream out = request.getOutputStream()) {
                multipart(out, boundary, eye, front, side);
            }
            int code = request.getResponseCode();
            if (code == 401 || code == 403) throw new SecurityException();
            if (code != 200) throw new IOException();
            try (InputStream in = request.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[4096];
                for (int n; (n = in.read(buffer)) != -1;) {
                    if (bytes.size() + n > 32768) throw new IOException();
                    bytes.write(buffer, 0, n);
                }
                return new JSONObject(bytes.toString("UTF-8"));
            }
        } finally { request.disconnect(); }
    }
}
