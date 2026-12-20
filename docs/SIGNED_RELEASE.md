# Quy trình phát hành và cập nhật GIAMSAT

## Đã có
- Tính năng kiểm tra GitHub Releases `/releases/latest` trong ứng dụng.
- WorkManager kiểm tra phiên bản theo lịch, có thể tự tải APK nếu người dùng bật tùy chọn.
- Android luôn yêu cầu xác nhận cài đặt; ứng dụng không được cài ngầm.
- File release phải được ký bằng khóa ổn định, nếu không Android sẽ không cho cập nhật lên ứng dụng đã cài.

## Thiết lập một lần (không gửi khóa bí mật vào chat hoặc GitHub public)
1. Tạo khóa ký Android release tại máy an toàn bằng Android Studio / keytool và lưu bản sao dự phòng an toàn.
2. Tạo 4 **GitHub Actions Secrets** trong repository Settings → Secrets and variables → Actions:
   - `GIAMSAT_KEYSTORE_B64`: nội dung file .jks mã hóa base64 (không phải mật khẩu).
   - `GIAMSAT_KEYSTORE_PASSWORD`: mật khẩu keystore.
   - `GIAMSAT_KEY_ALIAS`: tên alias của khóa.
   - `GIAMSAT_KEY_PASSWORD`: mật khẩu của key alias.
3. Nâng `versionCode` và `versionName` trong `app/build.gradle.kts`.
4. Vào GitHub Actions → **Publish signed Android APK** → Run workflow → `tag=v0.3.0`.
5. Workflow đối chiếu versionName, ký APK, kiểm chữ ký bằng apksigner, tạo SHA-256 và đăng GitHub Release.

**Không chạy khi chưa có đủ GitHub Actions Secrets.** Tuyệt đối không commit .jks, private key, token hoặc mật khẩu.

## Cập nhật
Đối với bản release ký bằng cùng khóa, Android cho phép nâng cấp sau khi người dùng xác nhận. Bản debug có thể dùng khóa ký khác mỗi workflow, do đó không dùng bản debug làm cơ sở cập nhật dài hạn.

Lưu ý: thao tác tự tải APK không có nghĩa là tự cài đặt không cần xác nhận. Để phát hành thật cần bổ sung kiểm tra toàn vẹn tệp tải xuống và kiểm thử mọi dòng máy.
