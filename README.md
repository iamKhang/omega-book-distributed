# Omega Book

Phần mềm quản lý nhà sách: client Swing cho nhân viên cửa hàng, server Spring Boot (REST), CSDL SQL Server.

Hệ thống đang được chuyển dần từ kiến trúc **Java RMI** cũ sang **REST**, mỗi giai đoạn chuyển một nhóm chức năng.
- **Giai đoạn 1:** phần nền (cấu trúc module, CSDL, đăng nhập, phân quyền, xử lí lỗi) và toàn bộ chức năng **Bán hàng**.
- **Giai đoạn 2:** **Danh mục**: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu.

## Kiến trúc

```
                    ┌──────────── REST/JSON + JWT ───────────┐
                    │  (Đăng nhập, Bán hàng, Danh mục)       ▼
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
| `omega-book-client` | Ứng dụng Swing (giao diện giữ nguyên). Đăng nhập, Bán hàng, Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu gọi REST; các màn hình còn lại tạm thời vẫn gọi RMI. |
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

Mọi thay đổi schema về sau phải là một file migration mới (`V3__mo_ta.sql`, ...). Không sửa file đã chạy.

| Migration | Nội dung |
|---|---|
| `V1__baseline.sql` | Schema của hệ thống cũ |
| `V2__catalog.sql` | Cột `Product.color` đổi từ `varchar` sang `nvarchar` (giữ được tiếng Việt); thêm chỉ mục `Customer.phoneNumber` |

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

Các tham số nghiệp vụ nằm trong `application.yml` (`omega.*`): múi giờ, thời hạn token, mã khách hàng mặc định, số đơn tạm tối đa, lịch tự xóa đơn tạm.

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

Các màn hình chưa chuyển (Đơn hàng, Đổi trả, Khuyến mãi, Nhân viên, Thống kê, Báo cáo, Quản lí phiên đăng nhập) vẫn cần RMI server cũ (`omega-book-source`) chạy như trước.

Các jar không có trên Maven Central (`lib.jar`, `swing-toast-notifications`, `custom-chart`) được lưu trong `omega-book-client/local-repo/`, Maven tự đọc từ đó.

## Test

```bash
mvn verify
```

- **Server:** unit test (tính giá, sinh mã, mật khẩu, escape chuỗi tìm kiếm) và test tích hợp chạy trên SQL Server thật bằng Testcontainers (image `mcr.microsoft.com/mssql/server:2022-latest`). Có các kịch bản đồng thời:
  - nhiều quầy cùng bán một sản phẩm sắp hết hàng: không được bán vượt tồn kho;
  - nhiều máy cùng thêm khách hàng có cùng số điện thoại: chỉ tạo được một;
  - sửa sản phẩm trong lúc quầy khác vừa bán: không ghi đè tồn kho.
- **Client:**
  - `ApiClient` và API danh mục: đọc JSON, ghép tham số tìm kiếm, tải nhiều trang, ảnh, phân loại lỗi, xử lí hết phiên;
  - xuất Excel (đọc lại file để kiểm tra);
  - hóa đơn PDF và tem mã vạch PDF;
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
| GET | `/api/products?id=&name=&kind=&bookCategory=&stationeryType=&outOfStock=&page=&size=` | Tìm sản phẩm: mã **bắt đầu bằng**, tên **chứa** (không phân biệt hoa thường), lọc theo loại/danh mục/hết hàng |
| POST | `/api/products` | Thêm sản phẩm. Mã và giá bán do server tạo. |
| PUT | `/api/products/{id}` | Sửa sản phẩm. Bắt buộc gửi `expectedInventory` (số tồn lúc mở sản phẩm), xem phần lưu ý bên dưới. |
| GET / PUT | `/api/products/{id}/image` | Tải / lưu ảnh. PUT gửi thẳng nội dung file (JPEG, PNG, GIF, tối đa 2 MB). |
| GET | `/api/customers?search=&gender=&rank=&ageGroup=&page=&size=` | Tìm khách hàng: mã hoặc số điện thoại **bắt đầu bằng**, hoặc tên **chứa** `search` |
| GET / POST | `/api/customers/{id}`, `/api/customers` | Xem / thêm khách hàng |
| PUT | `/api/customers/{id}` | Sửa thông tin cá nhân (không sửa được điểm) |
| GET / POST / PUT | `/api/brands`, `/api/brands/{id}` | Thương hiệu (`?search=` tìm theo mã, tên, quốc gia) |
| GET / POST / PUT | `/api/suppliers`, `/api/suppliers/{id}` | Nhà cung cấp (`?search=` tìm theo mã, tên, địa chỉ). **Thêm/sửa chỉ dành cho cửa hàng trưởng.** |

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

- **Giá bán do server tính** từ giá nhập, VAT và loại sản phẩm, và chỉ tính lại khi giá nhập, VAT hoặc nguồn gốc sách thay đổi. Vì vậy **29 sách ngoại văn trong dữ liệu cũ vẫn giữ giá theo hệ số 1.4** cho tới khi được sửa một trong ba trường đó. Muốn đồng loạt tính lại thì xem lại rồi chạy:

  ```sql
  UPDATE Product SET price = ROUND(costPrice * 1.6 * (1 + VAT / 100.0), 0)
  WHERE productType = 'Book' AND bookOrigin = 1;
  ```

- **Không đổi được loại sản phẩm** (sách ↔ văn phòng phẩm) của sản phẩm đã có, vì mã sản phẩm phụ thuộc vào loại. Ô "Loại" bị khóa khi đang mở một sản phẩm.
- **Tồn kho khi sửa sản phẩm:** client gửi kèm số tồn lúc mở sản phẩm. Nếu số tồn trong CSDL đã khác (thường là quầy khác vừa bán), server từ chối, không lưu gì, và màn hình tải lại số tồn mới để kiểm tra rồi lưu lại. Không đổi ô tồn kho thì không bị kiểm tra.
- **Ảnh sản phẩm** chỉ tải khi mở sản phẩm có ảnh (danh sách không còn kéo theo ảnh của mọi sản phẩm). Ảnh mới chọn được lưu khi bấm "Thêm"/"Cập nhật", hiển thị giữ đúng tỉ lệ.
- **Sau khi thêm sản phẩm**, danh sách chỉ hiện sản phẩm vừa thêm. Bấm làm mới để xem lại toàn bộ.
- **Khách hàng mặc định** (khách vãng lai) không sửa được.
- **Trùng số điện thoại:** thêm mới luôn kiểm tra. Khi sửa, chỉ kiểm tra nếu số điện thoại bị đổi, để vẫn sửa được những khách hàng đã trùng số trong dữ liệu cũ (CSDL mẫu có 4 số trùng). Bán hàng tra theo số trùng thì lấy khách có mã nhỏ nhất.
- **Xuất Excel khách hàng** xuất đúng danh sách đang hiển thị theo bộ lọc (bản cũ luôn xuất tất cả).
- **Tìm kiếm** không phân biệt hoa thường. Ký tự `%`, `_` được hiểu đúng là ký tự thường.

## Lộ trình

| Giai đoạn | Nội dung | Trạng thái |
|---|---|---|
| 1 | Nền tảng, Đăng nhập, Bán hàng | Xong |
| 2 | Danh mục: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu | Xong |
| Tiếp theo | Khuyến mãi, Đơn hàng/Đơn nhập, Đổi trả, Nhân viên, Báo cáo (kiểm tiền, kết toán), Thống kê, Quản lí phiên đăng nhập | Chưa làm |

Khi màn hình cuối cùng đã chuyển: gỡ `lib.jar` và `hibernate-core` khỏi client, rồi ngừng RMI server.

Các màn hình Tạo đơn nhập, Đổi trả... vẫn đọc sản phẩm, nhà cung cấp qua RMI cho tới giai đoạn của chúng. Dữ liệu dùng chung một CSDL nên vẫn thấy ngay thay đổi từ màn hình mới.
