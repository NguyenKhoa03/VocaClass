package vn.vocaclass.server;

import vn.vocaclass.server.dao.*;
import vn.vocaclass.common.AppTheme;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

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
            ServerLoginFrame frame = new ServerLoginFrame(server, registry);
            frame.setOnAuthenticated(admin -> new ServerFrame(server, httpsApi, registry, admin).setVisible(true));
            frame.setVisible(true);
        });
    }
}
