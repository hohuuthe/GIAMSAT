# Khắc phục lỗi Cloudflare: Could not detect a directory containing static files

## Nguyên nhân
Cloudflare Workers Builds chạy `npx wrangler deploy` tại **thư mục gốc** của `hohuuthe/GIAMSAT`. Trước đây file cấu hình chỉ có trong `signaling/wrangler.toml`. Vì không tìm thấy cấu hình ở gốc, Wrangler thử tự nhận diện một website tĩnh và báo lỗi.

## Đã sửa trên GitHub
Tệp `/wrangler.toml` mới ở thư mục gốc chỉ định:
- Worker name: `giamsat-signaling`
- JavaScript entrypoint: `signaling/src/index.js`
- Binding Durable Object: `ROOMS`
- Durable Object class: `SignalingRoom`
- SQLite migration tag: `v1`

Đây là **API signaling WebRTC**, không cần thư mục `dist`, `public`, HTML hay CSS. Không đặt `assets.directory` hoặc dùng `wrangler pages deploy`.

## Cài đặt Cloudflare Workers Builds
1. Cloudflare Dashboard -> Workers & Pages -> chọn Worker kết nối GitHub repository `hohuuthe/GIAMSAT`.
2. Vào Settings -> Build -> Build configuration.
3. Repository: `hohuuthe/GIAMSAT`, production branch: `main`.
4. Root directory: **/** (repository root; không chọn `signaling` nếu dùng cấu hình gốc).
5. Build command: **để trống** (Worker JavaScript không cần build frontend).
6. Deploy command: `npx wrangler deploy`.
7. Nếu Cloudflare yêu cầu worker name trùng với tên Worker đã tạo, dùng **giamsat-signaling** (hoặc chỉnh `name` trong `wrangler.toml` cho trùng).
8. Save rồi Retry deployment hoặc deploy lại từ commit mới.

**Phương án thay thế**: Giữ `signaling/wrangler.toml`, đặt Root directory = `signaling` và dùng cùng deploy command. Chỉ chọn một phương án nhất quán.

## Kiểm tra sau khi deploy
Truy cập URL do Cloudflare cấp và thêm `/health`, ví dụ:
`https://giamsat-signaling.<subdomain>.workers.dev/health`

Phản hồi dự kiến:
`{"service":"giamsat-signaling","status":"ok"}`

URL này là endpoint máy chủ, **không phải giao diện website**. Truy cập `/` có thể trả HTTP 400, đó là bình thường. Các điện thoại Android nhập URL Worker gốc (không kèm `/health`).

## Nếu còn lỗi
- `The name in your Wrangler configuration file must match the name of your Worker`: đối chiếu tên trong Cloudflare với `name = "giamsat-signaling"`.
- Lỗi quyền tạo Durable Objects: kiểm tra quyền/giới hạn tài khoản Cloudflare và xác nhận Durable Objects được hỗ trợ.
- `No Worker named ...`: xác nhận đúng Cloudflare account và Worker đang được kết nối.
- Chưa xem được video giữa hai mạng: lỗi có thể do STUN/NAT cần TURN, không liên quan tới deploy Worker.

Không đưa API token, mật khẩu, khóa TURN hoặc bất kỳ thông tin nhạy cảm nào vào repository.
