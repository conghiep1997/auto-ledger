# AutoLedger — review code, UI và UX ngày 13/10/2026

Review dựa trên source snapshot hiện có, bao gồm các thay đổi chưa commit và file untracked của người dùng. Không coi một diff nhỏ hoặc sạch là bằng chứng toàn bộ sản phẩm đã được kiểm chứng. Lượt review này không sửa logic sản phẩm hay dữ liệu trên điện thoại thật.

## Kết luận

Ưu tiên xử lý độ tin cậy của thu nhận và phân loại tiền trước khi tiếp tục chỉnh trang trí. Các vấn đề chính là: bộ lọc ví làm mất đầu tiền vào cần cho ghép chuyển nội bộ; chưa có trạng thái riêng cho nội dung bị Android che; quy tắc ghi nhớ danh mục có thể quá rộng; thông tin lần ghi nhận thành công không khớp trạng thái được lưu.

Không phát hiện lỗi mất dữ liệu mới trong các đường migration, backup/restore và khôi phục đã chạy. Điều này không đồng nghĩa sản phẩm không còn lỗi: suite đầy đủ hiện chưa xanh.

## Phạm vi và bằng chứng

- Inventory: 100 file Kotlin trong `app/src/main/java`, 8.428 dòng; rà soát cấu trúc và các đường xử lý chính từ notification tới parser, repository, Room, báo cáo, settings, planning và Compose. Đây không phải chứng nhận từng dòng hay mọi trạng thái đều đã được kiểm thử.
- Kiểm tra thêm build config, manifest, debug/release diagnostics, nguồn và tài khoản, CSV, backup/migration, khóa app, nhắc lịch và helper máy ảo. Không đọc lại toàn bộ lịch sử tài liệu.
- Máy ảo `AutoLedger_OnePlus12_API36`: Android 16/API 36, 1440 × 3168, 560 dpi, chiều rộng khoảng 411 dp. Không có OxygenOS.
- Đã chụp và xem 12 ảnh của Overview, History, Plans, Settings: English/light/100%, Vietnamese/light/150%, Vietnamese/dark/150%. Đây chủ yếu là trạng thái trống/đã lưu bộ lọc; các fixture có dữ liệu được kiểm tra trong native suite và ảnh biểu đồ riêng.
- Đã xem thêm ảnh donut bảy danh mục và biểu đồ có dữ liệu ở chữ lớn từ native tests.
- Các key string/plural trong default resources đều có bản `values-vi` và `values-en`; không phát hiện key thiếu trong phép kiểm tra này. Chưa xác nhận chất lượng dịch của từng câu.

| Kiểm tra ngày 13/10 | Kết quả | Giới hạn |
|---|---|---|
| Lượt `test lint assembleDebug assembleDebugAndroidTest` | 316 debug tests; 315 qua, 1 timeout | Lệnh tổng thể FAIL; không gọi là full suite PASS |
| Chạy riêng test timeout | 1/1 qua | Không có thay đổi code; chưa xác định nguyên nhân gốc của tính không ổn định |
| Lint + debug APK + test APK | PASS; lint `No issues found` | Kiểm tra incremental, phần lớn task UP-TO-DATE |
| Native suite, bỏ hai bước process recovery | 169 test; 166 qua, 3 lỗi | Các lỗi hiện thấy là test UI lỗi thời, mô tả dưới đây |
| Process recovery chạy riêng | Prepare 1/1; assertion sau force-stop/relaunch 1/1 | Hai bước tách tiến trình, không gộp vào con số 169 |
| Probe sức khỏe thu nhận bằng Room trong bộ nhớ | 2/2 tái hiện lỗi | Hai giao dịch được ghi thành công nhưng `lastConfirmedCapture` trả `null` |

Logs của lượt này:

- Full local: `app/build/reports/verification/20261013-075357-911348-local.log`.
- Local retry: `app/build/reports/verification/20261013-075608-852473-local.log`.
- Lint/build: `app/build/reports/verification/20261013-075742-154902-local.log`.
- Full native wrapper: `app/build/reports/verification/20261013-075551-682012-device-full.log`.
- Native chi tiết: `app/build/reports/device-acceptance/extended-sources-full-regression-final.txt`.
- Recovery: `app/build/reports/device-acceptance/restore-process-prepare.txt` và `restore-process-assert.txt`, timestamp 13/10/2026 08:00.
- Probe: `app/build/reports/verification/20261013-080303-574137-local.log`; source được lưu tại [review-evidence/CaptureProgressReviewProbeTest.kt](review-evidence/CaptureProgressReviewProbeTest.kt), ngoài test source set để không đưa test cố ý tái hiện lỗi vào suite thường.

Lượt chạy focused/probe đã thay thế XML test-results local. Không dùng con số trong `verify.py summary` sau cùng để diễn giải lại 316 test của lượt full; dùng log full ở trên.

## Phát hiện theo ưu tiên

### R01 — P1: chính sách ví chỉ giữ tiền ra khiến chuyển ngân hàng → ví thiếu một đầu

**Bằng chứng code:** `notification/WalletNotificationPolicy.kt:14`, `:29`, `:35`; `transaction/transfer/InternalTransferMatcher.kt:20` và `:29`; `parser/tpbank/TpBankParser.kt:41`.

Thông báo ví về nhận tiền và hoàn tiền bị lọc trước persistence. Matcher chuyển nội bộ cần hai giao dịch có cùng số tiền, ngược chiều và gần nhau. Ngân hàng ghi nợ ban đầu thành `EXPENSE`; nếu thông báo nhận tiền ở ví bị bỏ, không đủ cặp để gợi ý liên kết.

**Tình huống:** nạp 1.000.000 VND từ tài khoản của người dùng vào ví; ngân hàng có thông báo tiền ra, ví có thông báo nhận tiền. Chỉ đầu ngân hàng được giữ nên có thể vẫn xuất hiện trong chi tiêu tới khi xác nhận thủ công.

Đây là khoảng trống do chính sách debit-only được ghi rõ trong `DASHBOARD_SIMPLIFICATION.md`, không phải suy đoán parser đã tự biến transfer thành withdrawal. Chưa đọc lại bản ghi 3.000.000 VND trên máy thật để quy nguyên nhân cụ thể.

**Hướng xử lý:** giữ bằng chứng tiền vào/hoàn tiền phù hợp để review hoặc ghép cặp, tách điều kiện được lưu khỏi điều kiện tự ghi sổ. Vẫn cần xác nhận sở hữu hai tài khoản; không tự coi mọi chuyển khoản ra là chuyển nội bộ.

### R02 — P1: nội dung bị Android che có thể biến mất khỏi review trong khi nguồn trông đang hoạt động

**Bằng chứng:** `ui/ledger/SettingsScreen.kt:71`, `ui/transactions/SourceAccessCard.kt:22`, `notification/NotificationExtractor.kt:15`, `data/repository/NotificationRepository.kt:272` và `:526`.

Trạng thái hoạt động dựa vào quyền listener, kết nối và nguồn bật. Không có đường nhận diện/giải thích riêng cho nội dung sensitive đã bị hệ thống thay thế. Nội dung không có bằng chứng số tiền có thể tự chuyển sang `DISMISSED`.

Ở máy thật trong phiên này, MyVIB có nội dung tài chính đầy đủ và `mSensitiveContent=true`, nhưng AppOps `RECEIVE_SENSITIVE_NOTIFICATIONS=ignore`. Sau khi quyền được bật qua ADB và listener kết nối lại, AutoLedger đọc được nội dung. Source hiện chưa giúp người dùng phân biệt trường hợp này với thông báo không phải giao dịch.

**Hướng xử lý:** thêm trạng thái hạn chế nội dung ở nguồn/capture health, giữ tín hiệu chẩn đoán khi nhận placeholder hoặc bằng chứng nội dung bị che, tránh coi đó đơn giản là noise. Không tự mở rộng quyền toàn hệ thống. [Android mô tả việc hạn chế notification listeners](https://developer.android.com/about/versions/15/behavior-changes-all).

### R03 — P1: ghi nhớ danh mục mặc định có thể tạo quy tắc cho mọi giao dịch VIB có mô tả chung

**Bằng chứng:** `ui/ledger/LedgerDialogs.kt:31`, `data/repository/LedgerRepository.kt:103`, `parser/vib/VibParser.kt:27`, `category/CategoryRules.kt:30`.

`rememberCategory` mặc định true. Với giao dịch parser, thay danh mục có thể thêm rule `EQUALS` cho source và mô tả gốc. Parser VIB dùng mô tả chung “Giao dịch thẻ tín dụng”, không chứa merchant hoặc mục đích riêng.

**Tình huống:** người dùng sửa một giao dịch VIB thành Ăn uống và giữ checkbox mặc định. Rule có thể gán Ăn uống cho các giao dịch VIB khác có cùng mô tả chung, gồm giao dịch ở merchant khác. Đây là kết luận từ đường code, chưa được xác nhận là nguyên nhân dữ liệu cụ thể của người dùng.

**Hướng xử lý:** mặc định không ghi nhớ; chỉ đề nghị tạo rule khi có mô tả đủ đặc hiệu và preview các giao dịch sẽ khớp. Không dùng mô tả chung của parser làm định danh merchant. Nếu cần rule theo tài khoản thì phải thêm phạm vi rõ ràng.

### R04 — P2: “lần ghi nhận thành công” bỏ sót cả auto parse và xác nhận tay

**Bằng chứng:** `data/db/AutoLedgerDatabase.kt:70` và `:75`, `data/repository/NotificationRepository.kt:123` và `:274`, `ui/transactions/CaptureHealthScreen.kt:143`.

Query yêu cầu `r.parseStatus='PARSED' AND r.reviewState='CONFIRMED' AND t.bookingState='CONFIRMED'`. Auto parse thông thường giữ reviewState `OPEN`; xác nhận tay đổi reviewState `CONFIRMED` nhưng không đổi parseStatus sang `PARSED`.

**Tái hiện:** hai probe dùng Room trong bộ nhớ: một VIB debit được parse, một notification VIB được xác nhận tay. Cả hai có đúng một giao dịch đã ghi; query trả `null` thay vì timestamp 1791850500000. Đây là lỗi đã được thực thi xác nhận, không chỉ đề xuất UX.

`sourceCaptureProgress.unresolved` còn đếm mọi raw `OPEN`, gồm raw đã `PARSED`, nên cần kiểm tra định nghĩa này cùng lúc.

**Hướng xử lý:** định nghĩa thành công theo liên kết tới giao dịch đã xác nhận và trạng thái xử lý thích hợp; phân biệt thành công tự parse và xác nhận tay nếu cần. Đếm unresolved theo đúng điều kiện review thực tế.

### R05 — P2: loại giao dịch và danh mục có thể mâu thuẫn; nhãn transfer/withdrawal làm người dùng hiểu sai

**Bằng chứng:** `ui/ledger/LedgerDialogs.kt:73`, `ui/ledger/NotificationReviewScreen.kt:165`, `data/repository/LedgerRepository.kt:98`, `data/db/Catalog.kt:26`, `ui/ledger/UiComponents.kt:50`.

Editor gọi QuickCategoryPicker không truyền `type`; picker có khả năng lọc theo type nhưng không được dùng ở đây. Repository chỉ xác minh danh mục tồn tại/bật. Có thể lưu khoản thu với danh mục chi hoặc giữ danh mục chi sau khi chuyển loại.

Tên loại `TRANSFER` hiển thị “Chuyển khoản”, dù nghĩa kế toán thực tế là chuyển nội bộ và có kiểm tra sở hữu. “Chuyển khoản” cũng là danh mục khác, độc lập với loại. `WITHDRAWAL` nằm trong nhóm expense. Rút tiền về tiền mặt của chính mình vì thế dễ được ghi như tiền đã tiêu.

Query báo cáo đã loại loại `TRANSFER` đúng; không tìm thấy code tự đổi TRANSFER thành WITHDRAWAL.

**Hướng xử lý:** lọc danh mục trong editor theo loại, kiểm tra tổ hợp hợp lệ ở repository, đổi nhãn loại thành “Chuyển nội bộ”. Làm rõ rút tiền về tài khoản tiền mặt và chi tiền mặt là hai sự kiện khác nhau; không tự sửa lịch sử người dùng chỉ theo tên danh mục.

### R06 — P2: tương phản chữ màu ở theme sáng chưa đủ cho chữ nhỏ

**Bằng chứng:** `ui/theme/Theme.kt:12`, `:13`, `:16`; `ui/theme/Type.kt:12`; `ui/ledger/LedgerScreen.kt:216`; `ui/ledger/TrendCharts.kt:151`.

Tính trực tiếp từ màu sRGB trong code: xanh thu trên trắng khoảng 4,49:1; đỏ chi 4,07:1; xám chữ phụ 4,48:1. Trên background F6F7FB, các tỷ lệ lần lượt khoảng 4,19, 3,80 và 4,18. Một số nơi dùng các màu này cho label 11–12sp hoặc số tiền 16sp.

[WCAG dùng mốc 4,5:1 cho chữ thường, 3:1 cho chữ lớn](https://www.w3.org/WAI/WCAG22/Understanding/contrast-minimum.html). Đây là tham chiếu để cải thiện khả năng đọc, không phải chứng nhận WCAG toàn app.

**Hướng xử lý:** tách màu text đậm hơn khỏi màu fill/biểu đồ; đo foreground/background thực tế ở từng control, cả light/dark và trạng thái selected. Không làm tối toàn bộ palette chỉ để sửa chữ.

### R07 — P2: palette danh mục và màu trạng thái chưa có ý nghĩa nhất quán

**Bằng chứng:** `ui/ledger/ReportCharts.kt:43`, `:52`, `ui/ledger/VisualComponents.kt:87`, `ui/ledger/LedgerScreen.kt:242`.

Các cặp gần nhau: Gia đình/Đi chợ (vàng), Giải trí/Học tập/Khác (tím), Di chuyển/Chưa phân loại (xanh dương), Sức khỏe/Du lịch (xanh lam), Ăn uống/Quà tặng (cam). Danh mục tùy chỉnh dùng hash→HSV, không kiểm tra trùng với màu sẵn có. Chưa phân loại trông như một danh mục đã được gán.

Avatar trong danh sách dùng xanh thương hiệu hoặc xanh thu, không cùng mapping màu danh mục của donut. Nhãn “Đã bỏ qua”, “Tạm tính” và số tiền chi dùng cùng tertiary. Cùng một màu vì vậy không luôn mang cùng một ý nghĩa.

**Hướng xử lý:** một registry màu/icon danh mục dùng chung; xám cho chưa phân loại/bỏ qua, amber cho tạm tính, xanh cho thu và đỏ cho chi. Với nhiều danh mục, kết hợp chữ/icon và trạng thái chọn; không đòi người dùng ghi nhớ 16 màu. [W3C khuyến nghị không dùng màu làm tín hiệu duy nhất](https://www.w3.org/WAI/WCAG22/Understanding/use-of-color.html).

### R08 — P2: bộ test regression hiện chưa theo kịp UI và có timeout khi chạy chung

**Native, ba lỗi xác nhận trong log:**

1. `AppLanguageUiTest.kt:48`: tìm text “Transactions”, trong khi thanh dưới đã đổi thành History. Test còn tìm “Net cash flow”, một thành phần đã bỏ ở thay đổi dashboard trước đó.
2. `LearnedFeaturesUiTest.kt:63`: tìm nút “Ngày” trực tiếp trong dashboard, nhưng lựa chọn kỳ đã chuyển vào menu ngày. Các assertion privacy phía sau cũng cần đối chiếu hành vi hiện tại.
3. `ProgressReviewUiTest.kt:187`: dùng `onNode(hasScrollAction())`; sau khi hàng lọc cuộn ngang được thêm, có hai node phù hợp. Cần chọn `history-list` thay vì chọn vùng cuộn chung.

Hai selector liên quan History và hàng cuộn là phần assistant đã bỏ sót khi chỉnh UI ở lượt trước; không nên dùng kết quả focused trước đó để suy ra toàn native suite xanh.

**Local:** `SourceDiscoveryLocalUiTest.connectedSettingsRequireAnEnabledSourceBeforeClaimingCapture` timeout trong full run, qua khi chạy riêng. `SettingsRepository.restoreSources(emptyMap())` chỉ không ghi key nào, không xóa nguồn cũ; fixture này cần reset đầy đủ và các test cần bảo đảm khôi phục preference/subscription. Đây là giả thuyết cần điều tra tiếp, chưa xác nhận nguyên nhân gốc.

**Hướng xử lý:** selector theo tag/semantics ổn định, resource theo locale, precondition rõ cho nguồn/filter/privacy và cleanup ViewModel tạo thủ công. Cập nhật assertion theo sản phẩm thực tế, không bỏ assertion chỉ để xanh. Sau đó chạy lại suite đầy đủ.

### R09 — P3: ghi chú nhập tay nằm dưới hành động “đổi thời gian”

**Bằng chứng:** `ui/ledger/ManualEntryDialog.kt:56` và `:58`.

Cùng một biến `details` điều khiển ghi chú, ngày và giờ nhưng nút mở chỉ nói thay đổi thời gian. Người dùng muốn thêm mô tả khó đoán ghi chú nằm ở đó.

**Hướng xử lý:** tên “Thêm ghi chú và thời gian”, hoặc tách ghi chú thành hành động riêng dễ tìm.

### R10 — P3: ngân sách và khoản định kỳ chưa có luồng sửa thuận tiện

**Bằng chứng:** `ui/ledger/PlanningScreen.kt:49`, `:67`, `:72`; `data/repository/PlanningRepository.kt:49`.

Repository hỗ trợ lưu lại entity theo ID, nhưng màn hình chỉ có tạo mới/xóa cho ngân sách và thêm/skip/xóa cho định kỳ. Muốn đổi số tiền/ngày/mục đích, người dùng phải thực hiện vòng thao tác dài hơn cần thiết. Xóa recurring còn giải phóng các liên kết payment, nên dùng xóa để sửa sẽ tác động lịch sử liên kết.

**Hướng xử lý:** edit với draft ban đầu; phân biệt thay đổi lịch từ kỳ tiếp theo với khoản đã ghi. Không sửa âm thầm payment đã được xác nhận. Nhãn kỳ ngân sách tiếng Việt ở chữ lớn còn lặp “Ngân sách tháng · tháng …”; có thể rút gọn.

### R11 — P3: helper máy ảo báo “Started” trước khi biết máy có chạy được

**Bằng chứng:** `scripts/Start-OnePlus12LikeEmulator.ps1:41`, kết quả thực thi đầu lượt run test.

Khi máy ảo đã mở từ Android Studio, helper tạo thêm process rồi in Started/PID; process sau đó thoát với lỗi chạy hai emulator cùng AVD. Máy cũ được dùng thành công, nhưng output helper ban đầu gây hiểu nhầm.

**Hướng xử lý:** kiểm tra AVD đang chạy theo `adb emu avd name`, tái sử dụng serial đúng, kiểm tra process exit và boot readiness có timeout. Không reset hoặc wipe máy ảo để giải quyết duplicate launch.

## Điểm đang hoạt động đúng trong phạm vi đã xem/chạy

- VND dùng integer và parse grouping nghiêm ngặt; không thấy tính tiền bằng Float/Double trong đường ghi sổ. Float/Double chỉ dùng tỷ lệ/đồ thị.
- Báo cáo và budget loại chuyển nội bộ, ignored và provisional theo các điều kiện được kiểm tra; xác nhận recurring không tạo thêm giao dịch khi dùng payment đã có.
- Intake journal mã hóa, có giới hạn và replay; migration không tự dùng destructive fallback. Backup có xác thực trước thay lịch sử, journal recovery và các guard quan hệ dữ liệu.
- CSV escape trường có nguy cơ bị hiểu thành công thức; xuất dữ liệu ngoài snapshot không giữ transaction DB trong suốt provider IO.
- Release diagnostics là no-op; manifest không yêu cầu INTERNET. Khóa app và bảo vệ màn hình có cơ chế riêng với reset dữ liệu.
- Các ảnh chính ở 411dp/150% không cho thấy control bị cắt vĩnh viễn hoặc thanh điều hướng rớt nhãn. Nội dung dưới fold cần cuộn là bình thường. Không coi mọi xuống dòng của nội dung dài là lỗi.
- Các cảnh privacy của biểu đồ, số tiền dài, thay đổi bucket và nhiều danh mục được thực thi trong native chart suite; không thấy failure ở nhóm này trong full run.

## Trình tự xử lý đề xuất

1. Làm rõ và sửa chính sách capture/redaction, thành công thu nhận và transfer/wallet/refund.
2. Giới hạn quy tắc ghi nhớ danh mục; thống nhất loại/danh mục và chuyển nội bộ/rút tiền.
3. Cập nhật và ổn định regression tests; chạy lại full local/native sau các thay đổi.
4. Tách màu text/plot/status, thống nhất registry danh mục; kiểm tra thêm người dùng có khó khăn phân biệt màu.
5. Cải thiện edit planning, khả năng tìm ghi chú và helper verification.

## Giới hạn còn lại

Chưa review giao dịch thực tế 3.000.000 VND trên điện thoại; chưa xác minh mọi format ngân hàng hoặc hành vi OxygenOS. Emulator không chứng minh toàn bộ cấu hình OEM/battery/notification privacy. Lượt này không build/test runtime release APK, không chạy thêm Android API 34/35/37 native, tablet hoặc TalkBack thủ công. Không có phát hiện mới không đồng nghĩa các vùng đó đã đạt yêu cầu.

Ảnh và XML của matrix ở `app/build/reports/verification/ui-review/`; bảng màu được lấy trực tiếp từ code ở `app/build/reports/verification/category-colors-current.png`. Các artifact dưới build có thể mất khi clean; báo cáo và source probe được lưu trong docs.
