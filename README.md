# HomeGuard AI – GIAMSAT

Ứng dụng Android Native (Kotlin + Jetpack Compose) tận dụng điện thoại Android cũ làm **camera an ninh có quyền truy cập minh bạch**.

## Giai đoạn 0.2.0 – QR pairing + WebRTC MVP

- Hai chế độ trong cùng một ứng dụng: **Camera Station** (điện thoại cũ) và **Controller** (điện thoại xem).
- Camera Station tạo mã phiên ngẫu nhiên 128-bit và hiển thị QR code.
- Controller quét mã và nhận video qua WebRTC khi có kết nối signaling và ICE thành công.
- Chỉ **một máy xem** mỗi phiên; mã cho phép ghép nối trong **10 phút**.
- Chủ thiết bị cũ **tự bật** phiên giám sát camera, có nút dừng; ứng dụng **dừng camera khi không còn hiển thị**.
- Không bật microphone, chia sẻ màn hình, thu hình bí mật hoặc chạy nền trong phiên bản này.
- Kiểm tra GitHub Releases; cho phép tự tải APK mới khi người dùng bật tùy chọn (cài đặt phải xác nhận qua Android).

## Trạng thái

**Đã biên dịch thành công APK debug** trên GitHub Actions; chưa kiểm thử liên thiết bị thực tế. **Backend signaling chưa được triển khai trên Cloudflare**, nên chỉ cài APK là chưa đủ để kết nối hai điện thoại qua Internet. Chưa có TURN server, vì vậy một số mạng di động/NAT sẽ chưa kết nối được.

## Cài thử

1. Vào **Actions → Build Android debug APK**, chọn lượt build thành công, tải **HomeGuardAI-debug-apk** trong Artifacts (giải nén ZIP để lấy APK).
2. Triển khai backend theo [signaling/README.md](signaling/README.md), hoặc vào GitHub Actions chạy **Deploy WebRTC signaling Worker** sau khi đã đặt 2 secrets `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`.
3. Trên cả hai điện thoại nhập cùng URL `https://<tên-worker>.workers.dev`.
4. Trên Camera Station: cấp quyền camera, nhấn **Bắt đầu chia sẻ camera**.
5. Trên Controller: quét mã QR, nhấn **Xem camera trực tiếp**.

Tham khảo thêm [hướng dẫn thiết lập](docs/WEBRTC_SETUP.md), [lộ trình](docs/ROADMAP.md) và [hướng dẫn bản phát hành](docs/RELEASES.md).

## Lưu ý bảo mật

Mã QR là bí mật ghép nối tạm thời. Phiên bản MVP chưa có đăng nhập tài khoản, TURN server, bản ghi nhật ký đầy đủ hay cơ chế ghép nối thiết bị lâu dài. Không sử dụng làm hệ thống an ninh quan trọng cho đến khi được kiểm thử, bảo mật và triển khai backend chính thức.
