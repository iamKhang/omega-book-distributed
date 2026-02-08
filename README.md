# Omega Book

Phần mềm quản lý nhà sách: client Swing cho nhân viên cửa hàng, server Spring Boot (REST), CSDL SQL Server.

Hệ thống đang được chuyển dần từ kiến trúc **Java RMI** cũ sang **REST**, mỗi giai đoạn chuyển một nhóm chức năng.
**Giai đoạn 1** gồm phần nền (cấu trúc module, CSDL, đăng nhập, phân quyền, xử lí lỗi) và toàn bộ chức năng **Bán hàng**.

## Kiến trúc

```
                    ┌──────────── REST/JSON + JWT ───────────┐
                    │  (Đăng nhập, Bán hàng, Đơn lưu tạm)    ▼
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
| `omega-book-client` | Ứng dụng Swing (giao diện giữ nguyên). Màn hình Đăng nhập và Bán hàng gọi REST, các màn hình còn lại tạm thời vẫn gọi RMI. |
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

Mọi thay đổi schema về sau phải là một file migration mới (`V2__mo_ta.sql`, ...). Không sửa file đã chạy.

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

Các màn hình chưa chuyển (Đơn hàng, Đổi trả, Khuyến mãi, Sản phẩm, Nhân viên, Khách hàng, Thống kê, Báo cáo, Khác) vẫn cần RMI server cũ (`omega-book-source`) chạy như trước.

Các jar không có trên Maven Central (`lib.jar`, `swing-toast-notifications`, `custom-chart`) được lưu trong `omega-book-client/local-repo/`, Maven tự đọc từ đó.

## Test

```bash
mvn verify
```

- **Server:** unit test (tính giá, sinh mã, mật khẩu) và test tích hợp chạy trên SQL Server thật bằng Testcontainers (image `mcr.microsoft.com/mssql/server:2022-latest`). Có cả kịch bản nhiều quầy cùng bán một sản phẩm sắp hết hàng: không được bán vượt tồn kho.
- **Client:** `ApiClient` (đọc JSON, phân loại lỗi, xử lí hết phiên) và xuất hóa đơn PDF.

## API giai đoạn 1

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

## Lộ trình

Các giai đoạn tiếp theo chuyển lần lượt các nhóm chức năng còn dùng RMI: Sản phẩm, Khách hàng, Khuyến mãi, Đơn hàng/Đơn nhập, Đổi trả, Nhân viên, Báo cáo (kiểm tiền, kết toán), Thống kê, Quản lí ca/Nhà cung cấp/Thương hiệu. Khi màn hình cuối cùng đã chuyển, gỡ `lib.jar`, `hibernate-core` khỏi client và ngừng RMI server.

Lỗi đã biết, sẽ xử lí trong giai đoạn tương ứng: giá sách ngoại văn được tính với hệ số 1.4 thay vì 1.6 (chức năng Sản phẩm).
