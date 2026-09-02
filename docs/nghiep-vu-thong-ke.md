# Nghiệp vụ thống kê (giai đoạn 8)

Tài liệu mô tả ba màn hình thống kê đang chạy qua RMI, các lỗi đã kiểm chứng trong code cũ, cách các phần mềm bán lẻ thực
tế làm báo cáo và cách làm lại. Các điểm có ghi **[đã chốt]** đã được chủ dự án quyết; xem mục 8.

Từ ngữ dùng trong tài liệu (theo cách gọi của KiotViet, Sapo và chế độ kế toán):

- **Tiền hàng**: giá bán niêm yết × số lượng, chưa trừ giảm giá.
- **Doanh số**: số tiền ghi trên hoá đơn, **gồm VAT** (giá bán của cửa hàng đã gồm VAT).
- **Doanh thu thuần**: doanh số sau khi trừ hàng bán bị trả lại, **chưa gồm VAT**.
- **Giá vốn**: giá vốn bình quân **tại thời điểm bán** (giai đoạn 4 đã ghi vào thẻ kho mỗi lần bán).
- **Lợi nhuận gộp** = doanh thu thuần − giá vốn.

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách đang làm

Menu **Thống kê** có ba màn hình RMI, chỉ chặn ở menu bằng quyền `STATISTICS_VIEW` (nhóm "Màn hình cũ", phạm vi toàn
chuỗi; vai trò mẫu Cửa hàng trưởng và **Nhân viên bán hàng** đều có).

| Màn hình | Người dùng thấy | Cách tính |
|---|---|---|
| Thống kê doanh thu | Chọn tháng, năm. Ô số: tổng hoá đơn, tổng hoá đơn trả, tổng đơn nhập, tổng doanh thu, "Chỉ tiêu" (% của 50.000.000đ). Biểu đồ tròn sách / văn phòng phẩm. Biểu đồ 31 cột doanh thu theo ngày | Tổng `totalDue` hoá đơn đã thanh toán trong tháng; trừ tiền hoàn của đơn đổi trả đã duyệt **theo tháng của hoá đơn gốc**; tỉ lệ sách / VPP theo **số lượng** |
| Thống kê sản phẩm | Chọn một ngày. Bảng sản phẩm bán trong ngày: mã, tên, số lượng, giá, tổng doanh thu. Biểu đồ "top 10 bán chạy trong tháng" | Số lượng của **ngày**; doanh thu của **cả tháng**; top 10 xếp theo **số hoá đơn** có sản phẩm |
| Thống kê khách hàng | Tổng khách thành viên, tổng nam, tổng nữ, 6 nhóm giới × tuổi (<18, 18–40, >40), biểu đồ "polar" | Đếm mọi dòng trong bảng `Customer`, không theo kỳ, không gắn với mua hàng |

Đây là ba màn hình cuối cùng còn cần RMI server cũ (`omega-book-source`).

### 1.2 Lỗi trong code cũ

Các lỗi dưới đây đã được kiểm chứng lại trên code (đọc code, chạy thử thư viện biểu đồ không giao diện). Những điều nghi
ngờ nhưng không chứng minh được (lệch múi giờ giữa các máy, khách hàng trùng hồ sơ) không đưa vào.

**Thống kê doanh thu**

| # | Lỗi | Hậu quả |
|---|---|---|
| 1 | Đếm đơn đổi trả gọi `getFirstResult()` (vị trí phân trang) thay vì lấy kết quả; câu truy vấn không bao giờ chạy ([nâng cấp](nang-cap-tu-he-thong-cu.md), lỗi 12 giai đoạn 3) | "Tổng hoá đơn trả" luôn bằng 0 |
| 2 | Tiền hoàn trừ vào **tháng của hoá đơn gốc** | Bán tháng 2, trả tháng 3 thì doanh thu tháng 2 bị giảm sau khi tháng 2 đã báo cáo; tháng 3 không giảm |
| 3 | "Tổng doanh thu" đã trừ tiền hoàn, còn biểu đồ cột theo ngày và % chỉ tiêu thì không | Tháng có hàng trả: cộng các cột lớn hơn tổng doanh thu; % chỉ tiêu ≠ tổng doanh thu / 50 triệu |
| 4 | Chỉ tiêu **50.000.000đ** viết cứng ở server, nhãn viết cứng ở client; ô "Chỉ tiêu" hiện % đạt, tháng không bán hiện ".00 %" | Mọi tháng, mọi cửa hàng, cả chuỗi chung một con số; muốn đổi phải sửa code |
| 5 | Tiền khách trả thêm khi đổi hàng (`amountDue`, giai đoạn 3) không được cộng | Doanh thu thiếu đúng số tiền đó; hàng giao khi đổi không có trong tỉ lệ sách / VPP |
| 6 | Luôn vẽ 31 cột | Tháng 2 có ngày 29, 30, 31; ngày chưa tới trông như ngày không bán được |
| 7 | Biểu đồ tròn: tháng không bán ra 0/0 = NaN, giá trị lớn nhất của biểu đồ thành NaN và không bao giờ được đặt lại | Xem một tháng trống (tháng tương lai) thì từ đó mọi tháng vẽ **trống** tới khi mở lại màn hình |
| 8 | Biểu đồ "polar": góc và bán kính đều tỉ lệ với giá trị, diện tích tăng theo **lập phương**; nhãn không có dấu % | Tỉ lệ 80/20 vẽ ra như 99/1 |
| 9 | Trục tung biểu đồ cột chỉ tăng, không bao giờ giảm | Xem tháng có ngày 90 triệu rồi xem tháng có ngày lớn nhất 2 triệu: cột chỉ cao khoảng 2% khung |
| 10 | Tỉ lệ sách / VPP tính cả hoá đơn tạm chưa thanh toán, không trừ hàng trả, tính theo **số lượng** | Một cây bút nặng bằng một cuốn sách; giỏ đang giữ cũng được tính là đã bán |
| 11 | "Tổng số đơn nhập" đếm đơn đặt hàng theo ngày nhận **lần cuối**, không lọc trạng thái, cửa hàng | Đơn nhận nhiều lần chỉ tính ở tháng của lần nhận cuối; là chỉ số nhập hàng, không phải bán hàng |
| 12 | Ô chọn tháng không nối với ô chọn năm | Bấm tiến từ tháng 12 ra tháng 1 **cùng năm** (lùi 11 tháng); bấm lùi từ tháng 1 ra tháng 12 cùng năm (tương lai, kéo theo lỗi 7) |
| 13 | Lỗi CSDL bị nuốt, trả về 0; riêng truy vấn tiền hoàn không bắt lỗi | Lỗi trông giống tháng không bán; hoặc ô số nửa tháng mới, nửa tháng cũ mà không báo gì |

**Thống kê sản phẩm**

| # | Lỗi | Hậu quả |
|---|---|---|
| 14 | Một dòng ghép **số lượng của ngày** với **doanh thu cả tháng**, dưới tiêu đề "bán trong ngày" | Số lượng × giá không bao giờ khớp doanh thu; cộng cột doanh thu ra một con số vô nghĩa |
| 15 | "Top 10 bán chạy" xếp theo **số hoá đơn** có sản phẩm, rồi vẽ doanh thu tháng của từng sản phẩm; không có tiêu chí phụ khi bằng nhau | 12 hoá đơn mỗi cái 1 cuốn đứng trên 3 hoá đơn 50 cuốn; cột không giảm dần; hạng 10 đổi giữa các lần xem |
| 16 | Tính cả hoá đơn tạm, không trừ hàng trả, không có hàng giao khi đổi | Sản phẩm bị trả nhiều vẫn lọt top; số liệu ngày cũ thay đổi khi hoá đơn tạm được thanh toán hoặc bị xoá |
| 17 | "Giá tiền" là giá niêm yết **hiện tại**, không phải giá đã bán; RMI server giữ bản sản phẩm đọc lần đầu, không bao giờ đọc lại | Sau khuyến mãi, đổi giá: số lượng × giá ≠ doanh thu. Sửa tên, giá ở màn hình mới không hiện ở đây cho tới khi khởi động lại RMI server |
| 18 | Cột biểu đồ ghi mã sản phẩm, không ghi tên, không có số, không có chú thích tiền | Không đọc được doanh thu từng cột; sản phẩm top 10 không bán hôm đó thì không tra được trên màn hình |
| 19 | Trục tung không giảm (như lỗi 9) | Như lỗi 9 |
| 20 | Mỗi lần đổi ngày gọi 12 + 2N lần RMI tuần tự trên luồng giao diện (N = số sản phẩm bán trong ngày), gửi cả ảnh bìa qua RMI; đổi ngày trong cùng tháng vẫn tính lại biểu đồ | Màn hình treo mỗi lần chọn ngày, càng lâu khi bán càng nhiều |
| 21 | Loại sản phẩm hiện tên hằng tiếng Anh; tiền ở bảng có "₫", trục biểu đồ không | `BOOK`, `STATIONERY` trên giao diện tiếng Việt |

**Thống kê khách hàng**

| # | Lỗi | Hậu quả |
|---|---|---|
| 22 | Danh sách khách nạp **một lần** khi khởi động RMI server, không bao giờ nạp lại | Khách thêm, sửa ở màn hình mới (giai đoạn 2) không vào tổng và 6 nhóm cho tới khi khởi động lại RMI server |
| 23 | "Tổng khách nữ" = tổng (bản cũ) − số nam (đếm mới) | Sai ngay khi có khách mới, có thể **âm**; 6 nhóm cộng lại không bằng tổng; % trên biểu đồ không cộng đủ 100 |
| 24 | Tuổi = số ngày / 365 | Khách sát sinh nhật bị lệch nhóm so với bộ lọc tuổi ở màn hình Khách hàng (tính tuổi theo lịch) |
| 25 | Đếm cả khách lẻ `KH000000000` | Tổng thành viên, tổng nam, nhóm "Nam < 18" mỗi số thừa 1 |
| 26 | Biểu đồ "polar" như lỗi 8 | Nhóm nhỏ biến mất: "Nữ > 40" (3 người) vẽ ra 0 điểm ảnh cạnh "Nữ 18–40" (38 người) |
| 27 | Lỗi CSDL bị nuốt | "Tổng khách nam" = 0, "Tổng khách nữ" = toàn bộ, không báo gì |

**Chung**

| # | Lỗi | Hậu quả |
|---|---|---|
| 28 | Không tìm được RMI server thì biến dịch vụ là `null`, màn hình văng `NullPointerException` trong hàm dựng | Bấm menu không có gì xảy ra, không có thông báo |
| 29 | Không truy vấn nào lọc hay nhóm theo cửa hàng | Cửa hàng trưởng chỉ thấy số cả chuỗi; không so sánh được cửa hàng; không đối chiếu được với kết toán ngày (giai đoạn 7) |
| 30 | Server không kiểm tra quyền; quyền "Thống kê" phạm vi toàn chuỗi và vai trò Nhân viên bán hàng có sẵn | Thu ngân một cửa hàng xem được doanh thu cả chuỗi; ai kết nối được cổng RMI là đọc được |
| 31 | Lọc ngày bằng `YEAR()`, `MONTH()` trên cột; bảng `Bill` không có index theo ngày | Mỗi lần xem quét toàn bộ lịch sử hoá đơn |
| 32 | Phải chạy RMI server cũ để xem thống kê. RMI server dùng Hibernate `hbm2ddl.auto=update` **trên chính CSDL do Flyway quản lý**, và mở 20 dịch vụ RMI không xác thực | Có thể tạo lại ràng buộc duy nhất trên `ReturnOrder.orderID` mà V3 đã bỏ, làm hỏng việc một hoá đơn đổi trả nhiều lần |

### 1.3 Chỗ chưa giống thực tế

- Doanh thu **gồm VAT**, không tách theo thuế suất; không có giá vốn, lợi nhuận gộp, dù từ giai đoạn 4 mỗi lần bán đã
  ghi giá vốn vào thẻ kho.
- Không có chuỗi tiền hàng → giảm giá → hàng trả → doanh thu thuần; một chữ "doanh thu" mà ba con số khác nhau (lỗi 3).
- Chỉ xem theo một tháng (doanh thu) hoặc một ngày (sản phẩm); không chọn kỳ, không so sánh kỳ trước, cùng kỳ năm trước.
- Không theo cửa hàng, không so sánh cửa hàng.
- Hàng hoá: không theo thể loại, nhà xuất bản, thương hiệu; không có hàng chậm bán, tồn kho; xếp hạng sai tiêu chí.
- Khách hàng: chỉ đếm hồ sơ theo giới, tuổi; không gắn với mua hàng (khách mua trong kỳ, khách mới, khách quay lại,
  theo hạng thành viên).
- Chưa có báo cáo nhân viên, báo cáo hiệu quả khuyến mãi (README giai đoạn 6 hẹn sang giai đoạn này), báo cáo chênh lệch
  két theo nhân viên (giai đoạn 7 hẹn sang giai đoạn này).
- Không xuất Excel, không bấm vào một con số để xem các hoá đơn tạo nên nó.

## 2. Thực tế

Đã tìm hiểu hướng dẫn sử dụng của KiotViet, Sapo, MISA eShop, Haravan, Nhanh.vn, Shopify, Square, Lightspeed, Odoo, phần
mềm nhà sách (Bookmanager, Anthology, BookNet Canada, Edelweiss) và chế độ kế toán, luật thuế, luật bảo vệ dữ liệu cá
nhân. Môi trường làm việc không mở trực tiếp được trang của các hãng, nên nội dung lấy từ trích đoạn kết quả tìm kiếm;
chỗ nào chưa chắc có ghi chú.

**Doanh thu, VAT, giảm giá**

- Shopify, Square, Lightspeed, Sapo, Haravan (báo cáo VAT), KiotViet (chế độ giá đã gồm thuế) đều tính **doanh thu thuần
  chưa gồm thuế**, thuế là một cột riêng. KiotViet ghi rõ: báo cáo doanh thu luôn theo giá **trước thuế**, còn báo cáo
  cuối ngày (đối chiếu tiền) theo giá **sau thuế**.
- Chuỗi phổ biến: Tiền hàng → Giảm giá (sản phẩm, hoá đơn) → Doanh thu → Trả hàng → **Doanh thu thuần** → Giá vốn →
  **Lợi nhuận gộp**, % lợi nhuận gộp = lợi nhuận gộp / doanh thu thuần.
- Giảm giá cấp hoá đơn được **chia cho các dòng theo tỉ lệ thành tiền** khi xem theo sản phẩm, theo thuế suất (KiotViet,
  Shopify). Hệ thống ta đã có đúng quy tắc chia này ở đổi trả (giai đoạn 3).
- Kế toán Việt Nam (Thông tư 200, từ 01/01/2026 là **Thông tư 99/2025/TT-BTC**; doanh nghiệp nhỏ dùng Thông tư 133):
  doanh thu **không gồm VAT**; các khoản giảm trừ doanh thu gồm chiết khấu thương mại, giảm giá hàng bán, **hàng bán bị
  trả lại**; doanh thu thuần = doanh thu − giảm trừ. Giảm giá đã trừ ngay trên hoá đơn thì ghi doanh thu theo giá đã
  giảm (không vào giảm trừ). Với cửa hàng, chỉ **hàng trả** là giảm trừ doanh thu theo kế toán; cột giảm giá là số liệu
  quản lý.
- VAT khác nhau theo mặt hàng và theo thời gian: sách giáo khoa, giáo trình, sách chính trị, pháp luật, khoa học kỹ
  thuật... không chịu thuế; sách khác 5%; văn phòng phẩm 10%, đang giảm còn 8% tới 31/12/2026 (Luật 48/2024/QH15, Nghị
  quyết 204/2025/QH15). Doanh thu gồm VAT vì vậy trộn nhiều mức thuế, so sánh giữa các năm bị lệch khi thuế đổi.

**Ngày, cửa hàng của số liệu**

- Hàng trả được tính vào **ngày xử lý trả hàng**, không sửa lại ngày bán gốc (Shopify, Square, KiotViet: phiếu trả hàng
  là chứng từ riêng). Kế toán cũng ghi giảm doanh thu vào **kỳ phát sinh** việc trả hàng. Kỳ đã báo cáo không đổi.
- Đổi hàng = trả hàng cũ + bán hàng mới, trên cùng một phiếu, tiền chênh lệch thu thêm hoặc trả lại (KiotViet, Dynamics,
  Shopify). Không tính "tiền thu thêm" là doanh thu riêng (sẽ tính trùng).
- Báo cáo bán hàng nhóm theo **ngày lịch theo giờ cửa hàng** của thời điểm bán (Shopify, Lightspeed, Square cho dời giờ
  bắt đầu ngày). Đối chiếu tiền làm riêng theo ca, phiên quầy; Lightspeed ghi rõ hai số "không nhất thiết khớp" và cho
  xem chênh lệch. Lấy ngày theo kết ca có rủi ro: quên kết ca thì doanh số dồn sang ngày sau (Oracle Xstore).

**Giá vốn, lợi nhuận**

- Giá vốn lấy **tại thời điểm bán** (Lightspeed, Sapo, Shopify, KiotViet); tính lại bằng giá vốn hiện tại làm lợi nhuận
  các kỳ cũ thay đổi mỗi lần nhập hàng (Nhanh.vn làm vậy, bị coi là lỗi).
- Hàng trả hoàn lại giá vốn: Lightspeed trừ giá vốn hàng trả; cách chặt chẽ là hoàn **đúng giá vốn lúc bán** để trả cả
  hoá đơn thì lợi nhuận về 0.
- Dòng **chưa có giá vốn** không tính như giá vốn 0 (lãi 100%): Shopify tách "doanh thu chưa có giá vốn", % lợi nhuận chỉ
  tính trên phần có giá vốn; Odoo coi giá vốn 0 là lỗi.

**Phân quyền xem báo cáo**

- Mọi hệ thống tìm được đều **tách** quyền xem doanh thu và quyền xem **giá vốn, lợi nhuận**: Sapo ("Báo cáo doanh thu"
  và "Báo cáo lợi nhuận" riêng, theo chi nhánh), KiotViet (nhân viên không thấy giá nhập, giá vốn nếu không được cấp),
  Haravan (quyền xem giá vốn riêng; xem tất cả chi nhánh là quyền riêng), MISA ("Xem giá vốn trên chứng từ bán hàng, báo
  cáo bán hàng"), Lightspeed ("Show product costs"), Shopify ("View product costs").
- Báo cáo **giới hạn theo chi nhánh** được phân công; xem cả chuỗi là quyền của chủ hoặc cấp riêng.
- Thu ngân thường chỉ thấy **số của mình trong ngày** (KiotViet báo cáo cuối ngày; Lightspeed "own sales"; Shopify POS
  theo điểm bán của máy). Trong hệ thống ta, việc này đã có ở kết ca (giai đoạn 7).

**Chỉ tiêu và so sánh**

- KiotViet, Sapo, Haravan, MISA eShop **không có màn hình chỉ tiêu**; mỗi số đều kèm so sánh **kỳ trước** và **cùng kỳ năm
  trước** ("Năm trước" của Sapo, Haravan), KiotViet thêm trung bình mỗi ngày.
- Chỉ tiêu theo cửa hàng theo tháng có ở Lightspeed R-Series, Odoo, DealPOS, Rewaa; Lightspeed so **tiến độ**: chỉ tiêu
  tính đến hôm nay chứ không lấy số đầu tháng chia chỉ tiêu cả tháng. Chỉ tiêu theo từng nhân viên bị khuyến cáo dễ gây áp
  lực, không công bằng giữa các ca (Hiệp hội Bán lẻ Úc, nghiên cứu NBER).
- Nhà sách có mùa vụ rõ (tựu trường tháng 8, Tết, hội sách tháng 4); Tết lúc tháng 1 lúc tháng 2 nên so tháng với tháng
  cùng kỳ dễ sai, nên so gộp tháng 1 + 2. Phần mềm nhà sách Bookmanager so cùng kỳ năm trước, ngày cuối là "hôm qua".
- Hai kỳ so sánh phải **cùng độ dài** (1–18/5 với 1–18/4), không so tháng đang chạy với cả tháng trước.

**Hàng hoá, nhà sách**

- Sách bán chạy xếp theo **số lượng** (danh sách của Hiệp hội Nhà sách Mỹ, BookScan), kèm bảng theo doanh thu, lợi nhuận;
  KiotViet dùng "số lượng thực bán" = bán − trả.
- Nhà sách theo dõi theo thể loại, tác giả, nhà xuất bản (MISA eShop cho sách), **hàng tồn lâu, chậm bán** (không bán trong
  N ngày, kèm giá trị tồn) để trả nhà cung cấp hoặc xả hàng (Bookmanager, Edelweiss: tựa không bán quá 1 năm). Vòng quay
  kho, tỉ lệ bán ra (sell-through) dùng ít hơn ở cửa hàng nhỏ.

**Khách hàng, dữ liệu cá nhân**

- "Khách mới / khách quay lại" của người mua tính theo **lần mua đầu tiên** (Shopify, Square, Lightspeed); "hội viên mới"
  theo **ngày tạo hồ sơ** (KiotViet, Lightspeed "customers added"). Hệ thống lớn lưu cả hai.
- Chỉ số hay dùng: tỉ lệ hoá đơn có khách thành viên (Lightspeed "capture rate"), khách mua trong kỳ, khách mới, tỉ lệ mua
  lại, chi tiêu theo hạng, khách mua nhiều nhất. Hệ thống ta không cho đổi điểm, nên không có "nợ điểm".
- Luật Bảo vệ dữ liệu cá nhân 91/2025/QH15 và Nghị định 356/2025/NĐ-CP (thay Nghị định 13/2023) hiệu lực từ 01/01/2026:
  giới tính, ngày sinh, số điện thoại là dữ liệu cá nhân **cơ bản**; nguyên tắc **tối thiểu hoá**, đúng mục đích. Báo cáo
  tổng hợp ít rủi ro; danh sách khách có tên, số điện thoại nên giới hạn và che bớt số (không có quy định bắt buộc che,
  đây là suy ra từ nguyên tắc). Mã khách hàng của ta chứa năm sinh và giới tính.

**Biểu đồ**

- Không dùng biểu đồ tròn quá 5 phần, không 3D; biểu đồ cột phải bắt đầu từ 0 (Stephen Few, hướng dẫn trực quan hoá của
  EU, Cơ quan Thống kê Anh). Mỗi con số cần có "so với cái gì".

## 3. Mô hình đề xuất

### 3.1 Định nghĩa số liệu [đã chốt]

Mọi màn hình dùng chung một chuỗi số liệu, tính từ dữ liệu sẵn có:

| # | Dòng | Lấy từ |
|---|---|---|
| 1 | Tiền hàng (gồm VAT) | Σ giá bán × số lượng các dòng hoá đơn đã thanh toán |
| 2 | − Giảm giá sản phẩm | Σ tiền giảm của dòng (`OrderDetail.seasonalDiscount`) |
| 3 | − Giảm giá hoá đơn | Σ (thành tiền các dòng − `totalDue`), không âm. Hoá đơn mới thì bằng `subTotal` − `totalDue`; `subTotal` của hoá đơn cũ có lúc lệch với các dòng nên không dùng |
| 4 | = **Doanh số bán** (gồm VAT) | Σ `totalDue`; khớp danh sách hoá đơn |
| 5 | − Hàng bán bị trả lại (gồm VAT) | Σ giá trị hàng trả của đơn đổi trả **đã duyệt** (đã tính đúng giá khách trả, giai đoạn 3) |
| 6 | + Hàng giao khi đổi (gồm VAT) | Σ giá trị hàng giao của đơn đổi hàng đã duyệt |
| 7 | = Doanh số thuần (gồm VAT) | 4 − 5 + 6 |
| 8 | − Thuế GTGT | Mỗi dòng: tiền khách trả của dòng × VAT / (100 + VAT), theo thuế suất ghi trên dòng |
| 9 | = **Doanh thu thuần** (chưa VAT) | 7 − 8 |
| 10 | − Giá vốn | Mục 3.3 |
| 11 | = **Lợi nhuận gộp**, % lợi nhuận gộp | 9 − 10; % tính trên phần doanh thu **có giá vốn** |

- Số chính trên màn hình là **Doanh thu thuần chưa VAT** (đúng kế toán và cách các phần mềm làm, so được lợi nhuận giữa
  sách 5% và văn phòng phẩm 8–10%); luôn có thêm cột **Doanh số gồm VAT** để đối chiếu với tiền thu, với kết toán ngày.
- Tiền khách thực trả của từng dòng (dùng khi xem theo sản phẩm, theo thuế suất) chia giảm giá hoá đơn theo tỉ lệ thành
  tiền, **dùng chung đúng quy tắc của đổi trả** (khuyến mãi "không áp dụng cho hàng đã giảm giá" thì dòng đã giảm không
  bị chia). Tổng các dòng luôn bằng doanh số bán.
- Hàng giao khi đổi hiện chưa ghi thuế suất: V8 thêm cột VAT cho dòng hàng giao, điền theo thuế suất hiện tại của sản
  phẩm cho đơn cũ, ghi đúng thuế suất lúc lập đơn cho đơn mới.
- Giá trị hàng trả, hàng giao lấy theo số đã làm tròn trên đơn (số dùng tính tiền hoàn); thành tiền từng dòng chưa làm
  tròn (giá sau khuyến mãi % có số lẻ) được chia lại cho khớp, lệch dưới 1 đồng mỗi đơn. Nhờ vậy hàng trả trừ hàng giao
  bằng đúng tiền đã hoàn, đã thu.
- Hoá đơn tạm (chưa thanh toán) **không bao giờ** vào thống kê. Đơn đổi trả chờ duyệt, bị từ chối không vào doanh thu;
  số đơn chờ duyệt hiện riêng để biết.
- Tiền làm tròn tới đồng khi hiển thị; mọi tổng cộng từ số chưa làm tròn.

### 3.2 Ngày và cửa hàng của số liệu [đã chốt]

| Chứng từ | Tính vào ngày | Tính vào cửa hàng |
|---|---|---|
| Hoá đơn | Ngày lịch của giờ thanh toán (`orderAt`, giờ Việt Nam do server ghi) | Cửa hàng của hoá đơn (V7) |
| Đơn đổi trả (hàng trả, hàng giao khi đổi) | **Ngày duyệt** (`decidedAt`): lúc đơn có hiệu lực, hàng nhập lại kho | Cửa hàng lập đơn, cũng là nơi nhận hàng về kho |
| Hoàn tiền chuyển khoản | Chỉ hiện ở phần thanh toán, theo ngày kế toán chuyển | Cửa hàng của đơn |

- Kỳ đã báo cáo không bao giờ đổi (sửa lỗi 2). Muốn xem "tỉ lệ trả hàng theo kỳ bán gốc" thì là một phân tích riêng, để
  sau.
- Ngày lịch khác "ngày kinh doanh" của ca (giai đoạn 7) khi ca bán qua nửa đêm. Thống kê dùng ngày lịch; **đối chiếu
  tiền** vẫn dùng kết toán ngày (giai đoạn 7, theo ngày của ca); hai số có thể lệch ở ca qua nửa đêm.
- Lọc ngày theo khoảng nửa mở [từ 00:00, tới ngày sau 00:00), không bọc cột trong hàm (dùng được index).

### 3.3 Giá vốn và lợi nhuận gộp

- Giá vốn hàng bán = Σ (số lượng × giá vốn) của các dòng thẻ kho loại **Bán hàng** gắn với hoá đơn (giai đoạn 4 ghi giá
  vốn bình quân lúc bán, theo mã hoá đơn, sản phẩm). Không dùng giá vốn hiện tại cho kỳ cũ.
- Hàng trả: trừ giá vốn **đúng bằng giá vốn lúc bán** của sản phẩm đó trên hoá đơn gốc × số lượng trả, ở ngày duyệt; trả
  cả hoá đơn thì lợi nhuận về 0. (Kho vẫn nhập lại theo giá vốn bình quân lúc duyệt như giai đoạn 4; chênh lệch nhỏ này
  không đưa vào báo cáo bán hàng.)
- Hàng giao khi đổi: cộng giá vốn của dòng thẻ kho **Xuất đổi hàng**.
- Hàng trả về kho hỏng vẫn được trừ giá vốn như trên; thiệt hại thể hiện sau ở phiếu xuất huỷ hoặc trả nhà cung cấp.
- **Chưa có giá vốn**: hoá đơn bán trước giai đoạn 4 (không có thẻ kho) và dòng có giá vốn 0 (sản phẩm chưa từng nhập).
  Phần doanh thu này hiện thành dòng riêng "Doanh thu chưa có giá vốn", không tính vào giá vốn, lợi nhuận, %; có cảnh báo
  khi dòng này khác 0.

### 3.4 Kỳ báo cáo, so sánh, chỉ tiêu [đã chốt]

- Chọn kỳ: Hôm nay, Hôm qua, 7 ngày qua, Tháng này, Tháng trước, Năm nay, Tuỳ chọn (tối đa 366 ngày). Nhóm theo ngày,
  tuần hoặc tháng. Biểu đồ chỉ vẽ đúng các ngày của kỳ, ngày chưa tới không vẽ (sửa lỗi 6).
- So sánh: **Kỳ trước** (cùng độ dài, ngay trước) hoặc **Cùng kỳ năm trước** (cùng ngày năm trước) hoặc không so sánh.
  Kỳ đang chạy thì kỳ so sánh cũng chỉ lấy đúng số ngày đã qua. Mỗi ô số hiện thêm % tăng giảm.
- Kỳ trọn tháng (từ ngày 1 tới cuối tháng) so với đúng các tháng trước đó; kỳ khác lùi đúng số ngày của kỳ. Cột của kỳ so
  sánh là **từng cột của kỳ này lùi cùng cách**, nên hai cột cạnh nhau luôn cùng vị trí, cùng số ngày (tuần 7–13/12 so với
  7–13/11, không so một tuần 6 ngày với một tuần 1 ngày). Ngày không có ngày tương ứng (29–31/3 so với tháng 2) để trống.
- **Chỉ tiêu:** bỏ chỉ tiêu 50 triệu viết cứng, thay bằng so sánh kỳ trước, cùng kỳ năm trước (như KiotViet, Sapo; tự xử
  lý mùa vụ, không phải nhập gì). Không làm bảng chỉ tiêu theo cửa hàng, theo nhân viên.

### 3.5 Các màn hình [đã chốt]

Menu **Thống kê** thay ba màn hình RMI bằng các màn hình gọi REST. Mọi màn hình có chung: chọn cửa hàng (một cửa hàng hoặc
"tất cả cửa hàng được xem"), chọn kỳ, so sánh, nút **Làm mới**, **Xuất Excel**; số liệu giá vốn, lợi nhuận chỉ hiện với
người có quyền (mục 4); tải dữ liệu chạy nền, không treo giao diện (sửa lỗi 13, 20, 27, 28).

**a) Doanh thu** (thay Thống kê doanh thu)

- Ô số: doanh thu thuần, số hoá đơn, giá trị trung bình / hoá đơn, số lượng trung bình / hoá đơn, hàng trả (giá trị, % so
  với doanh số), lợi nhuận gộp và %; mỗi ô kèm so sánh.
- Biểu đồ cột doanh thu thuần theo ngày / tuần / tháng, trục từ 0, có cột kỳ so sánh.
- Bảng theo thời gian với đủ các dòng ở mục 3.1 thành cột, dòng tổng; bảng theo cửa hàng khi xem nhiều cửa hàng.
- Bảng thuế GTGT theo thuế suất (không chịu thuế, 5%, 8%, 10%...): doanh thu chưa thuế, tiền thuế.
- Thanh toán: hoá đơn tiền mặt, ATM, chuyển khoản QR (PayOS), ví MoMo (từ V15, theo `Bill.paymentMethod`); khách trả
  thêm khi đổi (chỉ tiền mặt, ATM); hoàn tiền đã chuyển khoản trong kỳ (không gồm khoản đã hoàn qua MoMo) và hoàn qua
  MoMo trong kỳ (dòng riêng). Biểu đồ cơ cấu thanh toán chỉ có PayOS, MoMo khi kỳ có hoá đơn của cổng đó. Doanh thu
  không đổi theo hình thức thanh toán: hoá đơn PayOS, MoMo tính như mọi hoá đơn; tiền khách trả qua cổng mà không thành
  hoá đơn (tiền tới muộn, sai số tiền) **không** vào thống kê, chỉ ở màn hình Đối soát thanh toán.
- Bấm vào một ngày: danh sách hoá đơn, đơn đổi trả của ngày đó; bấm tiếp để xem chi tiết hoá đơn.

**b) Hàng hoá** (thay Thống kê sản phẩm)

- Lọc thêm: loại (sách, văn phòng phẩm), thể loại sách, loại văn phòng phẩm, nhà xuất bản, thương hiệu.
- Bảng sản phẩm: mã, tên, nhóm, số lượng bán, số lượng trả, **số lượng thực bán**, doanh thu thuần, giá bán trung bình
  thực tế, giá vốn, lợi nhuận gộp, %, tồn hiện tại. Sắp xếp theo cột; mặc định xếp theo **số lượng thực bán** (sửa lỗi 15).
  Một kỳ cho mọi cột (sửa lỗi 14).
- Theo nhóm: thể loại, loại văn phòng phẩm, nhà xuất bản, thương hiệu — biểu đồ thanh ngang sắp giảm dần, thay biểu đồ
  tròn sách / VPP. Nhà xuất bản đang là chữ tự do nên gộp theo tên đã bỏ khoảng trắng thừa, không phân biệt hoa thường.
- **Hàng chậm bán**: còn tồn tại cửa hàng, không bán trong N ngày (30, 60, 90, 180, 365; mặc định 90): ngày bán gần nhất,
  ngày nhập gần nhất, tồn, giá trị tồn theo giá vốn. Dùng để trả nhà cung cấp, xả hàng. Hàng nhập (phiếu nhập, nhận chuyển
  kho, tồn đầu kỳ có chứng từ) trong N ngày thì chưa tính là chậm bán. Tồn đầu kỳ V4 chép từ hệ thống cũ không tính là lần
  nhập (nó mang ngày chạy nâng cấp): hàng cũ có ngày nhập "Không rõ".

**c) Khuyến mãi** (báo cáo hiệu quả chương trình, hẹn từ giai đoạn 6)

- Mỗi chương trình trong kỳ: loại (sản phẩm, hoá đơn), số hoá đơn được áp dụng, số lượng hàng (khuyến mãi sản phẩm), tổng
  tiền giảm, doanh số các hoá đơn / dòng được giảm, giá trị trung bình hoá đơn có và không có khuyến mãi.
- Chỉ có số liệu từ giai đoạn 6 (trước đó dòng hoá đơn không ghi chương trình).

**d) Khách hàng** (thay Thống kê khách hàng)

- Ô số trong kỳ: tỉ lệ hoá đơn và doanh thu có khách thành viên (còn lại là khách lẻ), số khách mua, **khách mới**, khách
  quay lại, tỉ lệ khách mua từ 2 lần, chi tiêu trung bình / khách.
- Theo hạng thành viên (hạng hiện tại): số khách mua, doanh thu, giá trị trung bình / hoá đơn.
- Theo nhóm tuổi (nhóm như bộ lọc ở màn hình Khách hàng, tuổi theo lịch tại ngày cuối kỳ) và giới tính **của khách mua
  trong kỳ**, thanh ngang có nhóm "Không rõ" (sửa lỗi 22–26). Khách lẻ không tính vào nhóm nào.
- Khách mua nhiều nhất theo doanh thu thuần: tên, số điện thoại **che giữa** (090****567), hạng, số hoá đơn, doanh thu, lần
  mua gần nhất. File Excel cũng che số, không có ngày sinh, địa chỉ, mã khách.
- **Khách mới:** khách có hoá đơn đã thanh toán **đầu tiên** (trên toàn chuỗi) rơi vào kỳ (cách của Shopify, Square; dùng
  được với toàn bộ dữ liệu cũ, không đổi CSDL). Hạn chế: hội viên đăng ký mà chưa mua thì không thấy.

**e) Nhân viên** (mới)

- Theo người bán và cửa hàng: số hoá đơn, doanh thu thuần, giá trị trung bình / hoá đơn, số lượng trung bình / hoá đơn,
  tiền giảm giá đã cho, hàng trả của các hoá đơn người đó bán (theo ngày duyệt); lợi nhuận gộp nếu có quyền.
- Ca thu ngân (cần quyền xem quỹ tiền mặt, hẹn từ giai đoạn 7): số ca đã mở, tổng thừa, tổng thiếu, số ca lệch quá ngưỡng.
  Ngưỡng là ngưỡng **hiện tại** của cửa hàng (ca không lưu ngưỡng lúc kết), nên đổi ngưỡng thì số ca vượt ngưỡng của các
  kỳ cũ cũng đổi theo.
- Mặc định sắp theo tên, không xếp hạng; hiện số ngày có bán để đọc số liệu đúng ngữ cảnh.

Làm đủ năm màn hình a–e.

### 3.6 Xuất Excel

- Mỗi màn hình xuất đúng số liệu đang xem: dòng đầu ghi bộ lọc (cửa hàng, kỳ, so sánh), thời điểm xuất, người xuất; số để
  dạng số (cộng được trong Excel), không phải chữ đã định dạng.
- Người không có quyền giá vốn thì file không có cột giá vốn, lợi nhuận. Số điện thoại khách luôn che.

### 3.7 Hiệu năng

- Tính trực tiếp từ bảng chứng từ, không làm bảng tổng hợp sẵn (dữ liệu cỡ cửa hàng sách: vài nghìn tới vài trăm nghìn dòng
  mỗi năm). Mỗi màn hình gọi một lần, server gom bằng `GROUP BY`, không lặp truy vấn theo từng sản phẩm (sửa lỗi 20).
- V8 thêm index: hoá đơn đã thanh toán theo giờ thanh toán (kèm cửa hàng, tổng tiền, khách, nhân viên); đơn đổi trả theo
  trạng thái, ngày duyệt. Thẻ kho đã có index theo mã chứng từ.
- Bảng tổng hợp theo ngày chỉ làm khi đo thấy chậm (để sau).

## 4. Phân quyền [đã chốt]

| Quyền | Nhóm, phạm vi | Dùng cho | Vai trò mẫu |
|---|---|---|---|
| `REPORT_VIEW` (mới) | Thống kê, **theo cửa hàng** | Xem các màn hình thống kê, không có giá vốn, lợi nhuận | Quản trị, Cửa hàng trưởng, Kế toán, Xem toàn chuỗi |
| `REPORT_PROFIT_VIEW` (mới) | Thống kê, theo cửa hàng | Thấy giá vốn, lợi nhuận gộp, giá trị tồn trong thống kê; chỉ có tác dụng ở cửa hàng mà người đó cũng có `REPORT_VIEW` | Quản trị, Cửa hàng trưởng, Kế toán |
| `CASH_VIEW` (đã có) | | Cột ca thu ngân ở màn hình Nhân viên | |
| `STATISTICS_VIEW` | | **Bỏ** | |

- Người có quyền ở **mọi** cửa hàng (phân công toàn chuỗi) mới thấy dòng "Toàn chuỗi" và so sánh các cửa hàng; người có
  quyền ở vài cửa hàng thấy "Các cửa hàng được xem". Server kiểm tra quyền ở từng yêu cầu (sửa lỗi 30).
- Nhân viên bán hàng **không** còn quyền thống kê; số liệu của thu ngân là số trong ca của mình khi kết ca (giai đoạn 7).
  Cửa hàng trưởng có cả hai quyền tại cửa hàng mình (hiện họ đã thấy giá vốn ở màn hình sản phẩm, tồn kho); chủ chuỗi bỏ
  bớt được trong màn hình vai trò.
- V8 chuyển dữ liệu: vai trò, quyền lẻ đang có `STATISTICS_VIEW` chuyển thành `REPORT_VIEW` (trừ vai trò mẫu Nhân viên bán
  hàng); thêm quyền cho các vai trò mẫu như bảng. Nhóm quyền "Màn hình cũ (chỉ chặn ở menu)" hết quyền nên bỏ;
  thêm nhóm "Thống kê".

## 5. Dữ liệu cũ

- Hoá đơn trước V7 không có ca; cửa hàng là cửa hàng của nhân viên bán lúc chạy V7, trống nếu nhân viên không thuộc cửa
  hàng nào. Hoá đơn không có cửa hàng nằm trong nhóm "Không rõ cửa hàng", chỉ người xem toàn chuỗi thấy.
- Hoá đơn trước giai đoạn 4 không có giá vốn: vào "Doanh thu chưa có giá vốn".
- Dòng hoá đơn trước giai đoạn 6 không ghi chương trình khuyến mãi: không vào báo cáo khuyến mãi (vẫn có tiền giảm).
- Đơn đổi trả trước giai đoạn 3: không có giá trị hàng trả, hàng giao, ngày duyệt. Dùng số tiền hoàn đã lưu, tính vào ngày
  lập đơn. Code cũ lưu tiền hoàn **của một đơn vị** cho mỗi dòng (trả 3 cuốn chỉ ghi tiền 1 cuốn), nên số trả hàng của các
  tháng đó **thấp hơn thực tế**; đây là lỗi 3 của giai đoạn 3 trong [nang-cap-tu-he-thong-cu.md](nang-cap-tu-he-thong-cu.md). Hệ thống cũ đổi hàng
  là giao lại đúng sản phẩm khách trả (lỗi 14 giai đoạn 3), nên đơn đổi cũ được tính là trả và giao cùng sản phẩm, cùng số
  lượng, 0đ: số lượng thực bán không đổi.
- Hoá đơn cũ không còn dòng nào: cả hoá đơn là một dòng "không gắn sản phẩm" (tiền hàng = tạm tính, không nhỏ hơn số
  khách trả; giảm giá hoá đơn = tiền hàng − khách trả). Hoá đơn cũ mất bớt dòng (các dòng cộng lại ít hơn khách trả): phần chênh là một dòng không gắn
  sản phẩm. Hai loại dòng này và dòng thiếu thuế suất vào nhóm **"Không rõ thuế suất"**: tính cả vào doanh thu, không tách
  được VAT, không có giá vốn. Nhờ vậy doanh số luôn bằng tổng tiền khách trả.
- Hoá đơn, đơn trả cũ không rõ nhân viên: dòng "Không rõ nhân viên" ở báo cáo nhân viên.
- Hoá đơn cũ chỉ có ngày (giờ 00:00): không ảnh hưởng thống kê theo ngày.
- Hoá đơn, đơn trả cũ **không có ngày** (cột ngày trống, CSDL cũ cho phép) không thuộc kỳ nào nên không có trong thống kê.
  Muốn tính thì sửa ngày trong CSDL trước.
- Đơn trả cũ của hoá đơn không rõ cửa hàng vẫn trừ vào cửa hàng nhận trả (mục 3.2), nên số của cửa hàng đó trong các tháng
  dùng hệ thống cũ có thể bị trừ cho hoá đơn nằm ở nhóm "Không rõ cửa hàng".
- Nâng cấp V5 cho mọi cửa hàng trưởng cũ thêm vai trò "Xem toàn chuỗi", nên họ xem được doanh thu (không có giá vốn) của
  mọi cửa hàng. Không muốn thì gỡ vai trò này ở màn hình Nhân viên.

## 6. Ảnh hưởng tới phần đã làm

- Common: quyền `REPORT_VIEW`, `REPORT_PROFIT_VIEW`, nhóm "Thống kê"; bỏ `STATISTICS_VIEW` và nhóm "Màn hình cũ"; DTO, đường
  dẫn API thống kê.
- Server: gói thống kê mới (chỉ đọc); quy tắc chia giảm giá hoá đơn cho dòng tách ra dùng chung với đổi trả; đơn đổi hàng
  ghi thuế suất của hàng giao; V8 (quyền, index, cột thuế suất hàng giao).
- Client: menu **Thống kê** gồm các màn hình mới; gỡ ba màn hình RMI. Sau giai đoạn này client **không còn gọi RMI**: gỡ cầu
  nối nhân viên cũ lúc đăng nhập, cấu hình địa chỉ RMI và các thư viện chỉ dùng cho RMI. RMI server cũ không cần chạy nữa.
- README, `docs/phan-quyen.md`: cập nhật quyền, API, lộ trình.

## 7. Để sau

Tỉ lệ trả hàng theo kỳ bán gốc; doanh số theo giờ trong ngày, thứ trong tuần; vòng quay kho, tỉ lệ bán ra theo đợt nhập,
số ngày đủ bán; phân hạng ABC; khách lâu không quay lại, phân nhóm RFM; ghi hạng khách lên hoá đơn lúc bán (hiện thống kê
theo hạng hiện tại); tách người bán và người thu tiền trên hoá đơn; giờ bắt đầu ngày kinh doanh riêng cho cửa hàng mở qua
nửa đêm; bảng tổng hợp theo ngày; ẩn giá vốn ở màn hình Sản phẩm, Tồn kho với người không có quyền xem giá vốn; ghi nhật
ký mỗi lần xuất Excel; in báo cáo ra PDF; lưu cờ "vượt ngưỡng" lúc kết ca để thống kê ca thu ngân không đổi khi cửa hàng
đổi ngưỡng.

## 8. Quyết định đã chốt

| Câu hỏi | Quyết định |
|---|---|
| Số doanh thu chính | **Doanh thu thuần chưa VAT**, luôn kèm cột doanh số gồm VAT để khớp tiền |
| Hàng trả tính vào đâu | **Ngày duyệt**, cửa hàng lập đơn (nơi nhận hàng); giá vốn hoàn đúng giá vốn lúc bán |
| Hoá đơn tính vào ngày nào | **Ngày lịch** của giờ thanh toán; đối chiếu tiền vẫn theo kết toán ngày của giai đoạn 7 |
| Phân quyền | Hai quyền **theo cửa hàng**: xem thống kê, xem giá vốn và lợi nhuận. Cửa hàng trưởng, Kế toán có cả hai; Xem toàn chuỗi có quyền thống kê; Nhân viên bán hàng không có |
| Chỉ tiêu | **Bỏ** chỉ tiêu cứng; so với kỳ trước, cùng kỳ năm trước |
| Khách mới | Theo **lần mua đầu tiên**, không đổi CSDL |
| Màn hình | **Năm màn hình** (Doanh thu, Hàng hoá, Khuyến mãi, Khách hàng, Nhân viên) và xuất Excel |

## Nguồn tham khảo

Các trang dưới đây được đọc qua trích đoạn kết quả tìm kiếm (môi trường không mở trực tiếp được trang).

- KiotViet, Báo cáo bán hàng: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/huong-dan-bao-cao/bao-cao-ban-hang/
- KiotViet, Báo cáo cuối ngày: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/huong-dan-bao-cao/bao-cao-cuoi-ngay/
- KiotViet, Báo cáo nhân viên: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/huong-dan-bao-cao/bao-cao-nhan-vien/
- KiotViet, Giá bán sau thuế: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/retail-hoa-don-dien-tu/gia-ban-sau-thue/
- KiotViet, Phân tích: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/retail-phan-tich/phan-tich/
- Sapo, Báo cáo lãi lỗ: https://help.sapo.vn/bao-cao-lai-lo
- Sapo, Phân quyền báo cáo doanh thu và lợi nhuận: https://help.sapo.vn/phan-quyen-bao-cao-doanh-thu-va-loi-nhuan-theo-nhan-vien-va-chi-nhanh
- Sapo, Báo cáo tổng quan: https://help.sapo.vn/xem-bao-cao-tong-quan
- Haravan, Báo cáo tổng doanh thu và thuế VAT: https://help.haravan.com/docs/reports/sales/bao-cao-tong-doanh-thu-va-thue-vat/
- Haravan, Phân quyền xem giá vốn: https://support.haravan.com/support/solutions/articles/42000112594
- MISA, Không cho nhân viên thấy giá vốn: https://helpasp.misa.vn/accounting/kb/toi-khong-muon-cho-nhan-vien-nhin-thay-gia-von-ma-chi-nhin-thay-so-luong-ton-thi-lam-the-nao/
- Nhanh.vn, Báo cáo theo nhân viên: https://pos.manual.nhanh.vn/pos/bao-cao/ban-le/theo-nhan-vien
- Shopify, Finances report: https://help.shopify.com/en/manual/reports-and-analytics/shopify-reports/report-types/default-reports/finances-report
- Shopify, Profit reports: https://help.shopify.com/en/manual/reports-and-analytics/shopify-reports/report-types/default-reports/profit-reports
- Shopify, Customers reports: https://help.shopify.com/en/manual/reports-and-analytics/shopify-reports/report-types/default-reports/customers-reports
- Square, Employee permissions: https://squareup.com/help/us/en/article/5822-employee-permissions
- Square, Customer insights: https://squareup.com/help/us/en/article/5418
- Lightspeed, Reporting glossary: https://shopkeep-support.lightspeedhq.com/support/reporting/reporting-and-analytics-glossary
- Lightspeed, Sales Report và Register Closure lệch nhau: https://x-series-support.lightspeedhq.com/hc/en-us/articles/25534275388699
- Lightspeed, Goals dashboard: https://retail-support.lightspeedhq.com/hc/en-us/articles/7356176993051-Understanding-the-Goals-dashboard
- Lightspeed, User roles and permissions: https://x-series-support.lightspeedhq.com/hc/en-us/articles/25534171377819-Setting-user-roles-and-permissions
- Bookmanager Analytics: https://booksaremagic.net/i/tbm/Introducing_BookManager_Analytics.pdf
- BookNet Canada, Stock turn: https://booknetcanada.ca/blog/2024/08/20/easier-with-booknet-managing-inventory-and-understanding-stock-turn/
- ABA, Báo cáo sách bán chạy: https://www.bookweb.org/professional-bookselling/indiebound/bestsellers/reporting-instructions
- Hiệp hội Bán lẻ Úc, chỉ tiêu bán hàng: https://www.retail.org.au/news-and-insights/tips-to-develop-and-communicate-sales-and-service-targets-to-your-team
- Tài khoản 521 theo Thông tư 99: https://amis.misa.vn/257373/tai-khoan-521-theo-thong-tu-99/
- Thông tư 99 thay Thông tư 200: https://luatvietnam.vn/tin-van-ban-moi/da-co-thong-tu-99-2025-tt-btc-thay-the-thong-tu-200-2014-tt-btc-ve-che-do-ke-toan-doanh-nghiep-186-105033-article.html
- Thuế GTGT của sách từ 01/7/2025: https://thuvienphapluat.vn/hoi-dap-phap-luat/sach-chiu-thue-suat-thue-gtgt-bao-nhieu-phan-tram-tu-ngay-172025-138040593.html
- Nghị quyết 204/2025/QH15 giảm thuế GTGT: https://luatvietnam.vn/tin-van-ban-moi/da-co-nghi-quyet-204-2025-qh15-ve-giam-thue-gia-tri-gia-tang-den-het-nam-2026-186-102713-article.html
- Nghị định 356/2025 so với Nghị định 13/2023: https://luatvietnam.vn/dan-su/diem-moi-cua-nghi-dinh-356-2025-so-voi-nghi-dinh-13-2023-ve-bao-ve-du-lieu-ca-nhan-568-106269-article.html
- Dữ liệu cá nhân cơ bản theo Nghị định 356: https://vdpc.vn/du-lieu-ca-nhan-co-ban-theo-nghi-dinh-356-2025-nd-cp/
- Biểu đồ tròn (hướng dẫn trực quan hoá EU): https://data.europa.eu/apps/data-visualisation-guide/guidelines-for-pie-charts
- Cột bắt đầu từ 0: https://data.europa.eu/apps/data-visualisation-guide/starting-bars-at-zero
