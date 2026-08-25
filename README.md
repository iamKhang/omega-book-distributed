# Omega Book

Phần mềm quản lý nhà sách: client Swing cho nhân viên cửa hàng, server Spring Boot (REST), CSDL PostgreSQL 18 (trước đây SQL Server, xem [Chuyển sang PostgreSQL](#chuyển-sang-postgresql)).

Hệ thống được chuyển dần từ kiến trúc **Java RMI** cũ sang **REST**, mỗi giai đoạn chuyển một nhóm chức năng. Từ giai đoạn 8, client không còn gọi RMI.
- **Giai đoạn 1:** phần nền (cấu trúc module, CSDL, đăng nhập, phân quyền, xử lí lỗi) và toàn bộ chức năng **Bán hàng**.
- **Giai đoạn 2:** **Danh mục**: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu.
- **Giai đoạn 3:** **Đơn bán, Đổi trả, Hoàn tiền**, thêm vai trò **Kế toán**.
- **Giai đoạn 4:** **Nhập hàng và Kho**, làm lại theo nghiệp vụ thực tế ([docs/nghiep-vu-nhap-hang-va-kho.md](docs/nghiep-vu-nhap-hang-va-kho.md)):
  - tồn kho theo từng cửa hàng, có thẻ kho;
  - đơn đặt hàng, phiếu nhập kho, trả hàng nhà cung cấp;
  - chuyển kho, kiểm kê, xuất huỷ;
  - công nợ nhà cung cấp.
- **Giai đoạn 5:** **Phân quyền và Nhân viên** ([docs/phan-quyen.md](docs/phan-quyen.md)):
  - mỗi nhân viên có nhiều vai trò, mỗi vai trò gán tại một cửa hàng hoặc toàn chuỗi;
  - cộng/trừ quyền lẻ cho từng người; vai trò tự tạo trên giao diện;
  - màn hình Quản lí nhân viên chuyển sang REST, thêm màn hình Vai trò và quyền, nhật ký phân quyền.
- **Giai đoạn 6:** **Khuyến mãi**, làm lại theo thực tế ([docs/nghiep-vu-khuyen-mai.md](docs/nghiep-vu-khuyen-mai.md)):
  - chương trình có tên, vòng đời Nháp → Sắp diễn ra / Đang diễn ra → Đã kết thúc / Đã dừng, lịch sử thao tác;
  - giảm %, giảm tiền, đồng giá; áp dụng toàn chuỗi hoặc một số cửa hàng; đơn tối thiểu, giảm tối đa, khách lẻ;
  - hàng khuyến mãi không đổi trả (tuỳ chương trình), hàng lỗi đổi 1-1; mỗi dòng hoá đơn ghi chương trình đã hưởng.
- **Giai đoạn 7:** **Ca thu ngân, quỹ tiền mặt, phiên đăng nhập**, làm lại theo thực tế ([docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md)):
  - quầy thu ngân; mở ca, nộp tiền giữa ca, kết ca **đếm mù** có người đồng kiểm xác nhận bằng mật khẩu;
  - mọi hoá đơn thanh toán trong ca đang mở của quầy; kết toán ngày của cửa hàng, đối soát máy POS ngân hàng;
  - phiên đăng nhập ghi cửa hàng, máy, cách kết thúc; quản lý đăng xuất từ xa.
- **Giai đoạn 8:** **Thống kê**, làm lại theo thực tế ([docs/nghiep-vu-thong-ke.md](docs/nghiep-vu-thong-ke.md)):
  - doanh thu thuần chưa VAT, đủ chuỗi từ tiền hàng tới lợi nhuận gộp (giá vốn lúc bán), VAT theo thuế suất;
  - theo cửa hàng, so sánh kỳ trước, cùng kỳ năm trước; bấm vào con số để xem các chứng từ tạo nên nó;
  - năm màn hình Doanh thu, Hàng hoá (cả hàng chậm bán), Khuyến mãi, Khách hàng, Nhân viên; xuất Excel;
  - quyền xem thống kê, xem lợi nhuận theo cửa hàng; gỡ kết nối RMI khỏi client.

## Kiến trúc

```
 omega-book-client    ─┐
   (Swing, bản cũ)     ├─ REST/JSON + JWT ──► omega-book-server ──► PostgreSQL 18 (omegabook)
 omega-book-client-fx ─┘                        (Spring Boot, Flyway)
   (JavaFX, bản mới)
        └── cả hai dùng omega-book-client-core
```

| Module | Vai trò |
|---|---|
| `omega-book-common` | Hợp đồng API dùng chung cho client và server: DTO (record), enum, mã lỗi, đường dẫn API. Không phụ thuộc framework. |
| `omega-book-server` | REST server Spring Boot 4: Spring Data JPA, Spring Security + JWT, Flyway. Mọi quy tắc nghiệp vụ và phân quyền nằm ở đây. |
| `omega-book-client-core` | Phần client không dính giao diện, dùng chung cho Swing và JavaFX: gọi REST (`api`), cấu hình, phiên đăng nhập, bảng quyền của menu (`menu.Feature`), định dạng số tiền/ngày (`format.Formats`), Excel, PDF (kèm font tiếng Việt), phần tính của thống kê. Không phụ thuộc Swing hay JavaFX. |
| `omega-book-client` | Ứng dụng Swing cho nhân viên cửa hàng (bản cũ, vẫn dùng đầy đủ cho tới khi chuyển xong, giai đoạn FX8). Mọi màn hình gọi REST. |
| `omega-book-client-fx` | Ứng dụng JavaFX, giao diện mới (đang chuyển dần, xem [kế hoạch](docs/ke-hoach-chuyen-javafx.md)). Chạy song song với bản Swing, cùng server và cấu hình. |

## Yêu cầu

- JDK 21, Maven 3.9+
- PostgreSQL 18, có hai tiện ích `unaccent` và `pg_trgm` (nằm trong gói cài đặt chuẩn và image Docker `postgres:18`; một số bản Linux để trong gói `postgresql-contrib`)
- Docker: chỉ cần khi chạy test tích hợp của server (Testcontainers, image `postgres:18`; test của lệnh chuyển dữ liệu cần thêm `mcr.microsoft.com/mssql/server:2022-latest`) hoặc muốn chạy PostgreSQL bằng Docker. Không có Docker thì các test tích hợp được bỏ qua.

## Chạy server

### 1. Cơ sở dữ liệu

Schema do **Flyway** quản lý (`omega-book-server/src/main/resources/db/migration`). Hibernate không tự sửa bảng.

**Tạo CSDL.** Nên dùng mã hoá UTF8 và collation ICU tiếng Việt (sắp xếp tên theo bảng chữ cái tiếng Việt), với một tài khoản riêng làm chủ CSDL (không cần superuser). Chạy bằng `psql` với tài khoản quản trị (`postgres`):

```sql
CREATE ROLE omega LOGIN PASSWORD '<mật khẩu>';
CREATE DATABASE omegabook OWNER omega ENCODING 'UTF8'
    LOCALE_PROVIDER icu ICU_LOCALE 'vi-VN' TEMPLATE template0;
```

Chạy PostgreSQL bằng Docker (máy dev) thì image tạo sẵn tài khoản và CSDL (tài khoản này là superuser của container, chỉ nên dùng trên máy dev):

```bash
docker run -d --name omega-postgres -p 5432:5432 \
  -e POSTGRES_USER=omega -e POSTGRES_PASSWORD='<mật khẩu>' -e POSTGRES_DB=omegabook \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale-provider=icu --icu-locale=vi-VN" \
  -v omega-postgres-data:/var/lib/postgresql postgres:18
```

**Tạo bảng.** Chạy server một lần với CSDL trống: Flyway chạy lần lượt `V1` tới bản mới nhất. `V1`, `V9` tạo hai tiện ích `unaccent`, `pg_trgm` trong schema `public`; cả hai thuộc loại "trusted" nên chủ CSDL tự tạo được. Nếu tiện ích đã được tạo sẵn ở schema khác, migration dừng và chỉ cách sửa (chủ CSDL `DROP EXTENSION ...;` rồi chạy lại). CSDL PostgreSQL luôn được tạo từ trống (bằng Flyway hoặc bằng công cụ chuyển dữ liệu), không dùng baseline.

**Dữ liệu cũ, dữ liệu mẫu.** Đang dùng SQL Server (hệ thống cũ hoặc server giai đoạn 1–8): chép dữ liệu sang CSDL PostgreSQL trống bằng lệnh `db-transfer`. Máy dev: nạp dữ liệu mẫu `omega-book-client/resources/script/data.sql` (nay là cú pháp PostgreSQL; bản T-SQL cũ còn trong lịch sử git) bằng lệnh `db-load-sample`. Cả hai lệnh: mục [Chuyển dữ liệu: db-transfer, db-load-sample](#chuyển-dữ-liệu-db-transfer-db-load-sample).

Mọi thay đổi schema về sau phải là một file migration mới, số phiên bản kế tiếp (`V<n>__mo_ta.sql`, hoặc Java migration như `V10`). Không sửa file đã chạy.

| Migration | Nội dung |
|---|---|
| `V1__baseline.sql` | Schema của hệ thống cũ (cùng bảng, cột, khoá như trên SQL Server, kiểu PostgreSQL tương đương); tiện ích `unaccent` và hàm `omega_fold` (bỏ dấu tiếng Việt, chữ thường) dùng cho tìm kiếm |
| `V2__catalog.sql` | Thêm chỉ mục `Customer.phoneNumber`. (Trên SQL Server, V2 còn đổi `Product.color` từ `varchar` sang `nvarchar` để giữ tiếng Việt; trên PostgreSQL `varchar` đã lưu được tiếng Việt nên không cần.) |
| `V3__returns.sql` | Bỏ unique index trên `ReturnOrder.orderID` (một hóa đơn đổi trả nhiều lần); thêm cột giá trị hàng trả/hàng đổi, tiền khách trả thêm, tài khoản ngân hàng, trạng thái hoàn tiền, người xác nhận, điểm thay đổi; thêm `ReturnOrderDetail.restockQuantity` và bảng `ReturnOrderExchangeItem` (hàng đổi) |
| `V4__purchasing_inventory.sql` | Nhà cung cấp thêm liên hệ, mã số thuế, chiết khấu mặc định, số ngày nợ; bảng tồn theo cửa hàng `StockLevel` và thẻ kho `StockMovement`; đơn đặt hàng thêm trạng thái Nháp/Đang nhận/Đã đóng, cửa hàng nhận, số đã nhận; bảng phiếu nhập kho, trả hàng NCC, chuyển kho, kiểm kê, xuất huỷ, sổ công nợ NCC |
| `V5__access_control.sql` | Bảng vai trò `Role`, quyền của vai trò, phân công (nhân viên, vai trò, cửa hàng hoặc toàn chuỗi), quyền lẻ, nhật ký phân quyền; tạo sẵn vai trò mẫu và phân công nhân viên hiện có theo chức danh cũ |
| `V6__promotions.sql` | Chương trình khuyến mãi thêm tên, mô tả, trạng thái (nháp/đã kích hoạt/đã dừng), cách giảm (%, tiền, đồng giá), giảm tối đa, đơn tối thiểu, đối tượng khách, cộng dồn, cho đổi trả, người và lí do dừng; bảng cửa hàng áp dụng `PromotionStore`, lịch sử `PromotionLog`; `OrderDetail` ghi khuyến mãi sản phẩm của dòng và dòng đó có được đổi trả không |
| `V7__cash_sessions.sql` | Cài đặt quỹ theo cửa hàng (tiền lẻ đầu ca, ngưỡng chênh lệch); bảng quầy `Register`, ca thu ngân `CashSession` và số đếm theo mệnh giá, nộp tiền giữa ca `CashDrop`, kết toán ngày `DayClose`; `Bill`, `ReturnOrder` ghi cửa hàng và ca; `Shift` (phiên đăng nhập) ghi cửa hàng, địa chỉ máy, cách kết thúc; quyền `CASH_REPORT` thành `CASH_VIEW` |
| `V8__reports.sql` | Quyền `STATISTICS_VIEW` thành `REPORT_VIEW` (trừ vai trò mẫu Nhân viên bán hàng), vai trò mẫu Cửa hàng trưởng, Kế toán có thêm `REPORT_PROFIT_VIEW`, Xem toàn chuỗi có `REPORT_VIEW`; `ReturnOrderExchangeItem` ghi thuế suất VAT của hàng giao khi đổi; chỉ mục theo ngày cho `Bill`, `ReturnOrder` phục vụ thống kê |
| `V9__search.sql` | (Chỉ có trên PostgreSQL) Tiện ích `pg_trgm` và chỉ mục trigram cho ô tìm kiếm: tên, nhà xuất bản, mã sản phẩm; tên, mã, số điện thoại khách hàng. Chỉ mục `text_pattern_ops` trên mã hoá đơn, đơn đổi trả, ca, khách hàng, sản phẩm và các chứng từ để sinh mã kế tiếp nhanh |
| `V10__product_images_to_files` (Java migration, `omega-book-server/src/main/java/db/migration`) | (Chỉ có trên PostgreSQL) Bảng `ProductImage` (nhiều ảnh mỗi sản phẩm, vị trí 0 là ảnh chính); chép ảnh cũ trong cột `Product.image` ra thư mục lưu trữ (`{OMEGA_STORAGE_DIR}/products/{mã sản phẩm}/{mã ảnh}.{đuôi}`) rồi xoá cột đó |
| `V11__product_import.sql` | Sản phẩm thêm `isbn` (luôn ISBN-13) và `barcode` (GTIN 8, 12, 13 hoặc 14 số), mỗi cột unique khi có giá trị; bảng lần nhập Excel `ProductImport` và dòng của file `ProductImportRow` (giá trị đã chuẩn hoá, lỗi, cảnh báo, ảnh tạm dạng `jsonb`); hàm `omega_name_key` (khoá so tên khi cảnh báo "có thể trùng"); quyền `PRODUCT_IMPORT` cho vai trò mẫu Cửa hàng trưởng |
| `V12__vouchers.sql` | Bảng đợt voucher `VoucherBatch` (cửa hàng áp dụng `VoucherBatchStore`), mã `VoucherCode` (mã chuẩn hoá unique), lần dùng mã `VoucherRedemption` (mỗi mã tối đa một lần dùng còn hiệu lực), nhật ký `VoucherEvent`, lần nhập sai `VoucherFailedAttempt`; `Bill` thêm `voucherCodeID`, `voucherDiscount`, `draftVoucherCode` (đơn tạm), `OrderDetail` thêm `voucherDiscount`; quyền `VOUCHER_MANAGE` cho vai trò mẫu Cửa hàng trưởng |

**Ảnh sản phẩm sau V10:**
- V10 đọc thư mục lưu trữ từ placeholder Flyway `storageDir` (`application.yml` gán bằng `omega.storage.dir`), nên **đặt `OMEGA_STORAGE_DIR` trước lần khởi động chạy V10**: ảnh cũ được ghi vào đó. Lệnh `db-transfer`, `db-load-sample` đọc cùng cấu hình nên ghi ảnh vào đúng thư mục đó; công cụ khác chạy migration (Flyway CLI...) cũng phải truyền placeholder này và ghi vào đúng thư mục server sẽ dùng.
- Mỗi ảnh cũ thành ảnh chính (vị trí 0) của sản phẩm, mã ảnh cố định theo mã sản phẩm, người thêm để trống, thời điểm thêm là lúc chạy V10 (giờ Việt Nam). Nội dung không nhận ra là JPEG, PNG hay GIF vẫn được giữ (đuôi `.bin`), log có cảnh báo kèm mã sản phẩm; nên xoá rồi thêm lại ảnh đó.
- V10 lỗi giữa chừng thì CSDL không đổi gì (bảng mới và cột `image` được khôi phục), các file đã ghi sẽ bị ghi đè đúng chỗ ở lần chạy lại. Kết thúc, log ghi số ảnh đã chép.

**Dữ liệu cũ sau V4:**
- Tồn kho cũ (một số chung cho cả chuỗi) trở thành **tồn đầu kỳ của ST001**; các cửa hàng khác bắt đầu từ 0. Ngày đưa vào dùng, mỗi cửa hàng nên mở một phiếu kiểm kê "Toàn bộ" để có số đúng.
- `Product.inventory` vẫn còn, giờ là tổng tồn bán được của cả chuỗi, do server cập nhật (giữ để tương thích dữ liệu cũ).
- Giá bán hiện tại được giữ làm giá bìa, giá vốn hiện tại làm giá vốn ban đầu.
- Đơn nhập cũ: Chờ → Đã đặt, Đã nhận → Hoàn tất (số đã nhận = số đặt), Huỷ → Đã huỷ. Cửa hàng nhận = cửa hàng của người lập. Đơn cũ không có phiếu nhập kho và không tạo công nợ.

**Khuyến mãi cũ sau V6:**
- Tên = mã cũ, áp dụng toàn chuỗi, trạng thái suy ra từ ngày, "Cho đổi trả" = không (chỉ ảnh hưởng hoá đơn bán sau khi cập nhật; hoá đơn cũ vẫn đổi trả như trước).
- Khuyến mãi hoá đơn cũ: đơn tối thiểu 0, không giảm tối đa, cộng dồn với giảm giá sản phẩm, "chỉ thành viên" từ hạng cũ, nên khách lẻ vẫn không được hưởng như trước.
- Chương trình đã bị "gỡ" bằng hệ thống cũ (sửa ngày) trông như chương trình kết thúc bình thường.
- RMI server cũ **không thêm được** khuyến mãi nữa (thiếu các cột bắt buộc mới). Màn hình RMI khuyến mãi đã bị gỡ khỏi client nên không ảnh hưởng.

**Đơn đổi trả của hệ thống cũ sau V3:**
- Đơn trả hàng đã xác nhận được ghi là **đã hoàn tiền** (bản cũ chi tiền mặt tại quầy), mã giao dịch `Hoàn tiền mặt tại quầy (hệ thống cũ)`. Chúng không vào danh sách chờ của kế toán.
- Đơn đang chờ của hệ thống cũ không có đủ thông tin (giá trị từng dòng, tài khoản ngân hàng), nên **chỉ từ chối được**. Cần lập lại đơn mới nếu khách vẫn muốn đổi trả.

**Phân quyền sau V5** (chi tiết: [docs/phan-quyen.md](docs/phan-quyen.md) mục 7):
- Mỗi nhân viên được phân công vai trò mẫu theo chức danh cũ, nên quyền **giống trước khi cập nhật**. Cột `Employee.role` chỉ còn là chức danh để hiển thị.
- V5 **không** tự gán Quản trị cho ai. Lần đầu chạy, đặt `OMEGA_BOOTSTRAP_ADMIN=<mã nhân viên>` (xem mục Cấu hình); người đó tạo vai trò, phân công cho người khác trên màn hình **Nhân viên › Vai trò và quyền** và **Quản lí nhân viên**.
- Tài khoản mới (kể cả kế toán) tạo ở **Nhân viên › Quản lí nhân viên**, không cần chèn SQL như giai đoạn 3, 4. Server sinh mật khẩu tạm, nhân viên đổi ở màn hình đăng nhập.

**Ca thu ngân sau V7** (chi tiết: [docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md) mục 6):
- Mỗi cửa hàng có sẵn **Quầy 1**, tiền lẻ đầu ca 1.765.000đ (số hệ thống cũ viết cứng), ngưỡng chênh lệch 0đ. Đổi ở **Quỹ tiền mặt › Quầy thu ngân**.
- Từ V7 **phải mở ca mới thanh toán được** (cả tiền mặt lẫn ATM). Sau khi cập nhật, mỗi quầy mở ca ở thanh ca trên đầu màn hình Bán hàng.
- Phiếu kiểm tiền `KTI…`, phiếu kết toán `KTO…` cũ giữ nguyên, chỉ xem ở **Quỹ tiền mặt › Phiếu hệ thống cũ**. RMI server cũ không lập được phiếu kiểu cũ nữa.
- Hoá đơn cũ được ghi cửa hàng theo cửa hàng hiện tại của nhân viên bán; không có ca, không vào kết toán ngày.
- Quyền `CASH_REPORT` thành `CASH_VIEW` ở mọi vai trò và quyền lẻ. Vai trò mẫu Cửa hàng trưởng thêm `CASH_MANAGE`, Kế toán và Xem toàn chuỗi thêm `CASH_VIEW`; Nhân viên bán hàng bỏ quyền xem quỹ (mở, kết ca bằng quyền bán hàng, đếm mù).
- Phiên đăng nhập cũ còn mở quá 1 ngày được đóng với cách kết thúc "Hết hạn".

**Dữ liệu màu sắc đã hỏng từ trước.** Trên SQL Server cột `color` cũ là `varchar`, nên chữ có dấu đã bị mất trước khi chạy V2 (ví dụ `Nhi?u màu`); chuyển sang PostgreSQL vẫn giữ nguyên chữ đã mất. Trong CSDL mẫu có 10/13 văn phòng phẩm như vậy. Migration không tự đoán lại chữ. Script gợi ý bên dưới (cú pháp PostgreSQL) cần **xem lại trước khi chạy**:

```sql
UPDATE Product SET color = 'Nhiều màu'  WHERE color = 'Nhi?u màu';
UPDATE Product SET color = 'Hồng'       WHERE color = 'H?ng';
UPDATE Product SET color = 'Trắng'      WHERE color = 'Tr?ng';
UPDATE Product SET color = 'Xanh ngọc'  WHERE color = 'Xanh ng?c';
UPDATE Product SET color = 'Trong suốt' WHERE color = 'Trong su?t';
UPDATE Product SET color = 'Xanh dương' WHERE color = 'Xanh duong';
UPDATE Product SET color = 'Đen'        WHERE color = chr(208) || 'en';  -- chữ Ð (U+00D0) chứ không phải Đ
SELECT productID, color FROM Product WHERE color LIKE '%?%';             -- còn sót thì sửa tay
```

### 2. Cấu hình (biến môi trường)

| Biến | Mặc định | Ghi chú |
|---|---|---|
| `OMEGA_DB_URL` | `jdbc:postgresql://localhost:5432/omegabook` | JDBC URL của PostgreSQL |
| `OMEGA_DB_USERNAME` | `omega` | Tài khoản chủ CSDL (tạo bảng, tiện ích khi chạy migration) |
| `OMEGA_DB_PASSWORD` | (trống) | Bắt buộc |
| `OMEGA_JWT_SECRET` | (trống) | Tối thiểu 32 kí tự. Bỏ trống thì mỗi lần khởi động sinh khóa ngẫu nhiên, nên mọi phiên đăng nhập mất hiệu lực khi restart. |
| `OMEGA_SERVER_PORT` | `8080` | |
| `OMEGA_BOOTSTRAP_ADMIN` | (trống) | Mã nhân viên được gán vai trò **Quản trị hệ thống** (toàn chuỗi) khi khởi động, **chỉ khi chưa ai giữ vai trò này**. Cần cho lần chạy đầu sau V5; có Quản trị rồi thì không còn tác dụng, có thể bỏ. |
| `OMEGA_STORAGE_DIR` | `./omega-data` (tính từ thư mục chạy server) | Thư mục lưu file của server: ảnh sản phẩm (`products/{mã sản phẩm}/{mã ảnh}.{đuôi}`). Server tạo thư mục khi khởi động và **dừng ngay nếu không ghi được**. Nên đặt đường dẫn tuyệt đối. Migration đọc thư mục này qua placeholder Flyway `storageDir`; lệnh `db-transfer`, `db-load-sample` dùng cùng giá trị. |
| `OMEGA_SOURCE_DB_PASSWORD` | (trống) | Chỉ cho lệnh `db-transfer`: mật khẩu tài khoản SQL Server nguồn (xem [Chuyển dữ liệu](#chuyển-dữ-liệu-db-transfer-db-load-sample)). |

**Sao lưu:** từ V10 ảnh sản phẩm không còn trong CSDL. Bản sao lưu phải gồm **cả CSDL lẫn thư mục `OMEGA_STORAGE_DIR`**, sao lưu cùng lúc; khôi phục CSDL mà thiếu thư mục thì ảnh báo "không còn trên máy chủ". Có thể còn file mồ côi (file không có dòng `ProductImage` nào trỏ tới), ví dụ khi server dừng đột ngột giữa lúc lưu ảnh hoặc ngay sau khi xoá ảnh: chúng vô hại, chỉ tốn chỗ, xoá tay được.

Các tham số nghiệp vụ nằm trong `application.yml` (`omega.*`): múi giờ, thời hạn token, mã khách hàng mặc định, số đơn tạm tối đa, lịch tự xóa đơn tạm, hạn đổi trả và hạn hoàn tiền (`omega.returns.window-days`, `omega.returns.refund-days`, mặc định 7 ngày), số ảnh tối đa mỗi sản phẩm và dung lượng tối đa mỗi ảnh (`omega.catalog.max-images-per-product`, `omega.catalog.max-image-bytes`, mặc định 10 ảnh, 5 MB).

### 3. Build và chạy

```bash
mvn -pl omega-book-server -am package -DskipTests
java -jar omega-book-server/target/omega-book-server.jar
# Kiểm tra: http://localhost:8080/actuator/health
```

## Chạy client

Cấu hình trong `omega-book-client/omega-book-client.properties`, có thể ghi đè bằng `-Domega.server.url=...` hoặc biến môi trường `OMEGA_SERVER_URL`.

```properties
omega.server.url=http://localhost:8080
```

```bash
mvn -pl omega-book-client -am package -DskipTests
cd omega-book-client                     # bắt buộc: ảnh, icon được đọc từ thư mục resources/
java -jar target/omega-book-client.jar
```

Hoặc chạy bằng Maven: `mvn -pl omega-book-client -am install -DskipTests`, sau đó `mvn -pl omega-book-client exec:exec`.

Từ giai đoạn 8 client chỉ cần REST server. Mã RMI server cũ (`omega-book-source`) đã được xoá khỏi repo; nếu cần tham khảo, xem lại trong lịch sử git (trước commit xoá).

Jar không có trên Maven Central (`swing-toast-notifications`) được lưu trong `omega-book-client/local-repo/`, Maven tự đọc từ đó.

Font in PDF (hoá đơn, phiếu quỹ, phiếu voucher, tem mã vạch) nằm trong jar của `omega-book-client-core` nên in được dù chạy ở thư mục nào; thư mục `resources/` của bản Swing giờ chỉ còn ảnh, icon.

## Chạy client JavaFX (giao diện mới)

Bản JavaFX chạy song song với bản Swing: cùng server, cùng file `omega-book-client.properties` (đọc ở thư mục làm việc), `-Domega.server.url=...` hoặc `OMEGA_SERVER_URL`. Màn hình nào chưa chuyển sẽ báo "Đang chuyển sang giao diện mới — dùng bản cũ"; khi đó dùng bản Swing. Bản Swing còn tới giai đoạn FX8.

```bash
mvn -pl omega-book-client-fx -am package -DskipTests
java -jar omega-book-client-fx/target/omega-book-client-fx.jar
```

Jar cần thư mục `omega-book-client-fx/target/lib/` bên cạnh (Maven tự chép khi `package`). Có thể chạy bằng plugin JavaFX nếu đã `mvn install` các module trên máy của mình: `mvn -pl omega-book-client-fx javafx:run`.

Tuỳ chọn khi chạy (`java <tuỳ chọn> -jar ...`):

| Tuỳ chọn | Ý nghĩa |
|---|---|
| `-Domega.server.url=http://may-chu:8080` | Địa chỉ server (như bản Swing) |
| `-Dprism.order=sw` | Vẽ bằng phần mềm: dùng khi máy không có card đồ hoạ hoặc màn hình bị đen/nhấp nháy |
| `-Domega.dev=true` | Chế độ phát triển: thêm trang **Mẫu giao diện** (mọi thành phần ở cả sáng và tối) ở thanh bên và menu người dùng |
| tham số `--gallery` | Mở thẳng trang Mẫu giao diện, không cần đăng nhập: `java -jar omega-book-client-fx/target/omega-book-client-fx.jar --gallery` |
| `-Domega.theme.file=đường/dẫn.properties` | Dùng file màu khác (mặc định xem mục dưới) |
| `-Domega.motion=false` | Tắt hiệu ứng chuyển động (cũng tắt được ở trang Giao diện) |

Khi chạy, JavaFX có thể in `WARNING: Unsupported JavaFX configuration: classes were loaded from 'unnamed module'`: do chạy từ classpath, không ảnh hưởng gì.

Những gì đã có ở giai đoạn FX0: đăng nhập (nhớ mã nhân viên, báo lỗi ngay trên biểu mẫu, đổi mật khẩu, hỏi trước khi đăng nhập đè máy khác), cửa sổ chính có thanh bên thu gọn được (`Ctrl+B`) chỉ hiện chức năng có quyền, tìm nhanh màn hình và lệnh (`Ctrl+K`, gõ không dấu được), trạng thái ca của quầy, đổi sáng/tối (nhớ trên máy), menu người dùng (Giao diện, Đăng xuất), Trang chủ có số liệu hôm nay theo quyền (doanh số, số hoá đơn, ca đang mở, hàng sắp hết, đơn đổi trả chờ duyệt; không có quyền thì không hiện ô đó) và lối tắt. Mỗi phút ứng dụng hỏi lại quyền: quyền đổi thì menu đổi theo và báo "Quyền của bạn vừa được thay đổi, menu đã được cập nhật". Phiên hết hạn hoặc tài khoản đăng nhập ở máy khác thì quay về màn hình đăng nhập kèm cảnh báo. Đóng cửa sổ thì hỏi lại, rồi báo server đóng ca (chờ tối đa 3 giây), như bản Swing.

Giai đoạn FX1 thêm màn hình **Bán hàng** (thay `Sales_GUI` và thanh ca của bản Swing; đủ chức năng của bản cũ, danh sách đối chiếu ở mục 11 của [kế hoạch](docs/ke-hoach-chuyen-javafx.md)): lưới sản phẩm có ảnh (tìm tên/mã, lọc Sách/Văn phòng phẩm) bên trái, giỏ hàng sửa số lượng ngay trên dòng bên phải, thanh tổng tiền và nút Thanh toán dưới cùng; khách hàng (số điện thoại, khách lẻ, thêm khách mới nếu có quyền), khuyến mãi hoá đơn và voucher là các chip bấm được; đơn tạm là các tab ở trên; thanh toán là ngăn kéo trượt từ phải (tiền mặt/ATM, gợi ý mệnh giá, tiền thối), thanh toán xong tự xuất hoá đơn PDF và có nút "In lại hoá đơn". Thanh ca ở đầu màn hình: chọn quầy, mở ca, nộp tiền giữa ca, kết ca đếm mù (người đồng kiểm, giải trình chênh lệch, in phiếu). Đơn đang lập được giữ khi chuyển sang màn hình khác, mất khi đăng nhập lại; đăng xuất khi quầy còn ca đang mở thì được nhắc.

Phím tắt Bán hàng (`F1` hoặc `?` mở bảng phím tắt): `F9` hoặc `Ctrl+Enter` thanh toán, `F2` lưu tạm, `F3` danh sách đơn tạm, `F4` huỷ đơn, `F5` khuyến mãi, `F6` khách lẻ, `F7` voucher, `F8` số điện thoại khách, `F10` ca thu ngân, `Ctrl+F`/`Esc` về ô tìm, `Ctrl+↑/↓` chọn dòng giỏ, `+`/`−` tăng/giảm, `Ctrl+Q` sửa số lượng, `Delete` bỏ dòng; trong ngăn thanh toán `Alt+1..9` chọn số tiền, `Alt+0` nhân 1000, `Alt+T`/`Alt+A` tiền mặt/ATM, `Enter` xác nhận. Khác bản Swing: thanh toán là `F9` (bản Swing là `F1`). Máy quét mã vạch dùng được ở bất kì đâu trên màn hình, trừ khi con trỏ đang ở ô nhập chữ (khi đó mã đi vào ô đó, như ô tìm: Enter là thêm theo mã). Máy quét được nhận ra vì gõ rất nhanh: hai phím cách nhau tối đa 150 ms, đổi bằng `-Domega.scanner.maxGapMillis=...` nếu máy quét chậm.

Giai đoạn FX2 (Danh mục) đã chuyển **Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu** và **Nhập sản phẩm từ Excel**:

- **Sản phẩm:** một ô tìm cho cả tên và mã (gõ mã sản phẩm, ISBN hoặc mã vạch thì tìm theo mã), lọc loại → danh mục, thương hiệu, hết hàng ở cửa hàng; bảng có ảnh chính thu nhỏ. Bấm một dòng mở ngăn kéo chi tiết: thư viện ảnh, giá, VAT, giá vốn, tồn cửa hàng/toàn chuỗi, mã, chi tiết sách hoặc văn phòng phẩm, tồn từng cửa hàng (dưới mức tối thiểu tô đỏ). **Thêm/Sửa** (quyền `PRODUCT_EDIT`) mở biểu mẫu: bên trái thư viện ảnh (kéo thả file ảnh vào để thêm, kéo ảnh thu nhỏ để đổi chỗ, đặt ảnh chính, xoá; tối đa 10 ảnh, JPEG/PNG/GIF ≤ 5 MB, kiểm tra trên máy; ảnh chỉ được lưu khi bấm Thêm/Cập nhật), bên phải các nhóm thông tin; lỗi hiện ngay dưới từng ô (ISBN, mã vạch kiểm tra trên máy bằng đúng quy tắc của server; trùng mã do server báo cũng hiện dưới ô). Không đổi được loại của sản phẩm đã có. **In tem mã vạch** (PDF, tự mở nếu máy mở được), **Xuất Excel** theo loại/danh mục, **Nhập từ Excel** (quyền `PRODUCT_IMPORT`).
- **Nhập từ Excel:** trình nhập ba bước. Bước 1: tải file mẫu, kéo thả hoặc chọn file `.xlsx` (file > 50 MB bị chặn trên máy, không gửi), chờ server kiểm tra. Bước 2: xem trước từng sheet (Sách, Văn phòng phẩm), các ô đếm theo trạng thái (Tất cả, Hợp lệ, Cảnh báo, Lỗi, Bỏ qua) bấm vào để lọc, chọn một dòng xem thông báo và ảnh của dòng; Tải file lỗi, Huỷ lần nhập, Chọn file khác, **Nhập N dòng hợp lệ** (hỏi lại trước khi ghi). Bước 3: kết quả ghi. Đóng khi còn dòng hợp lệ chưa nhập thì hỏi rồi huỷ lần kiểm tra. Nhập xong danh sách sản phẩm tự tải lại.
- **Khách hàng:** lọc giới tính, hạng, độ tuổi; chi tiết có điểm, hạng và thanh tiến độ tới hạng sau; thêm/sửa (`CUSTOMER_EDIT`), trùng số điện thoại báo ngay dưới ô; khách vãng lai không sửa được; xuất Excel đúng danh sách đang lọc.
- **Nhà cung cấp** (`SUPPLIER_EDIT`) có chiết khấu sách mặc định và số ngày nợ; **Thương hiệu** (`BRAND_EDIT`) có số văn phòng phẩm của thương hiệu.

Không có quyền sửa thì nút Thêm/Sửa không hiện (xem, xuất Excel, in tem vẫn dùng được). Thêm xong, danh sách chỉ còn bản ghi mới (như bản Swing).

Giai đoạn FX3 chuyển **Quản lí đơn bán, Tạo đơn đổi trả, Quản lí đơn đổi trả** và **Hoàn tiền** (đối chiếu ở mục 13 của [kế hoạch](docs/ke-hoach-chuyen-javafx.md)). Đơn bán: lọc mã hoá đơn, khách, ngày mua, tổng tiền; chi tiết trong ngăn kéo (khuyến mãi, voucher, điểm, các dòng), In lại hoá đơn, Xuất Excel mọi hoá đơn khớp bộ lọc, nút "Tạo đổi trả" mở sẵn hoá đơn đó. Tạo đơn đổi trả là bốn bước (hoá đơn → hàng trả, số nguyên vẹn/hàng lỗi → trả hàng hoặc đổi hàng → lí do, tài khoản ngân hàng khi có tiền hoàn), số tiền hoàn hoặc khách trả thêm do server tính và luôn hiện to ở cột phải; hàng khuyến mãi lỗi tự đổi 1-1. Đơn đổi trả: xác nhận (chọn tiền mặt/ATM khi khách trả thêm, hộp thoại nói trước việc sẽ xảy ra với kho và tiền) hoặc từ chối (`RETURN_APPROVE`), in phiếu; người khác vừa xử lí thì báo và hiện trạng thái mới nhất. Hoàn tiền (kế toán, `REFUND_PROCESS`): khoản quá hạn tô đỏ, chép số tài khoản, ghi mã giao dịch, xuất Excel.

Giai đoạn FX4 (Nhập hàng và kho) đã chuyển **Đơn đặt hàng, Nhận hàng, Trả hàng nhà cung cấp, Công nợ nhà cung cấp, Tồn kho, Thẻ kho, Chuyển kho, Kiểm kê** và **Xuất huỷ** (danh sách đối chiếu ở mục 14 của [kế hoạch](docs/ke-hoach-chuyen-javafx.md)). Chi tiết chứng từ là ngăn kéo có nhãn trạng thái, dòng các bước (Nháp → Đã đặt → Nhận một phần → Hoàn tất, hoặc Đã huỷ/Đã đóng; Xuất kho → Đang chuyển → Đã nhận; Mở phiếu → Đang đếm → Cân bằng kho) và tổng tiền cỡ lớn. Đơn đặt hàng thêm dòng theo mã/ISBN/mã vạch, sách lấy chiết khấu mặc định của nhà cung cấp, có nút thêm hàng sắp hết. Nhận hàng đối chiếu từng dòng đặt – đã nhận – còn lại, số nhận đạt và hỏng/thiếu sửa ngay trên bảng (không nhận quá số còn lại). Thanh toán công nợ gợi ý phần quá hạn, trừ khoản nợ cũ nhất trước, không ghi được quá công nợ. Tồn kho tô đỏ hàng dưới tồn tối thiểu, lọc cửa hàng/loại/cần nhập, xuất Excel, mở thẻ kho của sản phẩm ở cửa sổ riêng; thẻ kho là sổ có số nhập/xuất có dấu và tồn sau, kèm báo cáo nhập – xuất – tồn. Kiểm kê đếm trên bảng đếm riêng (quét mã +1, sửa số đếm và nguyên nhân, dòng chưa lưu được đánh dấu, lưu nhiều đợt), cân bằng kho sau khi tải lại phiếu. Các thao tác đều tải lại chứng từ trước khi mở hộp thoại, nên không làm trên trạng thái cũ.

Giai đoạn FX5 (Khuyến mãi, voucher) đã chuyển **Chương trình khuyến mãi** và **Voucher** (danh sách đối chiếu ở mục 15 của [kế hoạch](docs/ke-hoach-chuyen-javafx.md)). Khuyến mãi sản phẩm và hoá đơn chung một danh sách có nhãn trạng thái và khoảng ngày; biểu mẫu chia phần rõ ràng, bên cạnh có khung xem trước viết thành câu chương trình sẽ làm gì ("Giảm 10% tối đa 50.000 ₫ cho đơn từ 300.000 ₫ tại 3 cửa hàng"), lỗi (cả lỗi server) hiện dưới đúng ô. Danh sách đợt voucher có thanh tiến độ mã (đã dùng, đã phát hành, hết hạn, đã huỷ); chi tiết đợt có các thẻ Mã (sinh, nhập từ Excel với lỗi từng dòng, huỷ theo khoảng, xuất Excel, in phiếu), Phát hành (mã đang chọn, khoảng mã, hoặc cho một khách theo số điện thoại), Điều kiện, Lịch sử; tra một mã cho xem dòng thời gian của mã; mở khoá ô voucher cho thu ngân nhập sai nhiều lần.

Giai đoạn FX6 chuyển **Quản lí nhân viên, Vai trò và quyền, Phiên đăng nhập, Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ** và **Quầy thu ngân** (đối chiếu ở mục 16 của [kế hoạch](docs/ke-hoach-chuyen-javafx.md)). Nhân viên có ảnh đại diện chữ cái đầu và nhãn trạng thái; chi tiết là ngăn kéo ba thẻ Thông tin, Phân quyền (lưới quyền thực tế theo cửa hàng), Nhật ký. Thêm nhân viên hoặc đặt lại mật khẩu hiện mật khẩu tạm đúng một lần trong hộp có nút chép. Hộp phân quyền xem trước quyền thực tế ngay khi sửa; lỗi chốt chặn của server (tự sửa quyền mình, nhân viên có quyền mình không có, giao quyền mình không có, bỏ Quản trị cuối cùng, vai trò Quản trị) hiện kèm câu gợi ý. Vai trò và quyền là ma trận theo nhóm có ô tìm và chọn cả nhóm, ô khoá ghi rõ lí do (Quản trị, chỉ xem, quyền bạn chưa có ở mọi cửa hàng); sửa nhiều vai trò rồi lưu một lần. Ca thu ngân và kết toán ngày tô màu chênh lệch (khớp/thừa/thiếu), kết toán là bản tóm tắt với tiền phải nộp, chênh lệch các ca và lệch máy POS tính ngay khi gõ.

### Đổi màu giao diện

Mọi màu của bản JavaFX là biến đặt tên, riêng cho chế độ sáng (`light.`) và tối (`dark.`). Có hai cách đổi, không cần build lại:

1. **Trong ứng dụng:** bấm tên mình ở góc phải trên → **Giao diện** (hoặc `Ctrl+K`, gõ "giao dien"). Chọn sáng/tối, một mẫu có sẵn (Mặc định, Ấm, Xanh dịu, Tối sâu) hoặc chọn từng màu (nền ứng dụng, bề mặt thẻ, thanh bên, chữ thanh bên, thanh trên, chữ chính, chữ phụ, màu nhấn). Thay đổi hiện ngay cả ứng dụng. **Lưu** để giữ cho lần sau, **Bỏ thay đổi** để về bản đã lưu, **Khôi phục mặc định** để bỏ mọi màu tự chọn (rồi Lưu). Màu đang chỉnh là của chế độ đang dùng: muốn chỉnh màu tối thì chuyển sang tối trước. Trang báo khi chữ khó đọc trên nền đã chọn (chưa đạt chuẩn tương phản WCAG AA).
2. **Sửa file** (tạo mới nếu chưa có), rồi mở lại ứng dụng:
   - Linux, macOS: `~/.omegabook/theme.properties`
   - Windows: `%USERPROFILE%\.omegabook\theme.properties` (ví dụ `C:\Users\ten-may\.omegabook\theme.properties`)

   ```properties
   # <light|dark>.<tên màu>=#RRGGBB (hoặc #RRGGBBAA, rgb(...), tên màu CSS)
   light.app.background=#FAF6F0
   light.accent=#C2410C
   dark.sidebar.background=#0A0C10
   ```

   Khoá lạ hoặc màu viết sai bị bỏ qua (ghi cảnh báo vào log), ứng dụng vẫn mở với màu mặc định cho khoá đó. Xoá một dòng để về màu mặc định của khoá đó, xoá file để về mặc định hết.

| Tên màu | Dùng cho |
|---|---|
| `app.background` | Nền ứng dụng (phía sau các thẻ) |
| `surface` | Bề mặt thẻ, bảng, hộp thoại, ngăn kéo |
| `surface.muted` | Bề mặt phụ: hàng sọc của bảng, ô đang tải |
| `sidebar.background`, `sidebar.text` | Nền và chữ thanh bên |
| `sidebar.selected` | Nền mục đang chọn ở thanh bên (tự tính từ màu nhấn nếu không ghi) |
| `topbar.background` | Nền thanh trên |
| `text.primary`, `text.secondary` | Chữ chính, chữ phụ (chú thích, nhãn ô) |
| `border` | Viền, đường kẻ |
| `accent`, `accent.text` | Màu nhấn (nút chính, mục đang chọn, liên kết) và chữ trên nền màu nhấn |
| `accent.hover`, `accent.subtle` | Màu nhấn khi trỏ chuột, nền nhạt màu nhấn (tự tính nếu không ghi) |
| `success`, `warning`, `danger`, `info`, `neutral` | Màu trạng thái: thành công, cảnh báo, lỗi, thông tin, trung tính |
| `success.subtle`, `warning.subtle`, `danger.subtle`, `info.subtle`, `neutral.subtle` | Nền nhạt của nhãn trạng thái, thông báo (tự tính nếu không ghi) |
| `shadow` | Màu bóng đổ (nên có độ trong, ví dụ `#1018281F`) |

Màu mặc định có chú thích đầy đủ ở `omega-book-client-fx/src/main/resources/com/omegabook/fx/theme/theme-default.properties` (sửa file này là đổi mặc định cho mọi người, cần build lại). Lập trình viên: CSS (`theme/app.css`) chỉ dùng biến `-ob-*`, không viết mã màu trong Java hay CSS.

## Test

```bash
mvn verify
```

- **Client JavaFX:** test chạy không cần màn hình (TestFX + Monocle, vẽ bằng phần mềm; cấu hình sẵn trong `omega-book-client-fx/pom.xml`, không ghi vào Preferences và file màu thật của máy chạy test): đăng nhập với máy chủ giả (sai mật khẩu, đăng nhập đè máy khác, nhớ mã nhân viên), thanh bên chỉ hiện chức năng có quyền, Trang chủ không hiện số liệu khi không có quyền, `Ctrl+K` mở màn hình, đổi sáng/tối được nhớ, làm mới quyền, hết phiên, đăng xuất; danh sách – chi tiết với dữ liệu giả (chia trang, tìm, mở chi tiết, nút theo quyền); đổi màu (biến màu trên gốc cửa sổ, trang Giao diện: chọn màu, mẫu, lưu, khôi phục, cảnh báo tương phản), đọc file màu (khoá/màu sai bị bỏ qua), tính tương phản WCAG, chạy nền (khoá nút lồng nhau, lỗi), hàng đợi yêu cầu. Bán hàng (FX1) với máy chủ giả riêng: quét mã ở mọi chỗ và trong ô tìm, báo giá cập nhật tổng tiền, sửa số lượng, thiếu hàng, voucher bị từ chối rồi áp dụng, thanh toán ghi hoá đơn PDF và không tạo đơn hai lần, voucher bị từ chối lúc thanh toán thì bỏ mã và tính lại (không thu theo số cũ), lưu tạm rồi mở lại đơn tạm (nhớ voucher), huỷ đơn tạm, chưa mở ca thì mở hộp thoại mở ca, kết ca đếm mù, giữ đơn khi chuyển màn hình; quy tắc máy quét, gợi ý mệnh giá, số tiền và câu chữ của giỏ hàng. Danh mục (FX2, máy chủ HTTP giả riêng): Sản phẩm tìm theo tên/mã và chia trang, thêm sản phẩm (lỗi ISBN trên máy và lỗi trùng ISBN từ server hiện dưới ô), sửa ảnh (thêm, đặt ảnh chính → gọi đúng PUT sản phẩm, POST ảnh, PUT thứ tự), thứ tự gọi API khi lưu ảnh và bước lỗi, không quyền thì không có nút sửa/nhập; trình nhập Excel (tải lên, lọc, dòng lỗi, ảnh của dòng, ghi, file lỗi, file sai mẫu, file quá lớn không gửi, đóng thì huỷ lần kiểm tra); Khách hàng trùng số điện thoại, khách vãng lai không sửa được; thêm thương hiệu; chi tiết nhà cung cấp; quy tắc kiểm tra (giá, VAT, năm xuất bản, số điện thoại, chiết khấu, số ngày nợ, ảnh). Đơn bán, đổi trả, hoàn tiền (FX3, máy chủ HTTP giả): tìm, lọc tiền, chia trang và chi tiết hoá đơn, in lại PDF, xuất Excel (kể cả khi không có hoá đơn khớp), không quyền thì không có nút tạo đổi trả; tạo đơn đổi trả (hoá đơn quá hạn, trả một phần có hàng lỗi rồi kiểm tra lí do/tài khoản và thân yêu cầu gửi đi, đổi sang hàng đắt hơn ra số tiền khách trả thêm, hàng khuyến mãi lỗi tự đổi 1-1, mở từ Quản lí đơn bán, quầy khác vừa trả hết thì tải lại hoá đơn); xác nhận bằng ATM, người khác vừa xác nhận/từ chối (kể cả khi đơn đã rời trang đang lọc), đơn cũ chỉ từ chối được, chưa mở ca, kế toán chỉ xem và in; hoàn tiền (quá hạn, thiếu mã giao dịch, ghi nhận, người khác đã hoàn, xuất Excel mọi trang, chép số tài khoản); quy tắc lập đơn và câu chữ số tiền. Nhập hàng và kho (FX4, máy chủ HTTP giả riêng): đơn đặt hàng lập nháp (chiết khấu sách theo nhà cung cấp) → đặt → nhận hai đợt (nhận quá số còn lại bị chặn trên máy) → hoàn tất; huỷ/đóng theo trạng thái và cửa hàng; trả hàng NCC (kiểm tra, hỏi lại, gửi loại hàng); thanh toán công nợ (mặc định phần quá hạn, báo trừ nợ cũ nhất trước, vượt công nợ báo trên máy và lỗi `PAYMENT_EXCEEDS_BALANCE` hiện dưới ô); tồn kho lọc hàng cần nhập/loại, tô dòng, xuất Excel, đặt tồn tối thiểu; thẻ kho lọc sẵn sản phẩm, số có dấu, báo cáo nhập – xuất – tồn; chuyển kho xuất và nhận thiếu (cần ghi chú); kiểm kê đếm nhanh (mã sản phẩm, mã vạch, mã ngoài phiếu), lưu, hỏi khi đóng còn dòng chưa lưu, chặn cân bằng khi lệch chưa ghi nguyên nhân rồi cân bằng; mở phiếu theo danh sách mã; xuất huỷ mặc định hàng lỗi và hỏi lại; quản lý ở cửa hàng khác cân bằng được mà không đếm được; nút theo quyền; quy tắc tính tiền đơn, số nhận, thanh toán, bảng đếm, nhận chuyển kho, các bước trạng thái. Khuyến mãi và voucher (FX5, máy chủ HTTP giả riêng): tạo khuyến mãi sản phẩm (lỗi trên máy dưới từng ô, sản phẩm trùng/không thấy, lỗi `endedDate` của server dưới ô, thân yêu cầu), khuyến mãi hoá đơn chỉ chọn được cửa hàng có quyền, câu xem trước; sửa chương trình đang chạy chỉ đổi được vài ô, dừng (lí do), kích hoạt kèm cảnh báo, xoá nháp, lịch sử, nút theo quyền ở từng cửa hàng; tạo đợt voucher (tiền tố sai, lỗi server dưới ô, cảnh báo sau khi lưu), sinh mã → kích hoạt → phát hành mã đang chọn → huỷ một khoảng mã → phát hành cho khách theo số điện thoại, đợt gắn tên chỉ phát hành theo khách, nhập mã từ Excel (file mẫu, lỗi trong file, lỗi server theo dòng), xuất Excel, in phiếu, tra mã, mở khoá ô voucher, quyền quản lí/xuất; quy tắc kiểm tra và câu xem trước. Nhân viên, phân quyền, quỹ tiền mặt (FX6, máy chủ HTTP giả): thêm nhân viên (chưa đủ 15 tuổi bị chặn, mật khẩu tạm hiện một lần), xuất Excel, đặt lại mật khẩu, cho thôi việc bị server chặn rồi thành công, nút của chính mình bị khoá, chỉ xem khi thiếu quyền; hộp phân quyền (trùng phân công, xem trước ở cửa hàng khác, gỡ quyền lẻ, lời giải thích cho từng lỗi `SELF_ACCESS_CHANGE`/`EMPLOYEE_OUTRANKS`/`PERMISSION_NOT_HELD`/`LAST_ADMIN`/`ADMIN_ROLE_LOCKED`, hỏi khi đóng còn thay đổi); ma trận vai trò (Quản trị khoá, quyền chưa có ở mọi cửa hàng khoá, lưu bị server từ chối rồi lưu được, chọn cả nhóm bỏ qua ô khoá, tìm không dấu), thêm vai trò chép quyền, chặn xoá khi còn phân công, xoá, nhật ký, chỉ xem; đăng xuất phiên từ xa; ca thu ngân (lọc chờ xác nhận, tô dòng, giải trình, xác nhận chênh lệch bắt buộc ý kiến, mở kết ca hộ, nút theo quyền); kết toán ngày (điều còn chặn, đổi ngày, thiếu tiền POS, lệch POS, chốt và hỏi in, chỉ xem số liệu); quầy và cài đặt quỹ; phiếu hệ thống cũ; quy tắc ma trận quyền, tính quyền thực tế, bản nháp phân quyền, hồ sơ, xử lí chênh lệch và kết toán.
- **Client core:** gọi REST với máy chủ HTTP giả, định dạng tiền/ngày, bảng quyền của menu, Excel, PDF, phần tính thống kê.

- **Server:** unit test (tính giá, sinh mã, mật khẩu, escape chuỗi tìm kiếm, gấp chữ bỏ dấu, nhận diện lỗi chạy lại được) và test tích hợp chạy trên PostgreSQL thật bằng Testcontainers (image `postgres:18`, CSDL UTF8 collation ICU `vi-VN` như khuyên dùng ở mục Cơ sở dữ liệu; Flyway tạo schema từ `V1` cho mỗi lần chạy, Hibernate kiểm tra entity khớp schema). Có các kịch bản đồng thời:
  - nhiều quầy cùng bán một sản phẩm sắp hết hàng: không được bán vượt tồn kho;
  - nhiều máy cùng thêm khách hàng có cùng số điện thoại: chỉ tạo được một;
  - nhiều máy cùng thêm khách mới hoặc đổi số của khách khác sang **một số chưa ai dùng**: chỉ một máy thành công (khoá theo số điện thoại);
  - sửa sản phẩm không bao giờ đụng tới tồn kho và giá vốn;
  - nhiều người cùng xác nhận một đơn đổi trả: chỉ một người thành công, kho và điểm chỉ đổi một lần.
- **Server, PostgreSQL:** tìm sản phẩm (tên, nhà xuất bản), khách hàng không phân biệt hoa thường và dấu tiếng Việt, cả chuỗi gõ bằng bộ gõ tổ hợp; `%`, `_`, `\`, `[` được tìm nguyên văn; mã nhân viên khi đăng nhập, mã sản phẩm, khách hàng, khuyến mãi gõ chữ thường (khi bán, xem, sửa) vẫn khớp.
- **Server, lệnh dữ liệu:**
  - `db-transfer` từ SQL Server 2022 thật sang PostgreSQL 18 (Testcontainers): CSDL hệ thống cũ (`V1`, không có lịch sử Flyway) và CSDL được nâng lên `V8` bằng chính migration T-SQL gốc (`src/test/resources/transfer/sqlserver`, chép nguyên văn từ trước khi chuyển sang PostgreSQL) rồi dùng tiếp; so số dòng và nội dung từng bảng, chữ tiếng Việt, boolean, ảnh `bytea`, micro giây, mã chữ thường được chuẩn hoá ở bảng cha và bảng con, bộ đếm identity chạy tiếp sau mã lớn nhất, đích ở bản mới nhất;
  - đích không trống, nguồn có migration chạy lỗi: dừng, không đụng tới đích; một dòng bị PostgreSQL từ chối: huỷ cả lần chép;
  - `db-load-sample` với file mẫu nhỏ (`;` trong chuỗi, chú thích), câu lỗi thì không ghi gì, đích không trống thì dừng;
  - cấu hình Flyway của lệnh trùng cấu hình của server đang chạy; unit test: thứ tự bảng theo khoá ngoại và chu trình, tham số dòng lệnh (không nhận mật khẩu), đọc cấu hình như server, phiên bản nguồn từ lịch sử Flyway, tách câu lệnh SQL, đổi kiểu.
- **Server, ảnh sản phẩm:** lưu file (đúng thư mục, chặn tên file thoát khỏi thư mục, ghi rồi đổi tên, xoá file mới khi giao dịch lỗi, chỉ xoá file cũ sau khi lưu xong) và V10 (unit test, test tích hợp trên PostgreSQL thật: ảnh cũ ra file, chạy lại sau lần lỗi); tối đa 10 ảnh (ảnh thứ 11 bị từ chối), nhiều người cùng thêm ảnh không vượt giới hạn, xoá ảnh dồn vị trí, sắp xếp lại, ảnh chính, `hasImage`/`imageIds`, file sai định dạng/quá lớn/quá nhiều điểm ảnh, cần quyền `PRODUCT_EDIT` (403). Mỗi Spring context test dùng một thư mục lưu ảnh tạm riêng.
- **Server, đổi trả:** tiền hoàn khi hóa đơn có khuyến mãi, trả nhiều lần cộng lại đúng số khách đã trả, vượt số lượng còn lại, hạn 7 ngày (ngày cuối vẫn được), đơn tạm không đổi trả được, nhập lại kho chỉ phần nguyên vẹn, đổi sang hàng đắt hơn/rẻ hơn, thiếu hàng đổi lúc xác nhận thì không ghi gì, trừ điểm không âm, đơn bị từ chối trả lại số lượng, chỉ kế toán xem và ghi nhận hoàn tiền, kế toán không bán hàng hay duyệt đơn được, đơn hệ thống cũ chỉ từ chối được.
- **Server, nhập hàng và kho:**
  - đơn nháp → đặt → nhận nhiều đợt → hoàn tất; giá vốn bình quân, thẻ kho, công nợ sau mỗi lần nhận;
  - chỉ cửa hàng trưởng đặt hàng, chỉ cửa hàng nhận được nhận hàng; huỷ/đóng đơn theo trạng thái;
  - giá nhập theo chiết khấu, theo đơn giá hoặc theo giá vốn hiện tại; gợi ý đặt hàng theo tồn tối thiểu;
  - trả hàng NCC trừ kho và trừ công nợ;
  - chuyển kho: xuất ngay, cửa hàng nhận xác nhận số thực nhận, huỷ trả hàng về;
  - kiểm kê chỉ cộng/trừ phần chênh lệch lúc đếm, không làm tồn âm, huỷ được;
  - xuất huỷ theo giá vốn từ đúng tồn đã chọn (bán được/hàng lỗi);
  - tồn theo cửa hàng, thẻ kho, báo cáo nhập – xuất – tồn;
  - công nợ: thanh toán trừ khoản cũ nhất trước, hạn đúng ngày hôm nay chưa tính quá hạn, không trả vượt số nợ.
- **Server, phân quyền:**
  - tính quyền: vai trò theo cửa hàng và toàn chuỗi, quyền tại cửa hàng gốc, cộng/trừ quyền lẻ (trừ thắng), Quản trị (unit test);
  - mọi endpoint đều khai báo quyền (test quét toàn bộ controller);
  - V5 phân công đúng theo chức danh cũ, kể cả chức danh viết hoa/thường, có/không dấu, thừa khoảng trắng;
  - vai trò: thêm, sửa, trùng tên, không sửa được Quản trị, không thêm quyền mình không có, không xoá vai trò đang dùng;
  - nhân viên: mã tự sinh, mật khẩu tạm đăng nhập được, dưới 15 tuổi, cho thôi việc và đặt lại mật khẩu làm mất phiên ngay;
  - chốt chặn: không tự sửa quyền mình, không quản lý người có quyền vượt mình, chỉ Quản trị gán Quản trị, phải còn một Quản trị;
  - đổi phân công có hiệu lực ngay ở request kế tiếp; nhật ký ghi đúng người, đúng nội dung;
  - quản lý được phân công ở cửa hàng khác: cân bằng kiểm kê ở đó được, đếm thì không (chỉ ở cửa hàng gốc);
  - nhân viên không xem được chứng từ, tồn kho của cửa hàng không có quyền (403).
- **Server, khuyến mãi:**
  - tính giá: giảm %, giảm tiền, đồng giá (giá đồng giá cao hơn giá bán thì không giảm), chọn chương trình tốt nhất, đơn tối thiểu, giảm tối đa, gợi ý "mua thêm" (unit test);
  - vòng đời: nháp → kích hoạt (mã `KM` + ngày + số thứ tự) → dừng có hiệu lực ngay, giữ người dừng và lí do; chỉ xoá được nháp;
  - chương trình đang chạy chỉ đổi được tên, mô tả, ngày kết thúc, "Cho đổi trả"; sắp diễn ra thì sửa được mọi thứ; đã kết thúc, đã dừng thì không sửa được;
  - kiểm tra dữ liệu: % trên 100, đồng giá cho hoá đơn, giảm tối đa với giảm tiền, ngày kết thúc trước ngày bắt đầu hoặc trước hôm nay;
  - cửa hàng trưởng chỉ tạo, sửa được chương trình của cửa hàng mình, không tạo được chương trình toàn chuỗi;
  - chương trình theo cửa hàng chỉ giảm giá ở cửa hàng đó; lọc danh sách theo cửa hàng, theo trạng thái;
  - khuyến mãi hoá đơn cho mọi khách (cả khách lẻ), đơn tối thiểu, giảm tối đa; "không áp dụng cho hàng đang giảm giá" và tiền hoàn khi đổi trả hoá đơn đó;
  - mỗi dòng hoá đơn ghi chương trình đã hưởng; dòng không cho đổi trả thì không trả được, chỉ đổi hàng lỗi 1-1 (không tiền, không nhập kho bán được);
  - cảnh báo trùng chương trình, giá sau giảm thấp hơn giá vốn.
- **Server, ca thu ngân và quỹ tiền mặt:**
  - đếm mù: thu ngân không thấy tiền phải có, chênh lệch tới khi kết ca; tiền phải có = đầu ca + tiền mặt bán + tiền mặt khách trả thêm khi đổi hàng − nộp giữa ca;
  - nộp tiền giữa ca cần quản lý xác nhận bằng mật khẩu; kết ca cần người đồng kiểm là nhân viên khác, cùng cửa hàng, đúng mật khẩu;
  - chênh lệch trong ngưỡng chỉ cần giải trình; vượt ngưỡng chờ quản lý xác nhận, trừ khi người đồng kiểm có `CASH_MANAGE`; quản lý kết ca hộ;
  - mở ca: mỗi quầy một ca đang mở, quầy ngừng dùng, quầy cửa hàng khác, ngày đã kết toán; thêm, sửa quầy, cài đặt quỹ;
  - mọi thanh toán (tiền mặt, ATM, khách trả thêm khi đổi hàng) cần ca đang mở của quầy; hoá đơn, đơn đổi trả ghi cửa hàng và ca;
  - kết toán ngày chặn khi còn ca chưa kết, chênh lệch chưa giải trình hoặc chưa xác nhận; chốt xong không mở thêm ca, không chốt lại;
  - xem danh sách ca cần `CASH_VIEW`; V7 chuyển quyền cũ đúng; phiếu hệ thống cũ chỉ xem, in lại đúng thành tiền từng mệnh giá.
- **Server, voucher:**
  - mã: kí tự kiểm tra bắt mọi lỗi gõ sai một kí tự và đảo hai kí tự liền nhau, chuẩn hoá, hiển thị, che mã (unit test); tính tiền giảm %, giảm tiền, giảm tối đa, chia cho các dòng, phần lẻ (unit test);
  - vòng đời đợt, quy tắc sửa, cảnh báo giảm sâu; cửa hàng trưởng không quản lý được đợt toàn chuỗi; che mã khi không có `VOUCHER_EXPORT`;
  - sinh, nhập (cả danh sách hoặc không gì), phát hành (cả đợt, danh sách, khoảng mã, cho khách, hạn mã là phần giao), huỷ;
  - báo giá và thanh toán: thay hoặc dùng chung khuyến mãi hoá đơn, không áp dụng cho hàng đang giảm giá, đơn tối thiểu còn thiếu bao nhiêu, từng lí do không dùng được;
  - hai quầy thanh toán cùng một mã: đúng một hoá đơn, quầy kia nhận lí do `USED`;
  - nhập sai 5 lần thì khoá, kể cả khi gửi nhiều yêu cầu cùng lúc; quản lý mở khoá; lần nhập sai vẫn được ghi khi báo giá thất bại;
  - đơn tạm nhớ mã; trả toàn bộ hoá đơn khôi phục mã, trả một phần, mã hết hạn, đợt đã dừng thì không; tiền hoàn đúng; thống kê tách giảm voucher.
- **Server, nhập sản phẩm từ Excel:**
  - đọc ô (số dài ở cột mã giữ đủ chữ số, công thức, ngày, ô lỗi, ảnh "đặt trong ô" và `DISPIMG` báo lỗi), tiêu đề cột theo tên có dấu hay không dấu, file mẫu đọc lại được, ISBN-10 sang 13, số kiểm tra mã vạch, giá, năm (unit test);
  - đọc file: ghép ảnh với dòng theo tâm ảnh, ảnh dùng chung nhiều dòng, ảnh trong nhóm hình, ảnh ngoài cột "Ảnh", ô gộp, giới hạn dòng, ảnh, dung lượng, file không phải `.xlsx`, thiếu cột, mẫu cũ; thu nhỏ ảnh lớn, ảnh tạm;
  - tải lên, xem trước, ghi trên PostgreSQL thật: dòng hợp lệ, lỗi, cảnh báo, bỏ qua sản phẩm có sẵn, trùng trong file; ảnh thành ảnh sản phẩm thật (file và dòng `ProductImage` đúng thứ tự, đúng nội dung), ảnh dùng chung được chép riêng cho từng sản phẩm, dòng ghi lỗi sau khi đã chép ảnh thì không còn dòng `ProductImage` lẫn file; sản phẩm bị thêm ở nơi khác trước khi ghi, hai yêu cầu ghi cùng lúc thêm mỗi sản phẩm một lần; ghi lần hai, huỷ, hết hạn, dọn lần nhập cũ, file lỗi; cần `PRODUCT_IMPORT`, chỉ người tải lên được ghi, huỷ; 1.000 dòng có ảnh;
  - tìm theo ISBN, mã vạch (`/api/products/lookup`, tham số `id`), ISBN, mã vạch trùng khi thêm, sửa; V11 cấp `PRODUCT_IMPORT` cho cửa hàng trưởng.
- **Server, phiên đăng nhập:** ghi cửa hàng, địa chỉ máy và từng cách kết thúc; phiên có token đã hết hạn tự đóng, đăng nhập lại không cần "đăng nhập ở máy khác"; quản lý xem phiên của cửa hàng mình và đăng xuất từ xa.
- **Client (phần lớn nay nằm trong `omega-book-client-core`, phần màn hình Swing ở `omega-book-client`):**
  - `ApiClient` và API danh mục: đọc JSON, ghép tham số tìm kiếm, tải nhiều trang, ảnh, phân loại lỗi, xử lí hết phiên;
  - xuất Excel (đọc lại file để kiểm tra);
  - API hóa đơn, đổi trả, hoàn tiền (tham số lọc, nội dung gửi đi, mã lỗi);
  - API nhập hàng, kho, công nợ (tham số lọc, đường dẫn và nội dung các thao tác, lỗi trả vượt công nợ);
  - API nhân viên, vai trò, phân quyền (tham số lọc, nội dung gửi đi, đọc quyền thực tế, lỗi xoá vai trò đang dùng);
  - API khuyến mãi (tham số lọc, đường dẫn và nội dung các thao tác, lỗi sửa chương trình không sửa được);
  - API ca thu ngân, kết toán ngày, phiên đăng nhập (tham số lọc, nội dung gửi đi kể cả người xác nhận, mã lỗi); quầy gửi kèm khi xác nhận đơn đổi trả;
  - ghi chú khuyến mãi, hàng không đổi trả trên hóa đơn PDF;
  - hóa đơn PDF, phiếu đổi trả PDF, phiếu kết ca, phiếu kết toán ngày PDF và tem mã vạch PDF;
  - kiểm tra ảnh (định dạng, dung lượng, số điểm ảnh) và thu nhỏ ảnh để hiển thị; API ảnh sản phẩm (đường dẫn, nội dung gửi đi).
  - API voucher (tham số lọc, nội dung gửi đi, mã lỗi), ô voucher nhận mọi phím mà phím tắt vẫn chạy, file mẫu và đọc file nhập mã (lỗi theo dòng Excel), xuất Excel mã, phiếu voucher PDF, điều kiện in trên phiếu, dòng voucher trên hoá đơn PDF.
  - API nhập sản phẩm từ Excel (multipart gửi đúng nội dung, file trên 50 MB bị từ chối trước khi gửi, mã lỗi, tải file mẫu, file lỗi, ảnh thu nhỏ, tra mã), trạng thái và lọc dòng xem trước; bộ bắt mã vạch ở màn hình Bán hàng nhận ISBN, mã vạch khi con trỏ không ở ô nhập.

## API

Từ giai đoạn 5, cột **Vai trò** trong các bảng dưới là quyền của **vai trò mẫu** (Cửa hàng trưởng, Nhân viên bán hàng, Kế toán) sau V5. Server không kiểm tra theo tên vai trò mà theo **quyền** (`Permission`) của người gọi, tại cửa hàng của chứng từ; vai trò tự tạo có thể khác. Danh sách quyền và quyền của từng vai trò mẫu: [docs/phan-quyen.md](docs/phan-quyen.md) mục 3, 4. Không đủ quyền: 403 `ACCESS_DENIED`.

### Giai đoạn 1

Mọi API (trừ đăng nhập và đổi mật khẩu) cần header `Authorization: Bearer <token>`. Token chỉ còn hiệu lực khi ca làm việc của nó còn mở.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/api/auth/login` | Đăng nhập, mở ca làm việc. `force: true` sẽ đăng xuất phiên ở máy khác. |
| POST | `/api/auth/logout` | Đóng ca làm việc |
| GET | `/api/auth/me` | Phiên hiện tại. Từ giai đoạn 5 kèm `access`: quyền thực tế của người dùng (cũng có trong kết quả đăng nhập) |
| POST | `/api/auth/change-password` | Đổi mật khẩu (từ màn hình đăng nhập, không cần token) |
| GET | `/api/products/{id}` | Thông tin sản phẩm |
| GET | `/api/customers?phone=` | Tìm khách hàng theo số điện thoại |
| GET | `/api/customers/default` | Khách hàng mặc định (khách vãng lai) |
| POST | `/api/sales/quote` | Tính tiền giỏ hàng: giá, khuyến mãi sản phẩm, khuyến mãi hóa đơn (tự chọn tốt nhất nếu không chỉ định), tồn kho |
| POST | `/api/sales/checkout` | Thanh toán: tính lại toàn bộ, trừ kho, cộng điểm, lưu hóa đơn trong **một** giao dịch |
| GET / POST | `/api/sales/drafts` | Danh sách đơn tạm của cửa hàng / lưu tạm đơn mới |
| GET / PUT / DELETE | `/api/sales/drafts/{id}` | Xem / cập nhật / xóa đơn tạm |
| DELETE | `/api/sales/drafts/mine` | Xóa mọi đơn tạm của nhân viên đang đăng nhập |

### Giai đoạn 2: Danh mục

Các API danh sách lớn được phân trang: `page` bắt đầu từ 0, `size` mặc định 50, tối đa 200. Kết quả có dạng `{content, page, size, totalElements, totalPages}`.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/products?id=&name=&kind=&bookCategory=&stationeryType=&outOfStock=&page=&size=` | Tìm sản phẩm: mã **bắt đầu bằng**, tên **chứa** (không phân biệt hoa thường; từ khi chuyển sang PostgreSQL không phân biệt cả dấu tiếng Việt), lọc theo loại/danh mục/hết hàng. Từ giai đoạn 4 có `storeInventory` (tồn ở cửa hàng của người xem), "hết hàng" tính theo cửa hàng đó. |
| POST | `/api/products` | Thêm sản phẩm. Mã do server tạo. Từ giai đoạn 4: gửi giá bán (sách là giá bìa); tồn và giá vốn bắt đầu từ 0. |
| PUT | `/api/products/{id}` | Sửa sản phẩm. Từ giai đoạn 4: sửa được giá bán, không sửa được tồn kho và giá vốn. |
| GET | `/api/products/{id}/stock` | (Giai đoạn 4) Tồn bán được, hàng lỗi, tồn tối thiểu ở từng cửa hàng |
| GET | `/api/products/{id}/images` | Danh sách ảnh theo thứ tự (`imageId`, `position`, `contentType`, `sizeBytes`, `width`, `height`), ảnh chính (vị trí 0) đứng đầu. Sản phẩm trong danh sách/chi tiết có `hasImage` và `imageIds` (mã ảnh theo thứ tự). |
| GET | `/api/products/{id}/images/{imageId}` | Nội dung một ảnh. Nội dung của một mã ảnh không bao giờ đổi nên được cache lâu (`Cache-Control: max-age=31536000, public, immutable`). |
| GET | `/api/products/{id}/image` | Nội dung ảnh chính (`no-cache`); chưa có ảnh thì 404 `PRODUCT_IMAGE_NOT_FOUND`. |
| POST | `/api/products/{id}/images` | Thêm ảnh vào cuối: gửi thẳng nội dung file. Chỉ JPEG, PNG, GIF (nhận theo nội dung), tối đa 5 MB và 40 triệu điểm ảnh, sai thì `INVALID_IMAGE`; sản phẩm đã đủ 10 ảnh thì 409 `TOO_MANY_IMAGES`. Trả 201 kèm thông tin ảnh. Cần `PRODUCT_EDIT`. |
| DELETE | `/api/products/{id}/images/{imageId}` | Xoá ảnh, các ảnh sau dồn lên (xoá ảnh chính thì ảnh kế tiếp thành ảnh chính). Trả 204. Cần `PRODUCT_EDIT`. |
| PUT | `/api/products/{id}/images/order` | Sắp xếp lại: `{"imageIds": [...]}` gồm đúng tất cả mã ảnh hiện có, ảnh đầu tiên thành ảnh chính; danh sách lệch (ảnh vừa bị thêm/xoá ở nơi khác) thì 409 `IMAGE_LIST_CHANGED`. Cần `PRODUCT_EDIT`. |
| GET | `/api/customers?search=&gender=&rank=&ageGroup=&page=&size=` | Tìm khách hàng: mã hoặc số điện thoại **bắt đầu bằng**, hoặc tên **chứa** `search` |
| GET / POST | `/api/customers/{id}`, `/api/customers` | Xem / thêm khách hàng |
| PUT | `/api/customers/{id}` | Sửa thông tin cá nhân (không sửa được điểm) |
| GET / POST / PUT | `/api/brands`, `/api/brands/{id}` | Thương hiệu (`?search=` tìm theo mã, tên, quốc gia) |
| GET / POST / PUT | `/api/suppliers`, `/api/suppliers/{id}` | Nhà cung cấp (`?search=` tìm theo mã, tên, địa chỉ). Thêm/sửa cần quyền `SUPPLIER_EDIT` (vai trò mẫu: cửa hàng trưởng). Từ giai đoạn 4 có thêm `phone`, `email`, `taxCode`, `defaultDiscount` (% chiết khấu sách trên giá bìa), `paymentTermDays` (số ngày nợ, mặc định 30). |

### Giai đoạn 3: Đơn bán, Đổi trả, Hoàn tiền

| Method | Đường dẫn | Mô tả | Vai trò |
|---|---|---|---|
| GET | `/api/bills?orderId=&customer=&employeeId=&from=&to=&minTotal=&maxTotal=&page=&size=` | Hóa đơn đã thanh toán, mới nhất trước. `customer`: mã/SĐT **bắt đầu bằng** hoặc tên **chứa**. `from`, `to` dạng `yyyy-MM-dd`. Lọc theo số tiền khách trả: `minTotal` ≤ tiền < `maxTotal`. Có số đơn đổi trả (đang chờ + đã xác nhận) của mỗi hóa đơn. | Mọi vai trò |
| GET | `/api/bills/{id}` | Hóa đơn đầy đủ để xem/in lại | Mọi vai trò |
| GET | `/api/bills/{id}/returnable` | Hạn đổi trả, số lượng còn được đổi trả và tiền hoàn ước tính của từng sản phẩm | Mọi vai trò |
| POST | `/api/returns/quote` | Tính thử tiền hoàn / tiền khách trả thêm (không lưu) | Quản lí, nhân viên bán hàng |
| POST | `/api/returns` | Lập đơn đổi trả (đang chờ). Chưa đổi kho, điểm, tiền. | Quản lí, nhân viên bán hàng |
| GET | `/api/returns?q=&type=&status=&refundStatus=&from=&to=&page=&size=` | Tìm đơn đổi trả. `q`: mã đơn, mã hóa đơn, SĐT (bắt đầu bằng) hoặc tên khách (chứa) | Mọi vai trò |
| GET | `/api/returns/{id}` | Chi tiết đơn | Mọi vai trò |
| POST | `/api/returns/{id}/approve` | Xác nhận: `{"paymentMethod": "CASH"\|"ATM"}`, bắt buộc khi khách phải trả thêm | Quản lí, nhân viên bán hàng |
| POST | `/api/returns/{id}/reject` | Từ chối | Quản lí, nhân viên bán hàng |
| GET | `/api/refunds?status=PENDING\|REFUNDED&page=&size=` | Khoản chờ hoàn (hạn gần nhất trước, có cờ `overdue`) / đã hoàn | **Chỉ kế toán** |
| POST | `/api/refunds/{id}/complete` | Ghi nhận đã chuyển khoản: `{"reference": "<mã giao dịch>"}` | **Chỉ kế toán** |

Kế toán chỉ được đọc: mọi `POST/PUT/PATCH/DELETE` khác (bán hàng, lưu tạm, đổi trả, danh mục) trả 403. Ngược lại quản lí và nhân viên bán hàng không xem được `/api/refunds`.

### Giai đoạn 4: Nhập hàng, Kho, Công nợ nhà cung cấp

Danh sách chứng từ đều nhận `q` (mã chứng từ), `storeId`, `from`, `to` (`yyyy-MM-dd`), `page`, `size`; mới nhất trước. Không truyền `storeId` thì trả về mọi cửa hàng người gọi có quyền xem loại chứng từ đó; truyền `storeId` của cửa hàng không có quyền xem thì 403 (trước giai đoạn 5: bị lờ đi). Thao tác tác nghiệp (lập, nhận, đếm) chỉ làm ở cửa hàng gốc của người gọi; thao tác duyệt (cân bằng kiểm kê, huỷ phiếu chuyển) làm được ở mọi cửa hàng có quyền.

| Method | Đường dẫn | Mô tả | Vai trò |
|---|---|---|---|
| GET | `/api/stores` | Danh sách cửa hàng | Mọi vai trò |
| GET | `/api/stock/levels?storeId=&q=&kind=&lowOnly=&page=&size=` | Tồn từng sản phẩm ở một cửa hàng (mặc định cửa hàng mình): bán được, hàng lỗi, tồn tối thiểu, đang về, cờ `low` | Mọi vai trò |
| PUT | `/api/stock/levels/{productId}/min-quantity` | Đặt tồn tối thiểu ở cửa hàng mình: `{"minQuantity": 5}` | Cửa hàng trưởng |
| GET | `/api/stock/movements?storeId=&productId=&type=&bucket=&referenceId=&from=&to=` | Thẻ kho: mỗi lần nhập/xuất, chứng từ gốc, tồn sau phát sinh | Mọi vai trò |
| GET | `/api/stock/summary?storeId=&bucket=&from=&to=` | Nhập – xuất – tồn theo kỳ (bắt buộc `from`, `to`), giá trị tồn cuối theo giá vốn | Mọi vai trò |
| GET | `/api/purchase-orders?status=&supplierId=&...` | Đơn đặt hàng | Mọi vai trò |
| GET | `/api/purchase-orders/{id}` | Đơn đầy đủ: dòng hàng (đặt, đã nhận, còn lại) và các phiếu nhập | Mọi vai trò |
| GET | `/api/purchase-orders/suggestions` | Gợi ý đặt hàng: sản phẩm có tồn + đang về ≤ tồn tối thiểu | Cửa hàng trưởng |
| POST / PUT | `/api/purchase-orders`, `/api/purchase-orders/{id}` | Lập / sửa đơn nháp. Mỗi dòng gửi `discountPercent` (sách) hoặc `unitCost`; bỏ trống thì lấy chiết khấu mặc định của NCC (sách) hoặc giá vốn hiện tại | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/place` | Chốt đơn nháp (Đã đặt) | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/cancel` | Huỷ đơn nháp hoặc đơn đã đặt chưa nhận lần nào: `{"reason": "..."}` | Cửa hàng trưởng |
| POST | `/api/purchase-orders/{id}/close` | Đóng đơn đang nhận dở (NCC không giao nốt): `{"reason": "..."}` | Cửa hàng trưởng |
| GET | `/api/goods-receipts?supplierId=&...`, `/api/goods-receipts/{id}` | Phiếu nhập kho | Mọi vai trò |
| POST | `/api/goods-receipts` | Nhận hàng theo đơn: số nhận đạt (≤ số còn lại), số hỏng/thiếu (bắt buộc ghi chú), số hoá đơn NCC. Cộng kho, tính lại giá vốn, ghi công nợ | Cửa hàng trưởng, nhân viên bán hàng |
| GET | `/api/supplier-returns?supplierId=&...`, `/api/supplier-returns/{id}` | Phiếu trả hàng NCC | Cửa hàng trưởng, kế toán |
| POST | `/api/supplier-returns` | Trả hàng NCC từ tồn bán được hoặc hàng lỗi; giá theo lần nhập gần nhất từ NCC đó; trừ công nợ | Cửa hàng trưởng |
| GET | `/api/transfers?status=&...`, `/api/transfers/{id}` | Phiếu chuyển kho (của cửa hàng gửi hoặc nhận) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/transfers` | Lập phiếu = xuất đi ngay từ tồn bán được | Cửa hàng trưởng |
| POST | `/api/transfers/{id}/receive` | Cửa hàng nhận xác nhận số thực nhận (thiếu phải ghi chú) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/transfers/{id}/cancel` | Huỷ khi đang chuyển, hàng về lại cửa hàng gửi | Cửa hàng trưởng |
| GET | `/api/stocktakes?status=&...`, `/api/stocktakes/{id}` | Phiếu kiểm kê | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/stocktakes` | Mở phiếu: `{"kind": "BOOK"}`, `{"productIds": [...]}` hoặc `{}` (toàn bộ). Mỗi cửa hàng một phiếu đang mở | Cửa hàng trưởng |
| PUT | `/api/stocktakes/{id}/counts` | Ghi số đếm và nguyên nhân (lưu nhiều lần; `countedQuantity: null` xoá số đếm) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/stocktakes/{id}/balance` | Cân bằng kho theo phần chênh lệch | Cửa hàng trưởng |
| POST | `/api/stocktakes/{id}/cancel` | Huỷ phiếu đang mở | Cửa hàng trưởng |
| GET / POST | `/api/write-offs`, `/api/write-offs/{id}` | Phiếu xuất huỷ (giá trị theo giá vốn) | Xem: cửa hàng trưởng, kế toán. Lập: cửa hàng trưởng |
| GET | `/api/payables?q=&outstandingOnly=` | Công nợ từng NCC: còn phải trả, quá hạn, hạn gần nhất | Cửa hàng trưởng, kế toán |
| GET | `/api/payables/{supplierId}`, `/api/payables/{supplierId}/transactions?page=&size=` | Công nợ một NCC; sổ chi tiết (nhập +, trả hàng −, thanh toán −) kèm số dư sau mỗi dòng | Cửa hàng trưởng, kế toán |
| POST | `/api/payables/{supplierId}/payments` | Ghi nhận thanh toán: `{"amount", "method": "BANK_TRANSFER"\|"CASH", "reference", "note"}`. Vượt số nợ: 422 `PAYMENT_EXCEEDS_BALANCE` | **Chỉ kế toán** |

### Giai đoạn 5: Nhân viên, Vai trò, Phân quyền

Mô hình, danh sách quyền và chốt chặn: [docs/phan-quyen.md](docs/phan-quyen.md).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/employees?q=&storeId=&active=&page=&size=` | Tra cứu nhân viên: `q` là mã, tên, SĐT; kèm vai trò được phân công. Chỉ trả về nhân viên của cửa hàng có quyền xem | `EMPLOYEE_VIEW` |
| GET | `/api/employees/{id}` | Hồ sơ một nhân viên | `EMPLOYEE_VIEW` tại cửa hàng của nhân viên; ai cũng xem được hồ sơ của mình |
| POST | `/api/employees` | Thêm nhân viên: `{"name", "title", "male", "dateOfBirth", "phoneNumber", "citizenId", "address", "storeId"}`. Mã do server sinh; trả về **mật khẩu tạm** (chỉ một lần). Chưa có vai trò nào | `EMPLOYEE_MANAGE` tại cửa hàng đó |
| PUT | `/api/employees/{id}` | Sửa hồ sơ, đổi cửa hàng gốc, `"active": false` cho thôi việc (đóng mọi phiên của người đó) | `EMPLOYEE_MANAGE` |
| POST | `/api/employees/{id}/reset-password` | Đặt lại mật khẩu tạm, đóng mọi phiên của người đó | `EMPLOYEE_MANAGE` |
| GET | `/api/employees/{id}/access` | Phân công, quyền lẻ và quyền thực tế (theo từng cửa hàng) | `ACCESS_ASSIGN`; ai cũng xem được của mình |
| PUT | `/api/employees/{id}/access` | Thay toàn bộ phân công và quyền lẻ: `{"assignments": [{"roleId", "storeId"}], "overrides": [{"permission", "storeId", "grant"}]}`. `storeId: null` = toàn chuỗi | `ACCESS_ASSIGN` tại các cửa hàng bị đổi |
| GET | `/api/roles`, `/api/roles/{id}` | Vai trò, quyền của vai trò, số người đang được phân công | `ROLE_MANAGE` hoặc `ACCESS_ASSIGN` |
| POST / PUT | `/api/roles`, `/api/roles/{id}` | Thêm / sửa vai trò: `{"name", "description", "permissions": [...]}` | `ROLE_MANAGE` |
| DELETE | `/api/roles/{id}` | Xoá vai trò không còn ai được phân công | `ROLE_MANAGE` |
| GET | `/api/access-audit?employeeId=&roleId=&action=&from=&to=&page=&size=` | Nhật ký phân quyền: ai đổi gì của ai, lúc nào, nội dung thay đổi | `ROLE_MANAGE` |

Thao tác trên nhân viên B (sửa, đặt lại mật khẩu, phân quyền) còn cần người gọi **có mọi quyền B đang có**. Mã lỗi riêng: `SELF_ACCESS_CHANGE` (tự đổi quyền, cửa hàng gốc, trạng thái của mình), `EMPLOYEE_OUTRANKS` (B có quyền vượt người gọi), `PERMISSION_NOT_HELD` (giao quyền mình không có), `LAST_ADMIN`, `ADMIN_ROLE_LOCKED`, `ROLE_NAME_TAKEN`, `ROLE_IN_USE`.

### Giai đoạn 6: Khuyến mãi

Nghiệp vụ: [docs/nghiep-vu-khuyen-mai.md](docs/nghiep-vu-khuyen-mai.md).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/promotions?q=&kind=PRODUCT\|ORDER&status=&storeId=&page=&size=` | Danh sách chương trình, mới nhất trước. `q`: mã **bắt đầu bằng** hoặc tên **chứa**. `status`: `DRAFT`, `SCHEDULED`, `RUNNING`, `ENDED`, `STOPPED` (sắp diễn ra, đang diễn ra, đã kết thúc suy ra từ ngày). `storeId`: chương trình áp dụng tại cửa hàng đó (gồm toàn chuỗi). Kèm cửa hàng áp dụng, số sản phẩm | Mọi nhân viên |
| GET | `/api/promotions/{id}` | Chi tiết: sản phẩm (giá bán, giá sau giảm, giá vốn), cửa hàng, cảnh báo (`OVERLAP` trùng chương trình khác, `BELOW_COST` thấp hơn giá vốn), lịch sử thao tác, người và lí do dừng | Mọi nhân viên |
| POST | `/api/promotions` | Tạo chương trình **nháp**: `{"name", "description", "kind", "discountType": "PERCENT"\|"PRICE"\|"FIXED_PRICE", "discount", "maxDiscount", "minSubtotal", "membersOnly", "minimumRank", "excludeDiscountedItems", "allowReturns", "startedDate", "endedDate", "storeIds": [], "productIds": []}`. `storeIds` rỗng = toàn chuỗi. Đồng giá chỉ cho khuyến mãi sản phẩm; `maxDiscount` chỉ với giảm %. Mã do server sinh | `PROMOTION_MANAGE` tại mọi cửa hàng áp dụng |
| PUT | `/api/promotions/{id}` | Sửa (cùng nội dung). Nháp, sắp diễn ra: sửa mọi thứ trừ loại. Đang diễn ra: chỉ tên, mô tả, ngày kết thúc (≥ hôm nay), "Cho đổi trả"; đổi trường khác: 409 `PROMOTION_NOT_EDITABLE` kèm `fields`. Đã kết thúc, đã dừng: 409 | `PROMOTION_MANAGE` tại cửa hàng cũ và mới |
| POST | `/api/promotions/{id}/activate` | Kích hoạt nháp (khuyến mãi sản phẩm phải có sản phẩm) | `PROMOTION_MANAGE` |
| POST | `/api/promotions/{id}/stop` | Dừng ngay chương trình sắp diễn ra, đang diễn ra: `{"reason"}`. Hoá đơn tính tiền sau đó không còn được giảm | `PROMOTION_MANAGE` |
| DELETE | `/api/promotions/{id}` | Xoá chương trình **nháp** | `PROMOTION_MANAGE` |
| GET | `/api/products?...&publisher=&brandId=` | Tìm sản phẩm thêm `publisher` (nhà xuất bản **chứa**) và `brandId`, để thêm sản phẩm theo nhóm vào chương trình | Mọi nhân viên |

Thay đổi ở API đã có:
- `/api/sales/quote`, `/api/sales/checkout`: chỉ tính chương trình đang chạy **tại cửa hàng của người bán**. Mỗi dòng có `promotionId`, `promotionName`, `returnable`; kết quả có `promotionHints` (khuyến mãi hoá đơn sắp đạt: còn thiếu bao nhiêu, sẽ được giảm bao nhiêu). Chỉ định khuyến mãi hoá đơn không áp dụng được: 422 `PROMOTION_NOT_APPLICABLE`.
- `/api/bills/{id}`: dòng có `promotionName`, `returnable`. `/api/bills/{id}/returnable`: dòng có `promotionName`, `defectExchangeOnly`.
- `/api/returns`, `/api/returns/quote`: trả dòng không cho đổi trả: 422 `PROMOTION_ITEM_NOT_RETURNABLE`, trừ khi là đổi hàng lỗi 1-1 (loại `EXCHANGE`, hàng đổi đúng sản phẩm đó, đúng số lượng, `restockQuantity` = 0).

### Giai đoạn 7: Ca thu ngân, Quỹ tiền mặt, Phiên đăng nhập

Nghiệp vụ: [docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md). Số đếm gửi theo mệnh giá: `"counts": [{"denomination": 500000, "quantity": 2}]` (mệnh giá trong `Denominations`, không trùng). Người xác nhận tại quầy: `{"employeeId", "password"}` của chính họ, là nhân viên khác, đang làm việc, cùng cửa hàng.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/registers?storeId=` | Quầy của cửa hàng (mặc định cửa hàng gốc), kèm ca đang mở | Thu ngân ở cửa hàng gốc (`SALE_CREATE`), hoặc `CASH_VIEW` / `CASH_MANAGE` tại cửa hàng |
| POST / PUT | `/api/registers`, `/api/registers/{id}` | Thêm / sửa quầy: `{"storeId", "name", "active"}`. Mã `<cửa hàng>-Q<số>`; không đổi được cửa hàng; không ngừng dùng quầy đang mở ca | `CASH_MANAGE` |
| GET | `/api/registers/{id}/session` | Ca đang mở của quầy (404 `CASH_SESSION_NOT_FOUND` nếu chưa mở) | Như danh sách quầy |
| GET / PUT | `/api/cash-settings/{storeId}` | Cài đặt quỹ: `{"openingFloat", "varianceTolerance"}` (tiền lẻ để lại đầu ca, ngưỡng chênh lệch) | Xem như danh sách quầy; sửa cần `CASH_MANAGE` |
| POST | `/api/cash-sessions` | Mở ca: `{"registerId", "counts", "note"}`. Chỉ ở cửa hàng gốc; quầy đã có ca: 409 `CASH_SESSION_ALREADY_OPEN`; ngày đã kết toán: 409 `DAY_ALREADY_CLOSED` | `SALE_CREATE` |
| GET | `/api/cash-sessions?storeId=&registerId=&status=OPEN\|CLOSED&pendingReview=&from=&to=&page=&size=` | Danh sách ca, mới nhất trước; `pendingReview=true`: ca chênh lệch vượt ngưỡng chờ quản lý xác nhận | `CASH_VIEW` |
| GET | `/api/cash-sessions/{id}` | Chi tiết: số đếm đầu ca, kết ca, nộp giữa ca, tiền thu theo phương thức, tiền phải có, chênh lệch. Thu ngân đang giữ ca (không có `CASH_VIEW`) nhận bản **đếm mù** (`blind: true`, không có số hệ thống) | `CASH_VIEW`; người trong ca |
| POST | `/api/cash-sessions/{id}/drops` | Nộp tiền giữa ca: `{"counts", "note", "approver"}`; người xác nhận cần `CASH_MANAGE` | Thu ngân của cửa hàng hoặc `CASH_MANAGE` |
| POST | `/api/cash-sessions/{id}/close` | Kết ca: `{"counts", "keptFloat", "note", "witness"}`. Trả về đủ tiền phải có, chênh lệch. Người không mở ca kết là **kết hộ** (cần `CASH_MANAGE`) | Người mở ca hoặc `CASH_MANAGE` |
| PUT | `/api/cash-sessions/{id}/explanation` | Ghi lí do chênh lệch: `{"note"}` (trước khi kết toán ngày) | Người trong ca hoặc `CASH_MANAGE` |
| POST | `/api/cash-sessions/{id}/review` | Quản lý xác nhận chênh lệch vượt ngưỡng: `{"note"}`. Cần có lí do trước; không tự xác nhận ca mình mở | `CASH_MANAGE` |
| GET | `/api/day-closes/preview?storeId=&date=` | Số liệu ngày trước khi chốt: tiền thu theo phương thức, tổng chênh lệch, tiền mặt phải nộp, các ca, `blockers` (lí do chưa chốt được) | `CASH_VIEW` |
| POST | `/api/day-closes` | Kết toán ngày: `{"storeId", "businessDate", "atmSettlement", "note"}`. Còn vướng: 409 `DAY_CLOSE_BLOCKED` kèm `blockers`; đã chốt: 409 `DAY_ALREADY_CLOSED` | `CASH_MANAGE` |
| GET | `/api/day-closes?storeId=&from=&to=&page=&size=`, `/api/day-closes/{id}` | Phiếu kết toán ngày | `CASH_VIEW` |
| GET | `/api/legacy/cash-counts`, `/api/legacy/accounting-vouchers` (`?from=&to=&page=&size=`, `/{id}`) | Phiếu kiểm tiền `KTI…`, phiếu kết toán `KTO…` của hệ thống cũ, chỉ xem | `CASH_VIEW` |
| GET | `/api/sessions?storeId=&employeeId=&from=&to=&openOnly=&page=&size=` | Phiên đăng nhập: cửa hàng, địa chỉ máy, cách kết thúc (`LOGOUT`, `REPLACED`, `ENDED_BY_MANAGER`, `ACCOUNT_CHANGED`, `EXPIRED`) | `SHIFT_VIEW` |
| POST | `/api/sessions/{id}/end` | Đăng xuất từ xa một phiên đang mở (không phải phiên của mình) | `EMPLOYEE_MANAGE` tại cửa hàng của người đó, và có mọi quyền người đó có |

Thay đổi ở API đã có:
- `/api/sales/checkout`: thêm `registerId` (quầy của máy). Mọi hoá đơn (tiền mặt và ATM) phải thanh toán trong ca đang mở của quầy: chưa mở ca: 409 `CASH_SESSION_REQUIRED`; không gửi quầy mà cửa hàng có nhiều quầy đang mở ca: 422 `REGISTER_REQUIRED`. Hoá đơn ghi cửa hàng và ca.
- `/api/returns/{id}/approve`: thêm `registerId`; đơn khách trả thêm tiền cần ca đang mở như thanh toán. Đơn đổi trả ghi cửa hàng lập đơn.
- `/api/auth/login`: ghi cửa hàng gốc và địa chỉ máy. Phiên có token đã hết hạn được đóng là "Hết hạn" nên không còn báo "đang đăng nhập ở máy khác"; đăng nhập đè đóng phiên cũ là `REPLACED`.

### Giai đoạn 8: Thống kê

Nghiệp vụ: [docs/nghiep-vu-thong-ke.md](docs/nghiep-vu-thong-ke.md). Mọi đường dẫn chỉ đọc, cần `REPORT_VIEW`. Tham số chung: `storeId` (bỏ trống = mọi cửa hàng được xem; có `REPORT_VIEW` ở mọi cửa hàng thì là "Toàn chuỗi", gồm cả hoá đơn cũ không rõ cửa hàng), `from`, `to` (ngày `yyyy-MM-dd`, gồm cả hai đầu, tối đa 366 ngày, phần sau hôm nay bị cắt). Sai kỳ: 400 `VALIDATION_FAILED`; cửa hàng không có quyền: 403 `ACCESS_DENIED`. Không có `REPORT_PROFIT_VIEW` ở mọi cửa hàng trong phạm vi thì các trường giá vốn, lợi nhuận, giá trị tồn là `null`.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| GET | `/api/reports/sales?storeId=&from=&to=&compare=NONE\|PREVIOUS_PERIOD\|PREVIOUS_YEAR&grouping=DAY\|WEEK\|MONTH` | Doanh thu: tổng (tiền hàng, giảm giá sản phẩm, giảm giá hoá đơn, doanh số, hàng trả, hàng giao khi đổi, doanh số thuần, VAT, **doanh thu thuần chưa VAT**, giá vốn, lợi nhuận gộp), chuỗi theo ngày / tuần / tháng, kỳ so sánh, theo cửa hàng, theo thuế suất, theo phương thức thanh toán |
| GET | `/api/reports/documents?storeId=&from=&to=` | Hoá đơn và đơn đổi trả tạo nên số liệu, mới nhất trước, tối đa 1.000 dòng (`truncated`) |
| GET | `/api/reports/products?storeId=&from=&to=` | Theo sản phẩm: bán, trả, thực bán, doanh số thuần, doanh thu thuần, giá vốn, lợi nhuận gộp, tồn hiện tại |
| GET | `/api/reports/slow-movers?storeId=&days=90` | Hàng còn tồn mà không bán được trong `days` ngày (1–3650), bỏ qua hàng mới nhập trong khoảng đó |
| GET | `/api/reports/promotions?storeId=&from=&to=` | Theo chương trình: số hoá đơn, số lượng, tiền giảm, doanh số; hoá đơn có và không có khuyến mãi |
| GET | `/api/reports/customers?storeId=&from=&to=&compare=` | Khách thành viên: khách mua, khách mới (hoá đơn đầu tiên trong cả chuỗi nằm trong kỳ), khách quay lại, mua từ hai lần; theo hạng, giới tính và nhóm tuổi; 20 khách mua nhiều nhất (số điện thoại che giữa) |
| GET | `/api/reports/employees?storeId=&from=&to=` | Người bán: ngày có bán, số hoá đơn, doanh số, giảm giá, hàng trả (tính cho người bán hoá đơn gốc), doanh thu thuần, lợi nhuận gộp. Ca thu ngân (số ca, thừa, thiếu, vượt ngưỡng) chỉ có khi có thêm `CASH_VIEW` ở mọi cửa hàng trong phạm vi |

Quy ước tính: hoá đơn tính vào ngày thanh toán, tại cửa hàng của hoá đơn; đơn đổi trả tính vào ngày xác nhận, tại cửa hàng nhận lại hàng, giá vốn hoàn đúng giá vốn lúc bán. Doanh thu thuần chưa VAT = doanh số thuần − VAT tách theo thuế suất của từng dòng.

### Giai đoạn 9: Nhập sản phẩm từ Excel

Nghiệp vụ: [docs/nghiep-vu-nhap-san-pham-excel.md](docs/nghiep-vu-nhap-san-pham-excel.md). Luồng ba bước: tải file lên để kiểm tra (chưa ghi gì vào danh mục), xem trước, rồi ghi các dòng hợp lệ. Chỉ thêm mới, không sửa sản phẩm có sẵn.

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/product-imports/template` | File mẫu `.xlsx`: sheet hướng dẫn, `Sach`, `VanPhongPham`, danh sách chọn (thể loại, nguồn gốc, thương hiệu...) | `PRODUCT_IMPORT` |
| POST | `/api/product-imports` | Tải file lên (multipart, trường `file`): chỉ `.xlsx`, tối đa 50 MB (quá thì 413 `FILE_TOO_LARGE`), 1.000 dòng. File không đọc được, sai mẫu: 422 `IMPORT_FILE_INVALID`. Trả 201 kèm kết quả kiểm tra từng dòng: `OK`, `WARNING`, `ERROR`, `SKIPPED` (trùng ISBN, mã vạch với sản phẩm có sẵn: "Đã có SPxxxx"), lỗi và cảnh báo theo cột, số ảnh hợp lệ | `PRODUCT_IMPORT` |
| GET | `/api/product-imports/{id}` | Xem lại kết quả kiểm tra, sau khi ghi thì kết quả ghi (`CREATED` kèm mã sản phẩm, `FAILED` kèm lí do). Không có: 404 `IMPORT_NOT_FOUND` | Người tải lên hoặc `PRODUCT_IMPORT` |
| GET | `/api/product-imports/{id}/rows/{sheet}/{row}/images/{n}?size=` | Ảnh thứ `n` (0 là ảnh chính) của một dòng; `size` là cạnh dài tối đa, mặc định 160, 0 là ảnh đã kiểm tra | Như trên |
| POST | `/api/product-imports/{id}/commit` | Ghi các dòng `OK`, `WARNING`; mỗi dòng một giao dịch, dòng lỗi lúc ghi không làm hỏng dòng khác. Ghi lần hai: 409 `IMPORT_ALREADY_COMMITTED`; đã huỷ, hết hạn: 409 `IMPORT_NOT_COMMITTABLE` | `PRODUCT_IMPORT`, chỉ người đã tải file lên |
| GET | `/api/product-imports/{id}/errors.xlsx` | File lỗi: các dòng lỗi (lúc kiểm tra và lúc ghi) kèm ảnh và cột "Lỗi", sửa xong tải lên lại được | Người tải lên hoặc `PRODUCT_IMPORT` |
| DELETE | `/api/product-imports/{id}` | Huỷ lần tải lên chưa ghi (trạng thái `CANCELLED`, xoá ảnh tạm). Trả 204 | `PRODUCT_IMPORT`, chỉ người đã tải file lên |
| GET | `/api/products/lookup?code=` | Tìm một sản phẩm theo mã sản phẩm, ISBN (cả ISBN-10) hoặc mã vạch, dùng khi quét ở quầy. Không có: 404 `PRODUCT_NOT_FOUND` | Mọi nhân viên |

Thay đổi ở API đã có:
- `/api/products`: sản phẩm có thêm `isbn`, `barcode`; thêm, sửa gửi được hai trường này (ISBN-10 tự đổi sang 13; mã vạch 8, 12, 13 hoặc 14 chữ số đúng số kiểm tra; không trùng, sai thì 400 `VALIDATION_FAILED` kèm `errors.isbn`, `errors.barcode`). Tham số `id` khớp cả ISBN và mã vạch.

### Giai đoạn 10: Voucher

Nghiệp vụ: [docs/nghiep-vu-voucher.md](docs/nghiep-vu-voucher.md). Mã gửi lên ở dạng nào cũng được (chữ thường, có gạch nối, có khoảng trắng); server chuẩn hoá (chữ hoa, bỏ gạch nối và khoảng trắng) và trả về dạng hiển thị `TET26-K7QM-8XPA-R`. Thao tác trên một đợt cần quyền tại **mọi** cửa hàng của đợt (đợt toàn chuỗi: mọi cửa hàng).

| Method | Đường dẫn | Mô tả | Quyền |
|---|---|---|---|
| GET | `/api/voucher-batches?q=&status=DRAFT\|ACTIVE\|ENDED\|STOPPED&storeId=&page=&size=` | Danh sách đợt, mới nhất trước, kèm số mã theo trạng thái. `ENDED` (hết hạn) suy ra từ ngày kết thúc | `VOUCHER_MANAGE` hoặc `VOUCHER_EXPORT` |
| POST | `/api/voucher-batches` | Tạo đợt **nháp**: `{"name", "description", "prefix", "discountType": "PERCENT"\|"PRICE", "discount", "maxDiscount", "minSubtotal", "membersOnly", "minimumRank", "combineWithOrderPromotion", "excludeDiscountedItems", "customerBound", "startDate", "endDate", "validDays", "storeIds": []}`. Phải có `endDate` hoặc `validDays`; `maxDiscount` chỉ với giảm %; tiền tố tối đa 6 kí tự trong bảng 31 kí tự, không bắt đầu bằng `SP` + chữ số. Mã `VC` + ngày + số thứ tự | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/warnings` | Cảnh báo `DEEP_DISCOUNT` trước khi lưu (giảm trên 50%, giảm tiền lớn hơn nửa đơn tối thiểu, dùng chung khuyến mãi hoá đơn) | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}` | Chi tiết: điều kiện, cửa hàng, số mã, điều kiện in trên phiếu (`terms`), cảnh báo, `manageable`/`exportable` cho người xem | Như danh sách, tại một cửa hàng của đợt |
| PUT | `/api/voucher-batches/{id}` | Sửa. Nháp: mọi thứ (tiền tố không đổi khi đã có mã). Đang chạy, hết hạn: chỉ tên, mô tả, ngày kết thúc; đổi trường khác: 409 `VOUCHER_BATCH_NOT_EDITABLE` kèm `fields`. Đã dừng: 409 | `VOUCHER_MANAGE` |
| DELETE | `/api/voucher-batches/{id}` | Xoá đợt **nháp** (cả mã của nó) | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/activate`, `/stop` | Kích hoạt nháp; dừng ngay (`{"reason"}`), mọi mã chưa dùng hết hiệu lực | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}/events?page=&size=` | Lịch sử đợt, mới nhất trước | Như chi tiết |
| GET | `/api/voucher-batches/{id}/codes?status=NEW\|ISSUED\|USED\|EXPIRED\|CANCELLED&q=&page=&size=` | Mã của đợt (`q`: một phần mã). Mã bị che (`TET26-****-**PA-R`) nếu người xem không có `VOUCHER_EXPORT` tại mọi cửa hàng của đợt | Như chi tiết |
| POST | `/api/voucher-batches/{id}/codes/generate` | Sinh mã: `{"quantity"}` (1–10.000 mỗi lần, tối đa 100.000 mã mỗi đợt). Chỉ nháp hoặc đang chạy | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/import` | Nhập mã đối tác: `{"codes": []}` (chữ, số, dài 4–20). Cả danh sách hoặc không gì: sai thì 400 `VALIDATION_FAILED` kèm `errors["codes[i]"]` (sai định dạng, trùng trong danh sách, đã có) | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/issue` | Phát hành (đợt đang chạy): `{"all": true}` \| `{"codeIds": []}` \| `{"fromCode", "toCode"}` \| `{"customerId"}` (lấy một mã chưa phát hành, bắt buộc với đợt gắn khách), kèm `note`. Hạn mã = giao của khoảng ngày đợt và N ngày từ hôm nay; rỗng thì 409. Không còn mã: 409 `VOUCHER_NO_CODE_AVAILABLE` | `VOUCHER_MANAGE` |
| POST | `/api/voucher-batches/{id}/codes/cancel` | Huỷ mã chưa phát hành, đã phát hành: `{"codeIds": []}` hoặc `{"fromCode", "toCode"}`, kèm `reason` | `VOUCHER_MANAGE` |
| GET | `/api/voucher-batches/{id}/codes/export` | Toàn bộ mã (không che) và điều kiện in phiếu; ghi nhật ký `EXPORTED` | `VOUCHER_EXPORT` tại mọi cửa hàng của đợt |
| GET | `/api/voucher-codes/{code}` | Tra mã: trạng thái, các lần dùng, toàn bộ lịch sử. Sai định dạng hoặc không có: 404 `VOUCHER_CODE_NOT_FOUND` | `VOUCHER_MANAGE`, xem được đợt của mã |
| GET | `/api/voucher-entry-locks?storeId=` | Nhân viên có lần nhập sai đang tính, người bị khoá trước | `VOUCHER_MANAGE` |
| POST | `/api/voucher-codes/unlock` | Mở khoá ô voucher: `{"employeeId"}` | `VOUCHER_MANAGE` tại cửa hàng gốc của nhân viên và nơi đã nhập sai |
| GET | `/api/reports/vouchers?storeId=&from=&to=` | Theo đợt: số mã đã tạo, đã phát hành, đã dùng, hết hạn chưa dùng, đã huỷ, tỉ lệ dùng, tiền giảm, doanh số hoá đơn có mã; đơn trung bình có và không có mã; tiền giảm theo thuế suất. Tham số như mục Giai đoạn 8 | `REPORT_VIEW` |

Thay đổi ở API đã có:
- `/api/sales/quote`, `/api/sales/checkout`: thêm `voucherCode` (bỏ trống = không dùng mã). Kết quả có `voucher` (mã, đợt, tiền giảm, có dùng chung khuyến mãi hoá đơn không), `betterPromotion` (khuyến mãi tự động giảm nhiều hơn mã, để gợi ý bỏ mã), mỗi dòng có `voucherDiscount`. Mã không dùng được: 422 `VOUCHER_NOT_APPLICABLE` kèm `errors.reason` (`NOT_FOUND`, `USED`, `EXPIRED`, `MIN_SUBTOTAL`...) và lí do trong `detail`; nhập sai quá nhiều: 429 `VOUCHER_ENTRY_LOCKED` kèm `errors.lockedUntil`. Hai quầy thanh toán cùng một mã: một quầy được, quầy kia nhận 422 lí do `USED`.
- `/api/sales/drafts`: thêm `voucherCode` (chỉ kiểm tra định dạng, sai thì 400 `errors.voucherCode`; không giữ chỗ mã).
- `/api/bills`, `/api/bills/{id}`: thêm `voucherCode`, `voucherDiscount`; giảm giá hoá đơn (`orderDiscount`) không gồm voucher.
- `/api/reports/sales`: thêm `voucherDiscount`; giảm giá hoá đơn ở đây và ở `/api/reports/promotions` không gồm voucher.

Lỗi trả về theo chuẩn Problem Details (RFC 9457), kèm `code` (xem `ApiErrorCode`) và thông báo tiếng Việt trong `detail`.

## Thay đổi so với hệ thống cũ (giai đoạn 1)

### Kiến trúc

- Client không còn tự tính tiền hay ghi trực tiếp đối tượng Hibernate qua RMI. Server tính lại mọi con số khi thanh toán, nên số tiền thu không thể bị sửa từ phía client.
- Phân quyền được kiểm tra trên server (JWT có vai trò; từ giai đoạn 5 quyền đọc từ CSDL, xem phần giai đoạn 5). Menu ở client chỉ để hiển thị.
- Mỗi request là một giao dịch. Trừ kho dùng câu lệnh có điều kiện (`inventory >= số lượng`). Gặp trùng mã hoặc deadlock thì tự thử lại.
- Mật khẩu: tài khoản cũ (MD5) vẫn đăng nhập được và được tự nâng lên **bcrypt** ở lần đăng nhập đầu tiên.
- Bỏ thư viện `jnativehook`. Phím tắt và máy quét mã vạch giờ chỉ được bắt khi màn hình Bán hàng đang mở và cửa sổ ứng dụng đang được chọn.

### Lỗi đã sửa (cách kiểm tra)

| # | Lỗi cũ | Cách kiểm tra |
|---|---|---|
| 1 | Gõ tay số tiền khách đưa không được ghi nhận (chỉ nhận tiền từ các nút gợi ý) | Gõ số tiền vào ô "Tiền khách đưa": ô "Tiền thừa" cập nhật ngay, thanh toán được |
| 2 | Máy không có máy in: sau khi đơn đã lưu, bước in ném lỗi nên giỏ hàng vẫn còn, dễ bán trùng | Đơn đã lưu thì màn hình luôn được làm mới; lỗi xuất PDF chỉ hiện cảnh báo riêng |
| 3 | Mở đơn lưu tạm lấy nhầm khách hàng của đơn đang trống | Lưu tạm đơn của khách A, mở lại: khách hiển thị là A |
| 4 | Thanh toán ATM ghi tiền khách đưa bằng tổng tiền **trước** khuyến mãi | Thanh toán ATM đơn có khuyến mãi: `moneyGiven` bằng số phải trả |
| 5 | Giới hạn 5 đơn tạm tính chung cho cả hệ thống | Mỗi nhân viên được 5 đơn tạm |
| 6 | Mã hóa đơn chỉ đọc 2 chữ số cuối: từ đơn thứ 101 trong ngày bị trùng mã | Đã có test với mã `...0099`, đơn tiếp theo là `...0100` |
| 7 | Hai quầy cùng bán sản phẩm sắp hết có thể làm tồn kho âm | Test bán đồng thời: chỉ đúng số lượng còn trong kho được bán |
| 8 | Khuyến mãi giảm theo số tiền lớn hơn giá trị đơn làm tổng tiền âm | Mức giảm luôn được giới hạn trong khoảng [0, giá trị được giảm] |
| 9 | Đổi mật khẩu đọc mã nhân viên từ ô của form đăng nhập | Đổi mật khẩu chỉ dùng ô "Tài khoản" của form đổi mật khẩu |
| 10 | Có thể vào chức năng bị cấm qua menu thu gọn | Thu gọn menu rồi bấm chức năng bị khóa: hiện thông báo không có quyền |
| 11 | Bấm "Lựa chọn" khi chưa chọn khuyến mãi nào thì văng lỗi | Hiện thông báo "Vui lòng chọn khuyến mãi muốn áp dụng" |
| 12 | Hộp thoại xác nhận hủy hiện "Bạn có muốn hủy hóa đơn null" | Hiện đúng mã đơn tạm, hoặc "hóa đơn hiện tại" với đơn mới |
| 13 | Tài khoản và mật khẩu thật được điền sẵn trong mã nguồn màn hình đăng nhập | Ô đăng nhập để trống; Enter để đăng nhập |
| 14 | `data.sql` ghi sai tên cột `acountingVoucherID` nên nạp dữ liệu hóa đơn bị lỗi | Nạp `data.sql` vào CSDL trống thành công |
| 15 | Hóa đơn PDF luôn ghi đè một file `resources/temp/lastOrder.pdf`, địa chỉ cửa hàng bị ghi cứng | Mỗi đơn một file theo mã hóa đơn; địa chỉ theo cửa hàng của nhân viên |

### Hành vi cần lưu ý

- **Đăng nhập trùng:** khi tài khoản đang mở ca ở máy khác, client hỏi có muốn đăng nhập tại đây không. Máy kia sẽ nhận thông báo hết phiên ở thao tác kế tiếp.
- **Khuyến mãi hóa đơn:** sau mỗi lần thay đổi giỏ hàng, hệ thống tự chọn lại khuyến mãi tốt nhất (như bản cũ). Ngày kết thúc khuyến mãi được tính **bao gồm** cả ngày đó.
- **Đơn lưu tạm:** dùng chung trong một cửa hàng, cửa hàng khác không nhìn thấy. Đơn tạm quá 24 giờ tự bị xóa. Nút "Xóa toàn bộ" chỉ xóa đơn tạm do chính mình tạo.
- **Hóa đơn PDF:** mỗi đơn một file trong thư mục tạm của hệ điều hành (`<tmp>/omega-book/orders/`) và được mở bằng trình xem PDF mặc định để in. Bản cũ có gọi lệnh in nhưng tìm máy in theo tên giữ chỗ `"Your printer name"`, nên thực tế chưa bao giờ in được (luôn báo "Không tìm thấy máy in"). Giai đoạn này chưa thêm in trực tiếp.
- **Mật khẩu đã nâng lên bcrypt** không dùng được để đăng nhập ở client RMI cũ. Client mới đã đăng nhập qua REST nên không bị ảnh hưởng.

## Thay đổi so với hệ thống cũ (giai đoạn 2)

### Lỗi đã sửa (cách kiểm tra)

| # | Lỗi cũ | Cách kiểm tra |
|---|---|---|
| 1 | Sách ngoại văn bị tính giá với hệ số 1.4 thay vì 1.6: hàm tính giá chạy trong constructor, trước khi biết nguồn gốc sách | Thêm sách "Ngoài nước", giá nhập 100.000, VAT 10: giá bán 176.000 (bản cũ ra 154.000) |
| 2 | Mã sản phẩm, thương hiệu, nhà cung cấp chỉ đọc 2 chữ số cuối: từ bản ghi thứ 101 bị trùng mã | Có test: sau `SP12010100` là `SP12010101`, sau `TH0123` là `TH0124` |
| 3 | Thêm sản phẩm đầu tiên của một danh mục chưa có sản phẩm nào thì lỗi | Thêm vào danh mục trống: mã kết thúc bằng `0000` |
| 4 | Không thêm được thương hiệu nào: câu SQL `select top 1` đặt trong HQL nên luôn lỗi, mã sinh ra là `TH`. Nhà cung cấp bị lưu với mã `NCC` rồi trùng khóa. Lỗi không được báo ra màn hình. | Thêm thương hiệu, nhà cung cấp: mã `TH0004`, `NCC0004`... Lỗi hiện thông báo. |
| 5 | Bấm "Thêm" sản phẩm khi chưa chọn dòng nào thì văng lỗi; khi đang chọn một dòng thì sản phẩm mới bị chép ảnh của dòng đó | Thêm khi chưa chọn dòng: thành công. Sản phẩm mới chỉ có ảnh nếu vừa chọn ảnh. |
| 6 | Ô ngôn ngữ luôn hiện "Tiếng Anh" (hoặc "Tiếng Việt") chứ không theo dữ liệu | Hiện đúng ngôn ngữ đã lưu |
| 7 | Chọn sách không hiện "Tóm tắt", bấm "Cập nhật" thì tóm tắt bị ghi đè bằng nội dung đang có trong ô | Tóm tắt hiện đúng và được giữ khi sửa |
| 8 | Sửa sản phẩm ghi đè số tồn kho: hàng vừa bán ở quầy khác trong lúc đang sửa bị "hoàn" lại | Xem "Hành vi cần lưu ý" |
| 9 | Mở màn hình Sản phẩm, form thêm mới không hiện phần thông tin sách cho đến khi đổi loại sản phẩm | Bấm "Xóa trắng": hiện ngay phần thông tin sách |
| 10 | Tìm kiếm/lọc sản phẩm tắt phân trang; bấm làm mới thì số trang biến mất | Kết quả tìm/lọc vẫn phân trang; số trang luôn hiện |
| 11 | Xuất Excel sản phẩm: dữ liệu ghi đè dòng tên cột; file sách có tiêu đề "Danh sách khách hàng"; chọn danh mục "Tất cả" thì file rỗng; cột "Chiết khấu" thực ra chứa VAT; chọn lại loại "Tất cả" thì ô loại bị khóa luôn | Mở file vừa xuất. Có test đọc lại file. |
| 12 | Lọc khách hàng theo độ tuổi bị chồng nhau (18 tuổi thuộc cả hai nhóm đầu, 40 tuổi thuộc cả hai nhóm sau), tuổi tính bằng số ngày / 365 | Các nhóm không chồng nhau, tuổi tính theo ngày sinh. Có test đúng ngày tròn 18 và 41 tuổi. |
| 13 | Tìm khách hàng theo số điện thoại không có kết quả thì văng lỗi | Tìm theo mã, số điện thoại hoặc tên; không có kết quả thì báo |
| 14 | Sửa khách hàng không kiểm tra trùng số điện thoại, lỗi không được báo ra màn hình, và gửi kèm điểm (ghi đè điểm vừa tích ở quầy) | Đổi sang số đã có: báo lỗi. Điểm không bao giờ bị sửa từ màn hình này. |
| 15 | "Xóa trắng" đặt ngày sinh là hôm nay: quên nhập ngày sinh thì khách hàng thành trẻ sơ sinh | Ngày sinh để trống, bắt buộc nhập, không chọn được ngày tương lai |
| 16 | Xuất Excel khách hàng: ngày sinh dạng `Wed Jan 01 00:00:00 ICT 1992`, tên file bị thêm `.xlsx` hai lần | Ngày là ô ngày thật (dd/MM/yyyy); đuôi `.xlsx` chỉ thêm khi thiếu |
| 17 | Thương hiệu: sắp xếp bảng theo cột rồi chọn dòng thì mở nhầm bản ghi | Sắp xếp rồi chọn: đúng bản ghi |
| 18 | Thương hiệu, nhà cung cấp chỉ tìm được theo đúng mã; cột quốc gia có tên "Thành phố"; tiêu đề khung chép nhầm từ màn hình khác | Tìm theo một phần mã, tên, quốc gia/địa chỉ |
| 19 | Nhân viên bán hàng chỉ bị chặn quản lí nhà cung cấp ở menu | Server trả 403 khi nhân viên bán hàng thêm/sửa nhà cung cấp |
| 20 | Màu sắc văn phòng phẩm mất dấu tiếng Việt khi lưu (cột `varchar`) | Migration V2. Dữ liệu đã hỏng cần sửa tay (xem phần CSDL). |

### Hành vi cần lưu ý

- *(Thay bằng giai đoạn 4: giá bán nhập tay, sách theo giá bìa.)* **Giá bán do server tính** từ giá nhập, VAT và loại sản phẩm, và chỉ tính lại khi giá nhập, VAT hoặc nguồn gốc sách thay đổi. Vì vậy **29 sách ngoại văn trong dữ liệu cũ vẫn giữ giá theo hệ số 1.4** cho tới khi được sửa một trong ba trường đó. Muốn đồng loạt tính lại thì xem lại rồi chạy:

  ```sql
  UPDATE Product SET price = ROUND((costPrice * 1.6 * (1 + VAT / 100.0))::numeric, 0)
  WHERE productType = 'Book' AND bookOrigin = 1;
  ```

- **Không đổi được loại sản phẩm** (sách ↔ văn phòng phẩm) của sản phẩm đã có, vì mã sản phẩm phụ thuộc vào loại. Ô "Loại" bị khóa khi đang mở một sản phẩm.
- *(Bỏ ở giai đoạn 4: màn hình Sản phẩm không sửa tồn nữa.)* **Tồn kho khi sửa sản phẩm:** client gửi kèm số tồn lúc mở sản phẩm. Nếu số tồn trong CSDL đã khác (thường là quầy khác vừa bán), server từ chối, không lưu gì, và màn hình tải lại số tồn mới để kiểm tra rồi lưu lại. Không đổi ô tồn kho thì không bị kiểm tra.
- **Ảnh sản phẩm** chỉ tải khi mở sản phẩm có ảnh (danh sách không còn kéo theo ảnh của mọi sản phẩm). Từ V10 mỗi sản phẩm có tối đa 10 ảnh: màn hình Sản phẩm có ảnh xem lớn, hàng ảnh thu nhỏ và các nút "Thêm ảnh" (chọn nhiều file), "Xoá ảnh", chuyển trái/phải, "Đặt làm ảnh chính". Mọi thay đổi ảnh chỉ được lưu khi bấm "Thêm"/"Cập nhật" (xoá ảnh bỏ đi, tải ảnh mới lên, rồi sắp xếp lại); một bước lỗi thì màn hình báo bước đó và tải lại sản phẩm theo dữ liệu đã lưu trên server.
- **Sau khi thêm sản phẩm**, danh sách chỉ hiện sản phẩm vừa thêm. Bấm làm mới để xem lại toàn bộ.
- **Khách hàng mặc định** (khách vãng lai) không sửa được.
- **Trùng số điện thoại:** thêm mới luôn kiểm tra. Khi sửa, chỉ kiểm tra nếu số điện thoại bị đổi, để vẫn sửa được những khách hàng đã trùng số trong dữ liệu cũ (CSDL mẫu có 4 số trùng). Bán hàng tra theo số trùng thì lấy khách có mã nhỏ nhất.
- **Xuất Excel khách hàng** xuất đúng danh sách đang hiển thị theo bộ lọc (bản cũ luôn xuất tất cả).
- **Tìm kiếm** không phân biệt hoa thường (từ khi chuyển sang PostgreSQL: không phân biệt cả dấu tiếng Việt). Ký tự `%`, `_` được hiểu đúng là ký tự thường.

## Thay đổi so với hệ thống cũ (giai đoạn 3)

### Quy tắc nghiệp vụ đổi trả

- **Hạn đổi trả:** 7 ngày kể từ ngày mua, tính cả ngày thứ 7, theo giờ server (`omega.returns.window-days`). Chỉ hóa đơn đã thanh toán.
- **Một hóa đơn đổi trả được nhiều lần.** Tổng số lượng của các đơn đang chờ và đã xác nhận không vượt số đã mua. Đơn bị từ chối trả lại số lượng.
- **Tiền hoàn = số khách thực trả cho phần hàng đó.** Lấy thành tiền dòng (đã trừ giảm giá sản phẩm), chia khuyến mãi hóa đơn theo tỉ lệ giá trị dòng, làm tròn tới đồng. Trả một dòng làm nhiều lần thì cộng lại vẫn đúng bằng số khách đã trả cho dòng đó.
- **Nhập lại kho:** mỗi dòng ghi số sản phẩm còn nguyên vẹn. Chỉ phần này được nhập lại kho khi đơn được xác nhận; hàng lỗi không nhập.
- **Đổi hàng** sang bất kỳ sản phẩm nào, theo giá bán hiện tại (có giảm giá sản phẩm, không có khuyến mãi hóa đơn).
  - Hàng mới đắt hơn: khách trả thêm khi xác nhận, chọn tiền mặt hoặc chuyển khoản.
  - Hàng mới rẻ hơn: khách được hoàn phần chênh lệch.
- **Hoàn tiền chỉ qua chuyển khoản.** Khách để lại tài khoản ngân hàng khi lập đơn. Sau khi đơn được xác nhận, kế toán chuyển khoản trong 7 ngày (`omega.returns.refund-days`) rồi ghi mã giao dịch. Nhân viên không chi tiền mặt từ két.
- **Ai làm gì:**
  - nhân viên bán hàng và cửa hàng trưởng: lập, xác nhận, từ chối đơn;
  - kế toán: xem đơn, hoàn tiền.
- **Khi xác nhận**, mọi việc sau nằm trong một transaction. Thiếu hàng đổi thì không có gì được ghi.
  - nhập lại kho hàng nguyên vẹn, xuất kho hàng đổi;
  - trừ điểm theo tiền hoàn, cùng tỉ lệ khi tích điểm (100đ = 1 điểm), không để điểm âm;
  - cộng điểm cho tiền khách trả thêm;
  - mở khoản chờ hoàn tiền.
  Khách vãng lai không tích điểm.

### Lỗi đã sửa (cách kiểm tra)

| # | Lỗi cũ | Cách kiểm tra |
|---|---|---|
| 1 | Sinh mã đơn bằng `createNamedQuery` với chuỗi JPQL nên luôn lỗi (bị nuốt): mã luôn là `HDT<ngày>0000`, mỗi ngày chỉ tạo được một đơn | Tạo hai đơn trong ngày: `...0000`, `...0001` |
| 2 | Kiểm tra "hóa đơn đã đổi trả" cùng lỗi trên nên không bao giờ chạy; chỉ unique index chặn lại và báo lỗi chung chung | Thay bằng quy tắc số lượng còn lại; vượt thì báo rõ sản phẩm nào còn bao nhiêu |
| 3 | Trả nhiều sản phẩm một dòng: màn hình hiện đúng nhưng CSDL chỉ lưu tiền của 1 sản phẩm | Tiền hoàn do server tính, lưu từng dòng |
| 4 | Khuyến mãi số tiền cố định chia đều cho mỗi dòng, dòng rẻ có thể bị hoàn tiền âm; tiền hoàn tính theo giá niêm yết, bỏ qua giảm giá sản phẩm | Hóa đơn 2 sách (170.000đ) + 1 bút (20.000đ), giảm 20.000đ: hoàn 1 sách 76.053đ, bút 17.895đ |
| 5 | Đổi trả được cả đơn tạm chưa thanh toán | Nhập mã đơn tạm: "Không tìm thấy hóa đơn" |
| 6 | Chọn hàng từ hóa đơn A rồi tìm hóa đơn B (quá hạn) vẫn lưu được đơn cho B với hàng của A | Đổi hóa đơn thì toàn bộ lựa chọn được xóa; server kiểm tra sản phẩm thuộc hóa đơn |
| 7 | Giới hạn số lượng dùng chung một biến cho mọi dòng: trả được nhiều hơn số đã mua | Mỗi dòng có "Còn lại" riêng, server kiểm tra lại |
| 8 | Xóa giỏ hàng trong vòng for-each: lỗi `ConcurrentModificationException` hoặc sót hàng sang đơn sau | Sau khi tạo đơn, màn hình tải lại hóa đơn từ server |
| 9 | Phần đầu và phần chi tiết đơn lưu bằng hai transaction: có thể có đơn không có dòng nào | Một transaction |
| 10 | Hai máy cùng xác nhận một đơn thì trừ kho hai lần; lỗi trừ kho mà đơn vẫn "Đã xác nhận" | Đơn bị khóa khi xác nhận; có test 4 người cùng bấm |
| 11 | Cập nhật kho bằng cách ghi đè cả sản phẩm qua EntityManager dùng chung suốt đời RMI server: mất số trừ kho của quầy khác, tồn kho có thể âm | Cập nhật có điều kiện bằng câu `UPDATE`, như khi thanh toán |
| 13 | So sánh `JTextField.equals("")`, bấm "Thêm sản phẩm" khi chưa chọn dòng thì lỗi, vẫn in khi cập nhật thất bại | Màn hình viết lại |
| 14 | Xác nhận đơn **đổi** trừ kho đúng sản phẩm khách trả (như thể giao lại hàng cũ), còn hàng khách trả không bao giờ được nhập lại kho | Kho chỉ thay đổi theo "Nhập lại kho" và hàng đổi |
| 15 | Không trừ điểm khi trả hàng: mua rồi trả để lên hạng | Trả hàng trừ điểm tương ứng |
| 16 | Tiền hoàn chi từ két nhưng không đưa vào kiểm tiền/kết toán cuối ca, két hụt đúng số đã hoàn | Không chi tiền mặt; kế toán chuyển khoản và ghi mã giao dịch |
| 17 | Quản lí đơn bán tải mọi hóa đơn (kể cả đơn tạm) về máy rồi lọc theo tạm tính | Server lọc và phân trang, chỉ hóa đơn đã thanh toán, lọc theo số tiền khách trả |

Lỗi số 12 (thống kê số đơn đổi trả luôn ra 0, tổng tiền hoàn lọc theo tháng của hóa đơn gốc) thuộc màn hình Thống kê, đã sửa ở giai đoạn 8: đơn đổi trả tính vào ngày xác nhận, tại cửa hàng nhận lại hàng.

### Hành vi cần lưu ý

- **Đơn đang chờ đã giữ số lượng:** trong lúc chờ xác nhận, không lập được đơn khác vượt phần còn lại.
- **Tiền hoàn đã chốt khi lập đơn.** Giá hàng đổi cũng chốt lúc lập đơn. Khi xác nhận chỉ kiểm tra lại tồn kho hàng đổi.
- **Hạn hoàn tiền** tính từ lúc xác nhận. Quá hạn thì khoản đó hiện màu đỏ ở màn hình Hoàn tiền.
- **Xác nhận đơn không còn tự in phiếu** (bản cũ in cả khi cập nhật thất bại). Nút "In phiếu" ở màn hình Quản lí đơn đổi trả in được ở mọi trạng thái.
- **Đăng nhập bằng tài khoản kế toán:** vào thẳng màn hình Hoàn tiền. Menu chỉ mở Quản lí đơn bán, Quản lí đơn đổi trả (chỉ xem) và Hoàn tiền.
- **Nhân viên bán hàng** giờ vào được Quản lí đơn đổi trả để xác nhận đơn. Cửa hàng trưởng không vào được Hoàn tiền.

## Thay đổi so với hệ thống cũ (giai đoạn 4)

Nghiệp vụ đầy đủ, lí do và nguồn tham khảo: [docs/nghiep-vu-nhap-hang-va-kho.md](docs/nghiep-vu-nhap-hang-va-kho.md). Mục 8 của tài liệu ghi những chỗ bản cài đặt khác đề xuất.

### Quy tắc nghiệp vụ

- **Tồn kho theo từng cửa hàng**, tách **hàng bán được** và **hàng lỗi**. Tồn chỉ thay đổi qua chứng từ (bán, đổi trả, nhập, trả NCC, chuyển kho, kiểm kê, xuất huỷ); mỗi lần thay đổi có một dòng thẻ kho.
- **Giá:**
  - sách bán theo **giá bìa**, văn phòng phẩm theo giá bán nhập tay;
  - giá nhập sách theo **chiết khấu % trên giá bìa** (mặc định của từng NCC, sửa được từng dòng);
  - **giá vốn bình quân gia quyền** chung cả chuỗi, tính lại mỗi lần nhận hàng.
- **Đơn đặt hàng:** Nháp → Đã đặt → Đang nhận → Hoàn tất, hoặc Đã huỷ / Đã đóng.
  - Nhận nhiều đợt; mỗi đợt một phiếu nhập kho.
  - Không nhận quá số đặt. Hàng hỏng/thiếu ghi riêng, không vào kho.
  - Mỗi phiếu nhập ghi một khoản nợ NCC, hạn = ngày nhận + số ngày nợ.
- **Hàng khách trả** (giai đoạn 3): phần nguyên vẹn vào tồn bán được, phần còn lại vào **hàng lỗi** (trước đây biến mất). Hàng lỗi được trả NCC hoặc xuất huỷ.
- **Kiểm kê:** chụp tồn lúc đếm, cân bằng bằng phần chênh lệch, nên vẫn đúng khi cửa hàng còn bán trong lúc kiểm. Lệch phải ghi nguyên nhân.
- **Phân quyền:**
  - cửa hàng trưởng: đặt hàng, trả NCC, chuyển kho, mở và cân bằng kiểm kê, xuất huỷ, tồn tối thiểu;
  - nhân viên bán hàng: nhận hàng, nhận chuyển kho, nhập số đếm, chỉ ở cửa hàng mình;
  - kế toán: xem mọi thứ, ghi nhận thanh toán công nợ.

### Lỗi đã sửa (cách kiểm tra)

| # | Lỗi cũ | Cách kiểm tra |
|---|---|---|
| 1 | Đơn đã nhận vẫn huỷ được, huỷ xong tồn kho vẫn giữ phần đã cộng | Chỉ huỷ được đơn nháp hoặc đã đặt chưa nhận lần nào; nút "Huỷ đơn" tắt theo trạng thái, server cũng chặn |
| 2 | Bấm nhận hai lần hoặc hai máy cùng bấm: kho cộng hai lần | Đơn bị khoá khi nhận; số nhận không vượt số còn lại (422 `RECEIPT_QUANTITY_EXCEEDED`) |
| 3 | Cộng kho từng dòng, mỗi dòng một giao dịch, chạy trước khi đổi trạng thái | Phiếu nhập, kho, thẻ kho, giá vốn, trạng thái đơn, công nợ ghi trong một giao dịch |
| 4 | Lưu đơn và chi tiết là hai giao dịch: có thể có đơn thiếu dòng | Một giao dịch |
| 5 | Ngày nhận hàng bị gán bằng ngày tạo đơn | Ngày nhận là lúc lập phiếu nhập; V4 xoá ngày nhận sai của đơn chưa nhận |
| 6 | Mã đơn sinh lúc mở màn hình, hai người cùng tạo dễ trùng | Mã do server sinh khi lưu |
| 7 | Lỗi từ server bị bỏ qua, màn hình vẫn báo "cập nhật thành công" | Lỗi hiện đúng thông báo của server; hộp thoại giữ nguyên dữ liệu đã nhập |
| 8 | Nhận hàng xong giá vốn không đổi | Giá vốn bình quân tính lại khi nhận |
| 9 | Sửa tồn bằng tay ở màn hình Sản phẩm, không biết vì sao tồn thay đổi | Ô tồn kho chỉ đọc; mọi thay đổi có trong Thẻ kho |
| 10 | Một số tồn chung cho hai cửa hàng | Tồn theo cửa hàng; Sản phẩm hiện "tồn cửa hàng / tồn toàn chuỗi", nút "Theo cửa hàng" |
| 11 | Sửa nhà cung cấp chỉ gửi tên và địa chỉ | Màn hình Nhà cung cấp có đủ SĐT, email, MST, chiết khấu, số ngày nợ (sửa tên không làm mất các trường này) |

### Hành vi cần lưu ý

- **Bán hàng trừ tồn của cửa hàng nhân viên**, báo hết hàng theo cửa hàng đó. Cửa hàng khác còn hàng thì lập phiếu chuyển kho.
- **Khoá tồn kho:** bán hàng, xác nhận đổi trả và mọi chứng từ kho khoá dòng sản phẩm rồi dòng tồn của cửa hàng (luôn theo thứ tự đó, tránh deadlock) và đọc lại số mới nhất trước khi trừ. Test bán đồng thời vẫn chạy.
- **Kiểm kê "mù":** màn hình không hiện tồn hệ thống của dòng chưa lưu số đếm. Ô "Đếm nhanh" cộng 1 cho mỗi lần quét mã. Sản phẩm chưa đếm giữ nguyên tồn khi cân bằng.
- **Đơn RMI cũ:** màn hình "Tạo đơn nhập" cũ đã bị gỡ; dùng menu Nhập hàng → Đơn đặt hàng.
- **Kế toán** vào được menu Nhập hàng (chỉ xem đơn, phiếu; ghi nhận thanh toán ở Công nợ nhà cung cấp) và Kho (Tồn kho, Thẻ kho, Xuất huỷ để đối chiếu).
- **Chưa làm:** in đơn đặt hàng/phiếu nhập kho, hàng ký gửi, giới hạn chỉ cửa hàng trưởng đặt giá văn phòng phẩm (nhân viên bán hàng vẫn sửa được giá như giai đoạn 2).

## Thay đổi so với hệ thống cũ (giai đoạn 5)

Lý do làm lại và mô hình mới: [docs/phan-quyen.md](docs/phan-quyen.md).

### Phân quyền

| Trước | Sau |
|---|---|
| Mỗi nhân viên đúng một vai trò cố định, lưu dạng chuỗi trong `Employee.role` | Nhiều vai trò, mỗi vai trò gán tại một cửa hàng hoặc toàn chuỗi; cộng/trừ quyền lẻ cho từng người |
| Quyền viết cứng ở `SecurityConfig`, trong service và trong client | Một danh sách quyền (`Permission`) dùng chung; vai trò tự tạo, sửa trên giao diện |
| Endpoint mới quên khai báo vẫn mở cho người bán hàng (luật chung theo HTTP method) | Mặc định từ chối; test quét mọi controller để bắt endpoint quên khai báo |
| Vai trò nằm trong JWT: đổi vai trò phải đăng nhập lại | Quyền đọc từ CSDL: đổi phân công có hiệu lực ở request kế tiếp; client tự cập nhật menu sau tối đa 1 phút |
| Không ghi lại ai đổi quyền của ai | Nhật ký phân quyền |

### Lỗi đã sửa (cách kiểm tra)

| # | Trước | Bây giờ |
|---|---|---|
| 1 | Thêm nhân viên chỉ ghi hồ sơ, không tạo tài khoản: nhân viên mới không đăng nhập được, phải chèn SQL | Tạo hồ sơ và tài khoản trong một giao dịch; server sinh **mật khẩu tạm** ngẫu nhiên, chỉ hiện một lần |
| 2 | "Đặt lại mật khẩu" đưa mọi người về **cùng một mật khẩu** viết cứng trong code; ai mở được màn hình là đặt lại được cho bất kỳ ai, kể cả kế toán, rồi đăng nhập thay | Mật khẩu tạm riêng cho mỗi lần; chỉ đặt lại được cho người không có quyền vượt mình (thử với tài khoản kế toán: 403 `EMPLOYEE_OUTRANKS`) |
| 3 | Cho thôi việc hoặc đặt lại mật khẩu không ảnh hưởng phiên đang mở: người đó vẫn dùng tiếp tới khi đăng xuất | Đóng mọi phiên của người đó; request kế tiếp trả 401, client về màn hình đăng nhập |
| 4 | Nhân viên ở cửa hàng nào cũng xác nhận được đơn đổi trả của cửa hàng khác | Cần quyền "Xác nhận đơn đổi trả" tại cửa hàng lập đơn |
| 5 | Menu ẩn chứng từ kho với kế toán, nhân viên bán hàng nhưng API vẫn trả về | API theo đúng quyền, giống menu |
| 6 | Lọc tồn kho, chứng từ theo cửa hàng không được xem thì bị lờ đi, trả về cửa hàng mình | Trả 403 |

### Hành vi cần lưu ý

- **Lần chạy đầu sau V5** phải đặt `OMEGA_BOOTSTRAP_ADMIN`, nếu không sẽ không ai tạo được vai trò hay giao vai trò Quản trị.
- **Thao tác tại quầy, tại kho** (bán hàng, lập đơn đổi trả, nhận hàng, đếm kiểm kê, chuyển hàng đi, xuất huỷ) luôn làm ở **cửa hàng gốc**, dù được phân công ở nhiều cửa hàng. Phân công ở cửa hàng khác dùng để xem và duyệt (cân bằng kiểm kê, huỷ phiếu chuyển, xác nhận đổi trả).
- **Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu**: mọi nhân viên mở được ở chế độ xem; nút thêm, sửa bị khoá nếu thiếu quyền (di chuột vào để xem lí do).
- **Kế toán** đăng nhập vào thẳng Quản lí đơn bán (không có quyền bán hàng).
- **Màn hình RMI cũ** (Thống kê tới giai đoạn 8; Khuyến mãi tới giai đoạn 6; Báo cáo, Phiên đăng nhập tới giai đoạn 7) chỉ được chặn ở menu theo quyền; RMI server cũ không kiểm tra quyền.
- **Chưa làm:** ẩn giá vốn theo quyền, giới hạn theo ngưỡng (giảm giá tối đa, duyệt đổi trả dưới bao nhiêu tiền), bắt buộc đổi mật khẩu tạm ở lần đăng nhập đầu (xem [docs/phan-quyen.md](docs/phan-quyen.md) mục 8).

## Thay đổi so với hệ thống cũ (giai đoạn 6)

Lý do làm lại và các quyết định: [docs/nghiep-vu-khuyen-mai.md](docs/nghiep-vu-khuyen-mai.md). Hai màn hình RMI (Khuyến mãi sản phẩm, Khuyến mãi hoá đơn) được thay bằng một màn hình **Khuyến mãi** hai thẻ.

### Quy tắc nghiệp vụ

- **Vòng đời:** tạo là nháp, kích hoạt mới có hiệu lực; "Sắp diễn ra", "Đang diễn ra", "Đã kết thúc" suy ra từ ngày (ngày kết thúc tính cả ngày đó). **Dừng** có hiệu lực ngay, ghi người dừng và lí do. Mọi lần tạo, sửa, kích hoạt, dừng đều ghi lịch sử.
- **Khuyến mãi sản phẩm:** giảm %, giảm tiền hoặc **đồng giá** trên mỗi sản phẩm; nhiều chương trình cùng chạy thì lấy cái giảm nhiều nhất. Thêm sản phẩm theo mã hoặc theo bộ lọc (loại, tên, danh mục, nhà xuất bản, loại văn phòng phẩm, thương hiệu).
- **Khuyến mãi hoá đơn:** đơn tối thiểu, giảm tối đa (với giảm %), đối tượng "Mọi khách" (cả khách lẻ) hoặc "Thành viên từ hạng …", tuỳ chọn "Không áp dụng cho hàng đang giảm giá". Màn hình Bán hàng gợi ý "Mua thêm X để được giảm Y".
- **Cửa hàng:** toàn chuỗi hoặc một số cửa hàng; chỉ giảm ở cửa hàng áp dụng. Cửa hàng trưởng chỉ quản lý chương trình của cửa hàng mình ([docs/phan-quyen.md](docs/phan-quyen.md) mục 9).
- **Đổi trả:** dòng hưởng khuyến mãi sản phẩm **không đổi trả**, trừ khi chương trình bật "Cho đổi trả" (mặc định tắt). Hàng đó bị lỗi thì **đổi 1-1** đúng sản phẩm, đúng số lượng, không hoàn hay thu thêm tiền, hàng trả vào kho hàng lỗi. Khuyến mãi hoá đơn không làm mất quyền đổi trả.
- **Tiền hoàn** khi hoá đơn có khuyến mãi hoá đơn "Không áp dụng cho hàng đang giảm giá": tiền giảm chỉ chia cho các dòng không được giảm giá sản phẩm, đúng như lúc bán.

### Lỗi đã sửa (cách kiểm tra)

| # | Trước | Bây giờ |
|---|---|---|
| 1 | Mã `KM` + loại + kiểu giảm + ngày kết thúc + số thứ tự; từ chương trình thứ ba cùng tiền tố thì không lưu được ("Thêm không thành công") | Mã `KM` + ngày tạo + số thứ tự, sinh trong giao dịch: tạo nhiều chương trình cùng ngày đều lưu được |
| 2 | Lưu chương trình rồi lưu từng sản phẩm, mỗi dòng một giao dịch; lỗi giữa chừng để lại chương trình thiếu sản phẩm; được tạo chương trình không có sản phẩm | Lưu một giao dịch; không kích hoạt được khuyến mãi sản phẩm chưa có sản phẩm |
| 3 | "Gỡ" chương trình chưa tới ngày đặt bắt đầu = kết thúc = hôm nay: chương trình **chạy ngay hôm nay** | Dừng có trạng thái riêng, hết hiệu lực ngay |
| 4 | "Gỡ" chương trình đang chạy đặt ngày kết thúc = hôm nay: vẫn giảm giá tới hết ngày | Dừng xong, lần tính tiền kế tiếp không còn giảm |
| 5 | "Gỡ" chương trình đã hết hạn làm nó **sống lại** tới hết ngày | Chỉ dừng được chương trình sắp diễn ra, đang diễn ra |
| 6 | Không kiểm tra % trên 100, mức giảm 0, ngày kết thúc trước ngày bắt đầu; nhập sai số hiện thông báo lỗi Java | Server kiểm tra, báo lỗi theo từng ô |
| 7 | Lọc "Đang diễn ra" chỉ xét ngày kết thúc: chương trình sắp diễn ra hiện như đang chạy | Lọc theo trạng thái suy ra từ cả hai ngày |
| 8 | Không sửa được gì | Nháp, sắp diễn ra sửa được mọi thứ; đang diễn ra sửa được tên, mô tả, ngày kết thúc, "Cho đổi trả" |
| 9 | RMI server không kiểm tra quyền; ai mở được màn hình là tạo, gỡ được cho cả chuỗi | Server kiểm tra `PROMOTION_MANAGE` tại từng cửa hàng áp dụng |

### Hành vi cần lưu ý

- **Xem khuyến mãi:** mọi nhân viên mở được màn hình Khuyến mãi; nút thêm, sửa, kích hoạt, dừng chỉ hiện và bật theo quyền.
- **Hoá đơn, màn hình bán hàng, Quản lí đơn bán** hiện tên chương trình trên từng dòng và ghi chú "không đổi trả"; hoá đơn PDF có câu nhắc hàng khuyến mãi không đổi trả.
- **Tạo đơn đổi trả:** dòng "chỉ đổi hàng lỗi" nhập "SL trả" thì màn hình tự chuyển sang "Đổi hàng", tự thêm đúng sản phẩm đó với cùng số lượng, khoá "Nhập lại kho" ở 0 và khoá "Trả hàng".
- **Kích hoạt** hiện cảnh báo trước khi xác nhận: sản phẩm đang trong chương trình khác cùng thời gian, giá sau giảm thấp hơn giá vốn. Đây chỉ là cảnh báo, vẫn kích hoạt được.
- **Hoá đơn bán trước khi cập nhật** vẫn đổi trả như cũ (không ghi được dòng nào hưởng chương trình nào).
- **Chưa làm:** giới hạn số suất hoặc ngân sách, khuyến mãi theo giờ, theo phương thức thanh toán, báo cáo hiệu quả chương trình (giai đoạn Thống kê).

## Thay đổi so với hệ thống cũ (giai đoạn 7)

Lý do làm lại và các quyết định: [docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md). Năm màn hình RMI (Kiểm tiền, Kết toán, hai danh sách phiếu, Quản lí phiên đăng nhập) được thay bằng menu **Quỹ tiền mặt** (Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ, Quầy thu ngân), thanh ca trên màn hình Bán hàng và **Nhân viên › Phiên đăng nhập**.

### Quy tắc nghiệp vụ

- **Két theo quầy:** mỗi cửa hàng một hoặc nhiều quầy, mỗi quầy tối đa một ca đang mở; người mở ca chịu trách nhiệm két. Máy bán hàng chọn quầy một lần, client nhớ theo cửa hàng.
- **Mở ca:** đếm tiền trong két theo mệnh giá; hệ thống so với số ca trước để lại (hoặc tiền lẻ đầu ca của cửa hàng). Mọi hoá đơn, kể cả ATM, và tiền khách trả thêm khi đổi hàng đều vào ca đang mở của quầy.
- **Nộp tiền giữa ca:** rút bớt tiền khỏi két, quản lý xác nhận bằng mật khẩu ngay tại quầy.
- **Kết ca:** đếm **mù** theo mệnh giá (không thấy tiền phải có), nhập tiền để lại cho ca sau, người đồng kiểm xác nhận bằng mật khẩu. Lưu xong mới hiện tiền phải có, chênh lệch; có chênh lệch thì ghi lí do. Vượt ngưỡng mà người đồng kiểm không có `CASH_MANAGE`: ca vẫn kết nhưng **chờ quản lý xác nhận**. Quản lý kết hộ khi thu ngân quên kết ca.
- **Kết toán ngày:** cửa hàng trưởng chốt sau khi mọi ca trong ngày đã kết, chênh lệch đã có lí do và đã được xác nhận; nhập tổng tiền máy POS ngân hàng để đối soát. Chốt xong không mở thêm ca trong ngày đó.
- **Phiên đăng nhập:** độc lập với ca thu ngân, đăng xuất không kết ca (client nhắc nếu quầy còn ca mở).

### Lỗi đã sửa (cách kiểm tra)

| # | Trước | Bây giờ |
|---|---|---|
| 1 | Tiền lẻ đầu ca viết cứng 1.765.000đ; cửa hàng để số khác thì phiếu nào cũng lệch | Cài đặt theo cửa hàng ở **Quầy thu ngân**; mở ca so với số ca trước thực để lại |
| 2, 3 | Kết toán từ "lần kết toán trước" của bất kỳ ai, bất kỳ cửa hàng nào; bỏ sót hoá đơn của người khác, của hôm trước | Tiền thu theo ca của quầy: hoá đơn nào cũng thuộc đúng một ca |
| 4 | Kết toán theo người, nhiều người bán chung két không ai đối chiếu được cả két | Kết theo két của quầy, ghi rõ người mở, người kết, người đồng kiểm |
| 5 | Không tính tiền mặt khách trả thêm khi đổi hàng: két luôn "thừa" | Tính vào tiền phải có của ca nơi xác nhận đơn |
| 6 | Thấy chênh lệch ngay khi gõ số tờ | Đếm mù, kết ca xong mới thấy |
| 7 | Đồng kiểm chỉ gõ mã nhân viên | Đồng kiểm, quản lý xác nhận bằng mật khẩu; phải là người khác, đang làm việc, cùng cửa hàng |
| 8 | Lưu phiếu và gắn từng hoá đơn ở nhiều giao dịch, lỗi giữa chừng để lại phiếu dở | Mỗi thao tác một giao dịch, khoá ca và cửa hàng khi ghi |
| 9 | Mã phiếu sinh lúc mở màn hình, hai máy trùng mã; luôn báo "thành công" | Mã `CA`, `NT`, `KTN` + ngày + số thứ tự sinh trong giao dịch; lỗi hiện đúng thông báo |
| 10 | PDF tạo trên máy RMI server | Phiếu kết ca, phiếu kết toán ngày tạo và mở trên máy người dùng |
| 11 | In lại phiếu cũ: thành tiền từng mệnh giá 0đ | **Phiếu hệ thống cũ** hiện đúng thành tiền |
| 12 | Lọc phiên đăng nhập theo mã nhân viên văng lỗi khi có từ hai phiên | Lọc trên server, phân trang; lọc theo cửa hàng, ngày, đang đăng nhập |
| 13 | RMI server không kiểm tra quyền | Server kiểm tra `SALE_CREATE`, `CASH_VIEW`, `CASH_MANAGE`, `SHIFT_VIEW`, `EMPLOYEE_MANAGE` theo cửa hàng |

### Hành vi cần lưu ý

- **Bán hàng:** thanh ca trên đầu màn hình hiện quầy của máy và ca đang mở, có nút Mở ca, Nộp tiền, Kết ca, Đổi quầy. Thanh toán khi quầy chưa mở ca thì màn hình tự mở hộp thoại mở ca; cửa hàng chỉ có một quầy thì máy tự chọn quầy đó.
- **Đổi trả:** xác nhận đơn khách trả thêm tiền dùng quầy của máy (chọn ở màn hình Bán hàng); quầy chưa mở ca thì báo để mở ca trước.
- **Thu ngân không có `CASH_VIEW`** không mở được màn hình Ca thu ngân; chênh lệch hiện ngay sau khi kết ca và được hỏi lí do lúc đó. Bỏ qua thì người trong ca nhờ quản lý ghi lí do trước khi kết toán ngày.
- **Đăng xuất từ xa:** máy kia gọi server lần kế tiếp thì về màn hình đăng nhập.
- **Chưa làm:** chi lặt vặt và thu khác từ két, theo dõi nộp tiền ngân hàng, két dùng chung nhiều quầy, in ra máy in nhiệt, báo cáo chênh lệch theo nhân viên (giai đoạn Thống kê).

## Thay đổi so với hệ thống cũ (giai đoạn 8)

Lý do làm lại và các quyết định: [docs/nghiep-vu-thong-ke.md](docs/nghiep-vu-thong-ke.md). Ba màn hình RMI (Thống kê doanh thu, sản phẩm, khách hàng) được thay bằng năm màn hình REST: **Doanh thu, Hàng hoá, Khuyến mãi, Khách hàng, Nhân viên**, đều xuất được Excel.

### Quy tắc nghiệp vụ

- **Con số chính là doanh thu thuần chưa VAT**, luôn đi kèm cột doanh số gồm VAT (số trên hoá đơn) để đối chiếu với tiền thu. Chuỗi: tiền hàng (giá niêm yết × số lượng) → giảm giá sản phẩm → giảm giá hoá đơn → doanh số → hàng trả → hàng giao khi đổi → doanh số thuần → VAT (tách theo thuế suất từng dòng) → doanh thu thuần → giá vốn → lợi nhuận gộp.
- **Giảm giá hoá đơn chia cho các dòng theo tỉ lệ thành tiền**, đúng quy tắc tính tiền hoàn của đổi trả (giai đoạn 3), nên số theo sản phẩm, theo thuế suất cộng lại khớp tổng.
- **Hoá đơn** tính vào ngày thanh toán, tại cửa hàng của hoá đơn. **Đơn đổi trả** tính vào ngày xác nhận, tại cửa hàng nhận lại hàng, kỳ đã xem không bị sửa ngược; đổi hàng = trả hàng cũ + bán hàng mới (theo VAT của hàng mới).
- **Giá vốn** là giá vốn bình quân lúc bán, lấy từ thẻ kho (giai đoạn 4); hàng trả hoàn đúng giá vốn lúc bán. Hoá đơn không có giá vốn (trước giai đoạn 4) vào "Doanh thu chưa có giá vốn", không làm sai lợi nhuận gộp.
- **So sánh** với kỳ trước hoặc cùng kỳ năm trước (tháng trọn vẹn so với tháng trọn vẹn, kỳ đang chạy so với cùng số ngày); bỏ "chỉ tiêu" viết cứng.
- **Khách mới** = hoá đơn đầu tiên trong cả chuỗi nằm trong kỳ; khách lẻ không tính là thành viên.
- **Quyền:** `REPORT_VIEW`, `REPORT_PROFIT_VIEW` theo cửa hàng ([docs/phan-quyen.md](docs/phan-quyen.md) mục 11). Nhân viên bán hàng không còn xem thống kê.

### Lỗi đã sửa (cách kiểm tra)

Số thứ tự theo bảng lỗi trong tài liệu nghiệp vụ, mục 1.2.

| # | Trước | Bây giờ |
|---|---|---|
| 1 | "Tổng hoá đơn trả" luôn bằng 0 | Đếm đơn đổi trả đã xác nhận theo ngày xác nhận |
| 2, 3 | Tiền hoàn trừ theo tháng của hoá đơn gốc; tổng đã trừ hàng trả mà biểu đồ cột thì không | Một chuỗi số duy nhất; biểu đồ, bảng, ô tổng cùng một định nghĩa và cộng lại khớp nhau |
| 4 | Chỉ tiêu 50.000.000đ viết cứng | So sánh với kỳ trước, cùng kỳ năm trước |
| 5 | Không tính tiền khách trả thêm khi đổi hàng | Hàng giao khi đổi là một dòng riêng trong chuỗi doanh thu |
| 6, 12 | Luôn vẽ 31 cột; ô tháng không nối với ô năm | Chọn nhanh Hôm nay, Hôm qua, 7 ngày qua, Tháng này, Tháng trước, Năm nay hoặc tự chọn hai ngày; cột theo ngày, tuần hoặc tháng thật của kỳ, không vẽ ngày chưa tới |
| 7, 8, 9, 19, 26 | Biểu đồ tròn NaN, biểu đồ "polar" sai tỉ lệ, trục tung không giảm | Biểu đồ cột, trục từ 0, vẽ lại theo dữ liệu mỗi lần xem |
| 10, 16 | Tính cả hoá đơn tạm, không trừ hàng trả, tỉ lệ sách / VPP theo số lượng | Chỉ hoá đơn đã thanh toán, trừ hàng trả; màn hình Hàng hoá lọc theo loại, gộp theo thể loại, NXB, loại VPP, thương hiệu, theo doanh thu |
| 14, 15, 17, 18, 21 | Số lượng của ngày ghép doanh thu của tháng; top 10 theo số hoá đơn; giá niêm yết hiện tại; cột ghi mã sản phẩm; loại hiện tên hằng tiếng Anh | Mọi cột cùng một kỳ; xếp theo số lượng thực bán; doanh thu theo tiền thực thu; bảng ghi tên, loại tiếng Việt |
| 22, 23, 25 | Danh sách khách nạp một lần lúc khởi động RMI server; "khách nữ" = tổng cũ − số nam mới; đếm cả khách lẻ | Đếm khách có mua trong kỳ, mỗi lần xem đọc lại CSDL, khách lẻ tách riêng |
| 24 | Tuổi = số ngày / 365 | Tuổi theo lịch, giống bộ lọc ở màn hình Khách hàng |
| 13, 20, 27, 28 | Lỗi CSDL bị nuốt thành 0; gọi RMI tuần tự trên luồng giao diện làm treo màn hình; không có RMI server thì văng `NullPointerException` | Mỗi màn hình một lần gọi REST, chạy nền; lỗi hiện đúng thông báo của server |
| 29 | Không lọc, không so sánh theo cửa hàng | Chọn cửa hàng, có bảng theo cửa hàng |
| 30 | Server không kiểm tra quyền; nhân viên bán hàng xem được doanh thu cả chuỗi | Server kiểm tra `REPORT_VIEW` theo cửa hàng, ẩn giá vốn khi thiếu `REPORT_PROFIT_VIEW` |
| 31 | Lọc bằng `YEAR()`, `MONTH()` trên cột, không có index | Lọc theo khoảng ngày; V8 thêm index theo ngày cho `Bill`, `ReturnOrder` |
| 32 | Phải chạy RMI server cũ (Hibernate `hbm2ddl.auto=update` trên CSDL do Flyway quản lý) | Client không còn gọi RMI; không cần chạy `omega-book-source` nữa |

### Hành vi cần lưu ý

- **Menu Thống kê** có năm mục, cần `REPORT_VIEW`. Nhân viên bán hàng (vai trò mẫu) không còn thấy menu này; số liệu của thu ngân là số của ca khi kết ca.
- **Chọn kỳ:** kỳ đang chạy (tháng này, năm nay) gửi trọn kỳ, số liệu tới hôm nay, kỳ so sánh lấy cùng số ngày đã qua. "Nhóm theo" tự chọn theo độ dài kỳ (tới 31 ngày: theo ngày; tới 92 ngày: theo tuần; dài hơn: theo tháng), đổi được.
- **Xem chứng từ:** bấm một cột hoặc nhấp đúp một dòng ở màn hình Doanh thu để xem các hoá đơn, đơn đổi trả tạo nên con số đó (tối đa 1.000 dòng); nhấp đúp mở chi tiết (cần quyền xem hoá đơn, đơn đổi trả).
- **Giá vốn, lợi nhuận** chỉ hiện với người có `REPORT_PROFIT_VIEW` ở mọi cửa hàng đang xem. Có doanh thu chưa có giá vốn (hoá đơn trước giai đoạn 4) thì màn hình cảnh báo, lợi nhuận gộp chỉ tính trên phần có giá vốn.
- **Xuất Excel:** một file nhiều sheet, đầu file ghi cửa hàng, kỳ, kỳ so sánh, lúc xuất, người xuất; số giữ dạng số, không làm tròn. Cột giá vốn, lợi nhuận không có trong file khi không có quyền xem.
- **Dữ liệu cũ:** hoá đơn không rõ cửa hàng chỉ thấy ở "Toàn chuỗi" (nhóm "Không rõ cửa hàng"); hoá đơn cũ thiếu dòng hoặc thiếu thuế suất vào nhóm "Không rõ thuế suất"; số trả hàng các tháng dùng hệ thống cũ thấp hơn thực tế (lỗi 3 giai đoạn 3); hoá đơn, đơn trả cũ không có ngày không vào thống kê.
- **Hàng chậm bán:** hàng còn tồn mà không bán trong 30/60/90/180/365 ngày, bỏ qua hàng mới nhập trong khoảng đó. Tồn chép từ hệ thống cũ khi nâng cấp không tính là lần nhập (ngày nhập "Không rõ"), nên danh sách có ngay sau khi nâng cấp.
- **Cửa hàng trưởng cũ xem được doanh thu toàn chuỗi:** V5 cho họ thêm vai trò "Xem toàn chuỗi", vai trò này có `REPORT_VIEW` (không có giá vốn). Không muốn thì gỡ vai trò ở màn hình Nhân viên.
- **Gỡ RMI:** client không còn `omega.rmi.url`, `omega.rmi.port`, thư viện `lib.jar`, `hibernate-core`, `custom-chart`.
- **Chưa làm:** xem [docs/nghiep-vu-thong-ke.md](docs/nghiep-vu-thong-ke.md) mục 7 (ABC, vòng quay kho, RFM, theo giờ trong ngày, in PDF...).

## Thay đổi so với hệ thống cũ (giai đoạn 9)

Lý do làm và các quyết định: [docs/nghiep-vu-nhap-san-pham-excel.md](docs/nghiep-vu-nhap-san-pham-excel.md). Hệ thống cũ nhập Excel ngay trên client, không kiểm tra trước, không có ảnh, không nhận ra sản phẩm đã có. Màn hình **Sản phẩm** có thêm nút "Nhập từ Excel" và hai ô ISBN, Mã vạch.

### Quy tắc nghiệp vụ

- **Chỉ thêm mới.** Dòng có ISBN hoặc mã vạch trùng sản phẩm có sẵn thì bỏ qua ("Đã có SPxxxx"); hai dòng trong file trùng nhau là lỗi. Tồn kho và giá vốn bắt đầu từ 0, nhập hàng bằng phiếu nhập kho như cũ.
- **Kiểm tra trước, ghi sau.** Tải file lên chỉ kiểm tra; dòng lỗi không được ghi, dòng cảnh báo (có thể trùng sản phẩm có sẵn: sách cùng tên, tác giả và nhà xuất bản; văn phòng phẩm cùng tên và thương hiệu) vẫn ghi được. Lần tải lên chưa ghi hết hạn sau 24 giờ, huỷ được (`CANCELLED`).
- **File:** chỉ `.xlsx` theo file mẫu, tối đa 50 MB và 1.000 dòng (cộng hai sheet). Ô số ở cột ISBN, mã vạch được đọc đủ chữ số. Ảnh "đặt trong ô" (Place in Cell) của Excel 365 và ảnh `DISPIMG` của WPS chưa đọc được, dòng đó báo lỗi kèm cách sửa.
- **Ảnh:** ảnh nổi đặt trong ô cột "Ảnh" của dòng, tối đa 10 ảnh mỗi dòng, mỗi ảnh 5 MB, 40 triệu điểm ảnh; JPEG, PNG, GIF. Ảnh có cạnh dài hơn 1.600 pixel được thu nhỏ. Khi ghi, server **chép** ảnh tạm thành ảnh sản phẩm theo thứ tự trong ô (ảnh đầu là ảnh chính); dòng ghi lỗi thì ảnh đã chép bị xoá.
- **ISBN và mã vạch:** ISBN-10 hoặc 13 đúng số kiểm tra, ISBN-10 lưu dạng 13. Mã vạch EAN-8, UPC-A, EAN-13, GTIN-14 đúng số kiểm tra. Sách phải có một trong hai. Không trùng giữa các sản phẩm.
- **Quyền:** `PRODUCT_IMPORT` toàn chuỗi, vai trò mẫu: cửa hàng trưởng ([docs/phan-quyen.md](docs/phan-quyen.md) mục 12).

### Hành vi cần lưu ý

- **Cửa sổ nhập:** "Tải file mẫu", chọn file để kiểm tra (có thanh tiến độ; client từ chối file trên 50 MB trước khi gửi), xem trước theo sheet với trạng thái, thông báo, ảnh thu nhỏ của dòng đang chọn, lọc theo trạng thái; "Nhập N dòng hợp lệ", rồi xem kết quả từng dòng và "Tải file lỗi". Tải file lên và ghi chờ tối đa 5 phút; quá giờ thì client tải lại kết quả để xem server đã ghi tới đâu. Đóng cửa sổ khi chưa ghi thì được hỏi có huỷ lần tải lên không.
- **Màn hình Bán hàng:** ô tìm nhận mã sản phẩm, ISBN hoặc mã vạch. Quét bằng máy quét khi con trỏ không ở ô nhập hay bảng nào cũng được: 8–14 chữ số (hoặc ISBN-10 có X) theo sau Enter được thêm vào giỏ.
- **Tìm sản phẩm** theo mã ở màn hình Sản phẩm khớp cả ISBN và mã vạch.
- **Chưa làm:** cập nhật sản phẩm có sẵn từ file, nhập kèm tồn và giá vốn, cập nhật ảnh hàng loạt (xem [docs/nghiep-vu-nhap-san-pham-excel.md](docs/nghiep-vu-nhap-san-pham-excel.md) mục 7). Kiểm tra không trùng ISBN, mã vạch giữa hai cột (ISBN của sản phẩm này bằng mã vạch của sản phẩm khác) chỉ ở ứng dụng.

## Thay đổi so với hệ thống cũ (giai đoạn 10)

Lý do làm và các quyết định: [docs/nghiep-vu-voucher.md](docs/nghiep-vu-voucher.md). Hệ thống cũ không có voucher (bảng `AcountingVoucher` cũ là phiếu kết toán, không liên quan). Thêm màn hình **Khuyến mãi › Voucher** và **Thống kê › Voucher**; menu Khuyến mãi thành menu có hai mục con.

### Quy tắc nghiệp vụ

- **Chỉ có mã giảm giá dùng một lần**, phát hành theo đợt. Phiếu quà tặng bán lấy tiền để sau.
- **Đợt:** nháp → đang chạy → đã dừng; "Hết hạn" suy ra từ ngày kết thúc. Giảm tiền hoặc % kèm giảm tối đa, đơn tối thiểu, thành viên từ hạng, theo cửa hàng, vô danh hoặc gắn khách. Hạn của mỗi mã = giao của khoảng ngày đợt và "N ngày từ khi phát hành", ghi vào mã lúc phát hành.
- **Mã:** tiền tố + 8 kí tự ngẫu nhiên + 1 kí tự kiểm tra, trong bảng 31 kí tự (không có 0, O, 1, I, L). Mã gõ sai một kí tự hoặc đảo hai kí tự liền nhau đều bị phát hiện. Mã đối tác nhập từ Excel: chữ và số, dài 4–20, không cần kí tự kiểm tra.
- **Trạng thái mã:** chưa phát hành → đã phát hành → đã dùng; huỷ được khi chưa dùng; "Hết hạn" suy ra từ ngày. Mã chưa phát hành không dùng được, mất phiếu lúc này không sao.
- **Tính tiền:** giảm giá sản phẩm → khuyến mãi hoá đơn (chỉ khi đợt cho dùng chung; không thì voucher **thay** khuyến mãi hoá đơn) → voucher trên phần còn lại của các dòng đủ điều kiện. Tiền giảm làm tròn tới đồng, không vượt tiền hàng, phần dư mất. Phần giảm chia cho các dòng theo tỉ lệ, phần lẻ vào dòng lớn nhất.
- **Mã chỉ bị đánh dấu đã dùng khi thanh toán**, trong cùng giao dịch ghi hoá đơn; báo giá chỉ kiểm tra. Mỗi hoá đơn tối đa một mã.
- **Đổi trả:** tiền hoàn là tiền khách thực trả cho dòng đó; phần voucher không bao giờ hoàn bằng tiền. Trả **toàn bộ** hoá đơn để hoàn tiền (đã xác nhận) thì mã trở lại "Đã phát hành" nếu còn hạn và đợt chưa dừng. Trả một phần, đổi hàng không khôi phục.
- **Chống dò mã:** 5 lần nhập sai (sai định dạng, không có, chưa phát hành, đã huỷ) trong 10 phút thì ô voucher của nhân viên bị khoá; quản lý mở khoá hoặc chờ hết 10 phút.
- **Quyền:** `VOUCHER_MANAGE`, `VOUCHER_EXPORT` theo cửa hàng ([docs/phan-quyen.md](docs/phan-quyen.md) mục 13). Dùng mã khi bán chỉ cần `SALE_CREATE`.

### Hành vi cần lưu ý

- **Màn hình Bán hàng:** ô "Mã voucher" dưới Chiết khấu, F7 để tới ô này; Enter hoặc "Áp dụng" để kiểm tra, "Bỏ" để bỏ mã hoặc xoá chữ chưa áp dụng. Ô voucher nhận mọi phím (không bị bộ bắt mã vạch nuốt chữ S, P, chữ số). Còn chữ trong ô mà chưa áp dụng thì không thanh toán được. Mã trông như mã hệ thống sinh mà sai kí tự kiểm tra thì client nhắc "có thể bị gõ sai" nhưng vẫn gửi server.
- **Mã không còn dùng được** (sửa giỏ làm đơn dưới mức tối thiểu, quầy khác vừa dùng mã khi đang thanh toán...): màn hình báo lí do của server, bỏ mã rồi tính lại tiền; thu ngân kiểm tra số tiền rồi thanh toán lại.
- **Đợt không dùng chung khuyến mãi hoá đơn** mà khuyến mãi tự động giảm nhiều hơn: màn hình gợi ý bỏ mã. Server vẫn chọn voucher vì khách chủ động đưa mã.
- **Đơn tạm nhớ mã** nhưng không giữ chỗ: mở lại đơn tạm mà mã đã bị dùng ở nơi khác, đã hết hạn thì đơn mở ra không có mã, kèm lí do.
- **Mã bị che** ở danh sách mã nếu không có `VOUCHER_EXPORT`; phát hành cho một khách thì người phát thấy đủ mã để đưa khách. Xuất Excel, in phiếu (A4, 8 phiếu mỗi trang, mã vạch Code 128, điều kiện dùng, "Không quy đổi thành tiền mặt, phần dư không hoàn lại") cần `VOUCHER_EXPORT` và đều ghi nhật ký.
- **Nhập mã từ Excel:** tải file mẫu ở màn hình Voucher; client kiểm tra trước (cột "Mã", tối đa 10.000 dòng, định dạng, trùng) và báo lỗi theo số dòng Excel; server kiểm tra lại, sai một mã thì không mã nào được nhập.
- **Khoá nhập sai tính theo nhân viên**, không theo quầy: đổi quầy không được đếm lại. Nhiều yêu cầu gửi cùng lúc cũng chỉ có tối đa 5 mã được xét. Lần nhập bị chặn khi đang khoá không tính thêm. Mở khoá ở màn hình Voucher, nút "Mở khoá nhập voucher".
- **Hoá đơn PDF** có dòng "Voucher `<mã>`: −X" giữa "Chiết khấu đơn" và "Thanh toán". Quản lí đơn bán, Xem chứng từ, file Excel đơn bán có mã và tiền giảm voucher; Thống kê doanh thu có cột "Giảm voucher", giảm giá hoá đơn không còn gồm voucher.
- **Thống kê voucher:** chỉ tính lần dùng còn hiệu lực. Hoá đơn có mã đã được khôi phục (khách trả cả hoá đơn) không vào nhóm "có mã" lẫn "không có mã"; số mã đã tạo, phát hành, huỷ, hết hạn tính theo đợt (mã chưa dùng chưa thuộc cửa hàng nào).
- **Chưa làm:** phiếu quà tặng bán lấy tiền, mã thưởng sau khi mua, đổi điểm lấy voucher, gửi mã qua SMS/Zalo (xem [docs/nghiep-vu-voucher.md](docs/nghiep-vu-voucher.md) mục 7). Danh sách đơn trên màn hình Quản lí đơn bán chưa có cột voucher (chỉ có ở chi tiết và file Excel).

## Chuyển sang PostgreSQL

Server chỉ còn chạy trên **PostgreSQL 18**, không chạy trên SQL Server nữa. Ở mỗi phiên bản `V1`..`V8`, schema PostgreSQL giống schema SQL Server cùng phiên bản: cùng bảng, cột, khoá, ràng buộc, kiểu tương đương (`bit` → `boolean`, `float` → `double precision`, `nvarchar(n)` → `varchar(n)`, `nvarchar(max)` → `text`, `datetime2` → `timestamp(6)`, `varbinary(max)` → `bytea`). Nhờ vậy dữ liệu chuyển sang được dù CSDL SQL Server đang ở phiên bản nào. Cấu hình mặc định đổi theo: `OMEGA_DB_URL` là `jdbc:postgresql://localhost:5432/omegabook`, `OMEGA_DB_USERNAME` là `omega` (xem mục Cấu hình).

### Hành vi thay đổi

- **Tìm kiếm không phân biệt dấu tiếng Việt**, ngoài hoa thường như trước: "sach" thấy "Sách", "dang" thấy "Đặng", "DANG VAN" thấy "Đặng Văn". Gõ có dấu hay không, bộ gõ dựng sẵn hay tổ hợp đều được. Áp dụng cho ô tìm theo chữ: tên, nhà xuất bản sản phẩm; tên khách hàng (ở màn hình Khách hàng, Hoá đơn, Đổi trả); tên nhân viên; tên sản phẩm ở Tồn kho; tên khuyến mãi; tên nhà cung cấp ở Đơn đặt hàng; số chứng từ NCC ở Phiếu nhập; Thương hiệu, Nhà cung cấp, Công nợ. Tìm theo mã, số điện thoại vẫn là "bắt đầu bằng"; `%`, `_` vẫn được tìm nguyên văn.
- **Mã gõ chữ thường vẫn khớp.** SQL Server so sánh không phân biệt hoa thường, PostgreSQL thì có. Mọi mã do hệ thống sinh đều là chữ hoa, nên server đưa mã người dùng gõ hoặc quét về chữ hoa và bỏ khoảng trắng hai đầu: mã nhân viên khi đăng nhập, đổi mật khẩu; mã sản phẩm, khách hàng, khuyến mãi, thương hiệu, nhà cung cấp, hoá đơn, đơn tạm, đơn đổi trả trên các màn hình và trong từng dòng hàng. Trước đây gõ mã sản phẩm chữ thường ở màn hình Bán hàng thì tính tiền, thanh toán bị lỗi; giờ dùng được.
- **Chặn trùng số điện thoại khách hàng** khi nhiều máy cùng thêm hoặc sửa vẫn như trước. Trước đây SQL Server khoá cả khoảng chỉ mục của số điện thoại; giờ server khoá theo chính số điện thoại (`pg_advisory_xact_lock`) tới hết giao dịch.
- **Tên vai trò, tên quầy:** server vẫn báo trùng khi hai tên chỉ khác hoa thường. Ràng buộc UNIQUE trong CSDL thì phân biệt hoa thường, nên hai người lưu **cùng lúc** hai tên chỉ khác hoa thường có thể cùng được lưu (rất hiếm, đổi tên lại là xong).
- **Sắp xếp chữ** theo collation của CSDL. Với ICU `vi-VN` như khuyên dùng, tên được xếp theo bảng chữ cái tiếng Việt (a, ă, â, b, c, d, đ, ...).
- **Thời điểm** lưu chính xác tới micro giây (SQL Server: 100 nano giây). Các thời điểm migration dùng (ngày ghi tồn đầu kỳ ở V4, mốc "quá 1 ngày" để đóng phiên đăng nhập cũ ở V7) tính theo giờ Việt Nam; trên SQL Server là giờ của máy chủ CSDL.
- **Thử lại khi xung đột:** gặp trùng khoá, deadlock hoặc xung đột tuần tự hoá (mã lỗi PostgreSQL `23505`, `40P01`, `40001`), server chạy lại giao dịch như trước.
- **Chỉ mục tìm kiếm** (`V9`): chỉ mục trigram trên tên, nhà xuất bản, mã sản phẩm và tên, mã, số điện thoại khách hàng, nên ô tìm kiếm vẫn nhanh khi dữ liệu lớn. Sinh mã kế tiếp (hoá đơn, ca, chứng từ...) dùng chỉ mục `text_pattern_ops`, không quét cả bảng.

### Chuyển dữ liệu: `db-transfer`, `db-load-sample`

Hai lệnh dữ liệu chạy bằng chính file jar của server nhưng **không khởi động server** (không chạy lịch tự động, không gán Quản trị lúc khởi động): chỉ Java, JDBC và Flyway, nên chạy được trên CSDL trống. Lệnh đọc cấu hình giống server: CSDL đích là `OMEGA_DB_URL`, `OMEGA_DB_USERNAME`, `OMEGA_DB_PASSWORD` (`--target-url=`, `--target-user=` ghi đè URL, tài khoản), thư mục lưu trữ là `OMEGA_STORAGE_DIR`, và Flyway chạy với chính nhóm `spring.flyway` của `application.yml` (cùng thư mục migration, cùng placeholder `storageDir`), nên lệnh và server không thể chạy migration khác nhau.

- Cả hai **chỉ ghi vào CSDL PostgreSQL trống** (không bảng, không lịch sử Flyway; tiện ích do quản trị tạo sẵn thì được). Tạo CSDL như mục [Cơ sở dữ liệu](#1-cơ-sở-dữ-liệu) trước.
- Mật khẩu **không** nhận trên dòng lệnh (lộ trong lịch sử lệnh, danh sách tiến trình): mật khẩu SQL Server nguồn đọc từ `OMEGA_SOURCE_DB_PASSWORD`, mật khẩu PostgreSQL từ `OMEGA_DB_PASSWORD`. Gặp `--source-password=` hay `password=` trong JDBC URL, lệnh từ chối.
- Tiến trình, cảnh báo, bảng tổng kết in bằng tiếng Việt, mã UTF-8 (cửa sổ lệnh Windows: chạy `chcp 65001` trước). Mã thoát: `0` thành công, `1` lỗi, `2` sai cú pháp (kèm hướng dẫn, như `--help`).

#### Chuyển dữ liệu từ SQL Server cũ (`db-transfer`)

Dùng một lần khi chuyển cửa hàng đang chạy trên SQL Server sang PostgreSQL. Nguồn là CSDL của hệ thống cũ (RMI, chưa có bảng `flyway_schema_history`, tức `V1`) hoặc CSDL đã được server SQL Server các giai đoạn 1–8 nâng lên `V2`..`V8`.

1. Dừng server SQL Server (và RMI server cũ nếu còn) để không ai ghi vào CSDL nguồn lúc chuyển. Sao lưu CSDL nguồn.
2. Tạo CSDL PostgreSQL trống, ví dụ `omegabook`.
3. Build (`mvn -pl omega-book-server -am package -DskipTests`) rồi chạy lệnh. `OMEGA_STORAGE_DIR` đặt đúng thư mục server sẽ dùng: migration có thể ghi file vào đó.

Linux, macOS (bash):

```bash
export OMEGA_DB_URL='jdbc:postgresql://localhost:5432/omegabook'
export OMEGA_DB_USERNAME=omega
export OMEGA_DB_PASSWORD='<mật khẩu PostgreSQL>'
export OMEGA_STORAGE_DIR=/srv/omega-data
read -rs -p 'Mật khẩu SQL Server: ' OMEGA_SOURCE_DB_PASSWORD; echo; export OMEGA_SOURCE_DB_PASSWORD
java -jar omega-book-server/target/omega-book-server.jar db-transfer \
  '--source-url=jdbc:sqlserver://may-cu:1433;databaseName=OmegaBook2;encrypt=true;trustServerCertificate=true' \
  --source-user=sa 2>&1 | tee chuyen-du-lieu.txt
echo "Mã thoát: ${PIPESTATUS[0]}"
```

Windows (PowerShell; JDBC URL có `;` nên phải đặt trong dấu nháy):

```powershell
chcp 65001
$env:OMEGA_DB_URL = 'jdbc:postgresql://localhost:5432/omegabook'
$env:OMEGA_DB_USERNAME = 'omega'
$env:OMEGA_DB_PASSWORD = '<mật khẩu PostgreSQL>'
$env:OMEGA_STORAGE_DIR = 'D:\omega-data'
$env:OMEGA_SOURCE_DB_PASSWORD = '<mật khẩu SQL Server>'
java -jar omega-book-server\target\omega-book-server.jar db-transfer `
  '--source-url=jdbc:sqlserver://localhost:1433;databaseName=OmegaBook2;encrypt=true;trustServerCertificate=true' `
  --source-user=sa
echo "Mã thoát: $LASTEXITCODE"
Remove-Item Env:OMEGA_SOURCE_DB_PASSWORD
```

Windows (cmd): đặt biến bằng `set "OMEGA_DB_PASSWORD=<mật khẩu PostgreSQL>"` (có dấu nháy kép bao cả câu), các biến khác tương tự, rồi chạy `java -jar omega-book-server\target\omega-book-server.jar db-transfer "--source-url=jdbc:sqlserver://localhost:1433;databaseName=OmegaBook2;encrypt=true;trustServerCertificate=true" --source-user=sa`; mã thoát ở `%ERRORLEVEL%`.

`trustServerCertificate=true` chỉ dùng khi SQL Server dùng chứng chỉ tự ký. Đăng nhập bằng tài khoản Windows (`integratedSecurity=true` trong URL, cần file `mssql-jdbc_auth-*.dll` của Microsoft trong `PATH`) thì bỏ `--source-user`.

**Lệnh làm gì** (sáu bước in ra màn hình):

1. Đọc phiên bản của nguồn từ bảng `flyway_schema_history` của nó. Không có bảng này: hệ thống cũ, `V1`. Có: phiên bản cao nhất đã chạy (dòng mốc BASELINE `V1` do server SQL Server ghi cũng được). Lịch sử có migration chạy lỗi, thiếu phiên bản ở giữa, mô tả khác migration của server hoặc có phiên bản sau `V8` thì dừng, chưa đụng tới đích.
2. Kiểm tra đích trống.
3. Flyway tạo schema PostgreSQL đúng tới phiên bản của nguồn (ở mỗi phiên bản `V1`..`V8` schema PostgreSQL giống SQL Server).
4. Đối chiếu bảng, cột theo tên (không phân biệt hoa thường) và kiểu. Cột ở đích không có ở nguồn, cột ở nguồn sẽ bị mất, kiểu không chuyển được: dừng và liệt kê hết. Bảng chỉ có ở nguồn (ví dụ `sysdiagrams` của SSMS): bỏ qua, có cảnh báo. Khoá ngoại tạo chu trình giữa các bảng: dừng và liệt kê (schema hiện tại không có).
5. Chép mọi bảng (trừ lịch sử Flyway) theo thứ tự khoá ngoại, bảng cha trước, lô 500 dòng, trong **một giao dịch** ở đích. Nguồn được đọc trong một giao dịch SNAPSHOT (nếu CSDL bật `ALLOW_SNAPSHOT_ISOLATION`) hoặc SERIALIZABLE, nên mọi bảng được đọc tại cùng một thời điểm. Dòng mẫu do migration tạo ở đích (vai trò mẫu của V5...) được thay bằng dòng của nguồn. Kiểm tra số dòng từng bảng, đặt bộ đếm identity về mã lớn nhất + 1, rồi COMMIT.
6. Flyway migrate đích lên bản mới nhất: dữ liệu đi qua các migration còn lại (`V9`...) như khi server nâng cấp một CSDL đang chạy; `V10` chép ảnh sản phẩm ra `OMEGA_STORAGE_DIR` (nên thư mục đó phải đúng là thư mục server sẽ dùng, và sao lưu cùng CSDL). Cuối cùng in số dòng nguồn, đích của từng bảng và các cảnh báo.

**Đổi kiểu, chuẩn hoá:**

- `bit` → `true`/`false`; `varbinary`, `image` → `bytea`; `datetime`, `datetime2` → `timestamp` (micro giây); chữ tiếng Việt giữ nguyên.
- Kí tự NUL (`\u0000`) trong chuỗi: PostgreSQL không lưu được nên bị bỏ; cảnh báo ghi số giá trị bị bỏ ở từng cột.
- Mã ở cột khoá chính, khoá ngoại (và các cột mã cố ý không có khoá ngoại: mã trong nhật ký phân quyền, số chứng từ của thẻ kho, sổ công nợ) được đưa về **chữ hoa, bỏ khoảng trắng cuối**. SQL Server coi `nv01`, `NV01 `, `NV01` là một mã, nên dòng con trỏ được tới dòng cha khác hoa thường; PostgreSQL thì không. Server cũng đưa mã người dùng gõ về chữ hoa. Có chuẩn hoá thì có cảnh báo ghi số mã ở từng cột.
- Cột `varchar` cũ đã mất dấu trên SQL Server (`Product.color`, `ReturnOrder.reason`, ví dụ `Nhi?u màu`) được chép nguyên như vậy. Sửa màu bằng script ở mục [Cơ sở dữ liệu](#1-cơ-sở-dữ-liệu).

Muốn xem trước các mã chữ thường trên SQL Server: collation mặc định không phân biệt hoa thường nên `WHERE x <> UPPER(x)` luôn sai, phải so bằng collation nhị phân, ví dụ:

```sql
SELECT employeeID FROM Employee WHERE employeeID COLLATE Latin1_General_BIN2 <> UPPER(employeeID);
SELECT shiftID, accountID FROM Shift WHERE accountID COLLATE Latin1_General_BIN2 <> UPPER(accountID);
```

**Lệnh lỗi thì làm gì.** CSDL nguồn chỉ được đọc, không bao giờ bị sửa: dùng lại SQL Server được nếu cần. Lệnh in nguyên nhân kèm cách khôi phục:

- Lỗi trước bước 3 (không kết nối được, nguồn có migration lỗi, đích không trống...): đích chưa bị sửa. Sửa nguyên nhân rồi chạy lại.
- Lỗi ở bước 3, 4, 5 (ví dụ một dòng bị PostgreSQL từ chối, số dòng không khớp): giao dịch chép đã huỷ, **không dòng nào được ghi**, nhưng đích đã có bảng nên không còn trống. **Xoá và tạo lại CSDL đích**, sửa nguyên nhân, rồi chạy lại lệnh:

  ```sql
  DROP DATABASE omegabook WITH (FORCE);
  CREATE DATABASE omegabook OWNER omega ENCODING 'UTF8'
      LOCALE_PROVIDER icu ICU_LOCALE 'vi-VN' TEMPLATE template0;
  ```

  Dòng bị từ chối thường là khoá ngoại trỏ tới dòng không có (SQL Server vẫn giữ được dòng như vậy khi ràng buộc từng bị tắt bằng `NOCHECK`). Trên SQL Server, `DBCC CHECKCONSTRAINTS WITH ALL_CONSTRAINTS;` liệt kê các dòng đó để sửa hoặc xoá ở nguồn.
- Lỗi ở bước 6 (migrate lên bản mới nhất): dữ liệu **đã ghi đủ**, đích đang ở phiên bản của nguồn. Sửa nguyên nhân rồi khởi động server (Flyway tự migrate tiếp), hoặc xoá, tạo lại CSDL đích và chạy lại lệnh.

Chuyển xong thì chạy server với CSDL mới như bình thường. Nguồn ở `V1`..`V4` (chưa có phân quyền) hoặc chưa ai giữ vai trò Quản trị thì lần chạy đầu cần `OMEGA_BOOTSTRAP_ADMIN` (mục Cấu hình).

#### Dữ liệu mẫu cho máy dev (`db-load-sample`)

`omega-book-client/resources/script/data.sql` là dữ liệu mẫu của hệ thống cũ (2 cửa hàng, 10 nhân viên, 4 tài khoản, 101 khách hàng, 68 sản phẩm có ảnh, 8 hoá đơn, 4 đơn đổi trả), cú pháp **PostgreSQL**, viết cho schema `V1`. File được sinh từ bản T-SQL cũ và giữ đúng dữ liệu SQL Server lưu khi chạy bản đó (thời điểm `datetime` làm tròn như SQL Server, màu đã mất dấu như trên SQL Server), nên nạp file này hay chép bằng `db-transfer` từ SQL Server đã nạp bản T-SQL cho **cùng một CSDL**. Bản T-SQL cũ vẫn còn trong lịch sử git: `git show dc92a69:omega-book-client/resources/script/data.sql > data-sqlserver.sql`.

`db-load-sample <file.sql>` kiểm tra đích trống, Flyway tạo schema `V1`, chạy cả file trong **một giao dịch** (câu nào lỗi thì báo số dòng của câu đó trong file và không ghi gì), đặt lại bộ đếm identity, rồi migrate lên bản mới nhất. Nhờ vậy dữ liệu mẫu đi qua mọi migration như dữ liệu thật (tồn đầu kỳ V4, phân công vai trò theo chức danh V5, quầy V7, ảnh sản phẩm ra file trong `OMEGA_STORAGE_DIR` ở V10...). Lệnh tách câu theo `;` (hiểu chuỗi, chú thích, `$$`); file không được có `BEGIN`/`COMMIT` và lệnh riêng của `psql`.

Máy dev từ đầu (bash; PowerShell đặt biến bằng `$env:TEN = '...'` như trên):

```bash
docker run -d --name omega-postgres -p 5432:5432 \
  -e POSTGRES_USER=omega -e POSTGRES_PASSWORD=omega-dev -e POSTGRES_DB=omegabook \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale-provider=icu --icu-locale=vi-VN" \
  -v omega-postgres-data:/var/lib/postgresql postgres:18
mvn -pl omega-book-server -am package -DskipTests
export OMEGA_DB_PASSWORD=omega-dev           # URL, tài khoản mặc định: localhost:5432/omegabook, omega
java -jar omega-book-server/target/omega-book-server.jar db-load-sample omega-book-client/resources/script/data.sql
# Tài khoản mẫu giữ mật khẩu của hệ thống cũ. Đặt mật khẩu dev cho cửa hàng trưởng NV120032023002
# (server nhận mã MD5 kiểu cũ và băm lại bằng bcrypt ở lần đăng nhập đầu):
docker exec omega-postgres psql -U omega -d omegabook \
  -c "UPDATE Account SET password = md5('mat-khau-dev') WHERE employeeID = 'NV120032023002'"
OMEGA_BOOTSTRAP_ADMIN=NV120032023002 java -jar omega-book-server/target/omega-book-server.jar
```

Nạp lại từ đầu: `docker exec omega-postgres psql -U omega -d postgres -c "DROP DATABASE omegabook WITH (FORCE)" -c "CREATE DATABASE omegabook"` (CSDL mới theo collation ICU `vi-VN` của container), rồi chạy lại `db-load-sample`.

## Lộ trình

| Giai đoạn | Nội dung | Trạng thái |
|---|---|---|
| 1 | Nền tảng, Đăng nhập, Bán hàng | Xong |
| 2 | Danh mục: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu | Xong |
| 3 | Đơn bán, Đổi trả, Hoàn tiền (vai trò Kế toán) | Xong |
| 4 | Nhập hàng và Kho: tồn theo cửa hàng, thẻ kho, đơn đặt hàng, phiếu nhập, trả hàng NCC, chuyển kho, kiểm kê, xuất huỷ, công nợ NCC | Xong |
| 5 | Phân quyền theo vai trò và cửa hàng, quyền lẻ, Nhân viên (cả tạo tài khoản kế toán), Vai trò và quyền, nhật ký phân quyền | Xong |
| 6 | Khuyến mãi: tên, vòng đời, đồng giá, theo cửa hàng, đơn tối thiểu, giảm tối đa, hàng khuyến mãi không đổi trả, lịch sử | Xong |
| 7 | Ca thu ngân và quỹ tiền mặt: quầy, mở ca, nộp tiền giữa ca, kết ca đếm mù có đồng kiểm, kết toán ngày, phiếu hệ thống cũ; phiên đăng nhập, đăng xuất từ xa | Xong |
| 8 | Thống kê: doanh thu thuần, giá vốn, lợi nhuận gộp, VAT theo thuế suất, theo cửa hàng, so sánh kỳ; hàng hoá, hàng chậm bán, khuyến mãi, khách hàng, nhân viên; xuất Excel; gỡ RMI khỏi client | Xong |
| 9 | Nhập sản phẩm từ Excel theo file mẫu, có hình | Xong |
| 10 | Voucher: mỗi mã dùng một lần, phát hành theo đợt, sinh hoặc nhập mã đối tác, phát hành cho khách, in phiếu, chống dò mã, khôi phục mã khi trả cả hoá đơn, thống kê voucher | Xong |

Từ giai đoạn 8 mọi màn hình đã chuyển sang REST: `lib.jar`, `hibernate-core` đã gỡ khỏi client, có thể ngừng RMI server cũ.

