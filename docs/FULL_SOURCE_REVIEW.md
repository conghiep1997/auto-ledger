# Rà soát toàn bộ mã nguồn — 2026-10-03

## Cập nhật sau review tiến độ: phục hồi lỗi và ẩn danh mục

Hộp thoại danh mục/quy tắc, liên kết chuyển nội bộ thủ công, múi giờ và các xác nhận thao tác dữ liệu chỉ đóng sau khi tác vụ thành công. Kết quả lưu dùng trạng thái có kiểu riêng, không suy luận từ thông báo đã dịch. Lỗi hiển thị trong hộp thoại, nội dung nhập được giữ bằng trạng thái có thể khôi phục của Compose, các trường/nút lưu bị khóa trong khi thao tác. Tác vụ áp dụng rules và dọn raw vẫn có nút dừng; trạng thái dừng nhắc rõ dữ liệu đã hoàn tất trước đó được giữ.

Luồng đọc danh mục/quy tắc chuyển lỗi thành trạng thái hiển thị và có **Thử lại** để đăng ký lại truy vấn Room. Không hiển thị lỗi đọc như danh sách rules rỗng thành công. Kiểm thử gây lỗi đọc bảng danh mục trên cơ sở dữ liệu thử nghiệm, phục hồi bảng rồi dùng nút thử lại để xác nhận danh mục xuất hiện trở lại.

Ẩn danh mục chỉ đổi trạng thái enabled. Phân loại lịch sử, override và rules được giữ nguyên, kể cả sau replay và áp dụng rules. Rules trỏ tới danh mục ẩn tạm ngừng áp dụng cho giao dịch mới và hoạt động trở lại khi bật danh mục; rule đã tắt không tự bật. Giao dịch có thể giữ danh mục cũ đã ẩn khi sửa thông tin, nhưng không thể gán mới danh mục đang ẩn. Không đổi schema Room. Các tham chiếu đã bị xóa bởi hành vi ẩn ở bản cũ không được khôi phục tự động.

Kiểm chứng: `CatalogUiTest`, `CatalogReadStateTest` và các contract Room dùng chung bổ sung bao phủ lỗi ghi SQLite, thử lại không tạo bản ghi lặp, bản nháp/lỗi sau activity recreation, múi giờ sai, liên kết ID không tồn tại, lỗi đọc/phục hồi và phân loại đang ẩn. Kết quả build/test mới nhất và giới hạn nghiệm thu thiết bị nằm trong [DEVICE_ACCEPTANCE.md](DEVICE_ACCEPTANCE.md).

## Cập nhật sau rà soát: danh mục và xác nhận nhanh

Lựa chọn nhanh hiện lấy trực tiếp từ catalog, mỗi danh mục xuất hiện một lần: Ăn trưa/Cà phê gộp thành **Ăn uống**, Taxi thành **Di chuyển**, Mua đồ thành **Mua sắm**, Khám/mua thuốc thành **Sức khỏe**. Hoàn tiền dùng cùng nhóm danh mục chi và giữ loại REFUND. Rà code đã loại bỏ danh sách nhãn mục đích khai báo trùng với catalog, giữ lựa chọn khớp khi đổi danh mục trong phần chi tiết và chuyển khóa lựa chọn của bản nháp cũ sang ID danh mục. Mô tả và ghi chú đã lưu của giao dịch cũ được giữ nguyên.

Catalog hiện có 19 danh mục, chia nhóm Chi tiêu, Thu nhập và Khác/tùy chỉnh. Mục đích giao dịch dùng danh mục tương ứng; bổ sung Đi chợ/siêu thị, Nhà ở, Học tập, Gia đình, Chăm sóc cá nhân, Du lịch, Quà tặng và các nguồn thu. Chọn **Khác** không mở ô nhập; ghi chú, đổi danh mục và thời gian nằm trong phần mở thêm. Lựa chọn đang chọn vẫn hiển thị khi thu gọn, danh mục chi dùng gần đây được ưu tiên. Danh sách lựa chọn được lưu đệm theo dữ liệu đầu vào để tránh lọc/sắp xếp lại khi sửa trường không liên quan.

Danh mục mới được thêm bằng cơ chế chèn bỏ qua bản ghi đã tồn tại; không đổi cấu trúc cơ sở dữ liệu, không phân loại lại giao dịch cũ hoặc bật lại danh mục người dùng đã ẩn. Số tiền không đọc được vẫn cần người dùng nhập chính xác. Xem [hướng dẫn sử dụng](USER_GUIDE.md) và kết quả mới nhất trong [nghiệm thu thiết bị](DEVICE_ACCEPTANCE.md).

## Đánh giá

AutoLedger là một sản phẩm khả dụng tối thiểu (MVP), ưu tiên lưu và xử lý dữ liệu trên thiết bị, phù hợp để thử nghiệm beta trong phạm vi có kiểm soát. Các luồng tính toán thu chi và kiểm tra giao dịch đã có kiểm thử hồi quy. Tuy nhiên, việc nhận thông báo ngân hàng thực tế, hạn chế chạy nền của nhà sản xuất, mức tiêu thụ pin trên thiết bị thật và cài đặt bản release vẫn cần bằng chứng nghiệm thu. Rà soát mã nguồn và kiểm chứng tự động không bảo đảm ứng dụng hỗ trợ mọi định dạng thông báo ngân hàng.

Phạm vi rà soát: mã Kotlin của ứng dụng; thực thể, truy vấn và nâng cấp cơ sở dữ liệu Room; thu nhận và phân tích thông báo; đối soát và xác nhận thủ công; cài đặt; CSV; màn hình, biểu đồ và giao diện Compose; đa ngôn ngữ; manifest, quy tắc sao lưu và cấu hình build. Các kiểm thử và tài liệu nghiệm thu hiện có được đối chiếu với phần triển khai.

## Các thay đổi trong đợt rà soát này

| Vấn đề | Thay đổi | Kiểm chứng |
| --- | --- | --- |
| Thay đổi cài đặt không liên quan vẫn phát lại danh sách nguồn, có thể gây quét lại thông báo đang hiển thị | Chỉ phát giá trị cài đặt khi thực sự thay đổi; kết hợp danh sách nguồn và trạng thái kết nối dịch vụ thành một luồng quét | Kiểm thử hồi quy xác nhận thay đổi thời hạn lưu/múi giờ không phát lại nguồn, còn thay đổi package thì có |
| Khởi động ứng dụng và kết nối lại dịch vụ có thể đồng thời khôi phục thông báo đang chờ xử lý | Dùng mutex riêng để tuần tự hóa quá trình khôi phục | Các kiểm thử thu nhận/khôi phục hiện có; chưa kiểm thử tải cao khi hệ điều hành kết nối lại dịch vụ |
| Xử lý lại có thể giữ loại chi tiêu/thu nhập/hoàn tiền do người dùng chọn dù chiều tiền được phân tích đã thay đổi | Đánh dấu phiên bản không tương thích là chưa rõ ràng và giữ nguyên giao dịch hiện có | Kiểm thử hồi quy dùng chung xác nhận trường hợp đổi chiều tiền và giữ lựa chọn của người dùng |
| Áp dụng quy tắc cho lịch sử lặp bước chuẩn bị và đọc danh mục cho từng dòng; dữ liệu lô được đọc ngoài transaction cập nhật | Chuẩn bị bộ so khớp và tập danh mục đang bật một lần mỗi lô; đọc/cập nhật trong cùng transaction | Các kiểm thử quy tắc hiện có và kiểm thử thời điểm cập nhật khi quy tắc không đổi |
| Áp dụng lại danh mục không đổi gây ghi dữ liệu dư thừa | Điều kiện SQL xử lý đúng cả giá trị null, bỏ qua danh mục không đổi | Kiểm thử hồi quy dùng chung về thời điểm cập nhật |
| Gợi ý nháp biên dịch lại regex của bộ từ khóa nhiều lần và chấp nhận dấu âm/dương mâu thuẫn có khoảng trắng hoặc ký tự Unicode | Lưu đệm bộ từ khóa cố định, giữ thông tin dấu âm/dương và giới hạn phân tích gợi ý ở 4.096 ký tự | Kiểm thử bao phủ nội dung quá dài, dấu mâu thuẫn và số có dấu tab phân tách |
| Các ô cấu hình chấp nhận nội dung quá dài | Giới hạn độ dài tên package, phiên bản parser và độ ưu tiên quy tắc | Biên dịch/lint; repository cũng kiểm tra độ dài tên package |

Thông báo vượt giới hạn phân tích gợi ý vẫn có thể được kiểm tra thủ công. Giới hạn này không thay đổi giới hạn thu nhận thông báo và không tự động ghi nhận giao dịch. Không cần thay đổi cấu trúc cơ sở dữ liệu.

## Các ưu tiên còn lại

### Trước khi mở rộng beta

1. **Nhận thông báo thực tế và vòng đời ứng dụng:** kiểm chứng các định dạng TPBank/VIB/MoMo thực tế đã che dữ liệu nhạy cảm; thu hồi quyền, kết nối lại, khởi động lại thiết bị, tiến trình bị dừng và chính sách chạy nền của nhà sản xuất. Kiểm thử bằng dữ liệu mẫu hiện tại chưa xác nhận việc nhận thông báo thực tế hoặc hỗ trợ đầy đủ định dạng.
2. **Giảm nhập thông tin kỹ thuật:** thay nhập ID chuyển khoản bằng chọn giao dịch; cung cấp lựa chọn ứng dụng nguồn đã cài đặt với danh tính được xác minh và bộ chọn múi giờ/ngày. Không phỏng đoán tên package của ứng dụng ngân hàng.
3. **Thông báo đến dồn dập:** mỗi callback được chấp nhận tạo một coroutine riêng trước bước xử lý tuần tự. Đợt thông báo lớn có thể làm hàng đợi tích tụ. Cần đo độ dài hàng đợi và khả năng giữ dữ liệu khi tiến trình bị dừng trước khi chọn thiết kế thu nhận có giới hạn; không được âm thầm bỏ sự kiện tài chính.

### Khả năng bảo trì và mức độ dễ sử dụng

- Tách composable kiểm tra thông báo lớn thành các phần nhỏ dựa trên trạng thái. Thay trạng thái/loại nghiệp vụ dạng chuỗi và cách so khớp thông báo đã dịch bằng kết quả có kiểu rõ ràng tại ranh giới giữa các lớp; giữ việc chuyển đổi dữ liệu cơ sở dữ liệu tường minh.
- Tiếp tục mở rộng trạng thái lỗi/thử lại cho các luồng dữ liệu và cấu hình khác ngoài danh mục/quy tắc; các kiểm thử hiện tại không mô phỏng mọi lỗi lưu trữ hoặc nhà cung cấp tài liệu.
- Mở rộng vùng chạm ra toàn bộ hàng chứa checkbox/nút radio; kiểm tra TalkBack, cỡ chữ lớn, màn hình nhỏ và chế độ tối. Biểu đồ đã hiển thị giá trị bằng văn bản, không chỉ dựa vào màu sắc.
- Giới hạn hoặc nhóm chú giải khi có nhiều danh mục tùy chỉnh; đo hiệu năng với số lượng lớn quy tắc/danh mục. Lịch sử phân trang 50 dòng, so khớp gần đây giới hạn ở 200 bản ghi, các tác vụ theo lô đọc lượng dữ liệu có giới hạn.
- Kiểm tra cài đặt/nâng cấp bản release đã ký; thiết lập báo cáo lỗi và hỗ trợ có che dữ liệu nhạy cảm, tránh lộ nội dung tài chính gốc. APK release được tạo hiện chưa ký.

## Quyền riêng tư và bảo mật

Manifest không khai báo quyền Internet, SMS hoặc trợ năng. Dịch vụ lắng nghe thông báo được bảo vệ bằng quyền; ứng dụng lọc nguồn trước khi trích xuất nội dung và kiểm tra lại việc cho phép nguồn trong bước thu nhận bất đồng bộ. Dữ liệu được loại khỏi sao lưu, lưu lượng không mã hóa bị vô hiệu hóa và ảnh xem trước trong danh sách ứng dụng gần đây bị ẩn. Lọc OTP, giới hạn đầu vào, truy vấn Room có tham số và xử lý ký tự đặc biệt khi xuất CSV giúp giảm một số nguy cơ lộ dữ liệu cụ thể.

Cơ sở dữ liệu nằm trong vùng riêng của ứng dụng **nhưng chưa được mã hóa**. Chưa có khóa ứng dụng hoặc bản sao lưu mã hóa có thể khôi phục. Thông báo gốc có thể chứa dữ liệu nhạy cảm; việc che dữ liệu mẫu chỉ mang tính hỗ trợ, đặc biệt với tên trong nội dung tự do. Xuất CSV chuyển dữ liệu tài chính được chọn tới nhà cung cấp tài liệu do người dùng chọn. Đây là các giới hạn hiện tại của sản phẩm; vùng lưu trữ riêng không bảo đảm bảo vệ dữ liệu khi thiết bị bị xâm nhập hoặc đang mở khóa.

## Hiệu năng và pin

Thu nhận thông báo hoạt động theo sự kiện. Rà soát mã nguồn không tìm thấy bộ hẹn giờ kiểm tra định kỳ, wake lock, alarm hoặc tác vụ nền lặp lại. Thu thập trạng thái giao diện theo vòng đời và chỉ phát cài đặt khi thay đổi giúp giảm công việc không cần thiết. Chuẩn bị quy tắc theo lô và bỏ qua các lần ghi giống nhau giảm thao tác CPU/cơ sở dữ liệu lặp lại, nhưng chưa có số đo mức tiết kiệm pin.

Kiểm thử quy mô sử dụng 2.000 bản ghi giả lập trong cơ sở dữ liệu Room nằm trong bộ nhớ, kiểm tra trang lịch sử 50 dòng và các tổng thu chi. Thời gian đo phản ánh một lần chạy trên máy giả lập, chưa phản ánh độ trễ cơ sở dữ liệu lưu trên ổ đĩa khi sử dụng thực tế, hiệu năng khởi động nguội hoặc mức tiêu thụ pin trên thiết bị thật. CSV tạo bản chụp dữ liệu trong vùng riêng trước khi ghi ra ngoài; bước tạo bản chụp vẫn giữ một transaction cơ sở dữ liệu và cần đo với lịch sử lớn hơn nhiều.

## Kiểm chứng

Xem mục mới nhất trong [DEVICE_ACCEPTANCE.md](DEVICE_ACCEPTANCE.md) để biết số lượng kiểm thử đã chạy và các tệp bằng chứng. Đã build ngoại tuyến bản debug, APK kiểm thử instrumentation và bản release tối ưu chưa ký. Kiểm thử trực tiếp trên Android dùng ADB instrumentation vì dependency UTP của tác vụ kiểm thử thiết bị qua Gradle chưa có sẵn khi chạy ngoại tuyến. Các kiểm thử sử dụng dữ liệu giả lập; chúng không xác minh tài khoản ngân hàng thực tế hoặc mức tiêu thụ pin thực tế.
