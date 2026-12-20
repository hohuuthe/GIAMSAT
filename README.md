# HomeGuard AI — GIAMSAT (Android 0.3.1)

Ứng dụng Android Native **Kotlin / Jetpack Compose** sử dụng điện thoại cũ để giám sát nhà **khi chủ máy đã cho phép**. Hai vai trò trong cùng APK: **Camera Station** (điện thoại cũ) và **Controller** (điện thoại điều khiển).

## Camera Station - điện thoại cũ
- Mã ghép nối ngẫu nhiên 128-bit, hiển thị QR, có nút đổi mã phiên.
- Tự bấm **BẮT ĐẦU CHIA SẺ CAMERA** và cấp quyền camera.
- Có thể bật micro trước khi bắt đầu phiên; mặc định TẮT, phải cấp quyền RECORD_AUDIO.
- Truyền hình ảnh qua WebRTC, truyền âm thanh khi được chọn.
- Android Foreground Service giữ phiên đang chạy khi chuyển app sang nền, có **thông báo liên tục và nút DỪNG**.
- Cho phép người xem đổi camera trước/sau riêng cho từng phiên; mặc định không cho phép.
- Tùy chọn **chia sẻ màn hình** sau khi Android hỏi quyền MediaProjection mỗi phiên; không chia sẻ màn hình bí mật.
- Tin nhắn qua WebRTC DataChannel, chụp khung hình, gửi trạng thái pin cho Controller.

## Controller - điện thoại chính
- Quét QR / nhập mã phiên 22 ký tự; nhận video WebRTC.
- Xem trạng thái WebRTC, pin, micro, chế độ camera/màn hình.
- Phát/tắt âm thanh; nhắn tin hai chiều; chụp khung hình đang xem.
- Chuyển camera từ xa **chỉ khi Camera Station bật quyền này**.
- Ngắt phiên ngay trong ứng dụng.

## Cloudflare
Địa chỉ server: **https://congviec.huuthe87.workers.dev**.

Điểm kiểm tra: `/health`. Khi Worker mới được deploy, endpoint trả `{"service":"giamsat-signaling","status":"ok","protocol":"0.3.0"}`.

**Quan trọng:** Sau mỗi thay đổi mã Worker, phải triển khai Cloudflare từ `main`. Nếu endpoint chưa có `protocol` thì bản mã Worker trên Internet đang cũ; Android hiển thị cảnh báo. [Hướng dẫn deploy](docs/CLOUDFLARE_BUILD_FIX.md).

## Build APK
- Vào [GitHub Actions](https://github.com/hohuuthe/GIAMSAT/actions) → **Build Android debug APK** → lượt build thành công → tải Artifacts `HomeGuardAI-debug-apk`.
- APK debug phục vụ thử nghiệm, không phải bản phát hành chính thức.
- [Phát hành APK có khóa ký ổn định](docs/SIGNED_RELEASE.md) cần 4 secret ký release trên GitHub. Không commit .jks / token.

## Các giới hạn chưa hoàn thành
- Chưa thử trên hai điện thoại Android thật. Biên dịch CI và kiểm tra signaling không thay thế QA thiết bị.
- Chưa có TURN (mạng NAT/di động có thể không nối trực tiếp); chưa có tài khoản/ghép nối thiết bị lâu dài, chỉ phiên QR 10 phút để bắt đầu ghép nối.
- Chưa có quay **video lưu lại**, phát hiện chuyển động AI, thông báo báo động, nhật ký đầy đủ.
- APK chưa được phát hành ký ổn định và chưa có xác minh checksum tự động sau khi tải.
- Không có truy cập camera/micro/màn hình bí mật, không tự cài đặt bản cập nhật không cần xác nhận.

[Danh sách ca kiểm thử thực tế](docs/ANDROID_QA_CHECKLIST.md) • [Lộ trình](docs/ROADMAP.md) • [Setup WebRTC](docs/WEBRTC_SETUP.md)
