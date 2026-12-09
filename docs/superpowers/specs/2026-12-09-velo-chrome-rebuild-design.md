# Thiết kế Kiến trúc & Giao diện Velo Browser 2.0 (Chuẩn Chrome, Độc lập 100% khỏi Via)

- **Ngày:** 2026-12-09
- **Repo:** `/opt/openclaw/velo-browser` (`com.velo.browser`)
- **Phiên bản mục tiêu:** `1.0.3` (`versionCode: 10003`)

---

## 1. Mục đích & Lý do (Intent & Why)

Bản Velo 1.0.x hiện tại là bản vá đè (`apktool` + smali) lên APK gốc của Via Browser `7.5.0`:
- Vẫn lộ giao diện gốc của Via (thanh công cụ cũ, bảng menu lưới 2 hàng dưới đáy, màn hình cài đặt/lịch sử/dấu trang của Via, icon `cc.png`/`cd.png` của Via).
- Phần giao diện "paper & ink" được đắp thêm dùng nền kem `#F4F0E8`, chữ có chân `Noto Serif`, hiệu ứng hạt nhiễu và câu chữ kiểu văn hoa khiến tổng thể mang cảm giác "giao diện do AI vẽ", thiếu tự nhiên.
- `SvgPathParser` không hỗ trợ lệnh cung tròn `A/a` làm hỏng 17 icon giao diện; `VeloIcons.chip()` bỏ qua màu nền `chipColor`.
- Chế độ PiP (Hình trong hình) thu nhỏ cả `Activity` chứa `WebView` mà không cô lập khung hình video thực sự, dẫn tới PiP hiển thị cả trang web thay vì chỉ khung video.
- Tồn tại các lỗ hổng bảo mật & đóng gói: lộ `keystore/velo.jks` + mật khẩu cứng `viamod***`, cầu nối JS `__viaCocCoc` mở tự do cho mọi trang/iframe không kiểm tra nguồn và thao tác người dùng, lệch `VERSION` với `apktool.yml`, lệch `minSdkVersion 19` với `d8 --min-api 24`, Manifest còn Firebase/AppMeasurement/`AD_ID`/`QUERY_ALL_PACKAGES`/`REQUEST_INSTALL_PACKAGES`/`usesCleartextTraffic=true`/`allowBackup=true`, 38 khối `catch (Throwable ignored)` nuốt lỗi, và bộ test/CI chưa kiểm chứng thực tế UI, video, PiP.

**Quyết định từ người dùng:**
1. Phong cách giao diện: **Giống Google Chrome trên Android** — thực dụng, quen tay, dễ nhận biết ngay lập tức, hoàn toàn không liên quan tới Via cũ và không màu mè kiểu AI.
2. Hiệu năng & Kiến trúc: **Nhanh, nhẹ như Via** (người dùng giao quyền quyết định kiến trúc kỹ thuật miễn đạt tốc độ và độ nhẹ tương đương/tốt hơn Via).
3. Chất lượng tính năng: Mọi chức năng trình duyệt hoạt động chuẩn xác; **chế độ PiP bắt buộc chỉ hiển thị đúng video, tuyệt đối không PiP cả trang web**.

---

## 2. Mục tiêu, Phi mục tiêu & Điều tối kỵ (Goals, Non-Goals, Anti-Goals)

### Mục tiêu (Goals)
1. **Xóa sổ 100% mã nguồn/tài nguyên Via (`apktool-tree`) — Chuyển sang Native Android Java thuần (`aapt2` + `javac` + `d8`):** *(Quyết định kỹ thuật của builder)*
   - Biên dịch trực tiếp từ mã nguồn Java và tài nguyên chuẩn Android `res/`, loại bỏ hoàn toàn `apktool-tree`, smali `mark.via.*`, Kotlin/Dagger/Firebase/Play-Services thừa.
   - Dung lượng APK giảm từ ~4.8 MB xuống **~0.7 – 1.5 MB**, khởi động lạnh tức thì trên nhân Chromium `android.webkit.WebView` của hệ thống.
2. **Giao diện chuẩn Chrome Android (Light & Dark Material 3 trung tính):**
   - Thanh địa chỉ viên thuốc trên cùng chuẩn Chrome, nút Trang chủ, nút cộng mở tab nhanh / ô vuông bo góc đếm số tab `[1]`, nút `⋮` mở menu thả xuống góc trên phải (hàng 5 nút tác vụ nhanh trên cùng + danh sách dọc có icon dễ nhận biết).
   - Trang Tab mới (New Tab Page) dựng bằng Native View (0ms trễ): logo chữ `Velo` gọn, thanh tìm kiếm viên thuốc + nút giọng nói, lưới 2×4 lối tắt hình tròn có thể thêm/sửa/xóa, dòng trạng thái bảo vệ nhỏ gọn.
   - Trình chuyển tab dạng lưới thẻ 2 cột toàn màn hình (Chrome Tab Switcher) có ảnh xem trước trực tiếp (live thumbnail), chuyển đổi Tab Thường / Tab Ẩn danh, nút đóng từng tab và đóng tất cả.
3. **PiP chuẩn 100% chỉ hiển thị khung video:**
   - Hỗ trợ cả 2 loại nguồn video: luồng trực tiếp (MP4/HLS/WebM qua `VeloCinemaPlayerActivity`) và luồng MSE/Blob trong trang (YouTube, TikTok, Facebook) với cơ chế cô lập khung video tuyệt đối + `PictureInPictureParams.setSourceRectHint` + nút điều khiển `RemoteAction` (Phát/Tạm dừng, Lùi 10s, Tới 10s) ngay trên cửa sổ PiP hệ thống.
4. **Đầy đủ tính năng cốt lõi của trình duyệt hiện đại:**
   - Quản lý đa tab (lưu/khôi phục phiên tab thường) & **Tab Ẩn danh cô lập cookie/bộ nhớ thật sự** *(Quyết định kỹ thuật của builder: chạy `VeloIncognitoActivity` kế thừa trực tiếp `VeloBrowserActivity` trên tiến trình riêng `android:process=":incognito"` với `WebView.setDataDirectorySuffix("velo_incognito")` trên Android 9+ và tắt lưu cookie/DOM storage trên Android 7–8.1; chỉ chiếm RAM khi mở tab ẩn danh, khi đóng sẽ xóa sạch toàn bộ thư mục dữ liệu ẩn danh mà không đụng tới tài khoản đã đăng nhập ở tab thường)*.
   - Gợi ý tìm kiếm trực tiếp trên thanh địa chỉ, tự nâng cấp HTTPS, dán & truy cập nhanh.
   - Dấu trang (Bookmarks), Lịch sử (History + Xóa dữ liệu duyệt web), Tệp đã tải xuống (Downloads qua `DownloadManager` + hỗ trợ `blob:`/`data:`), Tìm trong trang (Find in page), Chế độ trang máy tính (Desktop site), Mở liên kết ngoài/Menu nhấn giữ ảnh & link, Tải tệp lên (`<input type="file">`).
   - Kế thừa và làm sạch giao diện cho 3 công cụ đặc trưng đã có: **Khiên chặn quảng cáo Brave Shields** (`5.535+` rules + scriptlets), **DNS bảo mật DoH** (`VpnService` cục bộ theo ứng dụng), và **Trợ lý Video** (thanh nổi trên video, Mini Player kéo thả trong app, Cinema Player xoay ngang vuốt sáng/âm lượng/tua, tải video).
5. **Khắc phục triệt để 100% các lỗi trong báo cáo kiểm định:**
   - `SvgPathParser` hỗ trợ đầy đủ `A/a` (cung elip chuẩn W3C SVG chuyển sang đường cong Bézier bậc 3) và `T/t`; `VeloIcons.chip()` vẽ đúng nền bo góc với `chipColor`.
   - Bộ icon launcher mới đồng nhất ở đủ 5 mật độ `mipmap-mdpi..xxxhdpi` (`ic_launcher.png` và `ic_launcher_round.png` riêng biệt) + Adaptive Icon `mipmap-anydpi-v26`.
   - Xóa `keystore/velo.jks` và mật khẩu cứng `viamod***`; dùng biến môi trường / GitHub Secrets + dọn sạch lịch sử git; tạo keystore sản xuất mới lưu ngoài repo để người dùng nạp vào GitHub Secrets.
   - Cầu nối JS đổi sang `__veloBridge` dùng capability token ngẫu nhiên theo phiên trang chính + kiểm tra khớp origin trang chính + bắt buộc có thao tác chạm thực tế của người dùng (`<= 2500ms`) cho các lệnh nhạy cảm.
   - Đồng bộ `VERSION` (`1.0.3`) trực tiếp vào `AndroidManifest` khi build; khớp `minSdkVersion="24"` với `d8 --min-api 24`.
   - Manifest sạch 100% (không Firebase/AppMeasurement, không `AD_ID`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`; `allowBackup="false"`, `usesCleartextTraffic="false"` kèm `network_security_config.xml` nghiêm ngặt).
   - Xóa toàn bộ `catch (Throwable ignored)`, thay bằng bắt ngoại lệ cụ thể và ghi log qua `VeloLog`.
   - Mở rộng unit tests + cổng kiểm định APK thực chất + bài test E2E tự động trên máy ảo Android (`adb`) kiểm tra trực quan giao diện và ảnh chụp PiP chỉ chứa video.

### Phi mục tiêu (Non-Goals)
- Không đồng bộ tài khoản đám mây (Google Sync).
- Không hỗ trợ cài tiện ích mở rộng Chrome Web Store (`.crx`); chặn quảng cáo và trợ lý video đã tích hợp sẵn ở tầng nhân.

### Điều tối kỵ (Anti-Goals — Làm đúng kỹ thuật nhưng vẫn tính là thất bại nếu vi phạm)
- Còn sót bất kỳ màn hình, hộp thoại, menu lưới đáy, icon hoặc tên gói `mark.via` nào của Via.
- Giao diện có mùi "AI thiết kế": màu giấy kem ngả vàng, font chữ có chân (serif), họa tiết nhiễu hạt, gradient màu mè lòe loẹt, câu chào triết lý sáo rỗng, hoặc dùng emoji thay cho icon vector chuẩn.
- Khi bấm PiP hoặc thoát ra màn hình chính lúc xem video mà cửa sổ PiP vẫn hiện thanh địa chỉ, tiêu đề web, bình luận hay nền trang web xung quanh video.

---

## 3. Thiết kế Giao diện Chuẩn Chrome (UI Specification)

### 3.1. Bảng màu & Chữ (Chrome Material 3 Neutral)
- **Chế độ Sáng (Light):**
  - Nền thanh công cụ & trang: `#FFFFFF`
  - Viên thuốc thanh địa chỉ (Omnibox): `#F1F3F4`
  - Bề mặt thẻ / menu nổi / trang phụ: `#F8F9FA` (viền mảnh `#E0E2E7`)
  - Chữ chính / Icon chính: `#1F1F1F` · Chữ phụ / Icon phụ: `#5F6368`
  - Màu nhấn (Chrome Blue): `#0B57D0` · Nền nhấn nhạt: `#D3E3FD`
- **Chế độ Tối (Dark) & Chế độ Ẩn danh (Incognito):**
  - Nền thanh công cụ & trang: `#1F1F1F` (Ẩn danh: `#202124` với thanh công cụ `#35363A`)
  - Viên thuốc thanh địa chỉ: `#303134` (Ẩn danh: `#202124`)
  - Bề mặt menu nổi / thẻ: `#292A2D` (viền mảnh `#3C4043`)
  - Chữ chính / Icon chính: `#E3E3E3` · Chữ phụ / Icon phụ: `#9AA0A6`
  - Màu nhấn: `#A8C7FA` · Nền nhấn nhạt: `#0842A0`
- **Kiểu chữ:** Duy nhất họ `Roboto` / `sans-serif` và `sans-serif-medium` hệ thống Android.

### 3.2. Thanh công cụ trên cùng (Chrome Top Toolbar — cao 56dp, bảo vệ `WindowInsets` Android 15/16)
Từ trái sang phải:
1. **Nút Trang chủ (`44×48dp`):** Icon ngôi nhà nét gọn, đưa tab hiện tại về Trang Tab Mới.
2. **Thanh địa chỉ viên thuốc Omnibox (`cao 40dp`, bo tròn `20dp`, co giãn `weight=1`):**
   - **Trái (`36×36dp`):** Icon kính lúp khi ở Trang Tab Mới; icon ổ khóa (`https://`) hoặc dấu chấm than (`http://` bị chặn / trang nội bộ) khi đang duyệt web -> bấm vào mở **Bảng Thông tin Trang (Chrome Site Info Bottom Sheet)** hiển thị URL đầy đủ, trạng thái chứng chỉ HTTPS, công tắc bật/tắt Khiên chặn quảng cáo riêng cho tên miền này + số quảng cáo đã chặn, và nút xóa cookie trang.
   - **Giữa:** Hiển thị tên miền gọn (ví dụ `vnexpress.net`) hoặc gợi ý `"Tìm kiếm hoặc nhập địa chỉ web"`. Bấm vào mở **Lớp nhập địa chỉ & Gợi ý tìm kiếm toàn màn hình** (tự bật bàn phím, hiện URL đầy đủ đã bôi đen, nút `×` xóa nhanh, nút Mic giọng nói, dòng `"Dán và truy cập"` nếu clipboard có link/chữ, kèm danh sách gợi ý trực tiếp từ Google Suggest + lịch sử + dấu trang).
   - **Phải (chỉ hiện khi phát hiện `<video>` hoặc luồng media trên trang):** Nút **Video** có nền chip dịu (`VeloIcons.chip()`), bấm vào mở bảng chọn hành động Video (Cinema Player, Mini Player, Ghim PiP, Nghe tắt màn hình, Tải video).
3. **Nút Số lượng Tab chuẩn Chrome (`44×48dp`):** Khung vuông bo góc `6dp` nét `1.8dp` chứa con số tab đang mở ở chính giữa (`1`, `2`... hoặc `99+`).
   - Bấm chạm: Mở **Lưới chuyển tab Chrome**.
   - Nhấn giữ: Hiện menu nhanh `Tab mới`, `Tab ẩn danh mới`, `Đóng tab hiện tại`.
4. **Nút Menu `⋮` (`40×48dp`):** 3 chấm dọc chuẩn Chrome, mở **Menu thả xuống góc trên bên phải**.
5. **Thanh tiến trình tải trang (`2dp`):** Nằm sát mép dưới thanh công cụ, màu `#0B57D0` / `#A8C7FA`, tự ẩn khi tải xong.

### 3.3. Menu thả xuống góc trên phải (Chrome Overflow Menu)
Thẻ nổi bo góc `16dp` đổ bóng nhẹ neo ở góc trên phải:
- **Hàng tác vụ nhanh trên cùng (5 nút icon ngang có `contentDescription` rõ ràng):**
  1. `Tiến tới` (mờ đi khi `canGoForward() == false`)
  2. `Đánh dấu trang` (ngôi sao rỗng / ngôi sao đặc màu xanh khi trang đã lưu)
  3. `Tải trang / Tệp tải xuống`
  4. `Thông tin trang & Khiên bảo vệ`
  5. `Tải lại` (hoặc `Dừng` `×` khi trang đang tải)
- **Danh sách mục menu dọc (icon trái `20dp` + nhãn tiếng Việt rõ ràng):**
  - `Tab mới`
  - `Tab ẩn danh mới`
  - `Lịch sử`
  - `Tệp đã tải xuống`
  - `Dấu trang`
  - `Tìm trong trang`
  - `Trang web cho máy tính` (kèm ô checkbox bên phải giống hệt Chrome)
  - `Chặn quảng cáo` (kèm nhãn phụ số lượng đã chặn bên phải)
  - `DNS bảo mật` (kèm tên nhà cung cấp hiện tại)
  - `Cài đặt`

### 3.4. Trang Tab Mới (Chrome New Tab Page — Native View)
- Dựng bằng Android Native Views (không ghi/đọc file HTML tạm, tốc độ mở tab mới 0ms).
- Cụm trung tâm thoáng, cân đối:
  - Dòng chữ thương hiệu `Velo` (sans-serif medium `28sp`, sạch, tối giản; khi ở chế độ Ẩn danh đổi thành biểu tượng Ẩn danh + dòng báo `"Bạn đã chuyển sang chế độ ẩn danh"`).
  - Ô tìm kiếm viên thuốc lớn (`cao 52dp`, bo tròn `26dp`, nền `#F1F3F4` / `#303134`) gồm icon Tìm kiếm, dòng chữ `"Tìm kiếm hoặc nhập địa chỉ web"`, và nút Mic tìm bằng giọng nói.
  - Lưới lối tắt **4 cột × 2 hàng** (Google, YouTube, VnExpress, Dân Trí, Tinh Tế, Wikipedia, GitHub, `+ Thêm`): mỗi ô gồm vòng tròn `48dp` chứa chữ cái/biểu tượng rõ nét + tên trang `12sp` bên dưới. Nhấn giữ ô bất kỳ để Sửa hoặc Xóa lối tắt.
  - Thanh chip nhỏ dưới đáy hiển thị gọn số quảng cáo/trình theo dõi đã chặn và trạng thái DNS bảo mật (bấm vào mở màn hình tương ứng).

### 3.5. Lưới chuyển tab (Chrome Card-Grid Tab Switcher)
- Thanh đầu trang: Nút `+ Tab mới` bên trái · Cụm chuyển đổi `[ Tab thường (N) | Ẩn danh (M) ]` ở giữa · Nút `Đóng tất cả` / `Hoàn tất` bên phải.
- Lưới 2 cột thẻ bo góc `14dp`:
  - Thanh tiêu đề thẻ: biểu tượng trang + tiêu đề trang cắt gọn 1 dòng + nút `×` đóng tab.
  - Thân thẻ: ảnh chụp màn hình thu nhỏ (`Bitmap` thumbnail tỷ lệ 4:5) của `WebView` tab đó, giúp nhận diện trang tức thì. Tab đang chọn có viền xanh `2dp`.

---

## 4. Kiến trúc Chế độ PiP Đúng Chuẩn Video (True Video-Only PiP)

Để đảm bảo **cửa sổ PiP chỉ chứa duy nhất hình ảnh video** trong mọi tình huống (cả khi bấm nút PiP chủ động lẫn khi vuốt/bấm nút Home thoát ra ngoài lúc video đang phát):

### 4.1. Luồng 1: Trình phát Video chuyên dụng (`VeloCinemaPlayerActivity`) & Luồng trực tiếp (MP4/M3U8/WebM)
- `VeloCinemaPlayerActivity` chỉ chứa bề mặt `VideoView` trên nền đen `#000000` kèm lớp điều khiển nổi.
- Khi vào PiP: ẩn ngay `topBar`, `bottomBar`, `centerHudBox`, `unlockChip`; đặt `PictureInPictureParams` với đúng tỷ lệ khung hình thực `knownVideoW : knownVideoH` (kẹp trong giới hạn Android `1:2.39` .. `2.39:1`) và gắn 3 `RemoteAction` (Lùi 10s, Phát/Tạm dừng, Tới 10s).

### 4.2. Luồng 2: Video MSE / Blob nhúng trong trang (YouTube, TikTok, Facebook...)
1. **Nếu trang đang phát toàn màn hình qua `WebChromeClient.onShowCustomView(View customView, CustomViewCallback)`:**
   - Trình duyệt gắn `customView` của Chromium vào một `FrameLayout` nền đen toàn màn hình riêng biệt (`fullscreenVideoContainer`) và ẩn hoàn toàn thanh công cụ + vùng `WebView` bên dưới. Khi vào PiP, cửa sổ PiP chỉ chụp đúng `fullscreenVideoContainer` (100% khung video thuần túy).
2. **Nếu video đang phát nội tuyến (inline) trong trang web:**
   - **Đồng bộ tọa độ thực liên tục (`onVideoRectUpdate`):** Script trong trang theo dõi `ResizeObserver` / `scroll` / `play` của thẻ `<video>` đang phát và gửi tọa độ khung hình video (`left, top, width, height` theo CSS px) về Native. Native quy đổi sang tọa độ màn hình thật (cộng vị trí `WebView` trên màn hình) và cập nhật sẵn `PictureInPictureParams.Builder.setSourceRectHint(videoScreenRect)` + `setAspectRatio(videoRatio)` + `setAutoEnterEnabled(playing)` (trên Android 12+). Nhờ có `sourceRectHint` chuẩn, ngay khoảnh khắc người dùng vuốt Home, hệ điều hành Android cắt thẳng vào khung chữ nhật của video thay vì thu nhỏ cả trang web.
   - **Cô lập DOM chuỗi tổ tiên (`__veloEnterOsPip`):**
     - Phía Native ẩn tức thì thanh công cụ trên, thanh tìm kiếm, thanh tiến trình và đặt màu nền cửa sổ `#000000`.
     - Phía JS không tháo `<video>` khỏi cây DOM (tránh làm hỏng trình điều khiển MSE của YouTube/React), mà đi ngược từ thẻ `<video>` lên tới `<html>`, đánh dấu chuỗi tổ tiên bằng thuộc tính `data-velo-pip-chain="1"`, đồng thời chèn thẻ `<style id="__velo_pip_isolation">` có độ ưu tiên tuyệt đối (`!important`):
       - Ẩn toàn bộ các phần tử anh em không nằm trên chuỗi tổ tiên (`:not([data-velo-pip-chain]):not([data-velo-pip-target]) { visibility: hidden !important; opacity: 0 !important; pointer-events: none !important; }`), triệt tiêu hoàn toàn header cố định, thanh điều hướng web, bình luận, quảng cáo, nút nổi của trang.
       - Xóa bỏ mọi `transform`, `contain`, `filter`, `perspective`, `clip-path`, `overflow`, `margin`, `padding` trên các thẻ tổ tiên (`[data-velo-pip-chain]`) để mở khóa hệ tọa độ `position: fixed` của thẻ `<video>`.
       - Ghim thẻ `<video data-velo-pip-target="1">` chiếm trọn `position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important; object-fit: contain !important; background: #000 !important; visibility: visible !important; opacity: 1 !important; z-index: 2147483647 !important;`.
     - Khi bấm nút "Ghim PiP" chủ động: Native đợi callback xác nhận từ `evaluateJavascript` + 1 nhịp vẽ khung hình (`postOnAnimation`) rồi mới gọi `enterPictureInPictureMode()`, đảm bảo 0% khả năng lọt giao diện web vào khung PiP.
     - Khi thoát khỏi PiP (`onPictureInPictureModeChanged(false)`): Gỡ bỏ `#__velo_pip_isolation` và thuộc tính `data-velo-pip-*`, hiện lại thanh công cụ Chrome và trả trang web về đúng vị trí cuộn cũ.
   - **Điều khiển trực tiếp trên cửa sổ PiP hệ thống:** Đăng ký `BroadcastReceiver` nội bộ (`RECEIVER_NOT_EXPORTED`) cho 3 nút `RemoteAction` (Lùi 10s, Phát/Tạm dừng, Tới 10s) điều khiển trực tiếp thẻ `<video>` đang phát trong `WebView`.

---

## 5. Khắc phục Bảo mật, Icon, Đóng gói & Kiểm thử

### 5.1. Bộ vẽ Icon Vector & Launcher Icons
- **`SvgPathParser.java`:** Bổ sung đầy đủ lệnh cung elip `A`/`a` (`rx ry xAxisRotation largeArcFlag sweepFlag x y` — chú ý đọc đúng hai cờ boolean `0`/`1` ngay cả khi viết liền không dấu cách như `a1.2 1.2 0 01-1.2 1.2`) chuyển đổi chính xác sang chuỗi đường cong Bézier bậc 3 (`Cmd('C', ...)`), cùng lệnh `T`/`t`.
- **`VeloIcons.chip()`:** Sửa lại để trả về mảng 2 `Drawable` `[backgroundChipDrawable, strokeGlyphDrawable]` sử dụng đúng tham số `chipColor` bo góc mềm, đồng thời thêm hàm `chipLayer(...)` trả về `LayerDrawable` hoàn chỉnh để gắn trực tiếp vào `ImageView`.
- **Launcher Icon:** Thiết kế biểu tượng Velo mới sắc nét (chữ **V** hình học hiện đại trắng/xanh sáng trên nền xanh đậm chuẩn Chrome-grade `#0B57D0`), xuất đầy đủ:
  - `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` (biểu tượng vuông bo góc chuẩn)
  - `res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher_round.png` (biểu tượng hình tròn riêng biệt cho `android:roundIcon="@mipmap/ic_launcher_round"`)
  - `res/mipmap-anydpi-v26/ic_launcher.xml` & `ic_launcher_round.xml` (Adaptive Icon chuẩn Android 8–16).

### 5.2. Bảo mật Cầu nối JS (`__veloBridge`)
- Đổi tên từ `__viaCocCoc` sang `__veloBridge`.
- Mỗi phiên `WebView` sinh một `bridgeToken` ngẫu nhiên 128-bit bằng `SecureRandom`. Token này chỉ được đóng gói bên trong closure của script tiêm vào **main frame**, không gắn lên `window`, khiến script của trang web hoặc iframe quảng cáo không thể đọc được token.
- Mọi lời gọi từ JS lên `@JavascriptInterface` phải truyền `token`:
  - Các hàm thông báo thụ động (`onVideoDetected`, `onMediaState`, `onVideoRect`): bắt buộc đúng `token` và `pageUrl` cùng host với `webView.getUrl()` trên luồng UI.
  - Các hàm tác động hệ thống (`openCinema`, `setOrientation`, `onAction("download" | "pip" | "bgplay")`): ngoài kiểm tra `token` + khớp origin trang chính, **bắt buộc kiểm tra dấu thời gian chạm màn hình thật trên `WebView`** (`SystemClock.uptimeMillis() - lastUserTouchUptimeMs <= 2500L`), chặn đứng 100% hành vi tự động gọi tải file/xoay màn hình/mở player từ quảng cáo ngầm.

### 5.3. Bảo mật Keystore, Dọn lịch sử Git & CI/CD
- Xóa thư mục `keystore/` khỏi mã nguồn và thêm `keystore/`, `*.jks`, `*.keystore` vào `.gitignore`.
- Xóa mật khẩu cứng `viamod***` khỏi `build_velo_apk.py`. Script build hỗ trợ:
  1. Đọc keystore phát hành từ `VELO_KEYSTORE_BASE64` (hoặc `VELO_KEYSTORE_FILE`) + `VELO_KEYSTORE_PASSWORD` + `VELO_KEY_ALIAS` + `VELO_KEY_PASSWORD` (dùng trên GitHub Actions từ GitHub Secrets hoặc từ `/root/.config/velo/` trên máy chủ phát triển).
  2. Khi build kiểm thử cục bộ / Pull Request chưa có biến môi trường phát hành: tự sinh keystore debug tạm thời trong `build/debug-ephemeral.jks` với mật khẩu ngẫu nhiên mỗi lần chạy và in cảnh báo rõ `SIGNED_MODE=ephemeral-debug`.
- Sinh mới 1 keystore phát hành chuẩn RSA-4096 tại `/root/.config/velo/velo-release.jks` (ngoài repo, quyền `600`) kèm hướng dẫn base64 để chủ repo dán vào GitHub Secrets.
- Dọn sạch lịch sử commit chứa `keystore/velo.jks` bằng `git filter-repo` / viết lại nhánh sạch không còn blob `velo.jks` hay `viamod***`.
- **GitHub Actions (`.github/workflows/android.yml`):**
  - Đồng bộ `VERSION` vào APK.
  - *(Quyết định kỹ thuật của builder)* Luôn chạy toàn bộ Unit Tests, `verify_velo_apk.py` và tải lên CI Artifact ở mọi lần push; riêng bước **Publish GitHub Release công khai** chỉ chạy khi kho đã được cấu hình `VELO_KEYSTORE_BASE64` trong GitHub Secrets (tuyệt đối không phát hành Release công khai bằng khóa tạm `debug-ephemeral.jks` để tránh lỗi xung đột chữ ký `INSTALL_FAILED_UPDATE_INCOMPATIBLE` khi người dùng cài đè bản cập nhật). Khi đã có Secret, nếu tag `v<VERSION>` đã tồn tại thì cập nhật tệp APK của Release hoặc gắn hậu tố build tự động.

### 5.4. Manifest, SDK & Xử lý Ngoại lệ
- `minSdkVersion="24"`, `targetSdkVersion="35"`/`36`, khớp tuyệt đối với `d8 --min-api 24`.
- `AndroidManifest.xml` mới viết sạch từ đầu:
  - Chỉ giữ các quyền thực sự cần thiết: `INTERNET`, `ACCESS_NETWORK_STATE`, `RECORD_AUDIO` (tìm kiếm giọng nói khi người dùng bấm Mic), `FOREGROUND_SERVICE` / `WAKE_LOCK` nếu cần tải nền.
  - Không có `AD_ID`, `QUERY_ALL_PACKAGES`, `REQUEST_INSTALL_PACKAGES`, `WRITE_EXTERNAL_STORAGE` rộng không giới hạn (dùng `DownloadManager` hệ thống không cần quyền lưu trữ nhạy cảm trên Android 10+), không có bất kỳ service/receiver nào của Firebase, Google Play Measurement hay Via.
  - `android:allowBackup="false"`, `android:usesCleartextTraffic="false"`, `android:networkSecurityConfig="@xml/network_security_config"` (chặn cleartext trên internet công cộng, chỉ cho phép `127.0.0.1`/`localhost` phục vụ kiểm thử nội bộ; thanh địa chỉ tự động nâng cấp tên miền gõ tay lên `https://` và hiển thị trang thông báo rõ ràng nếu một liên kết cũ chỉ hỗ trợ `http://`).
- Thay thế toàn bộ 38 chỗ `catch (Throwable ignored)` bằng bắt ngoại lệ cụ thể và ghi log có kiểm soát qua `VeloLog` (chặn cổng kiểm định nếu còn bất kỳ `catch (... ignored)` hay khối `catch` rỗng nào trong mã nguồn).

### 5.5. Kiểm thử & Cổng Kiểm định Thực chất
1. **Unit Tests (JUnit-free pure Java assertions chạy tức thì trong bước build):**
   - `SvgPathParserTest`: Kiểm thử lệnh `A/a` (gồm cả định dạng cờ viết liền `01` / `10`), `T/t`, và dựng thử toàn bộ **100% hằng số icon** trong `VeloIcons` & `VeloVideoGlyphs` — xác nhận số điểm neo hợp lệ, không NaN/Infinity, không rơi tham số.
   - `JsBridgeSecurityTest`: Kiểm thử từ chối khi sai token, từ chối khi khác origin (iframe quảng cáo), từ chối khi quá hạn `2500ms` kể từ lần chạm tay cuối, và cho phép khi đủ điều kiện.
   - `PipIsolationTest`: Kiểm thử phép tính quy đổi `sourceRectHint`, kẹp tỷ lệ khung hình PiP `1:2.39..2.39:1`, và xác minh script cô lập DOM `__veloEnterOsPip`.
   - `UrlAndTabModelTest`: Kiểm thử phân loại từ khóa tìm kiếm vs URL, nâng cấp HTTPS, cô lập Tab Ẩn danh, lưu/khôi phục danh sách tab thường.
   - Giữ và cập nhật 5 bộ test lõi hiện có (`BraveShieldsMatcherTest`, `DnsPacketCodecTest`, `SecureDnsProviderTest`, `ViaVideoSnifferTest`, `CocCocVideoPlayerTest`).
2. **Cổng kiểm định APK (`verify_velo_apk.py`):**
   - Kiểm tra chữ ký APK v2/v3, `package='com.velo.browser'`, `versionName == VERSION`, `minSdkVersion == '24'`, `allowBackup == false`, `usesCleartextTraffic == false`, không có quyền cấm/Firebase/Via, đủ icon 5 mật độ + `roundIcon`, 0 khối `catch` rỗng/ignored, 0 emoji AI trong code.
3. **Kiểm thử E2E trực tiếp trên máy ảo Android (`scripts/verify_emulator_e2e.py` chạy trên `emulator-5556`):**
   - Cài APK vừa build lên máy ảo, mở trình duyệt, xác nhận Trang Tab Mới giao diện Chrome, mở nhiều tab & chuyển sang lưới Tab Switcher, mở menu `⋮`, mở trang kiểm thử cục bộ (`http://127.0.0.1:<port>/pip_test.html`) có khung `<video>` màu xanh lá thuần khiết nằm giữa các dải banner đỏ rực của trang web, kích hoạt PiP và chụp ảnh màn hình cửa sổ PiP để đo pixel xác nhận **khung PiP chỉ có video, 0% dải banner đỏ của trang web hay thanh công cụ trình duyệt**.

---

## 6. Phần để Builder chủ động quyết định (Left to the Builder)
- Cấu trúc gói nội bộ bên dưới `com.velo.browser.*` (có thể giữ cầu nối tương thích gói cho các module lõi `BraveShieldsMatcher`, `DoHClient`, `DnsPacketCodec` hoặc chuyển sang `com.velo.browser.*` đồng bộ miễn sạch dấu vết `mark.via`).
- Chi tiết kích thước đệm (`dp`/`sp`) tinh chỉnh cho cân đối thị giác trên màn hình điện thoại từ 360dp đến 430dp.
- Cơ chế lưu trữ cục bộ cho Dấu trang, Lịch sử và Phiên Tab (SQLite hoặc JSON nguyên tử trong `Context.getFilesDir()`).
