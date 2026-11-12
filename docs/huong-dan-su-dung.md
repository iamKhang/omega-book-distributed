# Hướng dẫn sử dụng (giao diện JavaFX)

Mô tả các màn hình của bản JavaFX. Đối chiếu chi tiết với bản Swing: [ke-hoach-chuyen-javafx.md](ke-hoach-chuyen-javafx.md) mục 10–17.


## Chung: đăng nhập, cửa sổ chính, Trang chủ

Đăng nhập (nhớ mã nhân viên, báo lỗi ngay trên biểu mẫu, đổi mật khẩu, hỏi trước khi đăng nhập đè máy khác), cửa sổ chính có thanh bên thu gọn được (`Ctrl+B`) chỉ hiện chức năng có quyền, tìm nhanh màn hình và lệnh (`Ctrl+K`, gõ không dấu được), trạng thái ca của quầy, đổi sáng/tối (nhớ trên máy), menu người dùng (Giao diện, Đăng xuất), Trang chủ có số liệu hôm nay theo quyền (doanh số, số hoá đơn, ca đang mở, hàng sắp hết, đơn đổi trả chờ duyệt; không có quyền thì không hiện ô đó) và lối tắt. Mỗi phút ứng dụng hỏi lại quyền: quyền đổi thì menu đổi theo và báo "Quyền của bạn vừa được thay đổi, menu đã được cập nhật". Phiên hết hạn hoặc tài khoản đăng nhập ở máy khác thì quay về màn hình đăng nhập kèm cảnh báo. Đóng cửa sổ thì hỏi lại, rồi báo server đóng ca (chờ tối đa 3 giây), như bản Swing.

## Bán hàng và ca thu ngân

**Bán hàng** (thay `Sales_GUI` và thanh ca của bản Swing; đủ chức năng của bản cũ, danh sách đối chiếu ở mục 11 của [kế hoạch](ke-hoach-chuyen-javafx.md)): lưới sản phẩm có ảnh (tìm tên/mã, lọc Sách/Văn phòng phẩm) bên trái, giỏ hàng sửa số lượng ngay trên dòng bên phải, thanh tổng tiền và nút Thanh toán dưới cùng; khách hàng (số điện thoại, khách lẻ, thêm khách mới nếu có quyền), khuyến mãi hoá đơn và voucher là các chip bấm được; đơn tạm là các tab ở trên; thanh toán là ngăn kéo trượt từ phải (tiền mặt/ATM; với tiền mặt, thu ngân bấm vào từng tờ tiền khách đưa theo mệnh giá 500.000 … 500, nút − để bớt; tổng tiền khách đưa, tiền thối và cách thối bằng ít tờ nhất tính ngay), thanh toán xong tự xuất hoá đơn PDF và có nút "In lại hoá đơn". Thanh ca ở đầu màn hình: chọn quầy, mở ca, nộp tiền giữa ca, kết ca đếm mù (người đồng kiểm, giải trình chênh lệch, in phiếu). Đơn đang lập được giữ khi chuyển sang màn hình khác, mất khi đăng nhập lại; đăng xuất khi quầy còn ca đang mở thì được nhắc.

**Chuyển khoản QR (PayOS) và ví MoMo.** Hai nút "Chuyển khoản QR" và "Ví MoMo" chỉ hiện khi server đã cấu hình cổng (xem [README](../README.md#thanh-toán-payos--momo)). Cách làm:

1. Chọn hình thức (`Alt+P` / `Alt+M`), bấm "Tạo mã QR" (`Enter`). Ngăn thanh toán hiện mã QR, số tiền, nội dung chuyển khoản, thời gian còn lại và dòng "Đang chờ khách thanh toán…". Khi cổng đang ở môi trường thử (MoMo sandbox) có dòng nhắc "đang ở môi trường thử", không trừ tiền thật.
2. Khách quét mã bằng ứng dụng ngân hàng (PayOS, VietQR) hoặc ứng dụng MoMo. Khi cổng báo đã nhận tiền, máy quầy tự hoàn tất đơn và in hoá đơn như thanh toán tiền mặt; thu ngân không phải bấm gì.
3. Trong lúc chờ: không đổi được hình thức thanh toán; quầy này không thanh toán được đơn khác, không kết ca được. Muốn thôi thì "Huỷ mã" (`Alt+X`) hoặc đóng ngăn thanh toán (mã bị huỷ). Khách chưa kịp trả, mã hết hạn: "Tạo lại mã" (`Alt+R`). Khách vừa trả đúng lúc huỷ thì máy quầy vẫn hoàn tất đơn.
4. Khách đưa màn hình "đã chuyển" nhưng cổng chưa báo (mạng chậm): đợi thêm, rồi mới dùng "Đã nhận tiền? Xác nhận tay" (`Alt+N`): ghi chú, mã giao dịch của ngân hàng, và mã, mật khẩu của người có quyền xác nhận tay nếu thu ngân không có quyền. Giao dịch xác nhận tay luôn hiện ở màn hình Đối soát cho tới khi cổng xác nhận.
5. Cổng lỗi, mất mạng: máy quầy báo "Không tạo được mã thanh toán" kèm lí do; dùng tiền mặt hoặc ATM.

Tiền PayOS, MoMo không vào két: không có trong tiền phải có khi kết ca, nhưng có dòng riêng trên phiếu kết ca, kết toán ngày.

## Phím tắt màn hình Bán hàng

Phím tắt Bán hàng (`F1` hoặc `?` mở bảng phím tắt): `F9` hoặc `Ctrl+Enter` thanh toán, `F2` lưu tạm, `F3` danh sách đơn tạm, `F4` huỷ đơn, `F5` khuyến mãi, `F6` khách lẻ, `F7` voucher, `F8` số điện thoại khách, `F10` ca thu ngân, `Ctrl+F`/`Esc` về ô tìm, `Ctrl+↑/↓` chọn dòng giỏ, `+`/`−` tăng/giảm, `Ctrl+Q` sửa số lượng, `Delete` bỏ dòng; trong ngăn thanh toán `Alt+1..9`, `Alt+0` thêm một tờ 500.000 … 1.000, 500, `Alt+Shift+số` bớt một tờ, `Alt+Backspace` xoá hết số tờ, `Alt+T`/`Alt+A` tiền mặt/ATM, `Alt+P`/`Alt+M` chuyển khoản QR (PayOS)/ví MoMo, `Alt+R` tạo lại mã QR, `Alt+X` huỷ mã, `Alt+N` xác nhận tay đã nhận tiền, `Enter` xác nhận (với PayOS, MoMo: tạo mã). Khác bản Swing: thanh toán là `F9` (bản Swing là `F1`). Máy quét mã vạch dùng được ở bất kì đâu trên màn hình, trừ khi con trỏ đang ở ô nhập chữ (khi đó mã đi vào ô đó, như ô tìm: Enter là thêm theo mã). Máy quét được nhận ra vì gõ rất nhanh: hai phím cách nhau tối đa 150 ms, đổi bằng `-Domega.scanner.maxGapMillis=...` nếu máy quét chậm.

## Danh mục: sản phẩm, nhập Excel, khách hàng, nhà cung cấp, thương hiệu

**Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu** và **Nhập sản phẩm từ Excel**:

- **Sản phẩm:** một ô tìm cho cả tên và mã (gõ mã sản phẩm, ISBN hoặc mã vạch thì tìm theo mã), lọc loại → danh mục, thương hiệu, hết hàng ở cửa hàng; bảng có ảnh chính thu nhỏ. Bấm một dòng mở ngăn kéo chi tiết: thư viện ảnh, giá, VAT, giá vốn, tồn cửa hàng/toàn chuỗi, mã, chi tiết sách hoặc văn phòng phẩm, tồn từng cửa hàng (dưới mức tối thiểu tô đỏ). **Thêm/Sửa** (quyền `PRODUCT_EDIT`) mở biểu mẫu: bên trái thư viện ảnh (kéo thả file ảnh vào để thêm, kéo ảnh thu nhỏ để đổi chỗ, đặt ảnh chính, xoá; tối đa 10 ảnh, JPEG/PNG/GIF ≤ 5 MB, kiểm tra trên máy; ảnh chỉ được lưu khi bấm Thêm/Cập nhật), bên phải các nhóm thông tin; lỗi hiện ngay dưới từng ô (ISBN, mã vạch kiểm tra trên máy bằng đúng quy tắc của server; trùng mã do server báo cũng hiện dưới ô). Không đổi được loại của sản phẩm đã có. **In tem mã vạch** (PDF, tự mở nếu máy mở được), **Xuất Excel** theo loại/danh mục, **Nhập từ Excel** (quyền `PRODUCT_IMPORT`).
- **Nhập từ Excel:** trình nhập ba bước. Bước 1: tải file mẫu, kéo thả hoặc chọn file `.xlsx` (file > 50 MB bị chặn trên máy, không gửi), chờ server kiểm tra. Bước 2: xem trước từng sheet (Sách, Văn phòng phẩm), các ô đếm theo trạng thái (Tất cả, Hợp lệ, Cảnh báo, Lỗi, Bỏ qua) bấm vào để lọc, chọn một dòng xem thông báo và ảnh của dòng; Tải file lỗi, Huỷ lần nhập, Chọn file khác, **Nhập N dòng hợp lệ** (hỏi lại trước khi ghi). Bước 3: kết quả ghi. Đóng khi còn dòng hợp lệ chưa nhập thì hỏi rồi huỷ lần kiểm tra. Nhập xong danh sách sản phẩm tự tải lại.
- **Khách hàng:** lọc giới tính, hạng, độ tuổi; chi tiết có điểm, hạng và thanh tiến độ tới hạng sau; thêm/sửa (`CUSTOMER_EDIT`), trùng số điện thoại báo ngay dưới ô; khách vãng lai không sửa được; xuất Excel đúng danh sách đang lọc.
- **Nhà cung cấp** (`SUPPLIER_EDIT`) có chiết khấu sách mặc định và số ngày nợ; **Thương hiệu** (`BRAND_EDIT`) có số văn phòng phẩm của thương hiệu.
Không có quyền sửa thì nút Thêm/Sửa không hiện (xem, xuất Excel, in tem vẫn dùng được). Thêm xong, danh sách chỉ còn bản ghi mới (như bản Swing).

## Đơn bán, đổi trả, hoàn tiền

**Quản lí đơn bán, Tạo đơn đổi trả, Quản lí đơn đổi trả** và **Hoàn tiền** (đối chiếu ở mục 13 của [kế hoạch](ke-hoach-chuyen-javafx.md)). Đơn bán: lọc mã hoá đơn, khách, ngày mua, tổng tiền; chi tiết trong ngăn kéo (khuyến mãi, voucher, điểm, các dòng), In lại hoá đơn, Xuất Excel mọi hoá đơn khớp bộ lọc, nút "Tạo đổi trả" mở sẵn hoá đơn đó. Tạo đơn đổi trả là bốn bước (hoá đơn → hàng trả, số nguyên vẹn/hàng lỗi → trả hàng hoặc đổi hàng → lí do, tài khoản ngân hàng khi có tiền hoàn), số tiền hoàn hoặc khách trả thêm do server tính và luôn hiện to ở cột phải; hàng khuyến mãi lỗi tự đổi 1-1. Đơn đổi trả: xác nhận (chọn tiền mặt/ATM khi khách trả thêm, hộp thoại nói trước việc sẽ xảy ra với kho và tiền) hoặc từ chối (`RETURN_APPROVE`), in phiếu; người khác vừa xử lí thì báo và hiện trạng thái mới nhất. Hoàn tiền (kế toán, `REFUND_PROCESS`): khoản quá hạn tô đỏ, chép số tài khoản, ghi mã giao dịch, xuất Excel. Hoá đơn trả bằng MoMo: không cần tài khoản ngân hàng, khi đơn đổi trả được xác nhận tiền tự hoàn về ví MoMo của khách (cột "Hoàn qua"); MoMo từ chối thì khoản hiện lí do, kế toán bấm "Gửi lại lệnh hoàn MoMo" hoặc chuyển khoản tay như thường. Hoá đơn PayOS hoàn bằng chuyển khoản tay (PayOS không có API hoàn tiền).

## Nhập hàng và kho

**Đơn đặt hàng, Nhận hàng, Trả hàng nhà cung cấp, Công nợ nhà cung cấp, Tồn kho, Thẻ kho, Chuyển kho, Kiểm kê** và **Xuất huỷ** (danh sách đối chiếu ở mục 14 của [kế hoạch](ke-hoach-chuyen-javafx.md)). Chi tiết chứng từ là ngăn kéo có nhãn trạng thái, dòng các bước (Nháp → Đã đặt → Nhận một phần → Hoàn tất, hoặc Đã huỷ/Đã đóng; Xuất kho → Đang chuyển → Đã nhận; Mở phiếu → Đang đếm → Cân bằng kho) và tổng tiền cỡ lớn. Đơn đặt hàng thêm dòng theo mã/ISBN/mã vạch, sách lấy chiết khấu mặc định của nhà cung cấp, có nút thêm hàng sắp hết. Nhận hàng đối chiếu từng dòng đặt – đã nhận – còn lại, số nhận đạt và hỏng/thiếu sửa ngay trên bảng (không nhận quá số còn lại). Thanh toán công nợ gợi ý phần quá hạn, trừ khoản nợ cũ nhất trước, không ghi được quá công nợ. Tồn kho tô đỏ hàng dưới tồn tối thiểu, lọc cửa hàng/loại/cần nhập, xuất Excel, mở thẻ kho của sản phẩm ở cửa sổ riêng; thẻ kho là sổ có số nhập/xuất có dấu và tồn sau, kèm báo cáo nhập – xuất – tồn. Kiểm kê đếm trên bảng đếm riêng (quét mã +1, sửa số đếm và nguyên nhân, dòng chưa lưu được đánh dấu, lưu nhiều đợt), cân bằng kho sau khi tải lại phiếu. Các thao tác đều tải lại chứng từ trước khi mở hộp thoại, nên không làm trên trạng thái cũ.

## Khuyến mãi và voucher

**Chương trình khuyến mãi** và **Voucher** (danh sách đối chiếu ở mục 15 của [kế hoạch](ke-hoach-chuyen-javafx.md)). Khuyến mãi sản phẩm và hoá đơn chung một danh sách có nhãn trạng thái và khoảng ngày; biểu mẫu chia phần rõ ràng, bên cạnh có khung xem trước viết thành câu chương trình sẽ làm gì ("Giảm 10% tối đa 50.000 ₫ cho đơn từ 300.000 ₫ tại 3 cửa hàng"), lỗi (cả lỗi server) hiện dưới đúng ô. Danh sách đợt voucher có thanh tiến độ mã (đã dùng, đã phát hành, hết hạn, đã huỷ); chi tiết đợt có các thẻ Mã (sinh, nhập từ Excel với lỗi từng dòng, huỷ theo khoảng, xuất Excel, in phiếu), Phát hành (mã đang chọn, khoảng mã, hoặc cho một khách theo số điện thoại), Điều kiện, Lịch sử; tra một mã cho xem dòng thời gian của mã; mở khoá ô voucher cho thu ngân nhập sai nhiều lần.

## Nhân viên, phân quyền, phiên đăng nhập, quỹ tiền mặt

**Quản lí nhân viên, Vai trò và quyền, Phiên đăng nhập, Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ** và **Quầy thu ngân** (đối chiếu ở mục 16 của [kế hoạch](ke-hoach-chuyen-javafx.md)). Nhân viên có ảnh đại diện chữ cái đầu và nhãn trạng thái; chi tiết là ngăn kéo ba thẻ Thông tin, Phân quyền (lưới quyền thực tế theo cửa hàng), Nhật ký. Thêm nhân viên hoặc đặt lại mật khẩu hiện mật khẩu tạm đúng một lần trong hộp có nút chép. Hộp phân quyền xem trước quyền thực tế ngay khi sửa; lỗi chốt chặn của server (tự sửa quyền mình, nhân viên có quyền mình không có, giao quyền mình không có, bỏ Quản trị cuối cùng, vai trò Quản trị) hiện kèm câu gợi ý. Vai trò và quyền là ma trận theo nhóm có ô tìm và chọn cả nhóm, ô khoá ghi rõ lí do (Quản trị, chỉ xem, quyền bạn chưa có ở mọi cửa hàng); sửa nhiều vai trò rồi lưu một lần. Ca thu ngân và kết toán ngày tô màu chênh lệch (khớp/thừa/thiếu), kết toán là bản tóm tắt với tiền phải nộp, chênh lệch các ca và lệch máy POS tính ngay khi gõ; tiền PayOS, MoMo hiện riêng.

**Đối soát thanh toán** (quyền `PAYMENT_RECONCILE`, nhóm Quỹ tiền mặt): mọi lần tạo mã PayOS, MoMo, lọc theo cửa hàng, cổng, trạng thái, ngày và "Cần xử lí". Dòng có vấn đề được tô màu: tiền tới sau khi mã đã huỷ / hết hạn, sai số tiền, đã nhận tiền nhưng không tạo được hoá đơn (hết hàng, ca đã kết), đơn đã thanh toán cách khác, xác nhận tay chưa được cổng xác nhận, hoàn tiền bị từ chối. Chi tiết có lời khuyên xử lí, các lệnh hoàn và nhật kí gọi cổng. Thao tác: "Hỏi lại cổng", "Hoàn qua MoMo" (tiền MoMo không thành hoá đơn), "Đánh dấu đã xử lí" kèm ghi chú (ví dụ đã chuyển khoản trả khách PayOS, đã bán bù hoá đơn).

## Thống kê

**Thống kê**: Doanh thu, Hàng hoá, Khuyến mãi, Voucher, Khách hàng, Nhân viên và cửa sổ Chứng từ (đối chiếu ở mục 17 của [kế hoạch](ke-hoach-chuyen-javafx.md)). Mỗi báo cáo có thanh lọc (cửa hàng, kỳ chọn nhanh, khoảng ngày, so sánh với kỳ trước hoặc cùng kỳ năm trước ở Doanh thu và Khách hàng), ô số kèm mức tăng giảm so với kỳ so sánh, biểu đồ có chú thích khi trỏ chuột (doanh thu theo ngày/tuần/tháng cạnh cột kỳ so sánh, cơ cấu thanh toán, hạng khách, giới tính và tuổi, chương trình khuyến mãi, đợt voucher, nhóm hàng, người bán), bảng sắp xếp được với dòng tổng luôn ở cuối, và Xuất Excel như bản cũ. Bấm một cột biểu đồ hoặc mở một dòng của bảng Doanh thu theo thời gian để xem chứng từ của khoảng ngày đó; chọn chứng từ thì chi tiết hoá đơn hoặc đơn đổi trả hiện ngay bên cạnh. Giá vốn và lợi nhuận chỉ hiện với người có quyền; số liệu ca thu ngân chỉ khi có quyền xem quỹ.

## Quản trị hệ thống: cửa hàng, cài đặt hệ thống, thông tin doanh nghiệp

Nhóm cuối của thanh bên, có ở bản JavaFX và bản web (bản Swing không có; bản web: [mục dưới](#bản-web-quản-trị-hệ-thống-và-giao-diện-w8)). Mỗi màn hình hiện khi có quyền tương ứng (`STORE_MANAGE`, `SYSTEM_SETTINGS`), không xét vai trò; quyền: [phan-quyen.md](phan-quyen.md) mục 14.

- **Cửa hàng** (`STORE_MANAGE`): danh sách mã, tên, địa chỉ, điện thoại, nhãn trạng thái *Đang hoạt động* / *Ngừng hoạt động*, số quầy đang dùng trên tổng số quầy, số ca đang mở; tìm theo mã, tên, địa chỉ, lọc theo trạng thái. Bấm một dòng mở ngăn kéo: số quầy, ca đang mở, số nhân viên có cửa hàng gốc ở đó, thông tin, nhật ký (ai thêm, sửa gì, ngừng hoặc cho hoạt động lại lúc nào). **Thêm cửa hàng**: mã để trống thì server cấp mã `ST` kế tiếp; tên, địa chỉ bắt buộc; lỗi của server (trùng mã, trùng tên) hiện dưới đúng ô. Cửa hàng mới có sẵn "Quầy 1" và cài đặt quỹ mặc định, bán được ngay khi có hàng (chuyển kho tới). **Ngừng hoạt động**: ứng dụng hỏi server trước; còn việc dở (ca chưa kết, ngày chưa kết toán, phiếu chuyển đang đi đường, đơn đặt hàng chưa xong, kiểm kê đang mở, đơn đổi trả chờ) thì liệt kê từng việc kèm mã chứng từ và nơi xử lí, không gửi lệnh; không còn thì hỏi xác nhận, nói rõ ảnh hưởng (quầy không mở ca được, bao nhiêu nhân viên sẽ không đăng nhập được). Cửa hàng đã ngừng có nút **Cho hoạt động lại**. Cửa hàng đã ngừng không hiện trong ô chọn cửa hàng khi lập phiếu chuyển kho, khuyến mãi, đợt voucher, nhân viên mới (sửa thứ đã gắn sẵn cửa hàng đó thì vẫn hiện); ô lọc ở màn hình chứng từ, thống kê vẫn có để xem lịch sử.
- **Cài đặt hệ thống** (`SYSTEM_SETTINGS`): thẻ *Cài đặt* chia nhóm Đổi trả, Bán hàng, Voucher, Ảnh sản phẩm; mỗi ô có đơn vị (ngày, giờ, lần, phút, ảnh, MB), giới hạn và giá trị mặc định ngay dưới ô, giải thích và lần sửa cuối bên cạnh, nút *Dùng mặc định*. Ngoài giới hạn thì báo dưới ô, không gửi. Bấm **Lưu cài đặt**: hộp thoại liệt kê từng thay đổi "tên: cũ → mới" để xác nhận; lưu xong có hiệu lực ngay cho mọi máy. *Bỏ thay đổi* trả các ô về giá trị đang áp dụng. Thẻ *Lịch sử thay đổi*: lúc, người sửa, tham số, giá trị cũ, mới (cả thay đổi thông tin doanh nghiệp), phân trang.
- **Thông tin doanh nghiệp** (`SYSTEM_SETTINGS`): tên (bắt buộc), khẩu hiệu, mã số thuế, hotline, địa chỉ trụ sở, website, lời chào cuối hoá đơn, kiểm tra ngay dưới ô. Bên phải là bản **xem trước** đầu và cuối hoá đơn, đổi theo từng phím gõ (ô trống thì dòng đó không in). Lưu xong, hoá đơn, phiếu đổi trả, phiếu kết ca, kết toán, phiếu voucher in từ máy này dùng ngay thông tin mới; máy khác dùng từ lần đăng nhập sau.

## Cập nhật máy quầy và Phiên bản máy quầy

**Trên máy quầy** (cài bằng bộ cài Omega Book): mở ứng dụng là trình cập nhật tự tải bản mới nhất mà quản trị đã phát hành (có cửa sổ nhỏ báo tiến độ). Đang dùng mà có bản mới (ứng dụng hỏi khi đăng nhập và mỗi 30 phút) thì dải thông báo hiện ở đầu cửa sổ: phiên bản mới, ghi chú; **Khởi động lại để cập nhật** đăng xuất, đóng ứng dụng và mở lại bằng bản mới (nút bị khoá khi đang có đơn bán dở hoặc đang thanh toán, kèm lí do), **Để sau** ẩn dải đến lần kiểm tra sau. Khi server bắt buộc bản mới, đăng nhập bị từ chối và hiện trang **Cần cập nhật** (phiên bản đang dùng, phiên bản cần) với nút **Cập nhật ngay**; máy không cài bằng bộ cài thì trang này hướng dẫn chép bản mới bằng tay. Không kết nối được server hoặc bản tải về không qua kiểm tra chữ ký: ứng dụng vẫn mở bằng bản đã cài và màn hình đăng nhập ghi lí do. Màn hình đăng nhập ghi phiên bản đang chạy.

**Phiên bản máy quầy** (Quản trị hệ thống, quyền `CLIENT_RELEASE_MANAGE`; cách build và ký gói: [README](../README.md#phát-hành-bản-máy-quầy)):
- Thẻ *Bản phát hành*: **Tải gói lên** (file `.zip` do lệnh `release-bundle` tạo), lọc theo nền tảng, bảng phiên bản, nền tảng, trạng thái (*Bản nháp*, *Đã phát hành*, *Đã thu hồi*), dung lượng, người và lúc tải lên/phát hành. Chọn một bản: ghi chú, kết quả kiểm tra (bản kê, SHA-256 từng file, chữ ký với dấu vân tay khoá), danh sách file. **Phát hành** hỏi xác nhận (server kiểm tra lại toàn bộ file trên đĩa); **Thu hồi** cần lí do (máy đã cài vẫn giữ bản này); **Xoá** chỉ với bản nháp chưa từng phát hành.
- Thẻ *Nền tảng và máy đang dùng*: mỗi hệ điều hành có bản mới nhất và phiên bản tối thiểu (để trống: không bắt buộc); đặt cao hơn bản mới nhất đã phát hành thì báo dưới ô. Bảng dưới: số máy đang đăng nhập theo ứng dụng (JavaFX, Swing), nền tảng, phiên bản, lần đăng nhập gần nhất.
- Thẻ *Nhật ký*: tải lên, phát hành, thu hồi, xoá nháp, đổi phiên bản tối thiểu.
- **Phiên đăng nhập** có thêm cột *Phiên bản máy* (ví dụ "JavaFX 2.1.0 · macOS (Apple Silicon)").

## Bản web: Bán hàng (W1)

Màn hình Bán hàng của bản web (`/sales/pos`) làm như bản JavaFX ở trên, cùng câu chữ và quy tắc; khác ở cách dùng trình duyệt:

1. **Máy**: cửa hàng trưởng đăng kí trình duyệt làm quầy một lần ([README › Máy quầy web](../README.md#máy-quầy-web)). Máy chưa đăng kí hoặc bị thu hồi: trang hiện dải cảnh báo, không mở ca, không thu tiền (vẫn xem giá, lập đơn, lưu tạm được).
2. **Mở ca**: chip ca trên thanh trên cùng ("Chưa mở ca") hoặc `Alt+C` › nhập số tờ từng mệnh giá › **Mở ca**. Đang mở ca, chip ghi "Ca …"; bấm vào để **Nộp tiền giữa ca** (quản lý nhận tiền nhập mã, mật khẩu) hoặc **Kết ca**.
3. **Lập đơn**: chọn khách trước (gõ đủ 10 số điện thoại là tự tìm, `F8` về ô điện thoại; `Alt+L` khách lẻ; **Thêm khách** khi có quyền). Thêm hàng bằng máy quét (ở bất kì đâu), gõ mã/ISBN/tên ở ô tìm rồi `Enter`, hoặc bấm ô sản phẩm. Sửa số lượng ngay trên dòng; `Ctrl+↑/↓` chọn dòng, `+`/`−` tăng giảm, `Delete` bỏ dòng.
4. **Khuyến mãi, voucher**: máy chủ tự chọn khuyến mãi hoá đơn tốt nhất; `Alt+K` chọn tay. `Alt+V` tới ô voucher, `Enter` áp dụng. Mã gõ mà chưa áp dụng thì không thanh toán được (bấm Áp dụng hoặc xoá ô).
5. **Đơn tạm**: `F2` lưu tạm, tab ở đầu trang (5 tab, còn lại ở nút "…", `F3`), bấm tab để mở lại, dấu × để xoá. Tải lại trang (F5 của trình duyệt) không mất đơn đang lập; đóng thẻ hoặc đăng xuất thì đơn chưa lưu tạm bị bỏ.
6. **Thanh toán** (`F9`): ngăn bên phải hiện số tiền phải trả. Tiền mặt: bấm tờ tiền hoặc `Alt+1..9`, `Alt+0` (500.000 … 1.000, 500) mỗi lần một tờ, `Alt+Shift+số` hoặc nút − bớt một tờ; trang tính tiền thối và cách thối ("Thối: 1 × 20.000, …"); `Enter` xác nhận. ATM `Alt+A`. PayOS `Alt+P` / MoMo `Alt+M` › `Enter` tạo mã: mã QR, số tiền, nội dung, mã giao dịch và thời gian còn lại hiện trên ngăn; khách trả xong trang tự hoàn tất đơn. `Alt+X` huỷ mã, `Alt+R` tạo lại, `Alt+N` xác nhận tay (như bản JavaFX). Đóng ngăn (`Esc`, "Quay lại") khi mã đang chờ là huỷ mã.
7. **Hoá đơn**: thanh toán xong trang mở hộp thoại in PDF của trình duyệt; dải "Đơn … · Tiền thối …" có nút **In lại hoá đơn**.
8. **Kết ca**: chip ca › Kết ca › đếm số tờ (không thấy tiền phải có), tiền để lại cho ca sau (điền sẵn theo cài đặt quầy), mã và mật khẩu người đồng kiểm › **Kết ca** › **Xác nhận kết ca**. Kết quả hiện tiền phải có, chênh lệch; có chênh lệch thì **Giải trình chênh lệch**; **In phiếu** in phiếu kết ca.

Phím tắt bản web khác JavaFX vì trình duyệt giữ một số phím: `F5` (khuyến mãi) → `Alt+K`, `F6` (khách lẻ) → `Alt+L`, `F7` (voucher) → `Alt+V`, `F10` (ca thu ngân) → `Alt+C`. Các phím khác như bảng trên; `F1` trên trang mở bảng phím tắt đầy đủ.


## Bản web: Hàng hoá và khách hàng (W2)

Các màn hình **Sản phẩm**, **Nhà cung cấp**, **Thương hiệu** (nhóm Hàng hoá) và **Khách hàng** (nhóm Bán hàng) của bản web làm như bản JavaFX ở mục [Danh mục](#danh-mục-sản-phẩm-nhập-excel-khách-hàng-nhà-cung-cấp-thương-hiệu), cùng câu chữ, quy tắc và quyền. Cách dùng chung của các danh sách:

1. **Tìm**: gõ vào ô tìm (`Ctrl+F` về ô tìm), ngừng gõ là tìm; `Enter` tìm ngay. Sản phẩm: chữ bắt đầu bằng SP hoặc có từ 8 chữ số (ISBN, mã vạch) thì tìm theo mã, còn lại theo tên. Bộ lọc nằm cạnh ô tìm; **Xoá bộ lọc** bỏ chữ tìm và bộ lọc. Nút ↻ hoặc `Alt+Shift+R` tải lại (F5 của trình duyệt là tải lại cả trang).
2. **Xem chi tiết**: bấm một dòng, hoặc `Tab` tới bảng, `↑`/`↓` chọn dòng, `Enter` mở. Chi tiết hiện ở ngăn bên phải (`Esc` đóng); nút **Sửa**, **In tem mã vạch** nằm cuối ngăn. Mỗi trang 50 dòng, nút ‹ › chuyển trang.
3. **Thêm, sửa**: nút **Thêm …** ở đầu trang, **Sửa** trong ngăn chi tiết (chỉ hiện khi có quyền). Ô sai báo ngay dưới ô khi bấm lưu; lỗi máy chủ trả về (trùng ISBN, trùng số điện thoại…) cũng hiện dưới đúng ô. Thêm xong, danh sách tìm theo mã mới và mở chi tiết.

**Sản phẩm** (`/catalog/products`):

- Lọc **Loại** rồi **Danh mục** (thể loại sách / loại văn phòng phẩm; chọn loại trước), **Thương hiệu**, **Hết hàng ở cửa hàng**.
- **Ảnh**: trong hộp thoại thêm/sửa bấm **Thêm ảnh** hoặc kéo thả ảnh vào khung (JPEG, PNG, GIF; dung lượng và số ảnh theo Cài đặt hệ thống, mặc định 5 MB, 10 ảnh). Ảnh đầu là ảnh chính: **Đặt làm ảnh chính**, mũi tên trái/phải đổi thứ tự, thùng rác xoá ảnh đang chọn. Ảnh chỉ được gửi khi bấm **Thêm sản phẩm** / **Cập nhật**; nếu sản phẩm lưu được mà ảnh bị lỗi, trang báo bước bị lỗi, mở lại sản phẩm để kiểm tra ảnh.
- **In tem mã vạch**: máy chủ dựng file PDF tem, trình duyệt mở hộp thoại in.
- **Xuất Excel**: chọn loại, danh mục (mặc định theo bộ lọc đang chọn) › **Xuất Excel**; file `DanhSachSanPham.xlsx` / `DanhSachSach.xlsx` / `DanhSachVanPhongPham.xlsx` tải về thư mục tải xuống.
- **Nhập từ Excel** (quyền nhập sản phẩm): **Tải file mẫu**, điền sheet Sach và VanPhongPham (dán ảnh vào cột Ảnh), **Chọn file Excel...** hoặc kéo thả file. Máy chủ kiểm tra từng dòng, chưa thêm gì: xem số dòng hợp lệ / lỗi / cảnh báo / bỏ qua, bấm ô số để lọc, bấm một dòng để xem thông báo theo cột và ảnh. **Nhập N dòng hợp lệ** › xác nhận để thêm. **Tải file lỗi** lấy các dòng lỗi (cột "Lỗi" ghi lí do) để sửa rồi tải lên lại; **Huỷ lần nhập** nếu không nhập nữa. Đóng khi còn dòng hợp lệ chưa nhập thì trang hỏi và huỷ lần kiểm tra đó.

**Thương hiệu** (`/catalog/brands`): tên, quốc gia (nước của thương hiệu); chi tiết ghi số văn phòng phẩm của thương hiệu. **Nhà cung cấp** (`/catalog/suppliers`): địa chỉ, điện thoại, email, mã số thuế, chiết khấu sách mặc định, số ngày được nợ (trống là 30 ngày).

**Khách hàng** (`/sales/customers`): lọc giới tính, hạng, độ tuổi; chi tiết có điểm, hạng và số điểm còn thiếu để lên hạng. Khách vãng lai (khách hàng mặc định) không sửa được. **Xuất Excel** xuất đúng danh sách đang lọc (mọi trang) ra `DanhSachKhachHang.xlsx`. Hộp thoại thêm khách giống hộp thoại **Thêm khách** ở quầy bán hàng.

**Lịch sử mua hàng** (chỉ có ở bản web, `/sales/customers/<mã khách>`, cần quyền xem hoá đơn hoặc xem đơn đổi trả): ngăn chi tiết khách hàng có khối **Mua hàng** (tổng chi tiêu, số hoá đơn, lần mua gần nhất) và nút **Xem lịch sử mua hàng**. Trang lịch sử gồm:

- Chip **Ngày mua** (chọn nhanh *Hôm nay*, *7 ngày qua*, *Tháng này*, *Tháng trước* hoặc hai ô ngày; **Bỏ lọc** về *Từ trước tới nay*): áp cho cả ô số, bảng hoá đơn, bảng đổi trả và sản phẩm hay mua.
- Ô số: **Tổng chi tiêu** (dòng dưới ghi số sản phẩm đã mua, hoặc *Thực chi … sau hoàn tiền* khi có tiền hoàn), **Số hoá đơn** (ngày mua đầu tiên), **Giá trị trung bình** mỗi hoá đơn, **Lần mua gần nhất** (*Hôm nay*, *Hôm qua*, *5 ngày trước*…), **Đổi trả** (số đơn đang chờ và đã xác nhận, tiền đã hoàn, số đơn đang chờ).
- Thẻ **Hoá đơn**: mới nhất trước, mỗi dòng có mã, ngày giờ, cửa hàng, nhân viên, số sản phẩm / mặt hàng, hình thức thanh toán, số tiền khách trả, trạng thái (*Hoàn tất* hoặc *Có n đơn đổi trả*). Bấm dòng (hoặc `Enter`) mở ngăn chi tiết hoá đơn như ở Quản lí đơn bán, có **In lại hoá đơn** và **Tạo đổi trả**; mã hoá đơn đang mở ghi trên đường dẫn (`?bill=HD…`) nên gửi lại hoặc tải lại trang vẫn mở đúng hoá đơn. Nút máy in ở cuối dòng in lại ngay, không mở ngăn chi tiết.
- Thẻ **Đổi trả**: đơn đổi trả lập từ hoá đơn của khách (mọi trạng thái), loại, trạng thái, tiền hoàn hoặc khách trả thêm; bấm dòng mở đơn đó ở **Quản lí đơn đổi trả**.
- Cột bên phải: **Thành viên** (điểm, hạng, tiến độ lên hạng) và **Sản phẩm hay mua** (5 sản phẩm mua nhiều nhất trong khoảng ngày, số lượng, thành tiền, số hoá đơn, lần mua gần nhất).

Không có quyền xem hoá đơn thì không có ô số, thẻ Hoá đơn và Sản phẩm hay mua (chỉ thẻ Đổi trả); không có cả hai quyền thì không mở được trang. Bản JavaFX / Swing không có màn hình này.

Bản web không có xoá sản phẩm, thương hiệu, nhà cung cấp, khách hàng (bản JavaFX cũng không).

## Bản web: Đơn hàng, đổi trả, hoàn tiền (W3)

Bốn màn hình của nhóm Bán hàng làm như bản JavaFX ở mục đổi trả, cùng câu chữ, quy tắc và quyền. Danh sách dùng như ở W2 (`Ctrl+F` tìm, `Alt+Shift+R` tải lại, bấm dòng hoặc `Enter` mở ngăn chi tiết, `Esc` đóng). Lọc theo ngày: bấm chip **Ngày mua** / **Ngày lập** › chọn nhanh *Hôm nay*, *7 ngày qua*, *Tháng này*, *Tháng trước*, hoặc nhập hai ô ngày rồi **Áp dụng** (`Enter`); **Bỏ lọc** về *Tất cả*.

**Quản lí đơn bán** (`/sales/bills`, quyền xem hoá đơn): ô tìm là mã hoá đơn; lọc khách hàng (mã, tên hoặc số điện thoại), ngày mua, tổng tiền. Ngăn chi tiết có số tiền khách đã trả, khuyến mãi, voucher, điểm, tiền khách đưa / tiền thối, danh sách sản phẩm. **In lại hoá đơn** mở hộp thoại in của trình duyệt với hoá đơn PDF của máy chủ. **Tạo đổi trả** (khi có quyền lập đơn đổi trả) mở Tạo đơn đổi trả với hoá đơn đang xem. **Xuất Excel** xuất mọi hoá đơn khớp bộ lọc ra `DanhSachHoaDon.xlsx`.

**Tạo đơn đổi trả** (`/sales/returns/new`): đổi hoặc trả trong 7 ngày kể từ ngày mua.

1. **Hoá đơn**: nhập hoặc quét mã hoá đơn, `Enter`. Thẻ hoá đơn ghi *Còn được đổi trả* / *Không đổi trả được* (kèm lí do) và hạn đổi trả.
2. **Hàng trả**: nhập **SL trả** cho từng sản phẩm (hoặc **Trả hết**), **Nguyên vẹn** là số nhập lại kho, phần còn lại là hàng lỗi. Hàng khuyến mãi "chỉ đổi hàng lỗi 1-1" chỉ đổi đúng sản phẩm đó.
3. **Hình thức**: *Trả hàng (hoàn tiền)* hoặc *Đổi hàng*; đổi hàng thì nhập mã sản phẩm / ISBN / mã vạch khách nhận, số lượng, **Thêm** (`Enter`).
4. **Xác nhận**: kiểm tra lại, nhập lí do; có tiền hoàn thì nhập tài khoản ngân hàng của khách (kế toán chuyển khoản trong 7 ngày sau khi đơn được xác nhận, nhân viên không chi tiền mặt từ két). **Tạo đơn đổi trả**: đơn chờ xác nhận.

Cột **Tóm tắt** bên phải luôn ghi số tiền máy chủ tính: *Hoàn cho khách*, *Khách trả thêm* hoặc *Không phát sinh tiền*. Màn hình kết quả có **In phiếu**, **Mở Quản lí đơn đổi trả**, **Đổi trả tiếp hoá đơn này**, **Lập đơn mới**.

**Quản lí đơn đổi trả** (`/sales/returns`): tìm theo mã đơn, hoá đơn, số điện thoại, tên khách; lọc loại, trạng thái, hoàn tiền, ngày lập. **In phiếu** ở mọi trạng thái. Người có quyền xác nhận: **Từ chối** (hỏi lại; kho, điểm, tiền không đổi) và **Xác nhận** (hộp thoại liệt kê việc sẽ xảy ra: nhập lại kho, xuất hàng đổi, thu thêm, chuyển kế toán hoàn tiền). Đơn khách trả thêm: chọn *Tiền mặt* hoặc *ATM*; tiền vào ca đang mở của quầy gắn với máy này. Máy chưa đăng kí quầy hoặc bị thu hồi thì không xác nhận được (hộp thoại ghi lí do); quầy chưa mở ca thì bấm **Mở ca** trong hộp thoại, đếm tiền đầu ca, rồi xác nhận lại.

**Hoàn tiền** (`/sales/refunds`, kế toán): lọc *Chờ hoàn tiền* / *Đã hoàn tiền*; ô đầu trang ghi số khoản, số khoản quá hạn và tổng tiền của trang. Mở một khoản, chép số tài khoản (nút sao chép cạnh từng ô), chuyển khoản ở ngân hàng, rồi bấm **Đã chuyển khoản** và nhập mã giao dịch trên sao kê. Khoản hoàn về ví MoMo bị từ chối: **Gửi lại lệnh hoàn MoMo** hoặc chuyển khoản tay rồi ghi nhận. **Xuất Excel** xuất danh sách đang xem.

## Bản web: Nhập hàng và kho (W4)

Chín màn hình của nhóm Nhập hàng và Kho làm như bản JavaFX, cùng câu chữ, quy tắc và quyền. Danh sách dùng như ở W2, W3 (`Ctrl+F` tìm, `Alt+Shift+R` tải lại, bấm dòng hoặc `Enter` mở ngăn chi tiết, `Esc` đóng); lọc theo trạng thái, nhà cung cấp, cửa hàng (khi xem được nhiều cửa hàng) và **Ngày lập**. Ngăn chi tiết có dòng trạng thái của chứng từ. Nút của thao tác chỉ làm được ở cửa hàng khác thì bị khoá, rê chuột vào để xem lí do.

**Bảng dòng hàng** (lập đơn đặt hàng, trả hàng nhà cung cấp, chuyển kho, xuất huỷ): gõ mã sản phẩm, ISBN hoặc mã vạch rồi `Enter` (hoặc quét bằng súng quét) để thêm; thêm lại cùng sản phẩm thì cộng số lượng. Sửa số lượng ngay trong bảng; chọn dòng rồi bấm **Bỏ dòng** hoặc phím `Delete` để bỏ.

**Đơn đặt hàng** (`/purchasing/orders`): **Lập đơn đặt hàng** › chọn nhà cung cấp (dòng dưới ghi chiết khấu sách mặc định và số ngày nợ) › thêm sản phẩm hoặc **Thêm hàng sắp hết (gợi ý)**. Sách lấy chiết khấu mặc định của nhà cung cấp, văn phòng phẩm lấy giá vốn; sửa *Chiết khấu* hoặc *Giá nhập* của từng dòng. **Lưu nháp**, rồi **Đặt hàng** để chốt đơn (không sửa được nữa). Đơn đã đặt: **Nhận hàng**; chưa nhận lần nào thì **Huỷ đơn**; nhà cung cấp không giao nốt thì **Đóng đơn**. Huỷ và đóng đều phải ghi lí do.

**Nhận hàng** (từ đơn đặt hàng hoặc **Nhận hàng** ở `/purchasing/receipts`, chọn đơn chờ giao): mỗi sản phẩm ghi *Nhận đạt* (mặc định bằng số còn chưa giao), *Hỏng/thiếu* và *Ghi chú* (bắt buộc khi có hỏng/thiếu); **Nhận đủ tất cả** / **Xoá số nhận**; nhập số hoá đơn của nhà cung cấp; **Lập phiếu nhập kho**. Hàng đạt vào tồn bán được ngay; đơn còn hàng chưa giao thì ở trạng thái *Đang nhận*.

**Trả hàng nhà cung cấp** (`/purchasing/supplier-returns`): chọn nhà cung cấp, lí do, sản phẩm và cột *Lấy từ* (hàng bán được hoặc hàng lỗi), xác nhận. Tiền hàng trả trừ vào công nợ.

**Công nợ nhà cung cấp** (`/purchasing/payables`, kế toán): mặc định chỉ hiện nhà cung cấp còn nợ; ô đầu trang ghi tổng còn nợ, quá hạn. Mở một nhà cung cấp để xem sổ công nợ. **Thanh toán**: nhập số tiền (hoặc **Trả phần quá hạn** / **Trả hết**), hình thức, mã giao dịch, ghi chú. Không trả quá số còn nợ; tiền trả trừ vào khoản nợ cũ nhất trước.

**Tồn kho** (`/inventory/stock`): tồn bán được, hàng lỗi, tồn tối thiểu, hàng đang về; lọc loại và *Cần nhập*. Mở một dòng để xem 10 biến động gần nhất, **Đặt tồn tối thiểu** (cửa hàng mình) hoặc **Xem thẻ kho**. **Xuất Excel** ra `TonKho.xlsx`.

**Thẻ kho** (`/inventory/stock-card`): tìm theo mã sản phẩm; lọc nghiệp vụ, kho, mã chứng từ, ngày; **Xuất Excel** (`TheKho.xlsx`). Thẻ **Nhập – xuất – tồn**: chọn kỳ (mặc định đầu tháng đến hôm nay), **Xem báo cáo**, **Xuất Excel** (`NhapXuatTon.xlsx`).

**Chuyển kho** (`/inventory/transfers`): **Lập phiếu chuyển** › chọn cửa hàng nhận, thêm sản phẩm, **Xuất chuyển** (hàng xuất khỏi kho ngay). Cửa hàng nhận mở phiếu *Đang chuyển* › **Nhận hàng** › sửa *Thực nhận* nếu thiếu (ghi chú lí do) › xác nhận. Cửa hàng chuyển có thể **Huỷ phiếu** khi hàng chưa được nhận.

**Kiểm kê** (`/inventory/stocktakes`): **Mở phiếu kiểm kê** theo toàn bộ sản phẩm, một loại, hoặc danh sách mã. **Đếm** mở bảng đếm: quét hoặc gõ mã rồi `Enter` để cộng 1, hoặc sửa thẳng ô *Thực đếm*; dòng lệch ghi *Nguyên nhân*; **Lưu số đếm** (nhiều người đếm cùng phiếu được, mỗi lần chỉ gửi các dòng đã sửa). Đếm xong, người có quyền bấm **Cân bằng kho**: tồn kho được đặt bằng số đếm, phần lệch ghi vào thẻ kho.

**Xuất huỷ** (`/inventory/write-offs`): lí do, sản phẩm, *Lấy từ* (mặc định hàng lỗi), xác nhận. Không khôi phục được sau khi xuất huỷ.

## Bản web: Khuyến mãi và voucher (W5)

Hai màn hình của nhóm Hàng hoá làm như bản JavaFX, cùng câu chữ, quy tắc và quyền. Danh sách dùng như ở W2–W4 (`Ctrl+F` tìm, `Alt+Shift+R` tải lại, bấm dòng hoặc `Enter` mở ngăn chi tiết, `Esc` đóng). Nút của thao tác cần quyền ở mọi cửa hàng của chương trình / đợt; thiếu quyền thì nút bị khoá, rê chuột vào để xem lí do.

**Chương trình khuyến mãi** (`/catalog/promotions`): lọc theo loại, trạng thái, cửa hàng áp dụng. **Khuyến mãi sản phẩm** hoặc **Khuyến mãi hoá đơn** › tên, cách giảm (%, tiền; khuyến mãi sản phẩm có thêm *Đồng giá*), mức giảm, thời gian (tính cả hai ngày), nơi áp dụng (toàn chuỗi hoặc chọn cửa hàng). Khuyến mãi hoá đơn có giảm tối đa (chỉ với %), đơn tối thiểu, đối tượng (mọi khách hoặc thành viên từ hạng nào), "Không áp dụng cho hàng đang giảm giá". Khuyến mãi sản phẩm: gõ mã, ISBN hoặc mã vạch rồi `Enter` để thêm, hoặc **Thêm theo bộ lọc…** (loại, tên, danh mục, NXB, loại văn phòng phẩm, thương hiệu); chọn dòng rồi `Delete` hoặc **Bỏ dòng chọn**; mặc định hàng khuyến mãi không đổi trả (bật "Cho đổi trả" nếu muốn). Bên phải là câu xem trước. **Lưu nháp**, rồi mở chương trình › **Kích hoạt**: hộp xác nhận liệt kê cảnh báo (giá khuyến mãi dưới giá vốn, trùng chương trình khác), không chặn. Đang diễn ra chỉ sửa được tên, mô tả, ngày kết thúc (và cho đổi trả). **Dừng** cần lí do; hoá đơn tính tiền sau lúc dừng không còn được hưởng. Nháp thì **Xoá nháp**.

**Voucher** (`/catalog/vouchers`, cần quyền quản lí voucher hoặc xem toàn bộ mã):
- **Thêm đợt** › tên, mô tả (in lên phiếu), tiền tố mã (tối đa 6 kí tự, có ví dụ mã), cách giảm, mức giảm, giảm tối đa, đơn tối thiểu, đối tượng, "Dùng cùng khuyến mãi hoá đơn", "Không áp dụng cho hàng đang giảm giá", "Mã gắn tên", từ / đến ngày, số ngày dùng kể từ ngày phát hành, nơi áp dụng. **Lưu nháp**; nếu voucher có thể làm hoá đơn được giảm quá 50% thì hiện hộp cảnh báo (không chặn).
- Mở đợt: thẻ **Mã** › **Sinh mã** (1 đến 10.000 mã mỗi lần, mã có kí tự kiểm tra ở cuối) hoặc **Nhập mã** (bấm **Tải file mẫu**, điền mỗi dòng một mã ở cột "Mã", **Chọn file…**; có một mã sai thì không mã nào được nhập, danh sách ghi rõ dòng lỗi). Rồi **Kích hoạt** đợt (sau khi kích hoạt chỉ sửa được tên, mô tả, ngày kết thúc).
- Thẻ **Phát hành**: mọi mã chưa phát hành, các mã đang chọn ở thẻ Mã, một khoảng mã (mã đầu, mã cuối in trên phiếu), hoặc một mã cho một khách (tìm theo số điện thoại; mã vừa phát hành hiện đầy đủ để đọc cho khách). Đợt "mã gắn tên" chỉ phát hành cho từng khách.
- **Huỷ mã**: các mã đang chọn hoặc một khoảng mã (ví dụ khi mất một xấp phiếu), phải ghi lí do; mã đã dùng không huỷ được.
- **Xuất Excel** (`Voucher_<mã đợt>.xlsx`, tải về) và **In phiếu** (PDF A4, 8 phiếu một trang có mã vạch; các mã đang chọn hoặc mọi mã chưa dùng) cần quyền xem toàn bộ mã. Không có quyền này thì mã hiện bị che một phần.
- Thẻ **Điều kiện**: điều kiện in trên phiếu, cảnh báo; thẻ **Lịch sử**: các thao tác trên đợt.
- **Tra mã**: gõ hoặc quét mã (có hoặc không có dấu gạch); xem trạng thái, khách, hạn dùng và dòng thời gian (phát hành, dùng ở hoá đơn nào, khôi phục khi trả hàng).
- **Mở khoá nhập voucher**: thu ngân nhập sai mã nhiều lần bị khoá ô voucher; chọn nhân viên rồi **Mở khoá**.
- **Dừng** đợt (lí do; mọi mã chưa dùng mất hiệu lực, không chạy lại được), **Xoá nháp** (xoá cả mã của đợt).

## Bản web: Quỹ tiền mặt và nhân sự (W6)

Các màn hình của nhóm Quỹ tiền mặt và Nhân sự làm như bản JavaFX, cùng câu chữ, quy tắc và quyền. Danh sách dùng như ở W2–W5 (`Ctrl+F` tìm, `Alt+Shift+R` tải lại, bấm dòng hoặc `Enter` mở ngăn chi tiết, `Esc` đóng). Nút cần quyền ở cửa hàng của ca / quầy / nhân viên; thiếu quyền thì nút bị khoá, rê chuột vào để xem lí do.

**Ca thu ngân** (`/cash/sessions`): lọc cửa hàng, trạng thái (*Đang mở*, *Đã kết ca*, *Chờ quản lý xác nhận*), ngày. Cột *Xử lí* cho biết ca lệch đã giải trình, đang chờ hay đã được quản lý xác nhận. Ca đang mở không hiện tiền phải có (đếm mù). Mở một ca:
- **Giải trình chênh lệch** (người trong ca hoặc quản lý): ghi lí do.
- **Xác nhận chênh lệch** (quản lý, khi chênh lệch vượt ngưỡng): cần có lí do trước; người mở ca không tự xác nhận ca của mình.
- **Kết ca** / **Kết ca hộ**: thu ngân về mà quên kết ca thì quản lý kết hộ từ bất kì máy nào (đếm mù, người đồng kiểm là nhân viên khác cùng cửa hàng). Hộp kết ca là hộp của thanh ca, như ở màn hình Bán hàng.
- **In phiếu** kết ca (PDF máy chủ).

**Kết toán ngày** (`/cash/day-close`): **Xem số liệu ngày** chọn cửa hàng và ngày để xem tiền mặt phải nộp, chênh lệch các ca, ATM, PayOS, MoMo và các ca trong ngày. **Kết toán ngày** (quản lý): ngày còn ca chưa kết, ca lệch chưa giải trình hoặc chưa được xác nhận thì không chốt được (danh sách ghi rõ ca nào); nhập *Tổng tiền theo phiếu chốt máy POS* (0 nếu không có giao dịch thẻ; lệch so với hệ thống hiện ngay), ghi chú, **Chốt kết toán** › **Chốt sổ**. Sau khi chốt không mở thêm ca, không giải trình ca trong ngày đó được. Hỏi **In phiếu** kết toán (PDF), rồi mở phiếu vừa lập.

**Quầy thu ngân** (`/cash/registers`): chọn cửa hàng; danh sách quầy, ca đang mở; **Thêm quầy**, **Sửa quầy** (tên, đang dùng). *Cài đặt quỹ tiền mặt*: tiền lẻ đầu ca mặc định và ngưỡng chênh lệch cần quản lý xác nhận. Chỉ xem nếu không có quyền quản lý quỹ ở cửa hàng đó.

**Đối soát thanh toán** (`/cash/payments`): mọi lần thu PayOS, MoMo; lọc cổng, trạng thái, cửa hàng, ngày tạo, *Cần xử lí*. Cột *Vấn đề*: tiền tới sau khi mã hết hạn, số tiền lệch, đã nhận tiền nhưng chưa tạo được hoá đơn, xác nhận tay mà cổng chưa báo, hoàn qua cổng thất bại; ngăn chi tiết có lời khuyên xử lí, các lần hoàn, nhật ký cổng. **Hỏi lại cổng** (đọc lại trạng thái, có thể tạo hoá đơn còn thiếu), **Hoàn qua MoMo** (giao dịch MoMo đã trả mà không có hoá đơn), **Đánh dấu đã xử lí** (ghi cách đã xử lí). Xác nhận tay đã nhận tiền làm ở bảng thanh toán của màn hình Bán hàng (`Alt+N`); thu ngân không có quyền thì nhập mã, mật khẩu của quản lý.

**Phiếu thu chi** (`/cash/petty-cash`, chỉ có ở bản web): tiền chi ra khỏi két (mua văn phòng phẩm, phí giao hàng, tạm ứng...) và tiền thu vào két ngoài bán hàng (hoàn tạm ứng, bổ sung tiền lẻ). Bốn ô đầu trang: tổng chi, tổng thu, thu trừ chi, số phiếu đã huỷ theo bộ lọc. Lọc loại phiếu, khoản mục, cửa hàng, trạng thái, ngày làm việc; `Ctrl+F` tìm số phiếu, lí do, người nhận / nộp, chứng từ; **Xuất Excel**. Ngăn chi tiết: thông tin, lịch sử (lập, duyệt, huỷ), **In phiếu** (có số tiền bằng chữ và chỗ kí), **Huỷ phiếu** (quản lí, khi ca của phiếu còn mở; ghi lí do; tiền phải trả lại / lấy ra khỏi két). Nghiệp vụ: [quy-tien-mat.md](quy-tien-mat.md).
- **Lập phiếu thu / chi**: ở menu chip ca (thanh trên), hộp chọn việc `Alt+C` của màn hình Bán hàng, hoặc nút trên màn hình Phiếu thu chi; máy phải là quầy đang mở ca. Chọn *Phiếu chi* / *Phiếu thu*, khoản mục, số tiền, lí do (bắt buộc), người nhận / nộp tiền, chứng từ kèm theo. Phiếu chi vượt hạn mức (mặc định 500.000 đ, đổi ở **Cài đặt hệ thống**) mà bạn không có quyền duyệt: quản lí nhập mã nhân viên và mật khẩu ngay trong hộp. Không chi quá số tiền đang có trong két. Lập xong: **In phiếu**, **Lập phiếu khác** hoặc **Đóng**.
- Kết ca: tiền phải có đã trừ phiếu chi, cộng phiếu thu; hộp kết quả, phiếu kết ca, chi tiết ca (phần tổng và *Các bước*), kết toán ngày ghi riêng hai dòng phiếu chi / phiếu thu.

**Phiếu hệ thống cũ** (`/cash/legacy`): phiếu kết toán, kiểm tiền của phần mềm cũ, chỉ xem.

**Quản lí nhân viên** (`/staff/employees`): tìm theo mã, họ tên, số điện thoại; lọc cửa hàng, trạng thái (mặc định *Đang làm việc*); **Xuất Excel**. Ngăn chi tiết có ba thẻ: *Thông tin*, *Phân quyền* (vai trò, quyền lẻ, bảng quyền thực tế theo cửa hàng), *Nhật ký* (30 thay đổi gần nhất, cần quyền sửa vai trò).
- **Thêm nhân viên**: họ tên, chức danh, giới tính, ngày sinh (dd/MM/yyyy, đủ 15 tuổi), số điện thoại (10 số), CCCD (12 số), cửa hàng gốc, địa chỉ. Mã do máy chủ đặt. Mật khẩu tạm hiện **một lần** (nút **Sao chép**); giao cho nhân viên rồi bấm **Đã giao mật khẩu**. Nhân viên mới chưa có vai trò: bấm **Phân quyền**.
- **Phân quyền**: thêm vai trò ở một cửa hàng hoặc toàn chuỗi, thêm quyền lẻ *Cộng* / *Trừ* (Trừ luôn thắng); bảng quyền thực tế xem trước ngay khi sửa; **Lưu phân quyền**. Chỉ giao được vai trò, quyền mình đang có ở đúng phạm vi đó; không tự sửa quyền của mình.
- **Sửa hồ sơ**, **Đặt lại mật khẩu** (mật khẩu cũ hết dùng được, phiên đang mở của nhân viên bị đóng), **Cho thôi việc** (không đăng nhập được nữa) / **Cho làm việc lại**: cần quyền quản lý nhân viên tại cửa hàng của nhân viên.

**Vai trò và quyền** (`/staff/roles`): bảng quyền theo nhóm của từng vai trò, ô tìm quyền (không dấu, theo tên, nhóm hoặc mã), ô chọn cả nhóm. Tích / bỏ tích nhiều vai trò rồi **Lưu thay đổi** một lần (**Bỏ thay đổi** để về như trên máy chủ). Ô khoá: vai trò Quản trị (luôn có mọi quyền), chỉ xem (không có quyền sửa vai trò), quyền bạn chưa có ở mọi cửa hàng. **Thêm vai trò** (có thể chép quyền từ vai trò khác), **Sửa tên**, **Xoá** (vai trò còn phân công thì phải gỡ trước). Thẻ **Nhật ký phân quyền**: mọi thay đổi vai trò, phân công, tài khoản nhân viên; lọc mã nhân viên, hành động, thời gian. Lưu xong, menu và nút của chính bạn cập nhật ngay nếu vai trò của bạn vừa đổi; nhân viên khác thấy quyền mới ở lần đăng nhập sau.

**Phiên đăng nhập** (`/staff/sessions`): ai đang đăng nhập ở máy nào (địa chỉ máy, máy quầy hay trình duyệt), lọc mã nhân viên, cửa hàng, *Đang đăng nhập*, ngày. **Đăng xuất từ xa** phiên bị bỏ quên của người khác (quyền quản lý nhân viên tại cửa hàng của phiên); máy đó về màn hình đăng nhập ở lần thao tác tiếp theo. Phiên của chính bạn: đăng xuất ở menu tài khoản.

## Bản web: Thống kê (W7)

Sáu màn hình của nhóm Thống kê làm như bản JavaFX: cùng câu chữ, chỉ số, bộ lọc, cách xem chứng từ và quyền. Cần quyền *Xem thống kê* tại cửa hàng; ô chọn cửa hàng chỉ có các cửa hàng bạn được xem thống kê (*Tất cả cửa hàng được xem* là mọi cửa hàng đó). Giá vốn, lợi nhuận gộp chỉ hiện khi bạn có quyền xem lợi nhuận ở **mọi** cửa hàng đang xem; không có thì các cột đó ẩn hẳn (cả trong file Excel).

**Thanh lọc chung**: *Cửa hàng*; *Kỳ thống kê* (*Hôm nay*, *Hôm qua*, *7 ngày qua*, *Tháng này* (mặc định), *Tháng trước*, *Năm nay*, *Tùy chọn*); hai ô *Từ ngày* / *Đến ngày* (sửa ngày là chuyển sang *Tùy chọn*; kỳ dài tối đa 366 ngày); *So sánh* (*Kỳ trước*, *Cùng kỳ năm trước*, *Không so sánh*) ở Doanh thu và Khách hàng. Dòng dưới thanh lọc ghi phạm vi số liệu máy chủ đã trả (cửa hàng, kỳ, "số liệu tới hôm nay" khi kỳ chưa hết, kỳ so sánh). Ô số có mũi tên và % thay đổi so với kỳ so sánh (xanh là tốt lên, đỏ là xấu đi; hàng trả tăng là xấu đi; tỉ lệ so bằng *điểm %*). **Làm mới** (`Alt+Shift+R`; trình duyệt giữ F5 để tải lại trang) tính lại kỳ chọn nhanh theo hôm nay. **Xuất Excel** tải file do máy chủ dựng, tên `ThongKe…_<từ ngày>_<đến ngày>.xlsx`, theo đúng cột, thứ tự sắp đang xem, có các dòng phạm vi số liệu ở đầu. Bấm tên cột để sắp (bấm lần nữa đổi chiều, lần ba bỏ sắp); dòng *Tổng* luôn ở cuối.

**Biểu đồ**: di chuột lên cột để xem chú thích. Dưới mỗi biểu đồ có nút **Bảng số liệu** mở bảng các giá trị của biểu đồ (dùng được bằng bàn phím và trình đọc màn hình); ở Doanh thu, mỗi ngày trong bảng là một nút mở chứng từ. Biểu đồ đổi màu theo giao diện sáng / tối.

**Thống kê doanh thu** (`/reports/sales`): ô số doanh thu thuần (chưa VAT, kèm doanh số gồm VAT), số hoá đơn, trung bình và số lượng một hoá đơn, hàng bán bị trả lại, lợi nhuận gộp; *Nhóm theo* ngày / tuần / tháng (tự chọn theo độ dài kỳ, đổi được). Biểu đồ doanh thu thuần theo ngày / tuần / tháng (cột kỳ so sánh màu nhạt bên cạnh). Thẻ *Theo thời gian*, *Theo cửa hàng* (khi xem nhiều cửa hàng), *Thuế GTGT*, *Thanh toán*. **Bấm một cột** của biểu đồ (hoặc một dòng *Theo thời gian*) mở cửa sổ **Chứng từ**: các hoá đơn, đơn đổi trả đã duyệt của khoảng ngày; chọn một dòng để xem chi tiết (sản phẩm, giảm giá, voucher; hàng trả, hàng giao khi đổi); **Xuất Excel** danh sách (`ChungTu_<từ>_<đến>.xlsx`); `Esc` hoặc **Đóng** để đóng. Khoảng ngày dài có nhiều chứng từ thì chỉ hiện các chứng từ mới nhất (dòng trạng thái báo đỏ).

**Thống kê hàng hoá** (`/reports/products`): sản phẩm bán trong kỳ, lọc thêm ngay trên máy (mã / tên, loại, thể loại sách, loại VPP, nhà xuất bản, thương hiệu; **Bỏ lọc**); *Theo sản phẩm* hoặc *Theo nhóm* (*Nhóm theo* thể loại sách, nhà xuất bản, loại văn phòng phẩm, thương hiệu; *Sắp xếp theo* doanh thu thuần, số lượng thực bán, lợi nhuận gộp; biểu đồ 15 nhóm đầu). Thẻ *Hàng chậm bán*: sản phẩm còn tồn, không bán và không nhập thêm trong 30 / 60 / 90 / 180 / 365 ngày (không phụ thuộc kỳ ở trên); **Xuất Excel** khi đang ở thẻ này xuất danh sách hàng chậm bán.

**Thống kê khuyến mãi** (`/reports/promotions`) và **Thống kê voucher** (`/reports/vouchers`): hoá đơn có và không có khuyến mãi / mã voucher, tiền giảm, các chương trình / đợt giảm nhiều nhất (biểu đồ 10 mục đầu), bảng từng chương trình / đợt (voucher: mã tạo, phát hành, đã dùng, tỉ lệ dùng, hết hạn, đã huỷ; tiền voucher đã giảm theo thuế suất).

**Thống kê khách hàng** (`/reports/customers`): hoá đơn có khách thành viên, khách mua, khách mới, khách quay lại, tỉ lệ mua lại, doanh thu thuần / khách; thẻ *Theo hạng thành viên*, *Theo giới tính, tuổi* (biểu đồ theo số khách hoặc doanh thu), *Khách mua nhiều nhất* (20 khách, số điện thoại đã che).

**Thống kê nhân viên** (`/reports/employees`): người bán (sắp theo tên, không xếp hạng) và thẻ *Ca thu ngân* (cần quyền xem quỹ tiền mặt; không có thì file Excel ghi rõ là không có số liệu ca).

**Trang chủ**: phần *Chỉ số hôm nay* hiện doanh số và số hoá đơn hôm nay (so với hôm qua), ca đang mở, hàng sắp hết, đổi trả chờ duyệt; mỗi ô chỉ hiện khi bạn có quyền xem số liệu đó, ô không tải được ghi "—".

## Bản web: Quản trị hệ thống và Giao diện (W8)

Năm màn hình của nhóm Quản trị hệ thống làm như bản JavaFX ([mục trên](#quản-trị-hệ-thống-cửa-hàng-cài-đặt-hệ-thống-thông-tin-doanh-nghiệp), [Phiên bản máy quầy](#cập-nhật-máy-quầy-và-phiên-bản-máy-quầy)): cùng câu chữ, quy tắc và quyền. Không có quyền thì mục không hiện trên menu; gõ thẳng địa chỉ thì về trang chủ với thông báo *Tài khoản của bạn không thể sử dụng chức năng này*.

**Cửa hàng** (`/admin/stores`): tìm theo mã, tên, địa chỉ (không cần gõ dấu), lọc *Trạng thái*. Bấm một dòng (hoặc `Enter`) mở ngăn chi tiết: quầy đang dùng / tổng số quầy, ca đang mở, nhân viên, thông tin, *Nhật ký* (thêm, sửa, ngừng, hoạt động lại; ai làm, lúc nào). **Thêm cửa hàng**: mã để trống thì máy chủ tự cấp (ví dụ ST003), tên, địa chỉ (in trên hoá đơn bán tại cửa hàng), số điện thoại (không bắt buộc; 10 hoặc 11 chữ số, bắt đầu bằng 0); thêm xong có sẵn *Quầy 1* (`<mã>-Q1`) và cửa hàng mới có ngay ở các ô chọn cửa hàng của màn hình khác. **Sửa** không đổi được mã. **Ngừng hoạt động**: còn việc dở (ca chưa kết, ngày chưa kết toán, phiếu chuyển kho đang đi, đơn đặt hàng chưa xong, phiếu kiểm kê đang mở, đơn đổi trả chờ) thì hộp *Chưa ngừng hoạt động được …* liệt kê từng việc và cách xử lí; không còn thì hỏi lại kèm ảnh hưởng (số quầy không mở ca được, nhân viên không còn đăng nhập được). **Cho hoạt động lại** bất cứ lúc nào.

**Cài đặt hệ thống** (`/admin/settings`): mỗi tham số có đơn vị, giới hạn, mặc định, giải thích và lần đổi cuối. Sửa số rồi **Lưu cài đặt** (hoặc `Enter` trong ô): trang hỏi lại danh sách *cũ → mới*, lưu là áp dụng ngay cho mọi cửa hàng. Ngoài giới hạn thì báo dưới ô, không gửi. **Dùng mặc định** (hiện khi khác mặc định) đặt lại giá trị mặc định, **Bỏ thay đổi** bỏ các ô chưa lưu. Thẻ *Lịch sử thay đổi*: lúc, người sửa, tham số, giá trị cũ, mới. Không có quyền sửa thì chỉ xem.

**Thông tin doanh nghiệp** (`/admin/company`): tên, khẩu hiệu, mã số thuế, hotline, địa chỉ trụ sở, website, lời chào cuối hoá đơn; bản *Xem trước hoá đơn* đổi theo từng phím gõ (dòng để trống thì không in). **Lưu thông tin**: hoá đơn, phiếu đổi trả, phiếu kết ca, phiếu kết toán, phiếu voucher in từ lúc đó (ở mọi máy, bản web lẫn JavaFX) dùng thông tin mới.

**Phiên bản máy quầy** (`/admin/releases`): **Tải gói phát hành lên** (file `.zip` do lệnh `release-bundle` tạo; trang báo chữ ký đúng hay chưa kiểm tra), chọn một bản để xem kết quả kiểm, bản kê, ghi chú, file; **Phát hành** / **Phát hành lại**, **Thu hồi** (cần lí do), **Xoá bản nháp** (bản chưa từng phát hành). Thẻ *Nền tảng và máy quầy*: chọn một nền tảng rồi **Đặt phiên bản tối thiểu** (không cao hơn bản mới nhất đã phát hành; để trống là không giới hạn); bảng máy đang đăng nhập theo ứng dụng (*JavaFX*, *Swing (bản cũ)*, *Web (trình duyệt)*, *Không rõ (bản cũ)* cho máy không báo tên ứng dụng), nền tảng, phiên bản. Phiên bản tối thiểu chỉ chặn máy quầy JavaFX; bản web luôn là bản mới nhất máy chủ web đang phục vụ. Thẻ *Nhật ký*. `Alt+Shift+R` tải lại.

**Giao diện** (menu tài khoản › *Giao diện*, hoặc `Ctrl+K` gõ "giao dien"; ai đăng nhập cũng dùng được): *Chế độ* sáng / tối, *Hiệu ứng chuyển động* (mở ngăn kéo, thông báo); *Mẫu màu có sẵn* (Mặc định, Ấm, Xanh dịu, Tối sâu — mẫu Tối sâu chuyển sang chế độ tối); *Màu*: chọn từng màu của chế độ đang dùng (nền, bề mặt, thanh bên, thanh trên, chữ chính, chữ phụ, màu nhấn), nút ↺ trả màu mặc định; *Độ tương phản*: báo cặp chữ / nền chưa đạt chuẩn WCAG AA. Thay đổi hiện ngay; **Lưu** để giữ cho lần sau, **Bỏ thay đổi** trở về bản đã lưu, **Khôi phục mặc định** bỏ mọi màu tự chọn của cả hai chế độ. Màu lưu trên trình duyệt của máy này (máy khác, trình duyệt khác có bộ màu riêng).

