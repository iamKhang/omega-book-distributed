# Nghiệp vụ nhập sản phẩm từ Excel (giai đoạn 9)

Tài liệu này mô tả cách thêm sản phẩm hiện nay, cách các phần mềm bán lẻ khác làm chức năng nhập Excel, và đề xuất cho
hệ thống. Các quyết định đã chốt nằm ở mục 8.

Bối cảnh đã chốt trước giai đoạn này:

- CSDL đã chuyển sang **PostgreSQL 18**. Migration của giai đoạn này nối tiếp V9 (tìm kiếm không dấu) và V10 (ảnh ra
  file).
- Ảnh sản phẩm **lưu thành file trên server**, không mã hoá, không nằm trong CSDL.
- **Một sản phẩm có từ 1 tới n ảnh**: ảnh vị trí 0 là ảnh chính, tối đa 10 ảnh, mỗi ảnh tối đa 5 MB, nhận JPEG, PNG
  hoặc GIF (V10).

## 1. Hệ thống hiện tại và vấn đề

### 1.1 Cách đang làm

- **Thêm từng sản phẩm** ở màn hình Sản phẩm, với hai bước tách rời:
  1. gửi thông tin sản phẩm;
  2. gửi ảnh.
  Nếu ảnh lỗi thì sản phẩm vẫn được tạo.
- **Mã sản phẩm do server sinh** theo loại: sách là `SP1` + nguồn gốc + 2 số thể loại, văn phòng phẩm là `SP20` + 2 số
  loại. Theo sau là 4 số thứ tự, nên mỗi tiền tố có tối đa 10.000 mã.
- **Sản phẩm mới có tồn bằng 0 và giá vốn bằng 0** ở mọi cửa hàng. Tồn chỉ đổi qua chứng từ (phiếu nhập, chuyển kho,
  kiểm kê); giá vốn chỉ hình thành từ phiếu nhập.
- **Excel mới chỉ có chiều xuất.** Không có chỗ nào đọc file Excel, kể cả trong hệ thống cũ và trong lịch sử git.
- **Không có khoá tự nhiên** để nhận ra một cuốn sách đã có: bảng `Product` không có ISBN, không có mã vạch riêng, cũng
  không kiểm tra trùng tên. Mã vạch đang in ra chính là mã sản phẩm.

### 1.2 Hạn chế kỹ thuật

| # | Hạn chế | Hệ quả cho chức năng nhập |
|---|---|---|
| 1 | Chỉ client có thư viện Apache POI | Muốn kiểm tra ở server thì server phải thêm POI |
| 2 | Chưa có API nhận file (multipart); Spring mặc định giới hạn 1 MB một file, 10 MB một yêu cầu | File Excel có ảnh dễ vượt các mức này |
| 3 | Client chờ tối đa 20 giây mỗi yêu cầu, và chưa có mẫu thanh tiến độ | File 1.000 dòng có ảnh có thể quá giờ. Đã làm: tải file lên và ghi chờ tối đa 5 phút, có thanh tiến độ |
| 4 | Lỗi trả về chỉ mô tả **một** trường (`errors` là map tên trường → thông báo) | Không báo được lỗi theo từng dòng của file |
| 5 | `ProductService.create` tự mở giao dịch riêng, có thử lại | Phải thiết kế rõ: nhập từng dòng, hay cả file hoặc không gì |
| 6 | Thể loại sách, nguồn gốc, loại văn phòng phẩm là enum lưu theo số thứ tự | File phải dùng đúng tên hiển thị, nên cần danh sách chọn trong mẫu |

### 1.3 Chỗ chưa giống thực tế

- Mở cửa hàng mới hoặc nhận danh mục từ nhà phát hành thì phải gõ tay hàng trăm đầu sách.
- Không lưu ISBN, nên không quét được mã vạch in sẵn trên bìa, không so được với danh mục nhà cung cấp, và không phát
  hiện được một đầu sách bị nhập hai lần.

## 2. Thực tế

### 2.1 File mẫu

- **Các phần mềm bán lẻ ở Việt Nam đều làm theo cách "tải file mẫu, điền, tải lên".** KiotViet, Sapo, Nhanh.vn, MISA,
  Haravan đều có file mẫu riêng. Các hệ thống quốc tế như Shopify, Lightspeed, Square dùng CSV với tiêu đề cố định.
- **Mẫu thường gồm:**
  - một sheet hướng dẫn;
  - một sheet dữ liệu, có dấu `*` ở cột bắt buộc;
  - danh sách chọn cho các cột có giá trị cố định;
  - dòng ví dụ.
- **Lỗi hay gặp:**
  - ISBN hay mã vạch biến thành số dạng `9.78604E+12`; khi lưu CSV thì mất chữ số vĩnh viễn.
  - Mất số 0 ở đầu mã.
  - CSV tiếng Việt lỗi font.
  - Unicode dựng sẵn lẫn Unicode tổ hợp.
  - Khoảng trắng thừa.
  - Dùng mẫu cũ đã đổi cột.

  Cách chặn là định dạng sẵn cột mã thành Text, chỉ nhận .xlsx, chuẩn hoá NFC và ghi phiên bản mẫu vào file.

### 2.2 Ảnh

| Cách | Ai dùng | Đánh giá |
|---|---|---|
| Cột đường dẫn ảnh (URL) | KiotViet, Haravan, Shopify, Lightspeed, WooCommerce | Ảnh phải có sẵn trên mạng. Cửa hàng không có chỗ lưu ảnh; lấy ảnh của sàn thì vướng bản quyền |
| Dán ảnh trong Excel | Không thấy phần mềm Việt Nam nào công bố | Đúng yêu cầu "một form có hình". Nhược điểm: file nặng, ảnh có thể lệch dòng |
| ZIP ảnh, tên file là mã | Nhanh.vn, ứng dụng bên thứ ba của Square | Bền với file lớn, nhưng cần hai bước và dễ gõ sai tên |
| Tải ảnh lên sau, ghép theo tên file | MISA ("Chọn hình ảnh hàng loạt"), Square | Hợp để bổ sung hoặc thay ảnh hàng loạt về sau |

**Đọc ảnh dán trong Excel bằng POI 5.2.5 (đã chạy thử):**
- POI đọc được **ảnh nổi** cùng toạ độ ô của ảnh.
- Ảnh bị kéo lệch vẫn được ghi theo dòng chứa **góc trên bên trái**. Phải ghép ảnh với dòng theo **tâm ảnh**, nếu không
  sẽ gán ảnh sang dòng trên.
- **Ảnh "đặt trong ô"** (Place in Cell của Excel 365, `DISPIMG` của WPS) được lưu theo cách khác, POI không có API
  đọc. Excel và WPS đều có lệnh đổi về ảnh nổi.

### 2.3 Hành vi khi nhập

- **Xem trước rồi mới ghi:** Shopify, Oracle Commerce, Bloomreach đều có bước này.
- **Khi file có dòng lỗi:**
  - Optimizely bỏ qua dòng lỗi;
  - BigCommerce trả báo cáo lỗi theo dòng;
  - Adobe Commerce dừng ngay ở dòng lỗi.
- **Thêm mới hay cập nhật:** KiotViet, Sapo, Lightspeed, Shopify đều cho cập nhật theo mã. Riêng Shopify ghi đè ô trống
  thành giá trị trống, và người dùng hay vấp chỗ này.
- **Tồn kho:** hệ thống có nhiều kho thường **tách tồn kho khỏi file danh mục**:
  - Shopify dùng file tồn riêng cho từng địa điểm;
  - Odoo dùng phiếu điều chỉnh tồn;
  - Square tách cột "tồn mới".
- **Giới hạn số dòng:** Lightspeed eCom 1.000 sản phẩm mới mỗi lần, Tiki 1.000 SKU mỗi file, Square 30.000 dòng mỗi
  file.

### 2.4 Sách

- **ISBN-13** bắt đầu bằng 978 hoặc 979 và có số kiểm tra mod 10. **ISBN-10** có số kiểm tra mod 11, có thể là `X`; đổi
  sang ISBN-13 bằng cách thêm 978 và tính lại số kiểm tra.
- **Mã vạch trên sách Việt Nam không nhất thiết là ISBN.** Nhiều sách mang GTIN-13 đầu 893 do GS1 Việt Nam cấp (TCVN
  6756:2009). Vì vậy cần **cả cột ISBN lẫn cột mã vạch**.
- **Thuế GTGT của sách** (Luật 48/2024/QH15):
  - sách giáo khoa, giáo trình, sách chính trị, sách pháp luật, sách khoa học kỹ thuật… **không chịu thuế**;
  - sách còn lại chịu 5%.

  "Không chịu thuế" khác "0%" trên hoá đơn.

## 3. Mô hình đề xuất

### 3.1 Luồng ba bước

1. **Tải mẫu.** Server sinh file .xlsx bằng POI, nên danh sách chọn luôn khớp với enum và danh sách thương hiệu hiện có.
2. **Tải file lên để kiểm tra.** Server đọc file, chuẩn hoá, kiểm tra từng dòng theo **đúng các quy tắc của form nhập
   tay**, rồi lưu kết quả vào bảng tạm. Ảnh đã kiểm tra được lưu vào thư mục tạm.

   Client hiện lưới xem trước:
   - dòng lỗi tô đỏ, có lí do ở từng ô;
   - ảnh thu nhỏ;
   - cột "Kết quả" ghi Thêm mới, Bỏ qua hoặc Lỗi.
3. **Ghi.** Người dùng bấm "Nhập N dòng hợp lệ". Server ghi và trả **file lỗi .xlsx**: file này chỉ chứa các dòng hỏng,
   giữ nguyên ảnh, có thêm cột "Lỗi", để sửa rồi nhập lại.

   Lần tải lên hết hạn sau 24 giờ nếu chưa ghi.

Lí do chọn đọc file ở server thay vì ở client: dùng chung một bộ kiểm tra với form nhập tay, và dùng cùng chỗ lưu ảnh
của V10.

### 3.2 File mẫu

| Sheet | Nội dung |
|---|---|
| `HuongDan` | Cách điền, ý nghĩa từng cột, cách dán ảnh, cách đổi ảnh "đặt trong ô" về ảnh nổi, giới hạn |
| `Sach` | Dòng tiêu đề, cột bắt buộc có `*` và ghi chú; cột ISBN, Mã vạch định dạng Text; dòng cao khoảng 80pt để dán ảnh |
| `VanPhongPham` | Như trên, theo trường của văn phòng phẩm (nếu chốt làm cả VPP, mục 8) |
| `ViDu` | Hai dòng mẫu có ảnh |
| `DanhMuc` (ẩn) | Các danh sách chọn: thể loại, nguồn gốc, loại bìa, loại VPP, thương hiệu ("TH0001 - Hải Tiến"), VAT; kèm phiên bản mẫu |

**Cột của sheet `Sach`:**

| Cột | Bắt buộc | Quy tắc |
|---|---|---|
| ISBN | Một trong hai | ISBN-10 hoặc ISBN-13 đúng số kiểm tra; ISBN-10 tự đổi sang 13; không trùng |
| Mã vạch | Một trong hai | 8, 12, 13 hoặc 14 chữ số (EAN-8, UPC-A, EAN-13, GTIN-14) đúng số kiểm tra; không trùng |
| Tên sách * | Có | Không rỗng, tối đa 500 kí tự |
| Tác giả * | Có | |
| Nhà xuất bản * | Có | |
| Năm xuất bản * | Có | Từ 1900 tới năm hiện tại |
| Số trang * | Có | Số nguyên ≥ 1 |
| Loại bìa | Không | Bìa mềm (mặc định) hoặc Bìa cứng |
| Ngôn ngữ * | Có | Chữ tự do, có gợi ý trong danh sách chọn |
| Dịch giả, Tóm tắt | Không | Để trống thì lưu rỗng |
| Nguồn gốc * | Có | Trong nước hoặc Ngoài nước |
| Thể loại * | Có | Một trong 8 thể loại hiện có |
| Giá bìa * | Có | Số nguyên đồng, lớn hơn 0 |
| VAT (%) * | Có | 0, 5, 8 hoặc 10 |
| Ảnh | Không | Dán một hoặc nhiều ảnh nổi vào ô; ảnh bên trái nhất là ảnh chính; tối đa 10 ảnh |

**Cột của sheet `VanPhongPham`:**
- Mã vạch, Tên *, Loại *, Thương hiệu * (chọn trong danh sách), Màu *, Chất liệu *, Xuất xứ *,
  Trọng lượng (g) *, Giá bán *, VAT *, Ảnh.

**Không có cột tồn kho, giá vốn hay nhà cung cấp** (xem mục 3.6).

### 3.3 Đọc file

- **Định dạng:** chỉ nhận .xlsx.
- **Tìm cột:** theo **tiêu đề**, không theo vị trí. Thiếu cột bắt buộc, hoặc phiên bản mẫu cũ hơn mức hỗ trợ, thì báo
  lỗi cả file.
- **Đọc ô:**
  - Ô số ở cột mã (ISBN, mã vạch) đọc bằng `BigDecimal` để không mất chữ số.
  - Ô công thức lấy giá trị đã tính sẵn.
  - Ô gộp trong vùng dữ liệu là lỗi.
  - Chuỗi được trim, đổi khoảng trắng không ngắt (NBSP) thành dấu cách, và chuẩn hoá NFC.
- **Giá:** nhận ô số. Với ô chữ như "120.000" hay "120.000đ", bỏ dấu chấm, dấu phẩy và chữ "đ" rồi phải còn lại một số
  nguyên. Nếu không thì báo lỗi.
- **Ghép ảnh với dòng:**
  - Ảnh thuộc dòng chứa **tâm ảnh** và phải nằm trong cột Ảnh. Có duyệt cả các nhóm hình.
  - Nhiều ảnh trên một dòng được xếp theo vị trí từ trái sang phải; ảnh đầu là ảnh chính.
  - Ảnh nằm ngoài cột Ảnh thì báo lỗi.
- **Ảnh "đặt trong ô":**
  - Ô báo `#VALUE!` (Place in Cell) hoặc chứa công thức `DISPIMG` (WPS) bị báo lỗi, kèm hướng dẫn đổi về ảnh nổi.
  - Bản đầu không đọc loại ảnh này.
- **Ảnh:**
  - Chỉ nhận JPEG, PNG, GIF, mỗi ảnh tối đa 5 MB và 40 triệu điểm ảnh, giống V10.
  - Ảnh có cạnh dài trên 1.600px được thu nhỏ về 1.600px, lưu JPEG chất lượng 85%.
  - Ảnh nhỏ hơn mức đó thì giữ nguyên.
- **Giới hạn:**
  - tối đa 1.000 dòng mỗi file;
  - file tối đa 50 MB;
  - giữ cơ chế chống zip bomb của POI, chỉ nâng ngưỡng vừa đủ.

### 3.4 Nhận ra sản phẩm đã có [đã chốt: chỉ thêm mới]

Chức năng nhập **chỉ thêm mới**. Muốn sửa sản phẩm có sẵn thì sửa tay ở màn hình Sản phẩm.

**So khớp** theo ISBN, rồi theo mã vạch.

**Lỗi, bỏ qua và cảnh báo:**
- Hai dòng trong cùng file trùng ISBN hoặc mã vạch là **lỗi**.
- Dòng có ISBN hoặc mã vạch trùng một sản phẩm có sẵn thì **bỏ qua**, ghi "Đã có SPxxxx".
- Trùng tên, tác giả và nhà xuất bản (với văn phòng phẩm là tên và thương hiệu) với một sản phẩm có sẵn chỉ là **cảnh
  báo**; dòng vẫn được nhập. Phép so dùng `omega_fold` của V9, tức không phân biệt hoa thường và dấu.

### 3.5 Ghi

- **Mỗi dòng hợp lệ là một giao dịch riêng**, gồm sản phẩm, dòng tồn bằng 0 ở mọi cửa hàng và ảnh.
- **Mã sản phẩm** vẫn do server sinh theo tiền tố như hiện nay.
- **Ảnh** đi từ thư mục tạm sang `{gốc}/products/{mã}/` theo đúng cơ chế của V10: ghi file trước, giao dịch hỏng thì xoá
  file.
- **Ghi lỗi giữa chừng:** một dòng bị lỗi lúc ghi (ví dụ ISBN vừa bị người khác dùng) thì chuyển sang danh sách lỗi.
  Các dòng khác không bị ảnh hưởng.
- **Kết quả** gồm số dòng thêm, bỏ qua, lỗi, và đường dẫn tải file lỗi.
- **Tốc độ:** 1.000 dòng chạy đồng bộ, khoảng vài chục giây. Client dùng yêu cầu riêng với thời gian chờ dài hơn
  (5 phút) và hiện thanh tiến độ không xác định. Chưa cần chạy nền.

### 3.6 Tồn kho và giá vốn

**Đề xuất:** không đưa tồn kho và giá vốn vào file danh mục. Lí do:
- Quy tắc từ giai đoạn 4 là tồn chỉ đổi qua chứng từ.
- Đây cũng là xu hướng chung của hệ thống nhiều kho.

Muốn có hàng thì lập phiếu nhập từ đơn đặt hàng như hiện nay. Nếu cần tồn đầu kỳ cho cửa hàng mới, làm sau một chức năng
riêng: nhập file thành **phiếu tồn đầu kỳ nháp** của từng cửa hàng, có giá vốn, chờ cửa hàng trưởng duyệt (mục 7).

### 3.7 Dữ liệu (migration V11)

**Thay đổi bảng `Product`:**
- Thêm `isbn varchar(13)`, unique khi khác null.
- Thêm `barcode varchar(14)`, unique khi khác null.
- Tên sản phẩm giới hạn 500 kí tự cho dòng mới.

**Bảng mới:**
- `ProductImport`: mã lần nhập, người nhập, tên file, SHA-256, thời điểm tải lên và ghi, trạng thái (Đã kiểm tra, Đã ghi,
  Hết hạn, Đã huỷ), số dòng từng loại.
- `ProductImportRow`: số dòng trong file, dữ liệu đã chuẩn hoá (jsonb), kết quả, lỗi (jsonb, theo cột), mã sản phẩm sau
  khi ghi, danh sách ảnh tạm.

**Lưu trữ:**
- Ảnh tạm nằm ở `{gốc}/imports/{mã lần nhập}/`.
- Server có một tác vụ theo giờ để dọn các lần tải lên quá 24 giờ chưa ghi.
- Lần nhập đã ghi được giữ lại để tra cứu: ai đã thêm sản phẩm nào, từ file nào.

**Khác:**
- Màn hình Sản phẩm và tìm kiếm có thêm ô ISBN và mã vạch.
- Quét mã vạch ở quầy tìm được theo mã sản phẩm, ISBN hoặc mã vạch.

### 3.8 API

| Phương thức | Đường dẫn | Việc |
|---|---|---|
| GET | `/api/product-imports/template` | Tải file mẫu |
| POST | `/api/product-imports` (multipart) | Tải file lên, nhận kết quả kiểm tra |
| GET | `/api/product-imports/{id}` | Xem lại kết quả kiểm tra |
| GET | `/api/product-imports/{id}/rows/{sheet}/{row}/images/{n}?size=` | Ảnh thu nhỏ cho lưới xem trước |
| POST | `/api/product-imports/{id}/commit` | Ghi các dòng hợp lệ |
| GET | `/api/product-imports/{id}/errors.xlsx` | Tải file lỗi |
| DELETE | `/api/product-imports/{id}` | Huỷ lần tải lên |

### 3.9 Màn hình

- **Màn hình Sản phẩm** có thêm nút "Tải mẫu" và "Nhập từ Excel" cạnh nút "Xuất". Hai nút chỉ hiện khi người dùng có
  quyền nhập.
- **Hộp thoại nhập:**
  - chọn file;
  - lưới xem trước: lọc Tất cả, Lỗi, Cảnh báo; xem ảnh;
  - nút "Nhập N dòng hợp lệ" và "Lưu file lỗi".

## 4. Phân quyền

- **Quyền mới `PRODUCT_IMPORT`** (danh mục, toàn chuỗi): "Nhập sản phẩm từ Excel".
  - Vai trò mẫu: Quản trị và Cửa hàng trưởng.
  - Nhân viên bán hàng vẫn thêm tay được bằng `PRODUCT_EDIT`, nhưng không được nhập hàng loạt.

## 5. Dữ liệu cũ

- Sản phẩm cũ không có ISBN và mã vạch; bổ sung dần bằng tay ở màn hình Sản phẩm.
- Ảnh cũ đã được V10 chuyển ra file với vị trí 0.

## 6. Ảnh hưởng tới phần đã làm

- **Server:**
  - thêm POI;
  - cấu hình multipart 50 MB;
  - `ProductDto` và `ProductRequest` thêm `isbn`, `barcode`;
  - tìm sản phẩm theo ISBN và mã vạch;
  - `ApiError` mở rộng để báo lỗi theo dòng.
- **Client:**
  - màn hình Sản phẩm;
  - ô tìm ở màn hình Bán hàng nhận ISBN và mã vạch;
  - `ApiClient` thêm gửi multipart và thời gian chờ riêng.
- **Công cụ chuyển dữ liệu** từ SQL Server sang PostgreSQL không đổi: V11 chạy sau khi chuyển.

## 7. Để sau

- Chế độ cập nhật sản phẩm có sẵn từ Excel (ô trống giữ giá trị cũ, cả file hoặc không gì, ghi nhật ký đổi giá).
- Đọc ảnh "đặt trong ô" của Excel 365 và WPS.
- "Cập nhật ảnh hàng loạt" từ ZIP hoặc nhiều file, tên file là ISBN hay mã sản phẩm (`9786041234567.jpg`,
  `9786041234567_2.jpg`).
- Phiếu tồn đầu kỳ từ Excel cho cửa hàng mới.
- Loại thuế "Không chịu thuế" tách khỏi 0% (ảnh hưởng hoá đơn và báo cáo VAT).
- Thêm trường: công ty phát hành, khổ sách, trọng lượng sách, bộ sách hoặc tập, mã Thema.
- Thể loại dạng bảng thay cho enum 8 giá trị.

## 8. Quyết định đã chốt

| # | Câu hỏi | Quyết định |
|---|---|---|
| 1 | Chế độ nhập | **Chỉ thêm mới**; dòng trùng ISBN hoặc mã vạch với sản phẩm có sẵn thì bỏ qua |
| 2 | File có dòng lỗi | **Xem trước, nhập các dòng hợp lệ, trả file lỗi** có ảnh và cột "Lỗi" |
| 3 | Phạm vi | **Sách và văn phòng phẩm**, hai sheet trong một file mẫu |
| 4 | Tồn kho ban đầu | **Không có trong file**; tồn chỉ đổi qua chứng từ |
| 5 | Ảnh | Một sản phẩm 1..n ảnh (tối đa 10), lưu file trên server (V10) |

Theo đề xuất, chủ chuỗi chưa hỏi lại:
- Ảnh dán nổi trong Excel. ZIP ảnh để sau; không làm cột URL.
- Ảnh "đặt trong ô" thì báo lỗi kèm hướng dẫn.
- Thêm ISBN và mã vạch vào CSDL; sách phải có một trong hai.
- Giới hạn 1.000 dòng, 50 MB; quyền mới `PRODUCT_IMPORT`.

## Nguồn tham khảo

- **Các phần mềm bán lẻ:**
  - KiotViet, Sapo, Nhanh.vn, Haravan: trang hướng dẫn nhập hàng hoá bằng Excel. Đọc qua đoạn trích kết quả tìm kiếm.
  - MISA "Chọn hình ảnh hàng loạt": https://helpact.misa.vn/?p=1093
  - Square, tải ảnh hàng loạt: https://squareup.com/help/article/8267-upload-images-to-your-item-library
  - Shopify, file tồn kho: https://help.shopify.com/en/manual/inventory-and-locations/setup/inventory-csv
  - Odoo, tồn đầu kỳ: https://www.odoo.com/documentation/13.0/applications/inventory_and_mrp/inventory/overview/process/initial_stock.html
  - Lightspeed eCom, giới hạn: https://ecom-support.lightspeedhq.com/hc/en-us/articles/220320508
  - BigCommerce: https://support.bigcommerce.com/articles/en_US/Knowledge/Troubleshooting-Product-Import
  - Adobe Commerce: https://experienceleague.adobe.com/en/docs/commerce-admin/systems/data-transfer/data-transfer
- **Ảnh trong Excel:**
  - Apache POI `XSSFPicture`: https://poi.apache.org/apidocs/org/apache/poi/xssf/usermodel/XSSFPicture.html
  - Place in Cell: https://support.microsoft.com/excel/insert-picture-in-cell-in-excel
  - WPS `DISPIMG`: https://www.wps.com/office-quick-solution/document-file-issues/fix-excel-name-error-caused-by-dispimg-function/
- **Số lớn trong Excel:** https://support.microsoft.com/en-us/office/keep-leading-zeros-and-large-numbers-1bf7b935-36e1-4985-842f-5dfa51f85fe7
- **ISBN:**
  - https://en.wikipedia.org/wiki/ISBN
  - Thông tư 05/2016/TT-BTTTT
  - TCVN 6756:2009
- **Thuế GTGT sách:** Luật 48/2024/QH15, khoản 15 Điều 5.
