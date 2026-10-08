# AutoLedger — Hướng dẫn sử dụng

## Thiết lập lần đầu

1. Cài APK debug; mở **Cài đặt → Thiết lập nguồn / xem mẫu**.
2. Nhấn **Mở cài đặt quyền**, bật quyền notification cho AutoLedger.
3. Nhập package chính xác của ứng dụng TPBank/VIB bạn dùng. MoMo đã cố định package chính thức. Nhấn **Bật / lưu** cho từng nguồn.
4. Nhận thông báo giao dịch mới. App không lấy được thông báo đã bị xóa trong lúc dịch vụ ngắt.

Không cần tài khoản AutoLedger hay thông tin đăng nhập ngân hàng. Không chọn package của app SMS chung làm nguồn ngân hàng.

## Học mẫu cho ngân hàng và ví mới

Trong **Cài đặt → Thiết lập nguồn / xem mẫu → Ngân hàng, thẻ và ví khác**, thêm đúng ứng dụng muốn theo dõi. Thông báo chưa rõ sẽ vào **Cần kiểm tra**. Với nguồn mở rộng đã cấu hình, mở thông báo, chọn số tiền và thu/chi/hoàn tiền rồi nhấn **Xác nhận và học mẫu**.

Chọn **Cho phép trường có nhãn thay đổi** nếu tên người nhận, cửa hàng, tài khoản hoặc nội dung thay đổi giữa các lần giao dịch. Các trường phải có nhãn như `Người nhận:`, `Nội dung:`, `Merchant:` và được ngăn bằng xuống dòng, `;` hoặc `|`. Mẫu không tự đoán các đoạn chữ không có nhãn.

Nhấn **Xem thử trước khi lưu** để xem loại giao dịch và số tiền trên tối đa 50 thông báo đã lưu của ứng dụng. Xem thử chưa ghi giao dịch. Sau khi kiểm tra kết quả, nhấn **Lưu** để lưu mẫu và xác nhận giao dịch đang mở. Những thông báo cũ khác chỉ được áp dụng khi bạn chủ động **Xử lý lại thông báo đã lưu**. Nếu chưa có mẫu lịch sử, cần kiểm tra thêm thông báo mới thực tế.

## Tổng quan

Thanh dưới gồm **Tổng quan · Giao dịch · + · Kế hoạch · Cài đặt**. Nút **+** thêm thu/chi; tab **Kế hoạch** quản lý ngân sách và khoản định kỳ. **Cài đặt → Quản lý** chứa **Danh mục** (kèm quy tắc tự động) và **Nguồn tiền / tài khoản**. Bảo mật nằm đầu Cài đặt. Nút Back của Android trở về màn trước; biểu tượng chuông mở các thông báo cần kiểm tra.

Chọn tháng bằng nút trước/sau. Xem thu nhập, chi tiêu gộp, hoàn tiền, chi ròng và dòng tiền ròng. Biểu đồ danh mục trình bày chi tiêu/hoàn tiền riêng. Các tổng tính trên toàn bộ giao dịch trong tháng, không bị giới hạn bởi số dòng đang hiển thị.

Múi giờ báo cáo có thể đổi trong Cài đặt. Giao dịch bị bỏ qua hoặc được xác nhận là chuyển nội bộ không tính vào thu/chi.

Biểu đồ **Thu & chi trong tháng** so sánh thu nhập, chi tiêu và hoàn tiền trên cùng thang đo. **Phân bổ theo danh mục** hiển thị tỷ lệ và số tiền; chạm vào một danh mục để xem số tiền ở giữa vòng, chạm lại để xem tổng. Chuyển giữa **Chi tiêu** và **Hoàn tiền** để xem riêng từng nhóm. Khi chưa có giao dịch, biểu đồ hiển thị trạng thái trống.

## Giao dịch và chỉnh sửa

- Tìm theo mô tả; lọc nguồn, loại, danh mục, trạng thái và khoảng ngày dạng yyyy-MM-dd.
- Lịch sử chia trang 50 giao dịch. Nhấn vào một dòng để xem chi tiết, ID và thông báo gốc.
- Có thể sửa loại, danh mục, mô tả hoặc đánh dấu bỏ qua. Chiều CREDIT/DEBIT, số tiền và dữ liệu parser gốc được giữ nguyên.
- **Khôi phục dữ liệu parser** xóa các override và đưa trạng thái về đang tính.
- Khoản nhận có thể phân loại là thu nhập/hoàn tiền; khoản chi không thể chuyển thành thu nhập. Chuyển khoản giữ nguyên chiều giao dịch.

## Chuyển nội bộ

Xác nhận gợi ý nếu cả hai tài khoản thuộc bạn. Hoặc chọn **Liên kết chuyển nội bộ**, chọn giao dịch tiền ra rồi chọn giao dịch tiền vào cùng số tiền và đơn vị tiền tệ. Danh sách hiển thị nguồn, số tiền, thời gian, mô tả và tài khoản; mỗi trang có tối đa 30 giao dịch. Giao dịch bị bỏ qua hoặc đã liên kết không được chọn. Đổi giao dịch tiền ra sẽ xóa lựa chọn tiền vào để bạn chọn lại. Sau khi kiểm tra, xác nhận cả hai tài khoản thuộc bạn. Hai dòng vẫn được lưu và loại khỏi tổng thu/chi. Hủy liên kết trong chi tiết trước khi chỉnh sửa một giao dịch đã liên kết.

Category “Chuyển khoản” của notification Túi Thần Tài không tự xác nhận đây là chuyển giữa hai tài khoản của bạn.

## Danh mục và rules

Có thể thêm/đổi tên danh mục tùy chỉnh. Sau khi xác nhận ẩn danh mục, giao dịch đã lưu vẫn giữ phân loại và số liệu báo cáo. Danh mục bị ẩn không thể được chọn cho giao dịch mới. Các rules liên quan được giữ lại, tạm ngừng áp dụng và tiếp tục hoạt động khi bật lại danh mục; rule đã tắt vẫn giữ trạng thái tắt.

Rules so khớp mô tả bằng **Chứa** hoặc **Bằng**, không phân biệt hoa/thường, có tùy chọn nguồn và ưu tiên. Số ưu tiên lớn hơn thắng; nếu bằng nhau thì rule được tạo trước thắng. Rules mới áp dụng cho giao dịch tiếp theo. **Áp dụng lịch sử** xử lý lại các category dẫn xuất, giữ category chỉnh sửa thủ công và các phân loại đã lưu vào danh mục đang ẩn. Xử lý lại notification cũng giữ các phân loại đang ẩn. Có thể sửa ghi chú/loại của giao dịch và giữ danh mục cũ đã ẩn; nếu đổi sang danh mục khác thì cần bật lại danh mục cũ trước khi chọn lại.

Hộp thoại danh mục, rule, chuyển nội bộ và múi giờ chỉ đóng sau khi lưu thành công. Khi gặp lỗi, nội dung nhập được giữ để sửa hoặc thử lưu lại; bản nháp cũng được giữ khi màn hình được tạo lại. Trong lúc lưu, các trường và nút lưu bị khóa để tránh gửi lặp. Nếu đọc danh mục/rules thất bại, màn hình hiển thị lỗi và nút **Thử lại**. Các tác vụ theo lô có nút **Dừng tác vụ**; phần đã hoàn tất trước khi dừng vẫn được giữ.

## Ngôn ngữ hiển thị

Vào **Cài đặt → Ngôn ngữ**, chọn **Tiếng Việt**, **English** hoặc **Theo hệ thống**. Android lưu lựa chọn cho app và giữ khi mở lại. Có thể đổi tại phần Ngôn ngữ ứng dụng trong cài đặt Android. Nếu ngôn ngữ hệ thống chưa được hỗ trợ, giao diện dùng tiếng Việt.

Giao diện, thông báo lỗi, biểu đồ và tên danh mục mặc định đổi theo ngôn ngữ. Tiếng Việt hiển thị `50.000 đ`; tiếng Anh hiển thị `50,000 VND`. Nội dung noti, mô tả giao dịch, danh mục tự tạo, ID danh mục, cấu hình nguồn và múi giờ báo cáo giữ nguyên. Cả hai ngôn ngữ đã nằm trong bản cài đặt, không cần mạng để đổi.

## Notification chưa parse được

Vào **Giao dịch → Cần kiểm tra** (hoặc thẻ nhắc trên Tổng quan). Mỗi thông báo giữ nguyên nội dung gốc và giải thích vì sao chưa được ghi nhận. Gợi ý chỉ điền bản nháp; bạn luôn xác nhận trước khi ghi giao dịch.

**Chọn thay vì nhập:** nếu đọc được số tiền VND rõ ràng, chạm vào lựa chọn số tiền, chọn **Ăn uống / Di chuyển / Mua sắm…**, rồi bấm **Xác nhận & ghi nhận**. Không cần mở bàn phím. Chỉ chọn option chưa tạo giao dịch; luôn kiểm tra trước khi xác nhận. Khi số tiền không rõ hoặc cần sửa, chọn **Sửa số tiền**; app không đưa ra số tiền tùy ý. Số tiền không đọc được cần nhập chính xác, rồi bấm **Xong** để thu gọn.

Các lựa chọn dùng nhóm tổng quát và thống nhất với catalog: **Ăn uống** gồm các bữa ăn, cà phê; **Di chuyển** gồm taxi và phương tiện khác; **Mua sắm**, **Hóa đơn**, **Sức khỏe** thay cho các hoạt động nhỏ lẻ. Mỗi danh mục xuất hiện một lần. Sáu lựa chọn đầu hiển thị nhanh; **Thêm lựa chọn** mở các danh mục còn lại và danh mục tự tạo đang bật. **Khác** là một lựa chọn hoàn chỉnh: chọn rồi xác nhận, không cần nhập mô tả. Lựa chọn hiện tại vẫn hiển thị khi thu gọn. Danh mục chi dùng gần đây được ưu tiên. Đổi lựa chọn cập nhật mô tả tự điền; ghi chú bạn đã sửa và tiền đã nhập được giữ.

Chọn **Loại giao dịch** để chuyển sang thu nhập/hoàn tiền/chuyển nội bộ. Thu nhập có **Lương / Thưởng / Làm thêm, kinh doanh / Lãi, đầu tư / Quà tặng**. Hoàn tiền dùng các nhóm chi tương ứng như **Mua sắm / Hóa đơn / Di chuyển / Du lịch**, nhưng vẫn ghi loại **Hoàn tiền**. Cả hai đều có **Khác**. **Ghi chú, danh mục và thời gian** mở các tùy chọn bổ sung: thêm/sửa ghi chú, đổi danh mục phù hợp loại giao dịch và chọn thời gian khác. Mặc định dùng thời điểm nhận noti. Ghi chú luôn không bắt buộc, áp dụng cho mọi mục đích. Nội dung gốc có bản xem trước ngắn, **Xem đầy đủ nội dung** mở đầy đủ. **Không phải giao dịch / bỏ qua** nằm cuối phần nội dung và cần xác nhận.

Màn **Danh mục** có ba nhóm **Chi tiêu / Thu nhập / Khác, tùy chỉnh** và 19 danh mục có sẵn. Danh mục mới được bổ sung khi mở ứng dụng; các danh mục đang ẩn, danh mục tự tạo và phân loại giao dịch cũ được giữ nguyên. **Đi chợ / siêu thị** là danh mục riêng cho lựa chọn mới; giao dịch cũ không tự chuyển khỏi Ăn uống.

Gợi ý sẽ để trống khi không xác định được chắc chắn, có nhiều khoản tiền (kể cả bằng nhau), số tiền không hợp lệ hoặc từ khóa khuyến mãi/hoàn tiền/phí được nhận diện. Số dư có nhãn được loại khỏi số tiền gợi ý. Danh mục bị ẩn không được đề xuất. Không có bước tự lưu, không gọi dịch vụ AI/mạng và không tự tạo quy tắc phân loại.

Số tiền phân nhóm bằng khoảng trắng/dấu nháy chưa được hỗ trợ và sẽ không gợi ý phần cuối của số. Từ khóa thất bại/hủy/đang chờ hoặc dấu tiền mâu thuẫn với thu/chi được nhận diện sẽ ngăn gợi ý. Bản nháp đang mở được giữ trong trạng thái Android để khôi phục khi màn hình hoặc tiến trình được tạo lại; đóng hộp thoại sẽ xóa bản nháp. Đây không phải lưu giao dịch hay bản nháp lâu dài qua force-stop.

- Chọn **Chi tiêu / Thu nhập / Hoàn tiền / Chuyển nội bộ**, nhập số tiền VND nguyên dương, rồi chọn danh mục có sẵn. Có thể thêm mô tả mục đích và ngày/giờ giao dịch; mặc định dùng thời gian nhận thông báo.
- Chuyển nội bộ cần xác nhận hai tài khoản thuộc bạn và chọn chiều tiền. Khoản này không tính vào tổng thu/chi.
- **Xác nhận & ghi nhận** chỉ lưu khi dữ liệu hợp lệ. Giao dịch được đánh dấu do bạn xác nhận; có thể sửa cả số tiền và chiều tiền trong chi tiết. Dữ liệu này được giữ khi xử lý lại thông báo.
- **Để sau** giữ thông báo trong hàng chờ. Nếu là quảng cáo/thông báo không phải giao dịch, chọn **Không phải giao dịch / bỏ qua** rồi xác nhận. Tab **Đã bỏ qua** cho phép khôi phục, không tạo giao dịch.
- Nếu thông báo cập nhật liên quan đến một giao dịch đã tồn tại, mở giao dịch để kiểm tra hoặc chọn **Đã kiểm tra, giữ giao dịch**; app không ghi thêm một khoản thứ hai.
- Giao dịch đã đọc được thu/chi nhưng chưa rõ mục đích: dùng bộ lọc **Chưa phân loại** trong lịch sử, mở dòng và chọn danh mục. Không cần nhập lại số tiền.

Quy tắc giữ nguyên số tiền/chiều tiền và nút khôi phục parser ở phần lịch sử áp dụng cho giao dịch do parser tạo. Giao dịch xác nhận thủ công không có dữ liệu parser để khôi phục. Thông báo tổng hợp nhóm không được ghi trực tiếp thành một giao dịch.

Trong thiết lập nguồn, chọn **Tất cả** hoặc **Mẫu MoMo** để xem/copy mẫu. MoMo hỗ trợ mẫu nhận chuyển khoản vào Túi Thần Tài đã được xác minh; các định dạng khác không được đoán thành giao dịch.

Xử lý lại có bộ lọc nguồn, trạng thái và phiên bản parser cũ hơn; có tiến độ và nút dừng. Việc dừng giữ các giao dịch đã commit. Kiểm tra và che tên/định danh còn lại trước khi chia sẻ mẫu.

## CSV và xóa dữ liệu

- Tổng quan: xuất CSV tháng đang chọn. Cài đặt: xuất tất cả giao dịch. Android cho bạn chọn nơi lưu file.
- CSV có UTF-8 BOM, dùng giá trị đã chỉnh sửa, không chứa raw notification hoặc số tài khoản. CSV không phải backup để khôi phục. File xuất bị ngắt có thể chưa đầy đủ.
- Thời hạn raw mặc định là giữ đến khi tự xóa. Có thể chọn 30/90 ngày rồi xác nhận **Dọn thông báo theo thời hạn**; không có xóa nền âm thầm.
- Xóa raw giữ lại lịch sử tài chính. **Xóa toàn bộ dữ liệu** xóa lịch sử, raw, rules, liên kết và cấu hình nguồn; tạo lại danh mục mặc định. Cần xác nhận trong app.

## Giới hạn bản hiện tại

Bản debug phù hợp để cài thử. Quyền notification, OS/OEM chạy nền và thực tế phát notification từ bank app cần kiểm tra trên thiết bị thật. Các định dạng ngoài fixtures được giữ để thu mẫu; không cam kết mọi giao dịch đều được ghi nhận. Release build chưa có khóa ký phát hành.

## Đọc dữ liệu lỗi và thử lại

Khi không đọc được lịch sử, báo cáo, hộp kiểm tra hoặc danh sách mẫu, ứng dụng hiển thị lỗi và nút **Thử lại**. Lỗi đọc không đồng nghĩa với việc giao dịch đã bị xóa. Sau khi xử lý vấn đề dung lượng/lưu trữ, chọn Thử lại để tải lại; tháng và bộ lọc vẫn được giữ. Không có vòng retry nền liên tục.

Dọn dữ liệu gốc vẫn cần thao tác xác nhận. Ứng dụng xử lý theo lô, giữ các thông tin giao dịch đã ghi nhận và chỉ xóa evidence theo thời hạn đã chọn. Mẫu nhận sau khi tác vụ bắt đầu không được đưa thêm vào tác vụ đó.

## Tình trạng thu nhận và nhớ bộ lọc

Trong Cài đặt, mở **Tình trạng thu nhận** để xem quyền, kết nối dịch vụ, nguồn bật, số mẫu còn lưu, pending, lỗi và thời điểm mẫu còn lưu gần nhất. Có nút xử lý pending và thử lại mẫu bị lỗi. Đây không phải bảo đảm Android/OEM luôn giao đủ thông báo.

Tháng báo cáo, tìm kiếm, nguồn/loại/danh mục/trạng thái, khoảng ngày và trang lịch sử được lưu trên thiết bị, với debounce 400 ms để tránh ghi liên tục. Giá trị vừa đổi chưa commit có thể mất nếu app bị kill ngay. Giá trị tìm kiếm nằm trong DataStore app-private, không thuộc database SQLCipher.

## Backup mã hóa

Cài đặt → **Tạo backup mã hóa**: chọn nơi lưu file .albk, rồi nhập mật khẩu 12–256 ký tự và nhập lại. Backup gồm cả mẫu gốc chứa thông tin tài chính. File được mã hóa bằng mật khẩu riêng; nơi lưu phụ thuộc provider bạn chọn. Không lưu mật khẩu trong app và không khôi phục được password đã mất.

Cài đặt → **Khôi phục backup**: chọn file, nhập password và xác nhận thay thế lịch sử hiện tại. Khôi phục không merge; nguồn thu nhận sẽ tắt để bạn kiểm tra trước khi bật lại. Múi giờ và tùy chọn khóa/screenshot hiện tại được giữ. Sai mật khẩu hoặc file hỏng không thay thế lịch sử. Giới hạn 16 MiB encrypted/64 MiB nội dung; chỉ dùng file đã báo tạo thành công, không dùng file tạo dở. Password không giữ qua recreation; phiên bị gián đoạn cần tạo lại.

CSV vẫn là báo cáo và không dùng để restore. Backup không tự cấp notification permission hoặc nhập device-wrapping key. Với bản cài sạch/máy mới, dùng password backup để khôi phục rồi thiết lập lại nguồn/quyền.

## Chuẩn bị mẫu parser

Trong danh sách mẫu, mở thông báo gốc → **Chuẩn bị mẫu parser**. Kiểm tra/chỉnh JSON, điền appVersion nếu biết, che tên/tài khoản/phone/balance/reference còn sót, chọn xác nhận đã kiểm tra rồi copy. Redaction không hoàn hảo. Đừng gửi OTP, mật khẩu hoặc link đăng nhập. Chuẩn bị mẫu không tự kích hoạt định dạng parser mới.
