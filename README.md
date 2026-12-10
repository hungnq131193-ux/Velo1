# Velo Browser (`com.velo.browser`) — v1.0.6

Trình duyệt Android thuần nguyên bản siêu nhẹ (~0.28 MB, khởi động tức thì, tối ưu tiết kiệm pin tối đa, độc lập 100% không dựa trên Via hay thư viện theo dõi bên thứ ba):

1. **Giao diện chuẩn Chrome Android (Material 3 Neutral) & Pull-to-Refresh:**
   - Thanh công cụ trên cùng chuẩn Chrome: Nút Trang chủ, viên thuốc địa chỉ Omnibox HTTPS-first có gợi ý tìm kiếm trực tiếp, ô vuông đếm tab `[1]`, menu `⋮` góc trên phải và vuốt xuống để làm mới trang (`ChromeSwipeRefreshLayout`).
   - Trang Tab Mới Native 0ms với lưới lối tắt 4×2 thêm/sửa/xóa trực tiếp.
   - Trình quản lý **Tệp đã tải xuống** toàn màn hình hiển thị % tiến trình trực tiếp, mở tệp ngay khi chạm và hỗ trợ tải ghép luồng video MP4/HLS (`AES-128` / `fMP4`).
   - Lưới thẻ chuyển tab 2 cột có ảnh xem trước trực tiếp, tự ngủ đông tab nền cũ tiết kiệm RAM/pin & **Tab Ẩn danh cô lập cookie/dữ liệu trên tiến trình riêng (`:incognito`)**.
2. **Hình trong hình (PiP) chỉ bật khi Video Toàn màn hình:**
   - Khi đang lướt trang web thường, thoát ra màn hình chính tuyệt đối không thu nhỏ trang web vào PiP.
   - Chỉ khi video đang ở chế độ toàn màn hình (HTML5 Fullscreen hoặc trình phát Cinema), thoát ra màn hình chính mới tự động bật PiP 100% khung hình video sạch kèm 3 nút điều khiển Phát/Tạm dừng, Lùi 10s, Tới 10s.
3. **Chặn quảng cáo (>10.000 quy tắc cập nhật sẵn), DNS DoH chỉ chạy khi mở app & Cập nhật OTA GitHub:**
   - Cập nhật sẵn hơn `10.000` quy tắc chặn quảng cáo, popunder & trình theo dõi (Brave + ABPVN + Peter Lowe) ngay khi cài đặt kèm tự động đồng bộ ngầm.
   - DNS bảo mật DoH (RFC 8484) chỉ kích hoạt khi mở ứng dụng và tự ngắt hoàn toàn khi thoát ra nền, tiết kiệm pin tối đa.
   - Cập nhật OTA trực tiếp từ GitHub Releases ngay trong mục Cài đặt.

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
