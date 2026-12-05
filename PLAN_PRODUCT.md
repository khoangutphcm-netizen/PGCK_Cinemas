# PCGK Cinema — kế hoạch mở rộng sản phẩm

Cập nhật 04/12/2026. Bản nộp dùng **hai Stripe Payment Links thử nghiệm** đã có trong cấu hình Android. Mục 1 ghi thứ tự triển khai đã cập nhật. Các mục về webhook, đối soát và thu tiền thật mô tả phạm vi mở rộng sau bản nộp.

## 1. Thứ tự triển khai và tiêu chí nghiệm thu

| Ưu tiên | Việc triển khai | Kiểm tra đạt |
|---|---|---|
| 1 | Firebase và luồng xem. Xác nhận Rules đã Publish cho `videoapp-7b327`. Rà guest, user, admin, màn welcome/đăng nhập/quên mật khẩu và trạng thái lỗi. Dùng ID phim/tập ổn định cho xem tiếp, hỗ trợ đọc tiến độ cũ, lưu đích khi qua đăng nhập. | Khách phát phim miễn phí. User xem tiếp đúng tập và vị trí, kể cả khi đổi số tập. Kiểm tra tải lại app, mất mạng, PiP, xem sau, lịch sử, đổi like/dislike, comment và cách admin thấy số liệu tương ứng. |
| 2 | Phổ biến tự động và ghim thủ công theo quy tắc bên dưới. | Tối đa 10 phim, giữ phim ghim, mỗi ID có tối đa một đợt tự lên bảng. Guest và user thấy cùng danh sách trên Trang chủ. |
| 3 | Stripe cho bản nộp. Kiểm tra giá và chu kỳ của hai link test, mở trình duyệt từ gói tháng/năm; khi quay lại thủ công, giữ ngữ cảnh phim/tập. Nếu cần tự quay lại, cấu hình trang xác nhận HTTPS và đường mở app. | Chọn đúng gói → Stripe hiện đúng giá/chu kỳ → thử thanh toán → quay về app bằng thao tác Back hoặc luồng mở app đã cấu hình. UI chỉ báo đã mở checkout hoặc có xác nhận từ nguồn tin cậy. Không ghi doanh thu hoặc cấp Premium từ URL quay về. |
| 4 | Admin. Hoàn thiện thêm/sửa/xóa phim, tập, phụ đề và trạng thái phát hành. Sửa/xóa thể loại bằng cập nhật có phạm vi, bảo toàn các trường phim và xử lý liên kết còn dùng. Rà thống kê view/like/top tháng, năm, thể loại. Lên luồng quản trị Auth với máy chủ có quyền, gồm khóa/mở khóa và xử lý phiên; phân quyền và nhật ký cho thao tác quản trị. | Đổi tên/tháo thể loại giữ nguyên dữ liệu phim. Thống kê khớp bộ dữ liệu kiểm thử và kỳ đã chọn. User thường không thể sửa catalog, tự cấp quyền hay thao tác Auth của người khác. |
| 5 | UX khám phá và chia sẻ. Chia sẻ trang chi tiết qua link HTTPS, Android Sharesheet và QR cùng URL. Thêm sao chép link, trang web dự phòng, mở đúng phim bằng App Links và gợi ý phim theo thể loại. | Quét QR sang thiết bị khác, thử khi có/chưa có app, phim đã gỡ và phim Premium. Luồng chia sẻ vẫn qua kiểm tra quyền khi phát. |
| 6 | Tải xuống và offline sau cùng. Dùng bộ tải phù hợp với nguồn ExoPlayer và Room để lưu metadata, trạng thái, tiến độ. Bắt đầu với nguồn miễn phí được phép tải. | Tải rồi bật chế độ máy bay và phát lại được; thử tải gián đoạn, thiếu bộ nhớ, thử lại và xóa file. |
| Sau bản nộp | Nếu mở rộng thanh toán, triển khai xác minh Stripe ở máy chủ, cấp/thu hồi quyền, hủy cuối kỳ/ngay theo phạm vi phù hợp, lịch sử hóa đơn và đối soát. Xem xét API metadata sau khi luồng xem và admin ổn định. | Webhook gửi lặp chỉ tạo một hóa đơn, quyền gắn đúng UID và phân biệt dữ liệu thử nghiệm với tiền thực nhận. |

### Phổ biến tự động

Trang chủ ghép phim ghim từ cờ `isPopular` có sẵn và phim tự động từ `popular/current`. Tác vụ trong `functions/refresh-popular.js` dùng Firebase Admin SDK. Backend Vercel hiện có gọi tác vụ từ `/cron/popular` với lịch `0 17 * * *` UTC, tương ứng khung 00:00–00:59 giờ Việt Nam trên Hobby.

Để bật lịch trên Vercel, thêm một chuỗi ngẫu nhiên riêng làm biến `CRON_SECRET` cho **Production** rồi deploy commit chứa `functions/vercel.json`. Có thể tạo chuỗi trên máy bằng `node -e "console.log(require('node:crypto').randomBytes(32).toString('hex'))"`. Dùng cùng chuỗi làm Bearer token nếu muốn chạy `/cron/popular` ngay. Một lần chạy thành công trả `ok: true` cùng số phim tự lên và số phim ghim. Có thể kiểm tra `popular/current.refreshedAt` trong Firestore và nhật ký Cron Jobs trên Vercel. Phim cần lượt xem hợp lệ trong 7 ngày gần nhất để được tự chọn.

1. **Sức chứa.** Tối đa **10 phim** trên toàn danh sách, gồm ghim tay và phim tự động. Phim ghim xếp trước, theo thứ tự mới cập nhật của danh mục. Mỗi ID chỉ chiếm một ô. Ghim phim đang có mặt chuyển ô đó thành ghim tay. Nếu đang đủ 10, phim ghim mới thay phim tự động xếp cuối. Nếu đủ 10 ghim, admin phải bỏ một ghim trước khi thêm.
2. **Tiêu chí tự động.** Mỗi ngày kiểm tra phim đang phát hành dựa trên lượt xem hợp lệ trong 7 ngày gần nhất. Tối thiểu một lượt. Trường hợp bằng điểm, ưu tiên lượt xem hợp lệ gần nhất rồi dùng ID để ổn định thứ tự. Giữ phim tự động tối đa 7 ngày kể từ lần được chọn, hoặc rút sớm nếu phim bị gỡ hay bị thay bởi ghim. Chỉ châm thêm vào ô trống sau khi xử lý hết hạn và ghim. Khi chưa đủ ứng viên thì hiển thị ít hơn 10; ẩn khu vực nếu danh sách rỗng. Nguồn hiện tại chỉ ghi lượt của user đăng nhập đã xem khoảng 30 giây, giới hạn một lượt/phim/ngày cho mỗi tài khoản.
3. **Chỉ tự lên một lần.** Khi phim thực sự vào danh sách tự động, lưu `firstAutoFeaturedAt` theo ID ổn định cùng lần ghi danh sách. Xóa phim khỏi danh sách, bỏ ghim, sửa nội dung hoặc làm mới lại đều giữ mốc này. Nếu đã từng tự lên, phim chỉ quay lại khi admin ghim. Ghim thủ công trước lần tự lên vẫn để phim đủ điều kiện sau khi bỏ ghim. Nếu bỏ ghim một phim từng tự lên, phim rời khu vực khi lần cập nhật kế tiếp áp dụng quy tắc.
4. **Firestore và lịch làm mới.** Android đọc danh sách đã xuất bản và hiển thị phim còn hạn theo ID trong catalog mỗi lần vào Trang chủ. Tác vụ đọc `viewEvents` theo khoảng thời gian, rồi kiểm tra catalog và ghi danh sách cùng lịch sử trong một giao dịch Firestore. Vercel dùng thông tin xác thực Firebase Admin đã cấu hình cho Stripe. Tác vụ này chạy độc lập với Cloud Functions.
5. **Ca kiểm thử.** Có 12 ứng viên thì lấy tối đa 10, đủ 10 ghim thì chặn ghim thứ 11, ghim phim đang tự lên thì không tạo bản sao, phim hết hạn không tự quay lại, ghim lại thủ công vẫn được, phim bị gỡ biến mất khỏi Trang chủ, và hai tác vụ chạy trùng không ghi đè thay đổi ghim vừa lưu. Đo số lượt đọc trên tập dữ liệu thử để chọn nhịp cập nhật phù hợp với ngân sách Firebase.

## 2. Kiểm tra trước khi phát hành

- [ ] Publish `firestore.rules` cho project `videoapp-7b327`. Trạng thái cloud chưa xác minh. Kiểm tra guest đọc danh mục, user ghi hồ sơ/lịch sử và admin quản lý phim.
- [ ] Kiểm thử xuyên suốt phim miễn phí và Premium trên thiết bị với khách, user thường, user có gói và admin. Kiểm tra lỗi mạng, tài khoản hết gói, dữ liệu phim cũ và khả năng khôi phục màn hình.
- [ ] Giữ phim/tập đang chọn qua đăng nhập, mở gói và xác nhận. Cho phép quay lại đúng tập hoặc tiếp tục xem sau khi quyền đã có hiệu lực.
- [ ] Khi Firestore lỗi, phân biệt lỗi mạng với thiếu quyền và phim đã gỡ. Có nút thử lại. Với phim miễn phí, cân nhắc dùng thông tin đã tải nếu chính sách cho phép; quyền Premium vẫn do backend quyết định.
- [ ] Trước khi bật tiền thật, chuyển URL tập Premium sang dữ liệu riêng; rà và thay link công khai cũ nếu chúng còn truy cập được. Backend cấp URL có hạn sau khi xác minh quyền; trailer và metadata chia sẻ vẫn công khai.

## 3. Tiền đi đâu và app lưu gì

**Bản nộp:** Trang Stripe mở từ Payment Link tháng/năm. Giao dịch thử được xem trong Stripe Dashboard. QR phim mở chi tiết phim, checkout mở bằng nút Mua gói. Các mục backend dưới đây dùng khi mở rộng sang xác minh trong app.

**Nếu dùng Stripe live sau này:** thanh toán được ghi vào số dư Stripe của đơn vị bán đủ điều kiện, rồi Stripe chi trả về tài khoản ngân hàng đã xác minh. Chủ tài khoản Stripe nhận tiền. Vai trò Firebase admin không quyết định nơi nhận tiền. Việt Nam hiện chưa có trong danh sách Stripe hỗ trợ mở tài khoản nhận thanh toán trực tiếp. Nếu đơn vị bán đặt tại Việt Nam, cần chốt phương án live riêng. Gói nội dung số bán trong app phân phối qua Google Play thường phải dùng Play Billing, trừ ngoại lệ/chương trình áp dụng. Xác minh lại các điều kiện trước khi phát hành.

| Nơi lưu | Nội dung |
|---|---|
| Nhà cung cấp thanh toán / ngân hàng | Giao dịch thanh toán, báo cáo phí/hoàn tiền/chi trả và số tiền thực nhận trên sao kê. |
| Backend / Firestore riêng | Đơn, UID, gói, nguồn giới thiệu phim nếu có, mã giao dịch nhà cung cấp, số tiền theo đơn vị nhỏ nhất và tiền tệ, trạng thái, mốc thời gian, tham chiếu khoản hoàn/đợt chi trả. Token xác minh giữ ở phía máy chủ. |
| Bản ghi quyền xem | UID, nguồn cấp quyền, gói, hiệu lực và thời điểm hết hạn do backend kiểm soát. |
| Dashboard admin | Tổng bán đã xác minh, phí/thuế/điều chỉnh nếu có trong báo cáo, hoàn tiền, số chờ chi trả và số đã đối soát. Tách hẳn dữ liệu demo. Không lưu số thẻ, PIN, OTP hoặc dữ liệu đăng nhập ngân hàng. |

- [ ] Backend xác minh Firebase ID token, ánh xạ UID sang Stripe Customer, tự chọn Stripe Price ID tháng/năm từ cấu hình và tạo Checkout Session ở chế độ subscription. Dùng idempotency cho yêu cầu tạo session. Khi người dùng bấm lại, ưu tiên tiếp tục session còn mở, hoặc chuyển sang quản lý gói nếu đã có gói hoạt động.
- [ ] Webhook HTTPS xác minh chữ ký trên raw body. Dùng `invoice.paid` để ghi hóa đơn và cấp quyền sau khi xác minh gói/UID, `invoice.payment_failed` để báo lỗi gia hạn, và `customer.subscription.updated/deleted` để đồng bộ hủy/hết hạn. Checkout quay về hoặc sự kiện hoàn tất session chỉ giúp cập nhật UI. Tách mã session, mã hóa đơn và thời hạn quyền xem.
- [ ] Ghi nhật ký theo Stripe Event ID, dùng Invoice ID duy nhất cho mỗi kỳ và tra trạng thái Stripe khi có sự kiện đến sai thứ tự. Nếu người dùng đóng app trước khi webhook đến, webhook vẫn xử lý. Lần mở lại app đọc trạng thái theo UID. Quyền Stripe chỉ do backend ghi.
- [ ] Tách dữ liệu Stripe Sandbox khỏi dữ liệu tự xác nhận hiện tại và dữ liệu live. Tắt nút tự xác nhận trong bản Stripe. Không dùng các đơn `simulation: true` làm bằng chứng đã thanh toán Stripe.
- [ ] Tách trạng thái đơn, quyền xem và chi trả. Hủy tự gia hạn vẫn có thể xem đến hết kỳ; hết hạn, thu hồi, hoàn tiền và thanh toán lỗi xử lý theo trạng thái từ nhà cung cấp.
- [ ] Admin nội dung có quyền đánh dấu phim; vai trò tài chính có quyền xem/xuất báo cáo. Ghi nhật ký thay đổi quản trị. Mọi khoản thực nhận phải có nguồn đối chiếu từ báo cáo nhà cung cấp và sao kê.
- [ ] Trước khi ra mắt, xác nhận quyền khai thác nội dung, chủ thể nhận tiền, giá/kỳ, quy trình hỗ trợ/hoàn tiền và nghĩa vụ theo thị trường phát hành. Kiểm thử bằng môi trường thử nghiệm của nhà cung cấp trước.

### Hành trình mua và quay lại phim

1. Chọn phim/tập Premium. Lưu đích điều hướng bằng ID phim và ID tập. Nếu chưa đăng nhập, quay lại lựa chọn đó sau đăng nhập hoặc đăng ký. Gắn yêu cầu thanh toán với UID sau đăng nhập.
2. Hiện giá, chu kỳ và thông tin tự gia hạn. User chọn gói, backend tạo session, app mở trang Stripe Checkout trong trình duyệt.
3. Sau checkout, HTTPS App Link đưa người dùng trở lại; mở app thủ công cũng xem được trạng thái. Kiểm tra UID của đơn. Nếu khác tài khoản, hướng dẫn đổi lại đúng tài khoản và không hiện chi tiết đơn của người khác.
4. Chờ webhook thì hiện “Đang xác nhận” với nút thử lại. Hủy hoặc hết phiên thì về phim/gói và cho tạo phiên mới; khi mở lại app, kiểm tra nếu giao dịch đã thành công trước đó. Không tự tạo session mới khi chưa biết trạng thái cũ.
5. Khi quyền có hiệu lực, mở đúng tập nếu tập còn phát hành. Backend kiểm tra quyền trước khi cấp nguồn. Nếu phim/tập đã bị gỡ, giữ quyền gói và đưa user về danh mục Premium.
6. Tại mục Gói của tôi, xem ngày hết hạn, trạng thái và hóa đơn. Backend mở Stripe Customer Portal đúng tài khoản để sửa phương thức thanh toán hoặc hủy tự gia hạn. Hủy cuối kỳ vẫn xem đến hết kỳ. Với MVP, khi gia hạn thất bại, quyền chỉ kéo dài đến hết kỳ đã thanh toán. Trước khi hỗ trợ hoàn tiền, chốt chính sách thu hồi và xử lý riêng trạng thái hoàn tiền với trạng thái đăng ký.

## 4. Use case để chạy thử

| Vai trò và mục tiêu | Luồng chính | Ngoại lệ đạt yêu cầu |
|---|---|---|
| Khách xem phim miễn phí | Mở app → tìm/lọc hoặc mở link → chi tiết → phát | Mất mạng, link sai, phim đã gỡ và nguồn phát hỏng có thông báo riêng. Không yêu cầu đăng nhập để xem phim miễn phí. |
| User trở lại tập đang xem | Tủ phim/chi tiết → tiếp tục đúng tập/đúng vị trí | Tập bị đổi hoặc gỡ có giải thích và đường về danh sách tập. |
| Khách xem phim Premium | Chọn tập → thấy lý do khóa và giá gói → đăng nhập → tiếp tục đúng phim/tập | Hủy đăng nhập hoặc mua thì quay về đúng chi tiết, giữ ngữ cảnh. |
| User mua rồi xem | Chọn tháng/năm → thanh toán → chờ xác minh → mở lại đúng tập | Giao dịch pending/lỗi không cấp quyền; callback lặp không ghi thêm doanh thu; đổi thiết bị có thể phục hồi quyền sau đăng nhập. |
| User quản lý gói | Xem trạng thái, ngày hết hạn, gia hạn và đường vào quản lý gói | Hủy gia hạn, hoàn tiền, thu hồi, hết hạn, mất mạng đều hiển thị đúng. |
| Admin chuẩn bị phim bán | Thêm phim/tập → bật Premium → xem thử → xác minh tài khoản thường bị chặn trước khi mua | Chặn phát hành khi thiếu nguồn phát hoặc chưa cấu hình nguồn Premium riêng. |
| Admin/tài chính đối soát | Lọc đơn theo kỳ/trạng thái → so với báo cáo chi trả và sao kê | Có hoàn/điều chỉnh, khác kỳ, chênh lệch hoặc giao dịch lặp. Chỉ đánh dấu đã đối soát khi có bằng chứng. |
| Người nhận link/QR phim | Quét hoặc bấm link → mở đúng chi tiết | Chưa cài app thì tới trang web dự phòng. Tập Premium vẫn kiểm tra quyền khi phát. |
| User đóng app giữa checkout | Mở lại → ứng dụng tìm đơn và quyền theo UID → tiếp tục phim | Webhook đến trước/sau khi app quay về đều hoạt động; không cấp quyền cho tài khoản khác hoặc ghi trùng. |
| Admin biên tập và quản lý tài khoản | Đổi/xóa thể loại, quản lý phim/tập, tạo/sửa/khóa/mở khóa user | Xóa thể loại không ghi đè phim; lỗi ghi không báo thành công; backend Auth kiểm tra vai trò và xử lý quyền của phiên đang hoạt động. |
| User xem khi mất mạng | Chọn nguồn cho phép tải → lưu video, thumbnail và metadata trong Room → mở khu tải xuống → phát local | Có tiến độ, nút thử lại, xóa file, thông báo thiếu dung lượng. Làm nội dung miễn phí trước, loại trừ Premium khỏi luồng tải đến khi có chính sách bản quyền và quyền offline. |

## 5. UX/UI và API ngoài

- **Chia sẻ phim:** nút hiện tại chia sẻ URL trailer. Thay bằng URL HTTPS ổn định kiểu `/movie/{id}` và Android App Links có xác minh domain. Thêm sao chép link, Android Sharesheet và QR chứa cùng URL; trang web dự phòng hiện poster, mô tả, nút mở/cài app. Link/QR không chứa URL stream, UID, token hoặc mã đơn. Kiểm tra đã/chưa cài, đăng nhập/chưa đăng nhập, phim đã gỡ.
- **Chi tiết và player:** cho thấy phim miễn phí/Premium, nút xem hoặc xem tiếp, chọn tập, chọn gói và quay lại tập. Thêm màn hình loading, rỗng, lỗi và thử lại rõ ràng.
- **Màn hình gói:** hiện giá, kỳ, thời hạn, trạng thái và điều kiện gia hạn trước khi mua. Sau khi xác minh có nút quay lại tập. Dashboard admin tách đơn, quyền xem và đợt chi trả.
- **API ngoài:** ưu tiên Stripe Checkout/Billing Sandbox. Giữ Cloudinary cho poster và các nguồn công khai; xác minh cơ chế nguồn riêng cho Premium trước khi sử dụng. Sau đó đánh giá API metadata phim cho tra cứu khi admin nhập liệu. Kiểm tra điều khoản, ghi nguồn, giá/quota và quyền dùng thương mại trước khi chọn; cache kết quả, cho nhập tay khi API không sẵn sàng. Giữ thông tin truy cập nhạy cảm ở backend.
- **Đo luồng mua:** có thể ghi số lần mở phim → xem màn gói → giao dịch được xác minh, theo phim nguồn. Tách lượt xem khách/đăng nhập nếu bổ sung đo khách. Không coi đơn demo là chuyển đổi thật.

## 6. Đối chiếu app streaming và khoảng trống

| Tham chiếu | PCGK Cinema hiện tại | Bắt đầu từ đâu |
|---|---|---|
| Netflix có Continue Watching và lịch sử theo hồ sơ | Có Tủ phim, xem tiếp, lịch sử theo tài khoản. Đổi số tập có thể làm mất liên kết với tiến độ cũ vì đang dùng số tập trong khóa. | Dùng ID tập bất biến, kiểm tra quay lại đúng vị trí, hiển thị rõ tập bị gỡ; một hồ sơ/tài khoản đủ cho MVP. |
| Netflix có quản lý kỳ thanh toán và tiếp tục xem đến cuối kỳ khi hủy | Có trạng thái gói mô phỏng. Chưa có vòng đời hóa đơn, webhook, khôi phục sau khi đổi máy hoặc quản lý gói qua Stripe. | Thêm checkout, xác minh hóa đơn, trạng thái xác nhận đang chờ, Portal và kiểm thử hủy/gia hạn. |
| Disney+ có thư viện tải xuống, phát local, xóa file và điều kiện tải | App mới tải file sơ bộ, chưa có Room và màn tải xuống. | Hoàn thành luồng offline của đề tài với một nguồn hợp lệ. |
| Hành trình khám phá và chia sẻ của một app streaming | Có tìm không dấu, lọc thể loại, mới/nổi bật và nút gửi trailer. Chưa có link chi tiết, QR phim, web fallback hoặc phim tương tự. | Ưu tiên link/QR đúng phim. Phim tương tự theo thể loại có thể bổ sung sau. Comment và hồ sơ gia đình là mở rộng. |

Các lỗi từ kiểm tra mã cần đưa vào công việc ổn định demo:

- `PremiumAccess` hiện dùng cùng hộp thoại “Xem gói” cho cả lỗi đọc Firestore và phim đã gỡ. Tách rõ lỗi kỹ thuật và trạng thái chưa mua. Với phim free, cân nhắc giảm lần đọc bắt buộc.
- `AuthScreen` về trang chính sau đăng nhập; checkout mô phỏng cũng không mang ID phim/tập. Cần giữ đích điều hướng qua đăng nhập, qua trình duyệt và khi Android tạo lại màn hình. `MovieDetailBottomSheetDialog` hiện nhận Video qua constructor, nên cần khôi phục bằng arguments chứa ID.
- URL tập Premium còn trong catalog đọc công khai. Khi tách nguồn, rà dữ liệu lịch sử, xem sau và mọi bản sao metadata liên quan. Màn tải hiện sơ bộ không dùng cho nguồn Premium.
- Admin còn thiếu đổi tên thể loại an toàn, đầy đủ thao tác tài khoản Auth, và xóa thể loại hiện có đường ghi đè dữ liệu phim cũ. Giữ các mục này trong phạm vi cuối kỳ. PiP, upload và lưu tiến độ có mã nguồn, cần thử thực tế với Firebase sau Publish.

## 7. Mốc mở rộng thanh toán và phát hành

1. **Firebase + hành trình xem:** Publish Rules cho đúng project, thử guest/user/admin, phân biệt lỗi và lưu ngữ cảnh phim/tập.
2. **Phạm vi cuối kỳ:** theo dõi riêng quản trị tài khoản Auth, sửa/xóa danh mục an toàn và offline/Room theo đề tài. Các mục này vẫn mở.
3. **Xác minh Stripe trong app:** sau khi mở rộng backend, kiểm tra khách đang ở đúng tập → đăng nhập → mua bằng thẻ thử → webhook xác nhận → app mở tập → admin thấy một hóa đơn Sandbox. Kiểm tra thêm từ chối, hủy, webhook lặp và đổi tài khoản.
4. **UX mở rộng:** share link/QR phim, trang dự phòng, Tủ phim và trạng thái lỗi. Có thể làm song song với việc chuẩn bị Stripe Dashboard.
5. **Thu tiền thật:** chốt kênh, chủ thể nhận tiền hợp lệ, quyền khai thác nội dung và chính sách hoàn tiền. Bảo vệ media, kiểm thử giao dịch, hoàn tiền và đối chiếu ít nhất một đợt chi trả thực tế trước khi xác nhận vận hành đường tiền.

Tài liệu tham chiếu:

- [Chính sách thanh toán Google Play](https://support.google.com/googleplay/android-developer/answer/9858738?hl=en)
- [Stripe Sandbox](https://docs.stripe.com/testing-use-cases)
- [Stripe webhook cho gói đăng ký](https://docs.stripe.com/billing/subscriptions/webhooks)
- [Stripe Customer Portal](https://docs.stripe.com/customer-management)
- [Stripe Payouts](https://docs.stripe.com/payouts)
- [Quốc gia Stripe hỗ trợ](https://stripe.com/global)
- [Xác minh Android App Links](https://developer.android.com/training/app-links/verify-applinks)
- [Netflix Continue Watching](https://help.netflix.com/en/node/115312)
- [Netflix kỳ thanh toán](https://help.netflix.com/en/node/54896)
- [Disney+ tải và phát offline](https://help.disneyplus.com/article/disneyplus-downloads)
