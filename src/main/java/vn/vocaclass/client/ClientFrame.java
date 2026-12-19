package vn.vocaclass.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import vn.vocaclass.client.net.ClientConnection;
import vn.vocaclass.client.net.HttpsApiClient;
import vn.vocaclass.client.net.ServerDiscoveryClient;
import vn.vocaclass.common.ApiEnvelope;
import vn.vocaclass.common.ConfirmDialog;
import vn.vocaclass.common.DateTimeFormats;
import vn.vocaclass.common.Response;
import vn.vocaclass.common.TlsSupport;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.util.*;
import java.util.List;
import java.util.function.Consumer;

/** Java Swing desktop Client with certificate-pinned LAN discovery and existing TCP/HTTPS services. */
public final class ClientFrame extends JFrame {
    private static final String TLS_CERTIFICATE_RESOURCE = "/tls/vocaclass-server.crt";
    private static final Color CONTENT_BG = ClientTheme.CONTENT, PANEL = ClientTheme.CARD;
    private static final Color BLUE = Color.BLACK, TEXT = Color.BLACK, MUTED = Color.BLACK;
    private static final Color SIDEBAR = ClientTheme.LIGHT_BLUE, BORDER = ClientTheme.BORDER, NAV_SELECTED = ClientTheme.CREAM;
    private final ClientConnection connection = new ClientConnection();
    private final ServerDiscoveryClient discovery = new ServerDiscoveryClient();
    private final Object connectionLock = new Object();
    private volatile HttpsApiClient httpsApi;
    private volatile String connectionId;
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);
    private final JLabel status = new JLabel("Đang kết nối bảo mật tới máy chủ…");
    private final JLabel authStatus = new JLabel("Đang kết nối bảo mật tới máy chủ…");
    private final JLabel accountLabel = new JLabel("Chưa đăng nhập");
    private final Map<String, JButton> navButtons = new LinkedHashMap<>();
    private final JTextField identifier = new JTextField(20);
    private final JPasswordField password = new JPasswordField(20);
    private JButton loginButton;
    private JButton registerButton;
    private JButton retryConnectionButton;
    private volatile boolean serverReady;
    private volatile boolean closing;
    private volatile boolean retryRequested;
    private volatile SwingWorker<Void, String> discoveryWorker;
    private volatile ServerDiscoveryClient.Candidate activeServer;
    private String displayName;
    private String username;
    private long userId;
    private long selectedRoomId;
    private long activeExamId;
    private ExamDialog currentExamDialog;
    private final Set<Long> shownLeaderboardExamIds=new HashSet<>();
    private JPanel dashboard;
    private final JPanel content = new JPanel(new BorderLayout(12,12));

    private static final List<VocabularyLesson> VOCABULARY_LESSONS = List.of(
            new VocabularyLesson("family", "Bài 1 · Gia đình", "Từ vựng cơ bản về gia đình và người thân.",
                    List.of("family","mother","father","sister","brother","parent","child","cousin"),
                    Map.ofEntries(
                            Map.entry("family", new ExampleText("My family eats dinner together.", "Gia đình tôi ăn tối cùng nhau.")),
                            Map.entry("mother", new ExampleText("My mother is kind.", "Mẹ tôi rất tốt bụng.")),
                            Map.entry("father", new ExampleText("My father reads every evening.", "Bố tôi đọc sách mỗi tối.")),
                            Map.entry("sister", new ExampleText("My sister studies English.", "Chị/em gái tôi học tiếng Anh.")),
                            Map.entry("brother", new ExampleText("My brother plays football.", "Anh/em trai tôi chơi bóng đá.")),
                            Map.entry("parent", new ExampleText("A parent takes care of a child.", "Cha hoặc mẹ chăm sóc con.")),
                            Map.entry("child", new ExampleText("The child is reading a book.", "Đứa trẻ đang đọc sách.")),
                            Map.entry("cousin", new ExampleText("My cousin lives in Hanoi.", "Anh/chị/em họ tôi sống ở Hà Nội."))
                    )),
            new VocabularyLesson("school", "Bài 2 · Trường học", "Những từ thường gặp trong lớp học và giờ học.",
                    List.of("school","teacher","student","class","book","study","learn","question"),
                    Map.ofEntries(
                            Map.entry("school", new ExampleText("We walk to school together.", "Chúng tôi cùng đi bộ đến trường.")),
                            Map.entry("teacher", new ExampleText("The teacher explains the new word.", "Giáo viên giải thích từ mới.")),
                            Map.entry("student", new ExampleText("The student asks a question.", "Học sinh đặt một câu hỏi.")),
                            Map.entry("class", new ExampleText("Our class starts at eight.", "Lớp chúng tôi bắt đầu lúc tám giờ.")),
                            Map.entry("book", new ExampleText("I borrowed a book from the library.", "Tôi mượn một quyển sách từ thư viện.")),
                            Map.entry("study", new ExampleText("I study English after dinner.", "Tôi học tiếng Anh sau bữa tối.")),
                            Map.entry("learn", new ExampleText("We learn five new words today.", "Hôm nay chúng tôi học năm từ mới.")),
                            Map.entry("question", new ExampleText("Please answer the question.", "Hãy trả lời câu hỏi."))
                    )),
            new VocabularyLesson("city", "Bài 3 · Thành phố & đi lại", "Từ vựng dùng khi di chuyển và hỏi đường.",
                    List.of("city","street","road","bus","train","station","hotel","ticket"),
                    Map.ofEntries(
                            Map.entry("city", new ExampleText("The city is busy in the morning.", "Thành phố nhộn nhịp vào buổi sáng.")),
                            Map.entry("street", new ExampleText("The street is quiet at night.", "Con phố yên tĩnh vào ban đêm.")),
                            Map.entry("road", new ExampleText("They crossed the road safely.", "Họ băng qua đường an toàn.")),
                            Map.entry("bus", new ExampleText("I take the bus to school.", "Tôi đi xe buýt đến trường.")),
                            Map.entry("train", new ExampleText("The train leaves at nine.", "Tàu khởi hành lúc chín giờ.")),
                            Map.entry("station", new ExampleText("Meet me at the station.", "Gặp tôi ở nhà ga nhé.")),
                            Map.entry("hotel", new ExampleText("We stayed at a small hotel.", "Chúng tôi ở tại một khách sạn nhỏ.")),
                            Map.entry("ticket", new ExampleText("Keep your ticket until the end.", "Hãy giữ vé đến cuối chuyến đi."))
                    ))
    );

    public ClientFrame() {
        super("VocaClass — Client học tập"); setDefaultCloseOperation(WindowConstants.DO_NOTHING_ON_CLOSE); setSize(1040,720); setMinimumSize(new Dimension(800,570)); setLocationRelativeTo(null);
        root.setBackground(CONTENT_BG); root.add(authPanel(),"auth"); root.add(buildDashboard(),"home"); setContentPane(root);
        connection.setEventListener(this::onEvent); connection.setDisconnectListener(reason -> SwingUtilities.invokeLater(() -> {
            if(currentExamDialog!=null)currentExamDialog.stopForDisconnect(reason);
            if(closing)return;serverReady=false;httpsApi=null;connectionId=null;activeServer=null;username=null;displayName=null;userId=0;accountLabel.setText("Chưa đăng nhập");
            updateConnectionButtons(false);cards.show(root,"auth");setStatus("Mất kết nối Server. Client đang tự tìm lại trong mạng LAN…");startDiscoveryLoop();
        }));
        addWindowListener(new java.awt.event.WindowAdapter(){@Override public void windowClosing(java.awt.event.WindowEvent e){ closing=true;SwingWorker<Void,String> worker=discoveryWorker;if(worker!=null)worker.cancel(true);if(connection.isConnected())connection.request("LOGOUT",Map.of());httpsApi=null;connectionId=null;connection.close();dispose(); }});
        cards.show(root,"auth");
        startDiscoveryLoop();
    }
    private JPanel authPanel() {
        JPanel outer=base(); JPanel box=card(); box.setLayout(new BoxLayout(box,BoxLayout.Y_AXIS)); box.setBorder(new EmptyBorder(28,38,28,38));
        box.add(label("VOCACLASS",18,BLUE,true)); box.add(Box.createVerticalStrut(6)); box.add(label("Chào mừng trở lại",25,TEXT,true)); box.add(Box.createVerticalStrut(8)); box.add(label("Đăng nhập tài khoản để tiếp tục học và thi.",14,MUTED,false)); box.add(Box.createVerticalStrut(20));
        box.add(label("Tên đăng nhập",13,TEXT,true)); box.add(Box.createVerticalStrut(5)); box.add(identifier); box.add(Box.createVerticalStrut(12)); box.add(label("Mật khẩu",13,TEXT,true)); box.add(Box.createVerticalStrut(5)); box.add(password); box.add(Box.createVerticalStrut(14));
        loginButton=button("Đăng nhập",true);loginButton.setEnabled(false);loginButton.addActionListener(e->login(loginButton));box.add(loginButton);box.add(Box.createVerticalStrut(10));
        registerButton=button("Tạo tài khoản mới",false);registerButton.setEnabled(false);registerButton.addActionListener(e->register());box.add(registerButton);box.add(Box.createVerticalStrut(10));
        authStatus.setText("Đang tìm Server trong mạng LAN…");authStatus.setForeground(MUTED);box.add(authStatus);
        retryConnectionButton=button("Thử kết nối lại",false);retryConnectionButton.setAlignmentX(Component.LEFT_ALIGNMENT);retryConnectionButton.addActionListener(e->{retryRequested=true;setStatus("Đang tìm lại Server trong mạng LAN…");startDiscoveryLoop();});box.add(Box.createVerticalStrut(6));box.add(retryConnectionButton);
        outer.add(box); return outer;
    }
    private JPanel buildDashboard() {
        dashboard=new JPanel(new BorderLayout()); dashboard.setBackground(CONTENT_BG);
        JPanel top=new JPanel(new BorderLayout());top.setBackground(PANEL);top.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,1,0,BORDER),new EmptyBorder(12,20,12,20)));
        JLabel heading=label("Không gian học tập",16,TEXT,true); accountLabel.setForeground(TEXT);
        top.add(heading,BorderLayout.WEST); top.add(label("Học từ vựng  ·  Luyện tập  ·  Thi nhóm",13,MUTED,false),BorderLayout.EAST);
        dashboard.add(top,BorderLayout.NORTH); dashboard.add(sidebar(),BorderLayout.WEST);
        content.setBackground(CONTENT_BG);content.setBorder(new EmptyBorder(20,22,20,22));dashboard.add(content,BorderLayout.CENTER);
        JPanel foot=new JPanel(new BorderLayout());foot.setBackground(PANEL);foot.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1,0,0,0,BORDER),new EmptyBorder(8,18,8,18)));status.setForeground(MUTED);foot.add(status,BorderLayout.WEST);JLabel protocol=new JLabel("TCP/TLS + HTTPS  •  MySQL chỉ ở Server");protocol.setForeground(MUTED);protocol.setFont(protocol.getFont().deriveFont(12f));foot.add(protocol,BorderLayout.EAST);dashboard.add(foot,BorderLayout.SOUTH);
        return dashboard;
    }
    private JPanel sidebar() {
        JPanel side=new JPanel(new BorderLayout(0,10));side.setBackground(SIDEBAR);side.setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0,0,0,1,BORDER),new EmptyBorder(12,10,12,10)));side.setPreferredSize(new Dimension(226,0));
        JLabel logo=label("VocaClass",20,ClientTheme.NAVY,true);logo.setIcon(ClientTheme.navigationIcon("Bài học từ vựng",ClientTheme.NAVY));logo.setIconTextGap(10);logo.setBorder(new EmptyBorder(4,7,12,4));side.add(logo,BorderLayout.NORTH);
        JPanel menu=new JPanel();menu.setOpaque(false);menu.setLayout(new BoxLayout(menu,BoxLayout.Y_AXIS));
        JLabel section=label("HỌC TẬP",11,MUTED,true);section.setBorder(new EmptyBorder(8,10,8,4));menu.add(section);
        addNav(menu,"Trang chủ",()->showHome());addNav(menu,"Danh sách phòng",()->showRooms());addNav(menu,"Tạo phòng",()->createRoom());
        JLabel study=label("LUYỆN TẬP",11,MUTED,true);study.setBorder(new EmptyBorder(18,10,8,4));menu.add(study);
        addNav(menu,"Học từ vựng",()->showVocabulary());addNav(menu,"Lịch sử & kết quả",()->showHistory());
        addNav(menu,"Bài học từ vựng",()->showVocabularyLessons());
        JPanel profile=new JPanel();profile.setOpaque(false);profile.setLayout(new BoxLayout(profile,BoxLayout.Y_AXIS));
        JLabel caption=label("TÀI KHOẢN",11,MUTED,true);caption.setBorder(new EmptyBorder(8,4,6,4));profile.add(caption);profile.add(accountLabel);
        JButton logout=new ClientTheme.SoftButton("Đăng xuất",ClientTheme.CREAM,Color.BLACK,ClientTheme.ORANGE_HOVER,Color.BLACK);logout.setIcon(ClientTheme.navigationIcon("Đăng xuất",Color.BLACK));logout.setIconTextGap(10);logout.setHorizontalAlignment(SwingConstants.LEFT);logout.setAlignmentX(Component.LEFT_ALIGNMENT);logout.setMaximumSize(new Dimension(Integer.MAX_VALUE,42));logout.addActionListener(e->call("LOGOUT",Map.of(),r->{httpsApi=null;connectionId=null;username=null;displayName=null;userId=0;accountLabel.setText("Chưa đăng nhập");connection.close();cards.show(root,"auth");setStatus("Đã đăng xuất.");}));
        profile.add(Box.createVerticalStrut(8));profile.add(logout);
        JScrollPane menuScroll=new JScrollPane(menu);menuScroll.setBorder(null);menuScroll.setOpaque(false);menuScroll.getViewport().setOpaque(false);menuScroll.setHorizontalScrollBarPolicy(ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);menuScroll.getVerticalScrollBar().setUnitIncrement(18);
        side.add(menuScroll,BorderLayout.CENTER);side.add(profile,BorderLayout.SOUTH);return side;
    }
    private synchronized void startDiscoveryLoop() {
        if(closing||serverReady)return;
        SwingWorker<Void,String> current=discoveryWorker;
        if(current!=null&&!current.isDone())return;
        SwingWorker<Void,String> worker=new SwingWorker<>() {
            @Override protected Void doInBackground() throws Exception {
                javax.net.ssl.SSLContext tls=TlsSupport.clientContextFromCertificateResource(TLS_CERTIFICATE_RESOURCE);
                String expectedFingerprint=TlsSupport.certificateFingerprintFromResource(TLS_CERTIFICATE_RESOURCE);
                int discoveryPort=ClientConfig.integer("CLIENT_DISCOVERY_PORT",vn.vocaclass.common.Protocol.LAN_DISCOVERY_PORT,1,65535);
                while(!isCancelled()&&!serverReady) {
                    publish("Đang tìm Server trong mạng LAN…");
                    try {
                        List<ServerDiscoveryClient.Candidate> found=discovery.discover(discoveryPort,1200);
                        List<ServerDiscoveryClient.Candidate> trusted=distinctServers(found.stream()
                                .filter(candidate->expectedFingerprint.equals(candidate.certificateSha256())).toList());
                        if(!found.isEmpty()&&trusted.isEmpty()) {
                            publish("Đã tìm thấy Server nhưng chứng chỉ không khớp. Client từ chối kết nối để bảo vệ tài khoản.");
                        } else if(!trusted.isEmpty()) {
                            ServerDiscoveryClient.Candidate selected=chooseServer(trusted);
                            if(selected==null){
                                publish("Có nhiều Server cùng mạng. Hãy chọn Server rồi nhấn Thử kết nối lại.");
                                while(!isCancelled()&&!retryRequested)Thread.sleep(200);
                                retryRequested=false;
                                continue;
                            }
                            else {
                                publish("Đã tìm thấy "+selected.serverName()+"; đang xác minh TLS…");
                                try {
                                    connectToServer(selected,tls,expectedFingerprint);
                                    publish("Đã kết nối an toàn tới "+selected.serverName()+". Mời đăng nhập.");
                                    return null;
                                } catch(Exception failure) {
                                    httpsApi=null;connectionId=null;activeServer=null;serverReady=false;connection.close();
                                    publish(serverConnectionError(failure,selected));
                                }
                            }
                        } else publish("Chưa tìm thấy Server. Client sẽ tự tìm lại…");
                    } catch(InterruptedException interrupted) { throw interrupted; }
                    catch(Exception failure) { publish("Lỗi khi tìm Server: "+safeMessage(failure)); }
                    for(int waited=0;waited<3000&&!isCancelled()&&!serverReady;waited+=200) {
                        if(retryRequested){retryRequested=false;break;}
                        Thread.sleep(200);
                    }
                }
                return null;
            }
            @Override protected void process(List<String> messages) {
                if(!messages.isEmpty()&&!serverReady&&!closing)setStatus(messages.get(messages.size()-1));
            }
            @Override protected void done() {
                if(closing||isCancelled())return;
                try {
                    get();
                    if(serverReady&&connection.isConnected()&&httpsApi!=null&&connectionId!=null){
                        updateConnectionButtons(true);setStatus("Đã kết nối an toàn tới "+activeServer.serverName()+" ("+activeServer.address().getHostAddress()+"). Mời đăng nhập.");
                    } else if(!closing) {
                        serverReady=false;updateConnectionButtons(false);setStatus("Kết nối vừa bị đóng. Client đang tìm lại Server…");startDiscoveryLoop();
                    }
                } catch(Exception failure) {
                    serverReady=false;updateConnectionButtons(false);setStatus("Không nạp được chứng chỉ TLS trong ứng dụng: "+safeMessage(failure));
                }
            }
        };
        discoveryWorker=worker;
        worker.execute();
    }

    private ServerDiscoveryClient.Candidate chooseServer(List<ServerDiscoveryClient.Candidate> candidates) throws Exception {
        if(candidates.size()==1)return candidates.get(0);
        if(closing)return null;
        final int[] selected={-1};
        String[] options=candidates.stream().map(ServerDiscoveryClient.Candidate::label).toArray(String[]::new);
        SwingUtilities.invokeAndWait(()->selected[0]=JOptionPane.showOptionDialog(this,
                "Đã tìm thấy nhiều Server có chứng chỉ hợp lệ. Chọn Server muốn dùng:","Chọn Server VocaClass",
                JOptionPane.DEFAULT_OPTION,JOptionPane.QUESTION_MESSAGE,null,options,options[0]));
        return selected[0]>=0&&selected[0]<candidates.size()?candidates.get(selected[0]):null;
    }

    private static List<ServerDiscoveryClient.Candidate> distinctServers(List<ServerDiscoveryClient.Candidate> candidates) {
        Map<String,ServerDiscoveryClient.Candidate> servers=new LinkedHashMap<>();
        for(ServerDiscoveryClient.Candidate candidate:candidates)servers.putIfAbsent(candidate.identity(),candidate);
        return List.copyOf(servers.values());
    }

    private void connectToServer(ServerDiscoveryClient.Candidate candidate,javax.net.ssl.SSLContext tls,
                                  String expectedFingerprint) throws Exception {
        synchronized(connectionLock) {
            if(serverReady&&connection.isConnected()&&httpsApi!=null&&connectionId!=null)return;
            if(!expectedFingerprint.equals(candidate.certificateSha256()))
                throw new javax.net.ssl.SSLHandshakeException("Chứng chỉ Server không khớp chứng chỉ công khai trong ứng dụng.");
            httpsApi=null;connectionId=null;activeServer=null;serverReady=false;
            if(connection.isConnected())connection.close();
            String address=candidate.address().getHostAddress();
            connection.connectTlsPinned(address,candidate.tcpPort(),5000,tls.getSocketFactory());
            Response handshake=connection.request("DEVICE_NAME",Map.of("deviceName","VocaClass Client"))
                    .get(8,java.util.concurrent.TimeUnit.SECONDS);
            if(handshake==null||!handshake.success())throw new java.io.IOException("Server không xác nhận kết nối.");
            JsonObject data=handshake.data()!=null&&handshake.data().isJsonObject()?handshake.data().getAsJsonObject():new JsonObject();
            String id=data.has("connectionId")?data.get("connectionId").getAsString():null;
            if(id==null||id.isBlank())throw new java.io.IOException("Server không gửi mã phiên Client.");
            HttpsApiClient candidateApi=new HttpsApiClient(address,candidate.httpsPort(),tls.getSocketFactory(),expectedFingerprint);
            ApiEnvelope health=candidateApi.get("/api/v1/health");
            if(!health.success())throw new java.io.IOException("HTTPS API Server không sẵn sàng.");
            connectionId=id;httpsApi=candidateApi;activeServer=candidate;serverReady=true;
        }
    }

    private static String safeMessage(Throwable failure) {
        Throwable cause=failure;while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();
        String detail=cause.getMessage();return detail==null||detail.isBlank()?cause.getClass().getSimpleName():detail;
    }

    private void updateConnectionButtons(boolean ready) {
        serverReady=ready;
        if(!SwingUtilities.isEventDispatchThread()){SwingUtilities.invokeLater(()->updateConnectionButtons(ready));return;}
        if(loginButton!=null)loginButton.setEnabled(ready);
        if(registerButton!=null)registerButton.setEnabled(ready);
        if(retryConnectionButton!=null)retryConnectionButton.setEnabled(!ready);
    }

    private void login(JButton button) {
        if(!serverReady){message("Client chưa kết nối Server. Hãy chờ tìm thấy Server hoặc nhấn Thử kết nối lại.",true);return;}
        if(identifier.getText().isBlank()||password.getPassword().length==0){message("Nhập tên đăng nhập và mật khẩu.",true);return;}
        if(button!=null)button.setEnabled(false);
        JsonObject data=new JsonObject();data.addProperty("identifier",identifier.getText().trim());data.addProperty("password",new String(password.getPassword()));data.addProperty("deviceName","VocaClass Client");
        callHttps("/api/v1/auth/login",data,response->{if(button!=null)button.setEnabled(serverReady);if(!response.success()){message(response.message(),true);return;}JsonObject d=object(response.data());displayName=str(d,"displayName");username=str(d,"username");userId=num(d,"userId");accountLabel.setText(displayName+"  (@"+username+")");cards.show(root,"home");showHome();});
    }
    private void register() {
        if(!serverReady){message("Client chưa kết nối Server. Hãy chờ tìm thấy Server hoặc nhấn Thử kết nối lại.",true);return;}
        JTextField name=new JTextField(),user=new JTextField(),email=new JTextField();JPasswordField pass=new JPasswordField(),confirm=new JPasswordField();
        JPanel form=new JPanel(new GridLayout(0,2,8,8));form.add(new JLabel("Tên hiển thị"));form.add(name);form.add(new JLabel("Tên tài khoản (3–50 ký tự)"));form.add(user);form.add(new JLabel("Email (không bắt buộc)"));form.add(email);form.add(new JLabel("Mật khẩu (tối thiểu 8 ký tự)"));form.add(pass);form.add(new JLabel("Xác nhận mật khẩu"));form.add(confirm);
        if(JOptionPane.showConfirmDialog(this,form,"Đăng ký tài khoản",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;
        if(!Arrays.equals(pass.getPassword(),confirm.getPassword())){message("Mật khẩu xác nhận không khớp.",true);return;}
        JsonObject data=new JsonObject();data.addProperty("displayName",name.getText().trim());data.addProperty("username",user.getText().trim());data.addProperty("email",email.getText().trim());data.addProperty("password",new String(pass.getPassword()));
        callHttps("/api/v1/auth/register",data,response->{message(response.message(),!response.success());if(response.success()){identifier.setText(user.getText().trim());password.setText(new String(pass.getPassword()));login(null);}});
    }
    private void showHome() {
        selectNavigation("Trang chủ");
        JPanel p=page("Xin chào, "+(displayName==null?"người học":displayName),"Phòng học, từ vựng và kết quả của bạn trong một nơi.");
        JPanel tiles=new JPanel(new GridLayout(1,3,12,12));tiles.setOpaque(false);tiles.add(tile("Phòng học","Xem phòng đang mở và tham gia bằng mã.",()->showRooms()));tiles.add(tile("Tạo phòng","Mở phòng học hoặc thi cho bạn bè.",()->createRoom()));tiles.add(tile("Từ vựng","Tra cứu dữ liệu từ MySQL.",()->showVocabulary()));
        JPanel quick=card();quick.setLayout(new BoxLayout(quick,BoxLayout.Y_AXIS));quick.add(label("Tham gia nhanh bằng mã phòng",16,TEXT,true));JPanel join=new JPanel(new FlowLayout(FlowLayout.LEFT));join.setOpaque(false);JTextField code=new JTextField(12);JPasswordField roomPassword=new JPasswordField(12);JButton go=button("Tham gia",true);go.addActionListener(e->joinRoom(code.getText().trim(),new String(roomPassword.getPassword())));join.add(code);join.add(new JLabel("Mật khẩu nếu có:"));join.add(roomPassword);join.add(go);quick.add(Box.createVerticalStrut(10));quick.add(join);
        JPanel body=new JPanel(new BorderLayout(0,14));body.setOpaque(false);body.add(tiles,BorderLayout.NORTH);body.add(quick,BorderLayout.CENTER);p.add(body,BorderLayout.CENTER);
        content.removeAll();content.add(p);content.revalidate();content.repaint();
    }
    private void showRooms() {
        selectNavigation("Danh sách phòng");
        JPanel page=page("Danh sách phòng","Phòng đang hoạt động từ Server. Tìm theo tên hoặc mã phòng.");JPanel tools=new JPanel(new FlowLayout(FlowLayout.LEFT));tools.setOpaque(false);JTextField query=new JTextField(22);JButton search=button("Tìm",true),refresh=button("Làm mới",false);tools.add(query);tools.add(search);tools.add(refresh);
        JPanel list=new JPanel();list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));list.setOpaque(false);JScrollPane scroll=new JScrollPane(list);scroll.setBorder(null);scroll.getViewport().setBackground(CONTENT_BG);scroll.setOpaque(false);JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.add(tools,BorderLayout.NORTH);body.add(scroll,BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        Consumer<String> load=q->call("ROOM_LIST",Map.of("search",q),r->{list.removeAll();if(r.success()&&object(r).has("rooms")){JsonArray rooms=object(r).getAsJsonArray("rooms");for(JsonElement el:rooms)list.add(roomCard(el.getAsJsonObject()));}if(list.getComponentCount()==0)list.add(label("Chưa có phòng phù hợp.",15,MUTED,false));list.revalidate();list.repaint();});
        search.addActionListener(e->load.accept(query.getText().trim()));query.addActionListener(e->load.accept(query.getText().trim()));refresh.addActionListener(e->load.accept(query.getText().trim()));load.accept("");content.removeAll();content.add(page);content.revalidate();content.repaint();
    }
    private JPanel roomCard(JsonObject room) {
        boolean owner=isRoomOwner(room);
        JPanel c=card();c.setLayout(new BorderLayout(12,8));
        JPanel labels=new JPanel(new GridLayout(0,1,3,3));labels.setOpaque(false);
        String lock=bool(room,"hasPassword")?"  🔒":"";
        labels.add(label(str(room,"name")+lock,17,TEXT,true));
        labels.add(label("Mã "+str(room,"roomCode")+"  •  Chủ phòng: "+str(room,"ownerName"),13,MUTED,false));
        labels.add(label("Câu hỏi: "+num(room,"questionCount")+"  •  Thành viên: "+num(room,"memberCount")+" / "+num(room,"maxMembers")+"  •  "+str(room,"status"),13,MUTED,false));
        JPanel actions=new JPanel();actions.setOpaque(false);actions.setLayout(new BoxLayout(actions,BoxLayout.Y_AXIS));
        JButton join=button(owner?"Mở phòng":"Tham gia",true);
        join.addActionListener(e->{if(owner){showRoomDetail(room);return;}JPasswordField pw=new JPasswordField(14);String value="";if(bool(room,"hasPassword")){if(JOptionPane.showConfirmDialog(this,pw,"Nhập mật khẩu phòng",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;value=new String(pw.getPassword());}joinRoom(str(room,"roomCode"),value);});
        actions.add(join);
        if(owner){JButton edit=button("Sửa phòng",false),close=button("Xóa phòng",false);edit.addActionListener(e->editRoom(room));close.addActionListener(e->closeRoom(room));actions.add(Box.createVerticalStrut(5));actions.add(edit);actions.add(Box.createVerticalStrut(5));actions.add(close);}
        c.add(labels,BorderLayout.CENTER);c.add(actions,BorderLayout.EAST);c.setMaximumSize(new Dimension(Integer.MAX_VALUE,160));return c;
    }
    private void createRoom() {
        selectNavigation("Tạo phòng");
        JTextField name=new JTextField("Phòng VocaClass",22),durationMinutes=new JTextField("10",5);
        JSpinner questions=new JSpinner(new SpinnerNumberModel(4,1,100,1));
        JPasswordField password=new JPasswordField(18);JSpinner capacity=new JSpinner(new SpinnerNumberModel(20,2,200,1));
        JSpinner maxViolations=new JSpinner(new SpinnerNumberModel(3,1,20,1));
        JComboBox<String> violationAction=violationActionSelector("BLOCK");
        JPanel form=new JPanel(new GridLayout(0,2,8,8));form.add(new JLabel("Tên phòng"));form.add(name);form.add(new JLabel("Số câu hỏi"));form.add(questions);
        form.add(new JLabel("Thời gian làm bài (phút, 1–120)"));form.add(durationMinutes);form.add(new JLabel("Mật khẩu (để trống nếu không cần)"));form.add(password);
        form.add(new JLabel("Số người tối đa"));form.add(capacity);form.add(new JLabel("Số lần vi phạm cho phép"));form.add(maxViolations);
        form.add(new JLabel("Xử lý khi vượt giới hạn"));form.add(violationAction);
        int durationSeconds;
        while(true){if(JOptionPane.showConfirmDialog(this,form,"Tạo phòng học/thi",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;try{int minutes=Integer.parseInt(durationMinutes.getText().trim());if(minutes<1||minutes>120)throw new NumberFormatException();durationSeconds=minutes*60;break;}catch(NumberFormatException invalid){JOptionPane.showMessageDialog(this,"Thời gian phải là số nguyên từ 1 đến 120 phút.","Thời gian không hợp lệ",JOptionPane.WARNING_MESSAGE);durationMinutes.requestFocusInWindow();durationMinutes.selectAll();}}
        Map<String,Object> data=Map.of("name",name.getText().trim(),"questionCount",questions.getValue(),"durationSeconds",durationSeconds,"password",new String(password.getPassword()),"maxMembers",capacity.getValue(),"maxViolations",maxViolations.getValue(),"violationAction",violationActionCode(violationAction));
        call("ROOM_CREATE",data,r->{if(!r.success()){message(r.message(),true);return;}JsonObject d=object(r);selectedRoomId=num(d,"roomId");message("Đã tạo phòng. Mã phòng: "+str(d,"roomCode"),false);showRooms();});
    }
    private void joinRoom(String code,String roomPassword) { call("ROOM_JOIN",Map.of("roomCode",code,"password",roomPassword),r->{if(!r.success()){message(r.message(),true);return;}JsonObject d=object(r);selectedRoomId=num(d,"roomId");message("Bạn đã tham gia phòng "+str(d,"roomCode"),false);showRoomDetail(d);call("EXAM_RESUME",Map.of("roomId",num(d,"roomId")),resume->{if(resume.success())launchExam(object(resume));});}); }
    private void showRoomDetail(JsonObject room) {
        JPanel p=page("Phòng "+str(room,"name"),"Mã phòng: "+str(room,"roomCode")+"  •  "+num(room,"memberCount")+" thành viên");JPanel actions=new JPanel(new FlowLayout(FlowLayout.LEFT));actions.setOpaque(false);JButton members=button("Danh sách thành viên",false),start=button("Bắt đầu bài thi chung",true),leave=button("Rời phòng",false);actions.add(members);actions.add(start);actions.add(leave);
        if(isRoomOwner(room)){JButton edit=button("Sửa phòng",false),close=button("Xóa phòng",false);edit.addActionListener(e->editRoom(room));close.addActionListener(e->closeRoom(room));actions.add(edit);actions.add(close);}
        String policyName=switch(str(room,"violationAction")){case "AUTO_SUBMIT"->"tự động nộp bài";case "BLOCK"->"chặn khỏi phòng";default->"chỉ cảnh báo";};
        long maxViolations=num(room,"maxViolations");if(maxViolations<1)maxViolations=3;
        JTextArea info=new JTextArea("Chủ phòng: "+str(room,"ownerName")+"\nSố câu hỏi đã chọn: "+num(room,"questionCount")+"\nThời gian làm bài: "+(num(room,"durationSeconds")/60)+" phút\nGiới hạn giám sát: "+maxViolations+" lần, khi vượt sẽ "+policyName+".\nBài thi sử dụng cùng bộ câu hỏi và thứ tự cho tất cả thành viên. Server tự chấm và lưu kết quả.");info.setEditable(false);info.setOpaque(false);info.setForeground(TEXT);info.setLineWrap(true);info.setWrapStyleWord(true);JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.add(actions,BorderLayout.NORTH);body.add(info,BorderLayout.CENTER);p.add(body,BorderLayout.CENTER);
        members.addActionListener(e->call("ROOM_MEMBERS",Map.of("roomId",num(room,"roomId")),r->{if(!r.success()){message(r.message(),true);return;}JOptionPane.showMessageDialog(this,prettyArray(object(r).getAsJsonArray("members")),"Thành viên phòng",JOptionPane.INFORMATION_MESSAGE);}));
        start.addActionListener(e->call("EXAM_START",Map.of("roomId",num(room,"roomId")),r->{if(!r.success()){message(r.message(),true);return;}launchExam(object(r));}));
        leave.addActionListener(e->call("ROOM_LEAVE",Map.of("roomId",num(room,"roomId")),r->{if(!r.success())message(r.message(),true);showRooms();}));
        content.removeAll();content.add(p);content.revalidate();content.repaint();
    }
    private boolean isRoomOwner(JsonObject room){return userId>0&&num(room,"ownerId")==userId;}
    private void editRoom(JsonObject room){
        if(!isRoomOwner(room)){message("Chỉ chủ phòng mới được sửa phòng này.",true);return;}
        JTextField name=new JTextField(str(room,"name"),22),durationMinutes=new JTextField(String.valueOf(Math.max(1,num(room,"durationSeconds")/60)),5);JSpinner questions=new JSpinner(new SpinnerNumberModel((int)Math.max(1,num(room,"questionCount")),1,100,1));JSpinner capacity=new JSpinner(new SpinnerNumberModel((int)Math.max(2,num(room,"maxMembers")),2,200,1));
        JSpinner maxViolations=new JSpinner(new SpinnerNumberModel((int)Math.max(1,num(room,"maxViolations")==0?3:num(room,"maxViolations")),1,20,1));
        JComboBox<String> violationAction=violationActionSelector(str(room,"violationAction"));
        JPanel form=new JPanel(new GridLayout(0,2,8,8));form.add(new JLabel("Tên phòng"));form.add(name);form.add(new JLabel("Số câu hỏi"));form.add(questions);form.add(new JLabel("Thời gian làm bài (phút, 1–120)"));form.add(durationMinutes);form.add(new JLabel("Số người tối đa"));form.add(capacity);form.add(new JLabel("Số lần vi phạm cho phép"));form.add(maxViolations);form.add(new JLabel("Xử lý khi vượt giới hạn"));form.add(violationAction);
        int durationSeconds;
        while(true){if(JOptionPane.showConfirmDialog(this,form,"Sửa phòng",JOptionPane.OK_CANCEL_OPTION)!=JOptionPane.OK_OPTION)return;try{int minutes=Integer.parseInt(durationMinutes.getText().trim());if(minutes<1||minutes>120)throw new NumberFormatException();durationSeconds=minutes*60;break;}catch(NumberFormatException invalid){JOptionPane.showMessageDialog(this,"Thời gian phải là số nguyên từ 1 đến 120 phút.","Thời gian không hợp lệ",JOptionPane.WARNING_MESSAGE);durationMinutes.requestFocusInWindow();durationMinutes.selectAll();}}
        call("ROOM_UPDATE",Map.of("roomId",num(room,"roomId"),"name",name.getText().trim(),"questionCount",questions.getValue(),"maxMembers",capacity.getValue(),"durationSeconds",durationSeconds,"maxViolations",maxViolations.getValue(),"violationAction",violationActionCode(violationAction)),r->{if(!r.success()){message(r.message(),true);return;}message(r.message(),false);showRooms();});
    }
    private void closeRoom(JsonObject room){
        if(!isRoomOwner(room)){message("Chỉ chủ phòng mới được xóa phòng này.",true);return;}
        if(ConfirmDialog.showYesNo(this,"Đóng phòng "+str(room,"roomCode")+" khỏi danh sách? Lịch sử thi vẫn được lưu.","Xóa phòng")!=JOptionPane.YES_OPTION)return;
        call("ROOM_CLOSE",Map.of("roomId",num(room,"roomId")),r->{if(!r.success()){message(r.message(),true);return;}selectedRoomId=0;message(r.message(),false);showRooms();});
    }
    private void launchExam(JsonObject exam) {
        long examId=num(exam,"examId");if(examId>0&&activeExamId==examId)return;
        JsonArray questions=exam.getAsJsonArray("questions");if(questions==null||questions.isEmpty()){message("Bài thi không có câu hỏi.",true);return;}
        activeExamId=examId;
        new ExamDialog(this,exam,questions).setVisible(true);
    }
    private void showVocabulary() {
        selectNavigation("Học từ vựng");
        JPanel p=page("Từ vựng tiếng Anh","Tra theo từ hoặc nghĩa, lọc cấp độ CEFR và học từ dữ liệu trên Server.");
        JPanel body=new JPanel(new BorderLayout(0,12));body.setOpaque(false);
        JTextField query=new JTextField();query.setToolTipText("Nhập từ tiếng Anh hoặc nghĩa tiếng Việt");
        JComboBox<String> cefr=new JComboBox<>(new String[]{"Mọi cấp độ","A1","A2","B1","B2","C1","C2"});cefr.setToolTipText("Lọc theo cấp độ CEFR");
        JButton search=button("Tìm từ",true);
        JPanel bar=new JPanel(new BorderLayout(8,0));bar.setOpaque(false);bar.add(query,BorderLayout.CENTER);
        JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);actions.add(new JLabel("CEFR"));actions.add(cefr);actions.add(search);bar.add(actions,BorderLayout.EAST);body.add(bar,BorderLayout.NORTH);
        JPanel cards=new JPanel(new GridLayout(0,2,14,14));cards.setBackground(CONTENT_BG);JScrollPane scroll=new JScrollPane(cards);scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setBackground(CONTENT_BG);body.add(scroll,BorderLayout.CENTER);p.add(body,BorderLayout.CENTER);
        Consumer<String> load=q->{String level="Mọi cấp độ".equals(cefr.getSelectedItem())?"":String.valueOf(cefr.getSelectedItem());cards.removeAll();if(q.isBlank()&&level.isBlank()){cards.add(label("Nhập từ hoặc nghĩa tiếng Việt để bắt đầu tra cứu.",14,MUTED,false));cards.revalidate();cards.repaint();return;}cards.add(label("Đang tìm từ vựng…",14,MUTED,false));cards.revalidate();cards.repaint();JsonObject request=new JsonObject();request.addProperty("query",q);request.addProperty("cefrLevel",level);callHttps("/api/v1/vocabulary/search",request,response->{cards.removeAll();if(!response.success()){cards.add(label(response.message(),14,MUTED,false));}else{JsonArray items=array(response.data(),"items");if(items.isEmpty())cards.add(label("Không tìm thấy từ phù hợp ở cấp độ này.",14,MUTED,false));else for(JsonElement item:items)if(item.isJsonObject())cards.add(vocabularyCard(item.getAsJsonObject()));}cards.revalidate();cards.repaint();});};
        search.addActionListener(e->load.accept(query.getText().trim()));query.addActionListener(e->load.accept(query.getText().trim()));cefr.addActionListener(e->load.accept(query.getText().trim()));
        cards.add(label("Nhập từ hoặc nghĩa tiếng Việt để bắt đầu tra cứu.",14,MUTED,false));content.removeAll();content.add(p);content.revalidate();content.repaint();
    }
    private JPanel vocabularyCard(JsonObject value) {
        JPanel item=card();item.setLayout(new BoxLayout(item,BoxLayout.Y_AXIS));item.setBorder(new EmptyBorder(16,18,16,18));
        JPanel title=new JPanel(new BorderLayout(8,0));title.setOpaque(false);JLabel word=label(str(value,"word"),20,BLUE,true);JLabel pos=label(str(value,"partOfSpeech"),13,MUTED,false);title.add(word,BorderLayout.WEST);title.add(pos,BorderLayout.EAST);item.add(title);
        String ipa=formatIpa(str(value,"ipa"));if(!ipa.isBlank()){JLabel transcription=label(ipa,14,BLUE,false);transcription.setBorder(new EmptyBorder(5,0,7,0));item.add(transcription);}
        addVocabularyText(item,"Nghĩa",str(value,"meaningVi"),true);
        addVocabularyText(item,"Ví dụ",str(value,"exampleEn"),false);
        String translation=str(value,"exampleVi");addVocabularyText(item,"Dịch ví dụ",translation.isBlank()?"Chưa có trong bộ dữ liệu này.":translation,false);
        return item;
    }
    private static String formatIpa(String transcription){if(transcription==null||transcription.isBlank())return "";StringJoiner formatted=new StringJoiner("  ·  ");for(String item:transcription.split("\\s*;\\s*")){String value=item.trim();if(value.isEmpty())continue;formatted.add(value.startsWith("/")&&value.endsWith("/")?value:"/"+value+"/");}return formatted.toString();}
    private void addVocabularyText(JPanel card,String heading,String text,boolean bold) {
        if(text==null||text.isBlank())return;
        JLabel label=label(heading,12,MUTED,true);label.setBorder(new EmptyBorder(7,0,2,0));card.add(label);
        JTextArea contentBlock=new JTextArea(text,3,24);contentBlock.setEditable(false);contentBlock.setLineWrap(true);contentBlock.setWrapStyleWord(true);contentBlock.setOpaque(false);contentBlock.setForeground(TEXT);contentBlock.setFont(contentBlock.getFont().deriveFont(bold?Font.BOLD:Font.PLAIN,14f));contentBlock.setBorder(null);card.add(contentBlock);
    }
    private void showVocabularyLessons(){
        selectNavigation("Bài học từ vựng");
        JPanel page=page("Bài học theo chủ đề","Từ, phiên âm và nghĩa được lấy từ từ điển của Server. Mỗi bài có 8 từ kèm câu ví dụ.");
        JPanel grid=new JPanel(new GridLayout(0,2,14,14));grid.setBackground(CONTENT_BG);
        for(VocabularyLesson lesson:VOCABULARY_LESSONS){
            JPanel tile=card();tile.setLayout(new BoxLayout(tile,BoxLayout.Y_AXIS));
            tile.add(label(lesson.title(),18,TEXT,true));tile.add(Box.createVerticalStrut(8));
            tile.add(label(lesson.description(),14,MUTED,false));tile.add(Box.createVerticalStrut(8));
            tile.add(label(lesson.words().size()+" từ  •  Học bằng thẻ và tự kiểm tra",12,BLUE,true));tile.add(Box.createVerticalStrut(12));
            JButton open=button("Mở bài học",true);open.setAlignmentX(Component.LEFT_ALIGNMENT);open.addActionListener(e->loadVocabularyLesson(lesson));tile.add(open);
            grid.add(tile);
        }
        JScrollPane scroll=new JScrollPane(grid);scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setBackground(CONTENT_BG);page.add(scroll,BorderLayout.CENTER);
        content.removeAll();content.add(page);content.revalidate();content.repaint();
    }
    private void loadVocabularyLesson(VocabularyLesson lesson){
        JsonObject request=new JsonObject();JsonArray words=new JsonArray();for(String word:lesson.words())words.add(word);request.add("words",words);
        setStatus("Đang tải bài học từ từ điển Server…");
        callHttps("/api/v1/vocabulary/lesson",request,response->{
            if(!response.success()){message(response.message(),true);return;}
            JsonArray items=array(response.data(),"items");List<JsonObject> deck=new ArrayList<>();
            for(JsonElement item:items)if(item.isJsonObject()){
                JsonObject word=item.getAsJsonObject().deepCopy();ExampleText example=lesson.examples().get(str(word,"word").toLowerCase(Locale.ROOT));
                if(example!=null){if(str(word,"exampleEn").isBlank())word.addProperty("exampleEn",example.english());if(str(word,"exampleVi").isBlank())word.addProperty("exampleVi",example.vietnamese());}
                deck.add(word);
            }
            if(deck.isEmpty()){message("Chưa tìm thấy từ trong bài. Hãy kiểm tra dữ liệu từ vựng đã được nạp vào MySQL.",true);return;}
            showVocabularyLessonDeck(lesson,deck);
        });
    }
    private void showVocabularyLessonDeck(VocabularyLesson lesson,List<JsonObject> deck){
        selectNavigation("Bài học từ vựng");
        JPanel page=page(lesson.title(),lesson.description()+"  •  "+deck.size()+" / "+lesson.words().size()+" từ có trong từ điển.");
        JPanel top=new JPanel(new FlowLayout(FlowLayout.LEFT));top.setOpaque(false);JButton back=button("← Danh sách bài",false),flashcards=button("Học theo thẻ",true);back.addActionListener(e->showVocabularyLessons());flashcards.addActionListener(e->new LessonFlashcardDialog(this,lesson,deck).setVisible(true));top.add(back);top.add(flashcards);
        JPanel cards=new JPanel(new GridLayout(0,2,14,14));cards.setBackground(CONTENT_BG);for(JsonObject word:deck)cards.add(vocabularyCard(word));
        JScrollPane scroll=new JScrollPane(cards);scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setBackground(CONTENT_BG);
        JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.add(top,BorderLayout.NORTH);body.add(scroll,BorderLayout.CENTER);page.add(body,BorderLayout.CENTER);
        content.removeAll();content.add(page);content.revalidate();content.repaint();setStatus("Đã tải "+deck.size()+" từ cho "+lesson.title()+".");
    }
    private void showHistory() {
        selectNavigation("Lịch sử & kết quả");
        JPanel p=page("Lịch sử học tập","Các bài thi đã lưu cho tài khoản của bạn.");JPanel list=new JPanel();list.setLayout(new BoxLayout(list,BoxLayout.Y_AXIS));list.setOpaque(false);JScrollPane scroll=new JScrollPane(list);scroll.setBorder(BorderFactory.createEmptyBorder());scroll.setOpaque(false);scroll.getViewport().setBackground(CONTENT_BG);p.add(scroll,BorderLayout.CENTER);content.removeAll();content.add(p);content.revalidate();content.repaint();
        list.add(label("Đang tải lịch sử…",14,MUTED,false));
        callHttps("/api/v1/study/history",new JsonObject(),response->{list.removeAll();if(!response.success()){list.add(label(response.message(),14,MUTED,false));}else{JsonArray items=array(response.data(),"items");if(items.isEmpty())list.add(label("Chưa có lịch sử làm bài.",14,MUTED,false));else for(JsonElement element:items)if(element.isJsonObject())list.add(historyCard(element.getAsJsonObject()));}list.revalidate();list.repaint();});
    }
    private JPanel historyCard(JsonObject row) {
        JPanel item=card();item.setLayout(new BorderLayout(12,6));item.setBorder(new EmptyBorder(14,18,14,18));
        JPanel info=new JPanel();info.setOpaque(false);info.setLayout(new BoxLayout(info,BoxLayout.Y_AXIS));info.add(label(str(row,"title"),16,TEXT,true));info.add(Box.createVerticalStrut(5));info.add(label("Bắt đầu: "+DateTimeFormats.formatInstant(str(row,"started_at")),13,MUTED,false));info.add(label("Vi phạm giám sát: "+num(row,"violation_count"),12,MUTED,false));
        JPanel result=new JPanel();result.setOpaque(false);result.setLayout(new BoxLayout(result,BoxLayout.Y_AXIS));result.add(label(num(row,"score")+" điểm",18,BLUE,true));result.add(label(str(row,"status"),12,MUTED,false));JButton review=button("Xem",false);review.addActionListener(e->showExamReview(num(row,"exam_session_id")));JButton leaderboard=button("Xếp hạng",false);leaderboard.addActionListener(e->showExamLeaderboard(num(row,"exam_session_id")));result.add(Box.createVerticalStrut(5));result.add(review);result.add(Box.createVerticalStrut(4));result.add(leaderboard);item.add(info,BorderLayout.CENTER);item.add(result,BorderLayout.EAST);item.setMaximumSize(new Dimension(Integer.MAX_VALUE,160));return item;
    }
    private void showExamLeaderboard(long examId) {
        if(examId<=0){message("Mã bài thi trong lịch sử không hợp lệ.",true);return;}
        call("EXAM_LEADERBOARD",Map.of("examId",examId),response->{if(!response.success()){message(response.message(),true);return;}displayLeaderboard(object(response));});
    }
    private void showExamReview(long examId) {
        if(examId<=0){message("Mã bài thi trong lịch sử không hợp lệ.",true);return;}
        JsonObject request=new JsonObject();request.addProperty("examId",examId);
        callHttps("/api/v1/study/review",request,response->{if(!response.success()){message(response.message(),true);return;}showExamReviewDialog(object(response.data()));});
    }
    private void showExamReviewDialog(JsonObject review) {
        JDialog dialog=new JDialog(this,"Xem lại bài thi",true);dialog.setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);dialog.setLayout(new BorderLayout(12,12));
        JPanel content=new JPanel();content.setLayout(new BoxLayout(content,BoxLayout.Y_AXIS));content.setBackground(CONTENT_BG);content.setBorder(new EmptyBorder(16,18,16,18));
        content.add(label(str(review,"title"),20,TEXT,true));content.add(Box.createVerticalStrut(5));content.add(label("Điểm: "+num(review,"score")+"  •  Trạng thái: "+str(review,"status")+"  •  "+DateTimeFormats.formatInstant(str(review,"startedAt")),13,MUTED,false));content.add(Box.createVerticalStrut(14));
        content.add(label("Giám sát: "+num(review,"violationCount")+" lần vi phạm",14,TEXT,true));
        String terminationReason=str(review,"terminationReason");
        if(!terminationReason.isBlank())content.add(label("Lý do kết thúc: "+terminationReason,13,MUTED,false));
        JsonArray supervisionEvents=array(review,"supervisionEvents");
        for(JsonElement item:supervisionEvents){if(!item.isJsonObject())continue;JsonObject event=item.getAsJsonObject();String eventType=str(event,"type");
            if("VIOLATION".equals(eventType)){String detail=DateTimeFormats.formatInstant(str(event,"serverReceivedAt"))+" — "+str(event,"violationType")+" — "+num(event,"durationMillis")+" ms";content.add(label(detail,12,MUTED,false));}
            else if("BLOCK".equals(eventType)||"AUTO_SUBMIT".equals(eventType)||"WARNING".equals(eventType)){content.add(label(DateTimeFormats.formatInstant(str(event,"serverReceivedAt"))+" — "+eventType+": "+str(event,"reason"),12,MUTED,false));}
        }
        content.add(Box.createVerticalStrut(12));
        JsonArray questions=array(review,"questions");
        if(questions.isEmpty())content.add(label("Không có câu hỏi đã lưu cho lần thi này.",14,MUTED,false));
        for(JsonElement element:questions){
            if(!element.isJsonObject())continue;JsonObject question=element.getAsJsonObject();JPanel card=card();card.setLayout(new BoxLayout(card,BoxLayout.Y_AXIS));card.setBorder(new EmptyBorder(12,14,12,14));
            String promptText="Câu "+num(question,"position")+": "+str(question,"prompt");card.add(wrappedText(promptText,15,TEXT,wrappedLineCount(promptText,15,false,680)));card.add(Box.createVerticalStrut(6));
            String outcome=str(question,"outcome");boolean unanswered="UNANSWERED".equals(outcome);
            Color outcomeColor="CORRECT".equals(outcome)?new Color(32,130,78):"INCORRECT".equals(outcome)?new Color(194,55,55):MUTED;
            card.add(label(unanswered?"Chưa trả lời":"CORRECT".equals(outcome)?"Đúng":"Sai",13,outcomeColor,true));
            JsonArray options=array(question,"options");for(JsonElement optionElement:options){if(!optionElement.isJsonObject())continue;JsonObject option=optionElement.getAsJsonObject();boolean correct=bool(option,"correct"),selected=bool(option,"selected");Color optionColor=correct?new Color(32,130,78):selected?new Color(194,55,55):TEXT;String prefix=(correct?"✓ Đáp án đúng  ":"")+(selected?(correct?"✓ Bạn đã chọn  ":"✗ Bạn đã chọn  "):"");String optionText=prefix+str(option,"text");card.add(wrappedText(optionText,14,optionColor,wrappedLineCount(optionText,14,false,680)));}
            card.setAlignmentX(Component.LEFT_ALIGNMENT);content.add(card);content.add(Box.createVerticalStrut(10));
        }
        JScrollPane scroll=new JScrollPane(content);scroll.setBorder(BorderFactory.createEmptyBorder());scroll.getViewport().setBackground(CONTENT_BG);scroll.setPreferredSize(new Dimension(760,540));dialog.add(scroll,BorderLayout.CENTER);
        JButton close=button("Đóng",false);close.addActionListener(e->dialog.dispose());JPanel footer=new JPanel(new FlowLayout(FlowLayout.RIGHT));footer.setBackground(CONTENT_BG);footer.add(close);dialog.add(footer,BorderLayout.SOUTH);dialog.pack();dialog.setMinimumSize(new Dimension(600,400));dialog.setLocationRelativeTo(this);dialog.setVisible(true);
    }
    private void onEvent(JsonObject event) {
        String action=event.has("action")?event.get("action").getAsString():"";
        SwingUtilities.invokeLater(()->{
            if(action.equals("ROOMS_CHANGED")&&content.isShowing())status.setText("Danh sách phòng vừa được cập nhật từ Server.");
            if(action.equals("EXAM_STARTED")){JsonObject data=event.has("data")?event.getAsJsonObject("data"):event;if(data.has("questions"))launchExam(data);}
            if(action.equals("EXAM_RESULTS")){showLeaderboard(event);}
            if(action.equals("EXAM_WARNING")&&appliesToCurrentExam(event))currentExamDialog.showServerWarning(
                    str(event,"message"),num(event,"violationCount"),num(event,"maxViolations"));
            if(action.equals("EXAM_BLOCKED")&&appliesToCurrentExam(event))currentExamDialog.stopForBlock(str(event,"reason"));
            if(action.equals("EXAM_AUTO_SUBMITTED")&&appliesToCurrentExam(event))currentExamDialog.stopForServerSubmit(str(event,"reason"));
            if(action.equals("SERVER_DISCONNECT")&&currentExamDialog!=null)currentExamDialog.stopForDisconnect(str(event,"reason"));
        });
    }
    private boolean appliesToCurrentExam(JsonObject event){long eventExamId=num(event,"examId");return currentExamDialog!=null&&(eventExamId<=0||currentExamDialog.examId==eventExamId);}
    private void showLeaderboard(JsonObject result) { long examId=num(result,"examId");if(examId>0&&!shownLeaderboardExamIds.add(examId))return;displayLeaderboard(result);showHistory();}
    private void displayLeaderboard(JsonObject result) {
        JsonArray rows=array(result,"results");
        javax.swing.table.DefaultTableModel model=new javax.swing.table.DefaultTableModel(
                new Object[]{"Hạng","Tên hiển thị","Username","Điểm","Hoàn thành lúc"},0){@Override public boolean isCellEditable(int row,int column){return false;}};
        for(JsonElement element:rows){if(!element.isJsonObject())continue;JsonObject row=element.getAsJsonObject();String completedAt=str(row,"completedAt");model.addRow(new Object[]{num(row,"rank"),str(row,"displayName"),str(row,"username"),num(row,"score"),completedAt.isBlank()?"Không lưu thời gian":DateTimeFormats.formatInstant(completedAt)});}
        JTable table=new JTable(model);table.setFillsViewportHeight(true);table.setRowHeight(28);table.setAutoCreateRowSorter(false);
        table.getColumnModel().getColumn(0).setPreferredWidth(55);table.getColumnModel().getColumn(1).setPreferredWidth(180);table.getColumnModel().getColumn(2).setPreferredWidth(140);table.getColumnModel().getColumn(3).setPreferredWidth(70);table.getColumnModel().getColumn(4).setPreferredWidth(180);
        JPanel body=new JPanel(new BorderLayout(0,10));body.setBorder(new EmptyBorder(14,16,14,16));body.setBackground(CONTENT_BG);body.add(label(str(result,"title").isBlank()?"Bảng xếp hạng bài thi #"+num(result,"examId"):str(result,"title"),18,TEXT,true),BorderLayout.NORTH);
        if(model.getRowCount()==0)body.add(label("Chưa có thí sinh nào hoàn thành bài thi này.",14,MUTED,false),BorderLayout.CENTER);
        else{JScrollPane scroll=new JScrollPane(table);body.add(scroll,BorderLayout.CENTER);}
        JOptionPane.showMessageDialog(this,body,"Xếp hạng bài thi",JOptionPane.INFORMATION_MESSAGE);
    }
    private void call(String action,Map<String,?> data,Consumer<Response> done) { connection.request(action,data).whenComplete((r,error)->SwingUtilities.invokeLater(()->{if(error!=null){message("Lỗi kết nối: "+error.getMessage(),true);return;}if(r!=null&&!r.success())status.setText(r.message());done.accept(r);})); }
    private void callHttps(String endpoint,JsonObject request,Consumer<ApiEnvelope> done) {
        new SwingWorker<ApiEnvelope,Void>() {
            protected ApiEnvelope doInBackground() {
                try {
                    if(!serverReady||httpsApi==null||connectionId==null)throw new java.io.IOException("Client chưa kết nối tới Server.");
                    JsonObject body=request.deepCopy();
                    if(!"/api/v1/auth/register".equals(endpoint)) body.addProperty("connectionId",connectionId);
                    return httpsApi.post(endpoint,body);
                } catch(Exception exception) {
                    connection.close();
                    return new ApiEnvelope(false,serverConnectionError(exception,activeServer),null);
                }
            }
            protected void done() {
                try { ApiEnvelope response=get();if(!response.success())setStatus(response.message());done.accept(response); }
                catch(Exception exception) { ApiEnvelope failure=new ApiEnvelope(false,"Không nhận được phản hồi HTTPS từ Server.",null);setStatus(failure.message());done.accept(failure); }
            }
        }.execute();
    }
    private String serverConnectionError(Throwable error,ServerDiscoveryClient.Candidate candidate) {
        Throwable cause=error;while(cause.getCause()!=null&&cause.getCause()!=cause)cause=cause.getCause();
        String detail=cause.getMessage();
        if(detail==null||detail.isBlank())detail=cause.getClass().getSimpleName();
        String identity=candidate==null?"Server trong mạng LAN":candidate.serverName()+" ("+candidate.address().getHostAddress()+")";
        String reason=cause instanceof javax.net.ssl.SSLException?"Không xác minh được chứng chỉ TLS của "+identity+": ":"Không kết nối được "+identity+": ";
        return reason+detail+". Client sẽ tự tìm lại Server.";
    }
    private void showPage(JPanel p){content.removeAll();content.add(p);content.revalidate();content.repaint();}
    private JPanel page(String title,String subtitle){JPanel p=new JPanel(new BorderLayout(12,16));p.setBackground(CONTENT_BG);JPanel heading=new JPanel();heading.setLayout(new BoxLayout(heading,BoxLayout.Y_AXIS));heading.setOpaque(false);heading.add(label(title,24,TEXT,true));heading.add(Box.createVerticalStrut(5));heading.add(wrappedText(subtitle,13,MUTED,2));p.add(heading,BorderLayout.NORTH);return p;}
    private void setStatus(String text){status.setText(text);authStatus.setText(text);}
    private JPanel tile(String title,String sub,Runnable run){JPanel p=card();p.setLayout(new BoxLayout(p,BoxLayout.Y_AXIS));p.add(label(title,18,TEXT,true));p.add(Box.createVerticalStrut(8));p.add(wrappedText(sub,13,MUTED,2));JButton b=button("Mở",false);b.setAlignmentX(Component.LEFT_ALIGNMENT);b.addActionListener(e->run.run());p.add(Box.createVerticalStrut(12));p.add(b);return p;}
    private void addNav(JPanel nav,String text,Runnable action){ClientTheme.SoftButton b=new ClientTheme.SoftButton(text,SIDEBAR,ClientTheme.NAVY,ClientTheme.BLUE_HOVER,ClientTheme.NAVY);b.setIcon(ClientTheme.navigationIcon(text,ClientTheme.NAVY));b.setIconTextGap(12);b.setHorizontalAlignment(SwingConstants.LEFT);b.setFont(b.getFont().deriveFont(Font.BOLD,15f));b.setAlignmentX(Component.LEFT_ALIGNMENT);b.setPreferredSize(new Dimension(194,42));b.setMaximumSize(new Dimension(Integer.MAX_VALUE,42));b.addActionListener(e->{selectNavigation(text);action.run();});navButtons.put(text,b);nav.add(Box.createVerticalStrut(4));nav.add(b);}
    private void selectNavigation(String selected){for(var entry:navButtons.entrySet()){boolean active=entry.getKey().equals(selected);Color foreground=Color.BLACK;JButton b=entry.getValue();if(b instanceof ClientTheme.SoftButton soft)soft.setPalette(active?ClientTheme.CREAM:SIDEBAR,foreground,active?ClientTheme.ORANGE_HOVER:ClientTheme.BLUE_HOVER,foreground);b.setIcon(ClientTheme.navigationIcon(entry.getKey(),foreground));}}
    private JPanel base(){JPanel p=new JPanel(new GridBagLayout());p.setBackground(CONTENT_BG);return p;}
    private JPanel card(){return new ClientTheme.CardPanel();}
    private JLabel label(String text,int size,Color color,boolean bold){JLabel l=new JLabel(text);l.setForeground(color);l.setFont(l.getFont().deriveFont(bold?Font.BOLD:Font.PLAIN,(float)size));return l;}
    private JTextArea wrappedText(String text,int size,Color color,int rows){JTextArea area=new JTextArea(text,rows,1);area.setEditable(false);area.setFocusable(false);area.setLineWrap(true);area.setWrapStyleWord(true);area.setOpaque(false);area.setForeground(color);area.setFont(area.getFont().deriveFont(Font.PLAIN,(float)size));area.setBorder(null);area.setAlignmentX(Component.LEFT_ALIGNMENT);area.setMaximumSize(new Dimension(Integer.MAX_VALUE,rows*22));return area;}
    private int wrappedLineCount(String text,int size,boolean bold,int width){
        Font base=UIManager.getFont("TextArea.font");if(base==null)base=getFont();
        FontMetrics metrics=getFontMetrics(base.deriveFont(bold?Font.BOLD:Font.PLAIN,(float)size));int lines=0;
        for(String paragraph:text.split("\\R",-1)){
            if(paragraph.isEmpty()){lines++;continue;}
            int lineWidth=0;
            for(String word:paragraph.split("\\s+")){
                if(word.isEmpty())continue;
                int wordWidth=metrics.stringWidth(word),space=lineWidth==0?0:metrics.stringWidth(" ");
                if(lineWidth>0&&lineWidth+space+wordWidth<=width){lineWidth+=space+wordWidth;continue;}
                if(lineWidth>0){lines++;lineWidth=0;}
                if(wordWidth<=width){lineWidth=wordWidth;continue;}
                for(int offset=0;offset<word.length();){
                    int point=word.codePointAt(offset),charWidth=metrics.stringWidth(new String(Character.toChars(point)));
                    if(lineWidth>0&&lineWidth+charWidth>width){lines++;lineWidth=0;}
                    lineWidth+=charWidth;offset+=Character.charCount(point);
                }
            }
            lines++;
        }
        return Math.max(1,lines);
    }
    private JButton button(String text,boolean primary){return primary?new ClientTheme.SoftButton(text,ClientTheme.TERRACOTTA,Color.BLACK,ClientTheme.ORANGE_HOVER,Color.BLACK):new ClientTheme.SoftButton(text,Color.WHITE,Color.BLACK,ClientTheme.BLUE_HOVER,Color.BLACK);}
    private void message(String text,boolean error){JOptionPane.showMessageDialog(this,text,error?"Có lỗi":"VocaClass",error?JOptionPane.ERROR_MESSAGE:JOptionPane.INFORMATION_MESSAGE);}
    private JsonObject object(Response r){return r.data()!=null&&r.data().isJsonObject()?r.data().getAsJsonObject():new JsonObject();}
    private JsonObject object(JsonElement data){return data!=null&&data.isJsonObject()?data.getAsJsonObject():new JsonObject();}
    private JsonArray array(JsonElement data,String key){JsonObject value=object(data);return value.has(key)&&value.get(key).isJsonArray()?value.getAsJsonArray(key):new JsonArray();}
    private static String str(JsonObject o,String key){return o!=null&&o.has(key)&&!o.get(key).isJsonNull()?o.get(key).getAsString():"";}
    private static long num(JsonObject o,String key){try{return o.get(key).getAsLong();}catch(Exception e){return 0;}}
    private static boolean bool(JsonObject o,String key){try{return o.get(key).getAsBoolean();}catch(Exception e){return false;}}
    private static JComboBox<String> violationActionSelector(String selected){
        JComboBox<String> selector=new JComboBox<>(new String[]{"Chỉ cảnh báo","Tự động nộp bài","Chặn khỏi phòng thi"});
        selector.setSelectedIndex(switch(selected){case "AUTO_SUBMIT"->1;case "BLOCK"->2;default->0;});return selector;
    }
    private static String violationActionCode(JComboBox<String> selector){return switch(selector.getSelectedIndex()){case 1->"AUTO_SUBMIT";case 2->"BLOCK";default->"WARN";};}
    private static String prettyArray(JsonArray a){StringBuilder b=new StringBuilder();if(a!=null)for(JsonElement e:a){JsonObject o=e.getAsJsonObject();b.append(str(o,"display_name")).append(" (").append(str(o,"username")).append(") — ").append(str(o,"status")).append('\n');}return b.length()==0?"Chưa có thành viên.":b.toString();}

    private record VocabularyLesson(String id,String title,String description,List<String> words,Map<String,ExampleText> examples) { }
    private record ExampleText(String english,String vietnamese) { }

    private final class LessonFlashcardDialog extends JDialog {
        private final VocabularyLesson lesson;
        private final List<JsonObject> deck;
        private final JLabel progress=new JLabel();
        private final JLabel word=new JLabel("",SwingConstants.CENTER);
        private final JLabel ipa=new JLabel("",SwingConstants.CENTER);
        private final JPanel answer=new JPanel();
        private final JButton reveal=button("Hiện nghĩa và ví dụ",true);
        private final JButton review=button("Cần ôn lại",false);
        private final JButton remembered=button("Đã nhớ",false);
        private int position;
        private int reviewCount;
        private int rememberedCount;
        private boolean revealed;

        LessonFlashcardDialog(JFrame owner,VocabularyLesson lesson,List<JsonObject> deck){
            super(owner,lesson.title(),true);this.lesson=lesson;this.deck=List.copyOf(deck);
            setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);setSize(620,430);setMinimumSize(new Dimension(500,360));setLocationRelativeTo(owner);getContentPane().setBackground(CONTENT_BG);setLayout(new BorderLayout(12,12));
            progress.setForeground(MUTED);progress.setBorder(new EmptyBorder(12,16,0,16));add(progress,BorderLayout.NORTH);
            JPanel card=ClientFrame.this.card();card.setLayout(new BoxLayout(card,BoxLayout.Y_AXIS));card.setBorder(new EmptyBorder(28,30,28,30));
            word.setForeground(BLUE);word.setFont(word.getFont().deriveFont(Font.BOLD,30f));word.setAlignmentX(Component.CENTER_ALIGNMENT);
            ipa.setForeground(MUTED);ipa.setFont(ipa.getFont().deriveFont(16f));ipa.setAlignmentX(Component.CENTER_ALIGNMENT);
            answer.setBackground(PANEL);answer.setLayout(new BoxLayout(answer,BoxLayout.Y_AXIS));answer.setAlignmentX(Component.CENTER_ALIGNMENT);
            reveal.setAlignmentX(Component.CENTER_ALIGNMENT);reveal.addActionListener(e->{revealed=true;showCard();});
            card.add(Box.createVerticalGlue());card.add(word);card.add(Box.createVerticalStrut(8));card.add(ipa);card.add(Box.createVerticalStrut(18));card.add(answer);card.add(Box.createVerticalStrut(16));card.add(reveal);card.add(Box.createVerticalGlue());add(card,BorderLayout.CENTER);
            JPanel controls=new JPanel(new FlowLayout(FlowLayout.CENTER,10,10));controls.setBackground(CONTENT_BG);
            review.addActionListener(e->record(false));remembered.addActionListener(e->record(true));controls.add(review);controls.add(remembered);add(controls,BorderLayout.SOUTH);showCard();
        }
        private void showCard(){
            JsonObject current=deck.get(position);progress.setText("Thẻ "+(position+1)+" / "+deck.size()+"   •   "+lesson.title());
            word.setText(str(current,"word"));ipa.setText(formatIpa(str(current,"ipa")));
            answer.removeAll();
            if(revealed){
                addVocabularyText(answer,"Nghĩa",str(current,"meaningVi"),true);
                addVocabularyText(answer,"Ví dụ",str(current,"exampleEn"),false);
                addVocabularyText(answer,"Dịch",str(current,"exampleVi"),false);
            }
            reveal.setVisible(!revealed);review.setEnabled(true);remembered.setEnabled(true);
            answer.revalidate();answer.repaint();revalidate();repaint();
        }
        private void record(boolean rememberedAnswer){
            if(rememberedAnswer)rememberedCount++;else reviewCount++;
            position++;
            if(position>=deck.size()){
                JOptionPane.showMessageDialog(this,"Bạn đã học xong "+deck.size()+" thẻ.\nĐã nhớ: "+rememberedCount+"  •  Cần ôn lại: "+reviewCount,"Hoàn thành bài học",JOptionPane.INFORMATION_MESSAGE);dispose();return;
            }
            revealed=false;showCard();
        }
    }

    private final class ExamDialog extends JDialog {
        private final JsonArray questions;
        private final long examId;
        private final JPanel questionCard=card(), options=new JPanel();
        private final JTextArea prompt=new JTextArea();
        private final JLabel countdownLabel=label("10:00",16,TEXT,true), examStatus=new JLabel(" ");
        private final JButton next=button("Gửi đáp án",true), finishButton=button("Nộp bài",false);
        private final JLabel violationLabel=label("Vi phạm: 0 / 3",13,TEXT,true);
        private final ExamFocusTracker focusTracker;
        private final JScrollPane questionScroll;
        private final Map<Long,Long> answers=new LinkedHashMap<>();
        private int position;
        private long selectedAnswerId;
        private long deadlineNanos;
        private java.time.Instant focusEpisodeStartedAt;
        private long focusEpisodeStartedAtNanos;
        private String focusEpisodeId;
        private String focusEpisodeType;
        private long violationCount;
        private int maxViolations;
        private long lastWarningCount;
        private boolean fullscreenModeActive;
        private boolean finishing;
        private java.util.concurrent.CompletableFuture<Response> currentAnswerSave;
        private final javax.swing.Timer countdownTimer=new javax.swing.Timer(250,event->updateCountdown());

        ExamDialog(JFrame owner,JsonObject exam,JsonArray questions){
            super(owner,"Bài thi VocaClass",true);
            this.questions=questions;this.examId=num(exam,"examId");
            this.violationCount=Math.max(0,num(exam,"violationCount"));
            this.maxViolations=(int)Math.max(1,num(exam,"maxViolations")==0?3:num(exam,"maxViolations"));
            long focusThreshold=Math.max(1000,num(exam,"focusThresholdMillis")==0?ExamFocusTracker.DEFAULT_THRESHOLD_MILLIS:num(exam,"focusThresholdMillis"));
            this.focusTracker=new ExamFocusTracker(focusThreshold);
            violationLabel.setText("Vi phạm: "+violationCount+" / "+maxViolations);
            currentExamDialog=this;
            long remainingMillis=num(exam,"remainingMillis");
            if(remainingMillis<=0)remainingMillis=Math.max(1,num(exam,"durationSeconds"))*1000L;
            deadlineNanos=System.nanoTime()+remainingMillis*1_000_000L;
            setDefaultCloseOperation(WindowConstants.DISPOSE_ON_CLOSE);
            addWindowListener(new java.awt.event.WindowAdapter(){@Override public void windowClosed(java.awt.event.WindowEvent e){countdownTimer.stop();if(activeExamId==ExamDialog.this.examId)activeExamId=0;if(currentExamDialog==ExamDialog.this)currentExamDialog=null;}});
            fullscreenModeActive=isFullscreenWindow();
            addWindowFocusListener(new java.awt.event.WindowAdapter(){
                @Override public void windowLostFocus(java.awt.event.WindowEvent e){beginFocusEpisode(ExamFocusTracker.Signal.FOCUS_LOST);}
                @Override public void windowGainedFocus(java.awt.event.WindowEvent e){completeFocusEpisode();}
            });
            addWindowStateListener(e->{
                int state=e.getNewState();
                if((state&Frame.ICONIFIED)!=0)beginFocusEpisode(ExamFocusTracker.Signal.WINDOW_MINIMIZED);
                boolean fullscreenNow=isFullscreenWindow();
                if(fullscreenModeActive&&!fullscreenNow){
                    if(focusTracker.isEpisodeActive())addFocusSignal(ExamFocusTracker.Signal.FULLSCREEN_EXITED);
                    else reportViolation(new ExamFocusTracker.Violation("FULLSCREEN_EXITED",0));
                }
                fullscreenModeActive=fullscreenNow;
                if((state&Frame.ICONIFIED)==0&&isFocused())completeFocusEpisode();
            });
            setLayout(new BorderLayout(10,10));getContentPane().setBackground(CONTENT_BG);
            JPanel top=new JPanel(new BorderLayout());top.setOpaque(false);top.add(label("Câu hỏi bài thi",16,TEXT,true),BorderLayout.WEST);
            JPanel clockPanel=new JPanel(new FlowLayout(FlowLayout.RIGHT,10,0));clockPanel.setOpaque(false);clockPanel.add(violationLabel);clockPanel.add(label("Còn lại",13,MUTED,false));clockPanel.add(countdownLabel);top.add(clockPanel,BorderLayout.EAST);
            questionCard.setLayout(new BoxLayout(questionCard,BoxLayout.Y_AXIS));questionCard.setBorder(new EmptyBorder(16,18,16,18));
            prompt.setEditable(false);prompt.setFocusable(false);prompt.setLineWrap(true);prompt.setWrapStyleWord(true);prompt.setOpaque(false);prompt.setForeground(TEXT);prompt.setFont(prompt.getFont().deriveFont(Font.BOLD,20f));prompt.setBorder(null);prompt.setAlignmentX(Component.LEFT_ALIGNMENT);
            options.setOpaque(false);options.setLayout(new BoxLayout(options,BoxLayout.Y_AXIS));options.setAlignmentX(Component.LEFT_ALIGNMENT);
            questionCard.add(prompt);questionCard.add(Box.createVerticalStrut(12));questionCard.add(options);
            questionScroll=new JScrollPane(questionCard,ScrollPaneConstants.VERTICAL_SCROLLBAR_AS_NEEDED,ScrollPaneConstants.HORIZONTAL_SCROLLBAR_NEVER);questionScroll.setBorder(BorderFactory.createEmptyBorder());questionScroll.getViewport().setBackground(CONTENT_BG);
            JPanel bottom=new JPanel(new BorderLayout(8,0));bottom.setOpaque(false);examStatus.setForeground(MUTED);bottom.add(examStatus,BorderLayout.CENTER);JPanel actions=new JPanel(new FlowLayout(FlowLayout.RIGHT,8,0));actions.setOpaque(false);actions.add(next);actions.add(finishButton);bottom.add(actions,BorderLayout.EAST);
            JPanel body=new JPanel(new BorderLayout(0,10));body.setOpaque(false);body.setBorder(new EmptyBorder(12,14,12,14));body.add(top,BorderLayout.NORTH);body.add(questionScroll,BorderLayout.CENTER);body.add(bottom,BorderLayout.SOUTH);setContentPane(body);
            next.addActionListener(e->submit());finishButton.addActionListener(e->finish(false));
            showQuestion();updateDialogSize();
            countdownTimer.start();updateCountdown();
            setLocationRelativeTo(owner);
        }

        private void showQuestion(){
            if(position>=questions.size())return;
            JsonObject question=questions.get(position).getAsJsonObject();
            String promptText="Câu "+(position+1)+" / "+questions.size()+"  —  "+str(question,"prompt");
            int promptRows=wrappedLineCount(promptText,20,true,520);prompt.setRows(promptRows);prompt.setText(promptText);prompt.setMaximumSize(new Dimension(Integer.MAX_VALUE,promptRows*26));
            selectedAnswerId=0;currentAnswerSave=null;options.removeAll();ButtonGroup group=new ButtonGroup();JsonArray choices=question.getAsJsonArray("options");
            if(choices!=null)for(JsonElement element:choices){
                JsonObject choice=element.getAsJsonObject();long answerId=num(choice,"answerId");String text=str(choice,"text");
                JRadioButton radio=new JRadioButton();radio.setOpaque(false);radio.setForeground(TEXT);radio.setToolTipText(text);radio.putClientProperty("answerId",answerId);group.add(radio);
                int rows=wrappedLineCount(text,14,false,500);JTextArea wrapped=wrappedText(text,14,TEXT,rows);wrapped.setToolTipText(text);wrapped.setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
                JPanel row=new JPanel(new BorderLayout(8,0));row.setOpaque(false);row.setAlignmentX(Component.LEFT_ALIGNMENT);row.add(radio,BorderLayout.WEST);row.add(wrapped,BorderLayout.CENTER);row.setMaximumSize(new Dimension(Integer.MAX_VALUE,Math.max(28,rows*22)));
                java.awt.event.ActionListener select=event->{radio.setSelected(true);selectedAnswerId=answerId;saveSelectedAnswer(question,answerId);};radio.addActionListener(select);
                wrapped.addMouseListener(new java.awt.event.MouseAdapter(){@Override public void mousePressed(java.awt.event.MouseEvent event){radio.doClick();}});
                options.add(row);options.add(Box.createVerticalStrut(7));
            }
            next.setEnabled(true);finishButton.setEnabled(true);next.setText(position==questions.size()-1?"Gửi đáp án cuối":"Gửi đáp án");
            options.revalidate();options.repaint();questionCard.revalidate();questionCard.repaint();updateDialogSize();questionScroll.getVerticalScrollBar().setValue(0);
        }

        private void saveSelectedAnswer(JsonObject question,long answerId){
            long questionId=num(question,"questionId");
            currentAnswerSave=connection.request("EXAM_ANSWER",Map.of("examId",examId,"questionId",questionId,"answerId",answerId));
            currentAnswerSave.whenComplete((response,error)->SwingUtilities.invokeLater(()->{
                if(error==null&&response!=null&&response.success()){answers.put(questionId,answerId);examStatus.setText("Đáp án đã được Server lưu.");}
                else examStatus.setText("Đáp án chưa được xác nhận bởi Server.");
            }));
        }

        private void submit(){
            if(finishing||selectedAnswerId==0){if(selectedAnswerId==0)message("Chọn một phương án trước khi gửi.",true);return;}
            next.setEnabled(false);finishButton.setEnabled(false);setAnswerOptionsEnabled(false);examStatus.setText("Đang lưu đáp án...");
            java.util.concurrent.CompletableFuture<Response> saved=currentAnswerSave;
            if(saved==null){JsonObject question=questions.get(position).getAsJsonObject();saveSelectedAnswer(question,selectedAnswerId);saved=currentAnswerSave;}
            saved.whenComplete((response,error)->SwingUtilities.invokeLater(()->{
                if(error!=null||response==null||!response.success()){next.setEnabled(true);finishButton.setEnabled(true);setAnswerOptionsEnabled(true);examStatus.setText("Không lưu được đáp án. Hãy thử lại trước khi hết giờ.");return;}
                position++;if(position<questions.size())showQuestion();else finish(false);
            }));
        }

        private void setAnswerOptionsEnabled(boolean enabled){
            for(Component component:options.getComponents())if(component instanceof JPanel row&&row.getComponentCount()>0&&row.getComponent(0) instanceof JRadioButton radio)radio.setEnabled(enabled);
        }

        private void updateDialogSize(){
            questionCard.setSize(new Dimension(570,Short.MAX_VALUE));Dimension contentSize=questionCard.getPreferredSize();
            int screenHeight=Toolkit.getDefaultToolkit().getScreenSize().height;int maxViewport=Math.max(180,Math.min(500,screenHeight-250));
            int viewportHeight=Math.max(150,Math.min(contentSize.height+8,maxViewport));questionScroll.setPreferredSize(new Dimension(590,viewportHeight));
            pack();setSize(640,Math.min(screenHeight-60,Math.max(300,getPreferredSize().height)));
        }

        private void updateCountdown(){
            long left=deadlineNanos-System.nanoTime();long seconds=left<=0?0:(left+999_999_999L)/1_000_000_000L;
            countdownLabel.setText(String.format(Locale.ROOT,"%02d:%02d",seconds/60,seconds%60));
            countdownLabel.setForeground(Color.BLACK);
            if(left<=0&&!finishing){countdownTimer.stop();countdownLabel.setText("00:00");examStatus.setText("Hết giờ — đang tự động nộp bài...");finish(true);}
        }

        private void beginFocusEpisode(ExamFocusTracker.Signal signal){
            if(!focusTracker.isEpisodeActive()){
                focusEpisodeStartedAt=java.time.Instant.now();focusEpisodeStartedAtNanos=System.nanoTime();
                focusEpisodeId=UUID.randomUUID().toString();focusEpisodeType=signal.name();
                if(connection.isConnected())connection.request("EXAM_FOCUS_START",Map.of("examId",examId,"eventId",focusEpisodeId,"signal",signal.name()))
                        .whenComplete((response,error)->SwingUtilities.invokeLater(()->{
                            if(isDisplayable()&&(error!=null||response==null||!response.success())){
                                String detail=error!=null?error.getMessage():response==null?"Server không phản hồi.":response.message();
                                String status="Server chưa xác nhận thời điểm rời cửa sổ: "+(detail==null?"không thể tính sự kiện chưa xác thực.":detail);
                                examStatus.setText(status);examStatus.setToolTipText(status);
                            }
                        }));
                else examStatus.setText("Chưa kết nối Server để bắt đầu giám sát cửa sổ thi.");
            }else addFocusSignal(signal);
            focusTracker.beginEpisode(System.nanoTime(),signal);
        }

        private void addFocusSignal(ExamFocusTracker.Signal signal){
            focusTracker.addSignal(signal);
            if(focusEpisodeType==null||focusEpisodeType.isBlank())focusEpisodeType=signal.name();
            else if(!java.util.Arrays.asList(focusEpisodeType.split("\\+")).contains(signal.name()))focusEpisodeType+="+"+signal.name();
        }

        private void completeFocusEpisode(){
            if(!focusTracker.isEpisodeActive())return;
            boolean fullscreenNow=isFullscreenWindow();
            if(fullscreenModeActive&&!fullscreenNow)addFocusSignal(ExamFocusTracker.Signal.FULLSCREEN_EXITED);
            fullscreenModeActive=fullscreenNow;
            long now=System.nanoTime();focusTracker.endEpisode(now);
            long localDuration=Math.max(0,(now-focusEpisodeStartedAtNanos)/1_000_000L);
            ExamFocusTracker.Violation event=new ExamFocusTracker.Violation(focusEpisodeType==null?"FOCUS_LOST":focusEpisodeType,localDuration);
            java.time.Instant startedAt=focusEpisodeStartedAt;String eventId=focusEpisodeId;
            focusEpisodeStartedAt=null;focusEpisodeStartedAtNanos=0;focusEpisodeId=null;focusEpisodeType=null;
            reportViolation(event,startedAt,eventId);
        }

        private boolean isFullscreenWindow(){
            try{return GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice().getFullScreenWindow()==this;}
            catch(RuntimeException ignored){return false;}
        }

        private void reportViolation(ExamFocusTracker.Violation violation){
            reportViolation(violation,java.time.Instant.now(),UUID.randomUUID().toString());
        }

        private void reportViolation(ExamFocusTracker.Violation violation,java.time.Instant occurredAt,String eventId){
            if(finishing||!connection.isConnected())return;
            Map<String,Object> event=Map.of("eventId",eventId,"examId",examId,
                    "violationType",violation.type(),"durationMillis",violation.durationMillis(),"occurredAt",occurredAt.toString());
            examStatus.setText("Đang gửi sự kiện giám sát an toàn tới Server…");
            connection.request("EXAM_VIOLATION",event).whenComplete((response,error)->SwingUtilities.invokeLater(()->{
                if(isDisposed()||finishing)return;
                if(error!=null||response==null||!response.success()){
                    String detail=error!=null?error.getMessage():response==null?"Server không phản hồi.":response.message();
                    String status="Không xác nhận được sự kiện giám sát: "+(detail==null?"hãy kết nối lại để đồng bộ trạng thái.":detail);
                    examStatus.setText(status);examStatus.setToolTipText(status);
                    return;
                }
                JsonObject result=object(response);
                violationCount=num(result,"violationCount");maxViolations=(int)Math.max(1,num(result,"maxViolations"));
                violationLabel.setText("Vi phạm: "+violationCount+" / "+maxViolations);
                String actionMessage=str(result,"actionMessage");
                examStatus.setText(Boolean.TRUE.equals(bool(result,"violationRecorded"))
                        ?(actionMessage.isBlank()?"Server đã ghi nhận lần rời màn hình thi.":actionMessage)
                        :"Server xác nhận thời gian rời cửa sổ dưới ngưỡng; không tính vi phạm.");
            }));
        }

        private boolean isDisposed(){return !isDisplayable();}

        private void showServerWarning(String message,long count,long maximum){
            if(finishing)return;
            long previousWarningCount=lastWarningCount;
            if(count>0){violationCount=Math.max(violationCount,count);lastWarningCount=Math.max(lastWarningCount,count);}
            if(maximum>0)maxViolations=(int)maximum;
            violationLabel.setText("Vi phạm: "+violationCount+" / "+maxViolations);
            String warning=message==null||message.isBlank()?"Cảnh báo từ giám thị. Hãy tiếp tục làm bài trong cửa sổ VocaClass.":message;
            examStatus.setText(warning);examStatus.setToolTipText(warning);
            examStatus.setForeground(new Color(180,45,35));
            if(count==0||count>previousWarningCount)
                JOptionPane.showMessageDialog(this,warning+(count>0?"\nSố lần vi phạm: "+count+" / "+maximum:""),"Cảnh báo từ Server",JOptionPane.WARNING_MESSAGE);
        }

        private void stopForBlock(String reason){
            if(finishing)return;finishing=true;countdownTimer.stop();next.setEnabled(false);finishButton.setEnabled(false);setAnswerOptionsEnabled(false);
            examStatus.setText("Đã bị chặn khỏi phòng thi. Đáp án đã lưu trên Server.");activeExamId=0;
            JOptionPane.showMessageDialog(this,"Bạn đã bị chặn khỏi phòng thi.\nLý do: "+(reason==null||reason.isBlank()?"Không có lý do được cung cấp.":reason),"Bị chặn khỏi phòng thi",JOptionPane.WARNING_MESSAGE);
            dispose();showHistory();
        }

        private void stopForServerSubmit(String reason){
            if(finishing)return;finishing=true;countdownTimer.stop();next.setEnabled(false);finishButton.setEnabled(false);setAnswerOptionsEnabled(false);
            examStatus.setText("Server đã tự động nộp bài. Đáp án đã lưu được giữ nguyên.");activeExamId=0;
            JOptionPane.showMessageDialog(this,"Bài thi đã được Server tự động nộp.\nLý do: "+(reason==null||reason.isBlank()?"Vượt giới hạn giám sát.":reason),"Bài thi đã nộp",JOptionPane.INFORMATION_MESSAGE);
            dispose();showHistory();
        }

        private void stopForDisconnect(String reason){
            if(finishing)return;finishing=true;countdownTimer.stop();next.setEnabled(false);finishButton.setEnabled(false);setAnswerOptionsEnabled(false);
            examStatus.setText("Mất kết nối. Các đáp án Server đã xác nhận vẫn được lưu.");activeExamId=0;
            if(isDisplayable()){
                JOptionPane.showMessageDialog(this,"Mất kết nối tới Server. Các đáp án đã được Server xác nhận vẫn được giữ.\nSau khi kết nối lại, hãy tham gia lại phòng để tiếp tục nếu bài thi còn thời gian.\n"+(reason==null?"":reason),"Mất kết nối khi thi",JOptionPane.WARNING_MESSAGE);
                dispose();
            }
        }

        private void finish(boolean timedOut){
            if(finishing)return;finishing=true;next.setEnabled(false);finishButton.setEnabled(false);setAnswerOptionsEnabled(false);countdownTimer.stop();
            java.util.concurrent.CompletableFuture<Response> lastSave=currentAnswerSave;
            if(lastSave==null)lastSave=java.util.concurrent.CompletableFuture.completedFuture(null);
            lastSave.whenComplete((saved,error)->connection.request("EXAM_FINISH",Map.of("examId",examId)).whenComplete((response,finishError)->SwingUtilities.invokeLater(()->{
                if(finishError!=null||response==null||!response.success()){
                    finishing=false;finishButton.setEnabled(true);finishButton.setText("Thử nộp lại");examStatus.setText("Chưa nhận được kết quả từ Server. Có thể thử nộp lại.");return;
                }
                JsonObject data=object(response);JsonObject own=data.has("ownResult")?data.getAsJsonObject("ownResult"):new JsonObject();activeExamId=0;
                String prefix=timedOut?"Hết giờ. Bài thi đã được tự động nộp.\n":"";
                JOptionPane.showMessageDialog(this,prefix+"Điểm của bạn: "+num(own,"score")+" / 100\n"+response.message(),"Kết quả bài thi",JOptionPane.INFORMATION_MESSAGE);
                dispose();if(data.has("results"))showLeaderboard(data);else showHistory();
            })));
        }
    }
}
