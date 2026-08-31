# Nâng cấp từ hệ thống cũ

Tài liệu cho cửa hàng đang chạy **Omega Book bản cũ** (Java RMI, SQL Server) hoặc server REST các giai đoạn 1–8 trên SQL Server, cần chuyển sang bản hiện tại (REST, PostgreSQL 18). Cài mới từ đầu thì không cần đọc tài liệu này: xem [README](../README.md).

Nội dung:
- [Chuyển dữ liệu từ SQL Server](#chuyển-dữ-liệu-từ-sql-server-cũ-db-transfer) (`db-transfer`)
- [Dữ liệu cũ sau từng migration](#dữ-liệu-cũ-sau-từng-migration)
- [Hành vi thay đổi khi chuyển sang PostgreSQL](#hành-vi-thay-đổi-khi-chuyển-sang-postgresql)
- [Thay đổi so với hệ thống cũ, theo giai đoạn](#thay-đổi-so-với-hệ-thống-cũ-giai-đoạn-1) (lỗi đã sửa, cách kiểm tra, hành vi cần lưu ý)
- [Lộ trình đã thực hiện](#lộ-trình)

## Lịch sử chuyển đổi

Hệ thống được chuyển dần từ kiến trúc **Java RMI** sang **REST**, mỗi giai đoạn một nhóm chức năng; từ giai đoạn 8 client không còn gọi RMI, mã RMI server cũ (`omega-book-source`) đã xoá khỏi repo (xem lại trong lịch sử git nếu cần). Sau đó server chuyển từ SQL Server sang PostgreSQL 18, và client có thêm bản giao diện JavaFX ([kế hoạch](ke-hoach-chuyen-javafx.md)).

- **Giai đoạn 1:** phần nền (cấu trúc module, CSDL, đăng nhập, phân quyền, xử lí lỗi) và toàn bộ chức năng **Bán hàng**.
- **Giai đoạn 2:** **Danh mục**: Sản phẩm, Khách hàng, Nhà cung cấp, Thương hiệu.
- **Giai đoạn 3:** **Đơn bán, Đổi trả, Hoàn tiền**, thêm vai trò **Kế toán**.
- **Giai đoạn 4:** **Nhập hàng và Kho**, làm lại theo nghiệp vụ thực tế ([docs/nghiep-vu-nhap-hang-va-kho.md](nghiep-vu-nhap-hang-va-kho.md)):
  - tồn kho theo từng cửa hàng, có thẻ kho;
  - đơn đặt hàng, phiếu nhập kho, trả hàng nhà cung cấp;
  - chuyển kho, kiểm kê, xuất huỷ;
  - công nợ nhà cung cấp.
- **Giai đoạn 5:** **Phân quyền và Nhân viên** ([docs/phan-quyen.md](phan-quyen.md)):
  - mỗi nhân viên có nhiều vai trò, mỗi vai trò gán tại một cửa hàng hoặc toàn chuỗi;
  - cộng/trừ quyền lẻ cho từng người; vai trò tự tạo trên giao diện;
  - màn hình Quản lí nhân viên chuyển sang REST, thêm màn hình Vai trò và quyền, nhật ký phân quyền.
- **Giai đoạn 6:** **Khuyến mãi**, làm lại theo thực tế ([docs/nghiep-vu-khuyen-mai.md](nghiep-vu-khuyen-mai.md)):
  - chương trình có tên, vòng đời Nháp → Sắp diễn ra / Đang diễn ra → Đã kết thúc / Đã dừng, lịch sử thao tác;
  - giảm %, giảm tiền, đồng giá; áp dụng toàn chuỗi hoặc một số cửa hàng; đơn tối thiểu, giảm tối đa, khách lẻ;
  - hàng khuyến mãi không đổi trả (tuỳ chương trình), hàng lỗi đổi 1-1; mỗi dòng hoá đơn ghi chương trình đã hưởng.
- **Giai đoạn 7:** **Ca thu ngân, quỹ tiền mặt, phiên đăng nhập**, làm lại theo thực tế ([docs/nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md)):
  - quầy thu ngân; mở ca, nộp tiền giữa ca, kết ca **đếm mù** có người đồng kiểm xác nhận bằng mật khẩu;
  - mọi hoá đơn thanh toán trong ca đang mở của quầy; kết toán ngày của cửa hàng, đối soát máy POS ngân hàng;
  - phiên đăng nhập ghi cửa hàng, máy, cách kết thúc; quản lý đăng xuất từ xa.
- **Giai đoạn 8:** **Thống kê**, làm lại theo thực tế ([docs/nghiep-vu-thong-ke.md](nghiep-vu-thong-ke.md)):
  - doanh thu thuần chưa VAT, đủ chuỗi từ tiền hàng tới lợi nhuận gộp (giá vốn lúc bán), VAT theo thuế suất;
  - theo cửa hàng, so sánh kỳ trước, cùng kỳ năm trước; bấm vào con số để xem các chứng từ tạo nên nó;
  - năm màn hình Doanh thu, Hàng hoá (cả hàng chậm bán), Khuyến mãi, Khách hàng, Nhân viên; xuất Excel;
  - quyền xem thống kê, xem lợi nhuận theo cửa hàng; gỡ kết nối RMI khỏi client.

## Chuyển dữ liệu: `db-transfer`, `db-load-sample`

Hai lệnh dữ liệu chạy bằng chính file jar của server nhưng **không khởi động server** (không chạy lịch tự động, không gán Quản trị lúc khởi động): chỉ Java, JDBC và Flyway, nên chạy được trên CSDL trống. Lệnh đọc cấu hình giống server: CSDL đích là `OMEGA_DB_URL`, `OMEGA_DB_USERNAME`, `OMEGA_DB_PASSWORD` (`--target-url=`, `--target-user=` ghi đè URL, tài khoản), thư mục lưu trữ là `OMEGA_STORAGE_DIR`, và Flyway chạy với chính nhóm `spring.flyway` của `application.yml` (cùng thư mục migration, cùng placeholder `storageDir`), nên lệnh và server không thể chạy migration khác nhau.

- Cả hai **chỉ ghi vào CSDL PostgreSQL trống** (không bảng, không lịch sử Flyway; tiện ích do quản trị tạo sẵn thì được). Tạo CSDL như mục [Cơ sở dữ liệu](../README.md#2-cơ-sở-dữ-liệu) trước.
- Mật khẩu **không** nhận trên dòng lệnh (lộ trong lịch sử lệnh, danh sách tiến trình): mật khẩu SQL Server nguồn đọc từ `OMEGA_SOURCE_DB_PASSWORD`, mật khẩu PostgreSQL từ `OMEGA_DB_PASSWORD`. Gặp `--source-password=` hay `password=` trong JDBC URL, lệnh từ chối.
- Tiến trình, cảnh báo, bảng tổng kết in bằng tiếng Việt, mã UTF-8 (cửa sổ lệnh Windows: chạy `chcp 65001` trước). Mã thoát: `0` thành công, `1` lỗi, `2` sai cú pháp (kèm hướng dẫn, như `--help`).

### Chuyển dữ liệu từ SQL Server cũ (`db-transfer`)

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
- Cột `varchar` cũ đã mất dấu trên SQL Server (`Product.color`, `ReturnOrder.reason`, ví dụ `Nhi?u màu`) được chép nguyên như vậy. Sửa màu bằng script ở mục [Dữ liệu màu sắc đã hỏng từ trước](#dữ-liệu-màu-sắc-đã-hỏng-từ-trước).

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

Chuyển xong thì chạy server với CSDL mới như bình thường. Nguồn ở `V1`..`V4` (chưa có phân quyền) hoặc chưa ai giữ vai trò Quản trị thì lần chạy đầu cần `OMEGA_BOOTSTRAP_ADMIN` ([cấu hình server](../README.md#3-cấu-hình-server)).


Dữ liệu mẫu cho máy dev (`db-load-sample`): xem [docs/phat-trien.md](phat-trien.md#dữ-liệu-mẫu-cho-máy-dev-db-load-sample).

## Dữ liệu cũ sau từng migration

### Ảnh sản phẩm sau V10
- V10 đọc thư mục lưu trữ từ placeholder Flyway `storageDir` (`application.yml` gán bằng `omega.storage.dir`), nên **đặt `OMEGA_STORAGE_DIR` trước lần khởi động chạy V10**: ảnh cũ được ghi vào đó. Lệnh `db-transfer`, `db-load-sample` đọc cùng cấu hình nên ghi ảnh vào đúng thư mục đó; công cụ khác chạy migration (Flyway CLI...) cũng phải truyền placeholder này và ghi vào đúng thư mục server sẽ dùng.
- Mỗi ảnh cũ thành ảnh chính (vị trí 0) của sản phẩm, mã ảnh cố định theo mã sản phẩm, người thêm để trống, thời điểm thêm là lúc chạy V10 (giờ Việt Nam). Nội dung không nhận ra là JPEG, PNG hay GIF vẫn được giữ (đuôi `.bin`), log có cảnh báo kèm mã sản phẩm; nên xoá rồi thêm lại ảnh đó.
- V10 lỗi giữa chừng thì CSDL không đổi gì (bảng mới và cột `image` được khôi phục), các file đã ghi sẽ bị ghi đè đúng chỗ ở lần chạy lại. Kết thúc, log ghi số ảnh đã chép.

### Dữ liệu cũ sau V4
- Tồn kho cũ (một số chung cho cả chuỗi) trở thành **tồn đầu kỳ của ST001**; các cửa hàng khác bắt đầu từ 0. Ngày đưa vào dùng, mỗi cửa hàng nên mở một phiếu kiểm kê "Toàn bộ" để có số đúng.
- `Product.inventory` vẫn còn, giờ là tổng tồn bán được của cả chuỗi, do server cập nhật (giữ để tương thích dữ liệu cũ).
- Giá bán hiện tại được giữ làm giá bìa, giá vốn hiện tại làm giá vốn ban đầu.
- Đơn nhập cũ: Chờ → Đã đặt, Đã nhận → Hoàn tất (số đã nhận = số đặt), Huỷ → Đã huỷ. Cửa hàng nhận = cửa hàng của người lập. Đơn cũ không có phiếu nhập kho và không tạo công nợ.

### Khuyến mãi cũ sau V6
- Tên = mã cũ, áp dụng toàn chuỗi, trạng thái suy ra từ ngày, "Cho đổi trả" = không (chỉ ảnh hưởng hoá đơn bán sau khi cập nhật; hoá đơn cũ vẫn đổi trả như trước).
- Khuyến mãi hoá đơn cũ: đơn tối thiểu 0, không giảm tối đa, cộng dồn với giảm giá sản phẩm, "chỉ thành viên" từ hạng cũ, nên khách lẻ vẫn không được hưởng như trước.
- Chương trình đã bị "gỡ" bằng hệ thống cũ (sửa ngày) trông như chương trình kết thúc bình thường.
- RMI server cũ **không thêm được** khuyến mãi nữa (thiếu các cột bắt buộc mới). Màn hình RMI khuyến mãi đã bị gỡ khỏi client nên không ảnh hưởng.

### Đơn đổi trả của hệ thống cũ sau V3
- Đơn trả hàng đã xác nhận được ghi là **đã hoàn tiền** (bản cũ chi tiền mặt tại quầy), mã giao dịch `Hoàn tiền mặt tại quầy (hệ thống cũ)`. Chúng không vào danh sách chờ của kế toán.
- Đơn đang chờ của hệ thống cũ không có đủ thông tin (giá trị từng dòng, tài khoản ngân hàng), nên **chỉ từ chối được**. Cần lập lại đơn mới nếu khách vẫn muốn đổi trả.

### Phân quyền sau V5

 (chi tiết: [docs/phan-quyen.md](phan-quyen.md) mục 7):
- Mỗi nhân viên được phân công vai trò mẫu theo chức danh cũ, nên quyền **giống trước khi cập nhật**. Cột `Employee.role` chỉ còn là chức danh để hiển thị.
- V5 **không** tự gán Quản trị cho ai. Lần đầu chạy, đặt `OMEGA_BOOTSTRAP_ADMIN=<mã nhân viên>` (xem [cấu hình server](../README.md#3-cấu-hình-server)); người đó tạo vai trò, phân công cho người khác trên màn hình **Nhân viên › Vai trò và quyền** và **Quản lí nhân viên**.
- Tài khoản mới (kể cả kế toán) tạo ở **Nhân viên › Quản lí nhân viên**, không cần chèn SQL như giai đoạn 3, 4. Server sinh mật khẩu tạm, nhân viên đổi ở màn hình đăng nhập.

### Ca thu ngân sau V7

 (chi tiết: [docs/nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md) mục 6):
- Mỗi cửa hàng có sẵn **Quầy 1**, tiền lẻ đầu ca 1.765.000đ (số hệ thống cũ viết cứng), ngưỡng chênh lệch 0đ. Đổi ở **Quỹ tiền mặt › Quầy thu ngân**.
- Từ V7 **phải mở ca mới thanh toán được** (cả tiền mặt lẫn ATM). Sau khi cập nhật, mỗi quầy mở ca ở thanh ca trên đầu màn hình Bán hàng.
- Phiếu kiểm tiền `KTI…`, phiếu kết toán `KTO…` cũ giữ nguyên, chỉ xem ở **Quỹ tiền mặt › Phiếu hệ thống cũ**. RMI server cũ không lập được phiếu kiểu cũ nữa.
- Hoá đơn cũ được ghi cửa hàng theo cửa hàng hiện tại của nhân viên bán; không có ca, không vào kết toán ngày.
- Quyền `CASH_REPORT` thành `CASH_VIEW` ở mọi vai trò và quyền lẻ. Vai trò mẫu Cửa hàng trưởng thêm `CASH_MANAGE`, Kế toán và Xem toàn chuỗi thêm `CASH_VIEW`; Nhân viên bán hàng bỏ quyền xem quỹ (mở, kết ca bằng quyền bán hàng, đếm mù).
- Phiên đăng nhập cũ còn mở quá 1 ngày được đóng với cách kết thúc "Hết hạn".

### Dữ liệu màu sắc đã hỏng từ trước

 Trên SQL Server cột `color` cũ là `varchar`, nên chữ có dấu đã bị mất trước khi chạy V2 (ví dụ `Nhi?u màu`); chuyển sang PostgreSQL vẫn giữ nguyên chữ đã mất. Trong CSDL mẫu có 10/13 văn phòng phẩm như vậy. Migration không tự đoán lại chữ. Script gợi ý bên dưới (cú pháp PostgreSQL) cần **xem lại trước khi chạy**:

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

## Hành vi thay đổi khi chuyển sang PostgreSQL

Server chỉ còn chạy trên **PostgreSQL 18**, không chạy trên SQL Server nữa. Ở mỗi phiên bản `V1`..`V8`, schema PostgreSQL giống schema SQL Server cùng phiên bản: cùng bảng, cột, khoá, ràng buộc, kiểu tương đương (`bit` → `boolean`, `float` → `double precision`, `nvarchar(n)` → `varchar(n)`, `nvarchar(max)` → `text`, `datetime2` → `timestamp(6)`, `varbinary(max)` → `bytea`). Nhờ vậy dữ liệu chuyển sang được dù CSDL SQL Server đang ở phiên bản nào. Cấu hình mặc định đổi theo: `OMEGA_DB_URL` là `jdbc:postgresql://localhost:5432/omegabook`, `OMEGA_DB_USERNAME` là `omega` (xem [cấu hình server](../README.md#3-cấu-hình-server)).

- **Tìm kiếm không phân biệt dấu tiếng Việt**, ngoài hoa thường như trước: "sach" thấy "Sách", "dang" thấy "Đặng", "DANG VAN" thấy "Đặng Văn". Gõ có dấu hay không, bộ gõ dựng sẵn hay tổ hợp đều được. Áp dụng cho ô tìm theo chữ: tên, nhà xuất bản sản phẩm; tên khách hàng (ở màn hình Khách hàng, Hoá đơn, Đổi trả); tên nhân viên; tên sản phẩm ở Tồn kho; tên khuyến mãi; tên nhà cung cấp ở Đơn đặt hàng; số chứng từ NCC ở Phiếu nhập; Thương hiệu, Nhà cung cấp, Công nợ. Tìm theo mã, số điện thoại vẫn là "bắt đầu bằng"; `%`, `_` vẫn được tìm nguyên văn.
- **Mã gõ chữ thường vẫn khớp.** SQL Server so sánh không phân biệt hoa thường, PostgreSQL thì có. Mọi mã do hệ thống sinh đều là chữ hoa, nên server đưa mã người dùng gõ hoặc quét về chữ hoa và bỏ khoảng trắng hai đầu: mã nhân viên khi đăng nhập, đổi mật khẩu; mã sản phẩm, khách hàng, khuyến mãi, thương hiệu, nhà cung cấp, hoá đơn, đơn tạm, đơn đổi trả trên các màn hình và trong từng dòng hàng. Trước đây gõ mã sản phẩm chữ thường ở màn hình Bán hàng thì tính tiền, thanh toán bị lỗi; giờ dùng được.
- **Chặn trùng số điện thoại khách hàng** khi nhiều máy cùng thêm hoặc sửa vẫn như trước. Trước đây SQL Server khoá cả khoảng chỉ mục của số điện thoại; giờ server khoá theo chính số điện thoại (`pg_advisory_xact_lock`) tới hết giao dịch.
- **Tên vai trò, tên quầy:** server vẫn báo trùng khi hai tên chỉ khác hoa thường. Ràng buộc UNIQUE trong CSDL thì phân biệt hoa thường, nên hai người lưu **cùng lúc** hai tên chỉ khác hoa thường có thể cùng được lưu (rất hiếm, đổi tên lại là xong).
- **Sắp xếp chữ** theo collation của CSDL. Với ICU `vi-VN` như khuyên dùng, tên được xếp theo bảng chữ cái tiếng Việt (a, ă, â, b, c, d, đ, ...).
- **Thời điểm** lưu chính xác tới micro giây (SQL Server: 100 nano giây). Các thời điểm migration dùng (ngày ghi tồn đầu kỳ ở V4, mốc "quá 1 ngày" để đóng phiên đăng nhập cũ ở V7) tính theo giờ Việt Nam; trên SQL Server là giờ của máy chủ CSDL.
- **Thử lại khi xung đột:** gặp trùng khoá, deadlock hoặc xung đột tuần tự hoá (mã lỗi PostgreSQL `23505`, `40P01`, `40001`), server chạy lại giao dịch như trước.
- **Chỉ mục tìm kiếm** (`V9`): chỉ mục trigram trên tên, nhà xuất bản, mã sản phẩm và tên, mã, số điện thoại khách hàng, nên ô tìm kiếm vẫn nhanh khi dữ liệu lớn. Sinh mã kế tiếp (hoá đơn, ca, chứng từ...) dùng chỉ mục `text_pattern_ops`, không quét cả bảng.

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

Nghiệp vụ đầy đủ, lí do và nguồn tham khảo: [docs/nghiep-vu-nhap-hang-va-kho.md](nghiep-vu-nhap-hang-va-kho.md). Mục 8 của tài liệu ghi những chỗ bản cài đặt khác đề xuất.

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

Lý do làm lại và mô hình mới: [docs/phan-quyen.md](phan-quyen.md).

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
- **Chưa làm:** ẩn giá vốn theo quyền, giới hạn theo ngưỡng (giảm giá tối đa, duyệt đổi trả dưới bao nhiêu tiền), bắt buộc đổi mật khẩu tạm ở lần đăng nhập đầu (xem [docs/phan-quyen.md](phan-quyen.md) mục 8).

## Thay đổi so với hệ thống cũ (giai đoạn 6)

Lý do làm lại và các quyết định: [docs/nghiep-vu-khuyen-mai.md](nghiep-vu-khuyen-mai.md). Hai màn hình RMI (Khuyến mãi sản phẩm, Khuyến mãi hoá đơn) được thay bằng một màn hình **Khuyến mãi** hai thẻ.

### Quy tắc nghiệp vụ

- **Vòng đời:** tạo là nháp, kích hoạt mới có hiệu lực; "Sắp diễn ra", "Đang diễn ra", "Đã kết thúc" suy ra từ ngày (ngày kết thúc tính cả ngày đó). **Dừng** có hiệu lực ngay, ghi người dừng và lí do. Mọi lần tạo, sửa, kích hoạt, dừng đều ghi lịch sử.
- **Khuyến mãi sản phẩm:** giảm %, giảm tiền hoặc **đồng giá** trên mỗi sản phẩm; nhiều chương trình cùng chạy thì lấy cái giảm nhiều nhất. Thêm sản phẩm theo mã hoặc theo bộ lọc (loại, tên, danh mục, nhà xuất bản, loại văn phòng phẩm, thương hiệu).
- **Khuyến mãi hoá đơn:** đơn tối thiểu, giảm tối đa (với giảm %), đối tượng "Mọi khách" (cả khách lẻ) hoặc "Thành viên từ hạng …", tuỳ chọn "Không áp dụng cho hàng đang giảm giá". Màn hình Bán hàng gợi ý "Mua thêm X để được giảm Y".
- **Cửa hàng:** toàn chuỗi hoặc một số cửa hàng; chỉ giảm ở cửa hàng áp dụng. Cửa hàng trưởng chỉ quản lý chương trình của cửa hàng mình ([docs/phan-quyen.md](phan-quyen.md) mục 9).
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

Lý do làm lại và các quyết định: [docs/nghiep-vu-ca-va-quy-tien-mat.md](nghiep-vu-ca-va-quy-tien-mat.md). Năm màn hình RMI (Kiểm tiền, Kết toán, hai danh sách phiếu, Quản lí phiên đăng nhập) được thay bằng menu **Quỹ tiền mặt** (Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ, Quầy thu ngân), thanh ca trên màn hình Bán hàng và **Nhân viên › Phiên đăng nhập**.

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

Lý do làm lại và các quyết định: [docs/nghiep-vu-thong-ke.md](nghiep-vu-thong-ke.md). Ba màn hình RMI (Thống kê doanh thu, sản phẩm, khách hàng) được thay bằng năm màn hình REST: **Doanh thu, Hàng hoá, Khuyến mãi, Khách hàng, Nhân viên**, đều xuất được Excel.

### Quy tắc nghiệp vụ

- **Con số chính là doanh thu thuần chưa VAT**, luôn đi kèm cột doanh số gồm VAT (số trên hoá đơn) để đối chiếu với tiền thu. Chuỗi: tiền hàng (giá niêm yết × số lượng) → giảm giá sản phẩm → giảm giá hoá đơn → doanh số → hàng trả → hàng giao khi đổi → doanh số thuần → VAT (tách theo thuế suất từng dòng) → doanh thu thuần → giá vốn → lợi nhuận gộp.
- **Giảm giá hoá đơn chia cho các dòng theo tỉ lệ thành tiền**, đúng quy tắc tính tiền hoàn của đổi trả (giai đoạn 3), nên số theo sản phẩm, theo thuế suất cộng lại khớp tổng.
- **Hoá đơn** tính vào ngày thanh toán, tại cửa hàng của hoá đơn. **Đơn đổi trả** tính vào ngày xác nhận, tại cửa hàng nhận lại hàng, kỳ đã xem không bị sửa ngược; đổi hàng = trả hàng cũ + bán hàng mới (theo VAT của hàng mới).
- **Giá vốn** là giá vốn bình quân lúc bán, lấy từ thẻ kho (giai đoạn 4); hàng trả hoàn đúng giá vốn lúc bán. Hoá đơn không có giá vốn (trước giai đoạn 4) vào "Doanh thu chưa có giá vốn", không làm sai lợi nhuận gộp.
- **So sánh** với kỳ trước hoặc cùng kỳ năm trước (tháng trọn vẹn so với tháng trọn vẹn, kỳ đang chạy so với cùng số ngày); bỏ "chỉ tiêu" viết cứng.
- **Khách mới** = hoá đơn đầu tiên trong cả chuỗi nằm trong kỳ; khách lẻ không tính là thành viên.
- **Quyền:** `REPORT_VIEW`, `REPORT_PROFIT_VIEW` theo cửa hàng ([docs/phan-quyen.md](phan-quyen.md) mục 11). Nhân viên bán hàng không còn xem thống kê.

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
- **Chưa làm:** xem [docs/nghiep-vu-thong-ke.md](nghiep-vu-thong-ke.md) mục 7 (ABC, vòng quay kho, RFM, theo giờ trong ngày, in PDF...).

## Thay đổi so với hệ thống cũ (giai đoạn 9)

Lý do làm và các quyết định: [docs/nghiep-vu-nhap-san-pham-excel.md](nghiep-vu-nhap-san-pham-excel.md). Hệ thống cũ nhập Excel ngay trên client, không kiểm tra trước, không có ảnh, không nhận ra sản phẩm đã có. Màn hình **Sản phẩm** có thêm nút "Nhập từ Excel" và hai ô ISBN, Mã vạch.

### Quy tắc nghiệp vụ

- **Chỉ thêm mới.** Dòng có ISBN hoặc mã vạch trùng sản phẩm có sẵn thì bỏ qua ("Đã có SPxxxx"); hai dòng trong file trùng nhau là lỗi. Tồn kho và giá vốn bắt đầu từ 0, nhập hàng bằng phiếu nhập kho như cũ.
- **Kiểm tra trước, ghi sau.** Tải file lên chỉ kiểm tra; dòng lỗi không được ghi, dòng cảnh báo (có thể trùng sản phẩm có sẵn: sách cùng tên, tác giả và nhà xuất bản; văn phòng phẩm cùng tên và thương hiệu) vẫn ghi được. Lần tải lên chưa ghi hết hạn sau 24 giờ, huỷ được (`CANCELLED`).
- **File:** chỉ `.xlsx` theo file mẫu, tối đa 50 MB và 1.000 dòng (cộng hai sheet). Ô số ở cột ISBN, mã vạch được đọc đủ chữ số. Ảnh "đặt trong ô" (Place in Cell) của Excel 365 và ảnh `DISPIMG` của WPS chưa đọc được, dòng đó báo lỗi kèm cách sửa.
- **Ảnh:** ảnh nổi đặt trong ô cột "Ảnh" của dòng, tối đa 10 ảnh mỗi dòng, mỗi ảnh 5 MB, 40 triệu điểm ảnh; JPEG, PNG, GIF. Ảnh có cạnh dài hơn 1.600 pixel được thu nhỏ. Khi ghi, server **chép** ảnh tạm thành ảnh sản phẩm theo thứ tự trong ô (ảnh đầu là ảnh chính); dòng ghi lỗi thì ảnh đã chép bị xoá.
- **ISBN và mã vạch:** ISBN-10 hoặc 13 đúng số kiểm tra, ISBN-10 lưu dạng 13. Mã vạch EAN-8, UPC-A, EAN-13, GTIN-14 đúng số kiểm tra. Sách phải có một trong hai. Không trùng giữa các sản phẩm.
- **Quyền:** `PRODUCT_IMPORT` toàn chuỗi, vai trò mẫu: cửa hàng trưởng ([docs/phan-quyen.md](phan-quyen.md) mục 12).

### Hành vi cần lưu ý

- **Cửa sổ nhập:** "Tải file mẫu", chọn file để kiểm tra (có thanh tiến độ; client từ chối file trên 50 MB trước khi gửi), xem trước theo sheet với trạng thái, thông báo, ảnh thu nhỏ của dòng đang chọn, lọc theo trạng thái; "Nhập N dòng hợp lệ", rồi xem kết quả từng dòng và "Tải file lỗi". Tải file lên và ghi chờ tối đa 5 phút; quá giờ thì client tải lại kết quả để xem server đã ghi tới đâu. Đóng cửa sổ khi chưa ghi thì được hỏi có huỷ lần tải lên không.
- **Màn hình Bán hàng:** ô tìm nhận mã sản phẩm, ISBN hoặc mã vạch. Quét bằng máy quét khi con trỏ không ở ô nhập hay bảng nào cũng được: 8–14 chữ số (hoặc ISBN-10 có X) theo sau Enter được thêm vào giỏ.
- **Tìm sản phẩm** theo mã ở màn hình Sản phẩm khớp cả ISBN và mã vạch.
- **Chưa làm:** cập nhật sản phẩm có sẵn từ file, nhập kèm tồn và giá vốn, cập nhật ảnh hàng loạt (xem [docs/nghiep-vu-nhap-san-pham-excel.md](nghiep-vu-nhap-san-pham-excel.md) mục 7). Kiểm tra không trùng ISBN, mã vạch giữa hai cột (ISBN của sản phẩm này bằng mã vạch của sản phẩm khác) chỉ ở ứng dụng.

## Thay đổi so với hệ thống cũ (giai đoạn 10)

Lý do làm và các quyết định: [docs/nghiep-vu-voucher.md](nghiep-vu-voucher.md). Hệ thống cũ không có voucher (bảng `AcountingVoucher` cũ là phiếu kết toán, không liên quan). Thêm màn hình **Khuyến mãi › Voucher** và **Thống kê › Voucher**; menu Khuyến mãi thành menu có hai mục con.

### Quy tắc nghiệp vụ

- **Chỉ có mã giảm giá dùng một lần**, phát hành theo đợt. Phiếu quà tặng bán lấy tiền để sau.
- **Đợt:** nháp → đang chạy → đã dừng; "Hết hạn" suy ra từ ngày kết thúc. Giảm tiền hoặc % kèm giảm tối đa, đơn tối thiểu, thành viên từ hạng, theo cửa hàng, vô danh hoặc gắn khách. Hạn của mỗi mã = giao của khoảng ngày đợt và "N ngày từ khi phát hành", ghi vào mã lúc phát hành.
- **Mã:** tiền tố + 8 kí tự ngẫu nhiên + 1 kí tự kiểm tra, trong bảng 31 kí tự (không có 0, O, 1, I, L). Mã gõ sai một kí tự hoặc đảo hai kí tự liền nhau đều bị phát hiện. Mã đối tác nhập từ Excel: chữ và số, dài 4–20, không cần kí tự kiểm tra.
- **Trạng thái mã:** chưa phát hành → đã phát hành → đã dùng; huỷ được khi chưa dùng; "Hết hạn" suy ra từ ngày. Mã chưa phát hành không dùng được, mất phiếu lúc này không sao.
- **Tính tiền:** giảm giá sản phẩm → khuyến mãi hoá đơn (chỉ khi đợt cho dùng chung; không thì voucher **thay** khuyến mãi hoá đơn) → voucher trên phần còn lại của các dòng đủ điều kiện. Tiền giảm làm tròn tới đồng, không vượt tiền hàng, phần dư mất. Phần giảm chia cho các dòng theo tỉ lệ, phần lẻ vào dòng lớn nhất.
- **Mã chỉ bị đánh dấu đã dùng khi thanh toán**, trong cùng giao dịch ghi hoá đơn; báo giá chỉ kiểm tra. Mỗi hoá đơn tối đa một mã.
- **Đổi trả:** tiền hoàn là tiền khách thực trả cho dòng đó; phần voucher không bao giờ hoàn bằng tiền. Trả **toàn bộ** hoá đơn để hoàn tiền (đã xác nhận) thì mã trở lại "Đã phát hành" nếu còn hạn và đợt chưa dừng. Trả một phần, đổi hàng không khôi phục.
- **Chống dò mã:** 5 lần nhập sai (sai định dạng, không có, chưa phát hành, đã huỷ) trong 10 phút thì ô voucher của nhân viên bị khoá; quản lý mở khoá hoặc chờ hết 10 phút.
- **Quyền:** `VOUCHER_MANAGE`, `VOUCHER_EXPORT` theo cửa hàng ([docs/phan-quyen.md](phan-quyen.md) mục 13). Dùng mã khi bán chỉ cần `SALE_CREATE`.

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
- **Chưa làm:** phiếu quà tặng bán lấy tiền, mã thưởng sau khi mua, đổi điểm lấy voucher, gửi mã qua SMS/Zalo (xem [docs/nghiep-vu-voucher.md](nghiep-vu-voucher.md) mục 7). Danh sách đơn trên màn hình Quản lí đơn bán chưa có cột voucher (chỉ có ở chi tiết và file Excel).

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
