# Review quyền, bảo mật và hiệu năng — 2026-10-03

Đã kiểm tra source Kotlin/Compose, manifest **release đã merge**, cấu hình backup, listener, lưu trữ Room/DataStore, export và các truy vấn. Đã gia cố các điểm nhỏ có thể sửa mà không đổi mô hình lưu trữ. Chưa phát hiện đường truyền dữ liệu ra mạng trong code được rà soát; đây không phải chứng nhận bảo mật hay kiểm toán dependency CVE đầy đủ.

## Quyền và bề mặt truy cập

| Hạng mục | Kết quả |
|---|---|
| Quyền nguy hiểm | Manifest release không yêu cầu SMS, contacts, location, microphone, camera, storage, Accessibility hoặc Internet. Không cần POST_NOTIFICATIONS để đọc thông báo qua listener. |
| Notification access | Người dùng cấp riêng trong Android Settings. Android cấp khả năng truy cập rộng; filter package trong app mới giới hạn dữ liệu được lưu. Đã giải thích điều này trong màn hình thiết lập. |
| Listener | `AndroidManifest.xml:15` khai báo service không exported và có BIND_NOTIFICATION_LISTENER_SERVICE. SourceDetector so khớp package chính xác, không dựa vào nội dung để tin nguồn. MoMo chỉ chấp nhận package cố định; TPBank/VIB do người dùng xác nhận. Chưa xác minh chứng thư ký của ứng dụng nguồn. |
| Activity | MainActivity exported để launcher mở app; không xử lý dữ liệu nhập từ Intent hoặc deep link. |
| Thành phần thư viện | Room service và Startup provider không exported. ProfileInstallReceiver exported nhưng được bảo vệ bằng quyền hệ thống DUMP. Quyền receiver do AndroidX tạo có mức signature. |
| Backup | allowBackup=false và XML loại tất cả các domain dữ liệu khỏi cloud backup/device transfer. Cần kiểm tra hành vi OEM khi chuyển máy. |
| Export | Storage Access Framework cho người dùng chọn nơi lưu, không yêu cầu quyền bộ nhớ rộng. CSV không xuất raw/account identifier, có escaping và chống công thức bảng tính. Mô tả do người dùng nhập vẫn có thể chứa tên/thông tin cá nhân. |

Theo [NotificationListenerService](https://developer.android.com/reference/android/service/notification/NotificationListenerService), callback Android mới chạy trên main thread; đường callback hiện lọc nguồn trước khi trích nội dung và đẩy lưu dữ liệu sang IO. Backup được đối chiếu với [Auto Backup](https://developer.android.com/identity/data/autobackup).

## Các thay đổi đã thực hiện

1. **S-01 — Ảnh snapshot giao dịch trong Recent Apps (trung bình, đã giảm rủi ro).** `MainActivity.kt:22` gọi setRecentsScreenshotEnabled(false), API 33 phù hợp minSdk. Kiểm tra trên Pixel 7 bằng mở app → Home → Recent Apps: snapshot không có nội dung giao dịch. Chuyển trực tiếp từ app đang hiển thị sang overview vẫn có thể có live surface trong animation; đây không phải chặn screenshot/recording. [API Android](https://developer.android.com/reference/android/app/Activity#setRecentsScreenshotEnabled(boolean)).
2. **S-02 — Lọc thông báo xác thực chưa bao phủ dạng không dấu/NFD (trung bình, đã cải thiện).** `CapturePolicy.kt:8` chuẩn hóa Unicode, bỏ dấu và nhận thêm authentication/security code/passcode. Kiểm thử cả text, subText, textLines. Bộ lọc dựa trên từ khóa không chứng minh loại được mọi OTP/mật khẩu trong ngôn ngữ/định dạng mới; có thể loại nhầm thông báo chứa từ khóa.
3. **P-01 — Nội dung đầu vào không có giới hạn (trung bình, đã giảm rủi ro).** `CapturePolicy.kt:5` giới hạn tổng 65.536 ký tự UTF-16, 100 textLines và độ dài metadata. Listener kiểm tra trước khi tạo coroutine lưu; repository cũng kiểm tra trước hash/redaction/ghi Room. Đầu vào vượt giới hạn bị từ chối toàn bộ, không cắt rồi đoán giao dịch; listener báo người dùng kiểm tra ứng dụng nguồn. Giới hạn này không làm sạch các bản ghi cũ và không giới hạn số coroutine đang chờ.
4. **S-03 — Cleartext network policy (thấp, đã gia cố).** `AndroidManifest.xml:7` tắt usesCleartextTraffic. Hiện app không có quyền Internet; thay đổi này là lớp phòng vệ nếu dependency/quyền thay đổi về sau.

## Các điểm còn lại, theo ưu tiên

| ID / Mức | Bằng chứng và ảnh hưởng | Hướng xử lý |
|---|---|---|
| S-04 / Trung bình | `AutoLedgerApplication.kt:18` mở Room SQLite thường; `MainActivity.kt:19` không có khóa app. Sandbox/khóa máy bảo vệ dữ liệu trong điều kiện bình thường nhưng người dùng có máy đã mở khóa có thể mở app; dữ liệu trích từ debug/root không được mã hóa riêng. | Ưu tiên khóa bằng xác thực thiết bị/biometric; thiết kế mã hóa bằng Keystore và migration/recovery có kiểm thử trước khi thay storage. Bản debug chỉ dùng phát triển; release chưa ký. |
| S-05 / Trung bình | SelectionContainer trong màn hình raw/detail cho phép copy dữ liệu; app chưa chặn screenshot/recording. MoMo sanitizer là best effort, TPBank/VIB raw giữ nguyên. CSV/mô tả vẫn có thể chứa thông tin cá nhân. | Cân nhắc tùy chọn bảo vệ màn hình bằng FLAG_SECURE, đánh dấu clipboard nhạy cảm khi có nút copy riêng; tiếp tục nhắc kiểm tra/redact trước chia sẻ. |
| P-02 / Trung bình | `TransactionNotificationListener.kt:78` tạo coroutine riêng cho từng callback; mutex trong repository tuần tự hóa parse nhưng số tác vụ chờ chưa giới hạn. Flood từ nguồn được bật có thể tăng RAM/độ trễ. | Đo burst trên thiết bị, thiết kế hàng đợi có backpressure và ghi raw bền vững trước parse; không dùng DROP_OLDEST làm mất giao dịch âm thầm. |
| P-03 / Thấp | `AutoLedgerDatabase.kt:17` tra lineage theo package/key/postTime chưa có index ghép riêng; review/history dùng OFFSET, các điều kiện filter tùy chọn có thể giảm khả năng tận dụng index. | Dùng EXPLAIN QUERY PLAN với 10k/100k bản ghi, thêm index/migration khi có bằng chứng; cân nhắc keyset pagination cho trang sâu. |
| P-04 / Thấp | Debug/raw tải tối đa 100 bản ghi đầy đủ; detail tối đa 100 evidence rồi đọc từng raw. Bounded nhưng thông báo dài có thể gây cấp phát nhiều bộ nhớ. | Projection preview cho danh sách và lazy-load nội dung gốc; benchmark worst-case trước khi mở rộng. |
| S-06 / Thấp | Thời hạn raw mặc định vô hạn, cleanup thủ công; app không có lịch dọn nền. | Giải thích retention rõ ràng; nếu thêm tự dọn cần giữ evidence/override và chính sách do người dùng chọn. |

Không ghi log raw/tài khoản/OTP trong code production được rà soát. Truy vấn Room dùng tham số, không nối SQL từ input. Không thấy WebView, server, analytics, destructive migration hoặc allowMainThreadQueries. Các điểm S-04/S-05 là thiếu lớp bảo vệ bổ sung, không phải bằng chứng app khác không có đặc quyền đọc được sandbox.

## Hiệu năng và kiểm thử

- Local: **86 tests, 0 failures, 0 errors**; gồm 2 regression tests mới cho bộ lọc xác thực/giới hạn đầu vào.
- Pixel 7 API 33: **38 instrumentation tests pass**, chạy lại với APK cập nhật. Test UI dùng fixture giả lập qua repository; không chứng minh nhận noti thật từ bank/MoMo.
- `--offline test lint assembleDebug assembleDebugAndroidTest assembleRelease` thành công. Lint: **0 errors, 14 dependency warnings**. Chưa có vulnerability scan online đầy đủ; cảnh báo phiên bản không đồng nghĩa CVE.
- Một lần đo trên emulator, in-memory Room, 2.000 bản ghi giả lập: history 50 dòng **1,71 ms**, aggregate **1,56 ms**, export batch tối đa 500. Artifact: `app/build/reports/performance/device-reads.json`. Chưa đo percentile, database trên disk lớn, throughput listener, pin, jank hay heap leak.
- Snapshot bộ nhớ debug lúc mở app: PSS khoảng **80 MiB**, RSS khoảng **158 MiB**. Đây là một mẫu, không phải giới hạn RAM hoặc kết luận leak. Một lần am start -W dưới tải Gradle ghi WARM 3.765 ms; lần khác 588 ms. Không coi đây là cold-start benchmark hoặc số liệu release.
- Artifact Recent Apps: `app/build/reports/device-acceptance/recents-private.png`. Runner: `security-instrumentation.txt` cùng thư mục.

Tiếp tục acceptance trên máy thật: thu hồi quyền, reconnect, screen-off/reboot/OEM, burst notifications, storage failure và document-provider cancellation. Chưa thay đổi quyền nguồn hoặc bật thu dữ liệu ngân hàng trong quá trình kiểm thử.
