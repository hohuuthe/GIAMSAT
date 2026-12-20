# Build và phát hành

## Build debug
Mở project trong Android Studio (JDK 17, Android SDK 35) rồi chạy Gradle task `:app:assembleDebug`.
GitHub Actions chạy build debug khi push main hoặc workflow_dispatch; lấy APK trong Actions > Artifacts.

## Cập nhật qua GitHub Releases
- Tăng versionCode và versionName trước mỗi bản phát hành.
- Ký Release APK bằng **cùng khóa** với bản trước, giữ khóa ký ngoài repository.
- Tạo GitHub Release không phải draft/prerelease, tag `v0.1.1` và đính kèm một file APK.
- Ứng dụng kiểm tra API GitHub Releases latest; chỉ phát hiện bản mới khi versionName tăng.
- Khi đã bật tùy chọn tự tải, WorkManager có thể kiểm tra theo chu kỳ và DownloadManager tải APK vào Downloads.
- Việc cài đặt APK yêu cầu người dùng xác nhận qua Android. Không hỗ trợ cài đặt âm thầm.

## Cảnh báo
Starter chưa thực hiện kiểm tra checksum/chữ ký release ở lớp ứng dụng; trước triển khai thực tế cần thêm ký và xác thực manifest bản cập nhật. APK debug từ CI không phải bản release chính thức và không được tự coi là an toàn để phân phối.
WorkManager có thể bị trì hoãn hoặc không chạy trong một số điều kiện pin/mạng.
