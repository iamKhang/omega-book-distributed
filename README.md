# Omega Book

Phần mềm quản lý nhà sách: client Swing cho nhân viên cửa hàng, server Spring Boot (REST), CSDL SQL Server.

Hệ thống đang được chuyển dần từ kiến trúc **Java RMI** cũ sang **REST**, mỗi giai đoạn chuyển một nhóm chức năng.
- **Giai đoạn 1:** phần nền (cấu trúc module, CSDL, đăng nhập, phân quyền, xử lí lỗi) và toàn bộ chức năng **Bán hàng**.
- **Giai đoạn 2:** **Danh mục**: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu.
- **Giai đoạn 3:** **Đơn bán, Đổi trả, Hoàn tiền**, thêm vai trò **Kế toán**.
- **Giai đoạn 4:** **Nhập hàng và Kho**, làm lại theo nghiệp vụ thực tế ([docs/nghiep-vu-nhap-hang-va-kho.md](docs/nghiep-vu-nhap-hang-va-kho.md)):
  - tồn kho theo từng cửa hàng, có thẻ kho;
  - đơn đặt hàng, phiếu nhập kho, trả hàng nhà cung cấp;
  - chuyển kho, kiểm kê, xuất huỷ;
  - công nợ nhà cung cấp.

## Kiến trúc

```
                    ┌──────────── REST/JSON + JWT ───────────┐
                    │  (Đăng nhập, Bán hàng, Danh mục,       ▼
                    │   Đơn bán, Đổi trả, Hoàn tiền,         │
                    │   Nhập hàng, Kho, Công nợ NCC)         │
 omega-book-client ─┤                               omega-book-server ──┐
   (Swing)          │                                 (Spring Boot)     │
                    └──────────── Java RMI ──────────┐                  ├──► SQL Server (OmegaBook2)
                       (các màn hình chưa chuyển)    ▼                  │
                                              omega-book-source ────────┘
                                                (RMI server cũ)
```

| Module | Vai trò |
|---|---|
| `omega-book-common` | Hợp đồng API dùng chung cho client và server: DTO (record), enum, mã lỗi, đường dẫn API. Không phụ thuộc framework. |
| `omega-book-server` | REST server Spring Boot 4: Spring Data JPA, Spring Security + JWT, Flyway. Mọi quy tắc nghiệp vụ và phân quyền nằm ở đây. |
| `omega-book-client` | Ứng dụng Swing. Đăng nhập, Bán hàng, Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu, Quản lí đơn bán, Đổi trả, Hoàn tiền, menu Nhập hàng và Kho gọi REST; các màn hình còn lại tạm thời vẫn gọi RMI. |
| `omega-book-source` | RMI server cũ, **không** nằm trong Maven build mới. Chỉ cần chạy khi dùng các màn hình chưa chuyển. |

## Yêu cầu

- JDK 21, Maven 3.9+
- SQL Server 2019 trở lên
- Docker: chỉ cần khi chạy test tích hợp của server (Testcontainers). Không có Docker thì các test này được bỏ qua.

## Chạy server

### 1. Cơ sở dữ liệu

Schema do **Flyway** quản lý (`omega-book-server/src/main/resources/db/migration`). Hibernate không còn tự sửa bảng.

- **Đã có CSDL của hệ thống cũ:** lần chạy đầu tiên Flyway ghi nhận mốc `V1` (baseline) và **không** chạy lại script tạo bảng, dữ liệu giữ nguyên.
- **CSDL mới, trống:** tạo database `OmegaBook2`, chạy server một lần để Flyway tạo bảng (V1), rồi nạp dữ liệu mẫu:

  ```bash
  sqlcmd -S localhost -U sa -P '<mật khẩu>' -C -i omega-book-client/resources/script/data.sql
  ```

Mọi thay đổi schema về sau phải là một file migration mới (`V5__mo_ta.sql`, ...). Không sửa file đã chạy.

| Migration | Nội dung |
|---|---|
| `V1__baseline.sql` | Schema của hệ thống cũ |
| `V2__catalog.sql` | Cột `Product.color` đổi từ `varchar` sang `nvarchar` (giữ được tiếng Việt); thêm chỉ mục `Customer.phoneNumber` |
| `V3__returns.sql` | Bỏ unique index trên `ReturnOrder.orderID` (một hóa đơn đổi trả nhiều lần); thêm cột giá trị hàng trả/hàng đổi, tiền khách trả thêm, tài khoản ngân hàng, trạng thái hoàn tiền, người xác nhận, điểm thay đổi; thêm `ReturnOrderDetail.restockQuantity` và bảng `ReturnOrderExchangeItem` (hàng đổi) |
| `V4__purchasing_inventory.sql` | Nhà cung cấp thêm liên hệ, mã số thuế, chiết khấu mặc định, số ngày nợ; bảng tồn theo cửa hàng `StockLevel` và thẻ kho `StockMovement`; đơn đặt hàng thêm trạng thái Nháp/Đang nhận/Đã đóng, cửa hàng nhận, số đã nhận; bảng phiếu nhập kho, trả hàng NCC, chuyển kho, kiểm kê, xuất huỷ, sổ công nợ NCC |

**Dữ liệu cũ sau V4:**
- Tồn kho cũ (một số chung cho cả chuỗi) trở thành **tồn đầu kỳ của ST001**; các cửa hàng khác bắt đầu từ 0. Ngày đưa vào dùng, mỗi cửa hàng nên mở một phiếu kiểm kê "Toàn bộ" để có số đúng.
- `Product.inventory` vẫn còn, giờ là tổng tồn bán được của cả chuỗi, do server cập nhật (các màn hình RMI chưa chuyển vẫn đọc cột này).
- Giá bán hiện tại được giữ làm giá bìa, giá vốn hiện tại làm giá vốn ban đầu.
- Đơn nhập cũ: Chờ → Đã đặt, Đã nhận → Hoàn tất (số đã nhận = số đặt), Huỷ → Đã huỷ. Cửa hàng nhận = cửa hàng của người lập. Đơn cũ không có phiếu nhập kho và không tạo công nợ.

**Đơn đổi trả của hệ thống cũ sau V3:**
- Đơn trả hàng đã xác nhận được ghi là **đã hoàn tiền** (bản cũ chi tiền mặt tại quầy), mã giao dịch `Hoàn tiền mặt tại quầy (hệ thống cũ)`. Chúng không vào danh sách chờ của kế toán.
- Đơn đang chờ của hệ thống cũ không có đủ thông tin (giá trị từng dòng, tài khoản ngân hàng), nên **chỉ từ chối được**. Cần lập lại đơn mới nếu khách vẫn muốn đổi trả.

**Tạo tài khoản kế toán.** Màn hình Nhân viên chưa chuyển sang REST, nên tạm thời tạo bằng SQL. Mật khẩu ban đầu dùng chữ không dấu, đăng nhập lần đầu xong thì đổi ở màn hình đăng nhập:

```sql
INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID)
VALUES (N'NV220002024001', N'Tên kế toán', N'Kế Toán', 1, '2000-01-01', 0, N'09xxxxxxxx', N'0xxxxxxxxxxx', N'TP HCM', N'ST001');
INSERT INTO Account (employeeID, password)
VALUES (N'NV220002024001', LOWER(CONVERT(varchar(32), HASHBYTES('MD5', 'MatKhauTam2026'), 2)));
```

**Dữ liệu màu sắc đã hỏng từ trước.** Cột `color` cũ là `varchar`, nên chữ có dấu đã bị mất trước khi chạy V2 (ví dụ `Nhi?u màu`). Trong CSDL mẫu có 10/13 văn phòng phẩm như vậy. V2 không tự đoán lại chữ. Script gợi ý bên dưới cần **xem lại trước khi chạy**:

```sql
UPDATE Product SET color = N'Nhiều màu'  WHERE color = N'Nhi?u màu';
UPDATE Product SET color = N'Hồng'       WHERE color = N'H?ng';
UPDATE Product SET color = N'Trắng'      WHERE color = N'Tr?ng';
UPDATE Product SET color = N'Xanh ngọc'  WHERE color = N'Xanh ng?c';
UPDATE Product SET color = N'Trong suốt' WHERE color = N'Trong su?t';
UPDATE Product SET color = N'Xanh dương' WHERE color = N'Xanh duong';
UPDATE Product SET color = N'Đen'        WHERE color = NCHAR(208) + N'en';  -- chữ Ð (U+00D0) chứ không phải Đ
SELECT productID, color FROM Product WHERE color LIKE N'%?%';             -- còn sót thì sửa tay
```

### 2. Cấu hình (biến môi trường)

| Biến | Mặc định | Ghi chú |
|---|---|---|
| `OMEGA_DB_URL` | `jdbc:sqlserver://localhost:1433;databaseName=OmegaBook2;encrypt=true;trustServerCertificate=true` | |
| `OMEGA_DB_USERNAME` | `sa` | |
| `OMEGA_DB_PASSWORD` | (trống) | Bắt buộc |
| `OMEGA_JWT_SECRET` | (trống) | Tối thiểu 32 kí tự. Bỏ trống thì mỗi lần khởi động sinh khóa ngẫu nhiên, nên mọi phiên đăng nhập mất hiệu lực khi restart. |
| `OMEGA_SERVER_PORT` | `8080` | |

Các tham số nghiệp vụ nằm trong `application.yml` (`omega.*`): múi giờ, thời hạn token, mã khách hàng mặc định, số đơn tạm tối đa, lịch tự xóa đơn tạm, hạn đổi trả và hạn hoàn tiền (`omega.returns.window-days`, `omega.returns.refund-days`, mặc định 7 ngày).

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
omega.rmi.url=rmi://localhost:
omega.rmi.port=7878
```

```bash
mvn -pl omega-book-client -am package -DskipTests
cd omega-book-client                     # bắt buộc: ảnh, font được đọc từ thư mục resources/
java -jar target/omega-book-client.jar
```

Hoặc chạy bằng Maven: `mvn -pl omega-book-client -am install -DskipTests`, sau đó `mvn -pl omega-book-client exec:exec`.

Các màn hình chưa chuyển (Tạo đơn nhập, Quản lí đơn nhập, Khuyến mãi, Nhân viên, Thống kê, Báo cáo, Quản lí phiên đăng nhập) vẫn cần RMI server cũ (`omega-book-source`) chạy như trước.

Các jar không có trên Maven Central (`lib.jar`, `swing-toast-notifications`, `custom-chart`) được lưu trong `omega-book-client/local-repo/`, Maven tự đọc từ đó.

## Test

```bash
mvn verify
```

- **Server:** unit test (tính giá, sinh mã, mật khẩu, escape chuỗi tìm kiếm) và test tích hợp chạy trên SQL Server thật bằng Testcontainers (image `mcr.microsoft.com/mssql/server:2022-latest`). Có các kịch bản đồng thời:
  - nhiều quầy cùng bán một sản phẩm sắp hết hàng: không được bán vượt tồn kho;
  - nhiều máy cùng thêm khách hàng có cùng số điện thoại: chỉ tạo được một;
  - sửa sản phẩm không bao giờ đụng tới tồn kho và giá vốn;
  - nhiều người cùng xác nhận một đơn đổi trả: chỉ một người thành công, kho và điểm chỉ đổi một lần.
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
- **Client:**
  - `ApiClient` và API danh mục: đọc JSON, ghép tham số tìm kiếm, tải nhiều trang, ảnh, phân loại lỗi, xử lí hết phiên;
  - xuất Excel (đọc lại file để kiểm tra);
  - API hóa đơn, đổi trả, hoàn tiền (tham số lọc, nội dung gửi đi, mã lỗi);
  - API nhập hàng, kho, công nợ (tham số lọc, đường dẫn và nội dung các thao tác, lỗi trả vượt công nợ);
  - hóa đơn PDF, phiếu đổi trả PDF và tem mã vạch PDF;
  - kiểm tra định dạng ảnh.

## API

### Giai đoạn 1

Mọi API (trừ đăng nhập và đổi mật khẩu) cần header `Authorization: Bearer <token>`. Token chỉ còn hiệu lực khi ca làm việc của nó còn mở.

| Method | Đường dẫn | Mô tả |
|---|---|---|
| POST | `/api/auth/login` | Đăng nhập, mở ca làm việc. `force: true` sẽ đăng xuất phiên ở máy khác. |
| POST | `/api/auth/logout` | Đóng ca làm việc |
| GET | `/api/auth/me` | Phiên hiện tại |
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
| GET | `/api/products?id=&name=&kind=&bookCategory=&stationeryType=&outOfStock=&page=&size=` | Tìm sản phẩm: mã **bắt đầu bằng**, tên **chứa** (không phân biệt hoa thường), lọc theo loại/danh mục/hết hàng. Từ giai đoạn 4 có `storeInventory` (tồn ở cửa hàng của người xem), "hết hàng" tính theo cửa hàng đó. |
| POST | `/api/products` | Thêm sản phẩm. Mã do server tạo. Từ giai đoạn 4: gửi giá bán (sách là giá bìa); tồn và giá vốn bắt đầu từ 0. |
| PUT | `/api/products/{id}` | Sửa sản phẩm. Từ giai đoạn 4: sửa được giá bán, không sửa được tồn kho và giá vốn. |
| GET | `/api/products/{id}/stock` | (Giai đoạn 4) Tồn bán được, hàng lỗi, tồn tối thiểu ở từng cửa hàng |
| GET / PUT | `/api/products/{id}/image` | Tải / lưu ảnh. PUT gửi thẳng nội dung file (JPEG, PNG, GIF, tối đa 2 MB). |
| GET | `/api/customers?search=&gender=&rank=&ageGroup=&page=&size=` | Tìm khách hàng: mã hoặc số điện thoại **bắt đầu bằng**, hoặc tên **chứa** `search` |
| GET / POST | `/api/customers/{id}`, `/api/customers` | Xem / thêm khách hàng |
| PUT | `/api/customers/{id}` | Sửa thông tin cá nhân (không sửa được điểm) |
| GET / POST / PUT | `/api/brands`, `/api/brands/{id}` | Thương hiệu (`?search=` tìm theo mã, tên, quốc gia) |
| GET / POST / PUT | `/api/suppliers`, `/api/suppliers/{id}` | Nhà cung cấp (`?search=` tìm theo mã, tên, địa chỉ). **Thêm/sửa chỉ dành cho cửa hàng trưởng.** Từ giai đoạn 4 có thêm `phone`, `email`, `taxCode`, `defaultDiscount` (% chiết khấu sách trên giá bìa), `paymentTermDays` (số ngày nợ, mặc định 30). |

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

Danh sách chứng từ đều nhận `q` (mã chứng từ), `storeId`, `from`, `to` (`yyyy-MM-dd`), `page`, `size`; mới nhất trước. Nhân viên bán hàng chỉ thấy cửa hàng của mình (tham số `storeId` bị bỏ qua); cửa hàng trưởng và kế toán thấy mọi cửa hàng khi không truyền `storeId`. Các thao tác ghi chỉ làm được trên chứng từ của cửa hàng mình.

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
| GET | `/api/supplier-returns?supplierId=&...`, `/api/supplier-returns/{id}` | Phiếu trả hàng NCC | Mọi vai trò |
| POST | `/api/supplier-returns` | Trả hàng NCC từ tồn bán được hoặc hàng lỗi; giá theo lần nhập gần nhất từ NCC đó; trừ công nợ | Cửa hàng trưởng |
| GET | `/api/transfers?status=&...`, `/api/transfers/{id}` | Phiếu chuyển kho (của cửa hàng gửi hoặc nhận) | Mọi vai trò |
| POST | `/api/transfers` | Lập phiếu = xuất đi ngay từ tồn bán được | Cửa hàng trưởng |
| POST | `/api/transfers/{id}/receive` | Cửa hàng nhận xác nhận số thực nhận (thiếu phải ghi chú) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/transfers/{id}/cancel` | Huỷ khi đang chuyển, hàng về lại cửa hàng gửi | Cửa hàng trưởng |
| GET | `/api/stocktakes?status=&...`, `/api/stocktakes/{id}` | Phiếu kiểm kê | Mọi vai trò |
| POST | `/api/stocktakes` | Mở phiếu: `{"kind": "BOOK"}`, `{"productIds": [...]}` hoặc `{}` (toàn bộ). Mỗi cửa hàng một phiếu đang mở | Cửa hàng trưởng |
| PUT | `/api/stocktakes/{id}/counts` | Ghi số đếm và nguyên nhân (lưu nhiều lần; `countedQuantity: null` xoá số đếm) | Cửa hàng trưởng, nhân viên bán hàng |
| POST | `/api/stocktakes/{id}/balance` | Cân bằng kho theo phần chênh lệch | Cửa hàng trưởng |
| POST | `/api/stocktakes/{id}/cancel` | Huỷ phiếu đang mở | Cửa hàng trưởng |
| GET / POST | `/api/write-offs`, `/api/write-offs/{id}` | Phiếu xuất huỷ (giá trị theo giá vốn) | Xem: mọi vai trò. Lập: cửa hàng trưởng |
| GET | `/api/payables?q=&outstandingOnly=` | Công nợ từng NCC: còn phải trả, quá hạn, hạn gần nhất | Cửa hàng trưởng, kế toán |
| GET | `/api/payables/{supplierId}`, `/api/payables/{supplierId}/transactions?page=&size=` | Công nợ một NCC; sổ chi tiết (nhập +, trả hàng −, thanh toán −) kèm số dư sau mỗi dòng | Cửa hàng trưởng, kế toán |
| POST | `/api/payables/{supplierId}/payments` | Ghi nhận thanh toán: `{"amount", "method": "BANK_TRANSFER"\|"CASH", "reference", "note"}`. Vượt số nợ: 422 `PAYMENT_EXCEEDS_BALANCE` | **Chỉ kế toán** |

Lỗi trả về theo chuẩn Problem Details (RFC 9457), kèm `code` (xem `ApiErrorCode`) và thông báo tiếng Việt trong `detail`.

## Thay đổi so với hệ thống cũ (giai đoạn 1)

### Kiến trúc

- Client không còn tự tính tiền hay ghi trực tiếp đối tượng Hibernate qua RMI. Server tính lại mọi con số khi thanh toán, nên số tiền thu không thể bị sửa từ phía client.
- Phân quyền được kiểm tra trên server (JWT có vai trò). Menu ở client chỉ để hiển thị.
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
  UPDATE Product SET price = ROUND(costPrice * 1.6 * (1 + VAT / 100.0), 0)
  WHERE productType = 'Book' AND bookOrigin = 1;
  ```

- **Không đổi được loại sản phẩm** (sách ↔ văn phòng phẩm) của sản phẩm đã có, vì mã sản phẩm phụ thuộc vào loại. Ô "Loại" bị khóa khi đang mở một sản phẩm.
- *(Bỏ ở giai đoạn 4: màn hình Sản phẩm không sửa tồn nữa.)* **Tồn kho khi sửa sản phẩm:** client gửi kèm số tồn lúc mở sản phẩm. Nếu số tồn trong CSDL đã khác (thường là quầy khác vừa bán), server từ chối, không lưu gì, và màn hình tải lại số tồn mới để kiểm tra rồi lưu lại. Không đổi ô tồn kho thì không bị kiểm tra.
- **Ảnh sản phẩm** chỉ tải khi mở sản phẩm có ảnh (danh sách không còn kéo theo ảnh của mọi sản phẩm). Ảnh mới chọn được lưu khi bấm "Thêm"/"Cập nhật", hiển thị giữ đúng tỉ lệ.
- **Sau khi thêm sản phẩm**, danh sách chỉ hiện sản phẩm vừa thêm. Bấm làm mới để xem lại toàn bộ.
- **Khách hàng mặc định** (khách vãng lai) không sửa được.
- **Trùng số điện thoại:** thêm mới luôn kiểm tra. Khi sửa, chỉ kiểm tra nếu số điện thoại bị đổi, để vẫn sửa được những khách hàng đã trùng số trong dữ liệu cũ (CSDL mẫu có 4 số trùng). Bán hàng tra theo số trùng thì lấy khách có mã nhỏ nhất.
- **Xuất Excel khách hàng** xuất đúng danh sách đang hiển thị theo bộ lọc (bản cũ luôn xuất tất cả).
- **Tìm kiếm** không phân biệt hoa thường. Ký tự `%`, `_` được hiểu đúng là ký tự thường.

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

Lỗi số 12 (thống kê số đơn đổi trả luôn ra 0, tổng tiền hoàn lọc theo tháng của hóa đơn gốc) thuộc màn hình Thống kê, sẽ sửa ở giai đoạn Thống kê.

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

## Lộ trình

| Giai đoạn | Nội dung | Trạng thái |
|---|---|---|
| 1 | Nền tảng, Đăng nhập, Bán hàng | Xong |
| 2 | Danh mục: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu | Xong |
| 3 | Đơn bán, Đổi trả, Hoàn tiền (vai trò Kế toán) | Xong |
| 4 | Nhập hàng và Kho: tồn theo cửa hàng, thẻ kho, đơn đặt hàng, phiếu nhập, trả hàng NCC, chuyển kho, kiểm kê, xuất huỷ, công nợ NCC | Xong |
| 5 | Khuyến mãi | Chưa làm |
| 6 | Nhân viên (cả tạo tài khoản kế toán), Quản lí phiên đăng nhập | Chưa làm |
| 7 | Báo cáo: kiểm tiền, kết toán | Chưa làm |
| 8 | Thống kê | Chưa làm |

Khi màn hình cuối cùng đã chuyển: gỡ `lib.jar` và `hibernate-core` khỏi client, rồi ngừng RMI server.

Các màn hình Khuyến mãi, Nhân viên, Báo cáo, Thống kê vẫn đọc dữ liệu qua RMI cho tới giai đoạn của chúng. Dữ liệu dùng chung một CSDL nên vẫn thấy ngay thay đổi từ màn hình mới.
