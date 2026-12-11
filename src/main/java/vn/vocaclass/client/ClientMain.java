package vn.vocaclass.client;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

public final class ClientMain {
    private ClientMain() { }
    public static void main(String[] args) {
        try { UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName()); } catch (Exception ignored) { }
        ClientTheme.apply();
        SwingUtilities.invokeLater(() -> new ClientFrame().setVisible(true));
    }
}
