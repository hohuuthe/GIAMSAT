# Lộ trình phát triển HomeGuard AI

## Phiên bản 0.1.0 (starter)
- [x] Android Native: Kotlin + Jetpack Compose
- [x] Hai vai trò Camera Station / Controller trong một APK
- [x] CameraX xem trước camera tại điện thoại cũ
- [x] Kiểm tra GitHub Releases và tùy chọn tự tải APK
- [x] Workflow GitHub Actions build APK debug
- [ ] Kiểm thử APK trên điện thoại Android thật

## Phiên bản 0.2
- [ ] Backend xác thực người dùng và thiết bị
- [ ] Ghép nối QR có hạn dùng
- [ ] WebRTC signaling + STUN/TURN
- [ ] Camera Station phát video khi được người dùng bật phiên giám sát rõ ràng
- [ ] Controller xem luồng camera trực tiếp
- [ ] Quản lý trạng thái, mất kết nối, thử lại, nhật ký truy cập

## Phiên bản 0.3
- [ ] Audio giám sát khi có quyền
- [ ] Foreground Service trong phiên giám sát đang hoạt động
- [ ] Lưu video nội bộ, xem lại
- [ ] Cảnh báo chuyển động và thông báo đẩy

## Phiên bản 1.0
- [ ] Phân quyền, mã hóa và kiểm thử bảo mật
- [ ] Quản lý nhiều camera, tối ưu pin/nhiệt độ
- [ ] Release APK ký bằng khóa bí mật lưu trong CI Secrets
- [ ] Tệp update manifest và xác minh tính toàn vẹn bằng hash/chữ ký
- [ ] Chia sẻ màn hình chỉ trong phiên có sự đồng ý của người dùng

Không hỗ trợ chạy giám sát bí mật hay cài bản cập nhật âm thầm.
