from pathlib import Path
from zipfile import ZipFile
from hashlib import sha256
from docx import Document
from docx.shared import Cm, Inches, Pt, RGBColor
from docx.enum.text import WD_ALIGN_PARAGRAPH
from docx.enum.table import WD_TABLE_ALIGNMENT, WD_CELL_VERTICAL_ALIGNMENT
from docx.oxml import OxmlElement
from docx.oxml.ns import qn
from docx.opc.constants import RELATIONSHIP_TYPE as RT
from PIL import Image, ImageDraw, ImageFont
import textwrap

ROOT = Path(__file__).resolve().parent.parent
WORK = Path(__file__).resolve().parent
OUT_DOCX = ROOT / "BaoCao_VocaClass_TCP_HTTPS_3Muc.docx"
OUT_PUML = ROOT / "PlantUML_VocaClass.puml"
IMG_DIR = WORK / "figures"
IMG_DIR.mkdir(parents=True, exist_ok=True)

BLUE = "#23456B"
BLUE2 = "#DCEBFA"
PALE = "#F3F6FA"
TEAL = "#DDF1E9"
GOLD = "#FFF0D5"
INK = "#1E293B"
MUTED = "#53657A"
LINE = "#64748B"
WHITE = "#FFFFFF"

PUML = r"""' VocaClass — các biểu đồ được đối chiếu với mã nguồn trong workspace

@startuml VocaClass_UseCase
left to right direction
skinparam packageStyle rectangle
skinparam shadowing false
actor "Người học" as Learner
actor "Quản trị viên" as Admin
rectangle "Ứng dụng học từ vựng VocaClass" {
  usecase "Tìm máy chủ trong LAN\n(UDP Broadcast)" as U1
  usecase "Đăng ký, đăng nhập\n(HTTPS/TLS)" as U2
  usecase "Tra cứu từ, học theo chủ đề\n(HTTPS/TLS)" as U3
  usecase "Xem lịch sử, ôn lại bài thi\n(HTTPS/TLS)" as U4
  usecase "Tạo, tìm, tham gia hoặc rời phòng\n(TCP/TLS)" as U5
  usecase "Làm bài thi nhóm, gửi câu trả lời\n(TCP/TLS)" as U6
  usecase "Xem kết quả và bảng xếp hạng\n(TCP/TLS)" as U7
  usecase "Đăng xuất" as U8
  usecase "Quản lý tài khoản người dùng" as U9
  usecase "Quản lý phòng, theo dõi kết nối" as U10
}
Learner --> U1
Learner --> U2
Learner --> U3
Learner --> U4
Learner --> U5
Learner --> U6
Learner --> U7
Learner --> U8
Admin --> U9
Admin --> U10
@enduml

@startuml VocaClass_Sequence_HTTPS
autonumber
actor "Người học" as User
participant "VocaClass Client\n(Swing)" as Client
participant "UDP Discovery\n:8887" as Discovery
participant "TCP/TLS Server\n:8888" as Tcp
participant "HTTPS API\n:8443" as Https
participant "ConnectionRegistry\nvà DAO" as Service
database "MySQL" as DB
User -> Client: Nhập thông tin đăng nhập
Client -> Discovery: Broadcast yêu cầu tìm Server
Discovery --> Client: Endpoint và fingerprint chứng chỉ
Client -> Tcp: Bắt tay TLS, mở socket
Client -> Tcp: DEVICE_NAME (JSON line)
Tcp --> Client: RESPONSE chứa connectionId
Client -> Https: GET /api/v1/health
Https --> Client: 200 OK
Client -> Https: POST /api/v1/auth/login\nconnectionId, identifier, password
Https -> Service: Tìm peer, đối chiếu IP, xác thực
Service -> DB: Đọc tài khoản, ghi login_history
DB --> Service: Hồ sơ và session
Service --> Https: Kết quả xác thực
Https --> Client: JSON success và hồ sơ
User -> Client: Nhập từ hoặc nghĩa, chọn CEFR
Client -> Https: POST /api/v1/vocabulary/search
Https -> Service: Kiểm tra session, tìm từ
Service -> DB: Truy vấn vocabulary
DB --> Service: Từ, IPA, nghĩa, ví dụ
Service --> Https: Danh sách kết quả
Https --> Client: JSON items
Client --> User: Hiển thị thẻ từ vựng
@enduml

@startuml VocaClass_Sequence_TCP_Exam
autonumber
actor "Chủ phòng" as Owner
actor "Người tham gia" as Learner
participant "Client A/B" as Client
participant "TCP/TLS Server\nApplicationService" as Server
participant "RoomDao / ExamDao" as Dao
database "MySQL" as DB
Owner -> Client: Tạo phòng, số câu, thời lượng
Client -> Server: ROOM_CREATE (TCP/TLS)
Server -> Dao: Tạo phòng
Dao -> DB: INSERT rooms
DB --> Dao: roomId, roomCode
Dao --> Server: Thông tin phòng
Server --> Client: RESPONSE thành công
Learner -> Client: Nhập mã phòng, mật khẩu nếu có
Client -> Server: ROOM_JOIN
Server -> Dao: Kiểm tra phòng, capacity, mật khẩu
Dao -> DB: Đọc rooms, ghi room_members
DB --> Dao: Thành viên hợp lệ
Server --> Client: RESPONSE tham gia phòng
Owner -> Client: Bắt đầu bài thi
Client -> Server: EXAM_START
Server -> Dao: Tạo phiên, chọn câu hỏi chung
Dao -> DB: Ghi exam_sessions, exam_questions
DB --> Dao: Bộ câu hỏi đã cố định
Server --> Client: EVENT EXAM_STARTED\nkhông gửi đáp án đúng
Learner -> Client: Chọn đáp án
Client -> Server: EXAM_ANSWER
Server -> Dao: Chấm và lưu câu trả lời
Dao -> DB: Ghi exam_answers, cập nhật điểm
DB --> Dao: Điểm và trạng thái
Server --> Client: EVENT EXAM_RESULTS
Client -> Server: EXAM_LEADERBOARD
Server --> Client: RESPONSE bảng xếp hạng
@enduml

@startuml VocaClass_State
skinparam shadowing false
[*] --> TimMayChu : Khởi động Client
TimMayChu --> DangKetNoi : Nhận endpoint hợp lệ
TimMayChu --> TimMayChu : Chưa tìm thấy / thử lại
DangKetNoi --> ChuaDangNhap : TLS và DEVICE_NAME thành công
DangKetNoi --> TimMayChu : Pin chứng chỉ hoặc kết nối lỗi
ChuaDangNhap --> DaDangNhap : Đăng nhập HTTPS thành công
ChuaDangNhap --> ChuaDangNhap : Sai thông tin / đăng ký lỗi
DaDangNhap --> HocTuVung : Tra cứu hoặc mở bài học
HocTuVung --> DaDangNhap : Quay lại trang chính
DaDangNhap --> TrongPhong : Tạo hoặc tham gia phòng TCP
TrongPhong --> DangThi : Chủ phòng bắt đầu bài thi
DangThi --> DangThi : Gửi câu trả lời / nhận sự kiện
DangThi --> XemKetQua : Hoàn tất hoặc hết thời gian
XemKetQua --> TrongPhong : Xem bảng xếp hạng
TrongPhong --> DaDangNhap : Rời phòng
DaDangNhap --> ChuaDangNhap : Đăng xuất
ChuaDangNhap --> TimMayChu : Mất kết nối TCP/TLS
DaDangNhap --> TimMayChu : Mất kết nối TCP/TLS
HocTuVung --> TimMayChu : Mất kết nối Server
TrongPhong --> TimMayChu : Mất kết nối Server
DangThi --> TimMayChu : Mất kết nối Server
@enduml

@startuml VocaClass_Activity
start
:Client dò Server bằng UDP Broadcast;
:Nhận endpoint và kiểm tra fingerprint;
if (Server hợp lệ?) then (Có)
  :Mở TCP/TLS và gửi DEVICE_NAME;
  :Nhận connectionId, kiểm tra HTTPS health;
  :Đăng nhập hoặc đăng ký qua HTTPS;
  if (Xác thực thành công?) then (Có)
    :Mở trang chính;
    switch (Chọn chức năng)
    case (Tra từ / bài học)
      :Gửi HTTPS API;
      :Hiển thị từ, nghĩa, IPA, ví dụ;
    case (Lịch sử / ôn tập)
      :Gửi HTTPS API;
      :Hiển thị lịch sử, chi tiết lần thi;
    case (Phòng / thi nhóm)
      :Gửi lệnh TCP/TLS;
      :Nhận phòng, câu hỏi, sự kiện và kết quả;
    endswitch
    :Quay lại trang chính hoặc đăng xuất;
  else (Không)
    :Hiển thị lỗi xác thực;
  endif
else (Không)
  :Tiếp tục dò hoặc yêu cầu thử lại;
endif
stop
@enduml

@startuml VocaClass_Class
skinparam classAttributeIconSize 0
skinparam shadowing false
package "client" {
  class ClientFrame
  class ClientConnection
  class HttpsApiClient
  ClientFrame --> ClientConnection : TCP/TLS
  ClientFrame --> HttpsApiClient : HTTPS
}
package "common" {
  class Request
  class Response
  class UserPrincipal
  ClientConnection ..> Request : gửi
  ClientConnection ..> Response : nhận
}
package "server" {
  class TcpServer
  class ApplicationService
  class HttpsApiServer
  class HttpsApiService
  class ConnectionRegistry
  class ClientPeer
  TcpServer --> ApplicationService : dispatch
  TcpServer --> ConnectionRegistry : đăng ký socket
  ConnectionRegistry "1" o-- "0..*" ClientPeer
  ClientPeer --> UserPrincipal : principal
  ApplicationService --> ConnectionRegistry
  HttpsApiServer --> HttpsApiService : route
  HttpsApiService --> ConnectionRegistry : xác minh connectionId
  ApplicationService ..> Request
  ApplicationService ..> Response
}
package "server.dao" {
  class UserDao
  class VocabularyDao
  class RoomDao
  class ExamDao
  class LoginHistoryDao
  class Database
  HttpsApiService --> UserDao
  HttpsApiService --> VocabularyDao
  HttpsApiService --> ExamDao
  HttpsApiService --> LoginHistoryDao
  ApplicationService --> RoomDao
  ApplicationService --> ExamDao
  UserDao --> Database
  VocabularyDao --> Database
  RoomDao --> Database
  ExamDao --> Database
  LoginHistoryDao --> Database
}
@enduml
"""

def ft(size, bold=False):
    path = r"C:\Windows\Fonts\arialbd.ttf" if bold else r"C:\Windows\Fonts\arial.ttf"
    return ImageFont.truetype(path, size)

def centered(draw, xy, text, font, fill=INK, spacing=7):
    x1, y1, x2, y2 = xy
    box = draw.multiline_textbbox((0, 0), text, font=font, spacing=spacing, align="center")
    tw, th = box[2] - box[0], box[3] - box[1]
    draw.multiline_text((x1 + (x2-x1-tw)/2, y1 + (y2-y1-th)/2), text,
                        font=font, fill=fill, spacing=spacing, align="center")

def box(draw, rect, title, body="", fill=BLUE2, outline=BLUE, title_font=None, body_font=None, radius=20):
    title_font = title_font or ft(27, True)
    body_font = body_font or ft(21)
    draw.rounded_rectangle(rect, radius=radius, fill=fill, outline=outline, width=4)
    x1,y1,x2,y2 = rect
    if body:
        centered(draw, (x1+10,y1+8,x2-10,y1+56), title, title_font, BLUE)
        centered(draw, (x1+12,y1+56,x2-12,y2-8), body, body_font, INK)
    else:
        centered(draw, (x1+10,y1+8,x2-10,y2-8), title, title_font, INK)

def arrow(draw, points, fill=LINE, width=4, head=15):
    draw.line(points, fill=fill, width=width, joint="curve")
    x0,y0 = points[-2]
    x1,y1 = points[-1]
    import math
    angle = math.atan2(y1-y0,x1-x0)
    p1=(x1,y1)
    p2=(x1-head*math.cos(angle-0.50),y1-head*math.sin(angle-0.50))
    p3=(x1-head*math.cos(angle+0.50),y1-head*math.sin(angle+0.50))
    draw.polygon([p1,p2,p3],fill=fill)

def dashed(draw, x1,y1,x2,y2, fill="#91A0B3", width=3, dash=14, gap=10):
    import math
    dx,dy=x2-x1,y2-y1; total=math.hypot(dx,dy)
    if total==0:return
    ux,uy=dx/total,dy/total; pos=0
    while pos<total:
        end=min(pos+dash,total)
        draw.line((x1+ux*pos,y1+uy*pos,x1+ux*end,y1+uy*end),fill=fill,width=width)
        pos=end+gap

def make_architecture():
    im=Image.new("RGB",(1700,860),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,12,1700,76),"KIẾN TRÚC CLIENT–SERVER VOCACLASS",ft(34,True),BLUE)
    box(d,(50,275,360,490),"Người học","Java Swing Client",fill=PALE)
    box(d,(50,625,360,800),"Quản trị viên","Server Admin UI",fill=PALE)
    box(d,(430,90,770,230),"UDP Discovery","Tìm Server LAN :8887",fill=GOLD)
    box(d,(430,305,770,480),"TCP/TLS Server","Socket :8888\nApplicationService",fill=BLUE2)
    box(d,(430,570,770,745),"HTTPS API","TLS :8443\nHttpsApiService",fill=TEAL)
    box(d,(900,305,1220,480),"Dịch vụ dùng chung","ConnectionRegistry\nXác thực / điều phối",fill=PALE)
    box(d,(1340,210,1640,390),"DAO / JDBC","User, từ vựng,\nphòng, bài thi",fill=GOLD)
    box(d,(1340,520,1640,700),"MySQL","Database tập trung\nchỉ Server truy cập",fill=TEAL)
    arrow(d,[(360,330),(430,170)],BLUE,width=5)
    arrow(d,[(360,390),(430,390)],BLUE,width=5)
    arrow(d,[(360,440),(430,640)],BLUE,width=5)
    arrow(d,[(770,390),(900,390)],BLUE,width=5)
    arrow(d,[(770,655),(900,655),(900,440)],"#2C8A68",width=5)
    arrow(d,[(1220,390),(1340,300)],BLUE,width=5)
    arrow(d,[(1490,390),(1490,520)],"#2C8A68",width=5)
    arrow(d,[(360,700),(390,700),(390,455),(430,455)],"#A37422",width=4)
    centered(d,(770,240,1040,292),"JSON line / sự kiện",ft(19),MUTED)
    centered(d,(770,545,1090,600),"JSON request / response",ft(19),MUTED)
    return save(im,"architecture.png")

def make_usecase():
    im=Image.new("RGB",(1700,1160),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,8,1700,72),"BIỂU ĐỒ CA SỬ DỤNG",ft(34,True),BLUE)
    d.rounded_rectangle((300,100,1390,1090),radius=18,fill="#FBFCFE",outline=BLUE,width=4)
    centered(d,(320,105,1370,165),"ỨNG DỤNG HỌC TỪ VỰNG VOCACLASS",ft(27,True),BLUE)
    nodes=[
      (440,205,830,325,"Tìm máy chủ trong LAN\nUDP Broadcast :8887"),
      (890,205,1280,325,"Đăng ký, đăng nhập\nHTTPS/TLS :8443"),
      (440,375,830,495,"Tra từ, học theo chủ đề\nHTTPS/TLS"),
      (890,375,1280,495,"Xem lịch sử, ôn lại bài thi\nHTTPS/TLS"),
      (440,545,830,665,"Tạo, tìm, tham gia phòng\nTCP/TLS :8888"),
      (890,545,1280,665,"Thi nhóm, gửi câu trả lời\nTCP/TLS"),
      (440,715,830,835,"Xem kết quả, bảng xếp hạng\nTCP/TLS"),
      (890,715,1280,835,"Đăng xuất\nTCP/TLS"),
      (440,885,830,1005,"Quản lý tài khoản"),
      (890,885,1280,1005,"Quản lý phòng, theo dõi kết nối"),
    ]
    # Connector lines are drawn first so they stay behind the use cases.
    user=(210,520); admin=(1485,925)
    for idx,(x1,y1,x2,y2,label) in enumerate(nodes[:8]):
        target=(x1 if x1>300 else x1,y1+(y2-y1)//2)
        arrow(d,[(user[0]+28,user[1]),(275,user[1]),(target[0]-12,target[1])],fill="#AAB6C4",width=2,head=10)
    for x1,y1,x2,y2,label in nodes[8:]:
        arrow(d,[(admin[0]-18,admin[1]),(1420,admin[1]),(x2+14,y1+(y2-y1)//2)],fill="#AAB6C4",width=2,head=10)
    for x1,y1,x2,y2,label in nodes:
        d.ellipse((x1,y1,x2,y2),fill=BLUE2 if "HTTPS" not in label else TEAL,outline=BLUE,width=3)
        centered(d,(x1+10,y1+5,x2-10,y2-5),label,ft(22))
    def actor(cx,cy,name):
        d.ellipse((cx-24,cy-100,cx+24,cy-52),outline=INK,width=4)
        d.line((cx,cy-52,cx,cy+38),fill=INK,width=4)
        d.line((cx-48,cy-18,cx+48,cy-18),fill=INK,width=4)
        d.line((cx,cy+38,cx-42,cy+92),fill=INK,width=4)
        d.line((cx,cy+38,cx+42,cy+92),fill=INK,width=4)
        centered(d,(cx-105,cy+100,cx+105,cy+145),name,ft(22,True),BLUE)
    actor(210,520,"Người học")
    actor(1485,925,"Quản trị viên")
    return save(im,"usecase.png")

def make_sequence(filename, title, participants, messages):
    W=1900; top=145
    gap=(W-260)/(len(participants)-1)
    xvals=[130+i*gap for i in range(len(participants))]
    H=top+len(messages)*74+145
    im=Image.new("RGB",(W,H),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,8,W,78),title,ft(34,True),BLUE)
    for x,name in zip(xvals,participants):
        box_width=min(260,gap-16)
        d.rounded_rectangle((x-box_width/2,top-70,x+box_width/2,top+12),radius=10,fill=PALE,outline=BLUE,width=3)
        centered(d,(x-box_width/2+6,top-65,x+box_width/2-6,top+7),name,ft(24,True),BLUE)
        dashed(d,x,top+10,x,H-55)
        d.rounded_rectangle((x-box_width/2,H-55,x+box_width/2,H+5),radius=10,fill=PALE,outline=BLUE,width=3)
        centered(d,(x-box_width/2+6,H-50,x+box_width/2-6,H),name,ft(22,True),BLUE)
    for i,(src,dst,label,ret) in enumerate(messages):
        y=top+55+i*74; x1=xvals[src]; x2=xvals[dst]
        start=x1+7 if x1<x2 else x1-7
        end=x2-7 if x1<x2 else x2+7
        col="#2C6EAF" if not ret else "#2C8A68"
        if ret:
            # Dashed return line with a left-pointing arrow where needed.
            dashed(d,start,y,end,y,fill=col,width=3,dash=12,gap=8)
            arrow(d,[(end-10 if end>start else end+10,y),(end,y)],fill=col,width=3,head=12)
        else:
            arrow(d,[(start,y),(end,y)],fill=col,width=3,head=12)
        mid=(x1+x2)//2
        label_font=ft(25)
        max_chars=max(13,int(abs(x2-x1)/18))
        parts=textwrap.wrap(label,width=max_chars) or [label]
        label="\n".join(parts[:2])
        bb=d.multiline_textbbox((0,0),label,font=label_font,spacing=2,align="center")
        tw,th=bb[2]-bb[0],bb[3]-bb[1]
        d.rectangle((mid-tw//2-8,y-th-8,mid+tw//2+8,y-3),fill=WHITE)
        centered(d,(mid-tw//2-8,y-th-8,mid+tw//2+8,y-3),label,label_font,INK,spacing=2)
    return save(im,filename)

def make_state():
    im=Image.new("RGB",(1780,1080),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,8,1780,75),"MÁY TRẠNG THÁI PHIÊN NGƯỜI DÙNG",ft(34,True),BLUE)
    nodes={
      "discover":(60,170,310,285,"Đang dò\nmáy chủ",GOLD),
      "connect":(430,170,690,285,"Đang kết nối\nTCP/TLS",BLUE2),
      "unauth":(810,170,1060,285,"Chưa\nđăng nhập",PALE),
      "auth":(1180,170,1430,285,"Đã\nđăng nhập",TEAL),
      "study":(1180,405,1430,520,"Học từ vựng\nHTTPS",TEAL),
      "room":(720,665,980,780,"Trong phòng\nTCP/TLS",BLUE2),
      "exam":(1120,665,1380,780,"Đang thi\nTCP/TLS",GOLD),
      "result":(1500,665,1760,780,"Xem kết quả",TEAL),
    }
    def link(a,b,label="",via=None,source_side="right",target_side="left"):
        ax1,ay1,ax2,ay2,_,_=nodes[a]; bx1,by1,bx2,by2,_,_=nodes[b]
        sx={"left":ax1,"right":ax2,"top":(ax1+ax2)//2,"bottom":(ax1+ax2)//2}[source_side]
        sy={"left":(ay1+ay2)//2,"right":(ay1+ay2)//2,"top":ay1,"bottom":ay2}[source_side]
        tx={"left":bx1,"right":bx2,"top":(bx1+bx2)//2,"bottom":(bx1+bx2)//2}[target_side]
        ty={"left":(by1+by2)//2,"right":(by1+by2)//2,"top":by1,"bottom":by2}[target_side]
        pts=[(sx,sy)]+(via or [])+[(tx,ty)]
        arrow(d,pts,fill=LINE,width=4,head=14)
        if label:
            lx=(sx+tx)//2; ly=(sy+ty)//2-27
            d.rectangle((lx-145,ly-19,lx+145,ly+17),fill=WHITE)
            centered(d,(lx-142,ly-19,lx+142,ly+17),label,ft(18),MUTED)
    # Draw the main state transitions before the state boxes.
    link("discover","connect")
    link("connect","unauth")
    link("unauth","auth")
    link("auth","study",source_side="bottom",target_side="top")
    link("study","auth",via=[(1465,462),(1465,228)],source_side="right",target_side="right")
    link("auth","room",via=[(1085,228),(1085,620),(850,620)],source_side="left",target_side="top")
    link("room","exam")
    link("exam","result")
    link("result","room",via=[(1630,900),(850,900)],source_side="bottom",target_side="bottom")
    # Logout takes the authenticated user back to the connected, unauthenticated state.
    link("auth","unauth",via=[(1120,125),(900,125)],source_side="left",target_side="top")
    for x1,y1,x2,y2,label,fill in nodes.values():
        box(d,(x1,y1,x2,y2),label,fill=fill,title_font=ft(22,True))
    d.ellipse((20,210,50,240),fill=BLUE)
    arrow(d,[(50,225),(60,225)],fill=BLUE,width=4,head=13)
    return save(im,"state.png")

def make_activity():
    im=Image.new("RGB",(1500,1780),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,8,1500,70),"LUỒNG HOẠT ĐỘNG CHÍNH",ft(34,True),BLUE)
    # Main vertical path
    d.ellipse((700,95,760,155),fill=BLUE)
    box(d,(520,195,940,290),"Dò máy chủ bằng UDP","Nhận endpoint và fingerprint",fill=GOLD)
    arrow(d,[(730,155),(730,195)])
    # Decision 1
    d.polygon([(730,330),(850,405),(730,480),(610,405)],fill=PALE,outline=BLUE)
    centered(d,(630,370,830,440),"Server hợp lệ?",ft(21,True))
    arrow(d,[(730,290),(730,330)])
    box(d,(70,350,470,460),"Không tìm thấy","Dò lại hoặc thử kết nối",fill=PALE)
    arrow(d,[(610,405),(470,405)])
    arrow(d,[(270,350),(270,250),(520,250)],fill="#A37422")
    box(d,(520,535,940,635),"Kết nối TCP/TLS","DEVICE_NAME, nhận connectionId",fill=BLUE2)
    arrow(d,[(730,480),(730,535)])
    box(d,(520,675,940,775),"Đăng nhập qua HTTPS","Kiểm tra session và thông tin",fill=TEAL)
    arrow(d,[(730,635),(730,675)])
    d.polygon([(730,815),(850,890),(730,965),(610,890)],fill=PALE,outline=BLUE)
    centered(d,(635,855,825,925),"Xác thực\nthành công?",ft(21,True))
    arrow(d,[(730,775),(730,815)])
    box(d,(1050,835,1430,945),"Sai thông tin","Hiển thị lỗi, cho phép thử lại",fill=GOLD)
    arrow(d,[(850,890),(1050,890)],fill="#A37422")
    arrow(d,[(1240,835),(1240,725),(940,725)],fill="#A37422")
    box(d,(520,1020,940,1120),"Mở trang chính","Chọn chức năng",fill=BLUE2)
    arrow(d,[(730,965),(730,1020)])
    # Three user paths
    box(d,(60,1210,460,1350),"Học từ vựng","HTTPS: tra từ, bài học",fill=TEAL)
    box(d,(550,1210,950,1350),"Xem lịch sử","HTTPS: lịch sử, ôn lại",fill=TEAL)
    box(d,(1040,1210,1440,1350),"Phòng thi nhóm","TCP/TLS: phòng, thi, kết quả",fill=GOLD)
    arrow(d,[(730,1120),(260,1210)])
    arrow(d,[(730,1120),(750,1210)])
    arrow(d,[(730,1120),(1240,1210)])
    box(d,(520,1440,940,1535),"Quay lại trang chính","Hoặc đăng xuất",fill=PALE)
    for cx in [260,750,1240]:
        arrow(d,[(cx,1350),(cx,1390),(730,1390),(730,1440)],fill="#7B8A9A",width=3)
    d.ellipse((700,1620,760,1680),fill=BLUE)
    d.ellipse((710,1630,750,1670),fill=WHITE)
    arrow(d,[(730,1535),(730,1620)])
    return save(im,"activity.png")

def make_class():
    im=Image.new("RGB",(1900,1500),WHITE); d=ImageDraw.Draw(im)
    centered(d,(0,8,1900,75),"BIỂU ĐỒ LỚP VÀ CÁC LỚP HIỆN THỰC CHÍNH",ft(32,True),BLUE)
    # Package bands
    d.rounded_rectangle((35,110,455,1430),radius=18,fill="#F8FAFC",outline="#8AA0B6",width=3)
    centered(d,(50,115,440,165),"CLIENT",ft(25,True),BLUE)
    d.rounded_rectangle((505,110,880,1430),radius=18,fill="#F8FAFC",outline="#8AA0B6",width=3)
    centered(d,(520,115,865,165),"COMMON",ft(25,True),BLUE)
    d.rounded_rectangle((930,110,1395,1430),radius=18,fill="#F8FAFC",outline="#8AA0B6",width=3)
    centered(d,(945,115,1380,165),"SERVER",ft(25,True),BLUE)
    d.rounded_rectangle((1445,110,1865,1430),radius=18,fill="#F8FAFC",outline="#8AA0B6",width=3)
    centered(d,(1460,115,1850,165),"DAO / DATABASE",ft(25,True),BLUE)
    def cls(rect,name,ops,fill=BLUE2):
        x1,y1,x2,y2=rect
        d.rounded_rectangle(rect,radius=10,fill=fill,outline=BLUE,width=3)
        d.rectangle((x1,y1,x2,y1+45),fill="#C5DCF3",outline=BLUE,width=2)
        centered(d,(x1+5,y1+2,x2-5,y1+43),name,ft(20,True),BLUE)
        d.multiline_text((x1+14,y1+56),ops,font=ft(17),fill=INK,spacing=5)
    # Associations are routed through package gaps and then covered by class boxes.
    arrow(d,[(245,385),(245,470)],BLUE,width=3)
    arrow(d,[(425,285),(445,285),(445,825),(425,825)],"#2C8A68",width=3)
    arrow(d,[(425,555),(485,555),(485,295),(535,295)],BLUE,width=3)
    arrow(d,[(850,295),(900,295),(900,545),(960,545)],BLUE,width=3)
    arrow(d,[(850,295),(915,295),(915,795),(960,795)],"#2C8A68",width=3)
    arrow(d,[(1160,385),(1160,455)],BLUE,width=3)
    arrow(d,[(1365,545),(1380,545),(1380,1040),(1365,1040)],BLUE,width=3)
    arrow(d,[(1160,885),(1160,955)],"#2C8A68",width=3)
    arrow(d,[(1365,545),(1415,545),(1415,320),(1475,320)],BLUE,width=3)
    arrow(d,[(1365,795),(1430,795),(1430,365),(1475,365)],"#2C8A68",width=3)
    arrow(d,[(1655,430),(1655,520)],"#A37422",width=3)
    cls((65,205,425,385),"ClientFrame","Giao diện Swing\nĐiều phối học / thi")
    cls((65,470,425,650),"ClientConnection","Socket TCP/TLS\nrequestId, event")
    cls((65,735,425,915),"HttpsApiClient","HTTPS API\nJSON request/response",TEAL)
    cls((65,1000,425,1180),"ServerDiscoveryClient","UDP Broadcast\nkiểm tra fingerprint",GOLD)
    cls((535,205,850,385),"Request / Response","JSON protocol\nrequestId, action, data")
    cls((535,470,850,650),"UserPrincipal","userId, username\naccountType")
    cls((535,735,850,915),"ApiEnvelope","success, message\ndata")
    cls((960,205,1365,385),"TcpServer","accept socket\nworker per Client",BLUE2)
    cls((960,455,1365,635),"ApplicationService","phòng, thành viên\nphiên thi, kết quả",BLUE2)
    cls((960,705,1365,885),"HttpsApiServer / Service","auth, vocabulary\nhistory, review",TEAL)
    cls((960,955,1365,1135),"ConnectionRegistry / Peer","session, user\nactive connections",GOLD)
    cls((1475,205,1835,430),"DAO","UserDao, VocabularyDao\nRoomDao, ExamDao\nLoginHistoryDao",GOLD)
    cls((1475,520,1835,700),"Database","JDBC, PreparedStatement\nMySQL",TEAL)
    return save(im,"class.png")

def save(image, name):
    path=IMG_DIR/name
    image.save(path,optimize=True)
    return path

def add_run_font(run, name="Times New Roman", size=13, bold=None, color=None):
    run.font.name=name
    run._element.get_or_add_rPr().rFonts.set(qn("w:eastAsia"),name)
    run.font.size=Pt(size)
    if bold is not None: run.bold=bold
    if color: run.font.color.rgb=RGBColor.from_string(color.replace("#",""))

def set_cell_shading(cell, fill):
    tcPr=cell._tc.get_or_add_tcPr()
    shd=OxmlElement("w:shd"); shd.set(qn("w:fill"),fill.replace("#",""))
    tcPr.append(shd)

def set_cell_borders(cell, color="D5DDE5", sz="5"):
    tcPr=cell._tc.get_or_add_tcPr()
    borders=tcPr.first_child_found_in("w:tcBorders")
    if borders is None:
        borders=OxmlElement("w:tcBorders"); tcPr.append(borders)
    for edge in ("top","left","bottom","right","insideH","insideV"):
        tag="w:"+edge
        element=borders.find(qn(tag))
        if element is None: element=OxmlElement(tag); borders.append(element)
        element.set(qn("w:val"),"single"); element.set(qn("w:sz"),sz); element.set(qn("w:color"),color)

def add_hyperlink(paragraph, text, url):
    part=paragraph.part
    rid=part.relate_to(url,RT.HYPERLINK,is_external=True)
    hyperlink=OxmlElement("w:hyperlink"); hyperlink.set(qn("r:id"),rid)
    run=OxmlElement("w:r"); rPr=OxmlElement("w:rPr")
    color=OxmlElement("w:color"); color.set(qn("w:val"),"0563C1"); rPr.append(color)
    underline=OxmlElement("w:u"); underline.set(qn("w:val"),"single"); rPr.append(underline)
    fonts=OxmlElement("w:rFonts"); fonts.set(qn("w:ascii"),"Times New Roman"); fonts.set(qn("w:eastAsia"),"Times New Roman"); rPr.append(fonts)
    run.append(rPr); t=OxmlElement("w:t"); t.text=text; run.append(t); hyperlink.append(run)
    paragraph._p.append(hyperlink)

def add_field(run, instr):
    begin=OxmlElement("w:fldChar"); begin.set(qn("w:fldCharType"),"begin")
    instrText=OxmlElement("w:instrText"); instrText.set(qn("xml:space"),"preserve"); instrText.text=instr
    separate=OxmlElement("w:fldChar"); separate.set(qn("w:fldCharType"),"separate")
    text=OxmlElement("w:t"); text.text="1"
    end=OxmlElement("w:fldChar"); end.set(qn("w:fldCharType"),"end")
    run._r.append(begin); run._r.append(instrText); run._r.append(separate); run._r.append(text); run._r.append(end)

def add_body(doc, text):
    p=doc.add_paragraph(style="Body Text")
    p.alignment=WD_ALIGN_PARAGRAPH.JUSTIFY
    p.paragraph_format.keep_together=False
    p.paragraph_format.widow_control=True
    add_run_font(p.add_run(text),size=13)
    return p

def add_bullet(doc, text):
    p=doc.add_paragraph(style="List Bullet")
    p.paragraph_format.left_indent=Cm(0.65)
    p.paragraph_format.first_line_indent=Cm(-0.3)
    p.paragraph_format.space_after=Pt(4)
    add_run_font(p.add_run(text),size=12.5)
    return p

def add_numbered(doc, text):
    p=doc.add_paragraph(style="List Number")
    p.paragraph_format.left_indent=Cm(0.65)
    p.paragraph_format.first_line_indent=Cm(-0.3)
    p.paragraph_format.space_after=Pt(4)
    add_run_font(p.add_run(text),size=12.5)
    return p

def heading(doc, text, level):
    p=doc.add_heading(text,level=level)
    p.paragraph_format.keep_with_next=True
    p.paragraph_format.widow_control=True
    return p

def add_caption(doc,text):
    p=doc.add_paragraph()
    p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.keep_with_next=False
    p.paragraph_format.space_before=Pt(3)
    p.paragraph_format.space_after=Pt(9)
    add_run_font(p.add_run(text),size=10.5,bold=True,color=BLUE)

def add_figure(doc,path,caption,width=6.3):
    p=doc.add_paragraph()
    p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    p.paragraph_format.keep_with_next=True
    p.add_run().add_picture(str(path),width=Inches(width))
    add_caption(doc,caption)

def add_table(doc, headers, rows, widths=None):
    table=doc.add_table(rows=1,cols=len(headers))
    table.alignment=WD_TABLE_ALIGNMENT.CENTER
    table.style="Table Grid"
    table.autofit=False
    if widths:
        for i,w in enumerate(widths):
            for row in table.rows: row.cells[i].width=Cm(w)
    for i,h in enumerate(headers):
        cell=table.rows[0].cells[i]
        cell.text=""
        set_cell_shading(cell,BLUE)
        set_cell_borders(cell,"B8C4D1","6")
        cell.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
        p=cell.paragraphs[0]; p.alignment=WD_ALIGN_PARAGRAPH.CENTER
        add_run_font(p.add_run(h),size=10.5,bold=True,color=WHITE)
    for row_idx,row in enumerate(rows):
        cells=table.add_row().cells
        if widths:
            for i,w in enumerate(widths): cells[i].width=Cm(w)
        for i,value in enumerate(row):
            c=cells[i]; c.text=""; c.vertical_alignment=WD_CELL_VERTICAL_ALIGNMENT.CENTER
            set_cell_borders(c)
            if row_idx%2==1: set_cell_shading(c,"F4F7FA")
            p=c.paragraphs[0]; p.paragraph_format.space_after=Pt(2)
            p.alignment=WD_ALIGN_PARAGRAPH.LEFT
            add_run_font(p.add_run(str(value)),size=10.5,color=INK)
    doc.add_paragraph().paragraph_format.space_after=Pt(2)
    return table

def add_code(doc, title, code):
    heading(doc,title,2)
    p=doc.add_paragraph()
    p.paragraph_format.left_indent=Cm(0.35)
    p.paragraph_format.right_indent=Cm(0.25)
    p.paragraph_format.space_before=Pt(0)
    p.paragraph_format.space_after=Pt(0)
    p.paragraph_format.line_spacing=1.0
    for i,line in enumerate(code.strip().splitlines()):
        r=p.add_run(line if line else " ")
        add_run_font(r,name="Consolas",size=7.7,color="26384A")
        if i < len(code.strip().splitlines())-1: r.add_break()
    p.paragraph_format.keep_together=False

def add_toc_lines(doc, items):
    for level,title in items:
        p=doc.add_paragraph()
        p.paragraph_format.left_indent=Cm(0.5*level)
        p.paragraph_format.space_after=Pt(2)
        add_run_font(p.add_run(title),size=11.5,bold=(level==0),color=INK)

def add_table_caption(doc,text):
    add_caption(doc,text)

def setup_doc():
    doc=Document()
    sec=doc.sections[0]
    sec.page_width=Cm(21); sec.page_height=Cm(29.7)
    sec.left_margin=Cm(2.7); sec.right_margin=Cm(2.0); sec.top_margin=Cm(2.0); sec.bottom_margin=Cm(2.0)
    sec.header_distance=Cm(0.9); sec.footer_distance=Cm(0.9)
    sec.different_first_page_header_footer=True
    styles=doc.styles
    normal=styles["Normal"]
    normal.font.name="Times New Roman"; normal.font.size=Pt(13)
    normal._element.rPr.rFonts.set(qn("w:eastAsia"),"Times New Roman")
    normal.paragraph_format.space_after=Pt(6); normal.paragraph_format.line_spacing=1.15
    body=styles["Body Text"]
    body.font.name="Times New Roman"; body.font.size=Pt(13)
    body._element.rPr.rFonts.set(qn("w:eastAsia"),"Times New Roman")
    body.paragraph_format.space_after=Pt(6); body.paragraph_format.line_spacing=1.15
    for name,size in [("Heading 1",16),("Heading 2",15),("Heading 3",13)]:
        s=styles[name]; s.font.name="Times New Roman"; s.font.size=Pt(size); s.font.bold=True; s.font.color.rgb=RGBColor.from_string(BLUE.replace("#",""))
        s._element.rPr.rFonts.set(qn("w:eastAsia"),"Times New Roman")
        s.paragraph_format.space_before=Pt(10 if name=="Heading 1" else 8)
        s.paragraph_format.space_after=Pt(6); s.paragraph_format.keep_with_next=True
        if name=="Heading 1": s.paragraph_format.alignment=WD_ALIGN_PARAGRAPH.CENTER
    header=sec.header.paragraphs[0]
    header.alignment=WD_ALIGN_PARAGRAPH.CENTER
    add_run_font(header.add_run("ĐỒ ÁN MÔN HỌC LẬP TRÌNH MẠNG"),size=9,bold=True,color=MUTED)
    footer=sec.footer.paragraphs[0]; footer.alignment=WD_ALIGN_PARAGRAPH.CENTER
    add_field(footer.add_run(),"PAGE")
    doc.core_properties.title="Sử dụng TCP, HTTPS và Client–Server phát triển ứng dụng học từ vựng tiếng Anh"
    doc.core_properties.subject="Báo cáo học phần Lập trình mạng, ứng dụng VocaClass"
    doc.core_properties.author="Nhóm thực hiện"
    return doc

def make_diagrams():
    architecture=make_architecture()
    usecase=make_usecase()
    seq_https=make_sequence("sequence_https.png","TRÌNH TỰ ĐĂNG NHẬP VÀ TRA CỨU TỪ QUA HTTPS",
      ["Người học","Swing Client","UDP Discovery","TCP/TLS Server","HTTPS API","Registry / DAO","MySQL"],
      [(0,1,"Nhập thông tin",False),(1,2,"Broadcast tìm Server",False),(2,1,"Endpoint + fingerprint",True),
       (1,3,"TLS + DEVICE_NAME",False),(3,1,"connectionId",True),(1,4,"GET /health",False),(4,1,"200 OK",True),
       (1,4,"POST /auth/login",False),(4,5,"Kiểm tra peer và IP",False),(5,6,"Đọc user, ghi login",False),
       (6,5,"Hồ sơ + session",True),(5,4,"Kết quả xác thực",True),(4,1,"JSON success",True),
       (0,1,"Nhập từ, chọn CEFR",False),(1,4,"POST /vocabulary/search",False),(4,5,"Kiểm tra session, query",False),
       (5,6,"SELECT vocabulary",False),(6,5,"Từ, IPA, nghĩa, ví dụ",True),(5,4,"Danh sách kết quả",True),
       (4,1,"JSON items",True),(1,0,"Hiển thị thẻ từ",True)])
    seq_tcp=make_sequence("sequence_tcp_exam.png","TRÌNH TỰ TỔ CHỨC PHÒNG THI NHÓM QUA TCP/TLS",
      ["Chủ phòng","Người học","Client A/B","TCP/TLS Server","Room/Exam DAO","MySQL"],
      [(0,2,"Thiết lập phòng",False),(2,3,"ROOM_CREATE",False),(3,4,"Tạo phòng",False),(4,5,"INSERT rooms",False),
       (5,4,"roomId, roomCode",True),(4,3,"Thông tin phòng",True),(3,2,"RESPONSE",True),
       (1,2,"Nhập mã phòng",False),(2,3,"ROOM_JOIN",False),(3,4,"Kiểm tra và tham gia",False),
       (4,5,"Đọc phòng, ghi member",False),(5,4,"Thành viên hợp lệ",True),(3,2,"RESPONSE tham gia",True),
       (0,2,"Bắt đầu bài thi",False),(2,3,"EXAM_START",False),(3,4,"Tạo phiên, chọn câu hỏi",False),
       (4,5,"Ghi exam/session questions",False),(5,4,"Bộ câu hỏi chung",True),(3,2,"EVENT EXAM_STARTED",True),
       (1,2,"Chọn đáp án",False),(2,3,"EXAM_ANSWER",False),(3,4,"Chấm và lưu",False),
       (4,5,"Ghi đáp án / điểm",False),(5,4,"Trạng thái cập nhật",True),(3,2,"EVENT EXAM_RESULTS",True)])
    state=make_state()
    activity=make_activity()
    classfig=make_class()
    return architecture,usecase,seq_https,seq_tcp,state,activity,classfig

def build():
    OUT_PUML.write_text(PUML,encoding="utf-8")
    figures=make_diagrams()
    doc=setup_doc()

    # Cover page
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(22)
    add_run_font(p.add_run("TRƯỜNG ĐẠI HỌC CÔNG NGHỆ THÔNG TIN\nVÀ TRUYỀN THÔNG VIỆT – HÀN"),size=15,bold=True,color=BLUE)
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(58)
    add_run_font(p.add_run("ĐỒ ÁN MÔN HỌC\nLẬP TRÌNH MẠNG"),size=20,bold=True,color=BLUE)
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(42); p.paragraph_format.space_after=Pt(24)
    add_run_font(p.add_run("SỬ DỤNG GIAO THỨC TCP, HTTPS VÀ MÔ HÌNH CLIENT–SERVER\nPHÁT TRIỂN ỨNG DỤNG HỌC TỪ VỰNG TIẾNG ANH"),size=19,bold=True,color=INK)
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER
    add_run_font(p.add_run("ỨNG DỤNG VOCACLASS"),size=16,bold=True,color="#27866B")
    for label,value in [("Sinh viên thực hiện","[Họ và tên – Mã sinh viên]"),("Lớp","[Mã lớp]"),("Giảng viên hướng dẫn","[Họ và tên giảng viên]")]:
        p=doc.add_paragraph(); p.paragraph_format.left_indent=Cm(4.0); p.paragraph_format.space_before=Pt(12)
        add_run_font(p.add_run(label+": "),size=13,bold=True); add_run_font(p.add_run(value),size=13)
    p=doc.add_paragraph(); p.alignment=WD_ALIGN_PARAGRAPH.CENTER; p.paragraph_format.space_before=Pt(48)
    add_run_font(p.add_run("Đà Nẵng, tháng 12 năm 2026"),size=12,color=MUTED)
    doc.add_page_break()

    heading(doc,"NHẬN XÉT CỦA GIẢNG VIÊN HƯỚNG DẪN",2)
    for _ in range(13):
        p=doc.add_paragraph("........................................................................................................................................")
        p.paragraph_format.space_after=Pt(8); add_run_font(p.runs[0],size=11,color="A0A0A0")
    p=doc.add_paragraph("Đà Nẵng, ngày ...... tháng ...... năm 2026")
    p.alignment=WD_ALIGN_PARAGRAPH.RIGHT
    add_run_font(p.runs[0],size=12)
    p=doc.add_paragraph("Giảng viên hướng dẫn")
    p.alignment=WD_ALIGN_PARAGRAPH.RIGHT
    add_run_font(p.runs[0],size=12,bold=True)
    doc.add_page_break()

    heading(doc,"LỜI CẢM ƠN",2)
    add_body(doc,"Nhóm thực hiện xin chân thành cảm ơn giảng viên học phần Lập trình mạng đã hướng dẫn các kiến thức về mô hình Client–Server, giao thức truyền tải và cách tổ chức chương trình giao tiếp qua mạng.")
    add_body(doc,"Nhóm cũng xin cảm ơn các thầy cô của Trường Đại học Công nghệ Thông tin và Truyền thông Việt – Hàn đã trang bị nền tảng về Java, cơ sở dữ liệu và kỹ thuật phần mềm để xây dựng ứng dụng VocaClass.")
    add_body(doc,"Trong quá trình thực hiện, nhóm đã tham khảo mã nguồn ứng dụng, tài liệu cấu hình và lược đồ cơ sở dữ liệu của dự án. Nội dung báo cáo tập trung mô tả các chức năng và luồng giao tiếp đã có trong phiên bản này; những thông tin cá nhân chưa được cung cấp được để trống để người thực hiện bổ sung.")
    add_body(doc,"Nhóm mong nhận được góp ý của giảng viên để tiếp tục hoàn thiện trải nghiệm học từ vựng, độ tin cậy của bài tập và khả năng triển khai ứng dụng trong các môi trường mạng khác nhau.")
    p=doc.add_paragraph("Sinh viên thực hiện"); p.alignment=WD_ALIGN_PARAGRAPH.RIGHT
    add_run_font(p.runs[0],size=12,bold=True)
    p=doc.add_paragraph("[Họ và tên]"); p.alignment=WD_ALIGN_PARAGRAPH.RIGHT
    add_run_font(p.runs[0],size=12)
    doc.add_page_break()

    heading(doc,"MỤC LỤC",2)
    toc=[
      (0,"LỜI MỞ ĐẦU"),
      (0,"CHƯƠNG 1. CƠ SỞ LÝ THUYẾT VÀ CÔNG NGHỆ"),
      (1,"1.1. Lập trình mạng và mô hình Client–Server"),
      (1,"1.2. Mô hình phân tầng TCP/IP và vai trò của TCP"),
      (1,"1.3. Giao thức TCP và đóng khung thông điệp"),
      (1,"1.4. TLS và HTTPS"),
      (1,"1.5. Socket Java, JSON và JDBC"),
      (1,"1.6. Liên hệ giao thức với VocaClass"),
      (0,"CHƯƠNG 2. PHÂN TÍCH VÀ THIẾT KẾ HỆ THỐNG"),
      (1,"2.1. Bài toán và phạm vi ứng dụng"),
      (1,"2.2. Tác nhân và yêu cầu"),
      (1,"2.3. Kiến trúc Client–Server, kênh và dữ liệu"),
      (1,"2.4. Mô hình hóa UML"),
      (1,"2.5. Thiết kế dữ liệu và bảo vệ thông tin"),
      (0,"CHƯƠNG 3. CÀI ĐẶT, HƯỚNG DẪN VÀ KIỂM THỬ"),
      (1,"3.1. Môi trường phát triển"),
      (1,"3.2. Cài đặt và khởi chạy"),
      (1,"3.3. Hướng dẫn sử dụng"),
      (1,"3.4. Kịch bản kiểm thử"),
      (0,"KẾT LUẬN VÀ HƯỚNG PHÁT TRIỂN"),
      (0,"TÀI LIỆU THAM KHẢO"),
      (0,"PHỤ LỤC A. MÃ NGUỒN PLANTUML"),
    ]
    add_toc_lines(doc,toc)
    doc.add_page_break()

    heading(doc,"DANH MỤC HÌNH ẢNH",2)
    for item in [
      "Hình 2.1. Kiến trúc mạng của ứng dụng VocaClass",
      "Hình 2.2. Biểu đồ ca sử dụng VocaClass",
      "Hình 2.3. Trình tự đăng nhập và tra cứu từ qua HTTPS",
      "Hình 2.4. Trình tự tổ chức phòng thi nhóm qua TCP/TLS",
      "Hình 2.5. Máy trạng thái phiên người dùng",
      "Hình 2.6. Luồng hoạt động chính",
      "Hình 2.7. Biểu đồ lớp và các lớp hiện thực chính",
    ]:
        p=doc.add_paragraph(item); add_run_font(p.runs[0],size=11.5)
    heading(doc,"DANH MỤC BẢNG BIỂU",2)
    for item in [
      "Bảng 1.1. Đối chiếu TCP, TLS và HTTPS",
      "Bảng 1.2. Phân công giao thức theo chức năng",
      "Bảng 2.1. Tác nhân và quyền",
      "Bảng 2.2. Yêu cầu chức năng",
      "Bảng 2.3. Yêu cầu phi chức năng và tiêu chí",
      "Bảng 2.4. Cổng và kênh giao tiếp",
      "Bảng 2.5. Các thực thể dữ liệu chính",
      "Bảng 3.1. Môi trường phát triển",
      "Bảng 3.2. Kịch bản kiểm thử đề xuất",
    ]:
        p=doc.add_paragraph(item); add_run_font(p.runs[0],size=11.5)
    heading(doc,"DANH MỤC CỤM TỪ VIẾT TẮT",2)
    add_table(doc,["Từ viết tắt","Ý nghĩa"],[
      ("API","Application Programming Interface, giao diện lập trình ứng dụng"),
      ("CEFR","Common European Framework of Reference for Languages"),
      ("HTTPS","HTTP Secure, HTTP được bảo vệ bằng TLS"),
      ("JSON","JavaScript Object Notation, định dạng trao đổi dữ liệu"),
      ("LAN","Local Area Network, mạng cục bộ"),
      ("TLS","Transport Layer Security, giao thức bảo mật tầng truyền tải"),
      ("TCP","Transmission Control Protocol"),
      ("UDP","User Datagram Protocol"),
      ("UML","Unified Modeling Language"),
    ],[3.2,14.2])
    doc.add_page_break()

    heading(doc,"LỜI MỞ ĐẦU",1)
    add_body(doc,"Học từ vựng hiệu quả đòi hỏi người học có thể tra nghĩa nhanh, xem cách phát âm và ví dụ, ôn lại nội dung đã học, đồng thời kiểm tra kiến thức qua câu hỏi. Khi nhiều người cùng học hoặc làm bài thi, hệ thống còn cần đồng bộ phòng, thành viên, câu trả lời và kết quả.")
    add_body(doc,"Đề tài xây dựng ứng dụng desktop VocaClass theo mô hình Client–Server bằng Java. Client cung cấp giao diện học và kết nối đến một Server trung tâm; Server quản lý tài khoản, từ vựng, dữ liệu phòng thi và cơ sở dữ liệu MySQL. Đề tài tập trung phân tích cách phối hợp TCP/TLS và HTTPS/TLS để chọn kênh phù hợp cho các nghiệp vụ khác nhau.")
    add_body(doc,"Trong phiên bản mã nguồn được đối chiếu, Client tìm máy chủ trong mạng LAN bằng UDP Broadcast. Sau đó Client thiết lập socket TCP/TLS để duy trì phiên, nhận sự kiện và thực hiện chức năng phòng thi. Đăng ký, đăng nhập, tra cứu từ vựng, tải bài học và xem lịch sử đi qua HTTPS/TLS. Cả hai kênh đều được xử lý tại cùng tiến trình Server và dùng chung DAO/JDBC; Client không kết nối trực tiếp tới MySQL [8], [9].")
    add_body(doc,"Báo cáo gồm ba chương. Chương 1 trình bày cơ sở lý thuyết TCP, TLS, HTTPS, Client–Server và công nghệ Java. Chương 2 mô tả yêu cầu, kiến trúc, dữ liệu và các sơ đồ UML. Chương 3 hướng dẫn thiết lập, thao tác và đưa ra các kịch bản kiểm thử để đánh giá ứng dụng.")

    heading(doc,"CHƯƠNG 1. CƠ SỞ LÝ THUYẾT VÀ CÔNG NGHỆ",1)
    heading(doc,"1.1. Lập trình mạng và mô hình Client–Server",2)
    add_body(doc,"Lập trình mạng xây dựng các tiến trình có khả năng trao đổi dữ liệu qua một hạ tầng mạng. Mỗi ứng dụng cần xác định điểm cuối liên lạc, định dạng thông điệp và quy tắc xử lý lỗi. Trong mô hình Client–Server, Client chủ động gửi yêu cầu đến một dịch vụ; Server tiếp nhận, kiểm tra quyền, thực hiện nghiệp vụ và trả phản hồi. Cách tổ chức này cho phép nhiều Client dùng chung dữ liệu và chính sách xử lý tại một điểm trung tâm [5].")
    add_body(doc,"VocaClass dùng mô hình ba lớp theo triển khai: Client desktop, dịch vụ nghiệp vụ trên Server và MySQL. Client tập trung vào giao diện và xử lý tương tác. Server xác thực tài khoản, quản lý socket, truy xuất dữ liệu qua DAO và trả dữ liệu đã được kiểm soát. MySQL lưu tài khoản, từ vựng, câu hỏi, phòng, phiên thi, câu trả lời và lịch sử.")
    add_body(doc,"Mô hình tập trung giúp duy trì một bộ câu hỏi và một bảng điểm chung cho cả phòng. Đổi lại, Server và MySQL trở thành thành phần quan trọng: nếu Server dừng, các Client không thể đồng bộ; nếu số người dùng tăng cao, cần theo dõi giới hạn worker, dung lượng kết nối và thời gian truy vấn.")

    heading(doc,"1.2. Mô hình phân tầng TCP/IP và vai trò của TCP",2)
    add_body(doc,"Trong mô hình TCP/IP, ứng dụng tạo dữ liệu ở tầng ứng dụng; TCP cung cấp luồng truyền giữa hai tiến trình; IP định tuyến gói tin giữa các máy; tầng liên kết truyền dữ liệu qua mạng vật lý hoặc Wi-Fi. HTTP/HTTPS thuộc tầng ứng dụng, còn TCP là giao thức tầng vận chuyển trong cấu hình VocaClass. TLS bảo vệ dữ liệu ứng dụng bằng mã hóa và kiểm tra tính toàn vẹn trước khi dữ liệu được gửi qua kết nối.")
    add_body(doc,"TCP thiết lập kết nối giữa hai đầu cuối và cung cấp luồng byte tin cậy, có thứ tự. Cơ chế số thứ tự, xác nhận và truyền lại giúp phát hiện mất dữ liệu và khôi phục luồng. TCP không tự quy định ranh giới bản ghi mà ứng dụng gửi; một lần ghi có thể được đọc thành nhiều phần và nhiều lần ghi có thể được nhận chung trong một lần đọc. Vì vậy chương trình phải có quy ước đóng khung thông điệp riêng [1].")
    add_body(doc,"Với TCP thông thường, hai đầu kết nối trải qua quá trình bắt tay để đồng bộ trạng thái trước khi truyền dữ liệu. Khi đóng socket, ứng dụng cần xử lý việc đóng có trật tự hoặc lỗi mất kết nối. TCP bảo đảm thứ tự trong một kết nối, nhưng không xác thực người dùng và không mã hóa nội dung. VocaClass bọc socket bằng TLS để bảo vệ dữ liệu nhạy cảm.")

    heading(doc,"1.3. Giao thức TCP và đóng khung thông điệp",2)
    add_body(doc,"Trong VocaClass, mỗi yêu cầu TCP được biểu diễn thành JSON UTF-8 và kết thúc bằng ký tự xuống dòng. Các trường chính gồm type, requestId, action, data và timestamp. Phản hồi dùng type RESPONSE và requestId tương ứng để Client ghép kết quả với yêu cầu; thông báo chủ động từ Server dùng type EVENT. Quy ước một dòng JSON tạo ranh giới bản ghi ở tầng ứng dụng.")
    add_body(doc,"Giới hạn khung TCP được đặt ở mức 1 MiB trước khi phân tích JSON. Giới hạn này giúp tránh cấp phát bộ nhớ không giới hạn cho một thông điệp lỗi hoặc quá lớn. Server mở worker xử lý từng socket, dùng thread pool có giới hạn theo cấu hình số Client. Socket bật keep-alive, timeout đọc và TCP_NODELAY trong quá trình giao tiếp [8], [9].")
    add_body(doc,"Kênh TCP/TLS xử lý các chức năng yêu cầu phiên dài và cập nhật tức thời: heartbeat, tên thiết bị, danh sách phòng, tạo/tham gia/rời phòng, sự kiện thành viên, bắt đầu thi, câu trả lời, kết thúc bài thi và bảng xếp hạng. Server không gửi đáp án đúng trong payload câu hỏi; việc chấm và cập nhật kết quả diễn ra tại Server [8].")
    add_table_caption(doc,"Bảng 1.1. Đối chiếu TCP, TLS và HTTPS")
    add_table(doc,["Thành phần","Vai trò","Liên hệ trong VocaClass"],[
      ("TCP","Luồng byte tin cậy, có thứ tự giữa hai endpoint; không tạo ranh giới thông điệp cho ứng dụng.","Socket dài hạn cho phòng, thành viên và bài thi; JSON line là quy ước đóng khung."),
      ("TLS","Bảo vệ dữ liệu bằng mã hóa, kiểm tra toàn vẹn và xác thực chứng chỉ theo cấu hình.","Bọc socket TCP và bảo vệ API HTTPS; Client kiểm tra chứng chỉ được pin."),
      ("HTTPS","HTTP truyền qua một kênh được bảo vệ bằng TLS.","API đăng ký/đăng nhập, tra từ vựng, tải bài học, lịch sử và xem lại."),
    ],[3.0,7.2,7.2])

    heading(doc,"1.4. TLS và HTTPS",2)
    add_body(doc,"TLS tạo kênh bảo vệ giữa Client và Server. Trong quá trình bắt tay, hai đầu thương lượng tham số bảo mật và thiết lập khóa phiên; chứng chỉ Server giúp Client kiểm tra danh tính endpoint. TLS cung cấp tính bí mật và tính toàn vẹn cho dữ liệu đang truyền, nhưng không tự chứng minh nghiệp vụ phía Server là đúng và không thay thế việc kiểm tra quyền trong ứng dụng [2].")
    add_body(doc,"HTTPS là cách sử dụng HTTP trên một kết nối được bảo vệ bằng TLS. HTTP định nghĩa ngữ nghĩa yêu cầu và phản hồi, phương thức, trạng thái, header và nội dung; TLS bảo vệ kênh truyền. RFC 9110 mô tả URI https và cách Client thiết lập kênh TLS trước khi gửi yêu cầu HTTP [3].")
    add_body(doc,"VocaClass cung cấp HTTPS API trên cổng mặc định 8443. Các endpoint gồm /api/v1/auth/register, /api/v1/auth/login, /api/v1/vocabulary/search, /api/v1/vocabulary/lesson, /api/v1/study/history và /api/v1/study/review. API nhận hoặc trả JSON; dữ liệu được giới hạn và kiểm tra trước khi gọi lớp DAO [8], [9].")
    add_body(doc,"Client VocaClass dò máy chủ trong LAN, đối chiếu fingerprint SHA-256 của chứng chỉ công khai được đóng gói cùng ứng dụng rồi mới tạo kết nối TLS. Cơ chế pinning giúp từ chối endpoint có chứng chỉ khác. Khi thay chứng chỉ Server, cần cập nhật chứng chỉ công khai trong tài nguyên Client và phát hành lại Client; cấu hình này hướng đến môi trường LAN của dự án, chưa phải quy trình cấp phát chứng chỉ công khai cho dịch vụ Internet [8].")

    heading(doc,"1.5. Socket Java, JSON và JDBC",2)
    add_body(doc,"Java cung cấp Socket/ServerSocket cho giao tiếp TCP và SSLSocket/SSLServerSocket cho giao tiếp có TLS. ServerSocket lắng nghe cổng và chấp nhận kết nối mới; mỗi socket được chấp nhận đại diện cho một kết nối độc lập. Java Secure Socket Extension cung cấp các lớp và ngữ cảnh TLS để ứng dụng tạo kết nối an toàn [4], [5].")
    add_body(doc,"VocaClass được xây dựng bằng Java 17 và Swing. Client dùng ClientConnection cho TCP/TLS và HttpsApiClient cho HTTPS. Phía Server có TcpServer, ApplicationService, HttpsApiServer và HttpsApiService. Cả hai dịch vụ gọi các DAO dùng chung thay vì cho Client kết nối trực tiếp cơ sở dữ liệu.")
    add_body(doc,"JDBC là API Java để kết nối nguồn dữ liệu quan hệ, gửi câu lệnh và đọc kết quả. MySQL Connector/J là trình điều khiển JDBC cho MySQL. Dự án dùng DAO để gom truy vấn theo nghiệp vụ và PreparedStatement để truyền tham số. Kết nối cùng thông tin xác thực MySQL được lưu ở cấu hình Server; Client chỉ gửi yêu cầu ứng dụng [6], [7], [8].")

    heading(doc,"1.6. Liên hệ giao thức với VocaClass",2)
    add_body(doc,"VocaClass tách kênh theo đặc tính nghiệp vụ. Các thao tác đọc từ điển và xác thực thường là yêu cầu HTTP riêng lẻ, phù hợp với mô hình request–response của HTTPS. Phòng thi cần duy trì kết nối, gửi thông điệp lệnh và đẩy sự kiện đến nhiều Client, phù hợp với socket TCP/TLS lâu dài. UDP chỉ dùng cho bước tìm Server trên mạng LAN và không mang tài khoản hay dữ liệu học.")
    add_table_caption(doc,"Bảng 1.2. Phân công giao thức theo chức năng")
    add_table(doc,["Chức năng","Giao thức","Lý do lựa chọn"],[
      ("Tìm endpoint Server trong LAN","UDP Broadcast :8887","Khám phá nhanh endpoint; không gửi thông tin xác thực."),
      ("Đăng ký, đăng nhập, tra từ, bài học, lịch sử","HTTPS/TLS :8443","API request–response có cấu trúc; TLS bảo vệ dữ liệu."),
      ("Heartbeat, phòng, thành viên, bài thi, sự kiện","TCP/TLS :8888","Kết nối hai chiều, có thứ tự và giữ phiên; hỗ trợ đẩy EVENT."),
      ("Lưu trữ tài khoản và nội dung","JDBC từ Server đến MySQL","Tập trung dữ liệu và quyền truy cập tại Server."),
    ],[5.1,4.2,8.1])

    heading(doc,"CHƯƠNG 2. PHÂN TÍCH VÀ THIẾT KẾ HỆ THỐNG",1)
    heading(doc,"2.1. Bài toán và phạm vi ứng dụng",2)
    add_body(doc,"Ứng dụng phục vụ người học tiếng Anh cần tra từ, ghi nhớ từ theo chủ đề và tự đánh giá kiến thức. VocaClass hỗ trợ tài khoản người học, tra cứu từ và nghĩa tiếng Việt, hiển thị IPA và ví dụ khi có dữ liệu, ba bài học chủ đề, phòng thi nhóm, câu hỏi trắc nghiệm, bảng xếp hạng và lịch sử lần thi. Quản trị viên vận hành trên giao diện Server riêng.")
    add_body(doc,"Phạm vi phiên bản hiện tại tập trung vào ứng dụng desktop Java Swing hoạt động trong mạng LAN. Cơ sở dữ liệu MySQL đặt phía Server. Tra cứu từ vựng và các chức năng tài khoản dùng HTTPS/TLS; phòng và bài thi dùng TCP/TLS. Không mô tả ứng dụng web hoặc triển khai Internet công cộng vì cấu hình chứng chỉ và discovery hiện hướng tới LAN [8].")

    heading(doc,"2.2. Tác nhân và yêu cầu",2)
    add_table_caption(doc,"Bảng 2.1. Tác nhân và quyền")
    add_table(doc,["Tác nhân","Vai trò","Quyền chính"],[
      ("Người học","Sử dụng Client VocaClass để học và thi.","Đăng ký/đăng nhập; tra cứu; xem bài học và lịch sử; tạo hoặc tham gia phòng; làm bài; xem kết quả."),
      ("Quản trị viên","Đăng nhập giao diện quản trị tại Server.","Quản lý tài khoản và phòng; theo dõi kết nối TCP; xem trạng thái dịch vụ và thống kê."),
      ("MySQL","Hệ thống dữ liệu nội bộ, không phải người dùng.","Lưu tài khoản, từ, câu hỏi, phòng, phiên thi, câu trả lời và lịch sử."),
    ],[3.2,6.0,8.2])
    add_table_caption(doc,"Bảng 2.2. Yêu cầu chức năng")
    add_table(doc,["Mã","Yêu cầu","Kênh / điều kiện"],[
      ("F01","Tự tìm Server hợp lệ trên LAN và tạo phiên Client.","UDP discovery, kiểm tra fingerprint; TCP/TLS handshake."),
      ("F02","Đăng ký và đăng nhập tài khoản người học.","HTTPS; Server kiểm tra dữ liệu và ràng buộc session."),
      ("F03","Tra cứu từ theo từ/ nghĩa và cấp độ CEFR.","HTTPS API; trả danh sách từ phù hợp."),
      ("F04","Tải bộ từ cho các bài học chủ đề.","HTTPS API; xác minh người dùng, trả nghĩa/IPA."),
      ("F05","Xem lịch sử và chi tiết lần thi đã lưu.","HTTPS API; chỉ trả dữ liệu tài khoản hiện tại."),
      ("F06","Tạo, tìm, sửa, đóng, tham gia và rời phòng.","TCP/TLS; quyền chủ phòng và capacity được kiểm tra."),
      ("F07","Bắt đầu thi, nhận câu hỏi chung, gửi đáp án.","TCP/TLS; Server chọn bộ câu hỏi, chấm và lưu."),
      ("F08","Nhận sự kiện phòng và xem bảng xếp hạng.","TCP/TLS; sự kiện được phân phối tới Client liên quan."),
      ("F09","Quản trị tài khoản/phòng và giám sát kết nối.","Giao diện quản trị Server."),
    ],[1.4,8.0,8.0])
    add_table_caption(doc,"Bảng 2.3. Yêu cầu phi chức năng và tiêu chí")
    add_table(doc,["Yêu cầu","Cách đáp ứng trong thiết kế","Tiêu chí đánh giá"],[
      ("Bảo mật kênh","TLS trên TCP và HTTPS; Client pin chứng chỉ Server.","Chứng chỉ không khớp bị từ chối; dữ liệu truyền qua kênh mã hóa."),
      ("Bảo vệ mật khẩu","BCrypt ở Server; không đưa mật khẩu qua lệnh nghiệp vụ TCP.","Mật khẩu không lưu dạng rõ; LOGIN/REGISTER TCP bị từ chối."),
      ("Toàn vẹn thông điệp","JSON UTF-8, requestId, một dòng một frame, giới hạn 1 MiB.","Ghép đúng request–response; frame quá giới hạn bị từ chối."),
      ("Tính đồng bộ","Server là nguồn quyết định cho phòng, câu hỏi và điểm.","Các Client trong cùng phòng nhận trạng thái và kết quả nhất quán."),
      ("Khả năng vận hành","Thread pool có giới hạn, timeout và kiểm tra trạng thái kết nối.","Server phản hồi đúng lỗi, giải phóng socket khi Client rời."),
    ],[3.2,7.0,7.8])

    heading(doc,"2.3. Kiến trúc Client–Server, kênh và dữ liệu",2)
    add_body(doc,"Server khởi chạy các listener TCP/TLS và HTTPS/TLS cùng UDP discovery. Mỗi Client mở socket riêng; Server tạo ClientPeer, lưu peer trong ConnectionRegistry và giao request TCP cho ApplicationService. HTTPS API xử lý yêu cầu đăng ký, đăng nhập, từ vựng và lịch sử qua HttpsApiService. Dịch vụ HTTPS kiểm tra connectionId đang hoạt động và so sánh địa chỉ IP của yêu cầu với peer trước khi chấp nhận nghiệp vụ được xác thực.")
    add_figure(doc,figures[0],"Hình 2.1. Kiến trúc mạng của ứng dụng VocaClass",6.25)
    add_table_caption(doc,"Bảng 2.4. Cổng và kênh giao tiếp")
    add_table(doc,["Kênh","Cổng mặc định","Dữ liệu chính","Vị trí xử lý"],[
      ("UDP discovery","8887/UDP","Nonce, endpoint TCP/HTTPS, fingerprint chứng chỉ.","UdpDiscoveryServer, Client discovery."),
      ("TCP/TLS","8888/TCP","JSON line: request, response, event; phòng và thi.","TcpServer, ApplicationService."),
      ("HTTPS/TLS","8443/TCP","HTTP API và JSON; tài khoản, từ vựng, lịch sử.","HttpsApiServer, HttpsApiService."),
      ("MySQL","3306/TCP","SQL qua JDBC.","Chỉ tiến trình Server; Client không giữ thông tin DB."),
    ],[3.4,3.0,7.0,4.6])
    add_body(doc,"Trình tự khởi động Client gồm: dò Server bằng UDP; xác minh fingerprint; kết nối socket TCP/TLS; gửi DEVICE_NAME để nhận connectionId; gọi endpoint kiểm tra sức khỏe HTTPS; sau đó mới bật thao tác tài khoản. Cùng một Server Java tiếp nhận cả hai giao thức và dùng chung dữ liệu. Nhờ vậy, trạng thái người dùng đã xác thực trên socket có thể được gắn với yêu cầu HTTPS cùng endpoint và IP [8], [9].")

    heading(doc,"2.4. Mô hình hóa UML",2)
    add_body(doc,"Biểu đồ ca sử dụng xác định Người học và Quản trị viên là hai tác nhân. Kênh UDP chỉ phục vụ khám phá Server; các nghiệp vụ tài khoản/từ vựng/lịch sử gắn với HTTPS; phòng và thi gắn với TCP/TLS. MySQL là thành phần nội bộ nên không biểu diễn như tác nhân bên ngoài.")
    add_figure(doc,figures[1],"Hình 2.2. Biểu đồ ca sử dụng VocaClass",6.25)
    add_body(doc,"Trình tự đăng nhập và tra cứu từ thể hiện rõ hai kết nối cùng tồn tại: Client tạo socket TCP/TLS và lấy connectionId; sau đó gọi HTTPS API. API liên hệ ConnectionRegistry để xác minh phiên, rồi gọi DAO và cơ sở dữ liệu. Tra cứu từ không đi qua lệnh TCP.")
    add_figure(doc,figures[2],"Hình 2.3. Trình tự đăng nhập và tra cứu từ qua HTTPS",6.25)
    add_body(doc,"Trình tự thi nhóm mô tả vai trò quyết định của Server: tạo phòng, kiểm tra quyền tham gia, chọn một bộ câu hỏi dùng chung, gửi sự kiện EXAM_STARTED, nhận câu trả lời, chấm và phát kết quả. Đáp án đúng không gửi trước cho Client.")
    add_figure(doc,figures[3],"Hình 2.4. Trình tự tổ chức phòng thi nhóm qua TCP/TLS",6.25)
    add_body(doc,"Máy trạng thái mô hình hóa vòng đời phiên người dùng từ dò Server, kết nối, đăng nhập, học từ vựng, tham gia phòng đến làm bài và xem kết quả. Trạng thái thi trên dữ liệu lưu trữ được quản lý riêng như RUNNING, COMPLETED hoặc CANCELLED; sơ đồ này tập trung vào trạng thái tương tác ở phía người dùng.")
    add_figure(doc,figures[4],"Hình 2.5. Máy trạng thái phiên người dùng",6.25)
    add_body(doc,"Biểu đồ hoạt động mô tả luồng chính từ khi Client tìm Server tới lúc người học chọn một trong ba nhánh: học từ vựng, xem lịch sử hoặc tham gia phòng thi. Mỗi nhánh dùng API hoặc socket phù hợp rồi quay về trang chính.")
    add_figure(doc,figures[5],"Hình 2.6. Luồng hoạt động chính",6.0)
    add_body(doc,"Biểu đồ lớp đối chiếu các lớp triển khai thực tế. ClientFrame điều phối giao diện, ClientConnection truyền TCP/TLS, HttpsApiClient gọi API. Server phân chia socket TCP, dịch vụ nghiệp vụ, dịch vụ HTTPS, registry phiên và các DAO; các DAO đi vào lớp Database để truy cập MySQL.")
    add_figure(doc,figures[6],"Hình 2.7. Biểu đồ lớp và các lớp hiện thực chính",6.25)

    heading(doc,"2.5. Thiết kế dữ liệu và bảo vệ thông tin",2)
    add_body(doc,"Cơ sở dữ liệu lưu tài khoản và lịch sử đăng nhập; nội dung học gồm categories, vocabulary, questions và answers; hoạt động thi gồm rooms, room_members, exam_sessions, exam_questions, exam_participants và exam_answers. Các khóa ngoại liên kết câu hỏi với từ vựng/chủ đề, phòng với người tạo, phiên thi với phòng và người tham gia, đáp án với phiên thi [9].")
    add_table_caption(doc,"Bảng 2.5. Các thực thể dữ liệu chính")
    add_table(doc,["Nhóm thực thể","Bảng tiêu biểu","Mục đích"],[
      ("Tài khoản","users, login_history","Hồ sơ, mật khẩu đã băm, trạng thái tài khoản và lịch sử phiên."),
      ("Nội dung học","categories, vocabulary","Từ, IPA, từ loại, nghĩa tiếng Việt, ví dụ, CEFR và nguồn."),
      ("Ngân hàng câu hỏi","questions, answers","Câu hỏi, lựa chọn, mức độ và cờ đáp án đúng phía Server."),
      ("Phòng và thành viên","rooms, room_members","Mã phòng, chủ phòng, capacity, thời lượng và trạng thái thành viên."),
      ("Phiên thi","exam_sessions, exam_questions","Thời gian thi, bộ câu hỏi, vị trí câu hỏi và trạng thái phiên."),
      ("Kết quả","exam_participants, exam_answers","Điểm, trạng thái người thi, lựa chọn và kết quả từng câu."),
    ],[4.0,6.3,7.7])
    add_body(doc,"Server áp dụng các biện pháp sau trong phạm vi ứng dụng: pin chứng chỉ ở Client; mật khẩu tài khoản và mật khẩu phòng được băm bằng BCrypt; API HTTPS gắn với connectionId và địa chỉ Client; các thao tác nghiệp vụ kiểm tra quyền người dùng; thông tin MySQL chỉ xuất hiện ở cấu hình Server; đáp án được chấm phía Server. Những biện pháp này giảm rủi ro lộ dữ liệu trên LAN nhưng không thay thế quản trị hệ điều hành, bảo vệ tệp keystore và cập nhật chứng chỉ.")
    add_body(doc,"Một hạn chế của mô hình pin chứng chỉ là khi chứng chỉ thay đổi cần cập nhật và phân phối lại resource Client. Bản triển khai hiện hướng đến LAN; chưa cấu hình Public IP hoặc chứng chỉ CA công khai. Trạng thái socket/discovery hiện thời nằm trong RAM Server, trong khi tài khoản, từ vựng và kết quả thi được lưu bền vững trong MySQL [8].")

    heading(doc,"CHƯƠNG 3. CÀI ĐẶT, HƯỚNG DẪN VÀ KIỂM THỬ",1)
    heading(doc,"3.1. Môi trường phát triển",2)
    add_table_caption(doc,"Bảng 3.1. Môi trường và công cụ")
    add_table(doc,["Thành phần","Giá trị theo cấu hình dự án","Vai trò"],[
      ("Ngôn ngữ/runtime","Java 17","Xây dựng Client desktop và Server."),
      ("Giao diện","Java Swing","Màn hình học tập và giao diện quản trị."),
      ("Build","Apache Maven","Biên dịch, quản lý thư viện và đóng gói JAR."),
      ("Cơ sở dữ liệu","MySQL","Lưu tài khoản, nội dung, phòng và kết quả."),
      ("Kết nối dữ liệu","JDBC / MySQL Connector/J","DAO truy xuất dữ liệu tại Server."),
      ("Mạng","UDP discovery, TCP/TLS, HTTPS/TLS","Tìm Server và trao đổi yêu cầu nghiệp vụ."),
      ("Định dạng thông điệp","JSON UTF-8","API body và các frame trên socket."),
    ],[4.0,6.0,8.0])
    add_body(doc,"Các cổng mặc định là UDP 8887, TCP/TLS 8888 và HTTPS/TLS 8443. MySQL thường dùng cổng 3306 ở mạng nội bộ của máy Server. Cổng thực tế có thể được điều chỉnh qua cấu hình Server; firewall trên mạng LAN cần cho phép Client liên lạc tới các listener tương ứng [8].")

    heading(doc,"3.2. Cài đặt và khởi chạy",2)
    add_body(doc,"Trước khi chạy ứng dụng, tạo cơ sở dữ liệu theo database/IMPORT_GUIDE.md, sao chép config/server.env.example thành config/server.env, nhập thông tin MySQL và thiết lập keystore TLS ở máy Server. Giữ tệp cấu hình bí mật và keystore riêng tư trên Server; chỉ chứng chỉ công khai được đóng gói cùng Client [8].")
    for s in [
      "Khởi động MySQL và nhập các script SQL theo hướng dẫn trong database/IMPORT_GUIDE.md.",
      "Cấu hình config/server.env gồm thông tin kết nối MySQL, cổng dịch vụ và đường dẫn/mật khẩu keystore.",
      "Nếu tạo chứng chỉ mới, chạy scripts/setup-tls.ps1 -ServerIp <địa_chỉ_IP_LAN> tại máy Server rồi cập nhật Client theo hướng dẫn TLS_SETUP.md.",
      "Tại thư mục dự án, chạy mvn clean package để biên dịch và đóng gói.",
      "Khởi chạy vn.vocaclass.server.ServerMain tại máy chủ; đăng nhập giao diện quản trị.",
      "Khởi chạy Client bằng java -jar target/vocaclass-network-app-1.0.0.jar hoặc Run Configuration VocaClass Client trong IDE.",
      "Để thử LAN, đặt máy Client và Server trong cùng mạng cho phép broadcast và kết nối ngang hàng; mở các cổng 8887/UDP, 8888/TCP và 8443/TCP trong firewall Private.",
    ]:
      add_numbered(doc,s)

    heading(doc,"3.3. Hướng dẫn sử dụng",2)
    heading(doc,"3.3.1. Đăng ký, đăng nhập và tra cứu",3)
    add_body(doc,"Mở Client và chờ chương trình tìm Server. Khi phiên kết nối được xác minh, chọn đăng ký tài khoản hoặc nhập tên đăng nhập/email cùng mật khẩu. Sau khi xác thực thành công, mở mục tra cứu; nhập từ tiếng Anh hoặc nghĩa tiếng Việt và chọn cấp độ CEFR nếu cần. Kết quả hiển thị từ, nghĩa, phiên âm IPA, từ loại hoặc ví dụ khi dữ liệu có sẵn.")
    heading(doc,"3.3.2. Học theo chủ đề và xem lịch sử",3)
    add_body(doc,"Chọn một trong các bài học chủ đề để tải danh sách từ theo HTTPS, sau đó duyệt thẻ từ. Mục lịch sử hiển thị các lần thi đã lưu; người học có thể mở chi tiết lần thi để xem câu trả lời và kết quả. Nếu chưa có lần thi, danh sách lịch sử có thể rỗng.")
    heading(doc,"3.3.3. Tạo phòng và tham gia bài thi",3)
    add_body(doc,"Người học tạo phòng, đặt tên, số lượng câu hỏi, sức chứa và thời lượng; có thể đặt mật khẩu phòng. Người khác nhập mã phòng và mật khẩu nếu có để tham gia. Chủ phòng có thể chỉnh sửa hoặc đóng phòng. Khi bắt đầu, Server chọn một bộ câu hỏi chung và gửi thông báo tới thành viên; người học gửi lựa chọn qua TCP/TLS. Server chấm, lưu kết quả và cập nhật bảng xếp hạng.")
    heading(doc,"3.3.4. Quản trị hệ thống",3)
    add_body(doc,"Quản trị viên đăng nhập giao diện riêng tại máy Server để theo dõi listener, kết nối Client, tài khoản và phòng. Cửa sổ quản trị dùng dữ liệu cùng Server; người học không có quyền truy cập trực tiếp vào MySQL.")

    heading(doc,"3.4. Kịch bản kiểm thử",2)
    add_body(doc,"Bảng dưới đây xác định các ca kiểm thử chức năng và tiêu chí mong đợi để thực hiện trên một mạng LAN có Server, MySQL và tối thiểu hai Client. Đây là kế hoạch kiểm thử, không ghi nhận kết quả thực thi của phiên chạy cụ thể.")
    add_table_caption(doc,"Bảng 3.2. Kịch bản kiểm thử đề xuất")
    add_table(doc,["Mã","Kịch bản","Kết quả mong đợi"],[
      ("T01","Khởi động Server với cấu hình hợp lệ.","TCP/TLS, HTTPS và discovery khởi chạy; giao diện Server báo trạng thái."),
      ("T02","Client tìm Server trong LAN và kết nối chứng chỉ hợp lệ.","Client nhận connectionId, kiểm tra HTTPS health và bật màn hình đăng nhập."),
      ("T03","Thử kết nối với fingerprint sai hoặc TLS handshake lỗi.","Client từ chối kết nối và tiếp tục dò/thử lại."),
      ("T04","Đăng ký, đăng nhập sai/đúng thông tin qua HTTPS.","Đúng: trả hồ sơ; sai: từ chối; lịch sử phiên cập nhật đúng."),
      ("T05","Tra từ, lọc CEFR, tải bài học, xem lịch sử.","API trả dữ liệu JSON phù hợp quyền và điều kiện đầu vào."),
      ("T06","Tạo phòng, tham gia với mật khẩu sai/đúng, rời phòng.","Server kiểm tra quyền, capacity và mật khẩu; trạng thái thành viên cập nhật."),
      ("T07","Hai Client cùng tham gia bài thi và nộp đáp án.","Nhận cùng bộ câu hỏi; đáp án được chấm tại Server; kết quả/bảng xếp hạng đồng nhất."),
      ("T08","Gửi frame TCP JSON vượt quá 1 MiB hoặc sai định dạng.","Server từ chối frame lỗi, không xử lý thành công yêu cầu đó."),
      ("T09","Chạy nhiều Client đồng thời, ngắt socket đột ngột.","Server xử lý trong giới hạn cấu hình, đóng peer và cập nhật trạng thái phiên."),
      ("T10","Đăng nhập bằng tài khoản khác trên kết nối đã gắn người dùng.","Server từ chối đăng nhập xung đột theo chính sách ConnectionRegistry."),
    ],[1.5,7.6,8.9])
    add_body(doc,"Mã nguồn dự án có các nhóm kiểm thử cho TLS transport, server discovery, xử lý đồng thời, định tuyến dữ liệu nhạy cảm và các DAO bài thi. Khi hoàn thiện báo cáo nộp, người thực hiện nên chạy các kiểm thử phù hợp với cấu hình MySQL/keystore của máy triển khai và bổ sung ngày chạy, môi trường, log hoặc ảnh minh chứng; không nên suy ra kết quả đạt chỉ từ việc có tệp kiểm thử trong dự án.")

    heading(doc,"KẾT LUẬN VÀ HƯỚNG PHÁT TRIỂN",1)
    p=heading(doc,"1. Kết quả đạt được",2)
    for run in p.runs: run.italic=True
    add_body(doc,"Qua quá trình thực hiện, nhóm đã xây dựng ứng dụng VocaClass bằng Java Swing theo mô hình Client–Server, trong đó Server xử lý nghiệp vụ và là thành phần duy nhất kết nối tới MySQL. Client có thể tự tìm Server trong mạng LAN bằng UDP Broadcast; sau khi xác minh chứng chỉ, ứng dụng duy trì kết nối TCP/TLS cho các chức năng cần cập nhật hai chiều.")
    add_body(doc,"Ứng dụng hỗ trợ đăng ký, đăng nhập, tra cứu từ theo từ hoặc nghĩa, lọc theo cấp độ CEFR, học theo chủ đề, xem lịch sử và xem lại kết quả. Người học có thể tạo hoặc tham gia phòng thi, làm bài trắc nghiệm cùng thành viên khác và xem bảng xếp hạng. Các thao tác tài khoản, từ vựng và lịch sử sử dụng HTTPS/TLS; phòng và bài thi sử dụng TCP/TLS. Server giữ quyền chọn câu hỏi, chấm điểm và lưu kết quả. Thiết kế này thể hiện được cách phối hợp các giao thức mạng trong một ứng dụng học tập thực tế [8], [9].")
    p=heading(doc,"2. Hạn chế",2)
    for run in p.runs: run.italic=True
    add_body(doc,"Phiên bản hiện tại hướng tới mạng LAN. Việc tự tìm Server phụ thuộc khả năng truyền UDP Broadcast và cấu hình tường lửa của mạng; Client pin chứng chỉ công khai nên khi thay chứng chỉ cần cập nhật và phân phối lại Client. Dự án chưa thiết lập Public IP hoặc quy trình chứng chỉ CA công khai, vì vậy chưa hướng đến triển khai trực tiếp trên Internet [8].")
    add_body(doc,"Nội dung học và câu hỏi còn phụ thuộc vào bộ dữ liệu hiện có. Một phần ngân hàng câu hỏi được sinh theo mẫu từ dữ liệu từ điển nên cần tiếp tục rà soát chất lượng câu hỏi và phương án nhiễu. Trạng thái kết nối và discovery được giữ trong RAM của Server; nếu Server ngừng hoạt động, người học phải kết nối lại. Báo cáo chưa đưa ra số liệu đo tải, độ trễ hoặc độ ổn định khi có nhiều Client đồng thời.")
    p=heading(doc,"3. Hướng phát triển",2)
    for run in p.runs: run.italic=True
    add_body(doc,"Về chức năng học tập, có thể bổ sung lịch ôn tập lặp lại, danh sách từ cần ghi nhớ, mục tiêu học theo ngày và thống kê tiến độ theo cấp độ CEFR. Nội dung từ vựng và câu hỏi nên được biên tập, kiểm tra ví dụ và phương án nhiễu trước khi đưa vào các bài thi.")
    add_body(doc,"Về kết nối và vận hành, có thể bổ sung cơ chế khôi phục phiên sau khi mất mạng, kiểm tra tải với nhiều Client, ghi nhận độ trễ và theo dõi lỗi truy vấn. Nếu mở rộng ra ngoài LAN, cần thiết kế quy trình cấp phát và gia hạn chứng chỉ phù hợp, kiểm soát truy cập, sao lưu dữ liệu và giới hạn yêu cầu để bảo vệ Server.")

    heading(doc,"TÀI LIỆU THAM KHẢO",1)
    refs=[
      ("[1] W. Eddy (Ed.), Transmission Control Protocol (TCP), RFC 9293, IETF, 2022. ","RFC 9293","https://www.rfc-editor.org/rfc/rfc9293.html"),
      ("[2] E. Rescorla, The Transport Layer Security (TLS) Protocol Version 1.3, RFC 8446, IETF, 2018. ","RFC 8446","https://www.rfc-editor.org/rfc/rfc8446.html"),
      ("[3] R. Fielding, M. Nottingham, and J. Reschke (Eds.), HTTP Semantics, RFC 9110, IETF, 2022. ","RFC 9110","https://www.rfc-editor.org/rfc/rfc9110.html"),
      ("[4] Oracle, Java Secure Socket Extension (JSSE) Reference Guide. ","JSSE Reference Guide","https://docs.oracle.com/en/java/javase/17/security/java-secure-socket-extension-jsse-reference-guide.html"),
      ("[5] Oracle, The Java Tutorials: All About Sockets. ","All About Sockets","https://docs.oracle.com/javase/tutorial/networking/sockets/"),
      ("[6] Oracle, The Java Tutorials: JDBC Basics. ","JDBC Basics","https://docs.oracle.com/javase/tutorial/jdbc/basics/"),
      ("[7] Oracle, MySQL Connector/J Developer Guide. ","Connector/J Developer Guide","https://dev.mysql.com/doc/connector-j/en/"),
      ("[8] Dự án VocaClass, README.md, docs/NETWORK_ARCHITECTURE.md, docs/TLS_SETUP.md và mã nguồn Java, phiên bản trong workspace, truy cập ngày 16-12-2026. ","Tài liệu kiến trúc và cấu hình VocaClass",""),
      ("[9] Dự án VocaClass, database/02_create_tables.sql và database/IMPORT_GUIDE.md, phiên bản trong workspace, truy cập ngày 16-12-2026. ","Lược đồ MySQL và hướng dẫn nhập dữ liệu",""),
    ]
    for prefix,label,url in refs:
        p=doc.add_paragraph(); p.paragraph_format.left_indent=Cm(0.55); p.paragraph_format.first_line_indent=Cm(-0.55); p.paragraph_format.space_after=Pt(7)
        add_run_font(p.add_run(prefix),size=11.5)
        if url: add_hyperlink(p,label,url)
        else: add_run_font(p.add_run(label),size=11.5,bold=True,color=BLUE)

    heading(doc,"PHỤ LỤC A. MÃ NGUỒN PLANTUML",1)
    add_body(doc,"Các khối mã dưới đây tương ứng với các hình trong Chương 2. Có thể sao chép từng khối từ dòng @startuml đến @enduml vào PlantUML để dựng lại biểu đồ. Bản văn bản thuần UTF-8 cũng được lưu trong tệp PlantUML_VocaClass.puml kèm báo cáo.")
    blocks=[]
    for name in ["VocaClass_UseCase","VocaClass_Sequence_HTTPS","VocaClass_Sequence_TCP_Exam","VocaClass_State","VocaClass_Activity","VocaClass_Class"]:
        start=PUML.index("@startuml "+name)
        end=PUML.index("@enduml",start)+len("@enduml")
        blocks.append(PUML[start:end])
    code_titles=[
      "A.1. Sơ đồ use case",
      "A.2. Sơ đồ trình tự đăng nhập và tra cứu từ",
      "A.3. Sơ đồ trình tự phòng thi nhóm",
      "A.4. Sơ đồ trạng thái phiên người dùng",
      "A.5. Sơ đồ hoạt động",
      "A.6. Sơ đồ lớp",
    ]
    for title,code in zip(code_titles,blocks):
        add_code(doc,title,code)
        if title != code_titles[-1]: doc.add_page_break()

    doc.save(OUT_DOCX)
    print("Created",OUT_DOCX)
    print("Created",OUT_PUML)
    print("Figures",*[p.name for p in figures])
    print("DOCX bytes",OUT_DOCX.stat().st_size)

def append_inventory():
    ref=Path(r"E:\taixuong\BaoCaoHocPhanLTM.docx")
    artifact=WORK/"artifact.md"
    current=artifact.read_text(encoding="utf-8")
    marker="\n## Kiểm kê part DOCX tham chiếu (tên / kích thước byte / SHA-256)\n"
    if marker in current:
        current=current.split(marker,1)[0]
    lines=["\n## Kiểm kê part DOCX tham chiếu (tên / kích thước byte / SHA-256)\n"]
    with ZipFile(ref) as z:
        for info in sorted(z.infolist(),key=lambda x:x.filename):
            digest=sha256(z.read(info.filename)).hexdigest()
            lines.append(f"- {info.filename} / {info.file_size} / {digest}\n")
    artifact.write_text(current+"".join(lines),encoding="utf-8")

if __name__=="__main__":
    build()
    append_inventory()
