# Báo cáo distill mẫu DOCX

## Tài liệu tham chiếu

- Đường dẫn: E:\taixuong\BaoCaoHocPhanLTM.docx
- SHA-256: 07f2c4ab52285c37aa43c1ebd591155b80825c5d7d7726f8f48743392163cdd8
- Số section: 6. Số trang không xác minh được vì môi trường không có LibreOffice soffice.exe; lệnh renderer của skill đã được thử và dừng tại bước tìm LibreOffice.
- Thành phần DOCX: 554 đoạn thân, 12 bảng, 49 ảnh nội tuyến.
- File tham chiếu được giữ nguyên; đây là báo cáo về DTPRO Social nên nội dung nghiệp vụ và tên sinh viên trong đó không phải chỉ dẫn cho đề tài mới.

## Bố cục và trang

- Khổ A4, dọc, trong cả sáu section.
- Section 1–2: lề trái 1,08 in, phải 0,30 in, trên 1,92 in, dưới 1,56 in; header 0,63 in, footer 1,40 in.
- Section 3: lề trái 1,08 in, phải 0,30 in, trên 0,72 in, dưới 0,19 in; header/footer đặt 0 in.
- Section 4–6: lề trái 1,08 in, phải 0,30 in, trên 0,71 in, dưới 1,06 in; header 0,33 in, footer 0,90 in.
- Section 1 bắt đầu continuous; 2–6 bắt đầu trang mới. Tất cả portrait; không bật different-first-page hoặc odd/even headers.
- Các trang có mẫu nội dung riêng: hai trang bìa gần trùng nhau, trang nhận xét, lời cảm ơn, mục lục và danh mục, nội dung ba chương, kết luận, tài liệu tham khảo.

## Kiểu chữ và thành phần

- Normal dùng Times New Roman; cỡ chữ thường được đặt trực tiếp theo từng đoạn/run.
- Body Text: 13 pt, căn đều trong phần lời cảm ơn và nội dung.
- Heading 1: 16 pt đậm; Heading 2: 15 pt đậm, thường căn giữa; Heading 3: 15 pt đậm.
- Tiêu đề bìa: 20 pt đậm, căn giữa; các dòng thông tin người thực hiện/lớp/giảng viên: 16 pt.
- Mẫu có kiểu mục lục toc 1–3, 12 bảng, 49 hình/ảnh; đa số tiêu đề đoạn và định dạng run được áp trực tiếp thay vì dùng style chuẩn.
- Hình ảnh đóng vai trò sơ đồ kiến trúc, UML và ảnh giao diện; bảng chủ yếu ghi yêu cầu, so sánh, môi trường và kết quả kiểm thử.
- Tên sơ đồ được trình bày như caption “Hình x.y.”, bảng theo dạng “Bảng x.y.”.

## Luồng nội dung và slot được viết lại

1. Bìa báo cáo: tên học phần, đề tài, sinh viên, lớp, giảng viên.
2. Nhận xét giảng viên.
3. Lời cảm ơn.
4. Mục lục, danh mục hình/bảng và từ viết tắt.
5. Lời mở đầu.
6. Chương 1: cơ sở lý thuyết, mô hình mạng và giao thức.
7. Chương 2: bài toán, yêu cầu, kiến trúc, luồng giao tiếp, UML và dữ liệu.
8. Chương 3: môi trường, triển khai, hướng dẫn và kịch bản kiểm thử.
9. Kết luận, hướng phát triển, tài liệu tham khảo và phụ lục mã PlantUML.

Các nội dung DTPRO Social, tên người học, ảnh giao diện cũ và chi tiết đặc thù mạng xã hội được thay bằng thông tin VocaClass đã đối chiếu với workspace. Thông tin cá nhân chưa có từ người dùng được để dưới dạng chỗ điền, không tự suy đoán.

## Kiểm kê gói tham chiếu

Danh sách part, kích thước và SHA-256 của từng part được ghi ở cuối file. Các part styles, numbering, theme, headers/footers, images, relationships, document properties và phần XML khác đều được coi là preserve-only; không chỉnh sửa DOCX tham chiếu.

## Cổng kiểm tra

- Đã đọc nội dung, mục lục, bảng, hình, kiểu đoạn và kích thước section.
- Đã thử render trang tham chiếu bằng script renderer đi kèm skill; thất bại do thiếu LibreOffice trong runtime và PATH. Không có bản render để kiểm tra từng trang.
- Báo cáo cuối mở lại được bằng python-docx và có 7 hình nội tuyến, 10 bảng. Các hình sơ đồ PNG đã được xem trực quan ở kích thước gốc; lệnh render báo cáo cuối cũng dừng vì không tìm thấy LibreOffice.
- Đầu ra mới dùng khổ A4, font Times New Roman, cấu trúc trang bìa/nhận xét/lời cảm ơn/mục lục/ba chương/kết luận/tài liệu/phụ lục tương ứng. Không chép nguyên lề phải 0,30 in và lề section bất thường của mẫu để tránh nội dung mới bị co hẹp hoặc tràn trang.

## Kiểm kê part DOCX tham chiếu (tên / kích thước byte / SHA-256)
- [Content_Types].xml / 2960 / 5abe4565fcd3f6a73cbfd60c22bfbfd5e23b5e44f76c8a4d5a477f92034f0f2f
- _rels/.rels / 737 / c30fe099dbcfed4ecc4ae544ccf82f432c8d3bb665e2a301df283738b196d803
- docProps/app.xml / 722 / c80ea9b3a189986bd0acde603a0afd680fbd6d9e247a6c08376ec038cde1550b
- docProps/core.xml / 959 / 9ad3f1a6537021b9342b269b18f2158327d325be58ac13d411289ee66e827b9d
- docProps/custom.xml / 961 / 7e0505b83602649a787697720a66a16809d4aafc81bf2bedd5b6f53142d8c5a1
- word/_rels/document.xml.rels / 8675 / 18c8d7b24f6f4c5237a5d45d4e3e1ed332ee05b65c6b59c2bd540d333615d8b3
- word/_rels/footer3.xml.rels / 289 / 945fc39fce65dd016b4dc56362fef96e0bf6b75b7c066948a9bf0fb17721923d
- word/_rels/footer4.xml.rels / 289 / 945fc39fce65dd016b4dc56362fef96e0bf6b75b7c066948a9bf0fb17721923d
- word/document.xml / 530655 / 38824326ca0d2661a28aa2c2a684e6077d8bbe30d32abb85d6ca390524ce7e85
- word/endnotes.xml / 3012 / 87dc10beabbe7bf4d052be60cd7a0f17445228f184f1c0fac5f48713c7994a5d
- word/fontTable.xml / 2965 / 959001af2bd6a84b65824afa44f0e4a88bde329b2cbd9b87b2df2331eeef9cfb
- word/footer1.xml / 9485 / d7873b3f73b376b058a08254f617df289c83d33ad9583a34b9bfe50e214bc0ef
- word/footer2.xml / 2861 / 02d27a994197b73ae8556fde34bc2b603038c768d59e950de81a8af1683067a4
- word/footer3.xml / 20862 / 209b0678bab716e5061fa70ef7287da4c79ed352a7d0f0b4156eaefa559cbd6f
- word/footer4.xml / 20873 / b66a52d00109fe88d9752bd34895beec67fefa1f02362efcdcc25f4fb2ae063d
- word/footnotes.xml / 3018 / a74517232eca955a3a46a589a639dc685c67f6cc08cfa4b5c20688ef24ebaba6
- word/header1.xml / 13441 / fb102dceb69b5a8833474ac39d4274557f78d9155fb455e627433a633b86b065
- word/header2.xml / 2861 / 51ec5310bcff391580344f62433aa59b25364e8c407f06388d62666f843c37de
- word/header3.xml / 13429 / 9420aa72fd450e86d497d0f3b675427621f1c6b5d50a12f747c6bd73b0e9273d
- word/header4.xml / 13140 / 91a9d165d001ca58eb6a319f59f56817a5768887b65f546297f76a5cd71ab702
- word/media/image1.jpeg / 14582 / 6f1cd96ed7cb094d8bc4e7ae736e3a82ec2885b3fb8b1b5dd4c1720cc56e7c59
- word/media/image10.png / 28340 / 94afe49a45a249ab050b717bc49bfcf00f0a494ff3893bc5b6b26f3d916c7b43
- word/media/image11.png / 20113 / 2ce9992aa1772b883f63775141bfa48da86880661580aab7d9ff8e148a60a83b
- word/media/image12.png / 36514 / 5c4dca13d86ff78c66c9baeafdb1c72106514ff5cc9dd3e59a286980ea89f99d
- word/media/image13.png / 33879 / b63630b11d2888d41a2fafa21c274ebdf1c70dc0315668ca41ab45f76dbc6b14
- word/media/image14.png / 31530 / 1e2318f3d598d466ded06faf3a22a831b512dc5629b0d0b7bc1f900ff2f5d65d
- word/media/image15.png / 36812 / bc62f54f15b6c39ced749e271a5f56a037c9082b0e03208fa54ff016890b0647
- word/media/image16.png / 34864 / e561615e64490acf69f08cfcd4c7978d2dc1996b23b1deedd50ee09c79b3e959
- word/media/image17.png / 33756 / 9215ec7acd0c11dc304ca4bbbbfcb8905ea085fa1a54621326f2663ecad98aee
- word/media/image18.png / 50126 / a45599a01e47d9bae355f574948eaf93b513810c46e9dd9be6f8ffba3f7eb105
- word/media/image19.png / 27826 / 802c781ef235f4449ec9983acf21bec1a6b754ec2238c5ab7d2a63c130f0e20c
- word/media/image2.png / 261 / edbe019008f0e9a7f38c5dde617c6d0871842beb6c811a63ae70dbda4b938c95
- word/media/image20.png / 26634 / 4da4ac96cd98c06a5a8dff90c3fdaaf82cb1d708f596f4c2f0b4eb4f08b086cb
- word/media/image21.png / 20951 / e1a45923b10557d04bda4c013b342a6aeaef14bca4da305ffac9d4edfeafc15c
- word/media/image22.png / 34761 / be3baed44eaa8789ac83cde9246d0513e21ccda032d2600512ece85ad5476777
- word/media/image23.png / 65955 / 02c553a06adaed6d510d7a928288b59247534d136b5478541b9650218bcaa7de
- word/media/image24.png / 56799 / 2c385b87c991331b850ef1171de0d32891b48b717d9ca42c2875216ab3d78f10
- word/media/image25.png / 30752 / 690bb72ca6dbce7806a5a4f95f263c5f7e4af09e01ff95ae39d21a6a2d4103c1
- word/media/image26.png / 23811 / 98fd9ba74b7abc41d0020a6a5b6e09fa6e9b9f300e85af182ea5c33dd7df32bd
- word/media/image27.png / 28742 / 31b733ec972e64f7c120c8c845ad22b9a2ce99b87d476aef3bff5debed4ce617
- word/media/image28.png / 24243 / cb81bf8cb17159445e0e402359a60ed3429b64c9874c686f5847282c3dbbb8ac
- word/media/image29.png / 35189 / feac25647d089239311d776095595111f395e4d36512873197e27c3aae34decb
- word/media/image3.jpeg / 36267 / e8d580f46795bdda6df5a68d67ee5149edba03ec8bcf67e415981d334fd1ad95
- word/media/image30.png / 29238 / b707840bfc3cd0197cb3552c3dc1cdafbd9e075846b9c70c610c2180681cf4b8
- word/media/image31.png / 33526 / 6457efff204926442026c27f1356f24af20b2c77ab6c2debcc194723a12013ef
- word/media/image32.png / 35085 / e1efe6db1b39037ab986e4b398a62c832c7166390024d6ffc78136fe473fb715
- word/media/image33.png / 28425 / 263f92d0a5c260bfa2233154a12054b5ba46ece7752aeabe353e535c33e31fff
- word/media/image34.png / 35240 / 64e0ce5e09a82ed048c3578120450aefce06bfe4c6f3649db69db0babcab2d5c
- word/media/image35.png / 30353 / d4b6b1d9bd59ed1ce0c0b6b442524bad3a8e8207cd7257b47bcd04dce0d7abbd
- word/media/image36.png / 21595 / d374031a5789fb6dd799167e8d3c1d10598a42129c14a9314e0c433582afd34c
- word/media/image37.png / 227870 / 1cc369b932427b502330b0f747fdb43ea0f6fcd235e0c883c80f3c7cb95dc67c
- word/media/image38.png / 240124 / 6fa95c737be7572d410a5f9d6f177be6acde2419c52166ea8ccd42c2586c5092
- word/media/image39.png / 116038 / 7147d7138d866c307fc1462a610f2bb0dd560245743bd7c1e0928e018a4ae63a
- word/media/image4.jpeg / 47302 / c8b781d25206c5d482efdd76af2b09bc412d4a6d80028117b9e8e250e9cb4521
- word/media/image40.png / 410313 / 6dac72097d5cb706e14db6bbb5b5f2e27e6442414b5ef133e7e052ce76e2e591
- word/media/image41.png / 807746 / 3fa60bbde949caeda644730974f4628959eb449a82b016bd0a20a269981c6f1c
- word/media/image42.png / 102160 / 790733ebb27ac8d33fa819528dde1983d86c4183182f751eec572baf4ae89313
- word/media/image43.png / 112587 / 4922099188ebfa257d62168cbba069603d76bfc4d23a3a9af6bdb6a9adbd4a68
- word/media/image44.png / 78629 / 9e40480a30803556b3dae41e37c3a8ff8d768a16eb4e3c7a10c471b7819f0063
- word/media/image45.png / 67542 / 03509bcdb3d9437c7ddf5dafae07cdabe8942cb1638a49efcc4881609bcd8272
- word/media/image46.png / 228058 / dce30be7b78231aebafddfde0f6300aee32c30fdae9339d06f0c6ffa984ea82a
- word/media/image47.png / 32514 / 31f79fc870c8f55d4db9e434454586fefc867125b4b39bbfaf00c85d6c7eadcf
- word/media/image48.png / 34609 / 14e41171224d782c440a7581c73e04c3585720d05af252fc81e9a6bf444084e2
- word/media/image49.png / 110948 / 5c0174213222d7259fad72a61a302f389e4eefb4867b3837f0df4a0d6b989081
- word/media/image5.jpeg / 35287 / 310b0a503c6d662b5ee78f0d1f1353fdf123f28cda4c5260f3298aa227e16dee
- word/media/image6.jpeg / 36599 / d77e509ef324f6f2834d94ea0d3009779cecc31f3a25b17b9c12d564aa7d8ad2
- word/media/image7.jpeg / 19992 / 1259c921fda26301c73d82dcf602bbf77fbe36788fbacef1d4987deba904bb11
- word/media/image8.png / 49019 / 9b5cacb182e117123596ff4811aa0c4a4d0d9726e337803fe6ff115656244835
- word/media/image9.png / 25323 / 585d581be6e0968a91e37814f961fbb36286f473d143348092585121e69c006b
- word/numbering.xml / 67289 / 5dd97070913195211ab71430ca4d902772a981510ff4113ec63133d3670423d5
- word/settings.xml / 3166 / 1fb45dae2f0d81133f3abe1b04eee7d05639ed1e7fc598f5ed2b939611078e88
- word/styles.xml / 34672 / 2b72de1f039ebc95e159a31e73480bf5d71dc389995dfd01649d596507fa20cd
- word/theme/theme1.xml / 6992 / bf4992e3fa7832e5c68fdbc4ec5189c8e5d347fef03c5ba2522ad704bde5078f
- word/webSettings.xml / 1018 / 3346314c93078070b454a95d0485bf9721dade13d89cfaa579cc32645fa7edef
