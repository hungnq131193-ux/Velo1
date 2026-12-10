# Changelog

## v1.0.5 (2026-12-10)

- **Chế độ PiP chuẩn chỉ kích hoạt khi video ở chế độ toàn màn hình:** Tắt hoàn toàn tự động PiP trên trang web thường (`setAutoEnterEnabled(false)` và chặn `onUserLeaveHint` khi chưa mở toàn màn hình), loại bỏ triệt để hiện tượng thu nhỏ cả trang web ra màn hình chính. Khi video mở toàn màn hình (`WebChromeClient.onShowCustomView` hoặc trình phát `VeloCinemaPlayerActivity`), nhấn/vuốt ra màn hình chính sẽ tự động vào PiP 100% chỉ còn khung hình video sạch kèm 3 nút điều khiển phát/tua.
- **Sửa lỗi & nâng cấp DNS bảo mật DoH + Chặn quảng cáo (5.874 quy tắc):**
  - **DNS DoH:** Sửa lỗi bind socket trước `VpnService.protect(Socket)`, tăng MTU tunnel cục bộ lên `4096` (không rơi gói EDNS0/HTTPS lớn), bỏ fallback UDP port 53 chống nhà mạng đầu độc DNS, sửa chế độ Tự động tự dùng Cloudflare DoH trên mạng router nội bộ (`192.168.x.x`), hiển thị đúng trạng thái kích hoạt và bổ sung **AdGuard DNS** + **Quad9**.
  - **Chặn quảng cáo:** Sửa 4 lỗi phân tích bộ lọc trong `BraveShieldsMatcher` (`||domain/path/*` không còn chặn nhầm toàn bộ domain như `rte.ie`/`cloudfront.net`; `$badfilter` không còn chặn nhầm CDN `cnstrc.com`/`fastly.net`; `@@...$ghide` chỉ tắt CSS ẩn chung thay vì mở khóa quảng cáo mạng trên 417 trang; hỗ trợ đầy đủ `$redirect=`, `$denyallow=`, `$popup`/`$popunder`), trả phản hồi giả lập đúng MIME (`noopjs`, ảnh GIF trong suốt 1×1, CORS header) và bổ sung các mạng quảng cáo/popunder phổ biến tại Việt Nam.
- **Tối ưu mượt mà & tương thích 100% trang web:** Nạp bộ lọc bất đồng bộ giúp mở app tức thì, tự tạm dừng WebView tab nền tiết kiệm CPU/pin, làm sạch User-Agent chuẩn Chrome Mobile (xóa `; wv` / `Version/4.0` để đăng nhập Google/Cloudflare không bị chặn), tự động fallback HTTP cho các trang `.gov.vn`/`.edu.vn`/LAN `192.168.1.1` chưa có HTTPS, hỗ trợ cookie đăng nhập SSO, cửa sổ OAuth `window.open`, video bản quyền DRM (`EME`) và `intent://` fallback URL.

## v1.0.4 (2026-12-10)

- **Sửa PiP chỉ còn video, không còn lộ cả trang web:** Cô lập DOM giờ ưu tiên `adoptedStyleSheets` (không bị CSP `style-src` chặn) với fallback `<style>`, tự đặt inline-style toàn màn hình cho thẻ `<video>` (hoạt động cả trong Shadow DOM), duyệt chuỗi tổ tiên xuyên qua shadow root, và chọn đúng thẻ video đang phát khi `activeVid` đã bị gỡ khỏi DOM.
- **Sửa video bị dừng khi vào/ra PiP:** `document.hidden`/`visibilityState` luôn được spoof về `visible` trong suốt phiên PiP (không phụ thuộc công tắc "Nghe nền"), chặn `visibilitychange`/`pagehide`/`blur` khi `pipVid` đang hoạt động, và tự gọi `play()` lại khi site đã lỡ pause do chuyển trang nền.
- **Cài đặt toàn màn hình:** Thay bottom sheet cài đặt bằng `VeloSettingsActivity` fullscreen (app bar + scroll) gồm đầy đủ: công cụ tìm kiếm, giao diện, 3 công tắc video/nền/desktop, Shields, DNS bảo mật và phiên bản — không còn bị cắt khi màn hình nhỏ.

## v1.0.3 (2026-12-09)

- **Kiến trúc mới 100% Native Android Java:** Xóa hoàn toàn mã nguồn/smali `apktool-tree` của Via cũ và toàn bộ thành phần Firebase/AppMeasurement; biên dịch trực tiếp qua `aapt2` + `d8 --min-api 24` khớp `minSdkVersion="24"` (APK siêu nhẹ < 0.5 MB, mở tức thì).
- **Thiết kế giao diện mới chuẩn Chrome Android:** Thanh địa chỉ viên thuốc trên cùng, nút ô vuông đếm tab `[1]`, menu thả xuống `⋮` góc trên phải có hàng 5 tác vụ nhanh, Trang Tab Mới native 0ms, lưới thẻ chuyển tab 2 cột kèm ảnh xem trước trực tiếp, và Tab Ẩn danh cô lập dữ liệu trên tiến trình `:incognito` riêng.
- **Chế độ PiP chỉ hiển thị đúng Video:** Kết hợp `WebChromeClient.onShowCustomView`, `PictureInPictureParams.setSourceRectHint`, bộ cô lập DOM chuỗi tổ tiên `__veloEnterOsPip` và trình phát `VeloCinemaPlayerActivity` kèm nút điều khiển Phát/Tạm dừng/Tua 10s ngay trên cửa sổ PiP hệ thống.
- **Khắc phục triệt để lỗi vẽ Icon & Launcher Icon:** `SvgPathParser` hỗ trợ đầy đủ lệnh cung elip `A`/`a` chuẩn W3C SVG (bao gồm cờ viết liền) và `T`/`t`; `VeloIcons.chip()` vẽ đúng nền `chipColor`; đồng bộ bộ icon launcher mới trên đủ 5 mật độ `mipmap-mdpi..xxxhdpi` + `ic_launcher_round` riêng biệt + Adaptive Icon `v26`.
- **Tăng cường bảo mật:** Gỡ bỏ hoàn toàn keystore công khai `velo.jks` và mật khẩu cứng khỏi mã nguồn & lịch sử git; khóa cầu nối `__veloBridge` bằng capability token 128-bit + kiểm tra origin trang chính + yêu cầu thao tác chạm thật `<= 2500ms`; bật `usesCleartextTraffic="false"` và `allowBackup="false"`; loại bỏ toàn bộ các khối `catch (Throwable ignored)`.
