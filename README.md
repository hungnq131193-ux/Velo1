# Velo Browser (`com.velo.browser`) — v1.0.5

Trình duyệt Android thuần nguyên bản siêu nhẹ (~0.25 MB, khởi động tức thì, độc lập 100% không dựa trên Via hay thư viện theo dõi bên thứ ba):

1. **Giao diện chuẩn Chrome Android (Material 3 Neutral):**
   - Thanh công cụ trên cùng chuẩn Chrome: Nút Trang chủ, viên thuốc địa chỉ Omnibox HTTPS-first có gợi ý tìm kiếm trực tiếp, ô vuông đếm tab `[1]`, và menu `⋮` góc trên phải (hàng 5 nút tác vụ nhanh + danh sách tính năng rõ ràng).
   - Trang Tab Mới Native 0ms với lưới lối tắt 4×2 thêm/sửa/xóa trực tiếp.
   - Lưới thẻ chuyển tab 2 cột có ảnh xem trước trực tiếp & **Tab Ẩn danh cô lập cookie/dữ liệu trên tiến trình riêng (`:incognito`)**.
2. **Hình trong hình (PiP) chỉ bật khi Video Toàn màn hình:**
   - Khi đang lướt trang web thường, thoát ra màn hình chính tuyệt đối không thu nhỏ trang web vào PiP.
   - Chỉ khi video đang ở chế độ toàn màn hình (HTML5 Fullscreen hoặc trình phát Cinema), thoát ra màn hình chính mới tự động bật PiP 100% khung hình video sạch kèm 3 nút điều khiển Phát/Tạm dừng, Lùi 10s, Tới 10s.
3. **Chặn quảng cáo, DNS DoH & Tương thích 100% trang web:**
   - Tích hợp sẵn `5.874` quy tắc chặn quảng cáo, popunder & trình theo dõi (Brave + ABPVN) kèm phản hồi giả lập đúng MIME và tự xóa tham số theo dõi (`fbclid`, `gclid`, `utm_*`).
   - DNS bảo mật DoH (RFC 8484) theo ứng dụng (`Cloudflare 1.1.1.1`, `Google`, `AdGuard DNS`, `Quad9`, `OpenDNS`, `CleanBrowsing` và URL tùy chỉnh), chống đầu độc UDP port 53.
   - User-Agent chuẩn Chrome Mobile, tự động fallback HTTP cho trang chưa hỗ trợ HTTPS & mạng nội bộ `192.168.x.x`, hỗ trợ OAuth popup, video DRM và `intent://` fallback.

## Build & Kiểm định cục bộ

```bash
python3 -B build_velo_apk.py
python3 -B verify_velo_apk.py
```

## Cấu hình Ký phát hành trên GitHub Secrets

Thêm 4 khóa bí mật vào **Settings → Secrets and variables → Actions** trên GitHub để workflow tự động ký và xuất bản GitHub Releases:
- `VELO_KEYSTORE_BASE64`: Nội dung base64 của keystore phát hành.
- `VELO_KEYSTORE_PASSWORD`: Mật khẩu mở keystore.
- `VELO_KEY_ALIAS`: Tên alias khóa ký.
- `VELO_KEY_PASSWORD`: Mật khẩu khóa ký.
