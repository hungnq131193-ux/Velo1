# Velo Browser (`com.velo.browser`) — v1.0.3

Trình duyệt Android thuần nguyên bản siêu nhẹ (~0.3 MB, khởi động tức thì, độc lập 100% không dựa trên Via hay thư viện theo dõi bên thứ ba):

1. **Giao diện chuẩn Chrome Android (Material 3 Neutral):**
   - Thanh công cụ trên cùng chuẩn Chrome: Nút Trang chủ, viên thuốc địa chỉ Omnibox HTTPS-first có gợi ý tìm kiếm trực tiếp, ô vuông đếm tab `[1]`, và menu `⋮` góc trên phải (hàng 5 nút tác vụ nhanh + danh sách tính năng rõ ràng).
   - Trang Tab Mới Native 0ms với lưới lối tắt 4×2 thêm/sửa/xóa trực tiếp.
   - Lưới thẻ chuyển tab 2 cột có ảnh xem trước trực tiếp & **Tab Ẩn danh cô lập cookie/dữ liệu trên tiến trình riêng (`:incognito`)**.
2. **Hình trong hình (PiP) chỉ hiển thị đúng khung Video:**
   - Tự động cô lập đúng khung video (cả luồng MP4/HLS trên trình phát Cinema lẫn video MSE/YouTube nhúng trong trang web) kèm `sourceRectHint` và 3 nút điều khiển Phát/Tạm dừng, Lùi 10s, Tới 10s ngay trên cửa sổ PiP hệ thống — tuyệt đối không thu nhỏ cả trang web.
3. **Chặn quảng cáo & Quyền riêng tư:**
   - Tích hợp sẵn `5.535+` quy tắc chặn quảng cáo & trình theo dõi (Brave + ABPVN) cùng tự động xóa tham số theo dõi (`fbclid`, `gclid`, `utm_*`).
   - DNS bảo mật DoH (RFC 8484) theo ứng dụng (`Cloudflare 1.1.1.1`, `Google`, `OpenDNS`, `CleanBrowsing` và URL tùy chỉnh).
   - Cầu nối JS `__veloBridge` khóa bằng capability token 128-bit + kiểm tra khớp origin + yêu cầu thao tác chạm thật của người dùng; `usesCleartextTraffic="false"`, `allowBackup="false"`, 0% Firebase/AD_ID.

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
