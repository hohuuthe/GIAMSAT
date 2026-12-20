# Kiểm thử nghiệm thu GIAMSAT Android 0.3.1

## Các bài kiểm tra tự động (không cần điện thoại thật)
- [x] GitHub Actions trước đó đã build thành công Android 0.3.0.
- [x] Kiểm tra WebRTC signaling: kết nối hai vai trò, relay SDP offer/answer/ICE.
- [x] Tích hợp Workflow xác minh phân quyền role Viewer/Station, chặn kết nối trùng.
- [ ] Test hết hạn mã QR và chấm dứt phiên trên Worker 0.3.0 sau khi Cloudflare deploy.
- [ ] Build APK debug 0.3.1 và xác minh manifest (GitHub Actions lần mới nhất).

## Ca kiểm thử trên điện thoại cũ - Camera Station (cần người dùng làm)
- [ ] A01: Cài APK trên Android 8, 11, 13/14/15.
- [ ] A02: Từ chối CAMERA → không thể bật camera và không có khung hình.
- [ ] A03: Cho phép CAMERA → bật phiên, có indicator và foreground notification.
- [ ] A04: Nhấn DỪNG trong notification → camera/micro ngắt, phiên Viewer đóng.
- [ ] A05: Cho ứng dụng vào nền, khóa màn hình 15 phút, mở lại; kiểm tra kết nối, nhiệt độ và pin.
- [ ] A06: Bật micro theo quyền riêng → Controller nghe rõ, tắt micro bằng dừng phiên.
- [ ] A07: Đổi camera trước/sau khi đang truyền; thử máy không có camera trước.
- [ ] A08: Bật/khóa quyền đổi camera từ xa; quyền OFF thì Controller không điều khiển được.
- [ ] A09: Chia sẻ màn hình → Android xin chấp thuận; hủy quyền phải không có luồng màn hình.
- [ ] A10: Android dừng MediaProjection bằng hệ thống → phiên ngắt.
- [ ] A11: Từ chối quyền thông báo trên Android 13+ → ứng dụng không bật phiên FGS khi chưa cho phép.
- [ ] A12: Chụp khung hình và kiểm tra ảnh lưu trong Pictures/HomeGuardAI (Android 10+).

## Ca kiểm thử trên điện thoại điều khiển - Controller
- [ ] C01: Quét QR 22 ký tự, kết nối khi station đang mở cửa sổ ghép nối.
- [ ] C02: Màn hình video có hình ảnh rõ; thử cả camera và chế độ chia sẻ màn hình.
- [ ] C03: Dùng chung Wi-Fi, khác Wi-Fi, 4G/5G; ghi rõ mạng nào cần TURN.
- [ ] C04: Gửi/nhận tin nhắn hai chiều và kiểm tra lịch sử phiên.
- [ ] C05: Bật/tắt âm thanh đầu ra trên Controller.
- [ ] C06: Hiển thị đúng mức pin và trạng thái micro của station.
- [ ] C07: Chụp ảnh khung hình xem; ảnh có thể mở trong thư viện.
- [ ] C08: Chuyển camera từ xa chỉ sau khi chủ station bật quyền.
- [ ] C09: Viewer disconnect rồi kết nối lại khi pairing window còn hạn.
- [ ] C10: Hai Viewer đồng thời chỉ một Viewer được kết nối.
- [ ] C11: Station DỪNG → Viewer không còn âm thanh/hình ảnh; luồng báo đóng.
- [ ] C12: Mất mạng 30 giây rồi nối lại; đánh giá khả năng phục hồi thủ công.

## Cập nhật và bảo mật
- [ ] S01: Ký APK release bằng khóa riêng ổn định, lưu khóa an toàn.
- [ ] S02: Nâng versionCode → kiểm tra phát hiện GitHub Release mới.
- [ ] S03: Không chấp nhận APK ký sai khóa; người dùng xác nhận cài đặt qua Android.
- [ ] S04: Kiểm thử mã QR chỉ dùng trong hạn, không lưu vào nhật ký.
- [ ] S05: Đo độ trễ, độ ổn định 24h, nhiệt độ, pin, Wi-Fi yếu và thiết bị quá cũ.

**Trạng thái:** Chưa có kết quả thử nghiệm trên thiết bị vật lý nên tất cả test A/C/S để trống. Không tuyên bố đạt 100% cho đến khi các bài thử quan trọng pass.
