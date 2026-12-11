package vn.vocaclass.common;

import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.TrustManagerFactory;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;

/** Loads explicit PKCS12 material; it never installs trust-all managers. */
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

    public static SSLContext clientContext(Path trustStorePath, char[] password) throws Exception {
        KeyStore trustStore = load(trustStorePath, password);
        TrustManagerFactory trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        trust.init(trustStore);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(null, trust.getTrustManagers(), null);
        return context;
    }

    private static KeyStore load(Path path, char[] password) throws Exception {
        if (path == null || !Files.isRegularFile(path)) throw new IllegalArgumentException("TLS store file not found: " + path);
        KeyStore store = KeyStore.getInstance("PKCS12");
        try (InputStream input = Files.newInputStream(path)) { store.load(input, password); }
        return store;
    }
}
