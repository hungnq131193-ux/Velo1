# Changelog

## v1.0.9 (2026-12-10)

- **Giao diện mới, hiện đại và dễ nhìn hơn:**
  - Bảng màu mới (nền trung tính, điểm nhấn xanh chàm), chế độ tối sâu hơn, chế độ ẩn danh tông tím than.
  - Thanh địa chỉ cao hơn, bo tròn mềm, có nút Tải lại/Dừng ngay trong ô địa chỉ; thanh tiến trình chuyển màu; đường kẻ phân cách mảnh.
  - Trang tab mới: biểu tượng và chữ Velo lớn, rõ; ô tìm kiếm nổi, lối tắt dạng ô vuông bo tròn có màu riêng, thẻ "quảng cáo đã chặn" và "DNS bảo mật", ảnh đại diện tài khoản Google.
  - Menu ⋮ bo tròn lớn, nút nhanh dạng tròn, công tắc gạt thay ô đánh dấu. Trang Cài đặt có biểu tượng màu và công tắc cùng tông.
- **Trang web hiển thị đúng sáng/tối, dễ đọc:** mặc định trang giữ màu gốc của nó (chỉ trang có sẵn giao diện tối mới chuyển tối theo Velo), không còn tự "ép tối" làm chữ khó đọc. Giao diện Sáng/Tối chọn trong Velo được áp dụng cho cả trang web. Ai muốn tối mọi trang thì bật "Làm tối trang web" trong menu hoặc Cài đặt (trang vốn đã tối thì không bị đảo màu).
- **YouTube như ứng dụng:** ẩn thanh địa chỉ để có thêm chỗ xem, thanh trạng thái theo màu YouTube (sáng/tối), ẩn lời mời "Mở ứng dụng", tắt vuốt-làm-mới để cuộn mượt; thanh dưới luôn hiện với Lùi, Tiến, Trang chủ, Tìm kiếm/nhập địa chỉ, Tab và Menu nên chuyển tab dễ dàng. Nhấn giữ biểu tượng Velo để mở thẳng YouTube. Có thể tắt trong Cài đặt.
- **Dịch trang web:** menu ⋮ → "Dịch trang". Dịch ngay trong trang (giữ nguyên bố cục, liên kết và trạng thái đăng nhập), nội dung tải thêm khi cuộn cũng được dịch. Đoạn bị máy chủ dịch từ chối được tự thử lại (có máy chủ dự phòng) nên cả trang được dịch hết, kể cả chữ trong khung nhúng, ô nhập và nút bấm; thanh dịch cho đổi ngôn ngữ (12 ngôn ngữ) hoặc xem "Bản gốc". Các trang mở tiếp trong tab vẫn được dịch cho tới khi chọn Bản gốc.
- **Cải thiện đăng nhập Google:** trình duyệt tự giới thiệu như một trình duyệt di động chuẩn (không gửi tên ứng dụng trong yêu cầu, thông tin trình duyệt nhất quán) để giảm khả năng Google chặn đăng nhập; nhận đúng email tài khoản trực tiếp từ Google (kể cả khi đăng nhập Gmail/YouTube trong tab thường); không còn báo "đã đăng nhập" khi phiên đã hết hạn. Đăng nhập xong Velo gợi ý bật đồng bộ Google Drive (tạo tệp mới hoặc dùng tệp có sẵn từ máy cũ).
- Sửa ô nhập địa chỉ bị tụt xuống sau khi vào/ra YouTube.
- Sửa ô địa chỉ vẫn hiện tên trang cũ sau khi bấm Trang chủ lúc trang đang tải.

## v1.0.8 (2026-12-10)

Bản sửa lỗi & tối ưu cho 1.0.7:

- **Phát nhạc/video nền ổn định + điều khiển trên thanh thông báo:**
  - Khi trang đang phát (video hoặc nhạc, kể cả trình phát chỉ có âm thanh), Velo chạy dịch vụ phát nội dung ở tiền cảnh nên hệ thống không còn tạm dừng/đóng trình duyệt sau một lúc phát nền hay khi tắt màn hình. Trước đây nhạc phát bằng thẻ audio không được tính là "đang phát" nên bị dừng khi rời ứng dụng.
  - Thanh thông báo & màn hình khóa có trình điều khiển media: tên bài, nghệ sĩ, ảnh bìa (nếu trang cung cấp), Phát/Tạm dừng, Bài trước/Bài tiếp (hoặc Lùi/Tới 10 giây), thanh tua; nút trên tai nghe Bluetooth cũng hoạt động. Video tắt tiếng (quảng cáo/xem trước tự phát) không hiện điều khiển.
  - Bổ sung giao diện Media Session cho trang web (WebView vốn không có) để trang báo được tên bài, ảnh bìa và nút chuyển bài.
- **Bảng Lịch sử, Dấu trang, Thông tin trang (nút ổ khóa) và menu nhấn giữ liên kết hiển thị đúng:** trước đây bảng bị co thành một dải hẹp chỉ còn các nút X.
- **Chế độ trang web cho máy tính không còn bị cắt ngang:** trang được thu nhỏ vừa đúng bề rộng thật của trang (đa số trang máy tính rộng 1200–1400px) thay vì cố định 1024px khiến phần bên phải bị cắt.
- **Dọn mã nguồn:** đổi tên các lớp giao diện và bộ chặn quảng cáo theo tên riêng của Velo (VeloTheme, VeloSheets, ShieldsEngine...). Cài đặt chặn quảng cáo và quy tắc tự thêm của bản cũ được tự động chuyển sang, không mất dữ liệu.
- **Biểu tượng ứng dụng mới:** quả địa cầu trắng trên nền xanh, chữ V tạo bởi hai đường kinh tuyến.
- **PiP không còn khựng/giật khi vuốt ra màn hình chính (viết lại cơ chế PiP cho video trong trang):**
  - Cửa sổ nổi giờ chỉ "cắt" đúng khung video từ trang đang hiển thị: trang web không bị đổi kích thước, không bị dàn lại bố cục, không bị chèn CSS ẩn phần tử — trình phát chạy liên tục như trong ứng dụng. Thanh công cụ chỉ được ẩn khi cửa sổ đã thật sự vào PiP, cùng một lượt dựng hình (không còn chớp/giật lúc chuyển).
  - Hiệu ứng vào PiP xuất phát đúng từ vị trí khung video; video đang bị cuộn khuất một phần được tự đưa vào giữa trước khi thu nhỏ để không bị cắt mất hình.
  - Video vào PiP từ chế độ toàn màn hình: lệnh tách khung video không còn bị áp lại 2–3 lần (mỗi lần làm trang dàn lại bố cục).
  - Không còn "giằng co" phát/tạm dừng với trang: tự phát lại sau khi trang tạm dừng tối đa 3 lần/5 giây thay vì liên tục 70 ms một lần.
  - Giảm tải luồng chính của trang khi phát video: không quét lại toàn bộ cây trang ở mỗi sự kiện phát/đệm (kết quả được lưu tạm), chỉ quét lại khi trang thêm video/iframe mới, tạm dừng mọi lần quét trong lúc PiP.
  - Ưu tiên tiến trình hiển thị trang ở mức cao kể cả khi ứng dụng ở nền (ưu tiên độ mượt hơn tiết kiệm pin).
- **Thoát video toàn màn hình hiển thị đúng:** Thanh địa chỉ và thanh điều hướng luôn hiện lại sau khi thoát toàn màn hình (kể cả sau khi đã vào PiP), không còn khoảng trống thừa phía trên thanh địa chỉ.
- **DNS bảo mật mặc định tắt:** Chỉ hoạt động khi người dùng tự bật trong mục DNS bảo mật. Khi nâng cấp từ bản cũ, DNS được tắt một lần; bật lại thì được giữ nguyên.
- **PiP mượt, không lỗi trình phát:** Trong cửa sổ nổi, trang web giữ nguyên bố cục và chỉ được thu nhỏ hình ảnh (trước đây trang bị dàn lại theo cửa sổ nhỏ khiến trình phát giật hoặc khởi tạo lại); không gửi lại thông số PiP khi không có gì thay đổi; Android 12+ không còn vào PiP hai lần khi vuốt về màn hình chính. Sửa triệt để giật/khựng khi video ở chế độ PiP ngoài màn hình chính: WebView được đánh thức lại và bộ đếm thời gian JS không còn bị đóng băng khi vào PiP, đồng thời tunnel DNS bảo mật (DoH) vẫn duy trì khi cửa sổ PiP còn hiển thị nên trang tiếp tục tải đúng.
- **Thay toàn bộ bộ lọc quảng cáo bằng bộ lọc chuẩn mở rộng (~104.000 quy tắc):** Gỡ bỏ toàn bộ danh sách lọc cũ, tích hợp bộ lọc chuẩn mới gồm danh sách whitelist/chuẩn, bộ lọc tùy chỉnh mở rộng, EasyList + EasyList tiếng Việt, bộ lọc chống chặn-quảng-cáo-ngược và chống đào coin — đồng bộ đúng cơ chế của trình duyệt tham chiếu. Đường cập nhật trực tuyến chuyển sang nguồn chính thức mới và tự xóa bộ lọc trực tuyến của bản cũ để tránh xung đột.
- **Chặn quảng cáo đầy đủ hơn:** Chặn cả các yêu cầu đi qua Service Worker của trang (trước đây lọt qua bộ lọc), và ẩn khung quảng cáo ngay khi trang bắt đầu dựng thay vì sau khi đã hiển thị.
- **Chặn quảng cáo hoạt động ngay khi mở ứng dụng:** Bộ lọc bắt đầu nạp ngay lúc ứng dụng khởi động, và trang đầu tiên chờ bộ lọc sẵn sàng thay vì tải không chặn trong lúc hơn 90.000 quy tắc đang được nạp. Sửa thêm lỗi một bộ chọn CSS không được hỗ trợ làm vô hiệu cả nhóm 40 quy tắc ẩn quảng cáo.
- **Video tiếp tục hiển thị khi vuốt ra màn hình chính:** Video đang phát (kể cả không ở chế độ toàn màn hình) tự chuyển sang cửa sổ nổi PiP chỉ còn khung video; trang không có video đang phát thì không bị thu nhỏ.
- **Thanh công cụ video gọn, không che video:** Chỉ hiện khi chạm vào video (không tự bật lên khi video tải/phát), dạng biểu tượng nhỏ đặt bên dưới (hoặc bên trên) khung video, tự ẩn sau 3 giây; bấm Ẩn thì không hiện lại cho video đó trong 10 phút.
- **Chế độ trang web cho máy tính hiển thị đúng:** Trang được dựng theo bố cục máy tính rộng 1024px và tự thu nhỏ vừa màn hình (trước đây chỉ đổi User-Agent nên trang vẫn dàn theo bề ngang điện thoại và tràn sang ngang).
- **Thanh hệ thống hiển thị đúng:** Sửa lỗi nút điều hướng hệ thống (Quay lại / Trang chủ / Đa nhiệm) bị "tàng hình" trắng trên nền trắng ở giao diện sáng, trên mọi màn hình (trình duyệt, Cài đặt, Tải xuống, Chặn quảng cáo, DNS, Đồng bộ). Thoát video toàn màn hình giờ khôi phục đầy đủ thanh trạng thái & thanh điều hướng. Hộp thoại theo đúng chế độ sáng/tối của hệ thống (Android 10+), và đổi chế độ sáng/tối khi đang mở ứng dụng được áp dụng ngay.
- **Trang chủ không còn hiện "about:blank":** Bấm Quay lại về Trang chủ giờ hiển thị đúng ô tìm kiếm thay vì địa chỉ `about:blank`.
- **Đồng bộ Google Drive đáng tin cậy hơn:**
  - Dấu trang / lịch sử đã xóa (kể cả "Xóa toàn bộ lịch sử") không còn tự quay lại sau lần đồng bộ kế tiếp, và việc xóa được lan sang máy khác; dấu trang thêm lại sau khi xóa vẫn được giữ.
  - Gộp dữ liệu đồng bộ chỉ còn một lần đọc + một lần ghi (trước đây ghi lại tệp cho từng mục, gây giật/treo giao diện khi đồng bộ).
  - Giảm tần suất ghi tệp lên Drive: tự đồng bộ tối đa 10 phút/lần khi duyệt web, cộng thêm khi thêm/xóa dấu trang và khi rời ứng dụng (trước đây cứ 12 giây mỗi lần tải trang) — tiết kiệm pin & dữ liệu di động.
  - Sửa lỗi đọc nhầm dữ liệu khi tiêu đề trang trùng tên khóa trong tệp đồng bộ.
- **Lướt web mượt hơn:** Ghi lịch sử và danh sách tab chuyển sang luồng nền (không còn ghi đĩa trên luồng giao diện mỗi lần tải trang / đổi tiêu đề); ô tìm kiếm không đọc lại tệp dấu trang + lịch sử ở mỗi lần gõ phím; gợi ý tìm kiếm luôn trả về UTF-8.
- **Tải video ổn định hơn:**
  - Tải YouTube thử lần lượt nhiều kiểu máy khách và kiểm tra luồng có tải được thật hay không trước khi hiển thị lựa chọn chất lượng, giảm lỗi "tải thất bại" do YouTube từ chối luồng (HTTP 403).
  - Bộ tải 4 luồng tự nối lại từng phân đoạn khi mạng chập chờn (tối đa 4 lần thử), thay vì hỏng cả tệp; tải HLS tự thử lại phân đoạn lỗi.
  - Sửa lỗi tệp tải bị thiếu nhưng vẫn báo "Đã tải xong" khi máy chủ ngắt giữa chừng.
  - Ghép hình + tiếng YouTube HD theo đúng thứ tự thời gian (MP4 xen kẽ chuẩn), video mở và tua nhanh hơn trên mọi trình phát.

## v1.0.7 (2026-12-10)

- **Nút sao chép nhanh liên kết ngay trên thanh địa chỉ:** Khi chạm vào thanh địa chỉ của trang đang mở, hiển thị ngay thẻ trang hiện tại kèm nút **Sao chép liên kết**, **Chia sẻ** và **Sửa địa chỉ** chỉ với một chạm, đồng thời để trống ô nhập giúp gõ tìm kiếm mới tức thì.
- **Tải video YouTube (HD 1080p/720p/360p & âm thanh M4A) và bộ tăng tốc tải video 4 luồng:**
  - Bổ sung bộ trích xuất luồng YouTube trực tiếp kết hợp bộ tải song song 4 luồng (tải đồng thời hình + tiếng, giữ kết nối TLS keep-alive, đệm 64–128 KB) cho cả YouTube, video MP4 trực tiếp và trình ghép phân đoạn HLS 4 luồng cùng bộ ghép phần cứng `MediaMuxer`.
  - Bổ sung header `Origin` chuẩn cho các luồng HLS bảo vệ chéo miền và điều tiết thông báo thanh trạng thái mượt mà kèm tốc độ tải thực tế (`MB/s`).
- **Thanh thông báo tiến trình tải tệp trên hệ thống Android:** Hiển thị trực tiếp phần trăm `%`, tốc độ `MB/s`, dung lượng đã tải và trạng thái ghép video ngay trên thanh thông báo trạng thái cho mọi tệp tải xuống, chạm vào thông báo mở ngay trình quản lý tệp tải về.
- **Tuỳ chọn thanh công cụ điều hướng ở dưới cuối trang (giữ thanh địa chỉ ở trên đầu):** Cho phép giữ thanh địa chỉ web gọn gàng ở đầu trang đồng thời đưa thanh công cụ điều hướng 5 nút (**Quay lại, Tiến tới, Trang chủ, Chuyển tab, Menu**) xuống cuối trang thuận tiện thao tác một tay.
- **Đăng nhập, Đăng xuất hoàn toàn & Đồng bộ 2 chiều qua Google / Google Drive:** Sửa triệt để cơ chế đăng xuất/đổi tài khoản Google (xóa sạch cookie phiên bảo mật `__Host-`/`__Secure-`/`HttpOnly`), đồng bộ gợi ý & lịch sử tìm kiếm trực tiếp từ tài khoản Google và hỗ trợ tự động đồng bộ 2 chiều lịch sử duyệt web, dấu trang qua Google Drive để chuyển dữ liệu liền mạch khi đổi máy.
- **Vuốt ngang tua video trên mọi trang web & giữ video phát liên tục khi vuốt ra màn hình chính:**
  - Nâng cấp bộ bắt cử chỉ cấp `window`, xuyên qua Shadow DOM, `<iframe>` cùng miền và cầu nối tua nhanh cho cả trình phát nhúng `<iframe>` chéo miền trên các trang xem phim mà không bị lớp phủ trình phát chặn.
  - Khắc phục lỗi mất/dừng video khi vuốt cử chỉ ra màn hình chính trên Android 12–16: tự động giữ luồng phát liên tục khi chuyển sang cửa sổ PiP toàn màn hình và giữ phát nền không bị ngắt bởi sự kiện `blur`/`fullscreenchange`.
- **Nâng cấp bộ lọc quảng cáo lên AdGuard AdBlocker (~59.000 quy tắc tối ưu):**
  - Tích hợp sẵn bộ quy tắc tối ưu mới nhất từ **AdGuard Base**, **AdGuard Mobile Ads**, **AdGuard Cookie Notices** và bộ lọc tiếng Việt `ABPVN` trong gói cài đặt gọn nhẹ dưới 2 MB.
  - Nâng cấp bộ đối chiếu quy tắc: hỗ trợ đầy đủ ưu tiên `$important`, phân loại chính xác tài nguyên (`$script`, `$image`, `$xhr`, `$subdocument`), mẫu ký tự đại diện `*`, quy tắc CSS `#$#`/`#@#` và nạp CSS ẩn quảng cáo sớm ngay khi trang bắt đầu hiển thị.
- **Bổ sung tuỳ chỉnh Chặn cửa sổ bật lên (Popup) & Chặn trang tự nhảy sang web/ứng dụng khác:** Thêm 2 công tắc độc lập trong Cài đặt và mục Chặn quảng cáo giúp khóa triệt để cửa sổ quảng cáo tự mở, ngăn trang web tự ý chuyển hướng sang sàn thương mại điện tử/trang rác hoặc tự gọi ứng dụng bên ngoài khi chưa được phép.

## v1.0.6 (2026-12-10)

- **Cập nhật sẵn bộ lọc chặn quảng cáo ngay khi cài đặt:** Tích hợp sẵn danh sách quy tắc chặn quảng cáo, trình theo dõi và máy chủ quảng cáo tiếng Việt kèm dấu thời gian phát hành, đồng thời tự động đồng bộ ngầm bộ lọc lần đầu sau khi cài đặt hoặc nâng cấp ứng dụng khi có mạng.
- **DNS bảo mật DoH chỉ hoạt động khi mở ứng dụng:** Điều phối vòng đời toàn cục qua `VeloApp` (bao gồm cả tiến trình `:incognito` và cửa sổ PiP) kết hợp `START_NOT_STICKY` + `onTaskRemoved`, tự động bật DNS ngay khi mở Velo và ngắt hoàn toàn tunnel VPN/socket TLS sau 750ms khi thoát ra nền.
- **Vuốt xuống để làm mới trang (Pull-to-Refresh):** Bổ sung thao tác kéo vuốt làm mới trang thuần Android SDK chuẩn Material 3, chống kích hoạt nhầm khi cuộn trang/phóng to đa điểm/xem video toàn màn hình, không tiêu tốn CPU khi nhàn rỗi.
- **Sửa lỗi bắt luồng tải video & ghép luồng HLS:**
  - Sửa lỗi mất luồng video do đổi URL `history.replaceState` / SPA và mất token cầu nối khi chuyển trang cùng tên miền.
  - Bắt trọn video CDN không có đuôi `.mp4` qua header `Sec-Fetch-Dest: video`, quét bộ nhớ đệm tài nguyên, bắt playlist `#EXTM3U` ẩn dưới đuôi `.txt`/API và loại bỏ các mảnh byte-range rác.
  - Bổ sung bộ tải & ghép phân đoạn HLS thuần Java (`VeloHlsDownloader`, hỗ trợ chọn luồng nét nhất, `fMP4` và giải mã `AES-128`) xuất ra tệp video hoàn chỉnh xem ngoại tuyến thay vì chỉ lưu tệp văn bản `.m3u8`.
- **Giao diện Tệp đã tải xuống toàn màn hình mới (`VeloDownloadsActivity`):** Khắc phục lỗi khung trống/vỡ bố cục và chuỗi `data:image/...`; hiển thị tiến trình `%` thời gian thực, dung lượng tệp, nguồn tải sạch, hỗ trợ chạm mở tệp trực tiếp, xóa từng mục/xóa danh sách và hiển thị tệp tải trong phiên Ẩn danh (tự xóa sạch khi đóng Ẩn danh).
- **Cập nhật OTA trực tiếp từ GitHub Releases:** Bổ sung trình kiểm tra, tải và xác thực gói cài đặt APK mới nhất từ `hungnq131193-ux/Velo1` ngay trong **Cài đặt → Cập nhật ứng dụng (OTA từ GitHub)** qua `VeloUpdateManager` và `VeloOtaFileProvider`.
- **Tối ưu tiết kiệm pin tối đa, giữ nguyên 100% tính năng:** Thay vòng lặp kiểm tra định kỳ bằng `MutationObserver` hướng sự kiện (0% CPU nền), tự đóng băng bộ đếm thời gian JS (`pauseTimers`) khi ẩn ứng dụng (vẫn giữ nguyên khi phát âm thanh nền hoặc `PiP`), tự ngủ đông các tab nền cũ quá 4 khung trang, tắt bộ đếm tiến trình phát video khi ẩn thanh điều khiển và tự thu hồi luồng DNS nhàn rỗi.

## v1.0.5 (2026-12-10)

- **Chế độ PiP chuẩn chỉ kích hoạt khi video ở chế độ toàn màn hình:** Tắt hoàn toàn tự động PiP trên trang web thường (`setAutoEnterEnabled(false)` và chặn `onUserLeaveHint` khi chưa mở toàn màn hình), loại bỏ triệt để hiện tượng thu nhỏ cả trang web ra màn hình chính. Khi video mở toàn màn hình hoặc trình phát `VeloCinemaPlayerActivity`, nhấn/vuốt ra màn hình chính sẽ tự động vào PiP 100% chỉ còn khung hình video sạch kèm 3 nút điều khiển phát/tua.
- **Sửa lỗi & nâng cấp DNS bảo mật DoH + Chặn quảng cáo:**
  - **DNS DoH:** Sửa lỗi bind socket trước `VpnService.protect(Socket)`, tăng MTU tunnel cục bộ lên `4096` (không rơi gói EDNS0/HTTPS lớn), bỏ fallback UDP port 53 chống nhà mạng đầu độc DNS, sửa chế độ Tự động tự dùng Cloudflare DoH trên mạng router nội bộ (`192.168.x.x`), hiển thị đúng trạng thái kích hoạt và bổ sung **AdGuard DNS** + **Quad9**.
  - **Chặn quảng cáo:** Sửa 4 lỗi phân tích bộ lọc (`||domain/path/*` không còn chặn nhầm toàn bộ tên miền như `rte.ie`/`cloudfront.net`; `$badfilter` không còn chặn nhầm CDN `cnstrc.com`/`fastly.net`; `@@...$ghide` chỉ tắt CSS ẩn chung thay vì mở khóa quảng cáo mạng; hỗ trợ đầy đủ `$redirect=`, `$denyallow=`, `$popup`/`$popunder`), trả phản hồi giả lập đúng MIME (`noopjs`, ảnh GIF trong suốt 1×1, CORS header) và bổ sung các mạng quảng cáo/popunder phổ biến tại Việt Nam.
- **Tối ưu mượt mà & tương thích 100% trang web:** Nạp bộ lọc bất đồng bộ giúp mở ứng dụng tức thì, tự tạm dừng tab nền tiết kiệm CPU/pin, làm sạch định danh User-Agent di động tiêu chuẩn (xóa `; wv` / `Version/4.0` để đăng nhập Google/Cloudflare không bị chặn), tự động fallback HTTP cho các trang `.gov.vn`/`.edu.vn`/LAN `192.168.1.1` chưa có HTTPS, hỗ trợ cookie đăng nhập SSO, cửa sổ OAuth `window.open`, video bản quyền DRM (`EME`) và `intent://` fallback URL.

## v1.0.4 (2026-12-10)

- **Sửa PiP chỉ còn video, không còn lộ cả trang web:** Cô lập DOM ưu tiên `adoptedStyleSheets` (không bị CSP `style-src` chặn) với fallback `<style>`, tự đặt inline-style toàn màn hình cho thẻ `<video>` (hoạt động cả trong Shadow DOM), duyệt chuỗi tổ tiên xuyên qua shadow root, và chọn đúng thẻ video đang phát khi `activeVid` đã bị gỡ khỏi DOM.
- **Sửa video bị dừng khi vào/ra PiP:** `document.hidden`/`visibilityState` luôn được giữ ở trạng thái `visible` trong suốt phiên PiP (không phụ thuộc công tắc "Nghe nền"), chặn `visibilitychange`/`pagehide`/`blur` khi `pipVid` đang hoạt động, và tự gọi `play()` lại khi trang web tạm dừng do chuyển sang nền.
- **Cài đặt toàn màn hình:** Thay bảng trượt cài đặt cũ bằng màn hình `VeloSettingsActivity` toàn màn hình gồm đầy đủ: công cụ tìm kiếm, giao diện, công tắc video/nền/máy tính, chặn quảng cáo, DNS bảo mật và thông tin phiên bản — hiển thị trọn vẹn trên mọi kích thước màn hình.

## v1.0.3 (2026-12-09)

- **Kiến trúc mới 100% Native Android Java:** Xây dựng lại hoàn toàn trên nền tảng Java thuần nguyên bản, loại bỏ toàn bộ mã di sản cũ và thành phần theo dõi Firebase/AppMeasurement; biên dịch trực tiếp qua `aapt2` + `d8 --min-api 24` khớp `minSdkVersion="24"` giúp ứng dụng siêu nhẹ và khởi động tức thì.
- **Thiết kế giao diện Material 3 hiện đại:** Thanh địa chỉ viên thuốc tối giản, nút ô vuông đếm tab `[1]`, menu thả xuống `⋮` có hàng 5 tác vụ nhanh, Trang Tab Mới tốc độ 0ms, lưới thẻ chuyển tab 2 cột kèm ảnh xem trước trực tiếp, và Tab Ẩn danh cô lập dữ liệu trên tiến trình `:incognito` riêng.
- **Chế độ PiP chỉ hiển thị đúng Video:** Kết hợp chế độ xem video toàn màn hình, `PictureInPictureParams.setSourceRectHint`, bộ cô lập DOM chuỗi tổ tiên `__veloEnterOsPip` và trình phát `VeloCinemaPlayerActivity` kèm nút điều khiển Phát/Tạm dừng/Tua 10s ngay trên cửa sổ PiP hệ thống.
- **Khắc phục triệt để lỗi vẽ Icon & Launcher Icon:** `SvgPathParser` hỗ trợ đầy đủ lệnh cung elip `A`/`a` chuẩn W3C SVG (bao gồm cờ viết liền) và `T`/`t`; `VeloIcons.chip()` vẽ đúng nền `chipColor`; đồng bộ bộ biểu tượng ứng dụng mới trên đủ 5 mật độ `mipmap-mdpi..xxxhdpi` + `ic_launcher_round` riêng biệt + Adaptive Icon `v26`.
- **Tăng cường bảo mật:** Gỡ bỏ hoàn toàn keystore công khai và mật khẩu cứng khỏi mã nguồn; khóa cầu nối `__veloBridge` bằng capability token 128-bit + kiểm tra origin trang chính + yêu cầu thao tác chạm thật `<= 2500ms`; bật `allowBackup="false"`; loại bỏ toàn bộ các khối bắt ngoại lệ rỗng.
