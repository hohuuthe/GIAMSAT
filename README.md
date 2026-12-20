# HomeGuard AI — GIAMSAT

Ứng dụng Android Native (Kotlin, Jetpack Compose) để tận dụng điện thoại Android cũ làm camera an ninh **có sự đồng ý và thông báo rõ ràng**.

## Trạng thái dự án: 0.1.0 Starter
- Một ứng dụng với hai chế độ **Camera Station** và **Controller**.
- Camera Station: xem trước camera cục bộ, đổi camera trước/sau và xin quyền camera.
- Controller hiện là màn hình giới thiệu; chưa có điều khiển từ xa hay WebRTC.
- Kiểm tra phiên bản từ **GitHub Releases**, cho phép tự tải APK mới khi được bật; Android yêu cầu xác nhận cài đặt.
- GitHub Actions biên dịch **APK debug** khi push lên nhánh `main`.

### Chạy thử
1. Mở source bằng Android Studio và đồng bộ Gradle (JDK 17, Android SDK 35).
2. Cài debug APK trên Android API 26+.
3. Chọn Camera Station và cấp quyền camera để xem trước.
4. Tại tab Actions, lấy file APK trong Artifacts sau khi workflow build thành công.

Xem `docs/ROADMAP.md` và `docs/RELEASES.md` để biết tiến độ và hướng dẫn phát hành.

**Riêng tư:** Không bí mật bật camera, micro, chia sẻ màn hình; không thu hình không có sự đồng ý; không cài đặt APK âm thầm.
