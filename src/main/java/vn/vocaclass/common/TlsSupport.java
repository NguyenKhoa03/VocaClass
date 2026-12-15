package vn.vocaclass.common;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.cert.Certificate;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.HexFormat;
import java.util.Enumeration;

/** Loads explicit Server PKCS12 material and strict Client certificate pins; no trust-all manager is used. */
public final class TlsSupport {
    private TlsSupport() { }

    public static SSLContext serverContext(Path keyStorePath, char[] password) throws Exception {
        KeyStore keyStore = load(keyStorePath, password);
        KeyManagerFactory keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(keyStore, password);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(keys.getKeyManagers(), null, null);
        return context;
    }

    /** Returns the public leaf certificate fingerprint from the Server's private keystore. */
    public static String serverCertificateFingerprint(Path keyStorePath, char[] password) throws Exception {
        KeyStore keyStore = load(keyStorePath, password);
        Enumeration<String> aliases = keyStore.aliases();
        while (aliases.hasMoreElements()) {
            Certificate certificate = keyStore.getCertificate(aliases.nextElement());
            if (certificate != null) return certificateFingerprint(certificate);
        }
        throw new IllegalArgumentException("Server keystore does not contain a public certificate.");
    }

    public static SSLContext clientContext(Path trustStorePath, char[] password) throws Exception {
        KeyStore trustStore = load(trustStorePath, password);
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trustStore);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context;
    }

    /** Builds a strict, certificate-pinned client context from a public X.509 certificate bundled in the app. */
    public static SSLContext clientContextFromCertificateResource(String resourcePath) throws Exception {
        X509Certificate certificate = certificateFromResource(resourcePath);
        certificate.checkValidity();
        KeyStore trustStore = KeyStore.getInstance("PKCS12");
        trustStore.load(null, null);
        trustStore.setCertificateEntry("vocaclass-server", certificate);
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trustStore);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context;
    }

    public static String certificateFingerprintFromResource(String resourcePath) throws Exception {
        return certificateFingerprint(certificateFromResource(resourcePath));
    }

    public static String certificateFingerprint(Certificate certificate) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(certificate.getEncoded());
        return HexFormat.of().formatHex(digest);
    }

    private static X509Certificate certificateFromResource(String resourcePath) throws Exception {
        if (resourcePath == null || !resourcePath.startsWith("/"))
            throw new IllegalArgumentException("TLS certificate resource must use an absolute classpath path.");
        try (InputStream input = TlsSupport.class.getResourceAsStream(resourcePath)) {
            if (input == null) throw new IllegalArgumentException("TLS certificate resource not found in application: " + resourcePath);
            byte[] encoded = input.readAllBytes();
            Certificate parsed = CertificateFactory.getInstance("X.509")
                    .generateCertificate(new ByteArrayInputStream(encoded));
            if (!(parsed instanceof X509Certificate x509)) throw new IllegalArgumentException("TLS certificate is not X.509.");
            return x509;
        }
    }

    private static KeyStore load(Path path, char[] password) throws Exception {
        if (path == null || !Files.isRegularFile(path)) throw new IllegalArgumentException("TLS store file not found: " + path);
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(path)) { store.load(input, password); }
        return store;
    }
}
