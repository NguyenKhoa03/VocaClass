package vn.vocaclass.client.net;

import com.google.gson.JsonObject;
import vn.vocaclass.common.ApiEnvelope;
import vn.vocaclass.common.Protocol;
import vn.vocaclass.common.TlsSupport;

import javax.net.ssl.HttpsURLConnection;
import javax.net.ssl.SSLSocketFactory;
import java.io.IOException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Small Swing-client HTTPS transport with normal X.509 validation and optional exact-certificate pinning. */
public final class HttpsApiClient {
    private final String host;
    private final int port;
    private final SSLSocketFactory socketFactory;
    private final String pinnedCertificateSha256;

    public HttpsApiClient(String host, int port, SSLSocketFactory socketFactory) {
        this(host, port, socketFactory, null);
    }

    /** The pin is an exact public-certificate identity; the SSLContext still performs normal X.509 validation. */
    public HttpsApiClient(String host, int port, SSLSocketFactory socketFactory, String pinnedCertificateSha256) {
        this.host = host; this.port = port; this.socketFactory = socketFactory;
        this.pinnedCertificateSha256 = pinnedCertificateSha256 == null ? null : pinnedCertificateSha256.toLowerCase(java.util.Locale.ROOT);
    }

    public ApiEnvelope get(String path) throws IOException { return request("GET", path, null); }
    public ApiEnvelope post(String path, JsonObject body) throws IOException { return request("POST", path, body); }

    private ApiEnvelope request(String method, String path, JsonObject body) throws IOException {
        String urlHost = host.indexOf(':') >= 0 && !host.startsWith("[") ? "[" + host + "]" : host;
        URL url = new URL("https", urlHost, port, path);
        HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
        connection.setSSLSocketFactory(socketFactory);
        if (pinnedCertificateSha256 != null) connection.setHostnameVerifier((hostname, session) -> {
            try {
                java.security.cert.Certificate[] certificates = session.getPeerCertificates();
                return certificates.length > 0 && pinnedCertificateSha256.equals(TlsSupport.certificateFingerprint(certificates[0]));
            } catch (Exception invalidPeer) { return false; }
        });
        connection.setRequestMethod(method);
        connection.setConnectTimeout(5000);
        connection.setReadTimeout(8000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        if (body != null) {
            byte[] bytes = Protocol.GSON.toJson(body).getBytes(StandardCharsets.UTF_8);
            if (bytes.length > Protocol.MAX_FRAME_CHARS) throw new IOException("HTTPS request exceeds the configured size limit.");
            connection.setDoOutput(true);
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
            try (var output = connection.getOutputStream()) { output.write(bytes); }
        }
        try {
            int status = connection.getResponseCode();
            java.io.InputStream input;
            IOException responseFailure = null;
            try { input = connection.getInputStream(); }
            catch (IOException exception) { responseFailure = exception; input = connection.getErrorStream(); }
            if (input == null) throw new IOException("HTTPS server returned HTTP " + status + " without a response body.", responseFailure);
            java.io.InputStream responseStream = input;
            try (responseStream) {
                byte[] response = responseStream.readNBytes(Protocol.MAX_FRAME_CHARS + 1);
                if (response.length > Protocol.MAX_FRAME_CHARS) throw new IOException("HTTPS response exceeds the configured size limit.");
                ApiEnvelope envelope = Protocol.GSON.fromJson(new String(response, StandardCharsets.UTF_8), ApiEnvelope.class);
                if (envelope == null) throw new IOException("HTTPS server returned invalid JSON.");
                return envelope;
            }
        } finally { connection.disconnect(); }
    }
}
