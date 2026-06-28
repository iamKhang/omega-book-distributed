# Nghiệp vụ khuyến mãi (giai đoạn 6)

Tài liệu này mô tả cách khuyến mãi đang chạy, các lỗi tìm thấy, và đề xuất làm lại. Các quyết định đã chốt ở mục 8.

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách đang làm

Hai màn hình RMI cũ (Khuyến mãi sản phẩm, Khuyến mãi hoá đơn) ghi chung vào bảng `Promotion`:

| | Khuyến mãi sản phẩm | Khuyến mãi hoá đơn |
|---|---|---|
| Mức giảm | % giá bán hoặc số tiền cố định, **trên một sản phẩm** | % hoặc số tiền cố định trên tổng hoá đơn |
| Áp dụng cho | Danh sách sản phẩm chọn tay (`ProductPromotionDetail`) | Khách có hạng thành viên tối thiểu (Không, Bạc, Vàng, Kim cương) |
| Thời gian | Ngày bắt đầu, ngày kết thúc | Ngày bắt đầu, ngày kết thúc |

Từ giai đoạn 1, việc **tính** khuyến mãi lúc bán do server làm (`PricingService`, `PricingCalculator`):

- Mỗi sản phẩm được giảm theo chương trình sản phẩm **tốt nhất** đang chạy; tiền giảm không vượt quá giá.
- Trên tổng sau giảm giá sản phẩm, server tự chọn **một** khuyến mãi hoá đơn giảm nhiều nhất; thu ngân có thể chọn cái
  khác trong danh sách đủ điều kiện.
- Khách lẻ (khách mặc định) không được khuyến mãi hoá đơn.
- Hoá đơn ghi khuyến mãi hoá đơn (`Bill.promotionID`) và **số tiền** giảm của từng dòng (`OrderDetail.seasonalDiscount`),
  nhưng **không ghi dòng đó hưởng chương trình nào**.
- Đổi trả (giai đoạn 3) hoàn đúng số tiền khách đã trả cho dòng đó: tiền giảm giá sản phẩm đã trừ sẵn, khuyến mãi hoá
  đơn chia theo giá trị dòng. Hàng khuyến mãi hiện **vẫn đổi trả được**.

Còn việc **tạo, dừng** chương trình vẫn qua RMI server cũ, không kiểm tra quyền (`PROMOTION_MANAGE` chỉ chặn ở menu).

### 1.2 Lỗi trong code cũ

| # | Lỗi | Hậu quả |
|---|---|---|
| 1 | Sinh mã `KM` + loại + kiểu giảm + ngày kết thúc + số thứ tự. Truy vấn tìm mã cuối dùng `getSingleResult` trên `LIKE`: có từ 2 mã cùng tiền tố thì lỗi, bị nuốt, số thứ tự quay về `0000` | Chương trình thứ ba cùng loại, cùng kiểu giảm, cùng ngày kết thúc không lưu được (trùng khoá), chỉ báo "Thêm không thành công" |
| 2 | Lưu chương trình trước, rồi lưu từng sản phẩm, mỗi dòng một giao dịch; cho tạo chương trình không có sản phẩm nào | Lỗi giữa chừng để lại chương trình thiếu sản phẩm |
| 3 | "Gỡ" chương trình **chưa đến ngày** đặt ngày bắt đầu = ngày kết thúc = hôm nay | Chương trình định huỷ lại **chạy ngay hôm nay** (server tính cả ngày kết thúc) |
| 4 | "Gỡ" chương trình đang chạy đặt ngày kết thúc = hôm nay | Vẫn giảm giá tới hết ngày |
| 5 | "Gỡ" chương trình **đã hết hạn**: báo "Khuyến mãi đã hết hạn" nhưng vẫn chạy tiếp lệnh gỡ, đặt ngày kết thúc = hôm nay | Chương trình đã hết hạn **sống lại** tới hết ngày |
| 6 | Không kiểm tra: % trên 100, mức giảm 0, ngày kết thúc trước ngày bắt đầu; nhập sai số hiện nguyên thông báo lỗi Java | Có thể tạo chương trình vô nghĩa |
| 7 | Lọc "Đang diễn ra" chỉ xét ngày kết thúc | Chương trình sắp diễn ra hiện như đang chạy |
| 8 | Không sửa được gì | Nhập nhầm mức giảm phải gỡ rồi tạo lại, mà gỡ thì dính lỗi 3, 4 |

### 1.3 Chỗ chưa giống thực tế

- Chương trình **không có tên**: thu ngân và khách chỉ thấy mã `KM10…`, không biết là chương trình gì.
- Khuyến mãi hoá đơn không có **giá trị đơn tối thiểu** ("đơn từ 300.000đ giảm 30.000đ") hay **giảm tối đa**
  ("giảm 10%, tối đa 50.000đ"), hai điều kiện phổ biến nhất.
- Không chọn được **cửa hàng** áp dụng (khai trương cửa hàng mới, xả hàng tồn ở một cửa hàng).
- Chọn sản phẩm từng mã một, không thêm được cả danh mục hay cả nhà xuất bản.
- Không biết dòng nào hưởng chương trình nào, nên không thống kê được chương trình bán được bao nhiêu, và không làm được
  quy tắc đổi trả theo chương trình.
- Dừng chương trình bằng cách sửa ngày: mất lịch sử, không biết ai dừng, vì sao.

## 2. Thực tế

- Bán lẻ ở Việt Nam thường ghi rõ hàng khuyến mãi, giảm giá **không áp dụng đổi trả** (ví dụ chính sách của MIA,
  Pharmacity), thường kèm ngoại lệ hàng lỗi do nhà sản xuất.
- Luật Bảo vệ quyền lợi người tiêu dùng số 19/2023/QH15 (hiệu lực 01/07/2024) có điều riêng về trách nhiệm với hàng
  hoá có khuyết tật (Điều 32). Vì vậy đổi hàng lỗi vẫn nên làm được kể cả với hàng khuyến mãi; phần này nên hỏi lại
  pháp chế khi áp dụng thật.
- Các hình thức hay gặp ở nhà sách: giảm % giá bìa theo đầu sách, nhà xuất bản hoặc danh mục; đồng giá; giảm theo giá
  trị đơn; ưu đãi theo hạng thành viên; mua kèm, tặng quà; mã giảm giá.

## 3. Mô hình đề xuất

### 3.1 Chương trình khuyến mãi

| Trường | Ghi chú |
|---|---|
| Mã | Server sinh khi lưu (sửa lỗi 1) |
| Tên, mô tả | Bắt buộc có tên; hiện ở màn hình bán hàng và trên hoá đơn |
| Loại | Sản phẩm / Hoá đơn |
| Từ ngày, đến ngày | Tính cả hai ngày, như hiện tại |
| Cửa hàng áp dụng | Toàn chuỗi hoặc một số cửa hàng. Áp dụng theo cửa hàng gốc của thu ngân |
| Cho đổi trả | Chỉ có ở khuyến mãi sản phẩm, mặc định **không** (mục 3.6) |
| Người tạo, người sửa cuối, thời điểm | |
| Dừng sớm | Thời điểm dừng, người dừng, lí do |

### 3.2 Vòng đời

| Trạng thái | Nghĩa | Sửa được |
|---|---|---|
| Nháp | Đang soạn, chưa áp dụng | Mọi thứ; xoá được |
| Sắp diễn ra | Đã kích hoạt, chưa tới ngày bắt đầu | Mọi thứ; huỷ được (thành "Đã dừng", không chạy ngày nào) |
| Đang diễn ra | Trong khoảng ngày | Tên, mô tả, ngày kết thúc (không trước hôm nay), cho đổi trả. Muốn đổi mức giảm hay sản phẩm thì dừng rồi tạo chương trình mới |
| Đã kết thúc | Qua ngày kết thúc | Không |
| Đã dừng | Dừng sớm, có hiệu lực **ngay lập tức** chứ không đợi hết ngày | Không |

"Sắp diễn ra", "Đang diễn ra", "Đã kết thúc" suy ra từ ngày, không lưu. Sửa các lỗi 3, 4, 5, 8.

### 3.3 Khuyến mãi sản phẩm

- Mức giảm: % giá bán, số tiền trên một sản phẩm, hoặc **đồng giá** (bán với giá cố định, ví dụ 20.000đ; sản phẩm có
  giá thấp hơn mức đồng giá thì giữ giá cũ).
- Chọn sản phẩm: thêm từng mã, hoặc **lọc theo danh mục, loại văn phòng phẩm, nhà xuất bản, thương hiệu rồi thêm hàng
  loạt**. Lưu thành danh sách sản phẩm cụ thể: sản phẩm mới tạo sau không tự vào chương trình.
- Một sản phẩm thuộc nhiều chương trình cùng lúc: lấy mức giảm tốt nhất (như hiện tại). Lúc kích hoạt, màn hình
  **cảnh báo** sản phẩm đang có chương trình khác trùng thời gian.
- Lúc kích hoạt, màn hình **cảnh báo** sản phẩm có giá sau giảm thấp hơn giá vốn (chỉ cảnh báo vì xả hàng là hợp lệ).

### 3.4 Khuyến mãi hoá đơn

- Mức giảm: % hoặc số tiền trên tổng; thêm **giảm tối đa** cho loại %.
- Điều kiện: **giá trị đơn tối thiểu** (tính trên tổng sau giảm giá sản phẩm), **hạng thành viên tối thiểu**.
- Đối tượng: **Mọi khách** (kể cả khách lẻ) hoặc **Thành viên từ hạng …** (khách lẻ không được).
- Mỗi hoá đơn tối đa một khuyến mãi hoá đơn; server gợi ý cái giảm nhiều nhất, thu ngân chọn được cái khác (như hiện tại).

### 3.5 Cộng dồn

Giảm giá sản phẩm trước, rồi khuyến mãi hoá đơn tính trên tổng **sau** giảm giá sản phẩm (như hiện tại). Mỗi khuyến mãi
hoá đơn có ô **"Không áp dụng cho hàng đang giảm giá"** (mặc định tắt): bật thì dòng đang hưởng khuyến mãi sản phẩm
không tính vào đơn tối thiểu, không được giảm thêm; khi đổi trả, phần khuyến mãi hoá đơn cũng chỉ chia cho các dòng
còn lại.

### 3.6 Đổi trả hàng khuyến mãi [đã chốt]

- Dòng hàng hưởng **khuyến mãi sản phẩm** mà chương trình không bật "Cho đổi trả" thì **không trả, không đổi** được.
- Các dòng khác trong cùng hoá đơn đổi trả bình thường, **kể cả khi hoá đơn có khuyến mãi hoá đơn**. Tiền hoàn vẫn chia
  khuyến mãi hoá đơn theo giá trị dòng như giai đoạn 3.
- **Ngoại lệ hàng lỗi:** được đổi **đúng sản phẩm đó, đúng số lượng** (đổi 1-1). Toàn bộ số đổi là hàng lỗi (không nhập
  lại kho bán được), bắt buộc ghi lí do, không hoàn tiền, không đổi sang hàng khác, không phát sinh tiền chênh lệch
  dù giá hiện tại đã khác.
- Lúc bán, hoá đơn ghi lại dòng nào hưởng chương trình nào và dòng đó có được đổi trả không. Bật, tắt "Cho đổi trả" chỉ
  ảnh hưởng hoá đơn bán sau đó.
- Hoá đơn bán **trước** khi cập nhật không ghi chương trình theo dòng, nên vẫn đổi trả như cũ. Hạn đổi trả 7 ngày nên
  việc này chỉ kéo dài một tuần.
- Màn hình bán hàng và hoá đơn in ghi "Hàng khuyến mãi, không đổi trả" ở dòng đó, để thu ngân báo khách trước khi
  thanh toán. Màn hình đổi trả hiện dòng đó bị khoá kèm lí do, chỉ cho "Đổi hàng lỗi".

### 3.7 Hiển thị khi bán

- Mỗi dòng hiện tên chương trình đang hưởng và giá sau giảm.
- Danh sách khuyến mãi hoá đơn hiện tên, điều kiện, số tiền giảm; chương trình chưa đủ điều kiện thì hiện còn thiếu
  bao nhiêu ("Mua thêm 45.000đ để được giảm 30.000đ").

### 3.8 Hình thức khuyến mãi khác

| Hình thức | Ví dụ | Độ khó |
|---|---|---|
| Đồng giá | Mọi sách thiếu nhi 20.000đ | Thấp. **Làm ở giai đoạn này** |
| Mua X tặng Y | Mua 2 tặng 1 cùng đầu sách | Trung bình: tính theo số lượng, ảnh hưởng đổi trả một phần |
| Mã giảm giá (voucher) | Nhập mã `SACHHAY` giảm 20.000đ, mỗi mã dùng một lần | Cao: phát hành, giới hạn lượt, chống dùng lại |
| Quà tặng kèm | Mua sách tặng bookmark | Cao: quà là hàng trong kho, cần xuất kho |

Mua X tặng Y, mã giảm giá, quà tặng kèm để giai đoạn sau.

## 4. Phân quyền

- Xem danh sách chương trình: mọi nhân viên (thu ngân cần biết chương trình đang chạy).
- Tạo, sửa, kích hoạt, dừng: `PROMOTION_MANAGE`, đổi từ quyền toàn chuỗi sang **theo cửa hàng**. Chương trình cho
  cửa hàng nào thì cần quyền tại cửa hàng đó; chương trình toàn chuỗi cần quyền ở mọi cửa hàng (Quản trị, hoặc vai trò
  tự tạo được phân công toàn chuỗi, ví dụ "Marketing"). Cửa hàng trưởng (vai trò mẫu, phân công tại cửa hàng gốc) chỉ
  còn tạo được chương trình cho cửa hàng mình.
- Mọi lần tạo, sửa, dừng đều ghi lại người làm và thời điểm.

## 5. Dữ liệu cũ sau V6

- Chương trình cũ: tên = mã cũ, áp dụng toàn chuỗi, trạng thái suy ra từ ngày, "Cho đổi trả" = không (theo quy tắc
  mới, chỉ ảnh hưởng hoá đơn bán sau khi cập nhật).
- Khuyến mãi hoá đơn cũ: đơn tối thiểu 0, không giảm tối đa, cộng dồn, đối tượng "Thành viên từ hạng" cũ, nên khách
  lẻ vẫn không được hưởng như trước.
- Chương trình đã bị "gỡ" bằng hệ thống cũ trông như chương trình kết thúc bình thường; không phân biệt lại được.

## 6. Ảnh hưởng tới phần đã làm

- Bán hàng (`PricingService`): lọc theo cửa hàng, đơn tối thiểu, giảm tối đa, ghi chương trình theo dòng.
- Đổi trả (`ReturnService`): chặn dòng không đổi trả, đổi hàng lỗi 1-1.
- Hoá đơn PDF, màn hình Bán hàng, Quản lí đơn bán, Tạo đơn đổi trả: hiện tên chương trình và ghi chú không đổi trả.
- Phân quyền: `PROMOTION_MANAGE` thành quyền theo cửa hàng, chuyển khỏi nhóm "Màn hình cũ (RMI)".
- Gỡ hai màn hình RMI khuyến mãi, thay bằng một màn hình REST hai thẻ (Sản phẩm, Hoá đơn).

## 7. Để sau

Giới hạn số suất hoặc ngân sách của chương trình, khuyến mãi theo giờ (giờ vàng), theo phương thức thanh toán, báo cáo
hiệu quả chương trình (làm ở giai đoạn Thống kê, dựa trên dữ liệu chương trình theo dòng ghi từ giai đoạn này).

## 8. Quyết định đã chốt

| Câu hỏi | Quyết định |
|---|---|
| Hàng khuyến mãi có đổi trả không | Không, chỉ áp dụng cho dòng hưởng khuyến mãi sản phẩm; khuyến mãi hoá đơn không làm mất quyền đổi trả |
| Hàng khuyến mãi bị lỗi | Đổi 1-1 đúng sản phẩm đó, không hoàn tiền |
| Quy tắc cố định hay tuỳ chương trình | Tuỳ chương trình, ô "Cho đổi trả" mặc định tắt |
| Hình thức khuyến mãi | Hai loại hiện có (thêm tên, đơn tối thiểu, giảm tối đa, chọn sản phẩm theo nhóm) + đồng giá |
| Phạm vi cửa hàng | Toàn chuỗi hoặc một số cửa hàng; `PROMOTION_MANAGE` theo cửa hàng, cửa hàng trưởng tạo cho cửa hàng mình |
| Cộng dồn | Tuỳ khuyến mãi hoá đơn, ô "Không áp dụng cho hàng đang giảm giá" mặc định tắt |
| Khách lẻ | Được hưởng khuyến mãi hoá đơn "Mọi khách"; chương trình cũ giữ "chỉ thành viên" |

## Nguồn tham khảo

- Chính sách đổi trả MIA: https://mia.vn/thong-tin/chinh-sach-doi-tra-512
- Chính sách đổi trả Pharmacity: https://www.pharmacity.vn/page/chinh-sach-doi-tra
- Luật Bảo vệ quyền lợi người tiêu dùng số 19/2023/QH15:
  https://luatvietnam.vn/thuong-mai/luat-bao-ve-quyen-loi-nguoi-tieu-dung-2023-so-19-2023-qh15-259732-d1.html
