# Sáu cải thiện — triển khai và nghiệm thu (2026-10-05)

| Mục | Đã triển khai | Phần còn cần điều kiện thực tế |
| --- | --- | --- |
| 1. Tình trạng thu nhận | Settings có trang riêng: quyền, kết nối listener, nguồn bật, mẫu còn lưu, pending, lỗi, cần review và thời điểm nhận gần nhất; thao tác phục hồi pending/thử lại lỗi; không polling | Quyền hoặc trạng thái kết nối không bảo đảm không mất notification đã đóng trong downtime |
| 2. Nhớ tháng/bộ lọc | DataStore lưu tháng, source/type/category/status/search, khoảng ngày và trang; debounce 400 ms, kiểm tra dữ liệu khôi phục, tránh ghi lại giá trị không đổi; ô ngày phản ánh khoảng đã lưu | Thay đổi chưa commit trong cửa sổ debounce có thể mất nếu tiến trình bị kill ngay; không lưu mật khẩu backup vào saved state |
| 3. Pin/hiệu năng máy thật | Benchmark 10k trên SQLCipher/on-disk, EXPLAIN truy vấn thời gian, script chụp battery/CPU/memory/batterystats chỉ đọc; đã chạy trên OPPO CPH2023 API 33 | Đo pin qua đêm không sạc và delivery từ bank/OEM thực vẫn chưa chạy; USB đang sạc nên không suy ra tiết kiệm pin |
| 4. Khóa ứng dụng | Thành công xác thực được giữ đến khi cửa sổ app trở lại có focus; bỏ callback của activity cũ/request cũ; khóa lại onStop; screenshot protection và recreation/background được kiểm tra native | Xác thực PIN/sinh trắc học, hủy prompt, chuyển app trong prompt và OEM đa cửa sổ cần thao tác người dùng trên máy thật; không tự đổi PIN thiết bị |
| 5. Backup mã hóa | CreateDocument/OpenDocument, mật khẩu riêng, xác nhận thay thế, snapshot mã hóa, kiểm tra xác thực/format/kiểu dữ liệu/quan hệ và rollback, tắt source sau restore | Chưa nghiệm thu mọi cloud/document provider. File bị tạo dở do lỗi/cancel không phải backup hợp lệ |
| 6. Mẫu/parser | Nút Chuẩn bị mẫu parser từ detail gốc: JSON có metadata/version và các field đầy đủ, redaction cố gắng, nội dung chỉnh sửa được, checkbox review rồi mới copy; clipboard đánh dấu sensitive; kiểm thử giữ field/không nhận định dạng lạ | Người dùng xác nhận không có mẫu mới. Không thêm layout ngân hàng hoặc tuyên bố độ phủ parser mới |

## Backup và khôi phục

Settings → Tạo backup mã hóa → chọn file .albk → nhập mật khẩu và nhập lại. Backup chứa transactions, categories, rules, raw notifications, provenance và transfer links. Không chứa device-wrapping key, PIN/sinh trắc học hoặc cấu hình quyền Android. CSV tiếp tục chỉ là xuất báo cáo.

Settings → Khôi phục backup → chọn .albk → nhập mật khẩu → xác nhận thay thế dữ liệu hiện tại. Restore thay toàn bộ lịch sử/danh mục/rules/evidence/relations, không merge. Source được tắt để người dùng kiểm tra trước khi bật lại. Múi giờ và tùy chọn bảo vệ hiện tại được giữ; bộ lọc lịch sử được reset. Backup không tự bật notification permission hoặc package mapping trên máy mới.

Format v1/schema 4: PBKDF2-HMAC-SHA256 (600.000 iterations, salt ngẫu nhiên 16 bytes), AES-256-GCM (nonce ngẫu nhiên 12 bytes, tag 128-bit). Header 40 bytes được đưa vào AAD. JSON được gzip trước khi mã hóa. File staging trong cache đã mã hóa; không xuất database key hoặc ghi snapshot JSON plaintext vào file. Snapshot được tạo trong Room transaction, kết thúc trước khi ghi sang provider.

Giới hạn: 12–256 ký tự mật khẩu, 16 MiB file mã hóa, 64 MiB nội dung giải nén, một triệu hàng và 262.144 ký tự/field. Export cũng kiểm tra giới hạn để không tạo archive mà import không đọc được. Restore xác thực/kiểm tra cấu trúc toàn bộ trước khi tắt source; insert và kiểm tra giá trị/quan hệ nằm trong một transaction. Sai password, ciphertext bị sửa/cắt hoặc dữ liệu không hợp lệ không thay thế lịch sử.

Không lưu password; draft không được giữ qua recreation. URI nơi lưu được giữ trong saved state, còn mật khẩu được nhập sau khi quay lại từ trình chọn file và mở khóa. Nếu hủy nhập mật khẩu, file vừa tạo có thể rỗng; chỉ dùng file đã được báo xuất thành công. Mất password không có chức năng khôi phục password. Password backup độc lập với Android Keystore của bản cài đặt. Nếu wrapping key của DB đã mất, giữ nguyên file hỏng và dùng backup hợp lệ trên bản cài sạch; không tự xóa database đang có để sinh khóa khác.

## Kết quả kiểm thử

- Full local suite: **155 tests**, không failure/error/skip; kiểm tra DataStore bằng repository mới và recreation, health counters, parser sample và 5 backup contracts.
- Full emulator suite: **85 tests**, `OK (85 tests)`, 170.974 giây. Có 5 backup contracts, 2 app-protection tests và 2 feature UI tests. Evidence: app/build/reports/device-acceptance/six-improvements-emulator-final.txt.
- Sau chỉnh sửa cuối về thông báo lỗi, dialog và giới hạn export: chạy lại **7 backup/UI native tests**, `OK (7 tests)`, 42.201 giây. Evidence: app/build/reports/device-acceptance/six-improvements-final-backup-ui.txt.
- OPPO API 33: **7 isolated storage/performance tests passed**. Không chạy restore/clear-history tests lên history DB đang dùng trên máy thật. Runner từng ngừng tiến triển khi không mở UI và tiếp tục sau khi mở app; tổng thời gian 375,966 giây bao gồm khoảng này, không dùng làm tốc độ storage. Evidence: six-improvements-physical-storage.txt.
- Native protection tests kiểm tra FLAG_SECURE, recreation và màn hình locked khi quay lại từ background; không giả lập thành công xác thực PIN/biometric.
- Backup contracts: round trip giữ evidence/rules/internal transfers, nguồn tắt và stale capture epoch bị từ chối; sai password/tamper; malformed/truncated; ciphertext hợp lệ nhưng amount sai phải rollback/source phục hồi; provider write có thể chạy sau snapshot và lỗi không đổi history.
- Lint: **0 errors / 1 existing UseKtx warning** ở checked SharedPreferences.commit; không suppression. Một lần detector Compose bị crash; thay callable reference ở protection controls bằng lambda cho lint phân tích lại thành công.
- Offline debug/instrumentation/unsigned release builds passed. Release chưa ký.

## SQLCipher 10k và pin

OPPO CPH2023: first page 57,300885 ms; page 190 16,823802 ms; aggregate 63,259011 ms. Emulator: 6,5316 / 3,617 / 12,5337 ms trong lần ghi evidence. Mỗi trang vẫn tối đa 50, aggregate đủ 10k. Đây là một lần đo, không so sánh % cải thiện; first read có chi phí cold/startup. EXPLAIN truy vấn thời gian cho thấy dùng covering index index_transactions_transactionTime; đây không phải EXPLAIN mọi tổ hợp filter/search.

JSON evidence: app/build/reports/device-acceptance/oppo-encrypted-reads.json và emulator-encrypted-reads.json. Test DB/key files tên riêng được xóa sau chạy, không phải database tài chính mặc định.

Script: scripts/Measure-DeviceBattery.ps1. Smoke 10 giây trên OPPO thành công, USB powered=true, level=13 trước/sau; chỉ xác nhận công cụ thu chẩn đoán, không phải energy benchmark. Evidence: app/build/reports/device-battery/oppo-smoke. Không reset batterystats hoặc đổi power/source settings.

Để đo thật: chạy cùng một workload trước/sau thay đổi, cùng trạng thái màn hình, nguồn bật, mạng và pin; tách idle/capture/review/export. Đo trên thiết bị không sạc qua khoảng dài bằng kết nối ADB phù hợp; không dùng battery unplug giả lập để suy ra năng lượng thật. Ghi số notification phát/nhận/thiếu và thời gian, giữ raw/OTP ngoài báo cáo. Khi test runner không tiến triển dưới OEM, ghi điều kiện màn hình/foreground thay vì kết luận đã kiểm chứng listener.

## Nghiệm thu thủ công còn lại

1. PIN/biometric đúng/sai/hủy, credential Activity trả kết quả, chuyển app trong prompt, Recent Apps, rotate, screen capture và đa cửa sổ. Khóa không được lộ UI trước khi focus trở lại. Kiểm tra notification capture vẫn hoạt động khi lock.
2. Export/restore với local và cloud provider, provider mất kết nối, storage-full và process kill. Chỉ file báo export thành công mới dùng làm backup; thử restore trên dữ liệu tổng hợp/bản cài riêng trước dữ liệu thật.
3. Thu notification thật từ nguồn đã bật: kết nối, revoke/regrant, reboot, OEM/battery saver. Không dùng OTP hoặc guessed layout.
4. Thêm parser variant chỉ sau khi có title/body/package/version đầy đủ đã che thông tin, xác định transaction mong đợi và thêm positive/negative/replay fixtures.


## Post-review fixes

- Export selects the destination before requesting a password. Only the URI enters saved state; passwords remain transient and are entered after returning/unlocking.
- A durable internal SQLite journal stores previous source selections before disabling capture. The history replacement transaction deletes that journal on commit. After interruption/rollback, startup restores sources from the surviving journal; after successful commit, sources remain disabled. Recovery is idempotent and listener startup awaits it. This internal table is created on demand and is excluded from archives and Room entities.
- Export and import share the same total row limit across all tables, checked before provider output.

Validation after review fixes: 157 local tests passed; 12 targeted emulator tests passed (7 backup contracts, 3 feature UI tests, 2 app protection tests), 53.456 seconds. Evidence: app/build/reports/device-acceptance/backup-review-fixes.txt. Debug, instrumentation and unsigned release builds passed. The UI regression simulates disposal and pending ActivityResult delivery; real PIN/biometric provider interaction still requires device acceptance.

Actual process-restart acceptance: instrumentation wrote a pending restore journal with sources disabled, `adb shell am force-stop` stopped AutoLedger, and a fresh Activity launch recovered all three source selections and removed the journal. Both setup and post-restart assertion passed. Evidence: app/build/reports/device-acceptance/restore-force-stop-recovery.txt. The dedicated test is [InterruptedRestoreProcessTest.kt](/C:/Projects/Apps/AutoLedger/app/src/androidTest/java/com/hipeteam/autoledger/InterruptedRestoreProcessTest.kt).
Final cleanup verification: debug and unsigned release rebuilds passed; lint has 0 errors and 1 pre-existing UseKtx warning.
