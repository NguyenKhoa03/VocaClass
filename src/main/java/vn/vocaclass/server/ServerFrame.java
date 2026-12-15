package vn.vocaclass.server;

import vn.vocaclass.server.dao.*;
import vn.vocaclass.server.model.ConnectionSnapshot;
import vn.vocaclass.common.AppTheme;
import vn.vocaclass.common.ConfirmDialog;
import vn.vocaclass.common.DateTimeFormats;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import javax.net.ssl.SSLContext;
import java.awt.*;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.nio.file.Path;
import java.util.List;

/** Server control and local-only administration window. */
public final class ServerFrame extends JFrame {
    private final TcpServer server;
    private final HttpsApiServer httpsApi;
    private final ConnectionRegistry registry;
    private final JLabel serverState = new JLabel("● Server đang dừng");
    private final JLabel dbState = new JLabel("● MySQL chưa kiểm tra");
    private final JLabel counts = new JLabel("Đang tải số liệu…");
    private final DefaultTableModel connectionsModel = model("IP", "Port", "Tài khoản", "Tên hiển thị", "Trạng thái", "Kết nối lúc");
    private final DefaultTableModel usersModel = model("ID", "Username", "Email", "Tên hiển thị", "Trạng thái", "Kết nối", "Ngày tạo");
    private final DefaultTableModel roomsModel = model("Mã", "Tên phòng", "Chủ phòng", "Thành viên", "Câu hỏi", "Thời gian (phút)", "Tối đa", "Trạng thái");
    private final DefaultTableModel historyModel = model("Bài thi", "Tài khoản", "Điểm", "Trạng thái", "Bắt đầu");
    private final LoginHistoryDao loginDao = new LoginHistoryDao();
    private final RoomDao roomDao = new RoomDao();
    private final UserDao userDao = new UserDao();
    private final String adminUsername;
    private volatile boolean adminReady;
    private final Timer refreshTimer;
    private JButton serverToggle;
    private final ExamExpiryMonitor expiryMonitor;

    public ServerFrame(TcpServer server, HttpsApiServer httpsApi, ConnectionRegistry registry,
                       ExamExpiryMonitor expiryMonitor, vn.vocaclass.server.model.UserPrincipal admin) {
        super("VocaClass — Server Console"); this.server = server; this.httpsApi = httpsApi; this.registry = registry;
        this.expiryMonitor = expiryMonitor;
        if (admin == null || !admin.isAdmin()) throw new IllegalArgumentException("Server Console requires an authenticated Admin.");
        this.adminUsername = admin.username(); this.adminReady = true;
        setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE); setSize(1060, 700); setMinimumSize(new Dimension(850, 560)); setLocationRelativeTo(null);
        getContentPane().setBackground(Color.WHITE); setLayout(new BorderLayout(12, 12));
        add(header(), BorderLayout.NORTH);
        if (server.isRunning() && httpsApi.isRunning()) {
            serverState.setText("● TCP/TLS :" + server.listeningPort() + "  •  HTTPS :" + httpsApi.listeningPort());
            serverToggle.setText("Dừng Server");
        }
        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Tổng quan", overview());
        tabs.addTab("Kết nối Client", tablePanel(connectionsModel));
        tabs.addTab("Người dùng", userPanel());
        tabs.addTab("Phòng đang hoạt động", roomsPanel());
        tabs.addTab("Lịch sử thi", tablePanel(historyModel));
        add(tabs, BorderLayout.CENTER);
        registry.setListener(snapshot -> SwingUtilities.invokeLater(() -> updateConnections(snapshot)));
        refreshTimer = new Timer(3000, event -> refreshAll()); refreshTimer.start();
        addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { refreshTimer.stop(); expiryMonitor.close(); httpsApi.close(); server.close(); dispose(); } });
        refreshAll();
        SwingUtilities.invokeLater(() -> {
            if (isDisplayable() && serverToggle != null && !server.isRunning() && !httpsApi.isRunning()) toggleServer(serverToggle);
        });
    }

    private JPanel header() {
        JPanel p = new JPanel(new BorderLayout()); p.setBorder(BorderFactory.createEmptyBorder(14, 18, 8, 18)); p.setBackground(Color.WHITE);
        JLabel title = new JLabel("VocaClass  /  SERVER"); title.setForeground(Color.BLACK); title.setFont(title.getFont().deriveFont(Font.BOLD, 18f));
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0)); right.setOpaque(false);
        serverState.setForeground(Color.BLACK); dbState.setForeground(Color.BLACK);
        JLabel admin = new JLabel("Admin: " + adminUsername); admin.setForeground(Color.BLACK);
        JButton changePassword = new JButton("Đổi mật khẩu Admin"); changePassword.addActionListener(e -> changeAdminPassword());
        serverToggle = new JButton("Khởi động Server"); serverToggle.addActionListener(e -> toggleServer(serverToggle));
        right.add(dbState); right.add(serverState); right.add(admin); right.add(changePassword); right.add(serverToggle); p.add(title, BorderLayout.WEST); p.add(right, BorderLayout.EAST); return p;
    }
    private JPanel overview() {
        JPanel p = new JPanel(new BorderLayout(12,12)); p.setBorder(BorderFactory.createEmptyBorder(18,18,18,18)); p.setBackground(Color.WHITE);
        counts.setForeground(Color.BLACK); counts.setFont(counts.getFont().deriveFont(Font.BOLD, 18f));
        p.add(counts, BorderLayout.NORTH); return p;
    }
    private JPanel userPanel() {
        JPanel p = tablePanel(usersModel);
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT)); JTextField search = new JTextField(24); JButton find = new JButton("Tìm"); JButton add = new JButton("Thêm tài khoản"); JButton edit = new JButton("Sửa tên/email"); JButton logins = new JButton("Lịch sử đăng nhập"); JButton reset = new JButton("Đặt lại mật khẩu"); JButton delete = new JButton("Xóa tài khoản");
        find.addActionListener(e -> loadUsers(search.getText())); search.addActionListener(e -> loadUsers(search.getText()));
        add.addActionListener(e -> addUser()); edit.addActionListener(e -> editUser(p)); logins.addActionListener(e -> showLoginHistory(p));
        reset.addActionListener(e -> resetPassword(p)); delete.addActionListener(e -> deleteUser(p));
        top.add(new JLabel("Tìm kiếm:")); top.add(search); top.add(find); top.add(add); top.add(edit); top.add(logins); top.add(reset); top.add(delete); p.add(top, BorderLayout.NORTH); return p;
    }
    private JPanel roomsPanel() {
        JPanel p=tablePanel(roomsModel);
        JPanel bottom=new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton create=new JButton("Tạo phòng cho tài khoản"); create.addActionListener(e->createRoomForUser());
        JButton members=new JButton("Xem thành viên"); members.addActionListener(e->showRoomMembers(p));
        JButton edit=new JButton("Sửa phòng"); edit.addActionListener(e->editRoom(p));
        JButton delete=new JButton("Xóa phòng đã chọn"); delete.addActionListener(e->deleteRoom(p));
        bottom.add(create); bottom.add(members); bottom.add(edit); bottom.add(delete); p.add(bottom,BorderLayout.SOUTH); return p;
    }
    private JPanel tablePanel(DefaultTableModel model) {
        JPanel p = new JPanel(new BorderLayout(8,8)); p.setBorder(BorderFactory.createEmptyBorder(10,12,12,12)); p.setBackground(Color.WHITE);
        JTable table = new JTable(model); table.setBackground(Color.WHITE); table.setForeground(Color.BLACK); table.setSelectionBackground(AppTheme.SELECTION); table.setSelectionForeground(Color.BLACK); table.setGridColor(new Color(220,220,220)); table.setFillsViewportHeight(true); table.setRowHeight(26);
        table.getTableHeader().setBackground(Color.WHITE); table.getTableHeader().setForeground(Color.BLACK);
        p.add(new JScrollPane(table), BorderLayout.CENTER); return p;
    }
    private void toggleServer(JButton button) {
        if (server.isRunning() || httpsApi.isRunning()) { httpsApi.stop(); server.stop(); serverState.setText("● Server đang dừng"); serverState.setForeground(Color.BLACK); button.setText("Khởi động Server"); refreshAll(); return; }
        if (!requireAdmin()) return;
        int port = AppConfig.integer("SERVER_PORT", 8888, 1, 65535);
        int httpsPort = AppConfig.integer("HTTPS_PORT", 8443, 1, 65535);
        int discoveryPort = AppConfig.integer("DISCOVERY_PORT", vn.vocaclass.common.Protocol.LAN_DISCOVERY_PORT, 1, 65535);
        try {
            String storePassword = AppConfig.value("TLS_KEYSTORE_PASSWORD", "");
            Path keyStore = Path.of(AppConfig.value("TLS_KEYSTORE_PATH", "config/tls/vocaclass-server.p12"));
            char[] password = storePassword.toCharArray();
            SSLContext tls;
            String fingerprint;
            try {
                tls = vn.vocaclass.common.TlsSupport.serverContext(keyStore, password);
                fingerprint = vn.vocaclass.common.TlsSupport.serverCertificateFingerprint(keyStore, password);
            } finally { java.util.Arrays.fill(password, '\0'); }
            server.startWithDiscovery(port, tls, httpsPort, discoveryPort, fingerprint);
            try { httpsApi.start(httpsPort, tls); }
            catch (Exception exception) { server.stop(); throw exception; }
            expiryMonitor.start();
            serverState.setText("● TCP/TLS :" + server.listeningPort() + "  •  HTTPS :" + httpsApi.listeningPort() + "  •  LAN :" + server.discoveryPort());
            serverState.setForeground(Color.BLACK); button.setText("Dừng Server");
        } catch (Exception ex) {
            String message = "Không khởi động được Server: " + (ex.getMessage() == null ? "hãy kiểm tra cấu hình TLS và cổng mạng." : ex.getMessage());
            JOptionPane.showMessageDialog(this, message, "Lỗi Server", JOptionPane.ERROR_MESSAGE);
        }
        refreshAll();
    }
    private void changeAdminPassword() {
        if (!requireAdmin()) return;
        JPasswordField current = new JPasswordField(22), next = new JPasswordField(22), confirm = new JPasswordField(22);
        JPanel form = new JPanel(new GridLayout(0, 2, 6, 6));
        form.add(new JLabel("Mật khẩu hiện tại")); form.add(current);
        form.add(new JLabel("Mật khẩu mới (ít nhất 8 ký tự)")); form.add(next);
        form.add(new JLabel("Nhập lại mật khẩu mới")); form.add(confirm);
        if (JOptionPane.showConfirmDialog(this, form, "Đổi mật khẩu Admin", JOptionPane.OK_CANCEL_OPTION) != JOptionPane.OK_OPTION) return;
        char[] currentValue = current.getPassword(), nextValue = next.getPassword(), confirmValue = confirm.getPassword();
        if (!java.util.Arrays.equals(nextValue, confirmValue)) {
            java.util.Arrays.fill(currentValue, '\0'); java.util.Arrays.fill(nextValue, '\0'); java.util.Arrays.fill(confirmValue, '\0');
            JOptionPane.showMessageDialog(this, "Hai mật khẩu mới chưa trùng khớp.", "Không đổi được mật khẩu", JOptionPane.WARNING_MESSAGE);
            return;
        }
        String oldSecret = new String(currentValue), newSecret = new String(nextValue);
        java.util.Arrays.fill(currentValue, '\0'); java.util.Arrays.fill(nextValue, '\0'); java.util.Arrays.fill(confirmValue, '\0');
        new SwingWorker<Void,Void>() {
            protected Void doInBackground() throws Exception { userDao.changeAdminPassword(adminUsername, oldSecret, newSecret); return null; }
            protected void done() {
                try { get(); JOptionPane.showMessageDialog(ServerFrame.this, "Đã đổi mật khẩu Admin."); }
                catch (Exception ex) { Throwable cause=ex.getCause(); String detail=cause==null?ex.getMessage():cause.getMessage(); JOptionPane.showMessageDialog(ServerFrame.this, "Không đổi được mật khẩu: "+detail, "Lỗi", JOptionPane.ERROR_MESSAGE); }
            }
        }.execute();
    }
    private void refreshAll() {
        updateConnections(registry.snapshot());
        new SwingWorker<Boolean,Void>() { protected Boolean doInBackground(){ return Database.isAvailable(); } protected void done(){ try { boolean ok=get(); dbState.setText(ok?"● MySQL kết nối":"● MySQL mất kết nối"); dbState.setForeground(Color.BLACK); } catch(Exception ignored){} } }.execute();
        if (!adminReady) { counts.setText("Đăng nhập Admin tại Server để xem thống kê và dữ liệu quản trị."); return; }
        new SwingWorker<String,Void>() { protected String doInBackground() throws Exception {
            long total=scalar("SELECT COUNT(*) FROM users WHERE account_type='USER' AND status<>'DELETED'");
            long active=registry.authenticatedCount(), devices=registry.connectedCount();
            long rooms=scalar("SELECT COUNT(*) FROM rooms WHERE status<>'CLOSED'");
            long matches=scalar("SELECT COUNT(*) FROM exam_sessions"); long attempts=scalar("SELECT COUNT(*) FROM exam_participants");
            return "Tài khoản: "+total+"     Online: "+active+"     Offline: "+Math.max(0,total-active)+"     Thiết bị TCP: "+devices+"     Phòng: "+rooms+"     Trận thi: "+matches+"     Lượt làm: "+attempts;
        } protected void done() { try { counts.setText(get()); } catch(Exception ex) { counts.setText("Không đọc được thống kê MySQL."); } } }.execute();
        loadUsers(""); loadRooms(); loadHistory();
    }
    private long scalar(String sql) throws Exception { try(var c=Database.open();var s=c.prepareStatement(sql);var r=s.executeQuery()){r.next();return r.getLong(1);} }
    private void loadUsers(String q) { if (!adminReady) return; new SwingWorker<List<java.util.Map<String,Object>>,Void>() { protected List<java.util.Map<String,Object>> doInBackground() throws Exception { return userDao.listUsers(q); } protected void done(){ try{ setRows(usersModel,get()); }catch(Exception e){ } } }.execute(); }
    private void loadRooms() { if (!adminReady) return; new SwingWorker<List<Object[]>,Void>() { protected List<Object[]> doInBackground() throws Exception { java.util.ArrayList<Object[]> rows=new java.util.ArrayList<>(); try(var c=Database.open();var s=c.prepareStatement("SELECT r.room_code,r.name,u.username,(SELECT COUNT(*) FROM room_members m WHERE m.room_id=r.room_id AND m.status IN ('ACTIVE','DISCONNECTED')),r.question_count,r.exam_duration_seconds DIV 60,r.max_members,r.status FROM rooms r JOIN users u ON u.user_id=r.created_by WHERE r.status<>'CLOSED' ORDER BY r.created_at DESC");var rs=s.executeQuery()){while(rs.next())rows.add(new Object[]{rs.getString(1),rs.getString(2),rs.getString(3),rs.getInt(4),rs.getInt(5),rs.getInt(6),rs.getInt(7),rs.getString(8)});} return rows;} protected void done(){try{setArrays(roomsModel,get());}catch(Exception e){}} }.execute(); }
    private void showRoomMembers(Component parent) {
        if (!requireAdmin()) return;
        int row = selectedRow(roomsModel, parent); if (row < 0) return;
        String code = String.valueOf(roomsModel.getValueAt(row, 0));
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground() throws Exception { return roomDao.members(roomIdByCode(code)); }
            protected void done() {
                try {
                    var records=get(); DefaultTableModel model=model("ID","Username","Tên hiển thị","Trạng thái","Tham gia","Rời phòng");
                    for (var member:records) model.addRow(new Object[]{member.get("user_id"),member.get("username"),member.get("display_name"),member.get("status"),member.get("joined_at"),member.get("left_at")});
                    JTable table=new JTable(model); table.setAutoCreateRowSorter(true); table.setFillsViewportHeight(true);
                    JScrollPane scroll=new JScrollPane(table); scroll.setPreferredSize(new Dimension(700,300));
                    JOptionPane.showMessageDialog(ServerFrame.this,scroll,"Thành viên phòng "+code,JOptionPane.INFORMATION_MESSAGE);
                } catch(Exception ex) { showRoomError("Không tải được thành viên phòng",ex); }
            }
        }.execute();
    }
    private void editRoom(Component parent) {
        if (!requireAdmin()) return;
        int row=selectedRow(roomsModel,parent); if(row<0)return;
        String code=String.valueOf(roomsModel.getValueAt(row,0));
        JTextField name=new JTextField(String.valueOf(roomsModel.getValueAt(row,1)));
        JSpinner capacity=new JSpinner(new SpinnerNumberModel(Integer.parseInt(String.valueOf(roomsModel.getValueAt(row,6))),2,200,1));
        JSpinner questions=new JSpinner(new SpinnerNumberModel(Integer.parseInt(String.valueOf(roomsModel.getValueAt(row,4))),1,100,1));
        JSpinner duration=new JSpinner(new SpinnerNumberModel(Integer.parseInt(String.valueOf(roomsModel.getValueAt(row,5))),1,120,1));
        JPanel form=new JPanel(new GridLayout(0,2,6,6)); form.add(new JLabel("Tên phòng"));form.add(name);form.add(new JLabel("Số người tối đa"));form.add(capacity);form.add(new JLabel("Số câu hỏi"));form.add(questions);form.add(new JLabel("Thời gian làm bài (phút)"));form.add(duration);
        if(JOptionPane.showConfirmDialog(this,form,"Sửa phòng "+code,JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        new SwingWorker<Void,Void>() {
            protected Void doInBackground() throws Exception { roomDao.updateRoomForAdmin(roomIdByCode(code),name.getText(),(Integer)capacity.getValue(),(Integer)questions.getValue(),((Integer)duration.getValue())*60); return null; }
            protected void done() { try { get(); loadRooms(); } catch(Exception ex) { showRoomError("Không cập nhật được phòng",ex); } }
        }.execute();
    }
    private long roomIdByCode(String code) throws Exception {
        try(var connection=Database.open();var statement=connection.prepareStatement("SELECT room_id FROM rooms WHERE room_code=?")) {
            statement.setString(1,code); try(var result=statement.executeQuery()) { if(!result.next()) throw new java.sql.SQLException("Không tìm thấy phòng đã chọn."); return result.getLong(1); }
        }
    }
    private void createRoomForUser() {
        if (!requireAdmin()) return;
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground() throws Exception { return userDao.listUsers(""); }
            protected void done() {
                try {
                    List<java.util.Map<String,Object>> users=get().stream()
                            .filter(user->"ACTIVE".equals(user.get("status"))).toList();
                    if(users.isEmpty()) { JOptionPane.showMessageDialog(ServerFrame.this,"Cần có ít nhất một tài khoản USER đang hoạt động để làm chủ phòng."); return; }
                    String[] labels=users.stream().map(user->user.get("username")+" — "+user.get("displayName")).toArray(String[]::new);
                    JComboBox<String> owner=new JComboBox<>(labels);
                     JTextField name=new JTextField("Phòng VocaClass",20); JSpinner capacity=new JSpinner(new SpinnerNumberModel(20,2,200,1));
                    JSpinner questions=new JSpinner(new SpinnerNumberModel(10,1,100,1)); JPasswordField roomPassword=new JPasswordField(20);
                     JSpinner duration=new JSpinner(new SpinnerNumberModel(10,1,120,1));
                    JPanel form=new JPanel(new GridLayout(0,2,6,6)); form.add(new JLabel("Chủ phòng (tài khoản USER)"));form.add(owner);
                    form.add(new JLabel("Tên phòng"));form.add(name);form.add(new JLabel("Số người tối đa"));form.add(capacity);
                     form.add(new JLabel("Số câu hỏi"));form.add(questions);form.add(new JLabel("Thời gian làm bài (phút)"));form.add(duration);form.add(new JLabel("Mật khẩu phòng (tùy chọn)"));form.add(roomPassword);
                    if(JOptionPane.showConfirmDialog(ServerFrame.this,form,"Tạo phòng",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
                    int selected=owner.getSelectedIndex(); if(selected<0)return;
                    long ownerId=((Number)users.get(selected).get("userId")).longValue();
                    String roomName=name.getText(); String secret=new String(roomPassword.getPassword());
                     int maxMembers=(Integer)capacity.getValue(), questionCount=(Integer)questions.getValue(), durationSeconds=((Integer)duration.getValue())*60;
                    new SwingWorker<java.util.Map<String,Object>,Void>() {
                         protected java.util.Map<String,Object> doInBackground() throws Exception { return roomDao.create(ownerId,roomName,maxMembers,questionCount,durationSeconds,secret); }
                        protected void done() {
                            try { var room=get(); registry.broadcastAll("ROOMS_CHANGED",java.util.Map.of("roomId",room.get("roomId")));
                                loadRooms(); JOptionPane.showMessageDialog(ServerFrame.this,"Đã tạo phòng "+room.get("roomCode")+" cho "+labels[selected]+".");
                            } catch(Exception ex) { showRoomError("Không tạo được phòng",ex); }
                        }
                    }.execute();
                } catch(Exception ex) { showRoomError("Không tải được danh sách tài khoản",ex); }
            }
        }.execute();
    }
    private void showRoomError(String action,Exception exception) {
        Throwable cause=exception.getCause(); String detail=cause==null?exception.getMessage():cause.getMessage();
        JOptionPane.showMessageDialog(this,action+": "+detail,"Lỗi phòng",JOptionPane.ERROR_MESSAGE);
    }
    private void loadHistory() { if (!adminReady) return; new SwingWorker<List<Object[]>,Void>() { protected List<Object[]> doInBackground() throws Exception { java.util.ArrayList<Object[]> rows=new java.util.ArrayList<>(); try(var c=Database.open();var s=c.prepareStatement("SELECT es.title,u.username,ep.score,ep.status,es.started_at FROM exam_sessions es JOIN exam_participants ep ON ep.exam_session_id=es.exam_session_id JOIN users u ON u.user_id=ep.user_id ORDER BY es.started_at DESC LIMIT 1000");var rs=s.executeQuery()){while(rs.next())rows.add(new Object[]{rs.getString(1),rs.getString(2),rs.getInt(3),rs.getString(4),DateTimeFormats.formatInstant(rs.getTimestamp(5))});}return rows;} protected void done(){try{setArrays(historyModel,get());}catch(Exception e){}} }.execute(); }
    private void updateConnections(List<ConnectionSnapshot> snapshots) { connectionsModel.setRowCount(0); for(var c:snapshots) connectionsModel.addRow(new Object[]{c.remoteIp(),c.remotePort(),c.username(),c.displayName(),c.state(),DateTimeFormats.formatInstant(c.connectedAt())}); }
    private void addUser() { if(!requireAdmin())return;JTextField name=new JTextField(),username=new JTextField(),email=new JTextField();JPasswordField password=new JPasswordField();JPanel form=new JPanel(new GridLayout(0,2,6,6));form.add(new JLabel("Tên hiển thị"));form.add(name);form.add(new JLabel("Username"));form.add(username);form.add(new JLabel("Email (tùy chọn)"));form.add(email);form.add(new JLabel("Mật khẩu"));form.add(password);if(JOptionPane.showConfirmDialog(this,form,"Thêm tài khoản",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;new SwingWorker<Void,Void>(){protected Void doInBackground()throws Exception{userDao.register(username.getText().trim(),email.getText().trim(),name.getText().trim(),new String(password.getPassword()));return null;}protected void done(){try{get();refreshAll();JOptionPane.showMessageDialog(ServerFrame.this,"Đã tạo tài khoản.");}catch(Exception ex){Throwable cause=ex.getCause();String detail=cause==null?ex.getMessage():cause.getMessage();JOptionPane.showMessageDialog(ServerFrame.this,"Không tạo được tài khoản: "+detail,"Lỗi",JOptionPane.ERROR_MESSAGE);}}}.execute(); }
    private void editUser(Component parent) { if(!requireAdmin())return;int row=selectedRow(usersModel,parent);if(row<0)return;long id=Long.parseLong(usersModel.getValueAt(row,0).toString());JTextField name=new JTextField(String.valueOf(usersModel.getValueAt(row,3))),email=new JTextField(String.valueOf(usersModel.getValueAt(row,2)));JPanel form=new JPanel(new GridLayout(0,2,6,6));form.add(new JLabel("Tên hiển thị"));form.add(name);form.add(new JLabel("Email"));form.add(email);if(JOptionPane.showConfirmDialog(this,form,"Sửa tài khoản",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;new SwingWorker<Void,Void>(){protected Void doInBackground()throws Exception{userDao.updateProfile(id,name.getText(),email.getText());return null;}protected void done(){refreshAll();}}.execute(); }
    private void resetPassword(Component parent) {
        if(!requireAdmin())return;
        int row=selectedRow(usersModel,parent);if(row<0)return;
        long id=Long.parseLong(usersModel.getValueAt(row,0).toString());
        String username=String.valueOf(usersModel.getValueAt(row,1));
        JPasswordField password=new JPasswordField(20);
        JPanel form=new JPanel(new GridLayout(0,1,6,6));form.add(new JLabel("Mật khẩu mới cho "+username));form.add(password);
        if(JOptionPane.showConfirmDialog(this,form,"Đặt lại mật khẩu",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        char[] value=password.getPassword();
        new SwingWorker<Void,Void>(){
            protected Void doInBackground()throws Exception{userDao.resetPassword(id,new String(value));return null;}
            protected void done(){java.util.Arrays.fill(value,'\0');try{get();JOptionPane.showMessageDialog(ServerFrame.this,"Đã đặt lại mật khẩu cho "+username+".");}catch(Exception ex){Throwable cause=ex.getCause();String detail=cause==null?ex.getMessage():cause.getMessage();JOptionPane.showMessageDialog(ServerFrame.this,"Không đặt lại được mật khẩu: "+detail,"Lỗi",JOptionPane.ERROR_MESSAGE);}}
        }.execute();
    }
    private void showLoginHistory(Component parent) { if(!requireAdmin())return;int row=selectedRow(usersModel,parent);if(row<0)return;long id=Long.parseLong(usersModel.getValueAt(row,0).toString());new SwingWorker<List<java.util.Map<String,Object>>,Void>(){protected List<java.util.Map<String,Object>> doInBackground()throws Exception{return loginDao.history(id,500);}protected void done(){try{var rows=get();DefaultTableModel m=model("IP","Port","Thiết bị","Kết nối","Đăng nhập","Đăng xuất","Mất kết nối","Trạng thái");for(var r:rows)m.addRow(new Object[]{r.get("ip"),r.get("port"),r.get("device"),DateTimeFormats.formatUtcWallClock(r.get("connectedAt")),DateTimeFormats.formatLocalWallClock(r.get("loginAt")),DateTimeFormats.formatLocalWallClock(r.get("logoutAt")),DateTimeFormats.formatLocalWallClock(r.get("disconnectedAt")),r.get("status")});JTable table=new JTable(m);table.setAutoCreateRowSorter(true);JOptionPane.showMessageDialog(ServerFrame.this,new JScrollPane(table),"Lịch sử đăng nhập: "+usersModel.getValueAt(row,1),JOptionPane.INFORMATION_MESSAGE);}catch(Exception ex){JOptionPane.showMessageDialog(ServerFrame.this,"Không đọc được lịch sử đăng nhập.");}}}.execute(); }
    private void deleteRoom(Component parent) { if(!requireAdmin())return;int row=selectedRow(roomsModel,parent);if(row<0)return;String code=String.valueOf(roomsModel.getValueAt(row,0));if(ConfirmDialog.showYesNo(this,"Đóng phòng "+code+" khỏi danh sách? Lịch sử thi vẫn được lưu.","Xác nhận")!=JOptionPane.YES_OPTION)return;new SwingWorker<Void,Void>(){protected Void doInBackground()throws Exception{long id;try(var c=Database.open();var s=c.prepareStatement("SELECT room_id FROM rooms WHERE room_code=?")){s.setString(1,code);try(var r=s.executeQuery()){if(!r.next())return null;id=r.getLong(1);}}roomDao.closeRoom(id,0,true);return null;}protected void done(){try{get();loadRooms();}catch(Exception ex){JOptionPane.showMessageDialog(ServerFrame.this,"Không đóng được phòng: "+ex.getMessage(),"Lỗi",JOptionPane.ERROR_MESSAGE);}}}.execute(); }
    private void deleteUser(Component parent) { if(!requireAdmin())return;int row=selectedRow(usersModel,parent); if(row<0)return; long id=Long.parseLong(usersModel.getValueAt(row,0).toString()); if(ConfirmDialog.showYesNo(this,"Xóa mềm tài khoản đã chọn?","Xác nhận")!=JOptionPane.YES_OPTION)return; new SwingWorker<Void,Void>(){protected Void doInBackground()throws Exception{userDao.deleteUser(id);return null;}protected void done(){refreshAll();}}.execute(); }
    private boolean requireAdmin() { if(adminReady)return true;JOptionPane.showMessageDialog(this,"Đăng nhập Admin trước khi thực hiện thao tác quản trị.","Cần quyền Admin",JOptionPane.WARNING_MESSAGE);return false; }
    private int selectedRow(DefaultTableModel model, Component p) { JTable table=findTable(p); if(table==null)return -1; int row=table.getSelectedRow(); return row<0?-1:table.convertRowIndexToModel(row); }
    private static JTable findTable(Component component) { if(component instanceof JTable table)return table; if(component instanceof Container container)for(Component child:container.getComponents()){JTable found=findTable(child);if(found!=null)return found;} return null; }
    private void setRows(DefaultTableModel model,List<java.util.Map<String,Object>> rows){model.setRowCount(0);java.util.Set<String> online=new java.util.HashSet<>();for(var c:registry.snapshot())if("AUTHENTICATED".equals(c.state())&&c.username()!=null)online.add(c.username().toLowerCase(java.util.Locale.ROOT));for(var r:rows)model.addRow(new Object[]{r.get("userId"),r.get("username"),r.get("email"),r.get("displayName"),r.get("status"),online.contains(String.valueOf(r.get("username")).toLowerCase(java.util.Locale.ROOT))?"ONLINE":"OFFLINE",DateTimeFormats.formatInstant(r.get("createdAt"))});}
    private static void setArrays(DefaultTableModel model,List<Object[]> rows){model.setRowCount(0);for(Object[] r:rows)model.addRow(r);}
    private static DefaultTableModel model(String... columns){return new DefaultTableModel(columns,0){public boolean isCellEditable(int r,int c){return false;}};}
}
