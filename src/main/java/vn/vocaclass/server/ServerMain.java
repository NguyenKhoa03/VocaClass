package vn.vocaclass.server;

import vn.vocaclass.server.dao.*;
import vn.vocaclass.common.AppTheme;
import vn.vocaclass.common.TlsSupport;

import javax.net.ssl.SSLContext;
import javax.swing.JOptionPane;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import java.nio.file.Path;

public final class ServerMain {
    private ServerMain() { }
    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); }
        catch (Exception ignored) { }
        AppTheme.apply();
        SwingUtilities.invokeLater(() -> {
            ConnectionRegistry registry = new ConnectionRegistry();
            ApplicationService tcpService = new ApplicationService(new LoginHistoryDao(), new RoomDao(), new ExamDao(), registry);
            TcpServer server = new TcpServer(AppConfig.integer("SERVER_MAX_CLIENTS", 64, 1, 500), registry,
                    tcpService);
            server.setDisconnectListener(tcpService::onDisconnect);
            HttpsApiServer httpsApi = new HttpsApiServer(new HttpsApiService(new UserDao(), new LoginHistoryDao(),
                    new VocabularyDao(), new ExamDao(), registry));
            ExamExpiryMonitor expiryMonitor = new ExamExpiryMonitor(server, registry, new ExamDao());
            try {
                startNetworkServices(server, httpsApi);
                expiryMonitor.start();
            } catch (Exception exception) {
                String detail = exception.getMessage() == null ? exception.getClass().getSimpleName() : exception.getMessage();
                JOptionPane.showMessageDialog(null, "Không khởi động được TCP/TLS và HTTPS: " + detail,
                        "Lỗi Server", JOptionPane.ERROR_MESSAGE);
            }
            ServerLoginFrame frame = new ServerLoginFrame(server, httpsApi, registry, expiryMonitor);
            frame.setOnAuthenticated(admin -> new ServerFrame(server, httpsApi, registry, expiryMonitor, admin).setVisible(true));
            frame.setVisible(true);
        });
    }

    private static void startNetworkServices(TcpServer server, HttpsApiServer httpsApi) throws Exception {
        int tcpPort = AppConfig.integer("SERVER_PORT", 8888, 1, 65535);
        int httpsPort = AppConfig.integer("HTTPS_PORT", 8443, 1, 65535);
        String storePassword = AppConfig.value("TLS_KEYSTORE_PASSWORD", "");
        SSLContext tls = TlsSupport.serverContext(
                Path.of(AppConfig.value("TLS_KEYSTORE_PATH", "config/tls/vocaclass-server.p12")),
                storePassword.toCharArray());
        server.start(tcpPort, tls);
        try {
            httpsApi.start(httpsPort, tls);
        } catch (Exception exception) {
            server.stop();
            throw exception;
        }
    }
}
