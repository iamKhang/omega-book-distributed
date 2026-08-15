# Nghiệp vụ voucher (giai đoạn 10)

Tài liệu này mô tả khoảng trống hiện nay, cách các phần mềm khác quản lý mã giảm giá dùng một lần, và đề xuất cho hệ
thống. Các quyết định đã chốt nằm ở mục 8.

Yêu cầu gốc: **mỗi voucher có mã riêng; đã dùng thì không dùng lại được.**

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách đang làm

- Khuyến mãi (giai đoạn 6) có hai loại:
  - **khuyến mãi sản phẩm**, tính trên từng sản phẩm;
  - **khuyến mãi hoá đơn**, tính trên tổng tiền sau khi đã giảm giá sản phẩm.
- Mỗi hoá đơn có **tối đa một** khuyến mãi hoá đơn, lưu ở cột duy nhất `Bill.promotionID`. Server tự chọn khuyến mãi giảm
  nhiều nhất; thu ngân có thể chọn cái khác.
- Khuyến mãi **không có mã để nhập**. Ví dụ "nhập `SACHHAY` giảm 20.000đ" trong tài liệu giai đoạn 6 chỉ là ý tưởng,
  chưa làm.
- Tiền giảm của hoá đơn **không lưu riêng**. Mọi nơi đều tính lại bằng `subTotal − totalDue`: xem lại hoá đơn, đổi trả
  (`BillProration`), thống kê.
- Đơn tạm **không giữ khuyến mãi**. Khi thanh toán, đơn tạm bị xoá và một hoá đơn mới được tạo với mã mới.
- Mỗi hoá đơn chỉ có **một** hình thức thanh toán: tiền mặt hoặc ATM.

### 1.2 Hạn chế kỹ thuật

| # | Hạn chế | Hệ quả |
|---|---|---|
| 1 | Tên "voucher" đã dùng cho phiếu kế toán cũ (`AcountingVoucher`, `/api/legacy/accounting-vouchers`) | Bảng và API mới phải đặt tên khác để khỏi nhầm |
| 2 | Mã chứng từ kiểu `KM` + ngày + số thứ tự đoán trước được, tối đa 9.999 mã mỗi ngày | Không dùng cách này để sinh mã voucher |
| 3 | Ở màn hình Bán hàng, khi con trỏ không nằm ở ô tìm kiếm, `SalesKeyDispatcher` nuốt phím `S`, chữ `P` sau `S` và chữ số sau `SP` để chờ mã vạch | Gõ "SALE50" vào ô voucher sẽ thành "ALE50". Phải sửa dispatcher, và mã voucher không được bắt đầu bằng `SP` + số |
| 4 | Thêm một loại vào `PromotionKind` rất rủi ro: bộ chuyển đổi ghi mọi giá trị khác ORDER thành khuyến mãi sản phẩm, và nhiều chỗ giả định chỉ có hai loại | Voucher dùng bảng riêng, không thêm loại khuyến mãi |
| 5 | `BillProration` chỉ có một tỉ lệ chia và một cờ loại trừ | Nếu voucher cộng dồn với khuyến mãi hoá đơn thì phải lưu riêng phần giảm của voucher theo từng dòng |

## 2. Thực tế

### 2.1 Ba thứ hay bị gọi chung là "voucher"

| | Mã giảm giá dùng một lần | Phiếu quà tặng trả trước | E-voucher cá nhân |
|---|---|---|---|
| Bản chất | Một khoản giảm giá có điều kiện | Tiền khách trả trước; cửa hàng nợ khách số hàng tương ứng | Mã giảm giá chỉ một khách dùng được |
| Vào hoá đơn | Thành dòng giảm giá, nên giảm giá tính thuế | Thành một hình thức thanh toán; hàng vẫn ghi đủ giá | Như mã giảm giá |
| Dùng một phần | Không: dùng một lần là hết, phần thừa mất | Có: số dư còn lại dùng tiếp | Không |

### 2.2 Các phần mềm làm gì

**Mô hình chung là "đợt phát hành" chứa nhiều mã duy nhất, mỗi mã có trạng thái riêng.**
- **KiotViet:** tạo đợt, thêm mã (từng mã, theo danh sách hoặc từ file mẫu), rồi phát hành. Mã có 4 trạng thái: chưa
  phát hành, đã phát hành, đã sử dụng, đã huỷ. Không cho dùng voucher trên hoá đơn lập khi mất mạng.
- **Sapo:** tự sinh tối đa 1.000 mã mỗi lần, hoặc nhập Excel từ file mẫu; tiền tố tối đa 10 kí tự. Có giới hạn lượt dùng
  và xuất được danh sách mã.
- **Nhanh.vn:** mã ngẫu nhiên, duy nhất trên mọi chương trình.
- **Toast:** mỗi mã dùng **đúng một lần**, bất kể ai dùng; xuất CSV để trộn thư.
- **Lightspeed:** mã không phân biệt hoa thường, không có dấu cách, không trùng; chỉ xoá được mã chưa dùng.
- **Odoo:** tách "Coupons" (mã dùng một lần) khỏi "Gift cards".
- **Voucherify:** cho khoá tạm một mã trong một phiên, và cho huỷ lần dùng để trả lại lượt cho mã.
- **WooCommerce:** có các tuỳ chọn "Không dùng chung với mã khác" và "Không áp dụng cho hàng đang giảm giá".

### 2.3 Định dạng mã

- **Bảng 31 kí tự** `23456789ABCDEFGHJKMNPQRSTUVWXYZ`: bỏ các kí tự dễ nhầm 0, O, 1, I, L. Mã không phân biệt hoa
  thường; dấu cách và gạch nối bị bỏ khi nhập.
- **Sinh bằng `SecureRandom`, không dùng số tuần tự.** 8 kí tự ngẫu nhiên cho khoảng 8,5·10¹¹ tổ hợp. Với 10.000 mã hợp
  lệ, mỗi lần đoán bừa chỉ trúng với xác suất khoảng 1,2·10⁻⁸.
- **Thêm một kí tự kiểm tra:** tổng có trọng số theo vị trí, chia lấy dư cho 31. Cách này bắt được mọi lỗi gõ sai một kí
  tự và mọi lỗi đảo hai kí tự kề nhau, nên màn hình báo "gõ sai" ngay mà không cần hỏi server.

### 2.4 Pháp lý và thuế (cần kế toán hoặc pháp chế xác nhận)

- **Luật Thương mại, Điều 97:** phải công khai tên chương trình, thời gian, địa bàn, giá trị và điều kiện. Nên in các
  thông tin này lên phiếu.
- **NĐ 128/2024/NĐ-CP** bỏ nghĩa vụ thông báo với Sở Công Thương cho nhiều hình thức khuyến mại.
- **NĐ 239/2026/NĐ-CP** (hiệu lực 26/6/2026) bãi bỏ các điều về hạn mức trong NĐ 81/2018 và giao Bộ Công Thương quy
  định. Mức trần giảm giá 50% của **TT 39/2025/TT-BCT** còn áp dụng hay không: **chưa chắc**.
- **Thuế GTGT:** khuyến mại bằng giảm giá thì giá tính thuế là **giá đã giảm**. Vì sách chịu 0% hoặc 5% còn văn phòng
  phẩm chịu 8–10%, phần giảm của voucher phải **chia theo từng dòng rồi gộp theo thuế suất**.
- **Hoá đơn:** từ 01/7/2026, NĐ 254/2026/NĐ-CP và TT 91/2026/TT-BTC thay NĐ 123/2020 và TT 32/2025.
- **Phiếu quà tặng bán lấy tiền:** khi bán chỉ lập chứng từ thu, đến khi khách dùng mới lập hoá đơn (CV 5056/TCT-CS).
  Công văn này viện dẫn văn bản cũ.

## 3. Mô hình đề xuất

### 3.1 Phạm vi

Làm **mã giảm giá dùng một lần, phát hành theo đợt**.

**Phiếu quà tặng trả trước để sau.** Làm loại này cần:
- thanh toán nhiều hình thức trên một hoá đơn;
- đối chiếu két với hình thức thanh toán mới;
- ghi nợ phải trả;
- hoá đơn lập lúc khách dùng phiếu.

Hệ thống hiện chưa có những thứ này.

### 3.2 Đợt phát hành

**Thông tin của đợt:**
- tên, mô tả (in lên phiếu);
- mức giảm: số tiền, hoặc % kèm mức giảm tối đa;
- đơn tối thiểu;
- cửa hàng áp dụng: toàn chuỗi hoặc một số cửa hàng, dùng lại cách của `PromotionStore`;
- đối tượng: mọi khách, hoặc chỉ thành viên từ một hạng trở lên.

**Hạn dùng:** khoảng ngày cố định của cả đợt, và/hoặc "N ngày kể từ khi phát hành". Hạn của từng mã là phần giao của hai
cách này.

**Hai cờ tuỳ đợt:**
- "Dùng cùng khuyến mãi hoá đơn", mặc định **tắt**;
- "Không áp dụng cho hàng đang giảm giá", mặc định **tắt**.

**Mã gắn với ai:** vô danh (ai cầm phiếu cũng dùng được), hoặc phải gắn một thành viên khi phát hành.

**Vòng đời đợt:** giống khuyến mãi giai đoạn 6.
- Trạng thái: **Nháp → Đang chạy → Đã dừng**, cộng thêm "Hết hạn" suy ra từ ngày.
- Khi đợt đã chạy (chỉ đợt đang chạy mới phát hành được mã) thì chỉ sửa được tên, mô tả và ngày kết thúc. Nháp sửa được
  mọi thứ; tiền tố không đổi được nữa khi đợt đã có mã.
- Dừng đợt thì mọi mã chưa dùng mất hiệu lực ngay; mỗi lần dừng phải ghi lí do.

### 3.3 Mã

**Định dạng:** tiền tố của đợt (tối đa 6 kí tự trong bảng 31 kí tự) + 8 kí tự ngẫu nhiên + 1 kí tự kiểm tra. Hiển thị
dạng `TET26-K7QM-8XPA-R`. Lưu dạng đã chuẩn hoá (chữ hoa, không gạch nối), có ràng buộc unique.

**Cách tạo mã:**
- sinh tối đa 10.000 mã mỗi lần bấm;
- hoặc nhập danh sách mã của đối tác từ Excel theo file mẫu (giống luồng của giai đoạn 9): kiểm tra hết rồi mới ghi, cả
  file hoặc không gì.

**Trạng thái lưu:**

| Trạng thái | Ý nghĩa |
|---|---|
| Chưa phát hành | Đã tạo nhưng chưa có giá trị; mất phiếu ở trạng thái này thì không sao |
| Đã phát hành | Dùng được nếu còn hạn và đủ điều kiện. Ghi lúc nào, ai phát hành, cho khách nào |
| Đã dùng | Ghi hoá đơn, cửa hàng, thời điểm, thu ngân |
| Đã huỷ | Ghi người huỷ, thời điểm, lí do. Không khôi phục được |

"Hết hạn" không lưu mà suy ra từ ngày.

**Phát hành:**
- phát hành cả đợt, hoặc theo danh sách hay khoảng mã;
- phát hành cho một thành viên: chọn khách, hệ thống lấy một mã chưa phát hành.

**Phân phối:** xuất Excel để gửi nhà in, hoặc gửi SMS/Zalo bằng công cụ khác. In phiếu A4 nhiều mã, có mã vạch Code 128
và điều kiện dùng theo Điều 97.

**Huỷ:** từng mã, theo danh sách, hoặc theo khoảng mã (khi mất một xấp phiếu).

### 3.4 Dùng mã tại quầy

- Màn hình Bán hàng có ô **"Mã voucher"** ở dưới phần Chiết khấu. Thu ngân gõ hoặc quét mã rồi bấm Áp dụng; muốn bỏ thì
  bấm Bỏ. **Mỗi hoá đơn tối đa một mã.**
- **Thứ tự tính tiền:**
  1. giảm giá sản phẩm;
  2. khuyến mãi hoá đơn, nếu đợt cho dùng chung. Nếu không cho, voucher thay khuyến mãi hoá đơn;
  3. voucher, tính trên số tiền còn lại của các dòng đủ điều kiện.
- **Tiền giảm của voucher** = min(giá trị mã, hoặc % kèm mức tối đa; tiền hàng đủ điều kiện), làm tròn tới đồng.
  - Phần dư mất: không trả tiền thừa, không đổi ra tiền mặt. Câu này in trên phiếu.
- **Khi voucher không dùng chung với khuyến mãi hoá đơn:**
  - Server mặc định chọn **voucher** nếu thu ngân đã nhập mã, vì khách chủ động đưa mã.
  - Nếu khuyến mãi tự động giảm nhiều hơn thì server hiện gợi ý "Khuyến mãi X giảm nhiều hơn, bỏ mã?".
  - Mã không được dùng thì **không** bị đánh dấu đã dùng.
- **Lí do cụ thể khi mã không dùng được:**
  - Sai định dạng hoặc gõ sai: báo ngay tại client. Mã trông như mã do hệ thống sinh mà sai kí tự kiểm tra thì client
    chỉ nhắc "có thể bị gõ sai" rồi vẫn gửi server, vì mã của đối tác có thể có dạng này.
  - Không tồn tại, chưa phát hành, đã huỷ.
  - Chưa tới ngày, đã hết hạn.
  - Đã dùng ở hoá đơn nào, cửa hàng nào, lúc nào.
  - Không áp dụng ở cửa hàng này.
  - Đơn chưa đạt mức tối thiểu, còn thiếu bao nhiêu.
  - Mã dành cho khách khác. Khách lẻ thì không dùng được mã gắn tên.
- **Báo giá chỉ kiểm tra. Mã được đánh dấu đã dùng khi thanh toán, trong cùng giao dịch với việc ghi hoá đơn:**
  - câu `UPDATE … WHERE status = 'ISSUED'` phải ảnh hưởng đúng một dòng;
  - kèm chỉ mục unique trên lần dùng còn hiệu lực của mã (bảng `VoucherRedemption`), nên một mã không thể đang nằm ở
    hai hoá đơn. `Bill.voucherCodeID` không unique: mã được khôi phục sau khi khách trả cả hoá đơn thì dùng lại được ở
    hoá đơn khác, hoá đơn cũ vẫn giữ lịch sử;
  - nếu thanh toán hỏng hoặc chạy lại thì trạng thái mã cũng quay lại.

  Thu ngân thứ hai dùng cùng mã sẽ nhận lỗi "Mã vừa được dùng tại …", rồi màn hình báo giá lại như khi khuyến mãi không
  còn áp dụng.
- **Mất kết nối thì không dùng được mã.**

### 3.5 Đơn tạm

Đơn tạm hiện không giữ khuyến mãi. Đề xuất: đơn tạm **nhớ mã** đã nhập, nhưng **không giữ chỗ** mã. Khi mở lại đơn tạm,
server báo giá lại; nếu mã đã bị dùng ở nơi khác thì báo và bỏ mã.

Lí do không giữ chỗ: đơn tạm bị xoá theo nhiều đường (xoá tay, xoá toàn bộ, dọn tự động sau 24 giờ, đồng nghiệp xử lí),
và mã bị giữ mà quên nhả còn tệ hơn.

### 3.6 Đổi trả

- **Chia phần giảm theo tỉ lệ:** phần giảm của voucher được chia theo thành tiền các dòng đủ điều kiện và lưu vào từng
  dòng (`OrderDetail.voucherDiscount`). Phần lẻ dồn vào dòng lớn nhất.
- **Tiền hoàn** của dòng trả = tiền khách thực trả cho dòng đó. **Giá trị voucher không bao giờ được hoàn bằng tiền.**
- **Không thu hồi** khi phần hàng còn lại tụt dưới mức đơn tối thiểu, giống khuyến mãi hoá đơn hiện nay.
- **Khôi phục mã:** khách trả **toàn bộ** hoá đơn trong hạn đổi trả và mã vẫn còn hạn thì mã trở lại "Đã phát hành", có
  ghi sự kiện khôi phục. Trả một phần thì không khôi phục (nếu chốt như vậy ở mục 8).

### 3.7 Hoá đơn, báo cáo

**Hoá đơn và hiển thị:**
- Hoá đơn in có dòng "Voucher `TET26-K7QM-8XPA-R`: −50.000đ" nằm giữa "Chiết khấu đơn" và "Thanh toán".
- Màn hình Hoá đơn và Chứng từ hiện mã và số tiền giảm.

**Lưu trữ:** `Bill` lưu `voucherCodeID` và `voucherDiscount`. Từ đó:
- giảm giá hoá đơn = `subTotal − totalDue − voucherDiscount`;
- `BillProration` chia riêng hai khoản giảm.

**Báo cáo voucher theo đợt:**
- số mã đã tạo, đã phát hành, đã dùng, hết hạn chưa dùng, đã huỷ;
- tỉ lệ dùng;
- tổng tiền giảm;
- doanh số của các hoá đơn có mã;
- giá trị đơn trung bình khi có mã so với khi không có mã;
- tiền giảm theo thuế suất.

Lọc được theo cửa hàng dùng mã và theo kỳ.

**Khác:**
- Báo cáo doanh thu (giai đoạn 8) tách thêm cột "Giảm voucher".
- Màn hình **tra mã**: nhập mã để xem toàn bộ lịch sử của mã đó.

### 3.8 Chống dò mã và nhật ký

- **Giới hạn nhập sai:** 5 lần trong 10 phút cho mỗi thu ngân, đếm chung mọi quầy (đổi quầy không được đếm lại). Quá
  mức thì khoá ô voucher; quản lý mở khoá, hoặc khoá tự hết khi các lần sai cũ ra khỏi 10 phút. Lần nhập bị chặn khi
  đang khoá không tính thêm. Nhiều yêu cầu gửi cùng lúc cũng chỉ có tối đa 5 mã được xét.
- **Tính là nhập sai:** mã sai định dạng, không có, chưa phát hành, đã huỷ. Mã đã dùng, hết hạn, sai cửa hàng, sai khách,
  đơn chưa đủ mức tối thiểu không tính (người nhập đã cầm đúng một mã có thật).
- **Ghi mọi lần nhập sai:** người nhập, cửa hàng, thời điểm, chuỗi đã nhập.
- **Nhật ký đầy đủ:** mọi thao tác tạo, phát hành, dùng, khôi phục, huỷ, xuất file đều ghi người làm, thời điểm, cửa
  hàng, hoá đơn và lí do.
- **Ai được xem toàn bộ mã:** quyền xem và xuất toàn bộ mã cấp riêng. Rủi ro thật là nhân viên tự dùng mã vô danh chưa
  phát cho khách.

### 3.9 Dữ liệu (migration V12)

- **Bảng `VoucherBatch`** (đợt):
  - mã đợt `VC` + ngày + số thứ tự;
  - các trường ở mục 3.2;
  - trạng thái, người tạo, người dừng, lí do dừng.
- **`VoucherBatchStore`:** cửa hàng áp dụng của đợt.
- **Bảng `VoucherCode`** (mã):
  - mã đợt, mã đã chuẩn hoá (unique), trạng thái;
  - hạn từ, hạn đến;
  - khách được gán;
  - thông tin phát hành, thông tin dùng (hoá đơn, cửa hàng, thời điểm, thu ngân), thông tin huỷ.
- **`VoucherEvent`:** nhật ký, chỉ thêm.
- **`VoucherFailedAttempt`:** các lần nhập sai.
- **Cột mới:**
  - `Bill` thêm `voucherCodeID` (không unique, xem mục 3.4) và `voucherDiscount`;
  - `OrderDetail` thêm `voucherDiscount`;
  - đơn tạm thêm `Bill.draftVoucherCode` (chỉ nhớ, không giữ chỗ).
- **`VoucherRedemption`:** mỗi lần dùng mã (hoá đơn, cửa hàng, thu ngân, tiền giảm, thời điểm); khôi phục mã thì ghi
  lúc khôi phục và đơn trả. Chỉ mục unique `UX_VoucherRedemption_active` trên mã cho lần dùng chưa khôi phục.

### 3.10 API chính

| Phương thức | Đường dẫn | Việc |
|---|---|---|
| GET, POST, PUT, DELETE | `/api/voucher-batches` | Danh sách, tạo, sửa đợt, xoá nháp |
| POST | `/api/voucher-batches/warnings` | Cảnh báo giảm sâu trước khi lưu |
| POST | `/api/voucher-batches/{id}/activate`, `/stop` | Chạy, dừng đợt |
| GET | `/api/voucher-batches/{id}/events`, `/codes` | Lịch sử đợt, danh sách mã |
| POST | `/api/voucher-batches/{id}/codes/generate` | Sinh mã |
| POST | `/api/voucher-batches/{id}/codes/import` | Nhập mã từ Excel |
| POST | `/api/voucher-batches/{id}/codes/issue` | Phát hành (cả đợt, danh sách, khoảng mã, cho một khách) |
| POST | `/api/voucher-batches/{id}/codes/cancel` | Huỷ mã |
| GET | `/api/voucher-batches/{id}/codes/export` | Xuất Excel |
| GET | `/api/voucher-codes/{code}` | Tra mã |
| POST | `/api/voucher-codes/unlock` | Mở khoá ô voucher cho thu ngân |
| GET | `/api/voucher-entry-locks` | Nhân viên đang có lần nhập sai, đang bị khoá |
| GET | `/api/reports/vouchers` | Báo cáo |

Báo giá và thanh toán nhận thêm trường `voucherCode`.

## 4. Phân quyền

| Quyền | Phạm vi | Việc | Vai trò mẫu |
|---|---|---|---|
| `VOUCHER_MANAGE` | Cửa hàng (như `PROMOTION_MANAGE`) | Tạo đợt, sinh, nhập, phát hành, huỷ, dừng | Quản trị, Cửa hàng trưởng |
| `VOUCHER_EXPORT` | Cửa hàng | Xem toàn bộ mã, xuất file, in phiếu | Quản trị |
| `SALE_CREATE` (đã có) | Cửa hàng gốc | Dùng mã khi bán | Thu ngân |
| `REPORT_VIEW` (đã có) | Cửa hàng | Báo cáo voucher | Như báo cáo khác |

Đợt toàn chuỗi cần quyền ở mọi cửa hàng, giống khuyến mãi. Mở khoá ô voucher dùng `VOUCHER_MANAGE`.

## 5. Dữ liệu cũ

Hệ thống cũ không có voucher. Hoá đơn cũ có `voucherDiscount` = 0.

## 6. Ảnh hưởng tới phần đã làm

- **Server:**
  - `PricingService` và `PricingCalculator`;
  - `SalesService.doCheckout`;
  - `DraftService`;
  - `BillProration`, `ReturnService`;
  - `BillMapper`, `ReportFactLoader`, `FiguresBuilder`, `ReportService`;
  - lỗi mới trong `ApiErrorCode` và `ErrorStatus`.
- **Client:**
  - màn hình Bán hàng: ô voucher, `SalesKeyDispatcher`, xử lí lỗi thanh toán;
  - in hoá đơn PDF;
  - màn hình Hoá đơn, Chứng từ;
  - báo cáo;
  - menu "Khuyến mãi" thành menu có mục con: Chương trình khuyến mãi, Voucher.
- **Test:**
  - các test bán hàng, đơn tạm, đổi trả, báo cáo;
  - thêm test hai quầy dùng cùng một mã cùng lúc.

## 7. Để sau

- Phiếu quà tặng bán lấy tiền: có số dư, thanh toán bằng phiếu, thanh toán nhiều hình thức.
- Mã thưởng sau khi mua (mua từ X tặng mã cho lần sau). Khi hoá đơn gốc bị trả thì huỷ mã thưởng chưa dùng.
- Đổi điểm lấy voucher.
- Gửi mã qua SMS hoặc Zalo trực tiếp.
- Kiểm tra mức trần giảm giá theo quy định mới, sau khi pháp chế xác nhận.

## 8. Quyết định đã chốt

| # | Câu hỏi | Quyết định |
|---|---|---|
| 1 | Làm loại nào | **Mã giảm giá dùng một lần**, phát hành theo đợt; phiếu quà tặng bán lấy tiền để sau |
| 2 | Dùng chung với khuyến mãi hoá đơn | **Tuỳ đợt, mặc định không** |
| 3 | Đơn tạm | **Nhớ mã, không giữ chỗ**; mở lại đơn thì kiểm tra lại |
| 4 | Đổi trả | **Trả toàn bộ hoá đơn thì khôi phục mã nếu còn hạn**; trả một phần không khôi phục; không bao giờ hoàn tiền phần voucher |

Theo đề xuất, chủ chuỗi chưa hỏi lại:

| # | Câu hỏi | Áp dụng |
|---|---|---|
| 5 | Kiểu giảm | Số tiền, hoặc % kèm mức tối đa |
| 6 | Mã của ai | Tuỳ đợt, mặc định vô danh |
| 7 | Hạn dùng | Khoảng ngày của đợt và/hoặc N ngày từ khi phát hành |
| 8 | Số mã trên một hoá đơn | 1 |
| 9 | Mã lớn hơn tiền hàng | Phần dư mất, không trả tiền thừa |
| 10 | Nhập mã của đối tác bằng Excel | Có |
| 11 | Chống dò mã | 5 lần sai trong 10 phút thì khoá, quản lý mở |
| 12 | Cộng dồn vượt 50% giá bìa | Cảnh báo khi tạo đợt, không chặn tại quầy |
| 13 | Ghi trên hoá đơn | Dòng giảm giá; kế toán cần xác nhận |

## Nguồn tham khảo

- **Các phần mềm:**
  - KiotViet: https://www.kiotviet.vn/huong-dan-su-dung-kiotviet/retail-voucher/voucher/
  - KiotViet Public API: https://kiotviet.vn/huong-dan-su-dung-public-api-retail
  - Sapo:
    - https://support.sapo.vn/phat-hanh-ma-giam-gia
    - https://help.sapo.vn/quan-ly-cac-ma-giam-gia
  - Nhanh.vn: https://apidocs.nhanh.vn/v3/promotion/batchadd
  - Toast: https://support.toasttab.com/en/article/Create-Unique-Single-Use-Promo-Codes
  - Lightspeed: https://x-series-support.lightspeedhq.com/hc/articles/25534116596635-Promo-Codes
  - Odoo: https://www.odoo.com/documentation/17.0/applications/sales/sales/products_prices/loyalty_discount.html
  - WooCommerce: https://woocommerce.com/document/coupon-management/
  - Voucherify:
    - https://docs.voucherify.io/guides/locking-validation-session
    - https://docs.voucherify.io/reference/rollback-redemption
  - Shopify:
    - https://help.shopify.com/en/manual/discounts/discount-combinations
    - https://community.shopify.com/t/discount-allocation-problems-while-doing-a-partial-refund/283967
- **Chống dò mã:**
  - https://www.f5.com/solutions/gift-card-cracking
  - https://www.packetlabs.net/posts/gift-and-loyalty-card-security/
- **Pháp luật và thuế:**
  - Luật Thương mại 2005, Điều 92 và Điều 97
  - NĐ 81/2018/NĐ-CP, NĐ 128/2024/NĐ-CP, NĐ 239/2026/NĐ-CP
  - TT 39/2025/TT-BCT
  - Luật 48/2024/QH15, NĐ 181/2025/NĐ-CP, NĐ 144/2026/NĐ-CP
  - NĐ 254/2026/NĐ-CP, TT 91/2026/TT-BTC
  - CV 5056/TCT-CS/2018
