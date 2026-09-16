# Dành cho lập trình viên

Cấu trúc mã nguồn, migration CSDL, build, test và dữ liệu mẫu. Cài đặt, cấu hình để dùng: xem [README](../README.md).

## Module

```
 omega-book-client    ─┐
   (Swing, bản cũ)     ├─ REST/JSON + JWT ──► omega-book-server ──► PostgreSQL 18 (omegabook)
 omega-book-client-fx ─┤                        (Spring Boot, Flyway)
   (JavaFX)            │
 omega-book-web ───────┘  (Angular, qua nginx cùng nguồn)
        Swing, JavaFX dùng omega-book-client-core; client-core và server dùng omega-book-documents (PDF, Excel)
```

| Module | Vai trò |
|---|---|
| `omega-book-common` | Hợp đồng API dùng chung cho client và server: DTO (record), enum, mã lỗi, đường dẫn API. Không phụ thuộc framework. |
| `omega-book-documents` | Mẫu PDF (hoá đơn, đổi trả, kết ca, kết toán ngày, tem mã vạch, phiếu voucher; kèm font tiếng Việt) và Excel (bảng, báo cáo nhiều phần, voucher) dùng chung cho máy quầy JavaFX/Swing và server (PDF/Excel cho bản web). Chỉ phụ thuộc `omega-book-common`, iText 5, Apache POI, Barbecue. |
| `omega-book-server` | REST server Spring Boot 4: Spring Data JPA, Spring Security + JWT, Flyway. Mọi quy tắc nghiệp vụ và phân quyền nằm ở đây. |
| `omega-book-client-core` | Phần client không dính giao diện, dùng chung cho Swing và JavaFX: gọi REST (`api`), cấu hình, phiên đăng nhập, bảng quyền của menu (`menu.Feature`), định dạng số tiền/ngày (`format.Formats`), Excel, PDF (kèm font tiếng Việt), phần tính của thống kê. Không phụ thuộc Swing hay JavaFX. |
| `omega-book-client` | Ứng dụng Swing cho nhân viên cửa hàng (bản cũ, vẫn dùng đầy đủ; giai đoạn FX8, bỏ bản Swing, tạm hoãn). Mọi màn hình gọi REST. |
| `omega-book-launcher` | Trình cập nhật trong bộ cài máy quầy (Java thuần, cửa sổ chờ Swing nhỏ; chỉ phụ thuộc `omega-book-common`): hỏi server bản mới, tải (tải tiếp được), kiểm tra chữ ký Ed25519 và SHA-256, đổi bản nguyên tử, giữ bản trước, mở client bằng cùng Java. Cũng là công cụ của người phát hành: `keygen`, `release-bundle`, `release-verify`. |
| `omega-book-client-fx` | Ứng dụng JavaFX, giao diện mới (đang chuyển dần, xem [kế hoạch](ke-hoach-chuyen-javafx.md)). Chạy song song với bản Swing, cùng server và cấu hình. |
| `omega-book-web` | Ứng dụng web Angular 22 + PrimeNG (không phải module Maven; build bằng `npm`). Đang chuyển giao diện từ JavaFX sang, xem [kế hoạch](ke-hoach-chuyen-angular.md). |

## Migration CSDL

Schema do **Flyway** quản lý (`omega-book-server/src/main/resources/db/migration`). Hibernate không tự sửa bảng.

**Tạo bảng.** Chạy server một lần với CSDL trống: Flyway chạy lần lượt `V1` tới bản mới nhất. `V1`, `V9` tạo hai tiện ích `unaccent`, `pg_trgm` trong schema `public`; cả hai thuộc loại "trusted" nên chủ CSDL tự tạo được. Nếu tiện ích đã được tạo sẵn ở schema khác, migration dừng và chỉ cách sửa (chủ CSDL `DROP EXTENSION ...;` rồi chạy lại). CSDL PostgreSQL luôn được tạo từ trống (bằng Flyway hoặc bằng công cụ chuyển dữ liệu), không dùng baseline.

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
| `V14__client_releases.sql` | Phiên bản máy quầy: bản phát hành `ClientRelease` (phiên bản, nền tảng, trạng thái `DRAFT`/`PUBLISHED`/`WITHDRAWN`, bản kê đã ký và chữ ký nguyên văn, số file, dung lượng, người và lúc tải lên/phát hành/thu hồi; unique theo nền tảng + phiên bản), chính sách theo nền tảng `ClientUpdatePolicy` (phiên bản tối thiểu; có sẵn 5 dòng `win`, `mac`, `mac-aarch64`, `linux`, `linux-aarch64`, cũng là khoá để các thao tác của một nền tảng chạy lần lượt), nhật ký `ClientReleaseAudit`; `Shift` (phiên đăng nhập) thêm `clientApp`, `clientVersion`, `clientPlatform`. Quyền `CLIENT_RELEASE_MANAGE` không cấp cho vai trò mẫu nào. File của từng bản nằm ngoài CSDL, ở `{OMEGA_STORAGE_DIR}/client-releases/{nền tảng}/{phiên bản}/` |
| `V13__system_admin.sql` | Quản trị hệ thống: `Store` thêm `phoneNumber`, `active` (mặc định `true`), `createdAt`, `updatedAt`, `deactivatedAt`; nhật ký cửa hàng `StoreAudit`; tham số nghiệp vụ `SystemSetting` (khoá, giá trị số nguyên; **không** có dòng mẫu: khi khởi động, server ghi các khoá còn thiếu với giá trị trong `application.yml`, nên cấu hình riêng của máy chủ được giữ) và lịch sử `SystemSettingAudit`; thông tin doanh nghiệp `CompanyInfo` (đúng một dòng, nội dung như chữ in cứng trên hoá đơn trước đây). Quyền `STORE_MANAGE`, `SYSTEM_SETTINGS` không cấp cho vai trò mẫu nào (Quản trị ngầm có mọi quyền). Cửa hàng chưa có quầy nào được server tạo "Quầy 1" lúc khởi động (không phải migration, để `db-transfer` chép dữ liệu nguồn nguyên vẹn) |
| `V15__payment_gateways.sql` | Thanh toán PayOS, MoMo: `Bill` thêm `paymentMethod` (`CASH`, `ATM`, `PAYOS`, `MOMO`; dữ liệu cũ điền theo `payment`, ràng buộc `payment = (paymentMethod <> 'CASH')` nên chỗ cũ chỉ phân biệt tiền mặt / không tiền mặt vẫn đúng; trigger điền cột mới khi câu lệnh cũ chỉ ghi `payment`); `DayClose` thêm `payosSales`, `momoSales`; bảng lần tạo mã `PaymentAttempt` (mã `TT`, cổng, `orderCode` / mã đơn gửi cổng unique theo cổng, trạng thái, số tiền, giỏ hàng lúc tạo mã dạng JSON, quầy, ca, đơn tạm, hoá đơn tạo ra (unique), vấn đề đối soát và người xử lí, xác nhận tay), nhật kí `PaymentEvent` (mọi lần gọi cổng và cổng gọi về, đã che khoá, không có khoá ngoại để không mất dòng nào), lệnh hoàn `GatewayRefund` (mã lệnh unique theo cổng, mỗi đơn đổi trả tối đa một lệnh). Quyền `PAYMENT_RECONCILE` cho Cửa hàng trưởng, Kế toán; `PAYMENT_MANUAL_CONFIRM` cho Cửa hàng trưởng. Khoá của cổng **không** nằm trong CSDL |
| `V16__web_devices.sql` | Máy quầy web: bảng `RegisterDevice` (mã `deviceID` tự tăng, quầy, tên, `tokenHash` là SHA-256 hex của mã máy, unique, ràng buộc đúng 64 kí tự hex; trạng thái `ACTIVE`/`REVOKED`/`REPLACED`, người và lúc đăng kí/thu hồi, `lastSeenAt`, `lastEmployeeID`, `userAgent`); `Shift` thêm `deviceID` (máy web của phiên đăng nhập); `CashSession` thêm `openDeviceID`, `closeDeviceID`. Quyền `DEVICE_MANAGE` cho Cửa hàng trưởng. Mã máy không bao giờ nằm trong CSDL |


## Build

```bash
mvn -o -B verify          # build và chạy toàn bộ test (bỏ -o nếu máy chưa có thư viện trong ~/.m2)
mvn -pl omega-book-server -am package -DskipTests
mvn -pl omega-book-client-fx -am package -DskipTests
mvn -pl omega-book-client -am package -DskipTests
```

- Jar không có trên Maven Central (`swing-toast-notifications` của bản Swing) nằm trong `omega-book-client/local-repo/`, Maven tự đọc từ đó.
- Font in PDF (hoá đơn, phiếu quỹ, phiếu voucher, tem mã vạch) nằm trong jar của `omega-book-documents`, nên in được dù chạy ở thư mục nào.
- Bản JavaFX: `mvn -pl omega-book-client-fx javafx:run` chỉ chạy được khi các module đã `mvn install` trên máy; cách chắc chắn là `java -jar`. JavaFX có thể in `WARNING: Unsupported JavaFX configuration: classes were loaded from 'unnamed module'`: do chạy từ classpath, không ảnh hưởng gì.
- Tuỳ chọn cho người phát triển giao diện: `-Domega.dev=true` thêm trang **Mẫu giao diện** (mọi thành phần ở cả sáng và tối); tham số `--gallery` mở thẳng trang đó, không cần đăng nhập.
- Màu: CSS (`omega-book-client-fx/src/main/resources/com/omegabook/fx/theme/app.css` và CSS từng màn hình) chỉ dùng biến `-ob-*`, không viết mã màu trong Java hay CSS. Màu mặc định: `theme/theme-default.properties`.
- Kế hoạch và đối chiếu chức năng của bản JavaFX: [ke-hoach-chuyen-javafx.md](ke-hoach-chuyen-javafx.md).

## Ứng dụng web (`omega-book-web`)

Cần Node 24 LTS (hoặc `^22.22.3`, `>=26`) và npm. Mọi lệnh chạy trong `omega-book-web/`:

```bash
npm ci                 # cài thư viện theo package-lock.json
npm start              # ng serve ở http://localhost:4200, /api chuyển về http://localhost:8080 (proxy.conf.json)
npm run build          # bản build vào dist/omega-book-web/browser (tên file có mã băm, SRI)
npm run lint           # angular-eslint (kể cả quy tắc: tính năng không import tính năng khác) + Prettier
npm test               # Vitest (jsdom), chạy một lần; npm run test:watch để chạy lại khi sửa
npm run e2e            # Playwright với server thật (xem dưới)
```

Cấu trúc theo [kế hoạch, mục 3](ke-hoach-chuyen-angular.md#3-cấu-trúc-thư-mục): `core/` (api, auth, access, device, errors, hotkeys, scanner, layout, config), `shared/` (ui, pipes, utils), `features/<nhóm>/` (`<nhóm>.routes.ts`, `pages/`, `data/`, `components/`). ESLint chặn một tính năng import tính năng khác, và `core/`, `shared/` import `features/`; phần dùng chung đưa vào `shared/` hoặc `core/`.

- Menu, tên màn hình, quyền của menu: `core/layout/features.ts`, chép theo `Feature`/`Area` của JavaFX (cùng thứ tự, cùng quyền); mỗi màn hình chưa chuyển hiện trang "đang chuyển" kèm giai đoạn (W1–W8). Thêm màn hình: viết trang trong `features/<nhóm>/pages/`, khai báo trong `<nhóm>.routes.ts` (`featureRoutes(area, {KEY: () => import(...)})`); giai đoạn làm xong thì thêm vào `DONE_PHASES` trong `features.ts` (menu thôi ghi nhãn W..).
- Phạm vi quyền: `core/access/permission-scopes.ts`, phải khớp `Permission` của Java (test so với `x-omega-permissions` trong `openapi/openapi.json`).
- Phím tắt: bảng `core/hotkeys/hotkeys.ts` (so theo `event.code`, chạy đúng khi gõ tiếng Việt và trên bàn phím khác kiểu); test chặn phím trình duyệt giữ (Ctrl+W, Ctrl+T, Ctrl+N, F5…) và tổ hợp trùng. Máy quét: `core/scanner` (chép quy tắc `ScanBuffer` của JavaFX).
- Màu: biến `--ob-*` trong `src/styles/theme.css` (cùng tên với token JavaFX) và preset PrimeNG `core/layout/theme-preset.ts` (màu chính #304B8E, chế độ tối bằng lớp `.dark`). Không viết mã màu trong thành phần.
- Token đăng nhập chỉ ở bộ nhớ và `sessionStorage` (đóng tab là mất; F5 vẫn giữ). Mã máy quầy là cookie HttpOnly, JavaScript không đọc được.

- Bán hàng (W1): `features/sales/data/` (`sales.store.ts` giỏ, báo giá, khách, voucher, đơn tạm, thanh toán; `checkout.store.ts` bảng thanh toán, mã QR, hỏi trạng thái; `sales-text.ts` câu chữ chép `SalesText`; `order-snapshot.ts` giữ đơn trong `sessionStorage`), `components/`, `pages/sales-page.*`. Ca thu ngân dùng chung: `core/cash/` (`CashRegisterStore`, hộp thoại mở/nộp/kết ca). Tờ tiền: `shared/utils/cash-notes.ts`; mã voucher: `shared/utils/voucher-codes.ts` (chép `VoucherCodes` của common, sửa một bên thì sửa cả hai); mã QR: `shared/ui/qr-code.ts` (thư viện `qrcode`). Phím `Esc`, `Enter` của bảng thanh toán bắt tại thành phần, không qua `HotkeyService`.

### Client API sinh từ OpenAPI

`src/app/core/api/` sinh bằng [orval](https://orval.dev) từ `openapi/openapi.json`; **không sửa tay**, có trong git để build web không cần server. Sau khi đổi API ở server:

```bash
mvn -B verify                          # OpenApiIntegrationTest ghi lại omega-book-web/openapi/openapi.json
cd omega-book-web && npm run api:generate
# hoặc lấy từ server đang chạy với OMEGA_API_DOCS=true:
npm run api:fetch -- http://localhost:8080 && npm run api:generate
```

`OpenApiIntegrationTest` kiểm tra mô tả đủ để sinh client: `operationId` không trùng, enum là schema riêng, trường bắt buộc, lỗi là `ApiProblem`, file PDF/Excel là `binary`, đăng nhập không cần token, Swagger UI tắt mặc định. Đặt tên `operationId` theo tên hàm của controller; trùng tên ở hai controller thì đổi tên hàm.

### Test đầu cuối (Playwright)

`npm run e2e` tự chạy:
1. `scripts/e2e-server.mjs`: `mvn test-compile` module server rồi chạy `com.omegabook.server.support.E2eServer` (test scope): PostgreSQL trong Testcontainers, nạp `db/test-data.sql` (tài khoản `NV120032023002` cửa hàng trưởng, `NV020032023001` nhân viên bán hàng, mật khẩu `OmegaTest2026`), cổng 8080, cookie máy không bắt https. Cần Java 21, Maven, Docker.
2. `scripts/e2e-nginx.mjs`: phục vụ `dist/` bằng nginx với đúng `nginx/snippets` của bản triển khai (CSP có nonce, cache, SPA) ở cổng 4300. Cần `npm run build` trước (sửa mã web thì build lại, không thì test chạy trên bản cũ) và `nginx` trong PATH. Thư mục tạm của nginx được đặt quyền 0755: chạy bằng root thì tiến trình con nginx (nobody) mới ghi được thân request lớn (file Excel) vào đó. Không có nginx: `E2E_WEB=serve npm run e2e` (dùng `ng serve`, không kiểm CSP).

Đã có server chạy sẵn ở 8080 (hay trang ở 4300) thì Playwright dùng luôn. Trình duyệt: `E2E_CHROMIUM=<đường dẫn chrome>` (mặc định `/opt/pw-browsers/chromium`), hoặc `npx playwright install chromium` rồi đặt `E2E_CHROMIUM=` trống. Test chỉ kiểm chữ và vai trò trên DOM, không chụp màn hình; mỗi test kiểm không có lỗi console (kể cả vi phạm CSP).

E2eServer chạy PayOS, MoMo giả (`FakeGateways`, không gọi ra ngoài) và mở cổng điều khiển `127.0.0.1:8091` (`OMEGA_E2E_CONTROL_PORT`): `POST /pay/payos`, `POST /pay/momo` cho khách "trả" mã mới nhất. `e2e/sales.spec.ts`: đăng kí máy → mở ca → quét/tìm → giỏ → tiền mặt theo tờ → hoá đơn PDF → kết ca; voucher; đơn tạm và tải lại trang; PayOS, MoMo, huỷ mã. PDF vẫn do máy chủ tạo (test kiểm `%PDF`, `application/pdf`) nhưng trình duyệt nhận bản chữ và `print()` bị thay, để Chromium chạy không màn hình không mở trình in. `e2e/catalog.spec.ts` (W2): thương hiệu thêm/sửa/tìm và chọn dòng bằng bàn phím, nhà cung cấp kiểm tra và thêm; sản phẩm thêm sách có ảnh, sửa giá, thêm ảnh, đặt ảnh chính; nhập Excel (`GET /import-file` của cổng điều khiển trả file dựng từ file mẫu thật bằng `E2eImportFiles`: một dòng hợp lệ có ảnh, một dòng lỗi, một văn phòng phẩm; ISBN, mã vạch mới mỗi lần) xem trước, lọc dòng lỗi, ghi rồi tìm thấy sản phẩm mới; in tem (kiểm phía máy chủ: `/api/products/{id}/barcode-labels` trả `application/pdf` bắt đầu `%PDF`); khách hàng thêm/sửa, khách vãng lai không sửa được; kế toán (không có quyền sửa) chỉ xem, in tem. Mỗi test đăng xuất ở cuối. E2eServer lưu ảnh, file nhập tạm ở thư mục tạm (`--omega.storage.dir`), không ghi `./omega-data`. Các test dùng chung một CSDL theo thứ tự file (catalog → devices → login-shell → sales).

## Phát hành bản máy quầy

Lệnh cho người vận hành (tạo khoá, build, ký, đóng bộ cài): [README, Phát hành bản máy quầy](../README.md#phát-hành-bản-máy-quầy). Thiết kế:

- **Phiên bản.** `omega-book-client-fx` ghi phiên bản và nền tảng vào `com/omegabook/fx/build.properties` (Maven điền từ `-Domega.release.version`, `-Domega.release.platform`; mặc định `dev` và trống) và vào manifest của jar (`Implementation-Version`, `Omega-Release-Platform`). `ClientBuild.version()` đọc file này (`-Domega.client.version` để thử). Phiên bản là `x.y.z` (thêm `-nhãn` cho bản thử, xếp trước bản chính thức), `dev` không bao giờ được coi là mới hơn hay cũ hơn bản nào. Mọi yêu cầu REST gửi `X-Omega-Client-App` (`fx`/`swing`), `X-Omega-Client-Version`, `X-Omega-Client-Platform`; server ghi vào phiên đăng nhập.
- **Gói phát hành** (`omega-book-common`, gói `com.omegabook.common.release`): zip gồm `release.manifest` (bản kê dạng dòng, chuẩn duy nhất: phiên bản, nền tảng, lúc build, jar chính, giao thức trình cập nhật tối thiểu, `rollback-from`, ghi chú, từng file với kích thước và SHA-256, sắp theo đường dẫn), `release.sig` (chữ ký Ed25519 của đúng các byte của bản kê, Base64) và `files/<đường dẫn>`. Đọc gói: kiểm tra chữ ký **trước** khi phân tích bản kê, từ chối đường dẫn tuyệt đối, `..`, tên bắt đầu bằng dấu chấm, ký tự lạ, trùng tên không phân biệt hoa thường (Windows, macOS), symlink, file thừa, vượt kích thước khai.
- **Khoá.** `keygen` sinh cặp khoá (Java có sẵn Ed25519, không thêm thư viện). Khoá bí mật chỉ ở máy người phát hành; khoá công khai đặt cho server (`OMEGA_RELEASE_PUBLIC_KEY`, để từ chối gói ký sai ngay lúc tải lên; thiếu thì không phát hành được) và đóng vào bộ cài. Trình cập nhật ghim khoá đi kèm bộ cài ở lần chạy đầu vào thư mục dữ liệu (`release-public-key.txt`); khoá ghim thắng khoá của bộ cài cài đè sau này. Đổi khoá: xoá file ghim trên từng máy (cố ý không tự động).
- **Server** (`server.releases`): tải lên chép luồng vào `client-releases/.incoming/` có giới hạn dung lượng, giải nén có kiểm tra ra thư mục tạm, rồi dưới khoá dòng `ClientUpdatePolicy` của nền tảng mới đổi tên vào `client-releases/{nền tảng}/{phiên bản}/` (giao dịch lỗi thì dọn lại). Phát hành kiểm tra lại chữ ký và SHA-256 mọi file trên đĩa, chỉ cho phiên bản mới hơn bản mới nhất (trừ gói ký `rollback-from` bản đó). Thu hồi bị từ chối nếu bản còn lại mới nhất thấp hơn phiên bản tối thiểu. Đăng nhập: bản Swing không bị kiểm tra; bản JavaFX thấp hơn phiên bản tối thiểu của nền tảng (hoặc bản `dev` khi `allow-dev-clients=false`) nhận 426 `CLIENT_UPDATE_REQUIRED`; ứng dụng không gửi header thì bị từ chối khi đã có phiên bản tối thiểu ở bất kì nền tảng nào. Kiểm tra sau khi xác thực mật khẩu, nên không lộ gì cho người chưa đăng nhập.
- **Trình cập nhật** (`omega-book-launcher`): thư mục dữ liệu theo hệ điều hành (`-Domega.launcher.dataDir` để thử); `versions/<phiên bản>/` mỗi bản một thư mục, con trỏ `current`, `previous` ghi bằng file tạm rồi đổi tên nguyên tử; tải vào `versions/.staging-<phiên bản>/` (file `.part`, tải tiếp bằng `Range`, mạng treo 60 giây thì bỏ, `-Domega.launcher.stallSeconds`), chép lại file giống hệt từ bản đang dùng, kiểm tra từng file rồi đổi tên thư mục và kiểm tra lại cả bản trước khi đổi con trỏ. Trước **mỗi** lần chạy kiểm tra lại chữ ký và SHA-256 của bản sẽ chạy (bản bị sửa trên máy thì xoá, quay về bản trước và tải lại). Chỉ một trình cập nhật chạy một lúc (`launcher.lock`). Client chạy bằng `bin/java` của chính Java đang chạy trình cập nhật (`-jar versions/<v>/omega-book-client-fx.jar`), nhận `-Domega.server.url`, `-Domega.launcher.version`, `-Domega.launcher.notice` (lí do không cập nhật được, mã hoá URL). Client thoát mã **75** = "khởi động lại để cập nhật": trình cập nhật kiểm tra lại rồi mở bản mới. Bản vừa cài thoát lỗi trong 30 giây đầu: ghi vào `bad-versions`, quay về bản trước, không cài lại bản đó. Dọn bản cũ (trừ `current`, `previous`) sau khi client đã thoát; file Windows đang khoá thì để lần sau.
- **Bộ cài:** `packaging/build-installer.sh` (macOS, Linux) và `packaging/build-installer.ps1` (Windows): `jlink` Java thu gọn (`java.se`, `jdk.unsupported`, `jdk.crypto.ec`, `jdk.localedata`, `jdk.charsets`, `jdk.zipfs`, `jdk.accessibility`, `jdk.net`, `jdk.jfr`; giữ `bin/java` vì client chạy bằng nó) rồi `jpackage` với jar trình cập nhật, `lib/`, `release-public-key.txt` và tuỳ chọn `omega-book-client.properties`. Client cần module mới thì thêm vào danh sách này (kiểm tra bằng `jdeps --print-module-deps --class-path 'lib/*' omega-book-client-fx.jar`).

## Thanh toán qua cổng (PayOS, MoMo)

Cách dùng, biến môi trường, thử nghiệm: [README, Thanh toán PayOS / MoMo](../README.md#thanh-toán-payos--momo). Thiết kế (`omega-book-server`, gói `server.payments`):

- **Cổng.** Giao diện chung `PaymentGateway` (tạo mã, hỏi trạng thái, huỷ, kiểm tra thông báo cổng gọi về, hoàn tiền, hỏi lệnh hoàn), mỗi cổng một lớp: `PayOsGateway`, `MomoGateway`; `PaymentGateways` chỉ đưa ra cổng đã đủ khoá. HTTP bằng `java.net.http` có thời gian chờ (`connect-timeout`, `request-timeout`); hết thời gian chờ, mất kết nối là **chưa rõ kết quả** (không coi là thất bại khi đã gửi tiền đi). Chữ kí HMAC-SHA256: PayOS kí chuỗi `khoá=giá trị` xếp theo khoá của `data` (cách viết số, mảng, đối tượng giống SDK Go chính thức; test đối chiếu với vector sinh từ SDK), kí cả yêu cầu tạo mã và kiểm tra chữ kí phản hồi; MoMo kí chuỗi trường cố định theo tài liệu. So chữ kí theo thời gian không đổi.
- **Lần tạo mã** (`PaymentAttempt`, mã `TT`). `PaymentAttemptService.start` (giao dịch CSDL): cần ca đang mở của quầy, tính lại tiền giỏ hàng như `/api/sales/checkout` (không trừ kho, không dùng voucher), huỷ mã còn chờ của cùng quầy / đơn tạm, lưu giỏ hàng dạng JSON; sau khi commit mới gọi cổng (không giữ khoá CSDL khi gọi mạng). `orderCode` của PayOS lấy theo mili giây UTC × 1000 + số ngẫu nhiên, unique theo cổng.
- **Hoàn tất hai bước** (`PaymentFinalizer`). Bước 1 (khoá dòng `PaymentAttempt`): ghi đã nhận tiền hoặc đánh dấu vấn đề; webhook, IPN, hỏi trạng thái, tác vụ nền đều đi qua đây nên lặp lại hay sai thứ tự không đổi kết quả (cùng mã giao dịch: bỏ qua; tiền nhiều hơn số đã biết mà không phải lần trả mới: sai số tiền). Bước 2: tạo hoá đơn bằng đúng luồng bán hàng (`SalesService.sellPaidByGateway`, khoá ca, kiểm tra số tiền còn khớp, trừ kho, voucher, điểm); lỗi (hết hàng, ca đã kết, đơn tạm đã bán) thì không có hoá đơn, giao dịch mang `ORDER_NOT_CREATED` / `ALREADY_COMPLETED`. Mỗi giao dịch tối đa một hoá đơn (`orderID` unique, kiểm tra dưới khoá).
- **Vấn đề đối soát** (`PaymentIssue`): `LATE_PAYMENT` (tiền tới khi mã đã huỷ, hết hạn quá 2 phút, hoặc lỗi), `AMOUNT_MISMATCH`, `ORDER_NOT_CREATED`, `ALREADY_COMPLETED`, `MANUAL_CONFIRMED` (xác nhận tay; tự xoá khi cổng xác nhận đúng số tiền), `REFUND_FAILED`. Không vấn đề nào bị bỏ: chỉ hết khi người có quyền đánh dấu đã xử lí kèm ghi chú.
- **Hỏi cổng.** Máy quầy hỏi `GET /api/payment-attempts/{id}` mỗi 2 giây; server hỏi cổng tối đa mỗi `poll-interval` cho một mã (không gọi trùng khi nhiều máy cùng hỏi). `PaymentReconciler` (mỗi `reconcile-interval`): tạo hoá đơn cho giao dịch đã nhận tiền mà chưa có, hỏi mã còn chờ, mã đã huỷ / hết hạn trong 30 phút (mỗi lần) và tới `late-window` (mỗi 30 phút), mã xác nhận tay chưa được cổng xác nhận, lệnh hoàn chưa rõ kết quả.
- **Chặn bán hai lần.** Còn mã chờ chưa hết hạn ở quầy: không thanh toán tiền mặt / ATM ở quầy đó, không sửa / xoá đơn tạm của mã, không kết ca (`PAYMENT_PENDING`); dọn đơn tạm tự động bỏ qua đơn tạm có mã chờ.
- **Tiền và két.** `CashTotals` cộng theo `Bill.paymentMethod`; tiền phải có của két chỉ tính tiền mặt; ca, kết toán ngày, thống kê doanh thu có tổng PayOS, MoMo riêng. Thống kê: hoàn tiền đã chuyển khoản không tính khoản đã hoàn qua MoMo (cột riêng `refundsGateway`).
- **Hoàn tiền** (`GatewayRefundService`). Đơn đổi trả của hoá đơn MoMo được duyệt: sau commit, tạo `GatewayRefund` (khoá đơn đổi trả, kiểm tra số còn hoàn được) rồi gọi API hoàn tiền; thành công thì ghi đơn đổi trả đã hoàn (mã `MoMo <transId>`); bị từ chối thì `FAILED` (kế toán gửi lại với mã lệnh mới, hoặc chuyển khoản tay); chưa rõ thì `PENDING`, tác vụ nền hỏi lại bằng cùng mã lệnh, không gửi lại. PayOS không có API hoàn tiền: dùng luồng chuyển khoản tay sẵn có.
- **Bảo mật.** Khoá chỉ từ biến môi trường (`OmegaProperties.Payments`, `toString` che khoá); `Sanitizer` che chữ kí, khoá trong nhật kí; API, log, máy quầy không bao giờ thấy khoá. Địa chỉ cổng gọi về công khai nhưng chỉ chấp nhận thông báo có chữ kí đúng, đúng `partnerCode` (MoMo), đúng mã đơn và số tiền; thân quá 64 KB hoặc không phải JSON: 400; thông báo sai chữ kí được ghi nhật kí (đã che) rồi bỏ.
- **Máy quầy JavaFX.** `GatewayCheckout` (tạo mã, hỏi trạng thái, đếm ngược theo `secondsLeft` của server, huỷ / tạo lại / xác nhận tay), `GatewayPane` vẽ mã QR từ chuỗi server trả về bằng bộ mã hoá QR có sẵn trong iText 5 (`QrMatrix` ở `omega-book-client-core`), ô đen nền trắng ở mọi giao diện. Màn hình **Đối soát thanh toán** (`PaymentTransactionsView`). Bản Swing chỉ bán tiền mặt / ATM nhưng hiển thị đúng hình thức và tổng mới.

## Test

```bash
mvn verify
```

Cần Docker cho test tích hợp của server (Testcontainers, image `postgres:18`; test của lệnh chuyển dữ liệu cần thêm `mcr.microsoft.com/mssql/server:2022-latest`). Không có Docker thì các test tích hợp được bỏ qua.

- **Client JavaFX:** test chạy không cần màn hình (TestFX + Monocle, vẽ bằng phần mềm; cấu hình sẵn trong `omega-book-client-fx/pom.xml`, không ghi vào Preferences và file màu thật của máy chạy test): đăng nhập với máy chủ giả (sai mật khẩu, đăng nhập đè máy khác, nhớ mã nhân viên), thanh bên chỉ hiện chức năng có quyền, Trang chủ không hiện số liệu khi không có quyền, `Ctrl+K` mở màn hình, đổi sáng/tối được nhớ, làm mới quyền, hết phiên, đăng xuất; danh sách – chi tiết với dữ liệu giả (chia trang, tìm, mở chi tiết, nút theo quyền); đổi màu (biến màu trên gốc cửa sổ, trang Giao diện: chọn màu, mẫu, lưu, khôi phục, cảnh báo tương phản), đọc file màu (khoá/màu sai bị bỏ qua), tính tương phản WCAG, chạy nền (khoá nút lồng nhau, lỗi), hàng đợi yêu cầu. Bán hàng (FX1) với máy chủ giả riêng: quét mã ở mọi chỗ và trong ô tìm, báo giá cập nhật tổng tiền, sửa số lượng, thiếu hàng, voucher bị từ chối rồi áp dụng, thanh toán ghi hoá đơn PDF và không tạo đơn hai lần, voucher bị từ chối lúc thanh toán thì bỏ mã và tính lại (không thu theo số cũ), lưu tạm rồi mở lại đơn tạm (nhớ voucher), huỷ đơn tạm, chưa mở ca thì mở hộp thoại mở ca, kết ca đếm mù, giữ đơn khi chuyển màn hình; quy tắc máy quét, gợi ý mệnh giá, số tiền và câu chữ của giỏ hàng. Danh mục (FX2, máy chủ HTTP giả riêng): Sản phẩm tìm theo tên/mã và chia trang, thêm sản phẩm (lỗi ISBN trên máy và lỗi trùng ISBN từ server hiện dưới ô), sửa ảnh (thêm, đặt ảnh chính → gọi đúng PUT sản phẩm, POST ảnh, PUT thứ tự), thứ tự gọi API khi lưu ảnh và bước lỗi, không quyền thì không có nút sửa/nhập; trình nhập Excel (tải lên, lọc, dòng lỗi, ảnh của dòng, ghi, file lỗi, file sai mẫu, file quá lớn không gửi, đóng thì huỷ lần kiểm tra); Khách hàng trùng số điện thoại, khách vãng lai không sửa được; thêm thương hiệu; chi tiết nhà cung cấp; quy tắc kiểm tra (giá, VAT, năm xuất bản, số điện thoại, chiết khấu, số ngày nợ, ảnh). Đơn bán, đổi trả, hoàn tiền (FX3, máy chủ HTTP giả): tìm, lọc tiền, chia trang và chi tiết hoá đơn, in lại PDF, xuất Excel (kể cả khi không có hoá đơn khớp), không quyền thì không có nút tạo đổi trả; tạo đơn đổi trả (hoá đơn quá hạn, trả một phần có hàng lỗi rồi kiểm tra lí do/tài khoản và thân yêu cầu gửi đi, đổi sang hàng đắt hơn ra số tiền khách trả thêm, hàng khuyến mãi lỗi tự đổi 1-1, mở từ Quản lí đơn bán, quầy khác vừa trả hết thì tải lại hoá đơn); xác nhận bằng ATM, người khác vừa xác nhận/từ chối (kể cả khi đơn đã rời trang đang lọc), đơn cũ chỉ từ chối được, chưa mở ca, kế toán chỉ xem và in; hoàn tiền (quá hạn, thiếu mã giao dịch, ghi nhận, người khác đã hoàn, xuất Excel mọi trang, chép số tài khoản); quy tắc lập đơn và câu chữ số tiền. Nhập hàng và kho (FX4, máy chủ HTTP giả riêng): đơn đặt hàng lập nháp (chiết khấu sách theo nhà cung cấp) → đặt → nhận hai đợt (nhận quá số còn lại bị chặn trên máy) → hoàn tất; huỷ/đóng theo trạng thái và cửa hàng; trả hàng NCC (kiểm tra, hỏi lại, gửi loại hàng); thanh toán công nợ (mặc định phần quá hạn, báo trừ nợ cũ nhất trước, vượt công nợ báo trên máy và lỗi `PAYMENT_EXCEEDS_BALANCE` hiện dưới ô); tồn kho lọc hàng cần nhập/loại, tô dòng, xuất Excel, đặt tồn tối thiểu; thẻ kho lọc sẵn sản phẩm, số có dấu, báo cáo nhập – xuất – tồn; chuyển kho xuất và nhận thiếu (cần ghi chú); kiểm kê đếm nhanh (mã sản phẩm, mã vạch, mã ngoài phiếu), lưu, hỏi khi đóng còn dòng chưa lưu, chặn cân bằng khi lệch chưa ghi nguyên nhân rồi cân bằng; mở phiếu theo danh sách mã; xuất huỷ mặc định hàng lỗi và hỏi lại; quản lý ở cửa hàng khác cân bằng được mà không đếm được; nút theo quyền; quy tắc tính tiền đơn, số nhận, thanh toán, bảng đếm, nhận chuyển kho, các bước trạng thái. Khuyến mãi và voucher (FX5, máy chủ HTTP giả riêng): tạo khuyến mãi sản phẩm (lỗi trên máy dưới từng ô, sản phẩm trùng/không thấy, lỗi `endedDate` của server dưới ô, thân yêu cầu), khuyến mãi hoá đơn chỉ chọn được cửa hàng có quyền, câu xem trước; sửa chương trình đang chạy chỉ đổi được vài ô, dừng (lí do), kích hoạt kèm cảnh báo, xoá nháp, lịch sử, nút theo quyền ở từng cửa hàng; tạo đợt voucher (tiền tố sai, lỗi server dưới ô, cảnh báo sau khi lưu), sinh mã → kích hoạt → phát hành mã đang chọn → huỷ một khoảng mã → phát hành cho khách theo số điện thoại, đợt gắn tên chỉ phát hành theo khách, nhập mã từ Excel (file mẫu, lỗi trong file, lỗi server theo dòng), xuất Excel, in phiếu, tra mã, mở khoá ô voucher, quyền quản lí/xuất; quy tắc kiểm tra và câu xem trước. Nhân viên, phân quyền, quỹ tiền mặt (FX6, máy chủ HTTP giả): thêm nhân viên (chưa đủ 15 tuổi bị chặn, mật khẩu tạm hiện một lần), xuất Excel, đặt lại mật khẩu, cho thôi việc bị server chặn rồi thành công, nút của chính mình bị khoá, chỉ xem khi thiếu quyền; hộp phân quyền (trùng phân công, xem trước ở cửa hàng khác, gỡ quyền lẻ, lời giải thích cho từng lỗi `SELF_ACCESS_CHANGE`/`EMPLOYEE_OUTRANKS`/`PERMISSION_NOT_HELD`/`LAST_ADMIN`/`ADMIN_ROLE_LOCKED`, hỏi khi đóng còn thay đổi); ma trận vai trò (Quản trị khoá, quyền chưa có ở mọi cửa hàng khoá, lưu bị server từ chối rồi lưu được, chọn cả nhóm bỏ qua ô khoá, tìm không dấu), thêm vai trò chép quyền, chặn xoá khi còn phân công, xoá, nhật ký, chỉ xem; đăng xuất phiên từ xa; ca thu ngân (lọc chờ xác nhận, tô dòng, giải trình, xác nhận chênh lệch bắt buộc ý kiến, mở kết ca hộ, nút theo quyền); kết toán ngày (điều còn chặn, đổi ngày, thiếu tiền POS, lệch POS, chốt và hỏi in, chỉ xem số liệu); quầy và cài đặt quỹ; phiếu hệ thống cũ; quy tắc ma trận quyền, tính quyền thực tế, bản nháp phân quyền, hồ sơ, xử lí chênh lệch và kết toán; quản trị hệ thống (cửa hàng: nhãn trạng thái, lọc, thêm với lỗi trên máy và lỗi server dưới ô, giải thích việc còn dở khi ngừng hoạt động, xác nhận ảnh hưởng rồi ngừng, chỉ xem khi thiếu quyền; cài đặt: ngoài giới hạn không gửi, hỏi xác nhận "cũ → mới", thân yêu cầu, lịch sử; thông tin doanh nghiệp: xem trước theo phím gõ, MST sai không gửi, lưu thì bản in dùng ngay); thống kê (doanh thu: ô số và mức tăng giảm, biểu đồ có cột kỳ so sánh và bấm mở chứng từ, nhóm theo ngày/tuần/tháng, thẻ theo cửa hàng, quyền lợi nhuận, kỳ sai không gọi server, kết quả về muộn bị bỏ, lỗi có Thử lại, xuất Excel; cửa sổ chứng từ và chi tiết; hàng hoá: lọc trên máy, gộp nhóm, hàng chậm bán; khuyến mãi, voucher, khách hàng, nhân viên; mức tăng giảm, gộp nhóm sản phẩm và số liệu biểu đồ).
- **Client JavaFX, cập nhật** (`UpdateFlowTest`, `UpdateStatusTest`, `ClientReleasesViewTest`): dải "Có bản mới" và nút khởi động lại bị khoá khi có đơn dở rồi thoát mã 75; đăng nhập bị từ chối `CLIENT_UPDATE_REQUIRED` mở trang Cần cập nhật (có và không có trình cập nhật); header phiên bản gửi tới server; màn hình Phiên bản máy quầy (tải gói, phát hành, thu hồi, phiên bản tối thiểu với lỗi dưới ô, máy đang dùng).
- **Trình cập nhật** (`omega-book-launcher`, máy chủ phát hành giả, client giả là một tiến trình Java thật): lần chạy đầu cài rồi mở; bản mới chỉ tải file đổi, dọn bản cũ, không hạ phiên bản; gói `rollback-from` hạ được; mất mạng mở bản đã cài và báo lí do; chưa cài gì và mất mạng báo rõ; file bị sửa sau khi ký hoặc ký bằng khoá khác không bao giờ được cài hay chạy; bản đã cài bị sửa trên máy thì cài lại; tải đứt giữa chừng tải tiếp bằng `Range`; thoát mã 75 mở bản mới; bản mới lỗi ngay thì quay lại và bỏ qua; lần đầu hỏi địa chỉ và lưu; thiếu khoá thì không chạy gì. Unit test: con trỏ, dọn dẹp, bản lỗi, thư mục dữ liệu theo hệ điều hành, thứ tự địa chỉ server, ghim khoá, `keygen`/`release-bundle`/`release-verify` (không ghi đè khoá, từ chối jar sai phiên bản/nền tảng/JavaFX, khoá khác).
- **Common, gói phát hành:** so sánh phiên bản, bản kê chuẩn (đọc/ghi lại đúng từng byte, từ chối đường dẫn xấu và tên dành riêng), gói zip (chữ ký sai, file thừa, sai SHA-256, vượt dung lượng).
- **Server, phiên bản máy quầy** (`ClientReleaseIntegrationTest`): tải lên (file sửa sau khi ký, khoá khác, chữ ký hỏng, file ngoài bản kê, đường dẫn thoát ra ngoài, không phải zip, trùng phiên bản kể cả viết khác "3.0"), hai người cùng phát hành một bản nháp chỉ một lần thành công, phát hành (chỉ bản mới hơn, kiểm tra lại file trên đĩa), file công khai chỉ của bản đã phát hành và trong bản kê, phiên bản tối thiểu chặn đăng nhập (bản `dev`, Swing, thiếu header), thu hồi, xoá nháp, phiên đăng nhập ghi phiên bản, 403 khi thiếu quyền ở mọi endpoint quản trị.
- **Client core:** gọi REST với máy chủ HTTP giả, định dạng tiền/ngày, bảng quyền của menu, Excel, PDF, phần tính thống kê; API thanh toán qua cổng (`PaymentApiTest`), ma trận mã QR (`QrMatrixTest`: cỡ đúng phiên bản QR, ô định vị, cùng nội dung cùng mã).
- **Server, thanh toán PayOS / MoMo** (`PaymentIntegrationTest`, cổng là máy chủ HTTP giả `FakeGateways` kiểm tra chữ kí của mọi yêu cầu; `PayOsSignatureTest` đối chiếu chữ kí với vector sinh từ SDK Go chính thức của payOS và chuỗi kí IPN MoMo): webhook đúng tạo đúng một hoá đơn (lặp lại, tới sau lần hỏi: không thêm); chữ kí sai, dữ liệu bị sửa số tiền, JSON hỏng: 400 và ghi nhật kí; đơn lạ: 200; không có webhook thì hỏi cổng; sai số tiền; huỷ rồi tiền tới muộn (cả do tác vụ nền tìm ra); hết hạn, tạo lại mã, mã mới thay mã cũ; cổng lỗi, hết thời gian chờ, phản hồi sai chữ kí: 502 và `FAILED`; chưa mở ca; `/checkout` từ chối `PAYOS`; mã chờ chặn thanh toán tiền mặt, kết ca, sửa xoá đơn tạm; kết ca sau khi trả: tiền PayOS không vào tiền phải có; hết hàng khi tiền về: `ORDER_NOT_CREATED`; xác nhận tay cần quyền hoặc người xác nhận, cổng xác nhận sau thì tự xử lí; MoMo IPN đúng / sai chữ kí / sai `partnerCode` / thất bại; MoMo hết hạn qua hỏi trạng thái; hoàn qua MoMo thành công (không cần tài khoản ngân hàng, báo cáo `momoSales`, `refundsGateway`), bị từ chối rồi gửi lại, hết thời gian chờ rồi tác vụ nền hỏi lại (chỉ một lệnh hoàn); hoá đơn PayOS vẫn cần tài khoản ngân hàng; đổi hàng không trả thêm bằng cổng; hoàn tiền MoMo không thành hoá đơn ở Đối soát; quyền đối soát; khoá không bao giờ có trong API và nhật kí.
- **Client JavaFX, thanh toán qua cổng** (`GatewayCheckoutTest`, `PaymentTransactionsViewTest`): nút PayOS, MoMo ẩn khi server chưa cấu hình; tạo mã, mã QR và đếm ngược, khoá đổi hình thức khi đang chờ, đã nhận tiền thì in hoá đơn; huỷ (`Alt+X`), tạo lại (`Alt+R`), hết hạn, quay lại thì huỷ mã; cổng lỗi; đã nhận tiền mà chưa có hoá đơn; xác nhận tay cần quản lí / có quyền thì không; màn hình đối soát lọc, tô dòng lệch, đánh dấu đã xử lí, hoàn qua MoMo, quyền.

- **Server, bản web** (`OpenApiIntegrationTest`, `DeviceIntegrationTest`, `WebRegisterPaymentIntegrationTest`, `DocumentIntegrationTest`): mô tả OpenAPI (xem mục Ứng dụng web); đăng kí máy (chỉ lưu SHA-256, cookie HttpOnly/SameSite=Strict/Path=/api, cần `DEVICE_MANAGE` tại cửa hàng của quầy, quầy ngừng dùng), danh sách theo cửa hàng có quyền, thu hồi, đăng kí lại thay mã cũ, máy hiện tại và ca đang mở, đăng nhập ghi máy và header bảo mật; mở ca từ web lấy quầy theo máy (chưa đăng kí, bị thu hồi, sai quầy), kết ca của mình phải đúng máy, kết hộ không xét, JavaFX vẫn chọn quầy; thanh toán, mã QR (tạo, xem, huỷ, xác nhận tay), nộp tiền giữa ca, duyệt đổi trả từ web lấy quầy theo máy (kể cả token web bỏ header), JavaFX không đổi; PDF hoá đơn, đổi trả, kết ca (bản đếm mù cho thu ngân), kết toán, tem, phiếu voucher (chỉ mã in được, ghi nhật kí đợt) và Excel (bảng, báo cáo, voucher) với đúng `Content-Disposition`, 403/404 như khi xem dữ liệu; bản web không bị phiên bản tối thiểu chặn.
- **Web** (`npm test`, Vitest): đăng nhập, lưu token, khôi phục phiên, đăng xuất khi mạng lỗi; interceptor (Bearer và header chỉ gửi cho `/api` cùng nguồn, ProblemDetail thành thông báo, lỗi theo trường, 401 về đăng nhập, 426, lỗi của tải file dạng Blob); guard đăng nhập và theo quyền, `*obCan`; cách hiểu quyền (`HOME`/`STORE`/`CHAIN`) và bảng phạm vi khớp server; bảng phím tắt và dịch vụ phím tắt; máy quét (cùng ca test với `ScanBufferTest`); định dạng tiền, ngày vi-VN; quy tắc trang đăng nhập; Bán hàng (W1): tờ tiền và cách thối (`cash-notes`, cùng ca với `CashNotes` của máy quầy), kiểm mã voucher (`voucher-codes`, cùng bảng kí tự và kí tự kiểm tra với `VoucherCodes`), hàng đợi yêu cầu, mã QR, câu chữ (`sales-text`), đơn giữ trong thẻ, `SalesStore` (khách, quét, hết hàng giữ giỏ cũ, voucher bị từ chối, báo giá cũ chặn thanh toán, tiền mặt gửi đúng giỏ và in hoá đơn, chưa mở ca, tải lại trang), `CheckoutStore` (tiền thối, cổng tắt, số tiền đổi, mã QR: đếm ngược, hỏi trạng thái với đồng hồ giả, mất mạng, cổng lỗi, huỷ khi đóng mà khách đã trả, tạo lại, xác nhận tay), bảng thanh toán (Alt+số, Alt+Shift+số, Enter, QR), `CashRegisterStore` và hộp thoại ca; Hàng hoá (W2): danh sách phân trang (`PagedList`: chờ gõ, bỏ kết quả cũ, trang), tìm sản phẩm theo mã / tên và bộ lọc, ISBN và mã vạch (số kiểm tra), đọc số như `Inputs`, biểu mẫu sản phẩm / thương hiệu / nhà cung cấp / khách hàng (cùng lời nhắn với máy quầy, yêu cầu gửi đi), kiểm ảnh (định dạng, dung lượng, số ảnh), thư viện ảnh và thứ tự lưu (`saveProduct`: lưu, xoá, tải lên, sắp xếp, bước lỗi), xem trước nhập Excel (đếm, lọc, chữ), `ImportStore` (tải lên, lỗi file, ghi, đã ghi, huỷ, đóng), `ProductsStore` (tìm, mở, in tem, xuất Excel), bảng xuất Excel sản phẩm, chữ khách hàng (hạng, điểm lên hạng, ngày sinh), gom trang. `npm run e2e` (Playwright): đăng nhập → khung → menu theo quyền → đăng xuất, đăng kí và thu hồi máy quầy; bán hàng (mở ca → bán tiền mặt → PDF → kết ca), voucher, đơn tạm, PayOS/MoMo với cổng giả; hàng hoá (thương hiệu, nhà cung cấp, sản phẩm có ảnh, nhập Excel, in tem, khách hàng, quyền chỉ xem).

- **Server:** unit test (tính giá, sinh mã, mật khẩu, escape chuỗi tìm kiếm, gấp chữ bỏ dấu, nhận diện lỗi chạy lại được) và test tích hợp chạy trên PostgreSQL thật bằng Testcontainers (image `postgres:18`, CSDL UTF8 collation ICU `vi-VN` như khuyên dùng ở [README, mục Cơ sở dữ liệu](../README.md#2-cơ-sở-dữ-liệu); Flyway tạo schema từ `V1` cho mỗi lần chạy, Hibernate kiểm tra entity khớp schema). Có các kịch bản đồng thời:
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
- **Server, quản trị hệ thống** (`SystemAdminIntegrationTest`):
  - thêm cửa hàng tạo "Quầy 1", cài đặt quỹ mặc định, dòng tồn kho; thu ngân của cửa hàng mới mở ca, bán được, hoá đơn có tên, địa chỉ, số điện thoại cửa hàng; nhật ký;
  - mã tự cấp `ST` kế tiếp (bỏ qua mã không theo mẫu), mã gõ tay viết hoa và kiểm tra trùng, sai mẫu; tên trùng không phân biệt hoa thường; thiếu tên, địa chỉ, số điện thoại sai;
  - bốn yêu cầu thêm cùng lúc ra bốn mã khác nhau, mỗi cửa hàng một quầy;
  - sửa ghi nhật ký đúng trường đổi; cửa hàng không có: 404;
  - ngừng hoạt động bị chặn bởi ca đang mở, phiếu chuyển đang đi đường, ngày chưa kết toán, đơn đặt hàng đang nhận, kiểm kê đang mở (xem trước và lỗi `STORE_DEACTIVATION_BLOCKED`);
  - cửa hàng đã ngừng: vẫn trong danh sách và thống kê; chuyển kho tới, khuyến mãi mới, đợt voucher mới, nhân viên mới, chuyển nhân viên sang, nhận hàng chuyển tới, mở ca, thanh toán, lưu tạm, đơn đặt hàng, đổi trả bị từ chối (`STORE_INACTIVE`); nhân viên chỉ có phân công ở đó không đăng nhập được, có phân công nơi khác thì được; cho hoạt động lại;
  - không tự ngừng được cửa hàng gốc khi không có phân công nơi khác (`SELF_ACCESS_CHANGE`);
  - thiếu quyền: 403 ở mọi endpoint quản trị; vai trò mẫu không có hai quyền mới; nhân viên bán hàng được cộng quyền lẻ thì làm được;
  - cài đặt: giá trị mặc định từ `application.yml`, ngoài giới hạn thì không lưu gì, lịch sử; nới hạn đổi trả thì hoá đơn quá hạn cũ đổi trả được ngay (không khởi động lại); giảm số đơn tạm, số lần nhập sai voucher có hiệu lực ngay;
  - thông tin doanh nghiệp: dòng mặc định, kiểm tra MST và website, ô trống thành `null`, lịch sử từng trường; ai đăng nhập cũng đọc được.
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
  - API quản trị hệ thống (đường dẫn, nội dung gửi đi, mã lỗi ngừng hoạt động), thông tin doanh nghiệp lấy một lần mỗi phiên và quên khi đăng xuất; thông tin doanh nghiệp in trên hoá đơn (cùng tên, địa chỉ, điện thoại cửa hàng bán), phiếu đổi trả, phiếu kết ca, kết toán ngày, phiếu voucher (đọc lại chữ trong PDF); mặc định giống bản in cũ;
  - API nhập sản phẩm từ Excel (multipart gửi đúng nội dung, file trên 50 MB bị từ chối trước khi gửi, mã lỗi, tải file mẫu, file lỗi, ảnh thu nhỏ, tra mã), trạng thái và lọc dòng xem trước; bộ bắt mã vạch ở màn hình Bán hàng nhận ISBN, mã vạch khi con trỏ không ở ô nhập.

## Dữ liệu mẫu cho máy dev (`db-load-sample`)

`omega-book-client/resources/script/data.sql` là dữ liệu mẫu của hệ thống cũ (2 cửa hàng, 10 nhân viên, 4 tài khoản, 101 khách hàng, 68 sản phẩm có ảnh, 8 hoá đơn, 4 đơn đổi trả), cú pháp **PostgreSQL**, viết cho schema `V1`. File được sinh từ bản T-SQL cũ và giữ đúng dữ liệu SQL Server lưu khi chạy bản đó (thời điểm `datetime` làm tròn như SQL Server, màu đã mất dấu như trong [nâng cấp](nang-cap-tu-he-thong-cu.md) SQL Server), nên nạp file này hay chép bằng `db-transfer` từ SQL Server đã nạp bản T-SQL cho **cùng một CSDL**. Bản T-SQL cũ vẫn còn trong lịch sử git: `git show dc92a69:omega-book-client/resources/script/data.sql > data-sqlserver.sql`.

`db-load-sample <file.sql>` kiểm tra đích trống, Flyway tạo schema `V1`, chạy cả file trong **một giao dịch** (câu nào lỗi thì báo số dòng của câu đó trong file và không ghi gì), đặt lại bộ đếm identity, rồi migrate lên bản mới nhất. Nhờ vậy dữ liệu mẫu đi qua mọi migration như dữ liệu thật (tồn đầu kỳ V4, phân công vai trò theo chức danh V5, quầy V7, ảnh sản phẩm ra file trong `OMEGA_STORAGE_DIR` ở V10...). Lệnh tách câu theo `;` (hiểu chuỗi, chú thích, `$$`); file không được có `BEGIN`/`COMMIT` và lệnh riêng của `psql`.

Máy dev từ đầu (bash; PowerShell đặt biến bằng `$env:TEN = '...'` như trong [nâng cấp](nang-cap-tu-he-thong-cu.md)):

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

Lệnh dùng chung cơ chế với `db-transfer` (chỉ ghi vào CSDL trống, không nhận mật khẩu trên dòng lệnh, mã thoát `0`/`1`/`2`): xem [nang-cap-tu-he-thong-cu.md](nang-cap-tu-he-thong-cu.md#chuyển-dữ-liệu-db-transfer-db-load-sample).

## API

Danh sách endpoint, quyền cần có và mã lỗi: [api.md](api.md).

