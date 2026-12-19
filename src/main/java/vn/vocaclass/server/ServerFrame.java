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
    private final DefaultTableModel ipBlocksModel = model("IP", "Lý do", "Bởi Admin", "Chặn lúc");
    private final DefaultTableModel accountBlocksModel = model("ID", "Username", "Lý do", "Bởi Admin", "Chặn lúc");
    private final DefaultTableModel usersModel = model("ID", "Username", "Email", "Tên hiển thị", "Trạng thái", "Kết nối", "Ngày tạo");
    private final DefaultTableModel roomsModel = model("Mã", "Tên phòng", "Chủ phòng", "Thành viên", "Câu hỏi", "Thời gian (phút)", "Tối đa", "Trạng thái");
    private final DefaultTableModel historyModel = model("Bài thi", "Tài khoản", "Điểm", "Trạng thái", "Bắt đầu");
    private final DefaultTableModel monitoringModel = model("Exam ID", "Room ID", "Mã phòng", "Phòng", "Thí sinh", "Username", "User ID", "Trạng thái", "Vi phạm", "Lần gần nhất", "Bắt đầu", "Lý do");
    private final LoginHistoryDao loginDao = new LoginHistoryDao();
    private final RoomDao roomDao = new RoomDao();
    private final UserDao userDao = new UserDao();
    private final AccessControlDao accessControlDao = new AccessControlDao();
    private final SupervisionDao supervisionDao = new SupervisionDao();
    private JTable monitoringTable;
    private JTable connectionsTable;
    private JTable ipBlocksTable;
    private JTable accountBlocksTable;
    private JComboBox<String> monitoringRoomFilter;
    private JComboBox<String> monitoringStatusFilter;
    private final Timer monitoringRefreshDebounce = new Timer(450, event -> loadMonitoringRows());
    private final String adminUsername;
    private volatile boolean adminReady;
    private boolean accessMigrationNoticeShown;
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
        tabs.addTab("Kết nối Client", connectionsPanel());
        tabs.addTab("Chặn IP / tài khoản", accessBlocksPanel());
        tabs.addTab("Người dùng", userPanel());
        tabs.addTab("Phòng đang hoạt động", roomsPanel());
        tabs.addTab("Giám sát thi", monitoringPanel());
        tabs.addTab("Lịch sử thi", tablePanel(historyModel));
        add(tabs, BorderLayout.CENTER);
        registry.setListener(snapshot -> SwingUtilities.invokeLater(() -> updateConnections(snapshot)));
        registry.setSupervisionListener(this::queueMonitoringRefresh);
        refreshTimer = new Timer(3000, event -> refreshAll()); refreshTimer.start();
        loadMonitoringRows();
        addWindowListener(new java.awt.event.WindowAdapter() { @Override public void windowClosing(java.awt.event.WindowEvent e) { refreshTimer.stop(); monitoringRefreshDebounce.stop(); registry.setSupervisionListener(null); expiryMonitor.close(); httpsApi.close(); server.close(); dispose(); } });
        refreshAll();
        loadIpBlocks();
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
        JPanel top = new JPanel();top.setLayout(new BoxLayout(top,BoxLayout.Y_AXIS));
        JPanel searchRow=new JPanel(new FlowLayout(FlowLayout.LEFT));JPanel accountRow=new JPanel(new FlowLayout(FlowLayout.LEFT));
        JTextField search = new JTextField(20); JButton find = new JButton("Tìm"); JButton add = new JButton("Thêm tài khoản"); JButton edit = new JButton("Sửa tên/email"); JButton logins = new JButton("Lịch sử đăng nhập"); JButton reset = new JButton("Đặt lại mật khẩu"); JButton block = new JButton("Khóa tài khoản"); JButton unblock = new JButton("Mở khóa tài khoản"); JButton delete = new JButton("Xóa tài khoản");
        find.addActionListener(e -> loadUsers(search.getText())); search.addActionListener(e -> loadUsers(search.getText()));
        add.addActionListener(e -> addUser()); edit.addActionListener(e -> editUser(p)); logins.addActionListener(e -> showLoginHistory(p));
        reset.addActionListener(e -> resetPassword(p)); block.addActionListener(e -> blockSelectedAccount(p)); unblock.addActionListener(e -> unblockSelectedAccount(p)); delete.addActionListener(e -> deleteUser(p));
        searchRow.add(new JLabel("Tìm kiếm:"));searchRow.add(search);searchRow.add(find);searchRow.add(add);searchRow.add(edit);
        accountRow.add(logins);accountRow.add(reset);accountRow.add(block);accountRow.add(unblock);accountRow.add(delete);
        top.add(searchRow);top.add(accountRow);p.add(top, BorderLayout.NORTH); return p;
    }

    private JPanel connectionsPanel() {
        JPanel panel=tablePanel(connectionsModel);connectionsTable=findTable(panel);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton block=new JButton("Chặn IP đang chọn"),refresh=new JButton("Làm mới");
        block.addActionListener(event->blockSelectedConnectionIp());refresh.addActionListener(event->updateConnections(registry.snapshot()));
        actions.add(block);actions.add(refresh);panel.add(actions,BorderLayout.SOUTH);return panel;
    }

    private JPanel ipBlocksPanel() {
        JPanel panel=tablePanel(ipBlocksModel);ipBlocksTable=findTable(panel);
        ipBlocksTable.setAutoCreateRowSorter(true);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton add=new JButton("Thêm IP bị chặn"),unblock=new JButton("Bỏ chặn IP đã chọn"),refresh=new JButton("Làm mới");
        add.addActionListener(event->blockIpDialog(null));unblock.addActionListener(event->unblockSelectedIp());refresh.addActionListener(event->loadIpBlocks());
        actions.add(add);actions.add(unblock);actions.add(refresh);panel.add(actions,BorderLayout.SOUTH);return panel;
    }

    private JPanel accountBlocksPanel() {
        JPanel panel=tablePanel(accountBlocksModel);accountBlocksTable=findTable(panel);
        accountBlocksTable.setAutoCreateRowSorter(true);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));
        JButton unblock=new JButton("Mở khóa tài khoản đã chọn"),refresh=new JButton("Làm mới");
        unblock.addActionListener(event->unblockSelectedBlockedAccount());
        refresh.addActionListener(event->loadAccountBlocks());
        actions.add(unblock);actions.add(refresh);panel.add(actions,BorderLayout.SOUTH);return panel;
    }

    private JPanel accessBlocksPanel() {
        JPanel panel=new JPanel(new GridLayout(1,2,10,0));
        panel.setBorder(BorderFactory.createEmptyBorder(10,12,12,12));
        panel.setBackground(Color.WHITE);
        panel.add(titledPanel("IP bị chặn",ipBlocksPanel()));
        panel.add(titledPanel("Tài khoản bị chặn",accountBlocksPanel()));
        return panel;
    }

    private static JPanel titledPanel(String title,Component content) {
        JPanel panel=new JPanel(new BorderLayout());
        panel.setBackground(Color.WHITE);
        panel.setBorder(BorderFactory.createTitledBorder(BorderFactory.createLineBorder(new Color(220,220,220)),title));
        panel.add(content,BorderLayout.CENTER);
        return panel;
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

    private JPanel monitoringPanel() {
        JPanel panel=new JPanel(new BorderLayout(8,8));panel.setBorder(BorderFactory.createEmptyBorder(10,12,12,12));panel.setBackground(Color.WHITE);
        monitoringRoomFilter=new JComboBox<>(new String[]{"Tất cả phòng"});
        monitoringStatusFilter=new JComboBox<>(new String[]{"Tất cả trạng thái","Đang thi","Cảnh báo","Mất kết nối","Đã nộp bài","Bị chặn"});
        JButton refresh=new JButton("Làm mới"),history=new JButton("Lịch sử giám sát"),warn=new JButton("Cảnh cáo"),block=new JButton("Chặn khỏi phòng"),unblock=new JButton("Bỏ chặn"),disconnect=new JButton("Ngắt kết nối");
        JPanel filters=new JPanel(new FlowLayout(FlowLayout.LEFT));filters.setBackground(Color.WHITE);
        filters.add(new JLabel("Phòng:"));filters.add(monitoringRoomFilter);filters.add(new JLabel("Trạng thái:"));filters.add(monitoringStatusFilter);filters.add(refresh);
        monitoringTable=new JTable(monitoringModel);monitoringTable.setAutoCreateRowSorter(true);monitoringTable.setBackground(Color.WHITE);monitoringTable.setForeground(Color.BLACK);
        monitoringTable.setSelectionBackground(AppTheme.SELECTION);monitoringTable.setSelectionForeground(Color.BLACK);monitoringTable.setGridColor(new Color(220,220,220));monitoringTable.setFillsViewportHeight(true);monitoringTable.setRowHeight(27);
        monitoringTable.getTableHeader().setBackground(Color.WHITE);monitoringTable.getTableHeader().setForeground(Color.BLACK);
        hideMonitoringColumn(0);hideMonitoringColumn(1);hideMonitoringColumn(6);hideMonitoringColumn(11);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));actions.setBackground(Color.WHITE);
        actions.add(warn);actions.add(block);actions.add(unblock);actions.add(disconnect);actions.add(history);
        panel.add(filters,BorderLayout.NORTH);panel.add(new JScrollPane(monitoringTable),BorderLayout.CENTER);panel.add(actions,BorderLayout.SOUTH);
        refresh.addActionListener(event->loadMonitoringRows());
        monitoringRoomFilter.addActionListener(event->applyMonitoringFilters());monitoringStatusFilter.addActionListener(event->applyMonitoringFilters());
        warn.addActionListener(event->warnSelectedParticipant());block.addActionListener(event->blockSelectedParticipant());
        unblock.addActionListener(event->unblockSelectedParticipant());disconnect.addActionListener(event->disconnectSelectedParticipant());
        history.addActionListener(event->showSelectedSupervisionHistory());
        return panel;
    }

    private void hideMonitoringColumn(int index) {
        var column=monitoringTable.getColumnModel().getColumn(index);column.setMinWidth(0);column.setMaxWidth(0);column.setPreferredWidth(0);
    }

    private void queueMonitoringRefresh() {
        SwingUtilities.invokeLater(()->{if(isDisplayable()&&monitoringRefreshDebounce!=null)monitoringRefreshDebounce.restart();});
    }

    private void loadMonitoringRows() {
        if(!adminReady||monitoringTable==null)return;
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground() throws Exception { return supervisionDao.monitoringRows(); }
            protected void done() {
                try {
                    List<java.util.Map<String,Object>> rows=get();monitoringModel.setRowCount(0);
                    java.util.Set<String> rooms=new java.util.TreeSet<>();
                    for(var row:rows){
                        long userId=((Number)row.get("userId")).longValue();int violations=((Number)row.get("violationCount")).intValue();
                        boolean blocked=Boolean.TRUE.equals(row.get("blocked"));String participantStatus=String.valueOf(row.get("participantStatus"));
                        String state=blocked?"Bị chặn":"COMPLETED".equals(participantStatus)?"Đã nộp bài":!registry.isUserAuthenticated(userId)?"Mất kết nối":violations>0?"Cảnh báo":"Đang thi";
                        String roomCode=String.valueOf(row.get("roomCode"));rooms.add(roomCode+" — "+row.get("roomName"));
                        monitoringModel.addRow(new Object[]{row.get("examId"),row.get("roomId"),roomCode,row.get("roomName"),row.get("displayName"),row.get("username"),userId,state,violations,
                                DateTimeFormats.formatInstant(row.get("lastViolation")),DateTimeFormats.formatInstant(row.get("startedAt")),row.get("blockReason")});
                    }
                    Object selected=monitoringRoomFilter.getSelectedItem();String old=selected==null?"Tất cả phòng":String.valueOf(selected);
                    monitoringRoomFilter.removeAllItems();monitoringRoomFilter.addItem("Tất cả phòng");for(String room:rooms)monitoringRoomFilter.addItem(room);
                    for(int i=0;i<monitoringRoomFilter.getItemCount();i++)if(old.equals(monitoringRoomFilter.getItemAt(i)))monitoringRoomFilter.setSelectedIndex(i);
                    applyMonitoringFilters();
                } catch(Exception failure) {
                    System.err.println("Could not refresh exam supervision table: "+failure.getClass().getSimpleName());
                }
            }
        }.execute();
    }

    private void applyMonitoringFilters() {
        if(monitoringTable==null||!(monitoringTable.getRowSorter() instanceof javax.swing.table.TableRowSorter<?> sorter))return;
        String selectedRoom=monitoringRoomFilter==null?"Tất cả phòng":String.valueOf(monitoringRoomFilter.getSelectedItem());
        String selectedStatus=monitoringStatusFilter==null?"Tất cả trạng thái":String.valueOf(monitoringStatusFilter.getSelectedItem());
        @SuppressWarnings("unchecked") javax.swing.table.TableRowSorter<DefaultTableModel> typed=(javax.swing.table.TableRowSorter<DefaultTableModel>)sorter;
        typed.setRowFilter(new javax.swing.RowFilter<>() {
            public boolean include(Entry<? extends DefaultTableModel,? extends Integer> entry) {
                String room=String.valueOf(entry.getValue(2))+" — "+entry.getValue(3);
                String state=String.valueOf(entry.getValue(7));
                return ("Tất cả phòng".equals(selectedRoom)||selectedRoom.equals(room))
                        &&("Tất cả trạng thái".equals(selectedStatus)||selectedStatus.equals(state));
            }
        });
    }

    private Object[] selectedMonitoringRow() {
        int view=monitoringTable==null?-1:monitoringTable.getSelectedRow();if(view<0)return null;
        int row=monitoringTable.convertRowIndexToModel(view);Object[] values=new Object[monitoringModel.getColumnCount()];
        for(int col=0;col<values.length;col++)values[col]=monitoringModel.getValueAt(row,col);return values;
    }

    private void warnSelectedParticipant() {
        if(!requireAdmin())return;Object[] row=selectedMonitoringRow();if(row==null){JOptionPane.showMessageDialog(this,"Chọn một thí sinh đang thi trước.");return;}
        String message=JOptionPane.showInputDialog(this,"Nội dung cảnh cáo gửi tới Client:","Cảnh cáo thí sinh",JOptionPane.WARNING_MESSAGE);
        if(message==null||message.isBlank())return;
        long examId=((Number)row[0]).longValue(),roomId=((Number)row[1]).longValue(),userId=((Number)row[6]).longValue();
        performMonitoringAction("Đang gửi cảnh cáo…",()->{
            supervisionDao.recordAction(examId,roomId,userId,"WARNING",adminUsername,message.trim());
            registry.sendToUser(userId,"EXAM_WARNING",java.util.Map.of("examId",examId,"message",message.trim(),"actor",adminUsername));
        });
    }

    private void blockSelectedParticipant() {
        if(!requireAdmin())return;Object[] row=selectedMonitoringRow();if(row==null){JOptionPane.showMessageDialog(this,"Chọn một thí sinh trước.");return;}
        JTextField reason=new JTextField("Vi phạm quy chế phòng thi",28);if(JOptionPane.showConfirmDialog(this,reason,"Lý do chặn khỏi phòng "+row[2],JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        if(reason.getText().isBlank()){JOptionPane.showMessageDialog(this,"Nhập lý do chặn.");return;}
        if(ConfirmDialog.showYesNo(this,"Chặn "+row[4]+" khỏi phòng "+row[2]+"? Chỉ ảnh hưởng phòng này.","Xác nhận chặn")!=JOptionPane.YES_OPTION)return;
        long examId=((Number)row[0]).longValue(),roomId=((Number)row[1]).longValue(),userId=((Number)row[6]).longValue();String why=reason.getText().trim();
        performMonitoringAction("Đang chặn thí sinh…",()->{
            supervisionDao.block(examId,roomId,userId,adminUsername,why);roomDao.leave(roomId,userId);
            ClientPeer peer=registry.authenticatedPeer(userId);if(peer!=null)peer.joinedRooms().remove(roomId);
            registry.sendToUser(userId,"EXAM_BLOCKED",java.util.Map.of("examId",examId,"roomId",roomId,"reason",why));
            registry.broadcastRoom(roomId,"ROOM_MEMBER_CHANGED",java.util.Map.of("roomId",roomId,"userId",userId,"event","BLOCKED"));
            registry.broadcastAll("ROOMS_CHANGED",java.util.Map.of("roomId",roomId));
        });
    }

    private void unblockSelectedParticipant() {
        if(!requireAdmin())return;Object[] row=selectedMonitoringRow();if(row==null){JOptionPane.showMessageDialog(this,"Chọn một thí sinh trước.");return;}
        long examId=((Number)row[0]).longValue(),roomId=((Number)row[1]).longValue(),userId=((Number)row[6]).longValue();
        performMonitoringAction("Đang bỏ chặn…",()->{
            if(!supervisionDao.unblock(examId,roomId,userId,adminUsername,"Bỏ chặn từ Server Console."))throw new vn.vocaclass.common.AppException("Thí sinh không bị chặn trong phòng này.");
            registry.sendToUser(userId,"EXAM_UNBLOCKED",java.util.Map.of("examId",examId,"roomId",roomId,"message","Quản trị viên đã bỏ chặn. Bạn có thể tham gia lại nếu bài thi còn hoạt động."));
        });
    }

    private void disconnectSelectedParticipant() {
        if(!requireAdmin())return;Object[] row=selectedMonitoringRow();if(row==null){JOptionPane.showMessageDialog(this,"Chọn một thí sinh trước.");return;}
        long examId=((Number)row[0]).longValue(),roomId=((Number)row[1]).longValue(),userId=((Number)row[6]).longValue();
        if(ConfirmDialog.showYesNo(this,"Ngắt kết nối Client của "+row[4]+"? Đáp án đã lưu vẫn được giữ.","Ngắt kết nối")!=JOptionPane.YES_OPTION)return;
        performMonitoringAction("Đang ngắt Client…",()->{
            supervisionDao.recordAction(examId,roomId,userId,"DISCONNECT",adminUsername,"Ngắt kết nối từ Server Console.");
            registry.sendToUser(userId,"SERVER_DISCONNECT",java.util.Map.of("reason","Quản trị viên đã ngắt kết nối Client."));
            registry.disconnectUser(userId);
        });
    }

    @FunctionalInterface private interface MonitoringAction { void run() throws Exception; }
    private void performMonitoringAction(String progress,MonitoringAction action) {
        new SwingWorker<Void,Void>() {
            protected Void doInBackground() throws Exception { action.run();return null; }
            protected void done() { try { get();registry.notifySupervisionChanged(); }catch(Exception failure){Throwable cause=failure.getCause();JOptionPane.showMessageDialog(ServerFrame.this,"Thao tác không thành công: "+(cause==null?failure.getMessage():cause.getMessage()),"Lỗi giám sát",JOptionPane.ERROR_MESSAGE);} }
        }.execute();
    }

    private void showSelectedSupervisionHistory() {
        if(!requireAdmin())return;Object[] row=selectedMonitoringRow();if(row==null){JOptionPane.showMessageDialog(this,"Chọn một thí sinh trước.");return;}
        long examId=((Number)row[0]).longValue(),userId=((Number)row[6]).longValue();
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground() throws Exception {return supervisionDao.eventHistory(examId,userId);}
            protected void done() {try{var events=get();DefaultTableModel model=model("Sự kiện","Hành vi","Thời lượng (ms)","Lý do / nội dung","Thực hiện bởi","Thời gian Server");for(var event:events)model.addRow(new Object[]{event.get("type"),event.get("violationType"),event.get("durationMillis"),event.get("reason"),event.get("actor"),DateTimeFormats.formatInstant(event.get("serverReceivedAt"))});JTable table=new JTable(model);table.setAutoCreateRowSorter(true);table.setFillsViewportHeight(true);JOptionPane.showMessageDialog(ServerFrame.this,new JScrollPane(table),"Lịch sử giám sát — "+row[4]+" / bài "+examId,JOptionPane.INFORMATION_MESSAGE);}catch(Exception failure){JOptionPane.showMessageDialog(ServerFrame.this,"Không tải được lịch sử giám sát.","Lỗi",JOptionPane.ERROR_MESSAGE);}}
        }.execute();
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
        loadUsers(""); loadRooms(); loadHistory(); loadAccountBlocks();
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

    private void blockSelectedAccount(Component parent) {
        if(!requireAdmin())return;
        int row=selectedRow(usersModel,parent);if(row<0){JOptionPane.showMessageDialog(this,"Chọn một tài khoản USER trước.");return;}
        long userId=Long.parseLong(String.valueOf(usersModel.getValueAt(row,0)));
        String username=String.valueOf(usersModel.getValueAt(row,1));
        JTextField reason=new JTextField("Vi phạm quy định sử dụng",28);
        if(JOptionPane.showConfirmDialog(this,reason,"Lý do khóa tài khoản "+username,JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        if(reason.getText().isBlank()){JOptionPane.showMessageDialog(this,"Nhập lý do khóa tài khoản.");return;}
        if(ConfirmDialog.showYesNo(this,"Khóa tài khoản "+username+"? Tài khoản sẽ không đăng nhập được và phiên đang mở sẽ bị ngắt.","Xác nhận khóa tài khoản")!=JOptionPane.YES_OPTION)return;
        String why=reason.getText().trim();
        runAccessAction("Đã khóa tài khoản "+username+".",()->{accessControlDao.blockAccount(userId,adminUsername,why);registry.disconnectUser(userId);});
    }

    private void unblockSelectedAccount(Component parent) {
        if(!requireAdmin())return;
        int row=selectedRow(usersModel,parent);if(row<0){JOptionPane.showMessageDialog(this,"Chọn một tài khoản trước.");return;}
        long userId=Long.parseLong(String.valueOf(usersModel.getValueAt(row,0)));
        String username=String.valueOf(usersModel.getValueAt(row,1));
        if(ConfirmDialog.showYesNo(this,"Mở khóa tài khoản "+username+"?","Xác nhận mở khóa")!=JOptionPane.YES_OPTION)return;
        runAccessAction("Đã mở khóa tài khoản "+username+".",()->accessControlDao.unblockAccount(userId,adminUsername));
    }

    private void unblockSelectedBlockedAccount() {
        if(!requireAdmin())return;
        int view=accountBlocksTable==null?-1:accountBlocksTable.getSelectedRow();
        if(view<0){JOptionPane.showMessageDialog(this,"Chọn một tài khoản trong danh sách bị chặn trước.");return;}
        int row=accountBlocksTable.convertRowIndexToModel(view);
        long userId=Long.parseLong(String.valueOf(accountBlocksModel.getValueAt(row,0)));
        String username=String.valueOf(accountBlocksModel.getValueAt(row,1));
        if(ConfirmDialog.showYesNo(this,"Mở khóa tài khoản "+username+"?","Xác nhận mở khóa")!=JOptionPane.YES_OPTION)return;
        runAccessAction("Đã mở khóa tài khoản "+username+".",()->accessControlDao.unblockAccount(userId,adminUsername));
    }

    private void blockSelectedConnectionIp() {
        if(!requireAdmin())return;
        int view=connectionsTable==null?-1:connectionsTable.getSelectedRow();
        if(view<0){JOptionPane.showMessageDialog(this,"Chọn một Client trong danh sách kết nối trước.");return;}
        int row=connectionsTable.convertRowIndexToModel(view);
        blockIpDialog(String.valueOf(connectionsModel.getValueAt(row,0)));
    }

    private void blockIpDialog(String initialIp) {
        if(!requireAdmin())return;
        JTextField ip=new JTextField(initialIp==null?"":initialIp,22);
        JTextField reason=new JTextField("Phát tán yêu cầu gây lỗi ứng dụng",28);
        JPanel form=new JPanel(new GridLayout(0,1,6,6));form.add(new JLabel("Địa chỉ IPv4/IPv6"));form.add(ip);form.add(new JLabel("Lý do"));form.add(reason);
        if(JOptionPane.showConfirmDialog(this,form,"Chặn địa chỉ IP",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        if(ip.getText().isBlank()||reason.getText().isBlank()){JOptionPane.showMessageDialog(this,"Nhập địa chỉ IP và lý do.");return;}
        String input=ip.getText().trim(),why=reason.getText().trim();
        if(ConfirmDialog.showYesNo(this,"Chặn "+input+" trên TCP/TLS và HTTPS? Các Client dùng chung IP này đều sẽ bị từ chối.","Xác nhận chặn IP")!=JOptionPane.YES_OPTION)return;
        runAccessAction("Đã chặn IP "+input+" và ngắt các kết nối hiện tại.",()->{
            String canonical=AccessControlDao.canonicalIp(input);
            accessControlDao.blockIp(canonical,adminUsername,why);
            registry.disconnectIp(canonical);
        });
    }

    private void unblockSelectedIp() {
        if(!requireAdmin())return;
        int view=ipBlocksTable==null?-1:ipBlocksTable.getSelectedRow();
        if(view<0){JOptionPane.showMessageDialog(this,"Chọn một IP trong danh sách trước.");return;}
        int row=ipBlocksTable.convertRowIndexToModel(view);String ip=String.valueOf(ipBlocksModel.getValueAt(row,0));
        if(ConfirmDialog.showYesNo(this,"Bỏ chặn IP "+ip+"?","Xác nhận bỏ chặn IP")!=JOptionPane.YES_OPTION)return;
        runAccessAction("Đã bỏ chặn IP "+ip+".",()->{
            if(!accessControlDao.unblockIp(ip,adminUsername))throw new vn.vocaclass.common.AppException("IP này hiện không bị chặn.");
        });
    }

    @FunctionalInterface private interface AccessAction { void run() throws Exception; }
    private void runAccessAction(String successMessage,AccessAction action) {
        new SwingWorker<Void,Void>() {
            protected Void doInBackground()throws Exception{action.run();return null;}
            protected void done(){
                try{get();loadUsers("");loadIpBlocks();loadAccountBlocks();JOptionPane.showMessageDialog(ServerFrame.this,successMessage);}
                catch(Exception failure){JOptionPane.showMessageDialog(ServerFrame.this,"Không thực hiện được: "+accessControlError(failure),"Lỗi quản trị",JOptionPane.ERROR_MESSAGE);}
            }
        }.execute();
    }

    private String accessControlError(Throwable failure) {
        for(Throwable cause=failure;cause!=null;cause=cause.getCause())
            if(cause instanceof java.sql.SQLException sql && ("42S02".equals(sql.getSQLState())||sql.getErrorCode()==1146))
                return "Database chưa có bảng quản trị khóa. Hãy import database/12_server_access_blocks.sql trên vocaclass_db rồi thử lại.";
        Throwable cause=failure.getCause();return cause==null?String.valueOf(failure.getMessage()):String.valueOf(cause.getMessage());
    }

    private void loadIpBlocks() {
        if(!adminReady||ipBlocksTable==null)return;
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground()throws Exception{return accessControlDao.listIpBlocks();}
            protected void done(){try{ipBlocksModel.setRowCount(0);for(var item:get())ipBlocksModel.addRow(new Object[]{item.get("ipAddress"),item.get("reason"),item.get("blockedBy"),DateTimeFormats.formatInstant(item.get("blockedAt"))});}catch(Exception failure){if(!accessMigrationNoticeShown&&isMissingAccessTable(failure)){accessMigrationNoticeShown=true;JOptionPane.showMessageDialog(ServerFrame.this,"Chức năng chặn tài khoản/IP chưa được cài trong Database. Import database/12_server_access_blocks.sql trên vocaclass_db. Client vẫn kết nối được trong lúc này.","Cần cập nhật Database",JOptionPane.INFORMATION_MESSAGE);}else System.err.println("Could not load Server IP block list.");}}
        }.execute();
    }

    private void loadAccountBlocks() {
        if(!adminReady||accountBlocksTable==null)return;
        new SwingWorker<List<java.util.Map<String,Object>>,Void>() {
            protected List<java.util.Map<String,Object>> doInBackground()throws Exception{return accessControlDao.listAccountBlocks();}
            protected void done(){
                try{
                    accountBlocksModel.setRowCount(0);
                    for(var item:get())accountBlocksModel.addRow(new Object[]{item.get("userId"),item.get("username"),item.get("reason"),item.get("blockedBy"),DateTimeFormats.formatInstant(item.get("blockedAt"))});
                }catch(Exception failure){
                    if(!accessMigrationNoticeShown&&isMissingAccessTable(failure)){
                        accessMigrationNoticeShown=true;
                        JOptionPane.showMessageDialog(ServerFrame.this,"Chức năng chặn tài khoản/IP chưa được cài trong Database. Import database/12_server_access_blocks.sql trên vocaclass_db.","Cần cập nhật Database",JOptionPane.INFORMATION_MESSAGE);
                    }else System.err.println("Could not load Server account block list.");
                }
            }
        }.execute();
    }

    private static boolean isMissingAccessTable(Throwable failure) {
        for(Throwable cause=failure;cause!=null;cause=cause.getCause())
            if(cause instanceof java.sql.SQLException sql && ("42S02".equals(sql.getSQLState())||sql.getErrorCode()==1146))return true;
        return false;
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
