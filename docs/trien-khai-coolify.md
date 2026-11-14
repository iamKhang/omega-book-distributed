# Triển khai bằng Docker và Coolify

Tài liệu này hướng dẫn chạy Omega Book (máy chủ, bản web, PostgreSQL) bằng Docker Compose trên [Coolify](https://coolify.io) (nền tảng tự host, bản 4), có CI/CD: mỗi lần đẩy lên `main`, GitHub Actions chạy test, rồi Coolify build lại và triển khai. Cách cài thủ công (jar, nginx, systemd) vẫn ở [README](../README.md#cài-đặt).

## Thành phần

```text
Trình duyệt, máy quầy JavaFX ──https──▶ proxy của Coolify (Traefik/Caddy, chứng chỉ Let's Encrypt)
                                          │ http, cổng 80
                                          ▼
                                    web (nginx: trang Angular, /api/ chuyển tiếp)
                                          │ http, cổng 8080, mạng riêng của compose
                                          ▼
                                    server (Spring Boot) ──▶ db (PostgreSQL 18)
```

| File | Nội dung |
|---|---|
| [`docker-compose.yml`](../docker-compose.yml) | Ba dịch vụ `db`, `server`, `web`; bốn volume; biến môi trường. Coolify đọc file này |
| [`omega-book-server/Dockerfile`](../omega-book-server/Dockerfile) | Build máy chủ bằng Maven (ngữ cảnh là gốc kho), chạy bằng JRE 21, người dùng `omega` (uid 10001, không phải root), kiểm tra sức khoẻ `/actuator/health` |
| [`omega-book-web/Dockerfile`](../omega-book-web/Dockerfile) | Build bản web (`npm ci`, `npm run build`), phục vụ bằng `nginx:1.30-alpine` |
| [`omega-book-web/nginx/default.conf`](../omega-book-web/nginx/default.conf) | nginx trong image: dùng chung `nginx/snippets/` với cấu hình triển khai tay và e2e (CSP có nonce, cache, gzip, quay về `index.html`, chặn `/v3`, `/swagger-ui`), `/api/` chuyển về `server:8080`, đọc `X-Forwarded-Proto/-Port` của proxy Coolify |
| [`.dockerignore`](../.dockerignore), [`omega-book-web/.dockerignore`](../omega-book-web/.dockerignore) | Không gửi `target/`, `node_modules/`, `.git`, khoá bí mật phát hành... vào lúc build |
| [`.env.example`](../.env.example), [`docker-compose.override.example.yml`](../docker-compose.override.example.yml) | Chạy cả bộ trên máy thử, ngoài Coolify (mục [Chạy thử ở máy](#chạy-thử-ở-máy)) |

- Chỉ `web` nhận yêu cầu từ ngoài, qua proxy của Coolify. `server` và `db` không mở cổng nào ra máy chủ (compose không có `ports:`); cổng `/actuator` của server cũng không ra ngoài.
- Trang web và `/api` cùng một địa chỉ (cùng nguồn), không cần CORS. Cookie đăng nhập của bản web (`OMEGA_SESSION`, `XSRF-TOKEN`, `OMEGA_DEVICE`) có cờ `Secure`, nên **tên miền phải là `https://`** (Coolify tự lấy chứng chỉ).
- PayOS, MoMo gọi về `https://<tên miền>/api/payment-webhooks/payos` và `.../momo`, đi qua nginx như mọi yêu cầu `/api/`.
- Lần khởi động đầu với CSDL trống, Flyway tạo mọi bảng (V1 đến bản mới nhất); mỗi bản mới tự nâng schema khi khởi động.

## CI/CD

**Đang dùng: cách A** (Coolify tự triển khai mỗi lần đẩy lên `main`). GitHub Actions vẫn chạy test cho mỗi lần đẩy để báo lỗi, nhưng không chặn việc triển khai: thấy CI đỏ thì sửa và đẩy tiếp, hoặc quay lại bản cũ (mục [Cập nhật, quay lại bản cũ, log](#cập-nhật-quay-lại-bản-cũ-log)). Job `deploy` trong `ci.yml` để sẵn, tự bỏ qua vì chưa đặt secret; muốn đổi sang cách B thì làm theo các bước dưới.

Hai cách:

| | A. Coolify tự triển khai khi đẩy (đang dùng) | B. Triển khai sau khi test qua |
|---|---|---|
| Cách chạy | GitHub App của Coolify báo mỗi lần đẩy lên `main`; Coolify build ngay | Job `deploy` cuối [`ci.yml`](../.github/workflows/ci.yml) gọi Deploy Webhook của Coolify khi `java`, `web`, `e2e` đều qua |
| Đặt ở Coolify | **Auto deploy** bật (mặc định) | **Auto deploy** tắt (*Manual deployments only*), tạo API token quyền `deploy` |
| Đặt ở GitHub | Không cần | Hai secret `COOLIFY_WEBHOOK`, `COOLIFY_TOKEN` |
| Nhược điểm | Coolify không chờ được GitHub Actions: commit làm hỏng test vẫn lên máy chủ | Chậm hơn (chờ test, khoảng 15 đến 30 phút) |

Job `deploy` chỉ chạy khi **đẩy lên `main`** (không chạy với pull request hay chạy tay), cần cả ba job test qua; chưa đặt hai secret thì job in thông báo và bỏ qua, CI vẫn xanh. Coolify luôn build commit mới nhất của `main` lúc nhận yêu cầu.

Cài cách B:

1. Coolify: **Settings › Advanced**, bật **API Access** nếu đang tắt.
2. Coolify: **Keys & Tokens › API Tokens**, tạo token chỉ có quyền `deploy` (bỏ `read`), chép token (chỉ hiện một lần).
3. Coolify: mở ứng dụng Omega Book › **Webhooks**, chép **Deploy Webhook (auth required)**, dạng `https://<coolify>/api/v1/deploy?uuid=<mã ứng dụng>&force=false`.
4. GitHub: kho › **Settings › Secrets and variables › Actions › New repository secret**: `COOLIFY_WEBHOOK` = địa chỉ ở bước 3, `COOLIFY_TOKEN` = token ở bước 2.
5. Coolify: ứng dụng › **Advanced › Deployment › Auto deploy** chọn *Manual deployments only*, để mỗi lần đẩy chỉ triển khai một lần.

Job gửi `POST` kèm `Authorization: Bearer`, như tài liệu Deploy Webhooks hiện nay của Coolify. Bản Coolify cũ chỉ nhận `GET` ở địa chỉ này: khi đó log của job báo lỗi `405`, đổi `--request POST` thành `--request GET` trong `ci.yml` hoặc nâng cấp Coolify.

## Chuẩn bị

- Một máy chủ đã cài Coolify 4 (hoặc máy chủ do Coolify quản lý), **tối thiểu 2 CPU, 4 GB RAM** (lúc build, Maven và Angular cùng chạy; khi chạy máy chủ Java dùng khoảng 0,5 đến 1 GB), 20 GB đĩa trống.
- Một tên miền riêng cho bản web, ví dụ `pos.example.vn`, có bản ghi DNS `A` (và `AAAA` nếu có IPv6) trỏ về IP máy chủ Coolify; cổng 80, 443 mở. Không đặt bản web chung tên miền cha với trang khác không tin cậy (cookie CSRF, xem [api.md](api.md#bản-web-đăng-nhập-bằng-cookie-httponly-w9a)).
- Coolify nối được kho GitHub riêng tư: **Sources › + Add › GitHub App**, cài App cho tài khoản / tổ chức có kho `omega-book-distributed` và chọn kho này.

## Tạo ứng dụng trên Coolify

Tên nút có thể khác đôi chút giữa các bản Coolify; các bước dưới theo tài liệu Coolify 4 hiện nay.

1. **Projects › + Add**: tạo dự án, ví dụ `Omega Book`, mở môi trường `production`.
2. **+ New › Private Repository (with GitHub App)**: chọn GitHub App ở trên, kho `omega-book-distributed`, nhánh `main`.
3. **Build pack: Docker Compose**. **Base Directory**: `/`. **Docker Compose Location**: `/docker-compose.yml`. Lưu.
4. Coolify đọc file compose và hiện ba dịch vụ. Ở dịch vụ **web**, đặt **Domains** là `https://pos.example.vn` (không thêm cổng: nginx nghe cổng 80, cổng mặc định của Coolify). `server` và `db` để trống tên miền. Coolify có thể tự gán cho `web` một địa chỉ thử dạng `http://...sslip.io`: thay bằng tên miền thật, phải là `https://`.
5. **Environment Variables**: xem bảng dưới. Ba biến `SERVICE_*` Coolify đã tự sinh, không phải điền. Bấm **Save**.
6. **Deploy**. Lần đầu mất khoảng 5 đến 10 phút (tải image, thư viện Maven, npm). Xem **Deployment Logs**; xong thì ba dịch vụ ở trạng thái *healthy* (máy chủ có tối đa 3 phút để khởi động lần đầu).
7. Mở `https://pos.example.vn`: hiện trang đăng nhập. Đăng nhập `admin` / `admin` rồi **đổi mật khẩu ngay**: mục [Lần chạy đầu](#lần-chạy-đầu-cửa-hàng-và-tài-khoản-quản-trị).

Mỗi lần sửa biến môi trường phải **Redeploy** (Coolify ghi biến lúc triển khai; *Restart* có thể vẫn dùng giá trị cũ).

## Biến môi trường

Coolify tạo một biến cho mỗi `${...}` trong [`docker-compose.yml`](../docker-compose.yml). Biến không có trong bảng (địa chỉ CSDL, `OMEGA_STORAGE_DIR=/data`, `OMEGA_FORWARD_HEADERS=native`, tài khoản CSDL `omega`, tên CSDL `omegabook`) đã ghi cố định trong file compose.

| Biến | Bắt buộc | Ý nghĩa | Ví dụ | Ai tạo |
|---|---|---|---|---|
| `SERVICE_PASSWORD_POSTGRES` | Có | Mật khẩu của tài khoản CSDL `omega` (dùng chung cho `db` và `server`) | (32 kí tự ngẫu nhiên) | Coolify tự sinh. **Không đổi sau lần chạy đầu**: PostgreSQL chỉ đặt mật khẩu khi tạo CSDL, đổi biến thì server không đăng nhập CSDL được |
| `SERVICE_PASSWORD_64_JWT` | Có | Khoá ký phiên đăng nhập (`OMEGA_JWT_SECRET`) | (64 kí tự ngẫu nhiên) | Coolify tự sinh. Đổi thì mọi người bị đăng xuất |
| `SERVICE_URL_WEB` | Không | Địa chỉ công khai của `web`, mặc định cho `OMEGA_PUBLIC_BASE_URL` | `https://pos.example.vn` | Coolify, theo tên miền đặt cho `web` |
| `OMEGA_INITIAL_ADMIN_ID`, `OMEGA_INITIAL_ADMIN_PASSWORD` | Không | Tên đăng nhập và mật khẩu của tài khoản **Quản trị hệ thống** mà server tự tạo ở lần chạy đầu (CSDL chưa có nhân viên nào). Trống: `admin` / `admin`. Có nhân viên rồi thì không còn tác dụng (đổi biến **không** đổi mật khẩu) | `admin` | Mặc định; nên đặt mật khẩu riêng **trước lần triển khai đầu** (mục dưới) |
| `OMEGA_INITIAL_STORE_NAME`, `OMEGA_INITIAL_STORE_ADDRESS` | Không | Tên, địa chỉ cửa hàng đầu tiên (`ST001`) tạo cùng lúc. Trống: "Omega Book", không địa chỉ. Sửa được sau trên giao diện | `Omega Book Gò Vấp` | Bạn, nếu muốn |
| `OMEGA_INITIAL_ADMIN_ENABLED` | Không | `false`: không tự tạo gì ở lần chạy đầu (tự tạo bằng SQL) | `true` | Mặc định `true` |
| `OMEGA_BOOTSTRAP_ADMIN` | Không | Mã nhân viên được gán **Quản trị hệ thống** khi CSDL đã có nhân viên nhưng chưa ai có vai trò này (vừa chuyển dữ liệu từ hệ thống cũ, hoặc tạo tài khoản bằng SQL) | `NV119902026001` | Bạn, chỉ khi cần; để trống sau khi xong |
| `OMEGA_COOKIE_SECURE` | Không | `true` (mặc định): cookie của bản web chỉ gửi qua https. Giữ `true` trên Coolify | `true` | Mặc định |
| `OMEGA_PUBLIC_BASE_URL` | Không | Địa chỉ PayOS, MoMo gọi về. Trống: lấy `SERVICE_URL_WEB`; không có địa chỉ công khai thì server tự hỏi cổng (chậm hơn vài giây) | `https://pos.example.vn` | Bạn, chỉ khi khác tên miền của `web` |
| `OMEGA_PAYOS_CLIENT_ID`, `OMEGA_PAYOS_API_KEY`, `OMEGA_PAYOS_CHECKSUM_KEY` | Không | Khoá kênh thanh toán payOS; thiếu một trong ba thì không có nút PayOS | `<client id payOS>` | Bạn, lấy ở trang quản lí payOS. Đánh dấu **Is Secret** (nếu Coolify có) |
| `OMEGA_MOMO_ENDPOINT` | Không | `https://test-payment.momo.vn` (thử, mặc định) hoặc `https://payment.momo.vn` (thật) | `https://payment.momo.vn` | Bạn |
| `OMEGA_MOMO_PARTNER_CODE`, `OMEGA_MOMO_ACCESS_KEY`, `OMEGA_MOMO_SECRET_KEY` | Không | Khoá đối tác MoMo; thiếu một trong ba thì không có nút MoMo | `<partner code MoMo>` | Bạn, theo hợp đồng / bộ khoá thử của MoMo |
| `OMEGA_RELEASE_PUBLIC_KEY` | Không | Khoá công khai phát hành bản máy quầy: **nội dung** một dòng Base64 của `release-public-key.txt` (trong container không có file đó). Trống: tải gói lên được nhưng không phát hành được | `<nội dung release-public-key.txt>` | Bạn, bằng lệnh `keygen` ([README](../README.md#phát-hành-bản-máy-quầy)). **Không bao giờ** đưa khoá bí mật lên Coolify |
| `OMEGA_ALLOW_DEV_CLIENTS` | Không | `true`: bản JavaFX build từ mã nguồn (`dev`) vẫn đăng nhập được khi đã đặt phiên bản tối thiểu | `false` | Mặc định `false` |
| `TZ` | Không | Múi giờ của container (log, giờ hệ điều hành). Giờ nghiệp vụ luôn theo `omega.time-zone` | `Asia/Ho_Chi_Minh` | Mặc định |

Ý nghĩa đầy đủ của các biến `OMEGA_*`: [README, Cấu hình server](../README.md#3-cấu-hình-server). Đặt webhook payOS ở trang kênh thanh toán payOS là `https://pos.example.vn/api/payment-webhooks/payos` ([README, Thanh toán PayOS / MoMo](../README.md#thanh-toán-payos--momo)).

Biến `SERVICE_*` là "biến tự sinh" (magic variables) của Coolify, theo tài liệu Docker Compose của Coolify: `SERVICE_PASSWORD_<ID>` sinh mật khẩu 32 kí tự chữ và số, `SERVICE_PASSWORD_64_<ID>` 64 kí tự, `SERVICE_URL_<DỊCH VỤ>` là địa chỉ (có `https://`) của dịch vụ đó. Giá trị được giữ qua các lần triển khai và sửa được ở **Environment Variables**.

## Lần chạy đầu: cửa hàng và tài khoản quản trị

CSDL mới chỉ có bảng. Ở lần khởi động đầu (CSDL **chưa có nhân viên nào**), server tự tạo:

- cửa hàng `ST001` (tên theo `OMEGA_INITIAL_STORE_NAME`, mặc định "Omega Book") và "Quầy 1" (`ST001-Q1`);
- khách lẻ `KH000000000`;
- tài khoản **`admin`**, mật khẩu **`admin`**, giữ vai trò **Quản trị hệ thống** trên toàn chuỗi: có **mọi quyền** ở mọi cửa hàng.

Log của `server` ghi `Khởi tạo lần đầu xong: đã tạo tài khoản Quản trị hệ thống, tên đăng nhập ADMIN...` (không ghi mật khẩu). Việc cần làm:

1. Mở `https://pos.example.vn`, đăng nhập `admin` / `admin` (tên đăng nhập không phân biệt hoa thường; trong danh sách nhân viên mã hiện là `ADMIN`).
2. **Đổi mật khẩu ngay**: đăng xuất, bấm nút đổi mật khẩu ở màn hình đăng nhập (mật khẩu mới ít nhất 8 kí tự, có chữ hoa, chữ thường và số). Trang web nằm trên Internet công khai: chừng nào chưa đổi, **ai cũng đăng nhập được bằng `admin` / `admin` với toàn quyền**.
3. Điền **Quản trị hệ thống › Thông tin doanh nghiệp**, sửa tên, địa chỉ cửa hàng, thêm cửa hàng, nhân viên, phân quyền, quầy, sản phẩm trên giao diện. Nên tạo tài khoản riêng cho từng người, không dùng chung `admin` để bán hàng.

Muốn tên đăng nhập, mật khẩu khác ngay từ đầu (an toàn hơn, không có lúc nào dùng `admin` / `admin`): đặt `OMEGA_INITIAL_ADMIN_ID`, `OMEGA_INITIAL_ADMIN_PASSWORD` (đánh dấu **Is Secret**), `OMEGA_INITIAL_STORE_NAME`, `OMEGA_INITIAL_STORE_ADDRESS` ở **Environment Variables** **trước lần triển khai đầu**. Tên đăng nhập gồm 3 đến 32 chữ cái không dấu, chữ số, dấu `.` `-` `_`. Các biến này chỉ được đọc khi CSDL chưa có nhân viên nào: sau đó đổi biến không đổi mật khẩu, và server không bao giờ tạo lại hay sửa tài khoản đã có. Quên mật khẩu `admin`: một Quản trị khác đặt lại ở **Quản lí nhân viên**.

Không muốn server tự tạo: đặt `OMEGA_INITIAL_ADMIN_ENABLED=false`, rồi tạo tay bằng `psql` trong container `db` (ứng dụng › **Terminal**, `psql -U omega -d omegabook`) theo các lệnh `INSERT` ở [README, Dữ liệu ban đầu](../README.md#5-dữ-liệu-ban-đầu), đặt `OMEGA_BOOTSTRAP_ADMIN` = mã nhân viên vừa tạo và **Redeploy**.

Chuyển dữ liệu từ hệ thống cũ (SQL Server): [nang-cap-tu-he-thong-cu.md](nang-cap-tu-he-thong-cu.md) (lệnh `db-transfer` cần CSDL đích trống, nên chạy trước lần khởi động đầu của server, từ một máy nối được cả hai CSDL). CSDL chuyển sang đã có nhân viên nên server không tạo `admin`; dùng `OMEGA_BOOTSTRAP_ADMIN` để gán Quản trị cho một nhân viên đã có. Dữ liệu mẫu (`db-load-sample`) chỉ dành cho máy thử, không nạp lên máy chủ thật.

## Máy quầy JavaFX, Swing và bộ cài

Địa chỉ server của máy quầy là `https://pos.example.vn` (ứng dụng tự thêm `/api/...`; không ghi cổng 8080): `omega.server.url=https://pos.example.vn` trong `omega-book-client.properties`, lúc trình cập nhật hỏi ở lần mở đầu, hoặc khi đóng bộ cài: `packaging/build-installer.sh --server-url https://pos.example.vn ...` ([README, Cài ứng dụng máy quầy](../README.md#6-cài-ứng-dụng-máy-quầy)). Máy quầy đi qua nginx như bản web (đăng nhập bằng `Authorization: Bearer`, không dùng cookie); tải bản cập nhật và gói phát hành (tối đa 300 MB) cũng qua đây.

## Sao lưu

Dữ liệu nằm ở ba volume (Coolify thêm tiền tố mã ứng dụng vào tên; xem **Persistent Storage**):

| Volume | Container, đường dẫn | Nội dung |
|---|---|---|
| `omega-postgres` | `db`: `/var/lib/postgresql` | CSDL đang chạy. Không sao lưu thẳng thư mục này khi PostgreSQL đang chạy (file có thể không nhất quán) |
| `omega-backups` | `db`: `/backups` | Bản `pg_dump` do tác vụ định kì dưới đây ghi |
| `omega-data` | `server`: `/data` | Ảnh sản phẩm, file nhập Excel, gói phát hành máy quầy (`client-releases/`). Không có trong CSDL |

Mỗi bản sao lưu phải gồm **cả CSDL lẫn `omega-data`**, lấy cùng lúc ([README, Vận hành](../README.md#vận-hành)):

1. **CSDL**: ứng dụng › **Scheduled Tasks › + Add**: container `db`, tần suất ví dụ `0 1 * * *` (1 giờ sáng), lệnh:

   ```sh
   umask 077 && pg_dump -U omega -Fc omegabook > /backups/omegabook-$(date +%F-%H%M).dump && find /backups -name 'omegabook-*.dump' -mtime +14 -delete
   ```

   (giữ 14 ngày). Bấm **Execute Now** một lần, xem kết quả ở **Recent executions**.
2. **File và bản dump ra ngoài máy chủ**: ứng dụng › **Backups › Storage backups › Add** cho volume `omega-data` và `omega-backups`, chạy sau tác vụ trên (ví dụ `30 1 * * *`), gửi tới S3 / SFTP (khai ở **Storages** của Coolify). Bản sao chỉ nằm trên chính máy chủ thì không cứu được khi mất máy chủ.
3. Khoá bí mật phát hành máy quầy không nằm trên máy chủ: sao lưu riêng, ngoại tuyến.

Khôi phục (báo các quầy ngừng bán trước; trong lúc khôi phục, trang web và máy quầy báo lỗi):

1. Bản dump nằm ở nơi khác: chép vào volume `omega-backups` trước (giải nén bản Storage backup).
2. Coolify: ứng dụng › **Terminal**, container `db`:

   ```sh
   psql -U omega -d postgres -c "DROP DATABASE omegabook WITH (FORCE)" -c "CREATE DATABASE omegabook"
   pg_restore -U omega -d omegabook --no-owner --exit-on-error /backups/omegabook-<ngày-giờ>.dump
   ```

   `WITH (FORCE)` ngắt các kết nối của `server`. CSDL mới theo collation ICU `vi-VN` đặt lúc tạo container.
3. Khôi phục `omega-data` từ bản Storage backup cùng thời điểm (giải nén vào `/data` của `server`; file thuộc uid `10001`).
4. **Redeploy** (hoặc **Restart**) cả ứng dụng để `server` khởi động lại với dữ liệu đã khôi phục.

## Cập nhật, quay lại bản cũ, log

- **Cập nhật**: đẩy lên `main` (cách A: Coolify build ngay; cách B: sau khi CI qua). Coolify build image mới, thay container; server tự chạy migration Flyway mới khi khởi động. Bản có migration mới: sao lưu trước (Scheduled Task › **Execute Now**). Bản web mới có hiệu lực ở lần tải trang kế tiếp (`index.html` không cache); máy quầy JavaFX cập nhật theo [Phát hành bản máy quầy](../README.md#phát-hành-bản-máy-quầy), không theo lần triển khai này.
- **Triển khai lại tay**: **Redeploy** (chọn *Deploy (without cache)* / `force` khi nghi bộ đệm build hỏng).
- **Quay lại bản cũ**: cách chắc chắn là `git revert` commit lỗi trên `main` rồi đẩy lên. Trang **Rollback** của Coolify dựng lại image cũ còn giữ trên máy chủ (nếu bản Coolify hỗ trợ cho ứng dụng Docker Compose), nhưng **không lùi CSDL**: migration đã chạy vẫn còn (Flyway của bản cũ bỏ qua migration mới hơn nó, nhưng mã cũ có thể không chạy đúng với bảng mới). Cần lùi cả dữ liệu thì khôi phục bản sao lưu lấy trước lần cập nhật.
- **Log**: ứng dụng › **Logs**, chọn `server`, `web` hoặc `db`; log của lần build ở **Deployments**. **Terminal** để vào từng container (`server` chạy bằng người dùng `omega`, không có quyền root).

## Sự cố thường gặp

| Hiện tượng | Nguyên nhân, cách sửa |
|---|---|
| Đăng nhập xong vẫn quay về trang đăng nhập, hoặc báo lỗi CSRF | Trang mở bằng `http://`: cookie `Secure` không được gửi. Đặt tên miền `https://` cho `web` |
| `No Available Server` / 404 của proxy | Tên miền chưa gán cho dịch vụ `web`, hoặc `web` chưa *healthy* (chờ `server` khởi động). Xem **Logs** |
| `502 Bad Gateway` ở `/api/...` | `server` đang khởi động lại hoặc lỗi: xem log của `server` |
| Server dừng ngay lúc khởi động, log nói không đăng nhập được CSDL | Đã đổi `SERVICE_PASSWORD_POSTGRES` sau lần chạy đầu. Đặt lại giá trị cũ, hoặc đổi mật khẩu trong `psql` (`ALTER ROLE omega PASSWORD '...'`) cho khớp |
| Server dừng ngay vì `OMEGA_RELEASE_PUBLIC_KEY` | Giá trị không phải khoá công khai Base64 hợp lệ (dán đường dẫn file thay vì nội dung). Dán đúng một dòng nội dung file |
| Build hết bộ nhớ | Máy chủ dưới 4 GB RAM: thêm swap, hoặc build ở máy khác |
| Tải gói phát hành, file lớn báo `413` | nginx nhận tối đa 310 MB; server giới hạn từng loại (ảnh 5 MB, Excel 50 MB, gói máy quầy 300 MB) |

## Chạy thử ở máy

Cùng file compose chạy được ngoài Coolify, trên máy có Docker (Compose 2.24+):

```bash
cp .env.example .env                                   # thay mọi <...>, ví dụ bằng openssl rand -hex 32
cp docker-compose.override.example.yml docker-compose.override.yml   # mở cổng 127.0.0.1:8088 cho web
docker compose up -d --build
docker compose ps                                       # chờ ba dịch vụ healthy
```

Mở `http://localhost:8088` (trình duyệt coi `localhost` là an toàn nên cookie `Secure` vẫn chạy; mở bằng IP / tên máy khác qua http thì đặt `OMEGA_COOKIE_SECURE=false` trong `.env`). Đăng nhập `admin` / `admin` (tài khoản server tự tạo, xem [Lần chạy đầu](#lần-chạy-đầu-cửa-hàng-và-tài-khoản-quản-trị); đổi tên đăng nhập, mật khẩu ban đầu bằng `OMEGA_INITIAL_ADMIN_ID`, `OMEGA_INITIAL_ADMIN_PASSWORD` trong `.env` trước lần `up` đầu). Xoá hết (cả dữ liệu): `docker compose down -v`. `.env` và `docker-compose.override.yml` không đưa vào git.
