package vn.vocaclass.server;

import vn.vocaclass.server.dao.AdminBootstrap;
import vn.vocaclass.server.dao.UserDao;
import vn.vocaclass.server.model.UserPrincipal;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.concurrent.ExecutionException;

/** Admin-only gate shown before the Server console. */
public final class ServerLoginFrame extends JFrame {
    private static final Color NAVY = Color.WHITE;
    private static final Color PANEL = Color.WHITE;
    private static final Color BLUE = Color.BLACK;
    private final TcpServer server;
    private final HttpsApiServer httpsApi;
    private final ConnectionRegistry registry;
    private final ExamExpiryMonitor expiryMonitor;
    private final JTextField username = new JTextField(AppConfig.value("ADMIN_USERNAME", "admin"), 22);
    private final JPasswordField password = new JPasswordField(22);
    private final JLabel status = new JLabel(" ");
    private final JButton login = new JButton("Đăng nhập Admin");
    private java.util.function.Consumer<UserPrincipal> authenticated = ignored -> { };

    public ServerLoginFrame(TcpServer server, HttpsApiServer httpsApi, ConnectionRegistry registry,
                           ExamExpiryMonitor expiryMonitor) {
        super("VocaClass — Admin Login");
        this.server = server;
        this.httpsApi = httpsApi;
        this.registry = registry;
        this.expiryMonitor = expiryMonitor;
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE);
        setSize(470, 370);
        setResizable(false);
        setLocationRelativeTo(null);
        getContentPane().setBackground(NAVY);

        JPanel box = new JPanel();
        box.setLayout(new BoxLayout(box, BoxLayout.Y_AXIS));
        box.setBackground(PANEL);
        box.setBorder(new EmptyBorder(28, 34, 26, 34));
        JLabel brand = new JLabel("VOCACLASS  /  SERVER");
        brand.setForeground(BLUE);
        brand.setFont(brand.getFont().deriveFont(Font.BOLD, 18f));
        JLabel title = new JLabel("Đăng nhập quản trị");
        title.setForeground(Color.BLACK);
        title.setFont(title.getFont().deriveFont(Font.BOLD, 23f));
        box.add(brand);
        box.add(Box.createVerticalStrut(8));
        box.add(title);
        box.add(Box.createVerticalStrut(22));
        addField(box, "Tài khoản Admin", username);
        box.add(Box.createVerticalStrut(12));
        addField(box, "Mật khẩu", password);
        box.add(Box.createVerticalStrut(16));
        login.setAlignmentX(Component.LEFT_ALIGNMENT);
        login.addActionListener(event -> authenticate());
        password.addActionListener(event -> authenticate());
        box.add(login);
        box.add(Box.createVerticalStrut(9));
        status.setForeground(Color.BLACK);
        status.setAlignmentX(Component.LEFT_ALIGNMENT);
        box.add(status);
        JPanel outer = new JPanel(new GridBagLayout());
        outer.setBackground(NAVY);
        outer.add(box);
        add(outer, BorderLayout.CENTER);

        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override public void windowClosing(java.awt.event.WindowEvent event) {
                expiryMonitor.close();
                httpsApi.close();
                server.close();
                dispose();
            }
        });
        getRootPane().setDefaultButton(login);
    }

    public void setOnAuthenticated(java.util.function.Consumer<UserPrincipal> listener) {
        authenticated = listener == null ? ignored -> { } : listener;
    }

    private static void addField(JPanel panel, String title, JComponent field) {
        JLabel label = new JLabel(title);
        label.setForeground(Color.BLACK);
        label.setAlignmentX(Component.LEFT_ALIGNMENT);
        field.setMaximumSize(new Dimension(Integer.MAX_VALUE, 30));
        field.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(label);
        panel.add(Box.createVerticalStrut(5));
        panel.add(field);
    }

    private void authenticate() {
        String user = username.getText().trim();
        char[] enteredPassword = password.getPassword();
        if (user.isBlank() || enteredPassword.length == 0) {
            status.setText("Nhập tài khoản và mật khẩu Admin.");
            return;
        }
        String secret = new String(enteredPassword);
        java.util.Arrays.fill(enteredPassword, '\0');
        status.setText("Đang xác thực với MySQL…");
        login.setEnabled(false);
        username.setEnabled(false);
        password.setEnabled(false);
        new SwingWorker<UserPrincipal, Void>() {
            @Override protected UserPrincipal doInBackground() throws Exception {
                AdminBootstrap.ensure();
                return new UserDao().authenticate(user, secret, true);
            }

            @Override protected void done() {
                if (!isDisplayable()) return;
                login.setEnabled(true);
                username.setEnabled(true);
                password.setEnabled(true);
                password.setText("");
                try {
                    UserPrincipal principal = get();
                    if (principal == null) {
                        status.setText("Tài khoản hoặc mật khẩu Admin không chính xác.");
                        password.requestFocusInWindow();
                        return;
                    }
                    dispose();
                    authenticated.accept(principal);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    status.setText("Đã hủy xác thực Admin.");
                } catch (ExecutionException exception) {
                    status.setText("Không xác thực được. Kiểm tra MySQL đã import và config/server.env.");
                    Throwable cause = exception.getCause();
                    if (cause != null) System.err.println("Admin sign-in failed: " + cause.getClass().getSimpleName());
                }
            }
        }.execute();
    }
}
