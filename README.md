# Omega Book

[![CI](https://github.com/iamKhang/omega-book-distributed/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/iamKhang/omega-book-distributed/actions/workflows/ci.yml)

**Omega Book** là phần mềm quản lý bán hàng cho **chuỗi nhà sách**: bán tại quầy (POS), danh mục sách và văn phòng phẩm, kho theo từng cửa hàng, nhập hàng và công nợ nhà cung cấp, khuyến mãi, voucher, ca thu ngân, quỹ tiền mặt, phân quyền nhân viên và thống kê.

Hệ thống gồm một **server** đặt ở văn phòng hoặc máy chủ của chuỗi, và **ứng dụng máy quầy** chạy trên máy tính của từng cửa hàng. Mọi máy quầy dùng chung một CSDL, nên tồn kho, giá, khuyến mãi và báo cáo luôn khớp giữa các cửa hàng.

- [Tính năng](#tính-năng)
- [Kiến trúc](#kiến-trúc)
- [Cài đặt](#cài-đặt): server, CSDL, dữ liệu ban đầu, ứng dụng máy quầy
- [Triển khai bằng Docker / Coolify](docs/trien-khai-coolify.md): cả bộ (PostgreSQL, server, bản web) bằng Docker Compose, tự triển khai khi đẩy lên `main`
- [Cấu hình POS](#cấu-hình-pos): quầy thu ngân, quỹ tiền mặt, nhân viên, máy quét, in hoá đơn, giao diện
- [Vận hành](#vận-hành): sao lưu, nâng cấp
- [CI](#ci)
- [Tài liệu](#tài-liệu)

## Tính năng

**Bán hàng tại quầy**
- Tìm sản phẩm theo tên (không cần gõ dấu), mã, ISBN hoặc quét mã vạch; lưới sản phẩm có ảnh.
- Giỏ hàng sửa số lượng trên dòng; đơn tạm (lưu tạm, mở lại), mặc định tối đa 5 đơn mỗi nhân viên.
- Khách hàng theo số điện thoại, tích điểm và hạng thành viên; thêm khách mới ngay tại quầy.
- Tự áp dụng khuyến mãi sản phẩm và khuyến mãi hoá đơn tốt nhất; nhập voucher.
- Thanh toán tiền mặt (chọn số tờ từng mệnh giá khách đưa, tự tính tiền thối và cách thối) hoặc thẻ qua máy POS ngân hàng; xuất hoá đơn PDF, in lại.
- **Chuyển khoản VietQR qua PayOS** và **ví MoMo** (tuỳ chọn, bật bằng biến môi trường): máy quầy hiện mã QR, đếm ngược tới khi mã hết hạn, tự hoàn tất đơn và in hoá đơn khi cổng báo đã nhận tiền. Tiền tới muộn, sai số tiền được giữ lại để đối soát, không bao giờ mất (xem [Thanh toán PayOS / MoMo](#thanh-toán-payos--momo)).
- Làm được bằng bàn phím: phím tắt cho mọi thao tác (`F9` thanh toán, `F2` lưu tạm, `F7` voucher...).

**Ca thu ngân và quỹ tiền mặt**
- Nhiều quầy mỗi cửa hàng; phải mở ca mới thanh toán được.
- Nộp tiền giữa ca có quản lý xác nhận; kết ca **đếm mù** theo mệnh giá, có người đồng kiểm xác nhận bằng mật khẩu.
- Chênh lệch quá ngưỡng phải giải trình và chờ quản lý duyệt.
- Kết toán ngày của cửa hàng, đối soát với máy POS ngân hàng; in phiếu kết ca, phiếu kết toán.
- **Phiếu thu, phiếu chi** ngoài bán hàng (bản web): chi lặt vặt từ két, thu hoàn tạm ứng, bổ sung tiền lẻ; phiếu chi vượt hạn mức có quản lí duyệt ngay tại quầy, không chi quá tiền trong két, tiền phải có khi kết ca tự trừ / cộng; in phiếu có số tiền bằng chữ ([docs/quy-tien-mat.md](docs/quy-tien-mat.md)).
- Tiền chuyển khoản PayOS, ví MoMo tính riêng theo từng hình thức, không vào tiền phải có của két; màn hình **Đối soát thanh toán** liệt kê mọi giao dịch qua cổng, tô màu giao dịch lệch, ghi cách xử lí.

**Đơn bán, đổi trả, hoàn tiền**
- Tra cứu hoá đơn, in lại, xuất Excel.
- Đổi trả trong hạn (mặc định 7 ngày, đổi ở Cài đặt hệ thống): trả một phần, hàng lỗi, đổi sang hàng khác; server tự tính tiền hoàn hoặc tiền khách trả thêm.
- Quản lý duyệt hoặc từ chối đơn đổi trả; kế toán chuyển khoản hoàn tiền và ghi mã giao dịch. Hoá đơn trả bằng ví MoMo được hoàn thẳng về ví qua API hoàn tiền của MoMo.

**Danh mục**
- Sách và văn phòng phẩm: nhiều ảnh mỗi sản phẩm, ISBN, mã vạch, VAT, giá vốn.
- In tem mã vạch; **nhập hàng loạt từ Excel** theo file mẫu, có ảnh, xem trước và báo lỗi từng dòng.
- Khách hàng, nhà cung cấp (chiết khấu, số ngày nợ), thương hiệu.

**Nhập hàng và kho**
- Tồn kho riêng từng cửa hàng, thẻ kho, báo cáo nhập – xuất – tồn, cảnh báo dưới tồn tối thiểu.
- Đơn đặt hàng → nhận hàng nhiều đợt (giá vốn bình quân) → công nợ nhà cung cấp, thanh toán trừ khoản cũ nhất trước.
- Trả hàng nhà cung cấp, chuyển kho giữa cửa hàng, kiểm kê (quét mã để đếm), xuất huỷ.

**Khuyến mãi và voucher**
- Chương trình khuyến mãi có vòng đời (nháp, sắp diễn ra, đang diễn ra, đã kết thúc, đã dừng) và lịch sử.
- Giảm %, giảm tiền, đồng giá; theo cửa hàng; đơn tối thiểu, giảm tối đa; chọn hàng khuyến mãi không đổi trả.
- Voucher theo đợt: sinh mã hoặc nhập mã đối tác, phát hành cho khách, in phiếu; mỗi mã dùng một lần; khoá ô voucher khi nhập sai nhiều lần (mặc định 5 lần trong 10 phút, chống dò mã).

**Nhân viên và phân quyền**
- Mỗi nhân viên có nhiều vai trò, mỗi vai trò gán ở một cửa hàng hoặc toàn chuỗi; cộng, trừ quyền lẻ từng người.
- Vai trò tự tạo trên giao diện; nhật ký mọi thay đổi quyền.
- Theo dõi phiên đăng nhập (cửa hàng, máy), đăng xuất từ xa.

**Quản trị hệ thống**
- Thêm, sửa cửa hàng ngay trên giao diện: cửa hàng mới có sẵn "Quầy 1", cài đặt quỹ mặc định, bán được ngay.
- Ngừng hoạt động cửa hàng đã đóng (chặn khi còn ca, chứng từ dở); lịch sử, thống kê vẫn giữ.
- Cài đặt hệ thống (hạn đổi trả, đơn tạm, khoá voucher, giới hạn ảnh) có hiệu lực ngay, không khởi động lại server.
- Thông tin doanh nghiệp (tên, mã số thuế, hotline, lời chào...) in trên hoá đơn và các phiếu.

**Thống kê**
- Doanh thu thuần, giá vốn, lợi nhuận gộp, VAT theo thuế suất.
- Theo cửa hàng, so với kỳ trước hoặc cùng kỳ năm trước; bấm vào con số để xem chứng từ.
- Các báo cáo: hàng hoá (cả hàng chậm bán), khuyến mãi, voucher, khách hàng, nhân viên; biểu đồ, xuất Excel.

**Giao diện**
- Ứng dụng máy quầy có chế độ sáng và tối; đổi màu ngay trong ứng dụng hoặc bằng file.
- Chỉ hiện các chức năng nhân viên có quyền; tìm nhanh màn hình bằng `Ctrl+K`.

Mô tả từng màn hình: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md).

## Kiến trúc

```
  Máy quầy (mỗi cửa hàng)                     Máy chủ
 ┌──────────────────────────┐            ┌─────────────────────┐      ┌───────────────┐
 │ Omega Book (JavaFX)      │──REST/JSON─►│ omega-book-server   │─────►│ PostgreSQL 18 │
 │ máy quét, trình xem PDF  │   + JWT    │ (Spring Boot)       │      └───────────────┘
 └──────────────────────────┘            │ thư mục ảnh sản phẩm│
                                         └─────────────────────┘
```

- **Server** (`omega-book-server`) giữ mọi quy tắc nghiệp vụ và phân quyền. Máy quầy chỉ hiển thị và gọi API, nên đổi giá hay quyền có hiệu lực ngay ở mọi cửa hàng.
- **Ứng dụng máy quầy** có hai bản dùng chung server và cấu hình:
  - `omega-book-client-fx`: giao diện **JavaFX**, bản khuyên dùng;
  - `omega-book-client`: giao diện **Swing** cũ, vẫn đầy đủ chức năng và được giữ song song.
- **Bản web** (`omega-book-web`, Angular + PrimeNG): đủ mọi màn hình của máy quầy JavaFX trên trình duyệt ([kế hoạch](docs/ke-hoach-chuyen-angular.md); việc còn lại như in nhiệt, ngăn kéo tiền ở mục 19; đăng nhập bằng cookie HttpOnly ở mục 20). Gồm đăng nhập, khung menu theo quyền, trang chủ, đăng kí máy quầy web, **Bán hàng** (giỏ, khuyến mãi, voucher, đơn tạm, tiền mặt theo tờ, ATM, PayOS, MoMo, in hoá đơn), thanh ca (mở ca, nộp tiền, kết ca), **Hàng hoá** (sản phẩm có ảnh, nhập sản phẩm từ Excel, in tem mã vạch, xuất Excel, thương hiệu, nhà cung cấp), **Khách hàng**, **Đơn hàng và đổi trả** (quản lí đơn bán, in lại hoá đơn, tạo và xác nhận đơn đổi trả, hoàn tiền), **Nhập hàng và kho** (đặt hàng, nhận hàng, trả nhà cung cấp, công nợ, tồn kho, thẻ kho, chuyển kho, kiểm kê, xuất huỷ), **Khuyến mãi và voucher** (chương trình khuyến mãi sản phẩm và hoá đơn; đợt voucher: sinh hoặc nhập mã từ Excel, phát hành, huỷ mã, in phiếu, xuất Excel, tra mã, mở khoá nhập voucher), **Quỹ tiền mặt** (ca thu ngân: xem, giải trình và xác nhận chênh lệch, kết ca hộ, in phiếu kết ca; kết toán ngày có phiếu PDF; phiếu thu, phiếu chi có duyệt vượt hạn mức, in phiếu, xuất Excel; quầy và cài đặt quỹ; đối soát PayOS / MoMo; phiếu hệ thống cũ), **Nhân sự** (nhân viên: thêm, sửa, cho thôi việc, đặt lại mật khẩu, phân quyền theo cửa hàng; vai trò và quyền, nhật ký phân quyền; phiên đăng nhập, đăng xuất từ xa), **Thống kê** (doanh thu có so sánh kỳ, biểu đồ, chứng từ của từng ngày; hàng hoá, hàng chậm bán; khuyến mãi; voucher; khách hàng; nhân viên; xuất Excel) và chỉ số hôm nay ở trang chủ, **Quản trị hệ thống** (cửa hàng: thêm, sửa, ngừng / cho hoạt động lại; cài đặt hệ thống có lịch sử; thông tin doanh nghiệp in trên phiếu, có xem trước; phiên bản máy quầy: tải gói đã ký, phát hành, thu hồi, phiên bản tối thiểu, máy đang đăng nhập) và trang **Giao diện** (sáng / tối, mẫu màu, chọn màu, kiểm tương phản). nginx phục vụ trang và chuyển `/api` về server (cùng một địa chỉ). Xem [Cài bản web](#7-cài-bản-web).
- **Trình cập nhật** (`omega-book-launcher`, nằm trong bộ cài máy quầy): tải bản JavaFX mà quản trị đã phát hành trên server, kiểm tra chữ ký rồi mới chạy, giữ bản trước để quay lại khi lỗi (xem [Cài ứng dụng máy quầy](#6-cài-ứng-dụng-máy-quầy) và [Phát hành bản máy quầy](#phát-hành-bản-máy-quầy)).
- Cấu trúc mã nguồn, build và test: [docs/phat-trien.md](docs/phat-trien.md). Danh sách API: [docs/api.md](docs/api.md).

## Cài đặt

Cách nhanh nhất cho máy chủ có Docker: [docs/trien-khai-coolify.md](docs/trien-khai-coolify.md) (Docker Compose trên Coolify, hoặc `docker compose up` ở bất kì máy nào; Coolify lo https và triển khai lại mỗi lần đẩy lên `main`). Các mục dưới là cách cài tay từng phần.

### 1. Yêu cầu

| Thành phần | Yêu cầu |
|---|---|
| Máy chủ | JDK 21; PostgreSQL 18 (cùng máy hoặc máy khác) có tiện ích `unaccent` và `pg_trgm` (có sẵn trong bản cài chuẩn và image Docker `postgres:18`; một số bản Linux để trong gói `postgresql-contrib`) |
| Máy quầy | Windows 10+, macOS 12+ hoặc Linux 64-bit (Ubuntu 22.04+, Debian 12+); kết nối mạng tới server; trình xem PDF để in hoá đơn. Bộ cài có sẵn Java, không cần cài thêm |
| Máy build | JDK 21, Maven 3.9+; bản web: Node 24 LTS (hoặc 22.22.3+), npm |
| Bản web | Máy chủ web nginx (cùng máy với server hoặc máy khác), chứng chỉ https; máy quầy dùng Chrome, Edge hoặc Firefox bản mới |

Build một lần trên máy build:

```bash
mvn -pl omega-book-server,omega-book-client-fx -am package -DskipTests
```

Kết quả:
- `omega-book-server/target/omega-book-server.jar`
- `omega-book-client-fx/target/omega-book-client-fx.jar` kèm thư mục `omega-book-client-fx/target/lib/`

Thư viện JavaFX trong `lib/` là bản của hệ điều hành máy build. Máy quầy dùng hệ điều hành khác thì build trên máy cùng hệ điều hành, hoặc chọn nền tảng khi build, ví dụ `-Djavafx.platform=win` cho Windows.

### 2. Cơ sở dữ liệu

Tạo tài khoản và CSDL bằng `psql` với tài khoản quản trị (`postgres`). Nên dùng mã hoá UTF8 và collation ICU tiếng Việt, để tên được sắp theo bảng chữ cái tiếng Việt:

```sql
CREATE ROLE omega LOGIN PASSWORD '<mật khẩu>';
CREATE DATABASE omegabook OWNER omega ENCODING 'UTF8'
    LOCALE_PROVIDER icu ICU_LOCALE 'vi-VN' TEMPLATE template0;
```

Hoặc chạy PostgreSQL bằng Docker. Tài khoản này là superuser của container, nên chỉ dùng cho máy thử hoặc cửa hàng nhỏ:

```bash
docker run -d --name omega-postgres --restart unless-stopped -p 5432:5432 \
  -e POSTGRES_USER=omega -e POSTGRES_PASSWORD='<mật khẩu>' -e POSTGRES_DB=omegabook \
  -e POSTGRES_INITDB_ARGS="--encoding=UTF8 --locale-provider=icu --icu-locale=vi-VN" \
  -v omega-postgres-data:/var/lib/postgresql postgres:18
```

Không cần tạo bảng: lần khởi động đầu, server tự tạo schema bằng Flyway.

### 3. Cấu hình server

Server đọc cấu hình từ biến môi trường:

| Biến | Mặc định | Ghi chú |
|---|---|---|
| `OMEGA_DB_URL` | `jdbc:postgresql://localhost:5432/omegabook` | JDBC URL của PostgreSQL |
| `OMEGA_DB_USERNAME` | `omega` | Chủ CSDL (tạo bảng, tiện ích khi chạy migration) |
| `OMEGA_DB_PASSWORD` | (trống) | **Bắt buộc** |
| `OMEGA_JWT_SECRET` | (trống) | **Nên đặt**, tối thiểu 32 kí tự. Bỏ trống thì mỗi lần khởi động sinh khoá ngẫu nhiên, nên mọi máy quầy bị đăng xuất khi restart server. |
| `OMEGA_SERVER_PORT` | `8080` | Cổng HTTP |
| `OMEGA_STORAGE_DIR` | `./omega-data` | Thư mục lưu ảnh sản phẩm. Nên đặt đường dẫn tuyệt đối. Server tự tạo thư mục và **dừng ngay nếu không ghi được**. Với `OMEGA_STORAGE_TYPE=s3` thư mục chỉ còn giữ file tạm (nhập Excel, gói phát hành đang kiểm tra). |
| `OMEGA_STORAGE_TYPE` | `local` | Nơi lưu ảnh sản phẩm và file bản phát hành máy quầy: `local` (thư mục `OMEGA_STORAGE_DIR`) hoặc `s3` (bucket S3 / MinIO riêng tư; bản web được chuyển hướng `302` tới địa chỉ ảnh có chữ ký trên tên miền S3). Chi tiết: [Lưu file và ảnh trên S3/MinIO](docs/trien-khai-coolify.md#lưu-file-và-ảnh-trên-s3minio). |
| `OMEGA_S3_ENDPOINT` | (trống) | Địa chỉ server gọi S3 / MinIO, ví dụ `https://s3.example.vn`. **Bắt buộc khi `s3`** (thiếu thì server dừng ngay với thông báo nêu tên biến). |
| `OMEGA_S3_ACCESS_KEY`, `OMEGA_S3_SECRET_KEY` | (trống) | Khoá truy cập S3 / MinIO, **bắt buộc khi `s3`**. Chỉ đặt bằng biến môi trường; không bao giờ được ghi log. |
| `OMEGA_S3_BUCKET` | `omega-book` | Tên bucket. Server tự tạo (riêng tư) nếu chưa có. |
| `OMEGA_S3_REGION` | `us-east-1` | Vùng dùng để ký yêu cầu (MinIO giữ mặc định). |
| `OMEGA_S3_PATH_STYLE` | `true` | `true`: `endpoint/bucket/khoá` (MinIO); `false`: `bucket.endpoint/khoá` (AWS S3). |
| `OMEGA_S3_PUBLIC_URL` | như `OMEGA_S3_ENDPOINT` | Địa chỉ S3 mà trình duyệt thấy; địa chỉ ảnh có chữ ký (hết hạn sau 15 phút) được ký cho tên máy này. Phải được cho phép trong CSP `img-src` của bản web (`OMEGA_IMG_ORIGIN` của image `web`, hoặc sửa `nginx/snippets/omega-security-headers.conf`). |
| `OMEGA_STORAGE_MIGRATE_LOCAL` | `false` | `true` với `s3`: lúc khởi động chép mọi file CSDL đang trỏ tới từ `OMEGA_STORAGE_DIR` lên S3 nếu chưa có (chạy lại được, không xoá file trên đĩa); xong thì bỏ. |
| `OMEGA_RELEASE_PUBLIC_KEY` | (trống) | Khoá công khai phát hành bản máy quầy: đường dẫn file `release-public-key.txt` hoặc nội dung Base64 của nó (xem [Phát hành bản máy quầy](#phát-hành-bản-máy-quầy)). Chưa đặt thì tải gói lên được nhưng không phát hành được. Đặt sai (file hỏng) thì server dừng ngay. |
| `OMEGA_ALLOW_DEV_CLIENTS` | `false` | `true`: bản JavaFX build từ mã nguồn (phiên bản `dev`) vẫn đăng nhập được khi đã đặt phiên bản tối thiểu. Chỉ bật trên server thử nghiệm. |
| `OMEGA_INITIAL_ADMIN_ENABLED` | `true` | Lần chạy đầu, khi CSDL **chưa có nhân viên nào**: tự tạo cửa hàng `ST001`, "Quầy 1", khách lẻ và một tài khoản **Quản trị hệ thống** (xem bước 5). `false`: không tự tạo. |
| `OMEGA_INITIAL_ADMIN_ID`, `OMEGA_INITIAL_ADMIN_PASSWORD` | `admin`, `admin` | Tên đăng nhập (3 đến 32 chữ cái không dấu, chữ số, `.` `-` `_`; không phân biệt hoa thường) và mật khẩu ban đầu của tài khoản đó. Chỉ đọc ở lần tạo; có nhân viên rồi thì không còn tác dụng. **Đổi mật khẩu ngay sau khi đăng nhập.** |
| `OMEGA_INITIAL_STORE_NAME`, `OMEGA_INITIAL_STORE_ADDRESS` | `Omega Book`, (trống) | Tên, địa chỉ cửa hàng `ST001` tạo cùng lúc. |
| `OMEGA_DEMO_DATA` | `false` | `true`: lúc khởi động tạo dữ liệu mẫu cho bản trình diễn, một lần, chỉ trên CSDL vừa khởi tạo (chưa có hoá đơn, sản phẩm). Xem [docs/du-lieu-mau.md](docs/du-lieu-mau.md) |
| `OMEGA_BOOTSTRAP_ADMIN` | (trống) | Mã nhân viên được gán vai trò **Quản trị hệ thống** khi khởi động, **chỉ khi chưa ai có vai trò này**. Dùng khi CSDL đã có nhân viên (chuyển từ hệ thống cũ, hoặc tạo tay bằng SQL, xem bước 5), sau đó bỏ được. |
| `OMEGA_PUBLIC_BASE_URL` | (trống) | Địa chỉ server nhìn từ Internet (`https://...`, không có `/` cuối), để PayOS, MoMo gọi về khi khách trả xong. Bỏ trống: server tự hỏi cổng (chậm hơn vài giây). Xem [Thanh toán PayOS / MoMo](#thanh-toán-payos--momo). |
| `OMEGA_PAYOS_CLIENT_ID`, `OMEGA_PAYOS_API_KEY`, `OMEGA_PAYOS_CHECKSUM_KEY` | (trống) | Khoá kênh thanh toán payOS. Thiếu một trong ba thì không có nút PayOS ở máy quầy. |
| `OMEGA_PAYOS_BASE_URL` | `https://api-merchant.payos.vn` | Chỉ đổi khi chạy thử với máy chủ giả. |
| `OMEGA_MOMO_PARTNER_CODE`, `OMEGA_MOMO_ACCESS_KEY`, `OMEGA_MOMO_SECRET_KEY` | (trống) | Khoá đối tác MoMo. Thiếu một trong ba thì không có nút MoMo. |
| `OMEGA_FORWARD_HEADERS` | `none` | `native` khi server chạy sau nginx (bản web): đọc `X-Forwarded-For`, `X-Forwarded-Proto` để ghi đúng địa chỉ máy ở Phiên đăng nhập. Chỉ bật khi cổng của server **không** mở thẳng ra ngoài (chỉ nginx gọi được) |
| `OMEGA_COOKIE_SECURE` | `true` | Mọi cookie của bản web (phiên đăng nhập `OMEGA_SESSION`, chống CSRF `XSRF-TOKEN`, báo đã đăng nhập, mã máy quầy) có cờ `Secure`: trình duyệt chỉ gửi qua https, nên **bản web thật phải chạy https**. Chỉ đặt `false` khi thử bản web trên `http://` ở máy khác `localhost` (trình duyệt coi `http://localhost` là an toàn) |
| `OMEGA_DEVICE_COOKIE_SECURE` | `true` | Tên cũ của `OMEGA_COOKIE_SECURE`, chỉ đọc khi không đặt `OMEGA_COOKIE_SECURE` |
| `OMEGA_API_DOCS` | `false` | `true`: mở `/v3/api-docs` (mô tả OpenAPI, không cần đăng nhập) để sinh client cho bản web. Máy chủ thật nên để `false` |
| `OMEGA_SWAGGER_UI` | `false` | `true` (cùng `OMEGA_API_DOCS=true`): mở trang thử API `/swagger-ui/index.html`. Chỉ cho máy phát triển |
| `OMEGA_MOMO_ENDPOINT` | `https://test-payment.momo.vn` | Môi trường **thử** của MoMo (mặc định). Đổi thành `https://payment.momo.vn` khi dùng thật, cùng với khoá thật. |

Các tham số khác nằm trong `omega-book-server/src/main/resources/application.yml`, nhóm `omega.*`. Muốn đổi mà không build lại, đặt file `application.yml` chứa các khoá cần đổi cạnh file jar, hoặc truyền `--omega.time-zone=...` khi chạy.

Các khoá ghi **Cài đặt hệ thống** đã chuyển lên giao diện (**Quản trị hệ thống › Cài đặt hệ thống**, xem [bên dưới](#quản-trị-hệ-thống)): giá trị trong `application.yml` chỉ là **giá trị mặc định** ghi vào CSDL ở lần khởi động đầu tiên có khoá đó; sau đó sửa trên giao diện, có hiệu lực ngay. Đổi khoá trong `application.yml` không còn tác dụng với giá trị đã có trong CSDL (chỉ đổi giá trị mặc định hiện cạnh ô).

| Khoá | Mặc định | Ý nghĩa |
|---|---|---|
| `omega.time-zone` | `Asia/Ho_Chi_Minh` | Múi giờ tính ngày làm việc, báo cáo |
| `omega.security.jwt.ttl` | `12h` | Thời hạn đăng nhập trên máy quầy |
| `omega.sales.max-drafts-per-employee` | `5` | **Cài đặt hệ thống.** Số đơn tạm tối đa mỗi nhân viên |
| `omega.sales.draft-cleanup.max-age` | `24h` | **Cài đặt hệ thống** (theo giờ). Đơn tạm cũ hơn mức này tự xoá. `omega.sales.draft-cleanup.enabled` (bật, tắt việc tự xoá) vẫn ở file cấu hình |
| `omega.returns.window-days` | `7` | **Cài đặt hệ thống.** Hạn đổi trả tính từ ngày mua |
| `omega.returns.refund-days` | `7` | **Cài đặt hệ thống.** Hạn kế toán hoàn tiền đơn đổi trả |
| `omega.catalog.max-images-per-product` | `10` | **Cài đặt hệ thống.** Số ảnh tối đa mỗi sản phẩm |
| `omega.catalog.max-image-bytes` | `5MB` | **Cài đặt hệ thống** (theo MB). Dung lượng tối đa mỗi ảnh |
| `omega.vouchers.max-failed-attempts`, `failed-attempt-window` | `5`, `10m` | **Cài đặt hệ thống** (lần, phút). Nhập sai voucher quá số lần này trong khoảng thời gian này thì khoá ô voucher của thu ngân, quản lý mở khoá |
| `omega.product-import.max-rows`, `max-file-size` | `1000`, `50MB` | Giới hạn file Excel nhập sản phẩm (gắn với giới hạn tải file của server nên vẫn ở file cấu hình) |

### 4. Chạy server

Linux, macOS:

```bash
export OMEGA_DB_PASSWORD='<mật khẩu>'
export OMEGA_JWT_SECRET='<chuỗi ngẫu nhiên tối thiểu 32 kí tự>'
export OMEGA_STORAGE_DIR=/srv/omega-data
java -jar omega-book-server.jar
# Kiểm tra: http://<máy chủ>:8080/actuator/health trả {"status":"UP"}
```

Windows (PowerShell): đặt biến bằng `$env:OMEGA_DB_PASSWORD = '<mật khẩu>'` rồi chạy cùng lệnh `java -jar`.

Server cần chạy liên tục. Trên Linux có thể tạo dịch vụ systemd, ví dụ `/etc/systemd/system/omega-book.service`:

```ini
[Unit]
Description=Omega Book server
After=network-online.target postgresql.service

[Service]
User=omega
WorkingDirectory=/opt/omega-book
EnvironmentFile=/etc/omega-book.env
ExecStart=/usr/bin/java -jar /opt/omega-book/omega-book-server.jar
Restart=on-failure

[Install]
WantedBy=multi-user.target
```

Sau đó ghi các biến `OMEGA_*` vào `/etc/omega-book.env`, đặt quyền đọc chỉ cho người chạy dịch vụ vì file chứa mật khẩu, rồi chạy `systemctl enable --now omega-book`. Mở cổng `8080` trên tường lửa cho các máy quầy.

### 5. Dữ liệu ban đầu

Chọn một trong ba trường hợp:

- **Đang dùng Omega Book bản cũ (SQL Server):** chuyển dữ liệu bằng lệnh `db-transfer`, xem [docs/nang-cap-tu-he-thong-cu.md](docs/nang-cap-tu-he-thong-cu.md).
- **Muốn dùng thử với dữ liệu mẫu** (2 cửa hàng, 68 sản phẩm có ảnh...): lệnh `db-load-sample`, xem [docs/phat-trien.md](docs/phat-trien.md#dữ-liệu-mẫu-cho-máy-dev-db-load-sample).
- **Muốn một bản trình diễn đầy đủ dữ liệu** (3 cửa hàng, hơn 400 sản phẩm có ảnh, khoảng 6 tháng bán hàng, quỹ, kho, công nợ, khuyến mãi...): khởi động server với `OMEGA_DEMO_DATA=true` trên CSDL vừa khởi tạo (chưa có hoá đơn, sản phẩm), xem [docs/du-lieu-mau.md](docs/du-lieu-mau.md).
- **Cài mới:** không phải làm gì. Lần khởi động đầu, khi CSDL chưa có nhân viên nào, server tự tạo cửa hàng `ST001` ("Omega Book") với "Quầy 1", khách lẻ `KH000000000` và tài khoản **`admin`**, mật khẩu **`admin`**, giữ vai trò **Quản trị hệ thống** (mọi quyền ở mọi cửa hàng).

Đăng nhập `admin` / `admin` (không phân biệt hoa thường; mã lưu trong hệ thống là `ADMIN`) rồi **đổi mật khẩu ngay** ở màn hình đăng nhập (mật khẩu mới ít nhất 8 kí tự, có chữ hoa, chữ thường và số): chừng nào chưa đổi, ai vào được server cũng đăng nhập được với toàn quyền. Sau đó làm phần còn lại trên giao diện: điền **Quản trị hệ thống › Thông tin doanh nghiệp** (in trên hoá đơn), sửa tên, địa chỉ cửa hàng và thêm các cửa hàng khác ở **Quản trị hệ thống › Cửa hàng** (mỗi cửa hàng mới có sẵn "Quầy 1" và cài đặt quỹ mặc định), tạo nhân viên, phân quyền, thêm quầy, nhập sản phẩm (có thể nhập từ Excel).

Đổi tên đăng nhập, mật khẩu, tên cửa hàng ban đầu: đặt `OMEGA_INITIAL_ADMIN_ID`, `OMEGA_INITIAL_ADMIN_PASSWORD`, `OMEGA_INITIAL_STORE_NAME`, `OMEGA_INITIAL_STORE_ADDRESS` **trước lần khởi động đầu** ([Cấu hình server](#3-cấu-hình-server)). Server chỉ tạo khi chưa có nhân viên nào và không bao giờ sửa tài khoản đã có.

<details>
<summary>Cách cũ: tự tạo bằng SQL (chỉ khi đặt <code>OMEGA_INITIAL_ADMIN_ENABLED=false</code>)</summary>

Chạy server một lần để Flyway tạo bảng, dừng server, rồi tạo cửa hàng đầu tiên, tài khoản quản trị đầu tiên và khách lẻ bằng `psql`:

```sql
-- Cửa hàng đầu tiên (mã do bạn đặt, nên theo dạng ST001 để cửa hàng thêm sau trên giao diện tự lấy ST002, ST003...).
-- Không cần tạo quầy: khi khởi động, server tự tạo "Quầy 1" (mã ST001-Q1) cho cửa hàng chưa có quầy nào.
INSERT INTO Store (storeID, name, address) VALUES ('ST001', 'Omega Book Gò Vấp', '12 Nguyễn Văn Bảo, Gò Vấp, TP HCM');

-- Nhân viên quản trị đầu tiên và mật khẩu tạm 'doi-mat-khau-ngay'
-- (server nhận mã MD5 lần đầu rồi tự băm lại bằng bcrypt)
INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID)
VALUES ('NV119902026001', 'Quản trị', 'Quản trị', true, '1990-01-01', true, '0900000000', '000000000000', '', 'ST001');
INSERT INTO Account (employeeID, password) VALUES ('NV119902026001', md5('doi-mat-khau-ngay'));

-- Khách lẻ (bắt buộc: hoá đơn không có khách dùng mã này)
INSERT INTO Customer (customerID, name, dateOfBirth, gender, phoneNumber, score, address)
VALUES ('KH000000000', 'Khách lẻ', '2000-01-01', true, '0000000000', 0, '');
```

Khởi động lại server với `OMEGA_BOOTSTRAP_ADMIN=NV119902026001`. Người này đăng nhập, đổi mật khẩu ở màn hình đăng nhập, rồi làm tiếp trên giao diện như trên.

</details>

### 6. Cài ứng dụng máy quầy

**Cách khuyên dùng: bộ cài Omega Book** (trình cập nhật + Java thu gọn; client JavaFX tải từ server). Người quản trị đóng bộ cài một lần cho mỗi hệ điều hành ([Đóng bộ cài](#đóng-bộ-cài-máy-quầy)) và phát hành bản client trên server ([Phát hành bản máy quầy](#phát-hành-bản-máy-quầy)). Trên máy quầy:

| Hệ điều hành | Cài | Dữ liệu của máy (bản đã tải, nhật kí, địa chỉ server) |
|---|---|---|
| macOS | Mở `OmegaBook-<phiên bản>.dmg`, kéo **OmegaBook** vào Applications (hoặc chạy `.pkg`) | `~/Library/Application Support/OmegaBook` |
| Windows | Chạy `OmegaBook-<phiên bản>.msi` (cài cho người dùng hiện tại, không cần quyền quản trị) | `%LOCALAPPDATA%\OmegaBook` |
| Linux | `sudo apt install ./omegabook_<phiên bản>_amd64.deb` | `~/.local/share/omegabook` |

Bộ cài không hỏi gì. **Lần mở đầu tiên**:
1. Trình cập nhật hỏi địa chỉ server (ví dụ `http://192.168.1.10:8080`), trừ khi bộ cài đã đóng kèm địa chỉ; địa chỉ được lưu vào thư mục dữ liệu.
2. Ghim khoá công khai phát hành đi kèm bộ cài (hiện dấu vân tay trong nhật kí). Từ đó máy chỉ chạy bản có chữ ký đúng khoá này, kể cả khi sau này cài đè bộ cài khác khoá.
3. Tải bản mới nhất đã phát hành cho hệ điều hành của máy, kiểm tra chữ ký và SHA-256 từng file, rồi mở ứng dụng. Server chưa phát hành bản nào thì báo rõ và không mở gì.

Những lần sau: mỗi lần mở, trình cập nhật hỏi server có bản mới không; có thì tải (tải dở lần trước thì tải tiếp), kiểm tra rồi mới chuyển sang bản mới. Không kết nối được server, hoặc bản mới không qua kiểm tra: mở bản đã cài và báo lí do trên màn hình đăng nhập. Đổi địa chỉ server: sửa `omega.server.url` trong file `omega-book-client.properties` ở thư mục dữ liệu, hoặc xoá file đó để được hỏi lại. Nhật kí: `logs/launcher.log` (trình cập nhật) và `logs/client.log` (ứng dụng) trong thư mục dữ liệu.

Tuỳ chọn thêm cho ứng dụng (ví dụ vẽ bằng phần mềm) đặt trong cùng file `omega-book-client.properties` ở thư mục dữ liệu: `client.jvm-options=-Dprism.order=sw -Xmx2g` (chỉ nhận `-D…` và `-X…`).

**Cách thủ công** (máy dev, hoặc khi chưa có bộ cài): chép `omega-book-client-fx.jar` và thư mục `lib/` (để cạnh nhau) vào máy quầy, cần JDK/JRE 21. Tạo file `omega-book-client.properties` trong thư mục chạy ứng dụng:

```properties
omega.server.url=http://<máy chủ>:8080
```

Chạy ứng dụng:

```bash
java -jar omega-book-client-fx.jar
```

Trên Windows nên tạo lối tắt (shortcut) với lệnh `javaw -jar omega-book-client-fx.jar` và ô "Start in" là thư mục chứa jar. Bản chạy thủ công không tự cập nhật: khi server đặt phiên bản tối thiểu, bản cũ bị chặn đăng nhập và màn hình đăng nhập hướng dẫn chép bản mới bằng tay. Bản build từ mã nguồn mang phiên bản `dev` (xem `OMEGA_ALLOW_DEV_CLIENTS`).

Địa chỉ server cũng đặt được bằng `-Domega.server.url=...` hoặc biến môi trường `OMEGA_SERVER_URL`. Thứ tự ưu tiên là tham số `-D`, rồi biến môi trường, rồi file.

| Tuỳ chọn (`java <tuỳ chọn> -jar ...`) | Ý nghĩa |
|---|---|
| `-Domega.server.url=http://may-chu:8080` | Địa chỉ server |
| `-Dprism.order=sw` | Vẽ bằng phần mềm: dùng khi máy không có card đồ hoạ, hoặc màn hình bị đen hay nhấp nháy |
| `-Domega.scanner.maxGapMillis=150` | Khoảng cách tối đa giữa hai phím của máy quét mã vạch (xem [Máy quét](#máy-quét-mã-vạch)) |
| `-Domega.theme.file=đường/dẫn.properties` | Dùng file màu khác (xem [Giao diện](#giao-diện-và-màu-sắc)) |
| `-Domega.motion=false` | Tắt hiệu ứng chuyển động |
| `-Domega.update.checkMinutes=30` | Bao lâu hỏi server có bản mới một lần khi đang chạy (phút, tối thiểu 1) |

Bản Swing cũ chạy với cùng file cấu hình (không tự cập nhật, không bị chặn bởi phiên bản tối thiểu). Build bằng `mvn -pl omega-book-client -am package -DskipTests`, rồi chạy `java -jar target/omega-book-client.jar` trong thư mục `omega-book-client/`, vì bản này đọc ảnh và icon từ thư mục `resources/`.

### 7. Cài bản web

Build trên máy build (cần Node, npm):

```bash
cd omega-book-web
npm ci
npm run build        # kết quả: omega-book-web/dist/omega-book-web/browser/
```

Triển khai với nginx (cùng nguồn: trang web và `/api` một địa chỉ, không cần CORS):

1. Chép `dist/omega-book-web/browser/` lên máy chủ web, ví dụ `/srv/omega-book-web/browser/`.
2. Chép `omega-book-web/nginx/snippets/*` vào `/etc/nginx/snippets/` và `omega-book-web/nginx/omega-book.conf` vào `/etc/nginx/conf.d/`; sửa `server_name`, chứng chỉ, `root` và địa chỉ server (`upstream omega_api`, mặc định `127.0.0.1:8080`).
3. `sudo nginx -t && sudo systemctl reload nginx`.
4. Chạy server với `OMEGA_FORWARD_HEADERS=native` và để cổng 8080 chỉ nginx gọi được (tường lửa, hoặc chạy server với `--server.address=127.0.0.1` khi nginx cùng máy).
5. Trang phải chạy **https** (mẫu đã chuyển http sang https): bản web đăng nhập bằng cookie HttpOnly `Secure` (`OMEGA_COOKIE_SECURE=true`, mặc định), trình duyệt không gửi cookie này qua http. Đặt bản web ở một tên miền riêng (không chung tên miền cha với trang khác không tin cậy).

Cấu hình mẫu đã có: trả `index.html` cho mọi đường dẫn của ứng dụng; file có mã băm trong tên cache một năm, `index.html` không cache (triển khai bản mới là máy quầy nhận ngay ở lần tải trang sau); gzip; header bảo mật và CSP chặt (chỉ script của chính trang, thẻ `<style>` phải mang nonce nginx tạo cho từng yêu cầu); chặn `/v3/api-docs`, `/swagger-ui` từ ngoài. Bản web không có phiên bản tối thiểu như máy quầy JavaFX: luôn là bản nginx đang phục vụ; nếu đang mở trang cũ khi server đổi API thì trang hiện "Cần tải lại trang".

Chạy thử trên máy phát triển (không cần nginx): chạy server ở cổng 8080 (mở bằng `http://localhost` thì để `OMEGA_COOKIE_SECURE` mặc định cũng được; mở bằng địa chỉ IP / tên máy qua http thì đặt `OMEGA_COOKIE_SECURE=false`), rồi `cd omega-book-web && npm ci && npm start`, mở `http://localhost:4200` (`/api` được chuyển về `localhost:8080`). Lệnh build, test, sinh client API: [docs/phat-trien.md](docs/phat-trien.md#ứng-dụng-web-omega-book-web).

## Cấu hình POS

Mọi cấu hình dưới đây làm trên ứng dụng máy quầy, với tài khoản có quyền tương ứng. Chúng được lưu ở server và áp dụng cho mọi máy.

### Nhân viên và phân quyền

1. **Nhân viên › Quản lí nhân viên › Thêm:** mã nhân viên tự sinh. Server tạo **mật khẩu tạm**, chỉ hiện một lần; nhân viên đổi mật khẩu ở lần đăng nhập đầu.
2. **Phân quyền** (trong chi tiết nhân viên): gán một hay nhiều vai trò, mỗi vai trò ở một cửa hàng hoặc toàn chuỗi. Có thể cộng hoặc trừ từng quyền lẻ.
3. **Nhân viên › Vai trò và quyền:** sửa vai trò mẫu hoặc tạo vai trò mới.

Vai trò mẫu có sẵn:

| Vai trò | Dùng cho |
|---|---|
| Quản trị hệ thống | Mọi quyền ở mọi cửa hàng; phải luôn còn ít nhất một người |
| Cửa hàng trưởng | Quản lý cửa hàng mình: đặt hàng, kiểm kê, nhân viên, khuyến mãi, voucher, quỹ tiền mặt (duyệt chênh lệch, kết toán ngày, quầy), thống kê có lợi nhuận |
| Nhân viên bán hàng | Bán hàng, mở và kết ca quầy mình, lập và xác nhận đơn đổi trả, sửa sản phẩm và khách hàng, nhận hàng, đếm kiểm kê |
| Kế toán | Hoàn tiền chuyển khoản, công nợ và trả nợ nhà cung cấp, xem quỹ tiền mặt, thống kê có lợi nhuận |
| Thủ kho | Nhận hàng, trả hàng nhà cung cấp, chuyển kho, đếm kiểm kê, xuất huỷ |
| Xem toàn chuỗi | Chỉ xem: chứng từ, kho, quỹ tiền mặt và thống kê (không có lợi nhuận) của mọi cửa hàng |

Danh sách quyền đầy đủ và các chốt chặn (không tự sửa quyền mình, không giao quyền mình không có...): [docs/phan-quyen.md](docs/phan-quyen.md).

### Quầy thu ngân và quỹ tiền mặt

Màn hình **Quỹ tiền mặt › Quầy thu ngân** (quyền quản lý quỹ):
- **Quầy:** mỗi máy tính bán hàng nên là một quầy (Quầy 1, Quầy 2...). Ngừng dùng một quầy thay vì xoá.
- **Cài đặt quỹ của cửa hàng:**
  - *Tiền lẻ đầu ca*: số tiền để sẵn trong két khi mở ca.
  - *Ngưỡng chênh lệch*: chênh lệch lúc kết ca vượt ngưỡng này phải chờ quản lý xác nhận, còn trong ngưỡng thì chỉ cần giải trình.

Quy trình mỗi ngày:
1. **Mở ca:** ở thanh ca trên màn hình Bán hàng, chọn quầy rồi mở ca, ghi nhận tiền lẻ đầu ca. Chưa mở ca thì không thanh toán được, kể cả bằng thẻ.
2. **Nộp tiền giữa ca** khi két nhiều tiền: quản lý xác nhận bằng mật khẩu.
3. **Kết ca:** thu ngân đếm tiền theo mệnh giá mà không thấy số phải có (đếm mù). Một nhân viên khác cùng cửa hàng đồng kiểm và nhập mật khẩu. Có chênh lệch thì giải trình; in phiếu kết ca.
4. **Kết toán ngày** (**Quỹ tiền mặt › Kết toán ngày**): sau khi mọi ca đã kết, quản lý nhập tổng của máy POS ngân hàng để đối soát. Hệ thống tính số tiền phải nộp, rồi chốt ngày. Ngày đã chốt không mở thêm ca được.

Chi tiết nghiệp vụ: [docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md).

### Quản trị hệ thống

Nhóm **Quản trị hệ thống** có trên ứng dụng JavaFX và bản web (`/admin/...`, cùng chữ, quy tắc, quyền). Mỗi màn hình cần một quyền riêng; vai trò Quản trị hệ thống ngầm có mọi quyền này, vai trò mẫu khác không có. Muốn giao cho một người khác (kể cả nhân viên bán hàng), **cộng quyền lẻ** cho người đó ở phần Phân quyền, không cần đổi vai trò.

| Màn hình | Quyền | Làm gì |
|---|---|---|
| **Cửa hàng** | Thêm, sửa, ngừng hoạt động cửa hàng (`STORE_MANAGE`) | Thêm cửa hàng (mã để trống thì tự cấp `ST` + số kế tiếp); server tạo sẵn "Quầy 1" (`<mã>-Q1`), cài đặt quỹ mặc định (tiền lẻ đầu ca 1.765.000 đ, ngưỡng chênh lệch 0 đ) và dòng tồn kho, nên mở ca, bán được ngay sau khi chuyển hàng tới. Sửa tên, địa chỉ, số điện thoại (in trên hoá đơn). Ngừng hoạt động, cho hoạt động lại. Nhật ký thay đổi. |
| **Cài đặt hệ thống** | Cài đặt hệ thống, thông tin doanh nghiệp (`SYSTEM_SETTINGS`) | Hạn đổi trả, hạn hoàn tiền, số đơn tạm và thời gian giữ đơn tạm, khoá ô voucher khi nhập sai, số ảnh và dung lượng ảnh sản phẩm. Mỗi ô có đơn vị, giới hạn, giá trị mặc định; lưu thì hỏi xác nhận các thay đổi, có hiệu lực ngay. Thẻ *Lịch sử thay đổi* ghi ai đổi gì, lúc nào. |
| **Phiên bản máy quầy** | Phát hành phiên bản máy quầy (`CLIENT_RELEASE_MANAGE`) | Tải gói phát hành đã ký lên, xem kết quả kiểm tra (bản kê, SHA-256, chữ ký), phát hành, thu hồi, xoá bản nháp; đặt phiên bản tối thiểu cho từng hệ điều hành; xem số máy đang đăng nhập theo phiên bản; nhật kí. Xem [Phát hành bản máy quầy](#phát-hành-bản-máy-quầy). |
| **Thông tin doanh nghiệp** | `SYSTEM_SETTINGS` | Tên, khẩu hiệu, mã số thuế, địa chỉ trụ sở, hotline, website, lời chào cuối hoá đơn; có bản xem trước. In trên hoá đơn, phiếu đổi trả, phiếu kết ca, phiếu kết toán, phiếu voucher. Tên, địa chỉ, điện thoại của cửa hàng bán lấy theo cửa hàng (cửa hàng chưa có địa chỉ thì in địa chỉ trụ sở). Máy quầy lấy thông tin này một lần mỗi lần đăng nhập. |

**Ngừng hoạt động cửa hàng** (khi đóng cửa hàng; không xoá được cửa hàng vì còn chứng từ):
- Server từ chối nếu còn việc dở và liệt kê từng việc: ca thu ngân chưa kết, ngày đã kết ca nhưng chưa kết toán, phiếu chuyển kho đang đi đường (đến hoặc đi), đơn đặt hàng chưa xong (nháp, đã đặt, đang nhận), phiếu kiểm kê đang mở, đơn đổi trả chờ xác nhận. Đơn lưu tạm không chặn (tự xoá theo thời hạn).
- Sau khi ngừng: không mở ca, không bán, không lưu tạm đơn, không lập đổi trả, không nhận hàng chuyển tới, không lập chứng từ kho, nhập hàng mới; không chọn được cho chuyển kho, khuyến mãi, đợt voucher mới, không làm cửa hàng gốc của nhân viên mới. Chương trình khuyến mãi, đợt voucher đang có vẫn giữ cửa hàng này. Hoá đơn, chứng từ cũ và thống kê vẫn xem, lọc theo cửa hàng này được.
- **Đăng nhập:** nhân viên có cửa hàng gốc là cửa hàng đã ngừng chỉ đăng nhập được nếu còn phân công (hoặc quyền lẻ cộng) toàn chuỗi hay ở một cửa hàng khác đang hoạt động; còn lại bị từ chối với lời nhắn nhờ quản lý chuyển sang cửa hàng khác. Màn hình xem trước cho biết bao nhiêu người sẽ không đăng nhập được. Phiên đang mở không bị đăng xuất ngay, nhưng mọi thao tác ở cửa hàng đã ngừng đều bị từ chối. Không tự ngừng được cửa hàng gốc của chính mình nếu mình không có phân công ở nơi khác.

### Máy quầy web

Mỗi trình duyệt dùng làm quầy thu ngân phải được gắn với một quầy (Quản trị hệ thống › **Máy quầy web**, quyền `DEVICE_MANAGE`, có sẵn ở Cửa hàng trưởng):

1. Cửa hàng trưởng đăng nhập **ngay trên máy quầy**, mở Máy quầy web (hoặc bấm ô "Máy chưa đăng kí quầy" trên thanh trên cùng).
2. Chọn cửa hàng, quầy, đặt tên máy (ví dụ "Máy quầy 2 – tầng 1"), bấm **Đăng kí máy này**. Thanh trên cùng hiện tên quầy.
3. Đăng xuất; thu ngân đăng nhập và mở ca như bình thường. Mở, kết ca ở bản web luôn dùng quầy của máy, không chọn tay được.

**Bán hàng trên web** (Bán hàng › **Bán hàng**, `/sales/pos`): thu ngân đăng nhập trên máy đã đăng kí, bấm chip ca trên thanh trên cùng (hoặc `Alt+C`) để **mở ca** (đếm tiền đầu ca theo từng mệnh giá), rồi bán như máy quầy JavaFX: quét mã vạch ở bất kì đâu hoặc gõ mã/tên ở ô tìm, chọn khách (số điện thoại hoặc Khách lẻ `Alt+L`), `F9` thanh toán, chọn số tờ khách đưa (`Alt+số`), `Enter`. Hoá đơn PDF mở hộp thoại in của trình duyệt (Chrome chạy `--kiosk-printing` thì in thẳng máy in mặc định). Chuyển khoản QR (PayOS) và ví MoMo hiện khi server đã cấu hình cổng; mã QR vẽ ngay trên trang. Hết ca: chip ca › **Kết ca** (đếm mù, người đồng kiểm). Mọi việc thu tiền ở bản web (thanh toán, mã QR, nộp tiền giữa ca, duyệt đổi trả) đều tính vào quầy của máy; máy chưa đăng kí hoặc bị thu hồi thì trang báo và không thu tiền. Tải lại trang (F5) không mất đơn đang lập; đăng xuất thì đơn chưa lưu tạm bị bỏ. Phím tắt: `F1` trên trang, hoặc [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-bán-hàng-w1).

**Hàng hoá trên web** (Hàng hoá › **Sản phẩm**, **Nhà cung cấp**, **Thương hiệu**; Bán hàng › **Khách hàng**): cùng chữ, quy tắc và quyền với máy quầy JavaFX. Mọi nhân viên xem, xuất Excel, in tem mã vạch; thêm, sửa cần `PRODUCT_EDIT` / `BRAND_EDIT` / `SUPPLIER_EDIT` / `CUSTOMER_EDIT`, nhập sản phẩm từ Excel cần `PRODUCT_IMPORT`. File (mẫu nhập, file lỗi, Excel xuất) tải về thư mục tải xuống của trình duyệt. Cách dùng: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-hàng-hoá-và-khách-hàng-w2).

**Đơn hàng, đổi trả trên web** (Bán hàng › **Quản lí đơn bán**, **Tạo đơn đổi trả**, **Quản lí đơn đổi trả**, **Hoàn tiền**): cùng chữ, quy tắc và quyền với máy quầy JavaFX. Xem, in lại hoá đơn cần `BILL_VIEW`; lập đơn đổi trả `RETURN_CREATE`; xác nhận, từ chối `RETURN_APPROVE`; hoàn tiền `REFUND_PROCESS` (kế toán chuyển khoản, không chi tiền mặt tại quầy). Đơn đổi sang hàng đắt hơn: khách trả phần chênh lệch (tiền mặt hoặc ATM) khi xác nhận, tiền vào ca đang mở của quầy gắn với máy đang dùng, nên máy xác nhận phải là máy quầy đã đăng kí và quầy đã mở ca. Cách dùng: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-đơn-hàng-đổi-trả-hoàn-tiền-w3).

**Nhập hàng và kho trên web** (Nhập hàng › **Đơn đặt hàng**, **Phiếu nhập kho**, **Trả hàng nhà cung cấp**, **Công nợ nhà cung cấp**; Kho › **Tồn kho**, **Thẻ kho**, **Chuyển kho**, **Kiểm kê**, **Xuất huỷ**): cùng chữ, quy tắc, luồng trạng thái và quyền với máy quầy JavaFX. Lập / đặt / huỷ / đóng đơn cần `PURCHASE_ORDER_MANAGE`; nhận hàng `GOODS_RECEIPT_CREATE` (nhân viên bán hàng cũng có); trả nhà cung cấp `SUPPLIER_RETURN_CREATE`; thanh toán công nợ `PAYABLE_PAY` (kế toán); chuyển, nhận, huỷ chuyển kho `TRANSFER_CREATE` / `TRANSFER_RECEIVE` / `TRANSFER_CANCEL`; mở, đếm, cân bằng kiểm kê `STOCKTAKE_OPEN` / `STOCKTAKE_COUNT` / `STOCKTAKE_BALANCE`; xuất huỷ `WRITE_OFF_CREATE`. Thao tác gắn cửa hàng chỉ làm được ở cửa hàng của chứng từ. Bảng dòng hàng nhận súng quét. Excel (tồn kho, thẻ kho, nhập – xuất – tồn) tải về thư mục tải xuống. Cách dùng: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-nhập-hàng-và-kho-w4).

**Quỹ tiền mặt và nhân sự trên web** (Quỹ tiền mặt › **Ca thu ngân**, **Kết toán ngày**, **Quầy thu ngân**, **Đối soát thanh toán**, **Phiếu hệ thống cũ**; Nhân sự › **Quản lí nhân viên**, **Vai trò và quyền**, **Phiên đăng nhập**): cùng chữ, quy tắc và quyền với máy quầy JavaFX. Xem ca, kết toán `CASH_VIEW`; xác nhận chênh lệch, kết ca hộ, kết toán ngày, sửa quầy và cài đặt quỹ `CASH_MANAGE` (tại cửa hàng của ca / quầy); đối soát `PAYMENT_RECONCILE` (xác nhận tay đã nhận tiền vẫn làm ở bảng thanh toán của màn hình Bán hàng, cần `PAYMENT_MANUAL_CONFIRM` hoặc mã, mật khẩu của quản lý); nhân viên `EMPLOYEE_VIEW` / `EMPLOYEE_MANAGE`, phân quyền `ACCESS_ASSIGN`, sửa vai trò và xem nhật ký `ROLE_MANAGE`, xem phiên `SHIFT_VIEW`, đăng xuất từ xa `EMPLOYEE_MANAGE`. Mật khẩu tạm (thêm nhân viên, đặt lại mật khẩu) chỉ hiện một lần. Không ai tự sửa quyền, trạng thái của chính mình; chỉ giao được quyền mình đang có (máy chủ kiểm). Cách dùng: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-quỹ-tiền-mặt-và-nhân-sự-w6).

**Thống kê trên web** (Thống kê › **Doanh thu**, **Hàng hoá**, **Khuyến mãi**, **Voucher**, **Khách hàng**, **Nhân viên**): cùng chữ, số liệu, bộ lọc và quyền với máy quầy JavaFX (cần quyền xem thống kê tại cửa hàng; giá vốn, lợi nhuận chỉ hiện khi có quyền xem lợi nhuận ở mọi cửa hàng đang xem). Chọn cửa hàng, kỳ (*Hôm nay* … *Năm nay*, hoặc hai ngày), kỳ so sánh; ô số có mũi tên tăng / giảm so với kỳ so sánh. Ở Doanh thu, bấm một cột của biểu đồ (hoặc mở *Bảng số liệu* dưới biểu đồ rồi bấm ngày, hoặc bấm một dòng của bảng *Theo thời gian*) để mở các hoá đơn, đơn đổi trả của khoảng ngày đó, xem chi tiết và xuất Excel. **Xuất Excel** của mỗi màn hình do máy chủ dựng (`/api/exports/report`), theo đúng cột và thứ tự đang xem. `Alt+Shift+R` tải lại số liệu (F5 tải lại trang). Trang chủ hiện chỉ số hôm nay (doanh số, số hoá đơn so với hôm qua, ca đang mở, hàng sắp hết, đổi trả chờ duyệt) theo quyền.

**Quản trị hệ thống trên web** (Quản trị hệ thống › **Cửa hàng**, **Máy quầy web**, **Cài đặt hệ thống**, **Thông tin doanh nghiệp**, **Phiên bản máy quầy**): cùng chữ, quy tắc và quyền với máy quầy JavaFX (bảng [Quản trị hệ thống](#quản-trị-hệ-thống)). Phiên bản tối thiểu chỉ chặn máy quầy JavaFX; bản web luôn là bản nginx đang phục vụ. **Giao diện** (menu tài khoản › *Giao diện*, ai cũng mở được): sáng / tối, hiệu ứng chuyển động, mẫu màu, chọn từng màu, kiểm tương phản; màu lưu trên trình duyệt đang dùng. Cách dùng: [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md#bản-web-quản-trị-hệ-thống-và-giao-diện-w8).

Máy nhận một mã ngẫu nhiên trong cookie (trình duyệt giữ, JavaScript không đọc được); server chỉ lưu mã băm. Xoá dữ liệu trình duyệt, đổi trình duyệt hoặc dùng cửa sổ ẩn danh thì phải đăng kí lại. Máy mất, hỏng, đổi chỗ: **Thu hồi** trong danh sách (máy đó không mở, kết ca được nữa). Mã máy không thay mật khẩu: không đăng nhập thì không làm được gì. Server phải chạy https (`OMEGA_COOKIE_SECURE=true`, mặc định).

### Máy quét mã vạch

- Dùng máy quét loại giả lập bàn phím (USB HID), gửi **Enter** sau mỗi mã. Đây là cài đặt mặc định của hầu hết máy quét.
- Máy quét đọc được mã sản phẩm, ISBN (sách) và mã vạch EAN/UPC (văn phòng phẩm).
- Ở màn hình Bán hàng, quét ở đâu cũng được: ứng dụng nhận ra máy quét vì máy quét gõ rất nhanh. Khi con trỏ đang ở một ô nhập chữ, mã đi vào ô đó.
- Máy quét chậm hoặc qua Bluetooth mà bị nhận nhầm là gõ tay: tăng `-Domega.scanner.maxGapMillis` (mặc định 150 ms).
- Màn hình kiểm kê cũng quét được: mỗi lần quét cộng 1 vào số đếm.

### In hoá đơn và phiếu

- Hoá đơn, phiếu đổi trả, phiếu kết ca, phiếu kết toán, tem mã vạch và phiếu voucher đều được tạo thành file **PDF**, có font tiếng Việt kèm sẵn. Tên doanh nghiệp, hotline, lời chào in trên phiếu sửa ở **Quản trị hệ thống › Thông tin doanh nghiệp**.
- Ứng dụng mở file bằng trình xem PDF mặc định của máy; in từ đó ra máy in hoá đơn hoặc máy in văn phòng. Muốn in nhanh, đặt máy in hoá đơn làm máy in mặc định.
- Hoá đơn được lưu tạm trong thư mục `omega-book/orders` của thư mục tạm hệ thống (Windows: `%TEMP%\omega-book\orders`). Dùng nút **In lại hoá đơn** để in lại.
- PDF được tạo bằng thư viện **OpenPDF** (giấy phép LGPL 2.1 / MPL 2.0), dùng được trong sản phẩm đóng mã và khi phân phối máy chủ cho bên khác (bản trước dùng iText 5, giấy phép AGPL). Các thư viện khác dùng cho chứng từ: Apache POI (Excel, Apache 2.0), Barbecue (mã vạch, BSD), ZXing core (mã QR thanh toán trên máy quầy, Apache 2.0).

### Thanh toán thẻ

- Phần mềm **không kết nối trực tiếp** với máy POS ngân hàng. Thu ngân quẹt thẻ trên máy POS, rồi chọn hình thức **ATM** khi thanh toán.
- Cuối ngày, khi kết toán, nhập tổng tiền in trên phiếu chốt của máy POS. Hệ thống báo nếu lệch với tổng thanh toán thẻ đã ghi.

### Thanh toán PayOS / MoMo

Hai hình thức này **tuỳ chọn**: không đặt biến môi trường thì máy quầy chỉ có tiền mặt và ATM như trước. Khoá chỉ đọc từ biến môi trường của server; không lưu vào CSDL, không ghi log, không gửi xuống máy quầy (màn hình chỉ biết cổng nào đang bật).

**Cách hoạt động**
1. Thu ngân chọn **Chuyển khoản QR** (`Alt+P`) hoặc **Ví MoMo** (`Alt+M`) trong bảng thanh toán, bấm `Enter`. Server tính lại tiền của giỏ hàng, tạo mã ở cổng với đúng số tiền đó (nội dung chuyển khoản `OB TT...`), máy quầy tự vẽ mã QR và đếm ngược (mặc định 10 phút).
2. Khách quét mã bằng ứng dụng ngân hàng bất kì (VietQR của PayOS) hoặc ứng dụng MoMo.
3. Cổng gọi về server (webhook PayOS, IPN MoMo; có kiểm tra chữ kí HMAC-SHA256, số tiền, mã đơn), đồng thời server tự hỏi cổng mỗi vài giây khi máy quầy đang chờ. Nhận đủ tiền thì server tạo hoá đơn (hình thức PayOS / MoMo, trừ kho, tích điểm như mọi hoá đơn), máy quầy in hoá đơn.
4. Huỷ mã (`Alt+X`), tạo lại mã (`Alt+R`), quay lại (`Esc`, huỷ mã đang chờ). Mã hết hạn thì máy quầy báo và cho tạo lại.

**Không mất tiền, không bán hai lần**
- Mỗi lần tạo mã là một giao dịch `TT...`; một giao dịch chỉ tạo tối đa một hoá đơn, dù cổng gọi về nhiều lần hay sai thứ tự.
- Khi quầy còn mã chờ: không thanh toán tiền mặt / ATM ở quầy đó, không sửa / xoá đơn tạm đang trả, không kết ca. Phải có ca đang mở mới tạo được mã.
- Tiền tới sau khi mã đã huỷ hoặc hết hạn, sai số tiền, đã nhận tiền mà không tạo được hoá đơn (hết hàng, ca đã kết, đơn tạm đã bán theo cách khác): server **không tạo hoá đơn** nhưng ghi lại giao dịch và đánh dấu cần đối soát. Tác vụ nền mỗi phút hỏi lại cổng các mã còn chờ và các mã đã huỷ / hết hạn trong 24 giờ để bắt tiền tới muộn.
- Cổng chưa báo mà thu ngân thấy tiền đã vào tài khoản (sao kê, ứng dụng của cửa hàng): **Xác nhận tay** (`Alt+N`), cần quyền "Xác nhận tay đã nhận tiền chuyển khoản, ví điện tử" hoặc mã và mật khẩu của người có quyền; hoá đơn được tạo ngay, giao dịch được đánh dấu chờ cổng xác nhận, ghi nhật kí.
- Mọi lần gọi cổng và cổng gọi về được ghi nhật kí (bảng `PaymentEvent`), đã che chữ kí và khoá.

**Đối soát, hoàn tiền**
- **Ca thu ngân › Đối soát thanh toán** (quyền "Đối soát thanh toán chuyển khoản, ví điện tử", mặc định Cửa hàng trưởng và Kế toán): lọc theo cổng, trạng thái, ngày, chỉ giao dịch có vấn đề; xem nhật kí; **Hỏi lại cổng**; **Hoàn qua MoMo** cho tiền MoMo không thành hoá đơn; **Đánh dấu đã xử lí** kèm ghi chú.
- Đổi trả hoá đơn trả bằng MoMo: khi đơn được duyệt, server gửi lệnh hoàn qua API của MoMo; thành công thì khoản hoàn tự ghi "Đã hoàn", lỗi thì kế toán **Gửi lại lệnh hoàn MoMo** hoặc chuyển khoản tay ở màn hình Hoàn tiền. Mất kết nối khi gửi lệnh: server hỏi lại MoMo, không gửi lần hai.
- PayOS không có API hoàn tiền cho link thanh toán: hoá đơn PayOS đổi trả như hoá đơn ATM (khách để lại số tài khoản, kế toán chuyển khoản tay).
- Kết ca, kết toán ngày, báo cáo doanh thu có tổng riêng PayOS, MoMo; hai khoản này **không** nằm trong tiền phải có của két.

**Lấy khoá**
- **PayOS** ([payos.vn](https://payos.vn)): đăng kí, liên kết tài khoản ngân hàng của cửa hàng, tạo **kênh thanh toán**; trang kênh có Client ID, API Key, Checksum Key. payOS **không có môi trường thử**: mọi giao dịch là chuyển khoản thật (thử bằng số tiền nhỏ, ví dụ 2.000 ₫, rồi tự hoàn).
- **MoMo** ([developers.momo.vn](https://developers.momo.vn)): môi trường thử `https://test-payment.momo.vn` dùng bộ khoá thử công khai và ứng dụng MoMo thử nghiệm, **không trừ tiền thật**; bộ khoá thử và cách cài ứng dụng thử xem ở trang tài liệu cho nhà phát triển của MoMo (mục môi trường thử nghiệm). Dùng thật: kí hợp đồng với MoMo để có khoá thật, đặt `OMEGA_MOMO_ENDPOINT=https://payment.momo.vn`. Máy quầy ghi rõ "môi trường thử" khi server đang nối `test-payment`.

**Địa chỉ gọi về (webhook)**
- PayOS: `https://<OMEGA_PUBLIC_BASE_URL>/api/payment-webhooks/payos`, khai một lần ở trang kênh thanh toán payOS (payOS gửi thử một lần khi lưu, server trả thành công).
- MoMo: `https://<OMEGA_PUBLIC_BASE_URL>/api/payment-webhooks/momo`, server tự gửi địa chỉ này kèm mỗi lần tạo mã.
- Server chạy trong mạng nội bộ, không có địa chỉ công khai: có thể mở đường hầm tạm, ví dụ `cloudflared tunnel --url http://localhost:8080` hoặc `ngrok http 8080`, rồi đặt `OMEGA_PUBLIC_BASE_URL` bằng địa chỉ `https://...` nó in ra. Không mở được cũng không sao: bỏ trống biến này, server tự hỏi cổng mỗi vài giây khi máy quầy đang chờ (chậm hơn một chút) và tác vụ nền vẫn bắt tiền tới muộn.
- Hai địa chỉ gọi về không cần đăng nhập nhưng chỉ nhận yêu cầu có chữ kí đúng; không ai gọi chúng để đánh dấu "đã trả" được nếu không có khoá.

**Chạy thử**
1. MoMo thử: đặt `OMEGA_MOMO_PARTNER_CODE`, `OMEGA_MOMO_ACCESS_KEY`, `OMEGA_MOMO_SECRET_KEY` theo bộ khoá thử của MoMo, khởi động lại server, mở ca, bán một đơn bằng Ví MoMo, quét bằng ứng dụng MoMo thử.
2. PayOS: đặt ba khoá của kênh thanh toán, bán một đơn nhỏ, chuyển khoản thật bằng ứng dụng ngân hàng.
3. Các tình huống nên thử: trả thành công (hoá đơn in ra, hình thức đúng); huỷ mã rồi vẫn quét mã cũ (MoMo không có lệnh huỷ ở cổng: giao dịch "Tiền tới sau khi mã đã huỷ" ở màn hình Đối soát, hoàn qua MoMo); để mã hết hạn rồi tạo lại; chuyển sai số tiền với PayOS (chuyển khoản tay vào tài khoản của kênh với đúng nội dung `OB TT...` nhưng số tiền nhỏ hơn: payOS ghi "trả thiếu", server đánh dấu "Sai số tiền", không có hoá đơn); đổi trả hoá đơn MoMo (tiền tự về ví); tắt mạng server khi đang chờ (máy quầy báo mất kết nối, tác vụ nền bắt lại khi có mạng).

### Giao diện và màu sắc

Mọi màu của ứng dụng là biến đặt tên, riêng cho chế độ sáng (`light.`) và tối (`dark.`). Có hai cách đổi, không cần build lại:

1. **Trong ứng dụng:** bấm tên mình ở góc phải trên › **Giao diện** (hoặc `Ctrl+K`, gõ "giao dien").
   - Chọn sáng hoặc tối, một mẫu có sẵn (Mặc định, Ấm, Xanh dịu, Tối sâu), hoặc chọn từng màu. Thay đổi hiện ngay.
   - **Lưu** để giữ cho lần sau. **Khôi phục mặc định** để bỏ mọi màu tự chọn.
   - Màu đang chỉnh là của chế độ đang dùng. Ứng dụng báo khi chữ khó đọc trên nền đã chọn (chưa đạt chuẩn tương phản WCAG AA).
2. **Sửa file** (tạo mới nếu chưa có), rồi mở lại ứng dụng. File nằm ở `~/.omegabook/theme.properties`; trên Windows là `%USERPROFILE%\.omegabook\theme.properties`.

   ```properties
   # <light|dark>.<tên màu>=#RRGGBB (hoặc #RRGGBBAA, rgb(...), tên màu CSS)
   light.app.background=#FAF6F0
   light.accent=#C2410C
   dark.sidebar.background=#0A0C10
   ```

   Khoá lạ hoặc màu viết sai bị bỏ qua, ghi cảnh báo vào log. Xoá một dòng để về màu mặc định của khoá đó, xoá file để về mặc định hết.

| Tên màu | Dùng cho |
|---|---|
| `app.background` | Nền ứng dụng (phía sau các thẻ) |
| `surface`, `surface.muted` | Bề mặt thẻ, bảng, hộp thoại; bề mặt phụ (hàng sọc, ô đang tải) |
| `sidebar.background`, `sidebar.text`, `sidebar.selected` | Thanh bên: nền, chữ, mục đang chọn |
| `topbar.background` | Nền thanh trên |
| `text.primary`, `text.secondary` | Chữ chính, chữ phụ |
| `border` | Viền, đường kẻ |
| `accent`, `accent.text`, `accent.hover`, `accent.subtle` | Màu nhấn (nút chính, mục đang chọn), chữ trên nền màu nhấn, khi trỏ chuột, nền nhạt |
| `success`, `warning`, `danger`, `info`, `neutral` (và `*.subtle`) | Màu trạng thái và nền nhạt của nhãn trạng thái |
| `shadow` | Bóng đổ (nên có độ trong, ví dụ `#1018281F`) |
| `chart.1` … `chart.6`, `chart.compare` | Màu biểu đồ thống kê và cột kỳ so sánh (chỉ đổi bằng file) |

Các khoá `*.hover`, `*.subtle`, `sidebar.selected` không ghi thì tự tính từ màu chính. Màu mặc định có chú thích đầy đủ ở `omega-book-client-fx/src/main/resources/com/omegabook/fx/theme/theme-default.properties`.

## Vận hành

**Sao lưu.** Ảnh sản phẩm và file của các bản máy quầy đã tải lên (`OMEGA_STORAGE_DIR/client-releases/`) không nằm trong CSDL, nên mỗi bản sao lưu phải gồm **cả CSDL lẫn thư mục `OMEGA_STORAGE_DIR`**, lấy cùng lúc:

```bash
pg_dump -U omega -Fc omegabook > omegabook-$(date +%F).dump
tar czf omega-data-$(date +%F).tgz -C /srv omega-data
```

Với `OMEGA_STORAGE_TYPE=s3`, ảnh và file bản máy quầy nằm trong bucket S3 / MinIO chứ không ở `OMEGA_STORAGE_DIR`: sao lưu **CSDL và bucket** (xem [Lưu file và ảnh trên S3/MinIO](docs/trien-khai-coolify.md#lưu-file-và-ảnh-trên-s3minio)).

Khôi phục CSDL mà thiếu thư mục ảnh thì sản phẩm báo ảnh "không còn trên máy chủ"; thiếu `client-releases/` thì máy quầy không tải được bản đã phát hành (tải lại gói lên dưới phiên bản mới hơn). **Không** để khoá bí mật phát hành trong bản sao lưu của server: nó được sao lưu riêng, ngoại tuyến. Thư mục có thể còn vài file ảnh không thuộc sản phẩm nào, ví dụ khi server dừng đột ngột lúc đang lưu ảnh; chúng vô hại và xoá tay được.

**Nâng cấp phiên bản.**
1. Sao lưu.
2. Thay file jar của server và khởi động lại; Flyway tự nâng schema.
3. Phát hành bản ứng dụng máy quầy mới trên server (mục dưới); các máy có bộ cài tự cập nhật. Máy chạy thủ công thì chép jar và `lib/` mới.

### Phát hành bản máy quầy

Ý tưởng: người phát hành build và **ký** bản client trên máy của mình bằng khoá bí mật; server chỉ lưu và phát gói; máy quầy kiểm tra chữ ký bằng khoá công khai ghim lúc cài. Nên kẻ chiếm được server hay tài khoản quản trị cũng không đẩy được mã lạ xuống máy quầy.

**Một lần: tạo cặp khoá** (trên máy của người phát hành, không phải server):

```bash
mvn -pl omega-book-launcher -am package -DskipTests
java -jar omega-book-launcher/target/omega-book-launcher.jar keygen --out-dir ~/omega-release-keys
```

- `release-private-key.txt`: **khoá bí mật**. Giữ kín, sao lưu ngoại tuyến (USB cất riêng). Không chép lên server, không đưa vào git (đã có trong `.gitignore`). Mất khoá này thì phải đóng bộ cài mới và cài lại mọi máy quầy.
- `release-public-key.txt`: khoá công khai. Đặt cho server (`OMEGA_RELEASE_PUBLIC_KEY=/srv/omega/release-public-key.txt`) và đóng kèm bộ cài.

**Mỗi lần phát hành** (ví dụ 2.1.0), cho từng hệ điều hành đang dùng (`mac` = macOS Intel, `mac-aarch64` = macOS Apple Silicon, `win`, `linux`, `linux-aarch64`):

```bash
mvn -B -pl omega-book-client-fx -am package -DskipTests \
    -Domega.release.version=2.1.0 -Domega.release.platform=mac-aarch64 -Djavafx.platform=mac-aarch64
java -jar omega-book-launcher/target/omega-book-launcher.jar release-bundle \
    --jar omega-book-client-fx/target/omega-book-client-fx.jar --lib omega-book-client-fx/target/lib \
    --version 2.1.0 --platform mac-aarch64 --notes ghi-chu-2.1.0.txt \
    --private-key ~/omega-release-keys/release-private-key.txt --out omega-2.1.0-mac-aarch64.zip
java -jar omega-book-launcher/target/omega-book-launcher.jar release-verify \
    --bundle omega-2.1.0-mac-aarch64.zip --public-key ~/omega-release-keys/release-public-key.txt
```

Build được cho mọi nền tảng trên cùng một máy (Maven tải thư viện JavaFX của nền tảng đó). `release-bundle` từ chối jar build sai phiên bản, sai nền tảng hoặc thư viện JavaFX của nền tảng khác.

Rồi trên ứng dụng: **Quản trị hệ thống › Phiên bản máy quầy** › *Tải gói lên* › xem kết quả kiểm tra › **Phát hành**. Máy quầy đang mở thấy dải thông báo "Có bản mới" (hỏi server mỗi 30 phút và khi đăng nhập) với nút **Khởi động lại để cập nhật** (chỉ bấm được khi không có đơn đang bán dở hay đang thanh toán); máy đóng thì cập nhật ở lần mở kế tiếp.

- **Bắt buộc cập nhật:** đặt *phiên bản tối thiểu* cho hệ điều hành. Máy chạy bản cũ hơn bị từ chối đăng nhập (`CLIENT_UPDATE_REQUIRED`), màn hình có nút **Cập nhật ngay**. Phiên bản tối thiểu không được cao hơn bản mới nhất đã phát hành.
- **Thu hồi** bản lỗi: máy chưa cài thì không cài nữa (lấy bản đã phát hành trước đó), máy đã cài vẫn giữ. Muốn lùi các máy đã cài, phát hành bản sửa với số cao hơn, hoặc gói "quay lại" với `--rollback-from 2.1.0` (máy chỉ chấp nhận phiên bản thấp hơn khi chính gói đã ký ghi rõ).
- Bản vừa cài mà ứng dụng thoát lỗi ngay (trong 30 giây đầu) thì máy tự quay về bản trước và bỏ qua bản lỗi.
- Server không phục vụ bản chưa phát hành; máy quầy tải công khai (không cần đăng nhập) nhưng chỉ đúng các file có trong bản kê đã ký.

### Đóng bộ cài máy quầy

Mỗi bộ cài phải đóng **trên chính hệ điều hành đó** (giới hạn của `jpackage`), cần JDK 21 đầy đủ (có `jpackage`, `jlink`). Bộ cài gồm trình cập nhật, Java thu gọn và `release-public-key.txt`; không chứa client (tải từ server), nên chỉ cần đóng lại khi đổi khoá hoặc đổi trình cập nhật.

```bash
# macOS (.dmg hoặc .pkg; ký mã: đặt OMEGA_MAC_SIGNING_IDENTITY="Developer ID Application: …")
packaging/build-installer.sh --public-key ~/omega-release-keys/release-public-key.txt --type dmg
# Linux (.deb cần fakeroot; .rpm cần rpmbuild)
packaging/build-installer.sh --public-key ~/omega-release-keys/release-public-key.txt --type deb
# Windows (PowerShell; .msi/.exe cần WiX Toolset 3 trong PATH)
powershell -ExecutionPolicy Bypass -File packaging\build-installer.ps1 -PublicKey C:\omega-keys\release-public-key.txt -Type msi
```

Thêm `--server-url http://192.168.1.10:8080` (`-ServerUrl` trên Windows) để bộ cài khỏi hỏi địa chỉ server. Kết quả nằm trong `omega-book-launcher/target/installer/`. macOS chưa ký mã thì lần mở đầu phải bấm chuột phải › Mở (Gatekeeper).

**Chuyển từ hệ thống cũ** (RMI, SQL Server): [docs/nang-cap-tu-he-thong-cu.md](docs/nang-cap-tu-he-thong-cu.md). Tài liệu này cũng ghi các thay đổi hành vi và lỗi đã sửa so với bản cũ.

## CI

GitHub Actions ([`.github/workflows/ci.yml`](.github/workflows/ci.yml)) chạy mỗi lần đẩy lên `main` và mỗi pull request (chạy tay được: *Run workflow*), ba việc song song trên `ubuntu-latest`, không cần secret:

- **Java**: `mvn -B verify` (Java 21) với mọi module, kể cả test tích hợp của server (Testcontainers, Docker có sẵn trên máy của GitHub) và test giao diện JavaFX không màn hình; kiểm `omega-book-web/openapi/openapi.json` khớp với server.
- **Web**: trong `omega-book-web/`, `npm ci`, `npm run lint`, `npm test`, `npm run build`, `npm run api:check` (Node 22).
- **E2E**: `npm run e2e` (Playwright, Chromium) với máy chủ thật `E2eServer` và nginx, cổng thanh toán giả.

- **Triển khai** (tuỳ chọn): đẩy lên `main` và ba việc trên đều qua thì gọi Deploy Webhook của Coolify, khi kho có secret `COOLIFY_WEBHOOK`, `COOLIFY_TOKEN` ([docs/trien-khai-coolify.md](docs/trien-khai-coolify.md#cicd)).

Lỗi thì tải báo cáo test (surefire, báo cáo Playwright, chỉ chữ) ở trang của lần chạy. Chạy lại ở máy: [docs/phat-trien.md](docs/phat-trien.md#ci).

## Tài liệu

| Tài liệu | Nội dung |
|---|---|
| [docs/huong-dan-su-dung.md](docs/huong-dan-su-dung.md) | Các màn hình và phím tắt của ứng dụng máy quầy |
| [docs/phan-quyen.md](docs/phan-quyen.md) | Danh sách quyền, vai trò mẫu, chốt chặn |
| [docs/nghiep-vu-ca-va-quy-tien-mat.md](docs/nghiep-vu-ca-va-quy-tien-mat.md) | Ca thu ngân, đếm mù, kết toán ngày |
| [docs/nghiep-vu-nhap-hang-va-kho.md](docs/nghiep-vu-nhap-hang-va-kho.md) | Nhập hàng, kho, công nợ nhà cung cấp |
| [docs/nghiep-vu-khuyen-mai.md](docs/nghiep-vu-khuyen-mai.md) | Khuyến mãi |
| [docs/nghiep-vu-voucher.md](docs/nghiep-vu-voucher.md) | Voucher |
| [docs/nghiep-vu-nhap-san-pham-excel.md](docs/nghiep-vu-nhap-san-pham-excel.md) | Nhập sản phẩm từ Excel |
| [docs/nghiep-vu-thong-ke.md](docs/nghiep-vu-thong-ke.md) | Cách tính các chỉ số thống kê |
| [docs/api.md](docs/api.md) | API REST |
| [docs/trien-khai-coolify.md](docs/trien-khai-coolify.md) | Docker Compose, Coolify, CI/CD, biến môi trường, sao lưu, cập nhật |
| [docs/phat-trien.md](docs/phat-trien.md) | Mã nguồn, migration, build, test, dữ liệu mẫu |
| [docs/du-lieu-mau.md](docs/du-lieu-mau.md) | Dữ liệu mẫu cho bản trình diễn (`OMEGA_DEMO_DATA=true`): có gì, tài khoản mẫu, cách bật, cách tạo lại |
| [docs/nang-cap-tu-he-thong-cu.md](docs/nang-cap-tu-he-thong-cu.md) | Chuyển từ hệ thống cũ, thay đổi so với bản cũ, lộ trình |
| [docs/ke-hoach-chuyen-javafx.md](docs/ke-hoach-chuyen-javafx.md) | Kế hoạch giao diện JavaFX |
| [docs/ke-hoach-chuyen-angular.md](docs/ke-hoach-chuyen-angular.md) | Kế hoạch chuyển giao diện sang web (Angular), việc đã làm ở W0–W8, việc còn cho W9 |
