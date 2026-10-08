# Rà soát logic, hiệu năng và pin — 2026-10-05

Phạm vi: listener/capture queue, deduplication và recovery, Room/repository, cleanup, báo cáo/lịch sử, gợi ý chuyển khoản, export và vòng đời quan sát Compose. Các sửa đổi dưới đây đã được triển khai. Không thêm backend hoặc suy đoán định dạng ngân hàng.

| Mức độ | Phát hiện | Sửa đổi / bằng chứng |
| --- | --- | --- |
| Cao | Flow giao dịch gần đây không bắt lỗi đọc Room; lỗi có thể đi ra coroutine của ViewModel và làm ứng dụng văng. Lịch sử biến lỗi thành danh sách rỗng nên dễ bị hiểu là không có dữ liệu. | Các danh sách dùng trạng thái loading/ready/error và có nút Thử lại để đăng ký lại truy vấn. Dashboard, lịch sử, inbox và mẫu thông báo không hiển thị trạng thái trống như dữ liệu hợp lệ khi đọc lỗi. Kiểm thử UI gây lỗi đọc rồi khôi phục storage; lịch sử và báo cáo phục hồi mà không đổi tháng. |
| Trung bình | Callback/reconnect trùng thử INSERT OR IGNORE, tạo thêm công việc ghi và invalidation; nhánh trùng còn đọc đầy đủ entity. | Tra cứu ID qua unique index trong intake mutex trước khi sanitize/tạo entity/INSERT. Giữ epoch check, thay đổi revision vẫn lưu và fallback xung đột insert vẫn an toàn. SQL trigger xác nhận 21 callback giống nhau chỉ có 1 lần thử INSERT; revision mới có lần INSERT thứ hai. |
| Trung bình | Cleanup mở transaction cho từng mẫu, đọc và cập nhật toàn bộ transaction entity nhiều lần. | Xóa tối đa 100 raw/lô trong một transaction, lấy các transaction bị ảnh hưởng và cập nhật rawText từ evidence còn lại bằng SQL. Chụp max raw ID ở đầu để sự kiện mới không kéo dài tác vụ. Nhả processing mutex/yield giữa các lô, giữ cancellation và normalized history. Contract hơn 100 revision kiểm tra evidence còn lại, xóa evidence cuối và transaction không liên quan. |
| Thấp | Trừ timestamp rồi abs có thể tràn Long và nhận hai thời điểm rất xa thành gần nhau. | Math.subtractExact và cửa sổ ±120.000 ms; kiểm tra hai cực Long, thứ tự ngược và đúng/sai tại ranh giới. |

## Tính năng thêm

Nút **Thử lại** cho lỗi đọc dashboard, lịch sử, hộp kiểm tra và danh sách mẫu. Retry là hành động của người dùng, không tạo vòng lặp retry nền. Danh sách gần đây bị lỗi cũng có thể thử lại. Các bộ lọc và tháng được giữ.

## Hiệu năng và pin

- Listener hiện có một capture worker với queue giới hạn 128 và một pending worker. Queue đầy báo lỗi rõ ràng; đây không phải cam kết không mất thông báo chưa commit. Không eviction sự kiện đã nhận vào queue.
- Sửa duplicate capture giúp tránh ghi lại khi reconnect; cleanup giảm số transaction/invalidation từ theo từng raw sang theo lô.
- Các truy vấn UI vẫn dùng collectAsStateWithLifecycle/WhileSubscribed; không thêm polling, timer, WorkManager định kỳ hoặc wakelock. Không thêm cleanup tự động hoặc thay đổi chính sách retention của người dùng.
- Bộ đo synthetic tăng từ 2.000 lên **10.000 giao dịch**. Kiểm tra trang đầu 50 dòng, trang 190 50 dòng không trùng, aggregate toàn bộ 1.000.000 VND và export batch 500. Thời gian chỉ là evidence, không dùng làm ngưỡng test dễ phụ thuộc máy.
- Emulator API 33/in-memory Room: trang đầu **3,0408 ms**, trang 190 **2,576 ms**, aggregate **5,7938 ms**. Một lần chạy, không có baseline đối chứng; không suy ra phần trăm cải thiện. Dữ liệu/DB này không đại diện cho SQLCipher trên thiết bị thật.
- Chưa đo năng lượng tiêu thụ hoặc pin qua đêm. Cần máy thật/OEM với lịch thông báo và nền đồng nhất để so sánh. Không kết luận tiết kiệm pin bằng số phần trăm.

## Kiểm chứng

Offline: `gradlew.bat -g .gradle-local --offline test lint assembleDebug assembleDebugAndroidTest assembleRelease` (ANDROID_USER_HOME trỏ vào .android-local).

- **146 local tests**, không failure/error/skip.
- **74 native emulator tests**, `OK (74 tests)`, 58,427 giây. Bao gồm shared contracts mới cho duplicate capture và cleanup nhiều lô, cùng các kiểm thử migration/kế toán/replay/evidence hiện có.
- Debug/instrumentation/unsigned release builds thành công. Release chưa ký.
- Lint: **0 lỗi, 1 UseKtx warning** tại preference commit có kiểm tra kết quả. Không thêm suppression. Giữ kiểm tra lưu thất bại thay vì thay bằng helper không trả kết quả commit.
- Evidence: app/build/reports/device-acceptance/performance-logic-review-instrumentation.txt; app/build/reports/performance/simulated-reads.json; app/build/test-results/testDebugUnitTest; app/build/reports/lint-results-debug.xml.

## Còn cần nghiệm thu

Thông báo ngân hàng thật/các layout chưa có fixture, burst qua callback Android thực, OEM/background/reboot, document provider CSV, TalkBack/large text và app-lock/biometric lifecycle trên máy thật. Benchmark DB mã hóa và 100.000 dòng/query plans vẫn cần nếu khối lượng thực tế tăng. Thiết kế backup/khôi phục khóa mã hóa và signed release còn riêng biệt. Khi không thể ghi storage, không có cơ chế bảo đảm giữ thông báo đã bị đóng trong ứng dụng nguồn.
