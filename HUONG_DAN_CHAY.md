# Hướng dẫn chạy PCGK Cinema

## 1. Mở và chạy ứng dụng Android

1. Mở thư mục gốc chứa `settings.gradle.kts` trong Android Studio. Chờ **Gradle Sync** hoàn tất.
2. Trong **SDK Manager**, cài Android SDK **API 37** theo cấu hình của repo. Thiết bị chạy app cần Android 7.0 (API 24) trở lên. Để thử PiP, dùng thiết bị hoặc máy ảo hỗ trợ PiP, API 26 trở lên.
3. Chọn cấu hình **app**. Trong **Run → Edit Configurations → Launch**, chọn **Default Activity** để mở `WelcomeActivity`. Chọn máy ảo hoặc thiết bị rồi bấm **Run ▶**.
4. Ở màn hình chào mừng, chọn **Khám phá** để vào danh mục với tư cách khách. Firebase phải có dữ liệu phim và thiết bị cần Internet để phát nguồn từ xa.

Có thể cài bản Debug trên thiết bị đang kết nối bằng PowerShell ở thư mục gốc:

```powershell
.\gradlew.bat :app:installDebug
```

Sau khi cài, mở **PCGK Cinema** từ màn hình thiết bị.

## 2. Chuẩn bị Firebase và tài khoản

Dự án Firebase app kết nối được xác định trong `app/google-services.json`. Repo hiện dùng `videoapp-7b327`. Nếu dùng lại dự án này, tải lại file cấu hình chỉ khi file hiện tại thiếu hoặc sai. Nếu dùng một Firebase khác, đăng ký app Android với package `com.example.pgck2`, tải file cấu hình tương ứng rồi kiểm tra cấu hình backend và URL quay về sau thanh toán.

1. Trong **Firebase Console → Authentication → Sign-in method**, bật **Email/Password**.
2. Trong **Firestore Database → Rules**, đối chiếu và publish bản `firestore.rules` hiện hành của repo. Với dự án do nhóm quản lý, dùng đúng project để các quyền bình luận, lịch sử và Premium khớp với app.
3. Tạo user thường từ **Tạo tài khoản** trong app hoặc từ **Authentication → Users → Add user**. Nếu chưa có hồ sơ, app tạo `users/{uid}` vai trò `user`.
4. Để thiết lập admin đầu tiên, tạo tài khoản trong Authentication, sao chép **UID**, mở Firestore và tạo hoặc sửa đúng document `users/{uid}`. Điền `email` trùng Authentication, `role` kiểu string bằng `admin` và `createdAt` kiểu timestamp nếu tạo hồ sơ mới. Đăng xuất rồi đăng nhập lại để vào Dashboard.
5. Khi quên mật khẩu, dùng **Quên mật khẩu?** với email có thể nhận thư. Người có quyền quản lý Firebase cũng có thể gửi email đặt lại từ danh sách tài khoản.

Địa chỉ `admin@gmail.com` và `user@gmail.com` chỉ hoạt động nếu đã được tạo trong đúng dự án. Quyền admin được xác định bằng hồ sơ theo UID.

## 3. Thử nhanh các nghiệp vụ

| Vai trò | Thao tác | Kết quả cần kiểm tra |
|---|---|---|
| Khách | Mở **Khám phá**, tìm một phim miễn phí, mở chi tiết rồi phát tập | Có thể xem phim miễn phí khi chưa đăng nhập |
| User | Lưu phim, xem một tập đủ lâu để lưu vị trí, rời trình phát rồi mở **Tủ phim** | Phim xuất hiện ở **Đã lưu** và tập đã xem có trong **Lịch sử** hoặc **Tiếp tục xem** |
| User | Thử like → dislike → bỏ phản ứng. Gửi một bình luận | Phản ứng thay đổi đúng, bình luận còn sau khi tải lại |
| User | Phát một tập với Media3 rồi bật PiP trên thiết bị hỗ trợ | Trình phát thu nhỏ và có thể mở lại màn hình phát |
| Admin | Đăng nhập, mở Dashboard, sửa thử thông tin phim/tập rồi chuyển sang chế độ người xem | Danh mục phản ánh nội dung đã lưu, chỉ admin thấy công tắc chế độ |
| Admin | Mở **Tài khoản** và **Thống kê** | Tìm được tài khoản thử, bộ lọc thống kê và nhóm đơn Premium hiển thị khi có dữ liệu |

Nếu kho phim rỗng, kiểm tra đúng dự án Firestore và thêm ít nhất một phim miễn phí có tập với URL media hợp lệ. Nếu nút upload lỗi, kiểm tra cloud và upload preset trong `CloudinaryUploader.java` với cấu hình Cloudinary của nhóm. Có thể dán URL nguồn phát tương thích để kiểm thử trình phát.

## 4. Thử Premium qua Stripe Sandbox

Nếu backend của nhóm đang hoạt động, giữ `stripeBackendUrl` trong `gradle.properties` và kiểm tra đường dẫn `<backend>/healthz`. Repo hiện trỏ đến `https://pgck-cinemas.vercel.app`. `/healthz` chỉ xác nhận máy chủ trả lời. Để kiểm tra toàn luồng, thực hiện giao dịch Sandbox bên dưới.

1. Dùng **user thường** chưa có gói. Vào **Premium**, chọn tháng hoặc năm.
2. Ở Stripe Checkout có nhãn **Sandbox**, dùng thẻ kiểm thử `4242 4242 4242 4242`, ngày hết hạn tương lai và CVC `123`.
3. Mở lại app từ trang trả về sau Checkout. Chờ trạng thái gói cập nhật. Bấm **Cập nhật trạng thái gói** nếu webhook vừa được gửi.
4. Thử phát một tập Premium. Đăng nhập admin và đối chiếu **Đơn Premium** với hóa đơn tương ứng trong Stripe Sandbox. Muốn thử hủy, dùng tài khoản và gói Sandbox riêng.
5. Nếu Checkout thành công nhưng gói chưa cập nhật, kiểm tra lần gửi `invoice.paid` của đúng Sandbox và UID của user. Webhook dùng **POST**. Việc mở URL webhook bằng trình duyệt thường gửi **GET**.

Nếu phải dựng lại backend, dùng thư mục `functions` trên Vercel với Node.js 22 theo `functions/package.json`. Cấu hình `GOOGLE_CLOUD_PROJECT`, `FIREBASE_ADMIN_JSON`, `STRIPE_MONTH_PRICE`, `STRIPE_YEAR_PRICE`, `STRIPE_SANDBOX_KEY` và `STRIPE_SANDBOX_WEBHOOK_SECRET`. Hai giá dùng ID dạng `price_…` của cùng Sandbox. Đặt endpoint Stripe ở `/stripeSandboxWebhook` với hai sự kiện `invoice.paid` và `customer.subscription.deleted`. Redeploy sau khi sửa biến môi trường. URL trả về trên Vercel được cấu hình trong `functions/index.js`; nếu đổi dự án Firebase, cập nhật URL đó và kiểm tra trang `stripe-return/stripe-return.html`. Nếu thử lịch Phổ biến, đặt thêm `CRON_SECRET` cho route `/cron/popular`. Giữ khóa riêng ở máy chủ.

Nếu chỉ dùng hai Payment Links công khai, app có thể mở Stripe Checkout. Luồng đồng bộ Premium theo UID và ghi đơn của app cần backend cùng webhook.

Xem thêm [cấu hình Stripe của repo](STRIPE_SETUP.md) và [thẻ thử Stripe](https://docs.stripe.com/testing#cards).

## 5. Chạy cục bộ bằng Firebase Emulator

Dùng Android Emulator vì bản local kết nối máy chủ qua `10.0.2.2`. Mở terminal ở thư mục gốc và giữ trình giả lập Firebase chạy:

```powershell
npm.cmd --prefix functions ci
npx.cmd --yes firebase-tools emulators:start --only auth,firestore,functions --project demo-pcgk-cinema
```

Trong terminal khác, sau khi các cổng Auth 9099, Firestore 8080 và Functions 5001 sẵn sàng:

```powershell
node functions/seed-local-demo.js
.\gradlew.bat :app:installDebug -PstripeLocal=true
```

Script tạo phim mẫu và hai tài khoản **chỉ dùng cục bộ**. Xem mật khẩu mẫu mà script in ra trong terminal. Nếu cần chạy cả thanh toán Stripe cục bộ, cấu hình Price ID, Stripe CLI và `functions/.secret.local` theo mục **Demo nhanh trên máy** trong [STRIPE_SETUP.md](STRIPE_SETUP.md). Để quay lại Firebase cloud, cài lại bản Debug bằng `.\gradlew.bat :app:installDebug` và mở lại app.

## Thuật ngữ dùng trong sơ đồ

- **Tác nhân chính (primary actor)** có mục tiêu được ca sử dụng đáp ứng. Ví dụ, người xem muốn mua Premium.
- **Tác nhân hỗ trợ (supporting actor hoặc secondary actor)** là dịch vụ bên ngoài mà hệ thống sử dụng để hoàn thành ca sử dụng. Stripe hỗ trợ Checkout, đồng thời chủ động gửi webhook để khởi phát ca đồng bộ quyền. Vercel Cron kích hoạt ca làm mới Phổ biến theo lịch.
- **Bên liên quan ngoài luồng (offstage stakeholder)** có lợi ích liên quan nhưng không trực tiếp thao tác trong ca sử dụng đang xét. Chủ sở hữu bản quyền được đưa vào sơ đồ như một bên liên quan nghiệp vụ. Sơ đồ thể hiện vai trò này bằng ghi chú bên ngoài ranh giới hệ thống.
- **ERD logic** mô tả cách các document Firestore liên hệ qua UID, mã phim, tên thể loại hoặc đường dẫn cha. Một số dữ liệu là subcollection hoặc mảng nhúng, ví dụ `videos/{videoId}/comments` và `videos/{videoId}.episodes[]`.

Tham khảo [Alistair Cockburn, *Writing Effective Use Cases*, phần Stakeholders and Interests](https://www.cs.otago.ac.nz/coursework/cosc461/weucx.pdf#page=59).
