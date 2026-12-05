# PCGK Cinema — Stripe Sandbox

## Bản nộp: nút Mua mở trang Stripe Sandbox

Phương án này dùng Stripe Payment Links cho hai gói hiện có. Nút mua mở trang Stripe trên trình duyệt. Bản nộp không cần webhook, Render, Cloud Functions hay Blaze để mở trang đó. Quyền xem trong app và báo cáo hóa đơn không tự cập nhật từ Payment Links.

Nút **Premium** nằm trên đầu Trang chủ. Khi quay về từ trình duyệt, màn hình **Gói Premium** tự đọc quyền của tài khoản đang đăng nhập. Với Payment Links, kết quả thử vẫn xem trong Stripe Dashboard. Để thấy trạng thái đã xác nhận và thời hạn trong app, dùng luồng backend ở phần bên dưới. Giao dịch đã mua trước đó bằng link công khai không có liên kết UID từ app.

1. Mở Stripe Dashboard, chuyển sang đúng **Sandbox** đã tạo hai giá tháng/năm.
2. Vào **Payment Links → New**. Chọn sản phẩm Premium và **giá định kỳ 1 tháng**, rồi bấm **Create link**. Sao chép URL dạng `https://buy.stripe.com/test_…`.
3. Tạo link thứ hai với **giá 1 năm**. Mỗi link chỉ chứa một gói.
4. Thêm hai dòng dưới đây vào `gradle.properties` ở thư mục gốc, thay bằng hai Payment Links thực tế. Đây là URL công khai của các trang checkout thử nghiệm.

   ```properties
   stripeSandboxMonthLink=https://buy.stripe.com/test_MA_LINK_THANG
   stripeSandboxYearLink=https://buy.stripe.com/test_MA_LINK_NAM
   ```

5. Sync Gradle, bấm **Run** mặc định và đăng nhập user của app. Vào **Tài khoản → Premium**, bấm mỗi nút và kiểm tra tab Stripe mở đúng chu kỳ. Có thể dừng ở trang Stripe Checkout. Không cần nhập thẻ để xác nhận nút điều hướng hoạt động.

Tài liệu: [Tạo Stripe Payment Link](https://docs.stripe.com/payment-links/create).

## Tích hợp đầy đủ qua Vercel Hobby + Firebase Spark

Dùng cho bản thử nghiệm cuối kỳ khi Render yêu cầu xác minh thẻ. Hai Payment Links công khai vẫn dùng được trong lúc cấu hình.

1. Đẩy các file đã sửa lên GitHub, rồi đăng nhập Vercel bằng GitHub. Chọn **Add New → Project** và import `PGCK_Cinemas`. Chọn **Express**, đặt **Root Directory** là `functions` và giữ các lệnh build mặc định.
2. Trong **Environment Variables** của project Vercel, thêm `GOOGLE_CLOUD_PROJECT=videoapp-7b327`, `STRIPE_MONTH_PRICE`, `STRIPE_YEAR_PRICE` và `STRIPE_SANDBOX_KEY`. Thêm `FIREBASE_ADMIN_JSON` với toàn bộ nội dung file khóa Firebase Admin JSON. Chọn môi trường **Production**. Vercel dùng biến JSON này thay cho đường dẫn file `/etc/secrets/` trên Render.
3. Deploy rồi mở `/healthz` trên domain Production `https://TEN-PROJECT.vercel.app`. Trang cần trả `PCGK Cinema Stripe Sandbox`. Stripe và Android phải truy cập được domain Production từ bên ngoài.
4. Trong Stripe Sandbox, tạo endpoint mới ở **Workbench → Webhooks** với URL `https://TEN-PROJECT.vercel.app/stripeSandboxWebhook`. Chọn **Your account**, payload **Snapshot** và hai sự kiện `invoice.paid`, `customer.subscription.deleted`. Lưu Signing secret của endpoint mới vào biến `STRIPE_SANDBOX_WEBHOOK_SECRET` của Vercel, rồi **Redeploy**.
5. Trong `gradle.properties`, đặt `stripeBackendUrl=https://TEN-PROJECT.vercel.app`. Sync Gradle rồi chạy app với user thường chưa có gói. Mua thử từ nút Premium trong app. Trang quay về trên Firebase Hosting vẫn dùng được. Kiểm tra giao dịch mới trên Stripe và gói trên Android.

## Tùy chọn: tích hợp đầy đủ qua Render Free + Firebase Spark

Render chạy backend thanh toán. Firebase Auth và Firestore vẫn dùng project `videoapp-7b327`. Phần này không dùng Firebase Cloud Functions trên cloud hoặc Firebase Secret Manager.

1. **Publish Rules** từ `firestore.rules` trong Firestore Console. Chuẩn bị user test chưa có Premium và một phim Premium có tập phát được.
2. **Đưa phiên bản mới của thư mục `functions` lên repo GitHub.** Render đọc mã nguồn đã push. Kiểm tra phần thay đổi trước khi commit. File `.env…`, khóa tải từ Firebase và thư mục `node_modules` không thuộc bản nộp.
3. Trên **Render → New → Web Service**, kết nối repo và chọn nhánh chứa mã mới. Chọn **Free** và đặt:

   | Trường | Giá trị |
   |---|---|
   | Root Directory | `functions` |
   | Build Command | `npm ci` |
   | Start Command | `npm start` |
   | Health Check Path | `/healthz` |

4. Trong **Environment** của Render, thêm các biến sau.

   | Biến | Giá trị |
   |---|---|
   | `GOOGLE_APPLICATION_CREDENTIALS` | `/etc/secrets/firebase-admin.json` |
   | `GOOGLE_CLOUD_PROJECT` | `videoapp-7b327` |
   | `STRIPE_MONTH_PRICE` | Price ID gói tháng từ file `.env.videoapp-7b327` |
   | `STRIPE_YEAR_PRICE` | Price ID gói năm từ cùng file |
   | `STRIPE_SANDBOX_KEY` | Secret key `sk_test_…` trong cùng Stripe Sandbox |

   Trong Firebase Console → **Project settings → Service accounts**, tạo private key Firebase Admin SDK cho project. Trong Render → **Environment → Secret Files**, tạo file `firebase-admin.json` và dán nội dung JSON vào đó. Khóa này chỉ nằm trong Render Secret Files; không đưa vào repo, APK hoặc chat. Sau khi kết thúc demo, có thể thu hồi khóa đã tạo nếu không còn dùng.
5. Khi Render báo **Live**, lấy URL `https://<tên-service>.onrender.com`. Mở `/healthz` để kiểm tra server trả lời. Trong đúng Stripe Sandbox → **Workbench → Webhooks**, tạo endpoint trỏ tới `https://<tên-service>.onrender.com/stripeSandboxWebhook`. Chọn payload **Snapshot** và hai sự kiện `invoice.paid`, `customer.subscription.deleted`. Lấy signing secret của endpoint Render mới. Trong Render thêm biến `STRIPE_SANDBOX_WEBHOOK_SECRET` với giá trị `whsec_…` đó rồi deploy lại. 
6. Để app của thầy tự kết nối, thêm dòng dưới đây vào `gradle.properties` ở gốc repo, thay URL mẫu bằng URL Render thật, rồi đồng bộ Gradle. URL này có thể nằm trong bản nộp. Khi URL Render được cấu hình, app tự dùng Checkout có xác nhận, kể cả khi hai Payment Links vẫn còn trong cấu hình.

   ```properties
   stripeBackendUrl=https://TEN-SERVICE.onrender.com
   ```

7. Mở **Android Studio → Run** theo mặc định. Dùng user thường chưa có Premium. Chọn tập Premium → mua bằng thẻ thử Stripe → quay lại app → **Kiểm tra trạng thái → Xem tập N**. Kiểm tra Workbench có `invoice.paid` trả HTTP 200 và admin thấy đúng hóa đơn. Render Free có thể khởi động chậm sau 15 phút không dùng; mở `/healthz` trước giờ demo.

Tài liệu: [Render Free](https://render.com/docs/free), [Render Secret Files](https://render.com/docs/configure-environment-variables#secret-files), [Firebase Admin SDK ngoài Google Cloud](https://firebase.google.com/docs/admin/setup#initialize_the_sdk_in_non-google_environments) và [Stripe Webhooks](https://docs.stripe.com/webhooks).

## Demo nhanh trên máy, không cần Blaze

Dùng **Android Emulator** trong Android Studio. Bản demo dùng Firebase Auth, Firestore và Functions chạy cục bộ với project `demo-pcgk-cinema`. Hai Price ID Stripe Sandbox đã được cấu hình trên máy của bạn. Giữ tài khoản Stripe CLI và hai Price ID trong cùng Sandbox.

1. Mở PowerShell ở thư mục gốc project rồi chạy:

   ```powershell
   stripe.cmd login
   stripe.cmd listen --events invoice.paid,customer.subscription.deleted --forward-to http://127.0.0.1:5001/demo-pcgk-cinema/us-central1/stripeSandboxWebhook
   ```

   Nếu đã đăng nhập Stripe CLI thì bỏ qua lệnh đầu. Giữ cửa sổ này mở. Dùng mã `whsec_…` từ dòng `Ready!` của lệnh `listen`.
2. Trong PowerShell thứ hai, mở file bí mật local bằng `notepad functions/.secret.local`. Điền hai dòng dưới đây bằng đúng khóa thử của bạn. File đã được Git bỏ qua và chỉ dùng khi chạy emulator.

   ```dotenv
   STRIPE_SANDBOX_KEY=sk_test_...
   STRIPE_SANDBOX_WEBHOOK_SECRET=whsec_...
   ```

   Mã `sk_test_…` lấy từ Dashboard. Mã `whsec_…` dùng giá trị Stripe CLI vừa in, vì webhook lần này được chuyển qua CLI.
3. Tạo file tham số riêng cho project local rồi khởi động Firebase Emulator. Giữ cửa sổ thứ hai mở.

   ```powershell
   if (!(Test-Path functions/.env.demo-pcgk-cinema)) {
       Copy-Item functions/.env.videoapp-7b327 functions/.env.demo-pcgk-cinema
   }
   npx.cmd --yes firebase-tools emulators:start --only auth,firestore,functions --project demo-pcgk-cinema
   ```
4. Khi thấy emulator sẵn sàng, mở máy ảo Android trong Android Studio. Mở terminal thứ ba ở thư mục gốc và chạy:

   ```powershell
   node functions/seed-local-demo.js
   .\gradlew.bat :app:installDebug -PstripeLocal=true
   ```

   Mở app vừa cài từ màn hình máy ảo. Khi chuyển về bản cloud, chạy lại `.\gradlew.bat :app:installDebug` mà không thêm `-PstripeLocal=true`.
5. Vào phim **Phim Premium thử nghiệm → Tập 1**, đăng nhập bằng **user@pcgk.test**, mật khẩu **CinemaTest123!**. Chọn gói, dùng thẻ test **4242 4242 4242 4242**, ngày hết hạn tương lai, CVC **123**. Sau checkout, quay lại app và bấm **Kiểm tra trạng thái → Xem tập 1**. Trong Stripe CLI, `invoice.paid` cần trả HTTP 200.

**Admin demo:** `admin@pcgk.test`, cùng mật khẩu trên. Hai tài khoản và dữ liệu này thuộc emulator; khi tắt emulator, dữ liệu sẽ mất nếu không xuất.

## Tài khoản test

App dùng Firebase Authentication của project `videoapp-7b327`. Xem email đã tạo trong **Authentication → Users**. Nếu truy cập được hộp thư, mở **Quên mật khẩu?** trong app và đặt mật khẩu mới qua link gửi đến email. Nếu mất hộp thư, tạo tài khoản mới bằng email bạn sở hữu và dùng nó để test thanh toán. Khi cần quyền quản trị, tạo hoặc sửa document `users/{UID}` đúng UID trong Firestore và đặt `role` kiểu string thành `admin`. Đăng nhập lại để kiểm tra. Dùng thêm một tài khoản user thường để thử paywall.

## Cấu hình một lần

1. Publish toàn bộ `firestore.rules` của repo trong project `videoapp-7b327`. Bản mới cho user đọc quyền xem của mình và admin đọc hóa đơn Sandbox.
2. Trong Stripe Dashboard chọn Sandbox. Tạo hai **Price** có giá lớn hơn 0, thu định kỳ mỗi **1 tháng** và **1 năm**. Dùng hai mã `price_…` tương ứng.
3. Chuẩn bị Firebase CLI đã đăng nhập bằng tài khoản Google có quyền trên project. Triển khai Cloud Functions cần project ở gói Blaze. Tạo file `functions/.env.videoapp-7b327` ở máy bạn, rồi điền:

   ```dotenv
   STRIPE_MONTH_PRICE=price_...
   STRIPE_YEAR_PRICE=price_...
   ```

4. Trong cùng Stripe Sandbox, vào **Workbench → Webhooks → Create an event destination**. Chọn **Your account**, payload **Snapshot** và sự kiện `invoice.paid` cùng `customer.subscription.deleted`. Chọn **Webhook endpoint** với URL `https://us-central1-videoapp-7b327.cloudfunctions.net/stripeSandboxWebhook`. Endpoint bắt đầu nhận sự kiện sau khi deploy. Lấy signing secret của **endpoint đó**.
5. Cài dependencies và lưu bí mật bằng CLI. CLI sẽ hỏi giá trị từng bí mật. Dùng secret key dạng `sk_test_…` và signing secret `whsec_…`. Giữ cả hai trong Secret Manager.

   ```powershell
   npm.cmd --prefix functions ci
   npx.cmd --yes firebase-tools login
   npx.cmd --yes firebase-tools projects:list
   npx.cmd --yes firebase-tools functions:secrets:set STRIPE_SANDBOX_KEY --project videoapp-7b327
   npx.cmd --yes firebase-tools functions:secrets:set STRIPE_SANDBOX_WEBHOOK_SECRET --project videoapp-7b327
   npx.cmd --yes firebase-tools deploy --only functions --project videoapp-7b327
   ```

## Chạy thử

1. Dùng admin bật Premium cho một phim có tập phát được. Đăng xuất rồi chọn đúng tập với tư cách khách. Mở gói và đăng nhập user thường chưa có quyền Stripe.
2. Chọn gói và hoàn tất Stripe Checkout bằng [thẻ thử của Stripe](https://docs.stripe.com/testing#cards). Đóng trang Stripe để trở về app hoặc mở app lại từ màn hình đa nhiệm.
3. Bấm **Kiểm tra trạng thái** nếu webhook chưa đến. Khi gói hoạt động, bấm **Xem tập N** và xác nhận đúng tập phát.
4. Mở **Quản trị → Thống kê → Đơn Premium**. Kiểm tra mã hóa đơn cùng số tiền khớp Stripe Sandbox. Gửi lại cùng webhook từ Workbench rồi kiểm tra không sinh hóa đơn trùng.
5. Với một user test khác, thử hủy checkout hoặc dùng thẻ test bị từ chối. Tài khoản vẫn bị chặn ở tập Premium.
6. Với gói đang hoạt động, mở **Tài khoản → Premium → Tắt tự gia hạn**. Kiểm tra Stripe đã lên lịch hủy cuối kỳ và app vẫn mở được tập Premium.
7. Tại cùng màn hình, bấm **⋮ → Hủy ngay · Sandbox** rồi xác nhận. Kiểm tra gói trong Stripe đã hủy và lần mở tập Premium tiếp theo bị chặn. Thao tác thử này không hoàn tiền hay tạo hóa đơn cuối. Thử mua lại bằng gói còn lại.

Nếu từng triển khai bản trước, chạy lại `firebase deploy --only functions --project videoapp-7b327` để thêm endpoint `stripeSandboxCancel`. Giữ webhook `customer.subscription.deleted` để đồng bộ khi kỳ kết thúc.

App cấp quyền theo cuối kỳ đã trả tiền. Hóa đơn gia hạn thành công kéo dài quyền và sự kiện kết thúc gói thu hồi quyền. Bước này chưa có Customer Portal, tự mở lại app bằng App Link hoặc xử lý hoàn tiền. Các đơn tự xác nhận cũ vẫn lưu trong Firestore, còn quyền phát và báo cáo mới lấy dữ liệu Stripe Sandbox riêng. Chỉ dùng nguồn phim demo vì URL media hiện vẫn nằm trong catalog công khai.
