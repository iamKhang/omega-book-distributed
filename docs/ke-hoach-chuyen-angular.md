# Kế hoạch chuyển giao diện sang Angular (web)

Bản nghiên cứu công nghệ cho giai đoạn mới: đưa toàn bộ giao diện hiện có (client JavaFX, 43 màn hình) sang một ứng dụng web Angular dùng chung server Spring Boot hiện tại. Tài liệu này chỉ chốt **cấu trúc, thư viện và các việc phải làm ở server**; thứ tự làm từng màn hình nằm ở mục 9.

Phiên bản trong tài liệu được tra trên npm registry và Maven Central ngày 22/12/2026.

## 1. Kết luận nhanh

| Hạng mục | Chọn | Phiên bản | Lí do ngắn |
|---|---|---|---|
| Framework | Angular (standalone, zoneless, signals) | 21.2.x (LTS, hỗ trợ tới 05/2027) | Bản cuối PrimeNG MIT hỗ trợ (mục 10); `resource`/`httpResource` và Signal Forms còn là API thử nghiệm ở v21 |
| Node | Node 24 LTS | `^22.22.3 \|\| ^24.15.0 \|\| >=26` | Yêu cầu của `jsdom` 31 (test); `@angular/core` 21.2 nhận `^20.19 \|\| ^22.12 \|\| >=24` |
| Công cụ build | Angular CLI + `@angular/build` (esbuild/Vite) | 21.2.x | Mặc định của CLI, không cần Nx cho một ứng dụng |
| Thư viện giao diện | PrimeNG + `@primeuix/themes` | 21.1.10 (ghim đúng bản) / 2.0.x | Bảng dữ liệu, cây, lịch, chọn nhiều, tải file… đủ cho phần mềm quản lý; chủ đề bằng design token |
| CSS bố cục | Tailwind CSS 4 + `tailwindcss-primeui` | 4.3.x / 0.6.x | Bố cục nhanh, dùng chung token màu với PrimeNG |
| Trạng thái | Signals + `@ngrx/signals` (SignalStore) | 21.1.x | Store nhỏ, theo tính năng; giỏ hàng, ca, thanh toán |
| Gọi API | `HttpClient` + `httpResource`, client sinh từ OpenAPI | orval 8.x hoặc `@hey-api/openapi-ts` | Kiểu TypeScript khớp DTO Java, không gõ tay |
| Biểu mẫu | Signal Forms (`@angular/forms/signals`) | 21.2.x | Thử nghiệm ở v21, chỉ dùng cho biểu mẫu nhỏ (đăng nhập, đăng kí máy); còn lại Reactive Forms |
| Biểu đồ | ECharts 6 + `ngx-echarts` | 6.1 / 22.0 | Đủ loại biểu đồ cho mục Thống kê, nhanh với dữ liệu lớn |
| Bảng lớn (tuỳ chọn) | AG Grid Community | 37.x | Chỉ khi bảng PrimeNG không đủ (kiểm kê hàng nghìn dòng, sửa trực tiếp) |
| Mã QR | `qrcode` | 1.5.x | Vẽ mã PayOS/MoMo tại trình duyệt |
| Quét mã bằng camera (tuỳ chọn) | `@zxing/browser` | 0.2.x | Máy không có súng quét |
| In im lặng (tuỳ chọn) | QZ Tray | 2.3.x | In thẳng máy in nhiệt/ngăn kéo tiền, không hiện hộp thoại in |
| Kiểm thử đơn vị | Vitest (mặc định của Angular CLI) | 4.0.x | `@angular/build` 21 nhận `vitest ^4.0.8`; 4.1.x làm `npm install` (npm 10) lỗi `edgesOut` |
| Kiểm thử đầu cuối | Playwright | 1.66.x | Chạy với server thật + PostgreSQL Testcontainers |
| Lint / định dạng | `angular-eslint` + Prettier | 21.4.x | |
| Đa ngôn ngữ | Không dùng thư viện ở giai đoạn này | | Chỉ tiếng Việt; nếu cần thêm ngôn ngữ thì dùng Transloco |

Không chọn:

- **Angular Material**: đẹp và chuẩn trợ năng, nhưng ít thành phần cho phần mềm nghiệp vụ (bảng lọc nhiều cột, cây, chọn ngày khoảng, tải file), phải tự viết nhiều. Vẫn dùng **CDK** (PrimeNG đã phụ thuộc `@angular/cdk`) cho kéo thả, overlay, a11y.
- **Spartan UI / shadcn kiểu Angular**: linh hoạt nhưng phải tự lắp gần hết các thành phần dữ liệu, tốn công cho 43 màn hình.
- **TanStack Query cho Angular**: gói vẫn mang tên `angular-query-experimental`; `httpResource` + SignalStore của chính Angular đã đủ.
- **NgModules, zone.js, `*ngIf`/`*ngFor`**: dùng standalone, zoneless và cú pháp `@if`/`@for` mới.

## 2. Đặt ứng dụng web ở đâu trong dự án

Thêm thư mục `omega-book-web/` ngay trong repo hiện tại (cùng cấp các module Maven) để server, DTO và giao diện đổi cùng một commit.

- Build độc lập bằng `npm` (Angular CLI), không bắt Maven phải có Node khi build server.
- Có thể thêm `frontend-maven-plugin` sau này nếu muốn `mvn verify` chạy luôn test web.
- Client Swing và JavaFX giữ nguyên trong lúc chuyển; tắt dần khi web thay được từng phần.

## 3. Cấu trúc thư mục

```
omega-book-web/
├─ angular.json, package.json, tsconfig*.json, eslint.config.js, .prettierrc
├─ openapi/                     # cấu hình sinh client (orval.config.ts)
├─ e2e/                         # Playwright
└─ src/
   ├─ main.ts, app.config.ts, app.routes.ts
   ├─ styles/                   # tailwind.css, theme preset PrimeNG (#304B8E), in ấn
   ├─ app/
   │  ├─ core/                  # dùng một lần cho cả ứng dụng
   │  │  ├─ api/                # client sinh từ OpenAPI (không sửa tay)
   │  │  ├─ auth/               # đăng nhập, token, interceptor, guard
   │  │  ├─ access/             # quyền hiện tại, directive *obCan, guard theo quyền
   │  │  ├─ device/             # quầy của máy này (mục 6.3)
   │  │  ├─ errors/             # đọc ProblemDetail, toast, trang lỗi
   │  │  ├─ hotkeys/            # phím tắt toàn cục (mục 6.5)
   │  │  ├─ scanner/            # bắt súng quét mã vạch
   │  │  └─ layout/             # khung: menu theo quyền, thanh ca, thông báo
   │  ├─ shared/                # thành phần dùng lại, không biết nghiệp vụ
   │  │  ├─ ui/                 # money-input, date-range, page-header, empty-state…
   │  │  ├─ pipes/              # tiền vi-VN, ngày giờ, mã chứng từ
   │  │  └─ utils/
   │  └─ features/              # mỗi thư mục là một nhóm màn hình, nạp lười theo route
   │     ├─ login/  home/  sales/  orders/  catalog/  promotions/
   │     ├─ purchasing/  inventory/  cash/  staff/  reports/  admin/  settings/
   │     └─ <feature>/
   │        ├─ <feature>.routes.ts
   │        ├─ data/            # SignalStore, gọi API của tính năng
   │        ├─ pages/           # thành phần gắn với route
   │        └─ components/      # thành phần riêng của tính năng
   └─ environments/
```

Quy tắc:

- `features/*` không import lẫn nhau; dùng chung thì đưa xuống `shared/` hoặc `core/`. Kiểm bằng luật ESLint `no-restricted-imports`.
- Mỗi tính năng là một route nạp lười (`loadChildren`), có `canMatch` theo quyền.
- Thành phần dùng `OnPush` (các bài viết về v22 nói đây đã là mặc định; vẫn khai báo rõ trong schematic của dự án), input/output bằng `input()`/`output()`/`model()`.

## 4. Các việc phải làm ở server trước

Kiểm tra code hiện tại cho thấy server chưa sẵn sàng cho trình duyệt ở bốn điểm:

1. **Chưa có OpenAPI.** Thêm `springdoc-openapi-starter-webmvc-ui` 3.x (dòng dành cho Spring Boot 4, bản mới nhất 3.3.0), xuất `/v3/api-docs`, rồi sinh client TypeScript. Các DTO record trong `omega-book-common` và enum (`Permission`, `PaymentMethod`…) sẽ thành kiểu TS tự động. Swagger UI chỉ bật ở môi trường phát triển.
2. **PDF và Excel đang tạo ở máy quầy.** `BillPdfWriter`, `ReturnPdfWriter`, `CashPdfWriter`, `BarcodeSheetWriter`, `VoucherSheetWriter`, `ExcelTable` nằm trong `omega-book-client-core`. Chuyển chúng sang server (hoặc một module dùng chung) và thêm endpoint trả `application/pdf` / `.xlsx`. Web chỉ tải về và mở hộp thoại in. Như vậy hoá đơn in từ web, JavaFX và Swing giống hệt nhau.
3. **Chưa cấu hình CORS.** Khuyến nghị **cùng nguồn**: phục vụ web và `/api` qua cùng một địa chỉ (nginx hoặc Spring Boot phục vụ thư mục tĩnh), nên không cần CORS. Khi phát triển dùng `proxy.conf.json` của Angular CLI.
4. **Quầy gắn với máy.** Mở ca cần `registerId`; máy JavaFX chọn quầy khi mở ca. Trình duyệt cần cách nhận diện quầy ổn định (mục 6.3).

Thêm `X-Omega-Client-App: web` và phiên bản bản build vào mọi yêu cầu để màn hình Phiên đăng nhập và phần chặn phiên bản tối thiểu hoạt động như với JavaFX (web không cần launcher, nạp lại trang là có bản mới).

## 5. Đăng nhập và bảo mật

- Server hiện cấp JWT (hạn 12 giờ) gửi bằng `Authorization: Bearer`. Giữ nguyên cho giai đoạn đầu; token giữ trong bộ nhớ và `sessionStorage` (mất khi đóng tab), **không** dùng `localStorage`.
- Hướng tốt hơn về sau: server đặt token vào cookie `HttpOnly; Secure; SameSite=Strict` để JavaScript không đọc được token, kèm chống CSRF. Làm khi web đã thay được máy quầy.
- *Đã làm ở W9a (mục 20): bản web đăng nhập bằng cookie HttpOnly + chống CSRF; JavaFX, Swing vẫn Bearer.*
- Bắt buộc HTTPS khi triển khai thật; đặt Content-Security-Policy chặt (không `unsafe-inline` cho script), vì một lỗi XSS ở web POS là lộ quyền thao tác tiền.
- Quyền: nạp danh sách quyền sau đăng nhập; menu, nút và route ẩn theo **quyền**, không theo tên vai trò (giống `docs/phan-quyen.md`). Server vẫn là nơi kiểm quyền cuối cùng.
- Thao tác cần quản lý duyệt (xác nhận thanh toán tay, sửa giá…) dùng lại API duyệt bằng mã và mật khẩu như JavaFX.

## 6. Những điểm khác biệt khi đưa máy quầy lên trình duyệt

### 6.1 In hoá đơn
- Cách mặc định: server trả PDF, web mở trong `iframe` ẩn rồi gọi `print()`. Trình duyệt luôn hiện hộp thoại in; Chrome bật chế độ kiosk `--kiosk-printing` thì in thẳng máy mặc định.
- In nhiệt khổ 80 mm hoặc mở ngăn kéo tiền mà không hỏi: cần chương trình cầu nối cài ở máy quầy (QZ Tray, bản thương mại để bỏ cảnh báo). Làm sau, không chặn giai đoạn đầu.

### 6.2 Súng quét mã vạch
Súng quét kiểu bàn phím hoạt động sẵn trên trình duyệt. Viết một dịch vụ bắt chuỗi ký tự gõ rất nhanh kết thúc bằng Enter, để quét được cả khi ô tìm kiếm không có con trỏ, như JavaFX đang làm.

### 6.3 Nhận diện quầy
Lần đầu mở web trên một máy, quản lý chọn cửa hàng và quầy; server cấp một mã thiết bị lưu ở trình duyệt đó. Mở ca, kết ca, phiên đăng nhập đều gắn với mã này. Cần thêm API nhỏ ở server (đăng kí, thu hồi thiết bị) và hiển thị trên màn hình quản trị.

### 6.4 Mất mạng
Web cần server để chạy, giống JavaFX hiện tại (JavaFX cũng không bán được khi mất server). Không làm chế độ ngoại tuyến ở giai đoạn này. Có thể bật Service Worker chỉ để nạp nhanh giao diện.

### 6.5 Phím tắt
Trình duyệt giữ một số phím, cần đổi khi chuyển:

| Phím JavaFX | Vấn đề trên trình duyệt | Đề xuất |
|---|---|---|
| F5 | Nạp lại trang (chặn được nhưng nguy hiểm khi chặn trượt sẽ mất giỏ hàng) | Đổi sang phím khác; giỏ hàng luôn được lưu nháp |
| F3, Ctrl+F | Tìm trong trang | Chặn được bằng `preventDefault` trong ứng dụng |
| F6, F7, F10 | F6 nhảy lên thanh địa chỉ, F7 bật duyệt bằng con trỏ, F10 mở menu trình duyệt | Đổi phím |
| Alt+số (macOS) | Option+số gõ ra kí tự đặc biệt | Đọc `event.code` (Digit1…) thay vì `event.key` |
| Ctrl+W, Ctrl+N, Ctrl+T | Không chặn được | Không dùng |

Gom phím tắt vào một bảng cấu hình trong `core/hotkeys`, bảng phím tắt (F1) đọc từ đó như JavaFX.

### 6.6 Màu chủ đề
Màu nhấn #304B8E và các token `-ob-*` của JavaFX chuyển thành một preset của PrimeNG (`definePreset` trên Aura) và biến CSS. Chế độ sáng/tối dùng class `.dark`. Người dùng đổi màu bằng một file cấu hình của bản triển khai thay cho `~/.omegabook/theme.properties`.

## 7. Kiểm thử

- **Đơn vị/thành phần**: Vitest với `TestBed`; store và hàm tính tiền (tiền thối theo mệnh giá, khuyến mãi hiển thị) test thuần.
- **Đầu cuối**: Playwright chạy với server thật và PostgreSQL trong Testcontainers, dữ liệu mẫu như test server hiện nay. Mỗi giai đoạn có kịch bản luồng chính: đăng nhập → mở ca → bán → thanh toán → in → kết ca.
- **Hợp đồng API**: client sinh từ OpenAPI; CI sinh lại và báo lỗi nếu khác bản đã commit, để server đổi DTO là web báo ngay.

## 8. Triển khai

- `ng build` ra thư mục tĩnh. Hai cách:
  - nginx phục vụ web và chuyển `/api` sang Spring Boot (khuyến nghị: nén, cache, HTTPS ở một chỗ);
  - Spring Boot phục vụ luôn thư mục tĩnh (đơn giản nhất cho cửa hàng nhỏ).
- Tên file có mã băm nên trình duyệt luôn lấy bản mới; `index.html` không cache.
- README thêm mục cài đặt web; giữ phần bộ cài JavaFX cho máy nào vẫn cần.

## 9. Lộ trình đề xuất

Giống cách đã làm với JavaFX (FX0–FX7):

| Giai đoạn | Nội dung |
|---|---|
| W0 | Server: OpenAPI, PDF/Excel ở server, thiết bị quầy, header client web. Web: khung dự án, chủ đề, đăng nhập, khung menu theo quyền, xử lý lỗi, phím tắt, CI |
| W1 | Bán hàng: tìm/quét hàng, giỏ, khuyến mãi, voucher, đơn tạm, thanh toán tiền mặt theo tờ, ATM, PayOS, MoMo, in hoá đơn; thanh ca |
| W2 | Hàng hoá: sản phẩm, ảnh, nhập Excel, in tem mã vạch |
| W3 | Đơn hàng, đổi trả, hoàn tiền |
| W4 | Mua hàng và kho: đặt hàng, nhập kho, trả nhà cung cấp, chuyển kho, kiểm kê, xuất huỷ, công nợ |
| W5 | Khuyến mãi và voucher |
| W6 | Nhân viên, vai trò và quyền, phiên đăng nhập, quỹ tiền mặt, kết ca, kết toán, đối soát thanh toán |
| W7 | Thống kê |
| W8 | Quản trị hệ thống: cửa hàng, cài đặt, thông tin doanh nghiệp, thiết bị quầy, phiên bản máy quầy |
| W9 | Dọn dẹp: quyết định giữ hay bỏ JavaFX/Swing, cookie HttpOnly, in im lặng nếu cần |

## 10. Quyết định

| Câu hỏi | Chốt |
|---|---|
| Phạm vi | **Toàn bộ giao diện sang web**, gồm cả máy quầy (bán hàng, ca, in hoá đơn) |
| Thư viện giao diện | PrimeNG (theo đề xuất) |
| Triển khai | Cùng nguồn: nginx phục vụ web và chuyển `/api` sang Spring Boot; khi phát triển dùng proxy của Angular CLI |
| In im lặng / máy in nhiệt | Chưa làm ở giai đoạn đầu; in PDF qua hộp thoại của trình duyệt, xem lại ở W9 |
| Client JavaFX / Swing (chốt ở W9, 23/12/2026) | **Giữ lại** client JavaFX (và Swing) như hiện có; **chức năng mới từ nay chỉ phát triển trên Angular**, không bổ sung vào JavaFX/Swing. Server vẫn giữ tương thích với client desktop (Bearer token, tự cập nhật bản máy quầy) |
| Đăng nhập web (W9) | Cookie HttpOnly + chống CSRF (mục 20) |
| Thư viện PDF (W9) | Đổi iText sang OpenPDF (mục 21) |
| Phiên bản Angular / PrimeNG (27/12/2026) | PrimeNG 22 chuyển sang giấy phép thương mại PrimeUI (cần license key) → dùng Angular 21 + PrimeNG 21.1.10 (MIT); không nâng lên PrimeNG ≥ 22. `primeng` ghim đúng `21.1.10`; test `src/primeng-license.spec.ts` báo lỗi nếu cài PrimeNG ≥ 22 hoặc có gói `@primeui/license-manager` |

Client JavaFX và Swing giữ nguyên trong lúc chuyển; ở W9 đã chốt giữ lại, chỉ sửa lỗi, không thêm chức năng.

## 11. W0 đã làm (22/12/2026)

### Server

- **OpenAPI** (springdoc 3.3.0): `/v3/api-docs` **tắt mặc định** (`OMEGA_API_DOCS=true` để bật; khi bật thì công khai, chỉ là mô tả), Swagger UI tắt riêng (`OMEGA_SWAGGER_UI`). nginx mẫu chặn cả hai từ ngoài. Mô tả được chỉnh để sinh client tốt: `operationId` duy nhất theo tên hàm, enum là schema riêng (`enumsAsRef`), trường record bắt buộc theo `@NotNull`/kiểu nguyên thuỷ, lỗi 4XX là `ApiProblem` (ProblemDetail + `code` + `errors`), file trả về là `binary` với đúng loại nội dung (PDF, xlsx, octet-stream), tải ảnh/multipart mô tả đúng; đăng nhập `security: []`; schema `Permission` có `x-omega-permissions` (phạm vi, nhóm, tên). `OpenApiIntegrationTest` kiểm tra các điều này và ghi bản chụp `omega-book-web/openapi/openapi.json`.
- **PDF/Excel ở server**: module mới `omega-book-documents` (chuyển bằng `git mv` từ client-core: mẫu PDF, font, Excel), client-core giữ lớp bọc nên JavaFX/Swing không đổi cách dùng. Endpoint PDF hoá đơn, đổi trả, kết ca, kết toán ngày, tem mã vạch, phiếu voucher; Excel voucher, bảng và báo cáo do web gửi lên (`/api/exports/table`, `/report`). PDF `inline`, Excel `attachment`, tên UTF-8, `no-store`; quyền gọi lại đúng service xem dữ liệu (kết ca: thu ngân nhận bản đếm mù).
- **Máy quầy web** (V16, quyền `DEVICE_MANAGE` cho Cửa hàng trưởng): mã máy 256 bit trong cookie HttpOnly/SameSite=Strict/`Path=/api`, chỉ lưu SHA-256; đăng kí, danh sách, thu hồi, máy hiện tại kèm ca đang mở, `lastSeenAt`. Mở/kết ca từ web lấy quầy theo máy; JavaFX, Swing giữ cách chọn quầy. Phiên đăng nhập ghi `clientApp=web`, phiên bản và máy.
- **Đăng nhập web**: vẫn JWT Bearer. Bản web không bị phiên bản tối thiểu chặn. Header bảo mật của `/api/**`: CSP `default-src 'none'; frame-ancestors 'none'; sandbox`, `Referrer-Policy: no-referrer`, cùng các header sẵn có của Spring Security.

### Web (`omega-book-web/`)

- Angular 22.3 standalone, zoneless, OnPush, strict (kể cả template); PrimeNG 22 preset Aura màu #304B8E, tối bằng `.dark`, token `--ob-*` như JavaFX; Tailwind 4 + `tailwindcss-primeui` (lớp CSS: theme → base → primeng → components → utilities); `@ngrx/signals` có sẵn cho W1; Signal Forms ở đăng nhập và đăng kí máy.
- Client API sinh bằng **orval** (dịch vụ `HttpClient`, nên interceptor áp cho mọi lời gọi) trong `src/app/core/api/`, có trong git; `npm run api:generate`, `api:fetch`, `api:check` (sinh lại và báo nếu khác bản đã commit, dùng cho CI sau này).
- Khung: đăng nhập tiếng Việt như JavaFX (lỗi từng ô, "đang đăng nhập ở máy khác" → "Đăng nhập tại đây", đổi mật khẩu, nhớ mã nhân viên); token ở bộ nhớ + `sessionStorage`; interceptor gắn Bearer và header client **chỉ** cho `/api` cùng nguồn, đổi ProblemDetail thành thông báo, 401 → về đăng nhập (nhớ trang), 426 → dải "Cần tải lại trang"; `AccessService`, `*obCan`, guard theo quyền; menu theo `Feature`/`Area` của JavaFX (cùng thứ tự, cùng quyền), mỗi màn hình chưa chuyển là trang "đang chuyển" ghi giai đoạn; trang chủ; trang **Máy quầy web** và ô trạng thái máy trên thanh trên cùng; phím tắt (bảng cấu hình, `event.code`, F1), tìm màn hình Ctrl+K; máy quét; pipe tiền, ngày vi-VN; in PDF bằng iframe ẩn + `print()`; trạng thái đang tải / trống / lỗi.
- ESLint chặn tính năng import tính năng khác; Prettier; Vitest 51 test; Playwright 4 kịch bản với server thật (Testcontainers + `test-data.sql`) và nginx thật với CSP triển khai, không chụp màn hình.
- `nginx/omega-book.conf` + `nginx/snippets/`: SPA, `/api`, cache dài cho file có mã băm, `index.html` `no-cache`, gzip, header bảo mật, CSP `script-src 'self' 'nonce-…'` (nonce chỉ cho importmap SRI), `style-src 'self' 'nonce-…'` (PrimeNG nhận nonce qua `ngCspNonce`), `style-src-attr 'unsafe-inline'` (PrimeNG đặt vị trí overlay bằng thuộc tính `style`).

### Khác với kế hoạch

| Kế hoạch | Thực tế | Lí do |
|---|---|---|
| Playwright 1.66 | 1.63 | Khớp bản Chromium có sẵn trên máy build/CI hiện tại; nâng khi đổi trình duyệt |
| TypeScript (không ghi) | 5.9.x | `@angular/build` 21.2 chỉ nhận `>=5.9 <6.0` |
| orval hoặc `@hey-api/openapi-ts` | orval 8.55 | Sinh dịch vụ Angular `HttpClient` (đi qua interceptor), tách theo tag |
| Swagger UI ở môi trường phát triển | Cả `/v3/api-docs` cũng tắt mặc định | Không lộ bản đồ API trên máy chủ thật |
| Mã thiết bị "lưu ở trình duyệt" | Cookie HttpOnly, server chỉ giữ mã băm | JavaScript (và XSS) không đọc được mã máy |
| F5, F6, F7, F10 "đổi phím" | F10 → Alt+C (tiền mặt), F6 → Alt+L (lưu tạm), F5 → Alt+K (khách hàng), F7 → Alt+V (voucher) | Bảng `core/hotkeys/hotkeys.ts`; test chặn phím trình duyệt giữ |
| W0 có CI | Chưa có file CI | Repo chưa dùng hệ thống CI nào; lệnh đã sẵn (`mvn -B verify`, `npm run lint`, `npm test`, `npm run build`, `npm run api:check`, `npm run e2e`) |
| File màu của bản triển khai thay `theme.properties` | Chưa làm | Màu là biến CSS `--ob-*`; trang Giao diện để W8 (đã làm ở W8, mục 19: màu lưu theo trình duyệt) |
| Trang chủ có số liệu | Chỉ lời chào, lối tắt, máy quầy | Số liệu cần API thống kê, làm ở W7 |

Lưu ý: PDF giờ tạo ở server bằng iText 5 (AGPL, như máy quầy trước đây); phân phối server cho bên khác cần xem lại giấy phép (hoặc đổi sang OpenPDF ở một giai đoạn sau).

### Còn cho W1

- Thanh toán (`/api/sales/checkout`), mã PayOS/MoMo (`/api/payment-attempts`), nộp tiền giữa ca, duyệt đổi trả từ web chưa lấy quầy theo máy: cần làm như mở ca (bản web gửi `registerId` của máy hoặc server tự lấy) trước khi màn hình Bán hàng web chạy thật.
- Store giỏ hàng (`@ngrx/signals`), đơn tạm, gợi ý mệnh giá, thanh ca, in hoá đơn bằng `PdfPrinter`, hộp thoại mở/kết ca dùng máy quầy.

## 12. W1 đã làm (22/12/2026): Bán hàng trên web

### Server

- **Quầy lấy theo máy** cho mọi việc thu tiền từ bản web: `POST /api/sales/checkout`, `POST /api/payment-attempts` (tạo mã), `GET /api/payment-attempts/{id}`, `…/cancel`, `…/manual-confirm`, `POST /api/cash-sessions/{id}/drops` (nộp tiền giữa ca), `POST /api/returns/{id}/approve`. Web không cần gửi `registerId`; gửi thì phải đúng quầy của máy. Máy chưa đăng kí / bị thu hồi: 422 `DEVICE_NOT_REGISTERED` / `DEVICE_REVOKED`; quầy khác hoặc cửa hàng khác: 409 `DEVICE_REGISTER_MISMATCH`; quầy của máy chưa mở ca: 409 `CASH_SESSION_REQUIRED`. Thu ngân web chỉ xem, huỷ, xác nhận tay mã QR của quầy mình (người có `PAYMENT_RECONCILE` vẫn xem mọi mã). JavaFX, Swing không đổi.
- Yêu cầu được coi là của bản web khi có header `X-Omega-Client-App: web` **hoặc** token thuộc phiên đăng nhập bản web (`Shift.clientApp = web`): gọi API bằng token web mà bỏ header thì vẫn phải đúng máy.
- `WebRegisterPaymentIntegrationTest` (6 test: thanh toán, thanh toán bằng token web không header, FX không đổi, mã QR gắn quầy và PayOS giả trả tiền ra hoá đơn đúng ca, nộp tiền chỉ ở máy của quầy, duyệt đổi trả ở máy của quầy). Không cần migration mới (V17).
- `E2eServer` chạy với cổng PayOS / MoMo giả (`FakeGateways`) và cổng điều khiển `127.0.0.1:8091` (`OMEGA_E2E_CONTROL_PORT`): `POST /pay/payos`, `POST /pay/momo` trả đủ tiền mã mới nhất, cho e2e.

### Web

- `features/sales/`: trang Bán hàng (`/sales/pos`) chép `SalesController`/`SalesText`/`CheckoutPanel`/`GatewayPane`/`DraftTabs` của máy quầy: lưới sản phẩm có ảnh (lọc Sách/VPP, xem thêm), ô tìm + máy quét ở bất kì đâu, giỏ (sửa số lượng, +/−, xoá, nhắc tồn kho, khuyến mãi dòng), khách (10 số tự tìm, Khách lẻ, thêm khách khi có `CUSTOMER_EDIT`), khuyến mãi hoá đơn (máy chủ báo giá, chọn tay Alt+K), voucher (kiểm `VoucherCodes.checkInput` ở máy, `VOUCHER_NOT_APPLICABLE` / `VOUCHER_ENTRY_LOCKED` bỏ mã và báo giá lại), đơn tạm dạng tab (5 tab, còn lại vào menu, F3, xoá, xoá đơn của tôi), báo giá cũ thì không cho thanh toán (`quoteVersion`, mã voucher phải khớp báo giá).
- Thanh toán (ngăn kéo phải): tiền mặt theo **số tờ** từng mệnh giá (`shared/utils/cash-notes.ts`, Alt+số thêm, Alt+Shift+số bớt, gợi ý cách thối), ATM, PayOS, MoMo (ẩn cổng tắt). Mã QR **vẽ tại máy** (`qrcode`, SVG, màu `--ob-qr-*`), đếm ngược theo `secondsLeft` của máy chủ, hỏi trạng thái mỗi 2 giây, huỷ / tạo lại / xác nhận tay (có `PAYMENT_MANUAL_CONFIRM` hoặc mã + mật khẩu quản lí). Xong là in hoá đơn PDF (`/api/bills/{id}/pdf`) tự động; "In lại hoá đơn".
- Thanh ca ở khung (`core/cash/`, `CashRegisterStore` dùng chung): chip "Ca …" / "Chưa mở ca" / "Chưa có quầy", mở ca đếm theo mệnh giá, nộp tiền giữa ca (quản lí nhận), kết ca đếm mù (tiền để lại mặc định theo cài đặt quầy, người đồng kiểm, xác nhận hai bước, kết quả chênh lệch, giải trình, in phiếu kết ca). Máy chưa đăng kí / bị thu hồi thì báo rõ, không mở hộp thoại. Thanh ca nạp lười (không nằm trong gói đầu).
- Trạng thái bằng `@ngrx/signals`: `SalesStore`, `CheckoutStore` (mỗi trang một bộ), `CashRegisterStore` (gốc). Yêu cầu tới máy chủ của một đơn chạy tuần tự (`RequestQueue`) như hàng đợi của máy quầy: quét liên tục vẫn đúng thứ tự.
- Phím tắt mới trong `core/hotkeys/hotkeys.ts` và bảng F1: Ctrl+↑/↓, +/− (cả bàn phím số), Delete, Alt+Shift+số, Enter xác nhận.
- Test: Vitest 102 (thêm store bán hàng, thanh toán, ca, chữ hiển thị, đơn lưu, bảng thanh toán, tờ tiền, voucher, hàng đợi, QR); Playwright 8 (thêm 4: mở ca → quét/tìm → giỏ → tiền mặt theo tờ → PDF hoá đơn → kết ca → PDF phiếu; voucher; đơn tạm + tải lại trang; PayOS và MoMo với cổng giả, huỷ mã).

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| "Giỏ hàng luôn được lưu nháp" | Đơn đang lập (khách, dòng, khuyến mãi chọn tay, voucher, đơn tạm đang mở, mã QR đang chờ) lưu ở `sessionStorage` của thẻ, theo nhân viên, tối đa 12 giờ; tải lại trang thì báo giá lại theo giá hiện tại, mã QR đang chờ thì hỏi tiếp (đã trả thì hoàn tất đơn). Đăng xuất thì xoá; hết phiên (401) thì giữ | Không thêm bảng ở máy chủ; đơn tạm ở máy chủ vẫn là cách giữ lâu dài (F2) |
| Esc, Enter có trong bảng phím tắt | Không gắn qua `HotkeyService` (bắt ở pha capture): Esc về ô tìm chỉ khi không hộp thoại nào dùng; Enter chỉ trong bảng thanh toán | Không cướp Enter/Esc của hộp thoại, nút, ô nhập |
| Bảng W0 ghi "F6 → Alt+L (lưu tạm), F5 → Alt+K (khách hàng)" | Đúng là F6 (khách lẻ) → Alt+L, F5 (khuyến mãi hoá đơn) → Alt+K; lưu tạm vẫn F2 | Ghi nhầm ở W0, bảng phím không đổi |
| Phím của bảng thanh toán | Gắn sẵn khi trang mở, chỉ chạy khi bảng đang mở | Phím gõ ngay sau F9 vẫn có tác dụng |
| In PDF | Sau `print()` trả tiêu điểm về chỗ cũ | Khung in giữ tiêu điểm thì phím tắt, máy quét của trang không chạy |
| Ngân sách gói đầu | 900 kB → 950 kB (cảnh báo) | Gói đầu 902 kB (+9 kB: bảng phím, khung, lớp Tailwind); thanh ca, trang Bán hàng, QR đều nạp lười |
| Màu QR | Luôn đen trên trắng (`--ob-qr-dark/light`, cả chế độ tối) | Ứng dụng ngân hàng đọc mã sáng trên nền tối kém |

### Còn cho W2 trở đi

- W2 (Hàng hoá): `ob-product-image` (tải ảnh qua `HttpClient`, có token) dùng lại được cho danh sách sản phẩm; trang Khách hàng có thể dùng lại hộp thoại "Thêm khách" của `customer-box.ts` (đang nằm trong `features/sales`, chuyển sang `shared` nếu dùng chung).
- W3 (Đơn, đổi trả): duyệt đổi trả ở máy chủ đã lấy quầy theo máy; màn hình web cần gửi đúng quầy hoặc để trống. "In lại hoá đơn" của đơn cũ dùng cùng `/api/bills/{id}/pdf`.
- W6 (Quỹ, đối soát): kết ca hộ, xác nhận chênh lệch, đối soát mã QR (`PAYMENT_RECONCILE`) dùng `CashRegisterStore` / `describeSession` / `closeSummary`.
- Chưa có: in nhiệt / mở ngăn kéo (W9), màn hình phụ cho khách xem mã QR.

## 13. W2 đã làm (22/12/2026): Hàng hoá trên web

### Server

- Không đổi API, không migration: web dùng đúng các API máy quầy đang dùng (`/api/products`, ảnh `/api/products/{id}/images…`, `/api/catalog-limits`, `/api/brands`, `/api/suppliers`, `/api/customers`, `/api/product-imports…`, `/api/products/{id}/barcode-labels`, `/api/exports/table`). `openapi.json` và client orval không đổi.
- Chỉ đổi phần test: `E2eServer` có thêm `GET /import-file` trên cổng điều khiển (file nhập sản phẩm dựng từ file mẫu thật bằng `E2eImportFiles`: một sách hợp lệ có ảnh, một sách lỗi thiếu tác giả và năm xuất bản 1800, một văn phòng phẩm; mỗi lần gọi ISBN / mã vạch mới), và lưu ảnh, file nhập tạm vào thư mục tạm (`--omega.storage.dir`) thay vì `./omega-data` của mã nguồn.

### Web

- `features/catalog/`: **Sản phẩm** (`/catalog/products`), **Nhà cung cấp** (`/catalog/suppliers`), **Thương hiệu** (`/catalog/brands`); `features/sales/`: **Khách hàng** (`/sales/customers`). Thay trang "đang chuyển" của cả bốn (`DONE_PHASES` có W2). Chữ, lời nhắn, quy tắc kiểm tra chép từ `ProductsView`/`ProductEditor`/`ProductGallery`/`ProductSaver`/`ProductExport`/`ImportWizard`/`ImportPreview`/`BrandForm`/`SupplierForm`/`CustomerForm`/`CustomersView` của máy quầy.
- Khung danh sách dùng chung (`shared/ui/list-view.ts` + `shared/utils/paged-list.ts`, phần danh sách của `ListDetailView`): ô tìm (Ctrl+F, gõ xong 400 ms thì tìm, Enter tìm ngay), bộ lọc, "Xoá bộ lọc", tải lại (Alt+Shift+R thay F5), 50 dòng một trang, "Hiển thị a–b trên N · Trang p/q", trạng thái đang tải / lỗi / trống / "Không có kết quả", kết quả về muộn của lần tìm cũ bị bỏ. Dòng bảng (`tr[obListRow]`) nhận Tab, ↑/↓, Enter mở khung chi tiết (ngăn kéo phải, Esc đóng). Thêm xong thì tìm theo mã mới như `Lists.searchNow`.
- Sản phẩm: lọc loại → danh mục (khoá khi chưa chọn loại), thương hiệu, hết hàng ở cửa hàng; chi tiết có ảnh, giá, VAT, giá vốn, tồn cửa hàng / toàn chuỗi, tồn theo từng cửa hàng; biểu mẫu thêm/sửa (loại khoá khi sửa, kiểm ISBN / mã vạch có số kiểm tra, lỗi theo trường của máy chủ hiện dưới ô). Ảnh 1..n: thêm bằng nút hoặc kéo thả, kiểm JPEG/PNG/GIF theo nội dung, dung lượng và số ảnh theo `/api/catalog-limits`, 40 triệu điểm ảnh; đổi thứ tự, đặt ảnh chính, xoá; lưu theo thứ tự của `ProductSaver` (lưu sản phẩm → xoá ảnh bỏ → tải ảnh mới → sắp xếp nếu khác), lỗi ở bước ảnh thì báo "Đã lưu sản phẩm X nhưng bước … bị lỗi" và đọc lại sản phẩm. "In tem mã vạch" in PDF máy chủ dựng (`PdfPrinter`). "Xuất Excel" theo loại, danh mục (`/api/exports/table`, cùng cột, tiêu đề, tên file với `ProductExcel`).
- Nhập từ Excel (`ImportStore` + `import-wizard`): tải file mẫu, kiểm `.xlsx` ≤ 50 MB ở máy, lỗi cả file (`IMPORT_FILE_INVALID`) hiện từng vấn đề một dòng, xem trước theo sheet Sách / Văn phòng phẩm và bộ lọc Tất cả / Hợp lệ / Lỗi / Cảnh báo / Bỏ qua, thông báo theo cột và ảnh của dòng, "Nhập N dòng hợp lệ" (hỏi xác nhận), tải file lỗi, huỷ lần nhập, chọn file khác (hỏi trước khi huỷ lần đang chờ), đóng khi còn dòng hợp lệ thì hỏi rồi huỷ ở nền; `IMPORT_ALREADY_COMMITTED`, `IMPORT_NOT_COMMITTABLE`, mất kết nối xử lí như máy quầy.
- Thương hiệu (số văn phòng phẩm của thương hiệu), Nhà cung cấp (chiết khấu, số ngày nợ, liên hệ), Khách hàng (lọc giới tính / hạng / độ tuổi, điểm, thanh tiến độ "Còn N điểm để lên hạng …", ngày sinh kèm tuổi, khách vãng lai không sửa được, xuất Excel đúng danh sách đang lọc).
- Hộp thoại thêm/sửa khách hàng chuyển sang `shared/ui/customer-form-dialog.ts` (quầy bán hàng và trang Khách hàng dùng chung, lời nhắn theo `CustomerForm`, `PHONE_NUMBER_IN_USE` hiện dưới ô số điện thoại). Dùng chung khác: `shared/utils/catalog-labels.ts` (tên enum), `inputs.ts` (đọc số như `Inputs`), `product-codes.ts` (ISBN, mã vạch), `local-page.ts`, `customer-form.ts`, `table-export.ts` (`TableExporter`), `ask.ts` (hỏi xác nhận trả Promise).
- Quyền theo quyền, không theo vai trò, như `Action.permitted` (`*obCan`, có quyền ở bất kì cửa hàng nào): thêm/sửa sản phẩm `PRODUCT_EDIT`, nhập Excel `PRODUCT_IMPORT`, thương hiệu `BRAND_EDIT`, nhà cung cấp `SUPPLIER_EDIT`, khách hàng `CUSTOMER_EDIT`; xem, xuất Excel, in tem cho mọi nhân viên.
- Phím tắt: `sales.search` đổi thành `search` (nhóm Chung, Ctrl+F về ô tìm của trang đang mở); thêm `list.refresh` Alt+Shift+R (máy quầy F5); bảng F1 ghi thêm Enter / Esc của danh sách.
- Test: Vitest 153 (thêm 51: danh sách, tìm sản phẩm, biểu mẫu sản phẩm / thương hiệu / nhà cung cấp / khách hàng, ISBN và mã vạch, đọc số, ảnh, thư viện ảnh và thứ tự lưu, xem trước nhập, `ImportStore`, `ProductsStore`, bảng xuất Excel, chữ khách hàng, phân trang); Playwright 14 (thêm 6: thương hiệu thêm/sửa/tìm/bàn phím và nhà cung cấp; sản phẩm thêm có ảnh rồi sửa giá, thêm ảnh, đổi ảnh chính; nhập Excel có dòng lỗi rồi ghi; in tem với PDF thật của máy chủ; khách hàng thêm/sửa, khách vãng lai; kế toán chỉ xem).

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| "Danh mục" (CRUD danh mục) | Máy quầy không có màn hình danh mục: thể loại sách, loại văn phòng phẩm là enum cố định. Dữ liệu tham chiếu sửa được là Thương hiệu và Nhà cung cấp (thêm, sửa) | Giữ đúng máy quầy; e2e "CRUD danh mục" chạy trên Thương hiệu và Nhà cung cấp |
| Xoá thương hiệu, nhà cung cấp, khách hàng, sản phẩm | Không có | Máy quầy và máy chủ không có API xoá |
| Lịch sử giá | Không có | Máy quầy không có |
| F5 tải lại danh sách | Alt+Shift+R | F5 là tải lại trang của trình duyệt |
| Hộp chọn file | Tải file (mẫu, file lỗi, Excel) về thư mục tải xuống của trình duyệt, tên file theo `Content-Disposition` hoặc như máy quầy | Trình duyệt không cho chọn chỗ lưu |
| Ảnh sản phẩm | `<img src="/api/products/…">` cùng nguồn (cookie phiên tự đi kèm; máy chủ nhận cookie không kèm header bản web riêng cho hai địa chỉ nội dung ảnh). Ảnh tạm của lần nhập vẫn tải bằng `HttpClient` thành `blob:`, kích thước 320 | Ảnh lưu trên S3 thì máy chủ trả `302` tới tên miền S3: thẻ `<img>` theo chuyển hướng khác nguồn mà không cần CORS, `HttpClient` thì không |
| Đọc kích thước ảnh trước khi gửi | `createImageBitmap` | Báo "ảnh quá lớn (W x H điểm ảnh…)" như máy quầy mà không phải gửi |
| e2e nginx | `scripts/e2e-nginx.mjs` đặt quyền 0755 cho thư mục tạm | Chạy bằng root thì tiến trình con nginx (nobody) không ghi được thân request lớn (file Excel) và trả 500 |

### Còn cho W3

- `ListView` / `PagedList` / `ListRow` dùng được cho danh sách đơn hàng, đổi trả, hoàn tiền (bộ lọc chiếu vào `[filters]`, ngăn kéo chi tiết như các màn hình W2).
- `CustomerFormDialog` và `customer-text.ts` (hạng, điểm) dùng lại khi chọn khách trong đổi trả; `TableExporter` cho "Xuất Excel" của danh sách đơn.
- `ask()` (`shared/utils/ask.ts`) thay cho các `confirm` viết tay; trang nào dùng thì cung cấp `ConfirmationService` và đặt `<p-confirmdialog />`.
- Chưa có: lọc theo khoảng ngày (W3 cần cho đơn hàng), chọn nhiều dòng.

## 14. W3 đã làm (22/12/2026): Đơn hàng, đổi trả, hoàn tiền trên web

### Server

- Không đổi API, không migration, không đổi test máy chủ: web dùng đúng các API máy quầy đang dùng (`/api/bills`, `/api/bills/{id}`, `/api/bills/{id}/returnable`, `/api/bills/{id}/pdf`, `/api/returns`, `/api/returns/quote`, `/api/returns/{id}`, `/approve`, `/reject`, `/api/returns/{id}/pdf`, `/api/refunds`, `/api/refunds/{id}/complete`, `/gateway-retry`, `/api/products/lookup`, `/api/exports/table`). `openapi.json` và client orval không đổi.
- Xác nhận đơn có khách trả thêm: web không gửi `registerId`; máy chủ lấy quầy theo cookie mã máy (như thanh toán W1) và ghi tiền vào ca đang mở của quầy đó.

### Web

- Thư mục mới `features/orders/` (đúng mục 3), gắn dưới nhóm Bán hàng như máy quầy: **Quản lí đơn bán** (`/sales/bills`), **Tạo đơn đổi trả** (`/sales/returns/new`), **Quản lí đơn đổi trả** (`/sales/returns`), **Hoàn tiền** (`/sales/refunds`). `DONE_PHASES` có W3. Route `sales` thứ hai có `canMatch: areaPartMatch('SALES', ORDER_FEATURES)` (`core/layout/feature-routes.ts`) nên `/sales/pos` không nạp mã của `orders` và ngược lại; `features/sales` lọc bỏ bốn màn hình này (`featureRoutes(area, pages, keys)`). ESLint thêm `orders` vào danh sách tính năng không được import lẫn nhau.
- Chữ, quy tắc, thứ tự chép từ `BillsView`, `ReturnsView`, `ApproveDialog`, `RefundsView`, `CreateReturnView`, `LineRow`, `ReturnDraft`, `OrderText`, `OrderParts`, `OrderExcel` của máy quầy:
  - Quản lí đơn bán: tìm theo đầu mã hoá đơn, lọc khách hàng (mã, tên, SĐT; gõ xong 400 ms), **Ngày mua**, **Tổng tiền** (4 khoảng của bản Swing, máy chủ lọc `minTotal ≤ tiền < maxTotal`); cột "Đổi trả" ghi số đơn; ngăn chi tiết (khách đã trả, thông tin, sản phẩm có khuyến mãi / không đổi trả, tổng tiền, ghi chú hàng khuyến mãi chỉ đổi lỗi); **In lại hoá đơn** (PDF máy chủ); **Tạo đổi trả** (`RETURN_CREATE`) mở Tạo đơn đổi trả với `?bill=HD...`; **Xuất Excel** mọi hoá đơn khớp bộ lọc (`DanhSachHoaDon.xlsx`).
  - Tạo đơn đổi trả: bốn bước Hoá đơn → Hàng trả → Hình thức → Xác nhận, cột **Tóm tắt** luôn hiện số tiền máy chủ tính (`/api/returns/quote`, chờ 250 ms sau thao tác cuối, kết quả cũ về muộn bị bỏ, không lập đơn khi số tiền chưa khớp lựa chọn); SL trả / Nguyên vẹn / hàng lỗi, "Trả hết", hàng khuyến mãi không đổi trả chỉ đổi 1-1 (đơn tự thành "Đổi hàng", tự thêm hàng đổi); đổi hàng: tra mã / ISBN / mã vạch rồi chỉ thêm khi máy chủ tính được giá; lí do, tài khoản ngân hàng (chỉ khi có tiền hoàn; hoá đơn trả ví MoMo thì không bắt buộc), lỗi theo ô (cả lỗi máy chủ `bankAccount.*`); ghi chú voucher, khách trả thêm; lỗi cho thấy hoá đơn vừa đổi ở nơi khác (`RETURN_WINDOW_EXPIRED`, `RETURN_QUANTITY_EXCEEDED`, `BILL_NOT_FOUND`) thì tải lại hoá đơn; màn hình kết quả: In phiếu, Mở Quản lí đơn đổi trả (`RETURN_VIEW`), Đổi trả tiếp hoá đơn này, Lập đơn mới.
  - Quản lí đơn đổi trả: tìm mã đơn / hoá đơn / SĐT / tên khách, lọc Loại, Trạng thái, Hoàn tiền, **Ngày lập**; chi tiết (số tiền nổi bật, tiền hàng trả / đổi, hệ thống cũ, xử lí, hoàn tiền, hàng trả, hàng nhận); **In phiếu**; **Từ chối** (hỏi xác nhận) và **Xác nhận** (`RETURN_APPROVE`; hộp thoại liệt kê việc sẽ xảy ra, đơn khách trả thêm hỏi Tiền mặt / ATM). Lỗi thì tải lại danh sách và chi tiết; `CASH_SESSION_REQUIRED`, `REGISTER_REQUIRED` thêm gợi ý mở ca.
  - Hoàn tiền (`REFUND_PROCESS`): lọc Chờ hoàn / Đã hoàn, ô số khoản, quá hạn (trang này), tổng tiền (trang này), dòng tóm tắt; hạn chót tô đỏ "· Quá hạn"; chi tiết có tài khoản nhận tiền và nút sao chép từng ô; **Đã chuyển khoản** (mã giao dịch bắt buộc, ≤ 100 kí tự), **Gửi lại lệnh hoàn MoMo**, **Sao chép số tài khoản**, **Xuất Excel** (`ChoHoanTien.xlsx` / `DaHoanTien.xlsx`); `REFUND_NOT_PENDING` đóng chi tiết, tải lại.
- Tiền mặt: hộp thoại xác nhận đơn khách trả thêm hỏi lại trạng thái máy, quầy, ca (`CashRegisterStore.refresh`); máy chưa đăng kí / bị thu hồi / quầy ngưng thì hiện đúng câu W1, quầy chưa mở ca thì khoá nút và có nút **Mở ca** (mở hộp thoại mở ca của thanh ca). Lỗi máy quầy từ máy chủ báo "Máy này chưa thu tiền được" như thanh toán. Hoàn tiền không chi tiền mặt tại quầy (như máy quầy).
- Dùng chung mới: `shared/ui/date-range-filter.ts` (chip "Ngày mua: …", chọn nhanh Hôm nay / 7 ngày qua / Tháng này / Tháng trước như `ReportPeriod`, hai ô ngày, kiểm đầu ≤ cuối, Bỏ lọc, Enter áp dụng), `shared/utils/date-range.ts` (khoảng ngày là chuỗi `yyyy-MM-dd` nên `PagedList` so được), `shared/utils/payment-methods.ts` (tên hình thức thanh toán, `sales-text` dùng lại). `ListView` có thêm `[searchable]` (Hoàn tiền không có ô tìm chữ, như `textSearch()`) và chỗ `[empty]` cho nút ở trạng thái trống. CSS: `.ob-money*` (khối số tiền), `.ob-mini-table`, `.ob-breakdown`, `.ob-steps`, `.ob-return-line`.
- Quyền chỉ qua `*obCan` / `canAnywhere`: Tạo đổi trả `RETURN_CREATE`, Xác nhận / Từ chối `RETURN_APPROVE`, Hoàn tiền `REFUND_PROCESS`, Mở Quản lí đơn đổi trả `RETURN_VIEW`. Máy chủ vẫn kiểm tại cửa hàng của đơn.
- Test: Vitest 188 (thêm 35: khoảng ngày, chia route nhóm Bán hàng, `ReturnDraft`, chữ đơn hàng / hoàn tiền, tham số tìm, `CreateReturnStore`, `ReturnsStore`, `RefundsStore`); Playwright 17 (thêm 3 ở `e2e/orders.spec.ts`: bán rồi tìm hoá đơn theo ngày và mã, in lại PDF kiểm `%PDF` phía máy chủ, lập đơn trả hàng và đơn đổi hàng từ hoá đơn đó, xác nhận; kế toán hoàn tiền với mã giao dịch, không lập / không xác nhận được đơn đổi trả, nhân viên bán hàng không vào được Hoàn tiền; quản lý xác nhận đơn khách trả thêm tiền mặt trên quầy chưa mở ca, mở ca trong hộp thoại, kết ca thấy tiền phải có = đầu ca + tiền trả thêm, khớp). `registerDevice`, `capturePdfs` (thêm PDF phiếu đổi trả), `toast`, `nb` chuyển vào `e2e/support.ts`.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| "Hoàn tiền mặt ảnh hưởng ca" | Máy chủ và máy quầy không chi tiền mặt khi hoàn (chỉ kế toán chuyển khoản). Dòng tiền mặt duy nhất của đổi trả là khách trả thêm khi đổi sang hàng đắt hơn: e2e kiểm tiền đó vào ca của quầy và khớp khi kết ca | Giữ đúng quy tắc nghiệp vụ, không đổi máy chủ |
| "Quản lý duyệt" | Không có nhập mã quản lý: ai có `RETURN_APPROVE` ở cửa hàng của đơn thì xác nhận (e2e: nhân viên xác nhận đơn trả hàng, cửa hàng trưởng xác nhận đơn trả thêm) | Như `ReturnsView` |
| Chọn nhiều dòng | Không làm | Các màn hình W3 của máy quầy không có |
| Phím tắt | Không thêm phím mới: Ctrl+F, Alt+Shift+R (thay F5), Enter mở dòng, Esc đóng ngăn, Enter trong ô (tìm hoá đơn, thêm hàng đổi, mã giao dịch) | Máy quầy chỉ có các phím của danh sách |
| Mở Tạo đơn đổi trả từ hoá đơn | `?bill=HD...` trên đường dẫn | Thay `OrdersNav` (tính năng không được import nhau) |
| Sao chép số tài khoản | `navigator.clipboard`; trình duyệt chặn thì báo kèm số | Bộ nhớ tạm của trình duyệt cần https hoặc localhost |

### Còn cho W4

- `DateRangeFilter` / `date-range.ts` dùng cho ngày lập của đơn đặt hàng, phiếu nhập, trả nhà cung cấp, chuyển kho, kiểm kê, công nợ; khoảng ngày là chuỗi nên đặt thẳng vào bộ lọc của `PagedList`.
- `areaPartMatch` cho nhóm nào cần tách thư mục tính năng mà vẫn chung tiền tố đường dẫn.
- `ob-money-box`, `ob-breakdown` đang ở `features/orders/components`; W4 cần (công nợ, trả nhà cung cấp) thì chuyển sang `shared/ui`.
- Mẫu hộp thoại xác nhận có "Khi xác nhận:" (`approve-dialog.ts`) dùng cho duyệt phiếu nhập / trả hàng nhà cung cấp; mẫu thu tiền theo quầy của máy (`CashRegisterStore.deviceProblem`, `refresh`, `showOpen`) cho trả công nợ bằng tiền mặt nếu có.
- Chưa có: chọn nhiều dòng (nếu màn hình kho của máy quầy có).

## 15. W4 đã làm (22/12/2026): Mua hàng và kho trên web

### Server

- Không đổi API, không migration, không đổi test máy chủ. Web dùng đúng các API máy quầy đang dùng: `/api/purchase-orders` (+ `/suggestions`, `/{id}/place`, `/cancel`, `/close`), `/api/goods-receipts`, `/api/supplier-returns`, `/api/payables` (+ `/{id}/transactions`, `/{id}/payments`), `/api/stock/levels` (+ `/{productId}/min-quantity`), `/api/stock/movements`, `/api/stock/summary`, `/api/stores`, `/api/transfers` (+ `/receive`, `/cancel`), `/api/stocktakes` (+ `/counts`, `/balance`, `/cancel`), `/api/write-offs`, `/api/products/lookup`, `/api/exports/table`. `openapi.json` và client orval không đổi.

### Web

- Hai thư mục tính năng mới, nạp lười: `features/purchasing/` (**Đơn đặt hàng** `/purchasing/orders`, **Phiếu nhập kho** `/purchasing/receipts`, **Trả hàng nhà cung cấp** `/purchasing/supplier-returns`, **Công nợ nhà cung cấp** `/purchasing/payables`) và `features/inventory/` (**Tồn kho** `/inventory/stock`, **Thẻ kho** `/inventory/stock-card` có thẻ *Nhập – xuất – tồn*, **Chuyển kho** `/inventory/transfers`, **Kiểm kê** `/inventory/stocktakes`, **Xuất huỷ** `/inventory/write-offs`). `DONE_PHASES` có W4.
- Chữ, quy tắc, luồng trạng thái chép từ các màn hình JavaFX tương ứng (`PurchaseOrdersView`, `PurchaseOrderEditor`, `ReceiveGoodsDialog`, `GoodsReceiptsView`, `SupplierReturnsView`, `PayablesView`, `PaymentDialog`, `StockLevelsView`, `StockCardView`, `TransfersView`, `StocktakesView`, `CountSheet`, `WriteOffsView`, `LineEditor`, `StockText`, `Stores`):
  - Đơn đặt hàng: Nháp → Đã đặt → Đang nhận → Đã nhận đủ / Đã đóng, hoặc Đã huỷ; dòng trạng thái trên ngăn chi tiết. Lập / sửa nháp: chọn NCC (điều khoản "Chiết khấu sách x% · nợ n ngày"), sách theo chiết khấu mặc định của NCC, văn phòng phẩm theo giá vốn; đổi NCC thì dòng đang theo chiết khấu cũ chuyển sang chiết khấu mới; **Thêm hàng sắp hết (gợi ý)**; sửa chiết khấu hoặc giá nhập (loại trừ nhau). **Đặt hàng** (hỏi lại), **Huỷ đơn** (chưa nhận lần nào, lí do bắt buộc), **Đóng đơn** (đang nhận, lí do bắt buộc), **Nhận hàng**. Đơn cửa hàng khác: nút bị khoá kèm chú thích như máy quầy. Trước khi sửa / nhận, đọc lại đơn: đã đổi ở máy khác thì báo và hiện trạng thái mới.
  - Nhận hàng: mỗi dòng còn hàng chưa giao có *Nhận đạt*, *Hỏng/thiếu*, *Ghi chú* (bắt buộc khi có hỏng/thiếu), **Nhận đủ tất cả**, **Xoá số nhận**, số hoá đơn NCC, ghi chú, giá trị nhập; kiểm như bản JavaFX. Phiếu nhập kho có **Nhận hàng** chọn đơn chờ giao của cửa hàng mình (đặt sớm nhất trên đầu).
  - Trả hàng NCC: chọn NCC, lí do, dòng hàng có cột *Lấy từ* (hàng bán được / hàng lỗi), hỏi lại rồi lập.
  - Công nợ NCC (toàn chuỗi): mặc định chỉ NCC còn nợ; ô tổng còn nợ, quá hạn, số NCC; chi tiết có sổ công nợ (20 dòng một trang); **Thanh toán**: số tiền (gợi ý trả phần quá hạn, **Trả phần quá hạn**, **Trả hết**), hình thức (mặc định chuyển khoản), mã giao dịch, ghi chú; không vượt số còn nợ (cả lỗi `PAYMENT_EXCEEDS_BALANCE` của máy chủ). Thanh toán trừ vào khoản nợ cũ nhất trước.
  - Tồn kho: lọc cửa hàng (khi xem được nhiều cửa hàng), loại, chỉ hàng cần nhập; cột tồn bán được, hàng lỗi, tồn tối thiểu, đang về, tình trạng; chi tiết có 10 biến động gần nhất, **Đặt tồn tối thiểu** (chỉ ở cửa hàng mình, `STOCK_LEVEL_EDIT`), **Xem thẻ kho**; **Xuất Excel** (`TonKho.xlsx`).
  - Thẻ kho: tìm theo mã sản phẩm; lọc cửa hàng (*Tất cả cửa hàng* khi xem toàn chuỗi), nghiệp vụ, kho, mã chứng từ, ngày; **Xuất Excel** (`TheKho.xlsx`). Thẻ *Nhập – xuất – tồn*: cửa hàng, kho, từ ngày (mặc định đầu tháng) đến ngày (hôm nay), **Xem báo cáo**, dòng tổng, **Xuất Excel** (`NhapXuatTon.xlsx`).
  - Chuyển kho: lập phiếu (đến cửa hàng đang hoạt động khác cửa hàng mình, hàng bán được xuất ngay); cửa hàng nhận **Nhận hàng** với *Thực nhận* mặc định bằng số chuyển, nhận thiếu thì ghi chú bắt buộc; cửa hàng chuyển **Huỷ phiếu** (lí do) khi đang chuyển.
  - Kiểm kê: **Mở phiếu kiểm kê** theo toàn bộ / một loại / danh sách mã; bảng đếm: ô quét (gõ mã hoặc súng quét +1, không phân biệt hoa thường), sửa *Thực đếm*, *Nguyên nhân*, lọc (tất cả / chưa đếm / lệch / chưa lưu), **Lưu số đếm** chỉ gửi dòng đã sửa, đóng khi còn dòng chưa lưu thì hỏi lại; **Cân bằng kho** đọc lại phiếu, dòng lệch chưa có nguyên nhân thì báo, đủ thì hỏi lại với số thừa / thiếu và giá trị; **Huỷ phiếu**.
  - Xuất huỷ: lí do, dòng hàng (*Lấy từ* mặc định hàng lỗi), hỏi lại ("không khôi phục được"), báo giá trị huỷ.
- Dùng chung mới (`shared/`): `ui/money-box.ts` (chuyển từ `features/orders/components/order-parts.ts`, `orders` import lại từ đây), `utils/tone.ts`, `utils/stock-text.ts` (tên, màu trạng thái và nghiệp vụ kho, số có dấu, dòng trạng thái chứng từ), `ui/status-timeline.ts`, `utils/line-draft.ts` + `ui/line-editor.ts` (bảng dòng hàng: Enter thêm theo mã / ISBN / mã vạch, súng quét, cộng dồn cùng sản phẩm và loại hàng, Delete bỏ dòng, chiết khấu / giá nhập), `utils/store-scope.ts` (cửa hàng mặc định, có được chọn cửa hàng không), `utils/doc-query.ts` + `ui/doc-filters.ts` (lọc trạng thái, NCC, cửa hàng, ngày lập), `utils/document-detail.ts` (ngăn chi tiết: bỏ kết quả về muộn, thao tác rồi tải lại, lỗi thì đọc lại), `ui/reason-dialog.ts`, `ui/progress-cell.ts`, `ui/stock-lines.ts`. CSS thêm khối W4 trong `styles/app.css`.
- Quyền chỉ qua `*obCan` / `canAnywhere` / `canAt`: lập / sửa / đặt / huỷ / đóng đơn `PURCHASE_ORDER_MANAGE`, nhận hàng `GOODS_RECEIPT_CREATE`, trả NCC `SUPPLIER_RETURN_CREATE`, thanh toán `PAYABLE_PAY`, đặt tồn tối thiểu `STOCK_LEVEL_EDIT`, chuyển / nhận / huỷ `TRANSFER_CREATE` / `TRANSFER_RECEIVE` / `TRANSFER_CANCEL`, mở / đếm / cân bằng kiểm kê `STOCKTAKE_OPEN` / `STOCKTAKE_COUNT` / `STOCKTAKE_BALANCE`, xuất huỷ `WRITE_OFF_CREATE`. Thao tác gắn cửa hàng chỉ bật ở cửa hàng của chứng từ (như `Stores.canAt`). Máy chủ vẫn kiểm.
- Test: Vitest 236 (thêm 48: `LineDraft`, chữ kho và dòng trạng thái, tham số tìm chứng từ, `DocumentDetail`, giá nhập theo NCC, dòng nhận hàng, quy tắc thanh toán, bảng đếm kiểm kê, nhận chuyển kho, tồn tối thiểu, tham số tồn kho / thẻ kho, Excel tồn kho, `PurchaseOrdersStore`, `GoodsReceiptsStore`, `PayablesStore`, `StockLevelsStore`, `TransfersStore`, `StocktakesStore`); Playwright 23 (thêm 6: `e2e/inventory.spec.ts`: chuyển 2 cuốn ST001 → ST002, nhân viên ST002 nhận 1 có ghi chú, báo thiếu, tồn hai nơi đúng; kiểm kê theo danh sách, đếm bằng ô quét và súng quét, sửa số đếm, chưa có nguyên nhân thì không cân bằng, ghi nguyên nhân, cân bằng, tồn = số đếm; xuất huỷ hàng bán được, thẻ kho từ chi tiết tồn kho, lọc theo mã chứng từ, báo cáo nhập – xuất – tồn; `e2e/purchasing.spec.ts`: lập đơn, đặt hàng, nhận một phần có hàng hỏng, tồn tăng, hàng đang về, đóng đơn có lí do, thấy phiếu nhập; kế toán thanh toán công nợ, vượt số nợ bị chặn, sổ công nợ có dòng thanh toán; nhân viên bán hàng không có Lập đơn, Mở phiếu kiểm kê, bị chặn ở Công nợ, Xuất huỷ, Trả hàng NCC). `e2e/login-shell.spec.ts`: Tồn kho không còn nhãn giai đoạn, lấy Chương trình khuyến mãi (W5) làm ví dụ trang đang chuyển. `e2e/support.ts` thêm `searchList`, `choose`, `numberOf`, `stockOf`, `confirmButton`.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Cân bằng kho khi còn dòng lệch chưa có nguyên nhân | Thông báo cảnh báo (toast) "Chưa cân bằng được kho" kèm danh sách mã, không mở hộp thoại | Cùng nội dung; tránh hộp thoại chồng ngăn chi tiết |
| **Xem thẻ kho** từ Tồn kho | Mở trong trang (`/inventory/stock-card?store=&product=`) | Không mở cửa sổ mới như JavaFX |
| Câu hỏi xác nhận nhiều dòng | Gộp một đoạn | `p-confirmdialog` bỏ xuống dòng |
| Xuất Excel | Báo "Đã xuất … ra file", không ghi tên file đầy đủ | Trình duyệt tự lưu vào thư mục tải về |
| F5 (tải lại) | Alt+Shift+R | F5 là phím của trình duyệt |
| Đếm kiểm kê | Bảng đếm không đóng bằng Esc khi còn dòng chưa lưu (hỏi lại); ô quét giữ con trỏ | Như `CountSheet` |

### Còn cho W5

- `LineDraft` / `ob-line-editor` dùng được cho danh sách sản phẩm của khuyến mãi (bỏ cột số lượng nếu cần, `withBucket` false).
- `DocumentDetail`, `ob-doc-filters`, `ob-reason-dialog`, `ob-status-timeline` dùng cho chương trình khuyến mãi / voucher (trạng thái nháp → kích hoạt → kết thúc, lí do huỷ).
- `StoreScope` cho phạm vi cửa hàng của khuyến mãi.
- `ob-money-box` đã ở `shared/ui`.
- Chưa có: phím tắt riêng cho bảng dòng hàng trong bảng phím tắt (Enter thêm, Delete bỏ dòng đã chạy nhưng chưa ghi vào `Ctrl+/`).

## 16. W5 đã làm (22/12/2026): Khuyến mãi và voucher trên web

### Server

- Không đổi API, không migration, không đổi test máy chủ. Web dùng đúng các API máy quầy đang dùng: `/api/promotions` (+ `/{id}/activate`, `/{id}/stop`, `DELETE /{id}`), `/api/voucher-batches` (+ `/{id}/activate`, `/stop`, `/warnings`, `/codes`, `/codes/generate`, `/codes/import`, `/codes/issue`, `/codes/cancel`, `/codes/export`, `/codes/export/xlsx`, `/codes/sheet`, `/events`), `/api/voucher-codes/{code}`, `/api/voucher-codes/locks`, `/api/voucher-codes/unlock`, `/api/customers/search?phone=`, `/api/products/lookup`, `/api/products` (lọc), `/api/stores`. `openapi.json` và client orval không đổi.

### Web

- Thư mục tính năng mới, nạp lười: `features/promotions/` (**Chương trình khuyến mãi** `/catalog/promotions`, **Voucher** `/catalog/vouchers`). Hai màn hình thuộc nhóm Hàng hoá nhưng nằm ở thư mục riêng: `PROMOTION_FEATURES` trong `core/layout/features.ts`, `app.routes.ts` khớp trước `catalog.routes.ts` (cách làm như `ORDER_FEATURES` của W3). `promotions` thêm vào danh sách tách biệt của ESLint. `DONE_PHASES` có W5.
- Chữ, quy tắc, luồng trạng thái chép từ các màn hình JavaFX (`PromotionsView`, `PromotionEditor`, `ProductFilterDialog`, `PromotionText`, `PromotionRules`, `VouchersView`, `VoucherBatchEditor`, `BatchPanel`, `CodeDialogs`, `IssuePane`, `LookupDialog`, `UnlockDialog`, `VoucherText`, `VoucherRules`, `VoucherTemplate`, `VoucherPreview`):
  - Chương trình khuyến mãi: lọc loại, trạng thái, cửa hàng áp dụng; **Khuyến mãi sản phẩm** / **Khuyến mãi hoá đơn** (lưu nháp); ngăn chi tiết có câu "chương trình này", mức giảm, sản phẩm (giá khuyến mãi dưới giá vốn tô đỏ), cảnh báo (dưới giá vốn, trùng chương trình), lịch sử; **Kích hoạt** hỏi lại kèm tối đa 8 cảnh báo; **Dừng** có lí do; **Sửa** (đang diễn ra chỉ sửa tên, mô tả, ngày kết thúc, cho đổi trả); **Xoá nháp**. Biểu mẫu: cách giảm (%, tiền, đồng giá cho sản phẩm), giảm tối đa, đơn tối thiểu, đối tượng / hạng, không áp cho hàng đang giảm, thời gian, nơi áp dụng (toàn chuỗi hoặc chọn cửa hàng, chỉ cửa hàng có quyền), sản phẩm (gõ mã / ISBN / mã vạch rồi Enter, **Thêm theo bộ lọc…** theo loại, tên, danh mục, NXB, loại VPP, thương hiệu), câu xem trước bên phải.
  - Voucher: danh sách đợt (mức giảm, đơn tối thiểu, hạn dùng, nơi áp dụng, thanh tiến độ mã); **Thêm đợt** (tiền tố tối đa 6 kí tự có ví dụ mã, giảm %/tiền, giảm tối đa, đơn tối thiểu, đối tượng, dùng cùng khuyến mãi hoá đơn, không áp hàng đang giảm, mã gắn tên khách, từ / đến ngày, số ngày dùng, nơi áp dụng; phiếu voucher xem trước); sau khi lưu có cảnh báo (giảm sâu) thì hiện hộp "Cảnh báo về đợt …". Ngăn chi tiết: phần đầu (mức giảm, tổng / chưa phát hành / đã phát hành / đã dùng, thanh tiến độ và chú giải, dừng lúc / lí do), thẻ **Mã** (lọc trạng thái, tìm một phần mã, 100 mã một trang, chọn nhiều; **Sinh mã** tối đa 10.000, **Nhập mã** từ file Excel mẫu, **Phát hành…**, **Huỷ mã** theo lựa chọn hoặc khoảng mã có lí do, **Xuất Excel**, **In phiếu** A4 8 phiếu một trang), thẻ **Phát hành** (mọi mã chưa phát hành, mã đang chọn, khoảng mã, hoặc một mã cho khách tìm theo số điện thoại; mã vừa phát hành cho khách hiện đầy đủ để đọc cho khách), thẻ **Điều kiện** (điều kiện in trên phiếu, cảnh báo, thông tin), thẻ **Lịch sử** (20 thao tác một trang). **Tra mã** (có hoặc không có dấu gạch, kí tự kiểm tra; dòng thời gian phát hành, dùng ở hoá đơn, khôi phục khi trả hàng), **Mở khoá nhập voucher** (thu ngân nhập sai nhiều lần). Kích hoạt / Dừng (lí do) / Sửa (đã kích hoạt chỉ sửa tên, mô tả, ngày kết thúc; đã có mã thì không đổi tiền tố) / Xoá nháp.
- Excel ở trình duyệt (`features/promotions/data/xlsx.ts`): đọc / ghi xlsx tối giản không cần thư viện (zip lưu thẳng khi ghi; đọc cả zip nén deflate bằng `DecompressionStream`, chuỗi dùng chung, ô chữ nội tuyến). Dùng cho **Tải file mẫu** (`MauNhapMaVoucher.xlsx`, thẻ "Mã voucher" cột "Mã" định dạng chữ, thẻ "Hướng dẫn") và đọc file nhập mã (mỗi dòng một mã, kiểm từng dòng như `VoucherTemplate`; lỗi từ máy chủ gắn lại vào số dòng). Xuất mã và in phiếu dùng file máy chủ dựng (`/codes/export/xlsx`, `/codes/sheet`).
- Dùng chung: `shared/utils/voucher-codes.ts` thêm `isPossibleVoucher`, `importProblem`, `normalizePrefix`, `prefixProblem`, `formatVoucher` (cùng thuật toán kí tự kiểm tra với W1 và `VoucherCodes` của máy quầy); `shared/utils/inputs.ts` thêm `money`. CSS thêm khối W5 trong `styles/app.css` (dòng thời gian, thanh tiến độ mã, câu hỏi xác nhận giữ xuống dòng).
- Quyền chỉ qua `*obCan` / `canAt`: tạo / sửa / kích hoạt / dừng / xoá khuyến mãi `PROMOTION_MANAGE` (nút chỉ bật khi có quyền ở mọi cửa hàng của chương trình, toàn chuỗi là mọi cửa hàng); voucher: thêm đợt, tra mã, mở khoá `VOUCHER_MANAGE`; nút của đợt theo `manageable` / `exportable` máy chủ trả (quyền ở mọi cửa hàng của đợt), có dòng nhắc quyền như máy quầy; xem mã đầy đủ, xuất, in `VOUCHER_EXPORT` (không có thì mã bị che). Máy chủ vẫn kiểm.
- Bảng phím tắt (F1): thêm các phím của bảng dòng hàng W4 (Enter thêm dòng theo mã, Delete bỏ dòng, Enter ở ô quét kiểm kê cộng 1).
- Test: Vitest 276 (thêm 40: quy tắc và yêu cầu khuyến mãi, quy tắc đợt voucher, tiền tố, số mã cần sinh, khoảng mã, chuỗi tra mã, file mẫu và đọc file nhập mã kể cả file nén deflate, `PromotionsStore`, `VouchersStore`, câu kích hoạt đợt, dòng nhắc quyền, dòng thời gian của mã); Playwright 28 (thêm 5 ở `e2e/promotions.spec.ts`: khuyến mãi sản phẩm SP11020003 40% có cảnh báo dưới giá vốn khi kích hoạt, áp vào giỏ ở quầy; khuyến mãi hoá đơn giảm 3.000 cho đơn từ 30.000 áp ở quầy rồi dừng có lí do; đợt voucher toàn chuỗi: cảnh báo sau khi lưu, sinh 3 mã, kích hoạt, phát hành, in phiếu (PDF máy chủ kiểm `%PDF`), xuất Excel (tên file, `PK`); dùng mã ở quầy (gõ không gạch, chữ thường), dùng lại bị từ chối, tra mã thấy hoá đơn; nhân viên không có nút tạo, bị chặn ở Voucher, quản lý cửa hàng thấy mã bị che, nút xuất / in / sinh / dừng bị khoá; dừng khuyến mãi đã tạo ở cuối). `e2e/login-shell.spec.ts` lấy Ca thu ngân (W6) làm ví dụ trang đang chuyển. `e2e/support.ts` thêm `ADMIN`, `capturePdfs` nhận mẫu đường dẫn.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Danh sách sản phẩm của khuyến mãi | Bảng riêng trong `ob-promotion-editor` (chọn dòng, Delete bỏ), không dùng `ob-line-editor` | Không có số lượng, loại hàng; thêm theo bộ lọc hàng loạt |
| Câu hỏi xác nhận nhiều dòng | `p-confirmdialog` giữ xuống dòng (`white-space: pre-line`) | Cảnh báo khi kích hoạt là danh sách; các câu một đoạn của W4 không đổi |
| Chọn file nhập mã, lưu file mẫu | Hộp chọn file / tải về của trình duyệt | Không có hộp thoại file của máy |
| Xuất Excel mã | Báo "Đã xuất N mã ra Voucher_….xlsx" (tên file máy chủ đặt) | Trình duyệt tự lưu vào thư mục tải về |
| In phiếu voucher | PDF máy chủ, in qua hộp in của trình duyệt (`PdfPrinter`) | Như hoá đơn W1 |
| Bảng mã | Chọn nhiều bằng ô đánh dấu (cả trang), không Shift/Ctrl+bấm | Bảng web; giữ lựa chọn khi đổi trang thì bỏ để tránh nhầm |

### Còn cho W6

- `features/promotions/data/xlsx.ts` đọc / ghi xlsx đơn giản ở trình duyệt nếu màn hình W6 cần nhập file (ví dụ nhân viên); file lớn nên để máy chủ dựng như W0.
- `ob-event-list` (dòng thời gian nhãn màu + dòng phụ + chi tiết) và `ob-store-picker` (toàn chuỗi / chọn cửa hàng theo quyền) nằm trong `features/promotions/components`; cần dùng ở W6 (vai trò theo cửa hàng, lịch sử phiên) thì chuyển sang `shared/ui`.
- `splitServerErrors` (`features/promotions/data/field-errors.ts`) tách lỗi từng ô của máy chủ khỏi lỗi chung: ứng viên cho `shared/utils` khi W6 làm biểu mẫu nhân viên, vai trò.
- Màn hình Ca thu ngân, Kết toán ngày, Đối soát… vẫn là trang "đang chuyển" (W6).

## 17. W6 đã làm (22/12/2026): Nhân viên, ca, quỹ, đối soát trên web

### Server

- Không đổi API, không migration, không đổi test máy chủ. Web dùng đúng các API máy quầy đang dùng: `/api/cash-sessions` (+ `/{id}`, `/{id}/close`, `/{id}/explanation`, `/{id}/review`, `/{id}/pdf`), `/api/day-closes` (+ `/preview`, `/{id}`, `/{id}/pdf`), `/api/registers` (+ `/{id}`), `/api/cash-settings/{storeId}`, `/api/payment-transactions` (+ `/{id}`, `/recheck`, `/gateway-refund`, `/resolve`), `/api/legacy/cash-counts`, `/api/legacy/accounting-vouchers`, `/api/employees` (+ `/{id}`, `/{id}/access`, `/{id}/reset-password`, xuất Excel qua `TableExporter`), `/api/roles`, `/api/access-audit`, `/api/sessions` (+ `/{id}/end`), `/api/stores`. `openapi.json` và client orval không đổi.

### Web

- Hai thư mục tính năng nạp lười (đã có trong danh sách tách biệt của ESLint): `features/cash/` (**Ca thu ngân** `/cash/sessions`, **Kết toán ngày** `/cash/day-close`, **Quầy thu ngân** `/cash/registers`, **Đối soát thanh toán** `/cash/payments`, **Phiếu hệ thống cũ** `/cash/legacy`) và `features/staff/` (**Quản lí nhân viên** `/staff/employees`, **Vai trò và quyền** `/staff/roles`, **Phiên đăng nhập** `/staff/sessions`). `DONE_PHASES` có W6.
- Chữ, quy tắc, luồng chép từ JavaFX (`CashSessionsView`, `CashRules`, `DayCloseView`, `DayCloseDialog`, `RegistersView`, `PaymentTransactionsView`, `LegacyCashView`, `EmployeesView`, `EmployeeForm`, `EmployeeRules`, `PasswordDialog`, `AccessEditor`, `AccessMath`, `AccessErrors`, `EffectiveGrid`, `RolesView`, `PermissionMatrix`, `AuditView`, `LoginSessionsView`):
  - Ca thu ngân: lọc cửa hàng, trạng thái (*Chờ quản lý xác nhận* là `pendingReview`), ngày; cột chênh lệch tô màu, cột *Xử lí*; ngăn chi tiết (đếm mù khi đang mở, tiền đầu ca kèm "ca trước để lại", các bước mở / nộp / kết với số tờ, người, ghi chú; giải trình; xác nhận); **Giải trình chênh lệch**, **Xác nhận chênh lệch** (`ob-note-dialog`), **Kết ca** / **Kết ca hộ**, **In phiếu**.
  - Kết toán ngày: danh sách phiếu, ngăn chi tiết (tiền phải nộp, chênh lệch các ca, lệch POS, các ca), **Xem số liệu ngày** (`CASH_VIEW`) và **Kết toán ngày** (`CASH_MANAGE`): chọn cửa hàng, ngày, số liệu đọc lại mỗi lần đổi (bỏ kết quả cũ), câu chặn từng ca, tổng tiền máy POS và lệch tính ngay, hỏi **Chốt sổ**, hỏi **In phiếu** (PDF máy chủ), rồi mở phiếu.
  - Quầy thu ngân: chọn cửa hàng, bảng quầy (ca đang mở), **Thêm quầy** / **Sửa quầy**, cài đặt quỹ (tiền lẻ đầu ca, ngưỡng chênh lệch).
  - Đối soát thanh toán: lọc cổng, trạng thái, cửa hàng, ngày tạo, *Cần xử lí*; ngăn chi tiết (số tiền, cổng đã nhận, đã hoàn, vấn đề và lời khuyên, xác nhận tay, đã xử lí, các lần hoàn, nhật ký cổng); **Hỏi lại cổng**, **Hoàn qua MoMo**, **Đánh dấu đã xử lí** (`PAYMENT_RECONCILE`).
  - Nhân viên: danh sách (chữ viết tắt, trạng thái mặc định *Đang làm việc*, cửa hàng), **Xuất Excel**; ngăn chi tiết ba thẻ Thông tin / Phân quyền (vai trò, quyền lẻ, bảng quyền thực tế theo cửa hàng `ob-effective-grid`, "Chỉ hiện quyền đang có") / Nhật ký (`ROLE_MANAGE`); **Thêm nhân viên** / **Sửa hồ sơ** (kiểm từng ô như `EmployeeRules`, lỗi từng ô của máy chủ qua `splitServerErrors`), **Phân quyền** (`ob-access-editor`: thêm vai trò / quyền lẻ theo phạm vi, xem trước quyền thực tế, hỏi trước khi bỏ thay đổi), **Đặt lại mật khẩu**, **Cho thôi việc** / **Cho làm việc lại**; mật khẩu tạm trong `ob-password-dialog`.
  - Vai trò và quyền: danh sách vai trò (số quyền, số phân công, dấu chưa lưu), bảng quyền theo nhóm có ô tìm không dấu, ô chọn cả nhóm (báo số quyền bỏ qua), ô khoá (Quản trị, chỉ xem, quyền chưa có ở mọi cửa hàng), cột phạm vi; **Lưu thay đổi** lần lượt từng vai trò, dừng ở vai trò bị từ chối và báo vai trò đã lưu; **Bỏ thay đổi**, **Tải lại** hỏi trước; **Thêm vai trò** (chép quyền), **Sửa tên**, **Xoá**; thẻ **Nhật ký phân quyền** (lọc mã nhân viên, hành động, thời gian).
  - Phiên đăng nhập: lọc mã nhân viên, cửa hàng, *Đang đăng nhập*, ngày; ngăn chi tiết; **Đăng xuất từ xa** (không cho phiên của chính mình).
- Quyền chỉ qua `*obCan` / `canAt` / `canAnywhere`, không theo tên vai trò. Kết ca hộ, xác nhận chênh lệch, sửa quầy, cài đặt `CASH_MANAGE` tại cửa hàng của ca / quầy; giải trình: người trong ca hoặc `CASH_MANAGE`; người mở ca không tự xác nhận. Sửa hồ sơ, đặt lại mật khẩu, cho thôi việc `EMPLOYEE_MANAGE` tại cửa hàng của nhân viên, không cho chính mình (trừ sửa hồ sơ, cửa hàng gốc bị khoá); **Phân quyền** `ACCESS_ASSIGN`, khoá với chính mình. Bảng vai trò chỉ thêm được quyền mình có ở mọi cửa hàng (`Access.holdsAt` mới, như `AccessMath.holdsEverywhere`); `PermissionMatrix` đọc quyền sửa vai trò mỗi lần nên mất `ROLE_MANAGE` thì bảng thành chỉ xem ngay. Máy chủ vẫn kiểm mọi thứ; lỗi chốt chặn (`SELF_ACCESS_CHANGE`, `EMPLOYEE_OUTRANKS`, `PERMISSION_NOT_HELD`, `LAST_ADMIN`, `ADMIN_ROLE_LOCKED`, `ROLE_IN_USE`) hiện kèm câu gợi ý của `AccessErrors`.
- Bảo mật: mật khẩu tạm (thêm nhân viên, đặt lại) chỉ nằm trong signal của trang tới khi bấm **Đã giao mật khẩu** (hộp không đóng bằng `Esc` hay nút X), không vào store, không ghi log; các ô mật khẩu đồng kiểm dùng lại hộp của W1. Không hiện mã băm mật khẩu (API không trả). Lưu vai trò xong gọi `AuthService.reload()` để menu, nút của chính mình đúng ngay; phiên bị đăng xuất từ xa nhận 401 ở lần gọi sau và về trang đăng nhập (`AuthService.expire`).
- Dùng chung: chuyển `ob-event-list` sang `shared/ui/event-list.ts`, `splitServerErrors` sang `shared/utils/field-errors.ts`, `StoresList` (từ `features/inventory`) sang `shared/utils/stores-list.ts`; mới `ob-note-dialog` (`shared/ui/note-dialog.ts`), `core/access/permission-catalog.ts` (tên, nhóm, phạm vi của từng quyền theo `Permission` của Java; test so với `openapi.json`), `ob-doc-filters` có `[dates]`. `CashRegisterStore` có `target` / `closing()` / `closingMine()` / `showCloseFor(ca)` để kết ca hộ bằng hộp kết ca của khung; tiền lẻ mặc định lấy theo cửa hàng của ca. CSS thêm `ob-avatar` (chữ viết tắt).
- Phím tắt: danh sách như W2–W5 (`Ctrl+F`, `Alt+Shift+R`, `Enter`, `Esc`); Quầy thu ngân và Vai trò và quyền (không phải danh sách) cũng nhận `Alt+Shift+R` tải lại.
- Test: Vitest 310 (thêm 34: tên quyền so với `openapi.json`, `AccessMath`, `AccessDraft`, `PermissionMatrix`, lọc quyền không dấu, kiểm hồ sơ nhân viên, phiên đăng nhập, `CashRules`, câu kết toán, đối soát, `CashRegisterStore.showCloseFor`, `CashSessionsStore`, `DayCloseStore`, `PaymentsStore`, `EmployeesStore` (mật khẩu tạm không nằm trong store), `RolesStore` (lưu lần lượt, dừng khi bị từ chối, đọc lại quyền của mình), `LoginSessionsStore`); Playwright 37 (thêm 9 ở `e2e/shifts.spec.ts`, `e2e/staff.spec.ts`, xem [phat-trien.md](phat-trien.md#ứng-dụng-web-omega-book-web)). `e2e/login-shell.spec.ts` lấy Doanh thu (W7) làm ví dụ trang đang chuyển.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Kết ca hộ | Dùng hộp kết ca của thanh ca (`CashRegisterStore.showCloseFor`), đóng ngăn chi tiết trước | Một hộp kết ca duy nhất (đếm mù, đồng kiểm, kết quả, giải trình, in phiếu) như W1 |
| Xác nhận tay giao dịch QR | Vẫn ở bảng thanh toán của Bán hàng (W1); đối soát chỉ xem, hỏi lại cổng, hoàn, đánh dấu đã xử lí | Như máy quầy: `PaymentTransactionsView` không có xác nhận tay |
| Lỗi chốt chặn ở thao tác nhân viên | Thông báo lỗi (toast) kèm câu gợi ý; hộp Phân quyền, Vai trò hiện ngay trong hộp | Máy quầy dùng hộp cảnh báo; web dùng thông báo như các màn hình trước |
| Vai trò Quản trị / vai trò còn phân công | Bấm Sửa tên, Xoá hiện thông báo (không mở hộp) | Như trên |
| Kết toán xong | Hỏi in phiếu trước rồi mới mở ngăn chi tiết phiếu | Ngăn chi tiết đè lên hộp hỏi |
| Ngày làm việc | Ô `type="date"` của trình duyệt | Không có DatePicker như JavaFX |
| Xuất Excel nhân viên | `TableExporter` (bảng đang lọc, mọi trang) như W4 | Không có API xuất riêng |

### Còn cho W7

- Báo cáo (W7) có thể dùng `ob-money-box`, `ob-stat-row`, `ob-mini-table` và `ob-date-range-filter`; danh sách cửa hàng theo quyền: `StoreScope.choices(quyền, StoresList)` (`shared/utils/stores-list.ts`).
- `ob-store-picker` (toàn chuỗi / chọn nhiều cửa hàng) vẫn ở `features/promotions/components` (W6 không cần); chuyển sang `shared/ui` nếu báo cáo cần chọn nhiều cửa hàng.
- Ngăn chi tiết PrimeNG đôi khi không đóng bằng `Esc` sau khi mở hộp thoại / bấm thẻ bên trong (so z-index của PrimeNG); test e2e của nhân viên đóng bằng nút X. Nếu W7 gặp lại, xem `bindDocumentEscapeListener` của `p-drawer`.
- Màn hình Thống kê (Doanh thu, Hàng hoá, …) và Quản trị (Cửa hàng, Cài đặt) vẫn là trang "đang chuyển" (W7, W8).

## 18. W7 đã làm (22/12/2026): Thống kê trên web

### Server

- Không đổi API, không migration, không đổi test máy chủ, không đổi Java. Web dùng đúng các API máy quầy đang dùng: `/api/reports/sales`, `/products`, `/slow-movers`, `/promotions`, `/vouchers`, `/customers`, `/employees`, `/documents`; chi tiết chứng từ `/api/bills/{id}`, `/api/returns/{id}`; Excel `/api/exports/report` (`ReportExcel` dựng file từ số liệu gửi lên, như máy quầy); chỉ số trang chủ `/api/cash-sessions`, `/api/stock/levels`, `/api/returns`. `openapi.json` và client orval không đổi.

### Web

- Thư mục `features/reports/` (đã có trong danh sách tách biệt của ESLint), nạp lười: **Thống kê doanh thu** `/reports/sales`, **Thống kê hàng hoá** `/reports/products`, **Thống kê khuyến mãi** `/reports/promotions`, **Thống kê voucher** `/reports/vouchers`, **Thống kê khách hàng** `/reports/customers`, **Thống kê nhân viên** `/reports/employees`. `DONE_PHASES` có W7. Trang chủ thay ô "Chỉ số hôm nay … từ W7" bằng các ô số thật (`features/home/data/home-figures.ts`, chép `HomeController.buildFigures`: doanh số, số hoá đơn hôm nay so với hôm qua, ca đang mở, hàng sắp hết ở cửa hàng gốc hoặc cửa hàng đầu tiên được xem tồn, đổi trả chờ duyệt; mỗi ô theo quyền, ô hỏng ghi "—" / "Không tải được").
- Chữ, chỉ số, bộ lọc, cột, ghi chú, câu trống, tên file và các trang tính Excel chép từ JavaFX (`ReportPage`, `ReportFilterBar`, `ReportParts`, `ReportColumn`, `ReportTable`, `ReportTile`, `ReportChart`, `ChartPoint`, `SalesReportView`, `SalesData`, `DocumentsDialog`, `ProductReportView`, `PromotionReportView`, `VoucherReportView`, `CampaignData`, `CustomerReportView`, `CustomerData`, `EmployeeReportView`) và client-core (`ReportFilter`, `ReportPeriod`, `ProductGroups`, `SummarySheet`, `ReportText`, `ReportFormat`, `ReportDelta`):
  - Khung chung (`ob-report-frame`): **Làm mới** (tính lại kỳ chọn nhanh theo hôm nay), **Xuất Excel** (khoá khi đang tải / chưa có số liệu), thanh lọc (cửa hàng có `REPORT_VIEW` + *Tất cả cửa hàng được xem*; không tải được danh sách thì dùng mã cửa hàng của quyền; kỳ chọn nhanh, hai ngày, *So sánh* ở Doanh thu và Khách hàng), dòng trạng thái (phạm vi số liệu máy chủ trả, lỗi của kỳ), thông báo kỳ không có số liệu, trạng thái lỗi *Không tải được số liệu* có **Thử lại** (xoá số liệu cũ, không để nửa cũ nửa mới); chỉ kết quả của lần tải mới nhất được hiện.
  - Doanh thu: 6 ô số có so sánh, cảnh báo doanh thu chưa có giá vốn, biểu đồ cột theo ngày / tuần / tháng (cột kỳ so sánh, "Không có ngày tương ứng"), *Nhóm theo* tự chọn theo độ dài kỳ; thẻ Theo thời gian (mở dòng → chứng từ), Theo cửa hàng (khi nhiều cửa hàng), Thuế GTGT, Thanh toán (biểu đồ tròn + 9 khoản); Excel: Tổng quan (ô `{value, format}`), Theo thời gian, Theo cửa hàng, Thuế GTGT, Thanh toán.
  - Cửa sổ chứng từ (`ob-documents-dialog`, `ReportDocumentsStore`): danh sách sắp được, chi tiết hoá đơn / đơn đổi trả của dòng chọn sau cùng, cảnh báo danh sách bị cắt, Excel `ChungTu_<từ>_<đến>.xlsx`.
  - Hàng hoá: lọc trên máy (tìm, loại, thể loại, loại VPP, NXB, thương hiệu; ô của loại kia bị khoá), Theo sản phẩm / Theo nhóm (4 cách nhóm, 3 chỉ số, biểu đồ 15 nhóm), Hàng chậm bán (tải khi mở thẻ, đánh dấu cũ khi đổi bộ lọc, Excel riêng `HangChamBan_<n>ngay_<từ ngày>.xlsx`).
  - Khuyến mãi, voucher: hoá đơn có / không có, biểu đồ tròn, 10 chương trình / đợt giảm nhiều nhất, tiền voucher theo thuế suất, bảng từng chương trình / đợt.
  - Khách hàng: 6 ô số (tỉ lệ so bằng điểm %), theo hạng (thứ tự hạng, không rõ cuối), giới tính × tuổi (đủ mọi nhóm, "Không rõ"; thanh xếp chồng theo số khách / doanh thu), khách mua nhiều nhất (số điện thoại máy chủ đã che).
  - Nhân viên: người bán theo tên (không xếp hạng), ca thu ngân chỉ khi máy chủ trả (`CASH_VIEW`).
- Quyền chỉ qua route (`REPORT_VIEW` của menu) và `canAt` / `canAnywhere` (ô chọn cửa hàng, ô trang chủ). Cột giá vốn / lợi nhuận theo `header.profitVisible` của máy chủ (có `REPORT_PROFIT_VIEW` ở mọi cửa hàng đang xem), ẩn hẳn cả trong Excel; số điện thoại khách đã che từ máy chủ.
- Biểu đồ: **chart.js 4** (MIT, nhỏ, còn bảo trì, không phụ thuộc Angular), nạp lười bằng `import('./chart-setup')` khi vẽ lần đầu: gói đầu 927,7 kB (dưới ngưỡng cảnh báo 950 kB), chart.js nằm ở chunk `chart-setup` (~183 kB chưa nén). Chỉ đăng ký cột, tròn, hai trục, chú thích, tooltip; tắt hình động; màu lấy từ `--ob-accent`, `--ob-chart-compare`, `--ob-chart-1..6` lúc vẽ, vẽ lại khi `ThemeService.dark()` đổi. Trợ năng: `canvas role="img"` có câu tóm tắt (`chartSummary`), nút **Bảng số liệu** (`aria-expanded`) mở bảng các giá trị; ở Doanh thu, mỗi ngày trong bảng là nút mở chứng từ (bàn phím, trình đọc màn hình dùng được thay cho bấm cột). CSP không đổi (chart.js chỉ đặt style qua CSSOM, không chèn `<style>`).
- Bảng số liệu `ob-report-table` tự viết (không dùng `p-table`): tiêu đề cột là nút sắp (tăng / giảm / bỏ, cột số bấm lần đầu là giảm dần) có `aria-sort`, dòng *Tổng* ở `tfoot` luôn cuối, dòng mở được bằng bấm / `Enter`. Thứ tự sắp nằm trong store để Excel ghi đúng thứ tự đang xem.
- Dùng chung: `ReportExporter` (`shared/utils/table-export.ts`, `/api/exports/report`), `shared/utils/return-labels.ts` (nhãn, màu đơn đổi trả, `customerText`, `decidedText`; chuyển từ `features/orders/data/order-text.ts`, file đó xuất lại). CSS thêm `ob-report-tiles`, `ob-tile*`, `ob-delta*`, `ob-period*`, `ob-report-*`, `ob-sort` (trong `styles/app.css`, không tốn ngân sách style thành phần).
- Phím tắt: `Alt+Shift+R` (*Tải lại*, thay F5 của máy quầy) ở mọi màn hình thống kê; `Esc` đóng cửa sổ chứng từ.
- Test: Vitest 347 (thêm 37: kỳ chọn nhanh qua đầu năm / năm nhuận, số ngày, cách nhóm, lỗi kỳ, `ReportFilters`, định dạng tiền rút gọn, % và điểm %, câu phạm vi, nhãn ngày / tuần / tháng, cột / sắp xếp / bảng Excel, `SalesData` (ghép kỳ so sánh, biểu đồ, ô số, thanh toán, trang Tổng quan), `ProductGroups`, khuyến mãi / voucher, khách hàng / nhân viên, các store với `HttpTestingController` (bỏ kết quả muộn, lỗi xoá số liệu, Excel, chứng từ chọn sau cùng, hàng chậm bán tải lười, không có ca thu ngân), `HomeFigures`); Playwright 41 (thêm 3 ở `e2e/reports.spec.ts`, 1 ở `e2e/login-shell.spec.ts`; xem [phat-trien.md](phat-trien.md#ứng-dụng-web-omega-book-web)). `e2e/login-shell.spec.ts` lấy Cửa hàng (W8, `ADMIN`) làm ví dụ trang đang chuyển.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Báo cáo tồn kho / giá trị tồn | Không có màn hình riêng: giá trị tồn ở thẻ *Hàng chậm bán* của Thống kê hàng hoá, Nhập – xuất – tồn đã làm ở W4 | Máy quầy JavaFX cũng chỉ có sáu màn hình thống kê |
| Đóng cửa sổ chứng từ bằng `Esc` | Thêm nghe `keydown.escape` của document trong `ob-documents-dialog` | `p-dialog` chỉ đóng khi nằm trên cùng theo z-index; thông báo nổi "Đã xuất…" nằm trên nó (cùng hiện tượng `p-drawer` ở W6) |
| Ô chọn nhiều cửa hàng | Không cần: thống kê chọn một cửa hàng hoặc tất cả như máy quầy; `ob-store-picker` vẫn ở `features/promotions` | Như `ReportFilterBar` |
| Ngày của kỳ | Ô `type="date"` của trình duyệt | Không có DatePicker như JavaFX |
| Bảng số liệu | Bảng tự viết thay `p-table` | Cần dòng tổng cố định cuối, sắp ba trạng thái theo store, tiêu đề cột là nút có `aria-sort` |
| Tooltip cột | Chú thích của chart.js (nhiều dòng) | Như `ChartPoint.tooltip` |

### Còn cho W8

- Quản trị hệ thống (Cửa hàng, Cài đặt hệ thống, Thông tin doanh nghiệp, Phiên bản máy quầy) là các trang "đang chuyển" còn lại (`STORE_MANAGE`, `SYSTEM_SETTINGS`, `CLIENT_RELEASE_MANAGE`, chỉ `ADMIN` của dữ liệu test có).
- Thêm cửa hàng mới thì danh sách cửa hàng của thống kê (`StoresList`) đọc lại khi mở màn hình; không cần sửa gì ở `features/reports`.
- `chart.js` đã có sẵn (chunk `chart-setup`) nếu W8 cần biểu đồ; `ob-report-chart` nằm trong `features/reports/components` — chuyển sang `shared/ui` nếu tính năng khác dùng.
- Hộp thoại / ngăn PrimeNG không đóng bằng `Esc` khi có thông báo nổi ở trên: nghe `document:keydown.escape` như `ob-documents-dialog` nếu cần.

## 19. W8 đã làm (22/12/2026): Quản trị hệ thống trên web, hết trang "đang chuyển"

### Server

- Không đổi API, không migration, không đổi mã chạy thật (`src/main`). Web dùng đúng các API máy quầy đang dùng: `/api/admin/stores` (+ `/{id}`, `/history`, `/deactivation`, `/status`), `/api/admin/settings` (+ `/history`), `/api/company`, `/api/admin/client-releases` (+ `/policy`, `/usage`, `/history`, `/minimum/{platform}`, `/{id}/publish`, `/withdraw`, tải gói multipart). `openapi.json` và client orval không đổi.
- Chỉ thêm ở phần test (`src/test`): `E2eReleaseBundles` (cặp khoá Ed25519 sinh mỗi lần chạy, dựng gói phát hành đã ký có bản kê, `lib/omega-book-common.jar`; đọc chữ của PDF bằng iText 5) và trong `E2eServer`: cấu hình `omega.client-updates.public-key` bằng khoá công khai đó, cổng điều khiển thêm `GET /release-bundle?version=&platform=` (trả gói `.zip`) và `POST /pdf-text` (thân là PDF, trả chữ). Máy chủ thật không có các đường này.

### Web

- `features/admin/` có đủ năm màn hình của nhóm Quản trị hệ thống (`admin.routes.ts`): **Cửa hàng** `/admin/stores`, **Máy quầy web** `/admin/devices` (từ W0), **Cài đặt hệ thống** `/admin/settings`, **Thông tin doanh nghiệp** `/admin/company`, **Phiên bản máy quầy** `/admin/releases`. Chữ, quy tắc, câu hỏi lại chép từ `StoresView`, `StoreForm`, `SystemSettingsView`, `CompanyInfoView`, `ClientReleasesView` (và `ClientVersion` của common, `Letterhead` của omega-book-documents):
  - Cửa hàng (`STORE_MANAGE`): danh sách lọc trên máy (mã, tên, địa chỉ; trạng thái), ngăn chi tiết (quầy đang dùng / tổng, ca đang mở, nhân viên, thông tin, nhật ký), thêm (mã để trống thì máy chủ cấp, báo mã quầy đầu tiên `<mã>-Q1`), sửa (không đổi mã), **Ngừng hoạt động**: máy chủ xem trước việc còn dở (ca chưa kết, ngày chưa kết toán, phiếu chuyển đang đi, đơn đặt chưa xong, kiểm kê mở, đổi trả chờ) → hộp báo chỉ có nút *Đóng* kèm cách xử lí từng việc; không còn việc dở thì hỏi lại kèm ảnh hưởng (số quầy, nhân viên mất đăng nhập); **Cho hoạt động lại**. `ask()` thêm `notice: true` (một nút, như `Dialogs.warning`).
  - Cài đặt hệ thống (`SYSTEM_SETTINGS`, không có quyền thì chỉ xem): các tham số theo nhóm, đơn vị, gợi ý "Từ … đến … · Mặc định …", kiểm giới hạn dưới ô, *Dùng mặc định*, "Đổi lần cuối … bởi …", hỏi lại danh sách "• tên: cũ → mới" trước khi lưu, lỗi theo tham số của máy chủ hiện dưới ô; thẻ *Lịch sử thay đổi* (phân trang 50).
  - Thông tin doanh nghiệp (`SYSTEM_SETTINGS`): biểu mẫu, kiểm mã số thuế / hotline / website, bản xem trước đầu và cuối hoá đơn theo từng phím gõ, dòng trạng thái *Đã lưu / Có thay đổi chưa lưu*; ô trống gửi `null` (máy chủ dùng mặc định, không in dòng đó).
  - Phiên bản máy quầy (`CLIENT_RELEASE_MANAGE`): dòng khoá công khai, **Tải gói phát hành lên** (chỉ `.zip`, không quá giới hạn của máy chủ; máy chủ kiểm bản kê, SHA-256, chữ ký), thẻ *Bản phát hành* (chi tiết, kết quả kiểm, **Phát hành / Phát hành lại**, **Thu hồi** có lí do, **Xoá bản nháp** khi chưa từng phát hành, bản kê, ghi chú, file), thẻ *Nền tảng và máy quầy* (bản mới nhất, **Đặt phiên bản tối thiểu**: kiểm trên máy theo `ClientVersion`, không cao hơn bản mới nhất, để trống là bỏ giới hạn; máy đang đăng nhập theo ứng dụng / nền tảng / phiên bản, máy không gửi tên ứng dụng ghi *Không rõ (bản cũ)*), thẻ *Nhật ký*.
- Trang **Giao diện** `/appearance` (`features/settings/`, thêm vào danh sách tách biệt của ESLint; ai đăng nhập cũng mở được: menu tài khoản › *Giao diện*, hoặc tìm nhanh "Giao diện: màu, sáng/tối"), chép `AppearancePage`: chế độ sáng / tối, *Hiệu ứng chuyển động* (tắt thì lớp `ob-reduce-motion` rút thời gian hiệu ứng về gần 0), bốn mẫu màu của `ThemePreset` (Mặc định, Ấm, Xanh dịu, Tối sâu — mẫu này chuyển sang tối), tám ô chọn màu của chế độ đang dùng (như `Token.editable()`), *Dùng màu mặc định* từng ô, kiểm tương phản WCAG AA tám cặp của `ThemeColors.CHECKS` (cùng câu báo), **Lưu**, **Bỏ thay đổi**, **Khôi phục mặc định**. `core/layout/theme-colors.ts` (bảng màu, mẫu, tương phản, biến CSS) và `ThemeService` (xem trước / lưu / bỏ, `localStorage` `omega.theme.colors`, `omega.motion`): màu tự chọn đặt lên `<html>` bằng `style.setProperty` (CSSOM, CSP không đổi), kèm biến PrimeNG theo cùng màu (`--p-primary-*`, `--p-content-background`, `--p-text-color`, …) để nút, ô nhập, bảng cũng đổi.
- Bỏ cơ chế trang "đang chuyển": xoá `shared/ui/coming-soon.ts`, `Phase` / `DONE_PHASES` / `isDone` và trường `phase` của `FEATURES`, nhãn `.ob-phase` trên menu, trường `phase` của bảng phím tắt (và ghi chú "từ W.." của bảng phím). `featureRoutes(area, pages)` bắt buộc đủ trang cho mọi màn hình của nhóm: thiếu hay thừa là lỗi ngay lúc nạp route (test ở `feature-routes.spec.ts`). Bỏ các ghi chú "(W1)… (W7)" còn trong mã; tìm nhanh (Ctrl+K) có thêm mục không phải màn hình (`COMMANDS`).
- Test: Vitest 370 (thêm 22: quy tắc cửa hàng / cài đặt / doanh nghiệp / phiên bản (`admin-logic.spec.ts`), các store với `HttpTestingController` (`admin-stores.spec.ts`: thêm cửa hàng rồi mở, ngừng hoạt động bị chặn / được, cài đặt chỉ gửi ô đổi và lỗi theo ô, không quyền thì chỉ xem, doanh nghiệp gửi `null`, phiên bản tối thiểu kiểm trên máy, gói không phải `.zip`), `theme-colors.spec.ts` (mẫu đều đạt AA, câu báo, đọc màu đã lưu, biến PrimeNG), `featureRoutes` thiếu / thừa trang); Playwright 46 (`e2e/system-admin.spec.ts` 5 test, `e2e/login-shell.spec.ts` thay ví dụ trang đang chuyển bằng: `ADMIN` bấm mọi mục của menu, mỗi mục mở trang thật, không có nhãn giai đoạn, không "Không tìm thấy trang"). Xem [phat-trien.md](phat-trien.md#test-đầu-cuối-playwright).

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Tìm cửa hàng | Không phân biệt dấu (như các ô tìm khác của web) | JavaFX so chữ thường có dấu |
| Ứng dụng của máy đang đăng nhập | Thêm tên *Web (trình duyệt)* (`web`) bên cạnh JavaFX, *Swing (bản cũ)*, *Không rõ (bản cũ)* | JavaFX chưa biết bản web; bản web không bị phiên bản tối thiểu chặn |
| Màu của trang Giao diện | Lưu trên trình duyệt (`localStorage`), mỗi máy / trình duyệt một bộ | JavaFX ghi `~/.omegabook/theme.properties` của máy; bản triển khai muốn đổi màu chung vẫn ghi đè biến `--ob-*` bằng file CSS |
| Chọn màu | Ô `type="color"` của trình duyệt | Không có `ColorPicker` như JavaFX |
| Hiệu ứng chuyển động | Mặc định theo `prefers-reduced-motion` của hệ điều hành | Như tuỳ chọn của JavaFX, có thêm mặc định của trình duyệt |
| Trang "đang chuyển" | Xoá hẳn, route bắt buộc đủ trang | W8 là giai đoạn chuyển màn hình cuối |
| Màn hình dev của JavaFX (`GalleryPage`, `DemoListView`) | Không chuyển | Chỉ để xem thử thành phần khi phát triển JavaFX |
| Đổi mật khẩu, nhật ký | Đổi mật khẩu đã có ở trang đăng nhập (W0); nhật ký nằm trong từng màn hình (cửa hàng, cài đặt, phiên bản, phân quyền) | JavaFX cũng không có màn hình riêng |
| `Esc` ngay sau khi bấm nút của hộp hỏi lại | Test e2e chờ hộp đóng hẳn rồi mới `Esc` (`expect(page.locator('.p-confirmdialog')).toHaveCount(0)`) | `p-confirmdialog` của PrimeNG (22, và 21 với hiệu ứng đóng 300 ms) còn bắt `Esc` trong lúc đóng và báo lỗi "object unsubscribed" ra console (không ảnh hưởng thao tác) |

### Còn cho W9

- **JavaFX / Swing**: bản web đã đủ mọi màn hình của JavaFX (trừ màn hình dev). Quyết định giữ JavaFX (máy quầy cần in nhiệt, ngăn kéo, chạy ngoại tuyến?) hay bỏ cả hai; nếu bỏ: gỡ module `omega-book-client-fx`, `omega-book-client` (Swing), `omega-book-client-core`, launcher, `ClientRelease*` / Phiên bản máy quầy, header phiên bản tối thiểu, test liên quan; giữ `omega-book-common` cho máy chủ. Nếu giữ: hai bản giao diện phải sửa song song (chữ, quy tắc đang chép tay ở `*-rules.ts`).
- **Đăng nhập bằng cookie HttpOnly** thay token trong `sessionStorage` (XSS đọc được token trong thời hạn của nó): cookie `SameSite=Strict` + chống CSRF (header tuỳ chỉnh hoặc token đôi), làm mới phiên, đăng xuất xoá cookie; JavaFX / Swing vẫn dùng Bearer nếu còn giữ.
- **In im lặng / máy in nhiệt**: hiện in PDF qua hộp thoại của trình duyệt (`--kiosk-printing` của Chrome in thẳng máy mặc định). Cân nhắc khổ giấy 80 mm cho hoá đơn, hoặc một tác tử in cục bộ (WebUSB / WebSerial / ứng dụng nhỏ) nếu cửa hàng cần ESC/POS.
- **Mở ngăn kéo tiền** khi thu tiền mặt (lệnh ESC/POS qua máy in nhiệt; trình duyệt không tự làm được).
- **Màn hình phụ cho khách** (tổng tiền, mã QR PayOS / MoMo) — cửa sổ thứ hai (`window.open` + `BroadcastChannel`) hoặc thiết bị riêng.
- Màu chung cho cả bản triển khai từ trang Giao diện (lưu ở máy chủ) nếu cần; hiện chỉ theo trình duyệt.
- PrimeNG: `p-confirmdialog` báo lỗi console khi `Esc` lúc đang đóng; `p-drawer` / `p-dialog` không đóng bằng `Esc` khi có thông báo nổi ở trên (W6, W7) — xem lại khi nâng PrimeNG.
- Giấy phép iText 5 (AGPL) cho PDF ở máy chủ: đổi sang OpenPDF nếu phân phối máy chủ cho bên khác (mục 11).
- ~~CI: repo chưa có file CI; các lệnh đã sẵn (mục 11).~~ Đã làm (25/12/2026): `.github/workflows/ci.yml` (Java `mvn -B verify`, web lint / test / build / `api:check`, e2e Playwright), xem `docs/phat-trien.md` mục CI.
- Ngân sách gói đầu: ~930 kB (ngưỡng cảnh báo 950 kB); thêm thư viện vào gói đầu thì nạp lười.

## 20. W9a: Đăng nhập web bằng cookie HttpOnly

Quyết định (23/12/2026): **giữ JavaFX** (và Swing) như hiện tại; từ nay chức năng mới chỉ làm trên web. Vì vậy máy quầy JavaFX, Swing và `omega-book-client-core` **không đổi**: vẫn nhận token trong thân đăng nhập và gửi `Authorization: Bearer`. Chỉ bản web chuyển sang cookie.

### Server

- **Đăng nhập web** (`POST /api/auth/login` có `X-Omega-Client-App: web`): máy chủ đặt cookie `OMEGA_SESSION` = JWT (HttpOnly, SameSite=Strict, `Path=/api`, `Max-Age` bằng hạn token 12 giờ, Secure theo cấu hình) và cookie đọc được `OMEGA_SIGNED_IN=1` (`Path=/`, cùng hạn, không bí mật: chỉ để trang biết có nên hỏi lại phiên). Thân trả về như cũ nhưng `accessToken` là `null`. Đăng nhập máy quầy không đổi, không có cookie nào.
- **Nguồn token** (`WebSessionTokenResolver`): có header `Authorization` thì chỉ dùng header (cookie bị bỏ qua; header sai là 401 và không xoá cookie). Không có `Authorization` mà có header bản web thì dùng cookie `OMEGA_SESSION`. Cookie gửi kèm yêu cầu không có header bản web bị bỏ qua (thẻ `<img>`, form, link từ trang khác không dùng được phiên). Cookie cũ gửi tới đăng nhập, đổi mật khẩu, `/api/auth/csrf` cũng bị bỏ qua (cookie hết hạn không làm hỏng việc đăng nhập lại).
- **CSRF** (`WebCsrf`): token đôi bằng `CookieCsrfTokenRepository` của Spring Security: cookie `XSRF-TOKEN` (đọc được, `Path=/`, SameSite=Strict, Secure theo cấu hình), header `X-XSRF-TOKEN`. Bắt buộc với POST/PUT/PATCH/DELETE không có `Authorization` mà có header bản web hoặc cookie phiên (kể cả đăng nhập, đăng xuất, đổi mật khẩu, đăng kí máy quầy). Thiếu / sai: 403 mã mới `CSRF_TOKEN_INVALID` (câu trả lời đặt sẵn cookie mới). Không cần: yêu cầu Bearer (JavaFX, Swing), `/api/payment-webhooks/**` (HMAC), GET/HEAD/OPTIONS. Mọi yêu cầu của bản web nhận cookie `XSRF-TOKEN` nếu chưa có; thêm `GET /api/auth/csrf` (công khai, 204) cho trang vừa mở chưa gọi gì.
- **Đăng xuất** xoá hai cookie (`Max-Age=0`). **401** cho yêu cầu bằng cookie (phiên đã đóng: đăng xuất, đăng xuất từ xa, đăng nhập ở máy khác, hết hạn, đặt lại mật khẩu, thôi việc) cũng xoá hai cookie. Thu hồi vẫn nhờ `OpenShiftTokenValidator` (token chỉ hợp lệ khi phiên còn mở), như Bearer.
- **Cấu hình**: `omega.security.web.cookie-secure` = `OMEGA_COOKIE_SECURE` (mặc định `true`; đọc `OMEGA_DEVICE_COOKIE_SECURE` khi không đặt). Cookie mã máy quầy (`omega.devices.cookie-secure`) mặc định theo cùng giá trị. `E2eServer` đặt `false`.
- OpenAPI: thêm cách xác thực `webSession` (cookie), mô tả của đăng nhập / đăng xuất, `GET /api/auth/csrf`, mã lỗi `CSRF_TOKEN_INVALID`; `openapi.json` và client orval sinh lại (chỉ `auth-controller.service.ts`, `apiErrorCode.ts` đổi). Không migration.
- Test: `WebCookieAuthIntegrationTest` (10 test: cookie và thân đăng nhập web, máy quầy không đổi, CSRF thiếu / sai / chỉ header khi đăng nhập, `/api/auth/csrf`, cookie chỉ nhận từ bản web, POST/PUT/DELETE thiếu / sai / đúng token, Bearer không cần CSRF và header thắng cookie, webhook không cần CSRF, đăng xuất xoá cookie và cookie cũ mất hiệu lực, đăng xuất từ xa / đăng nhập ở máy khác), `WebCookieInsecureIntegrationTest` (bốn cookie không `Secure` khi tắt). Test cũ đăng nhập kiểu web (`DeviceIntegrationTest`, `WebRegisterPaymentIntegrationTest`, `ClientReleaseIntegrationTest`) gửi thêm token CSRF; "token web bỏ header" lấy token từ cookie.

### Web

- Bỏ `core/auth/token-storage.ts`: **không còn token trong `sessionStorage` / bộ nhớ JavaScript**. `AuthService` chỉ giữ phiên (nhân viên, quyền); `isAuthenticated` = có phiên. `apiInterceptor` không gắn Bearer nữa, chỉ gắn header bản web (cho `/api` cùng nguồn).
- `restore()` (lúc mở trang, F5, thẻ mới): có cookie `OMEGA_SIGNED_IN` thì `GET /api/auth/me` bằng cookie; chưa có cookie `XSRF-TOKEN` thì `GET /api/auth/csrf`. Không có cookie báo đăng nhập thì không hỏi `/me` (trang đăng nhập không có lỗi 401 trong console).
- XSRF có sẵn của Angular (`withXsrfConfiguration({cookieName: 'XSRF-TOKEN', headerName: 'X-XSRF-TOKEN'})`) gắn header cho POST/PUT/PATCH/DELETE cùng nguồn (app cùng nguồn qua nginx và proxy của `ng serve`). `csrfRetryInterceptor` (trong cùng) gửi lại một lần khi máy chủ trả 403 `CSRF_TOKEN_INVALID` với cookie mới, không bật thông báo lần đầu.
- Đăng xuất: máy chủ xoá cookie, web xoá đơn đang lập (`omega.sales.*` của W1). 401: về đăng nhập, nhớ trang, giữ đơn (như cũ). Luồng "đang đăng nhập ở máy khác" → "Đăng nhập tại đây" không đổi.
- nginx, `proxy.conf.json`: không phải sửa (chuyển nguyên `Cookie` / `Set-Cookie`, cùng nguồn); thêm ghi chú. CSP không đổi.
- Test: Vitest (đăng nhập không lưu token, khôi phục theo cookie, không hỏi `/me` khi chưa đăng nhập, đăng xuất kèm `X-XSRF-TOKEN`, không Bearer, header CSRF chỉ cho yêu cầu đổi dữ liệu cùng nguồn, gửi lại một lần khi 403 CSRF); Playwright `e2e/login-shell.spec.ts` thêm một test: sau đăng nhập không có JWT trong `sessionStorage` / `localStorage`, `document.cookie` không thấy `OMEGA_SESSION`, cookie HttpOnly / SameSite=Strict / `Path=/api`, F5 và thẻ mới vẫn đăng nhập, `fetch` đổi dữ liệu không có token CSRF bị 403, đăng xuất rồi F5 về đăng nhập, bị đăng nhập ở máy khác (Bearer) thì F5 về đăng nhập và cookie bị xoá.

### Khác với kế hoạch / cần biết

| Việc | Cách làm | Lí do |
|---|---|---|
| Tên cookie (gợi ý `ob_session`) | `OMEGA_SESSION`, `OMEGA_SIGNED_IN` | Cùng kiểu với `OMEGA_DEVICE` đã có |
| Biết có phiên khi mở trang | Thêm cookie đọc được `OMEGA_SIGNED_IN` (không bí mật) | JavaScript không đọc được cookie HttpOnly; hỏi `/me` mỗi lần mở trang đăng nhập sẽ có 401 trong console (e2e kiểm không có lỗi console) |
| Cookie CSRF trước lần đăng nhập đầu | Thêm `GET /api/auth/csrf` (204) | Token CSRF của Spring Security chỉ tạo khi cần; trang đăng nhập mới mở chưa có yêu cầu nào |
| `csrf().spa()` | Bộ xử lí riêng cùng kiểu (token nguyên văn trong header) nhưng chỉ cho bản web | `spa()` đặt cookie `XSRF-TOKEN` cho mọi yêu cầu, cả JavaFX |
| Đọc cookie phiên trong Spring Security | Chỉ sau `CsrfFilter` (cổng `CookieAuthGate`) | Spring Security tự bỏ kiểm CSRF cho yêu cầu mà bộ đọc token tìm được token; đọc cookie sớm thì yêu cầu bằng cookie thoát kiểm tra CSRF |
| Phiên theo thẻ | Phiên dùng chung cho mọi thẻ của trình duyệt (cookie); đóng thẻ không còn đăng xuất | `sessionStorage` không còn giữ token; đóng trình duyệt vẫn còn phiên tới khi hết 12 giờ hoặc đăng xuất (máy dùng chung: đăng xuất khi rời máy) |
| Biến môi trường | `OMEGA_COOKIE_SECURE` mới, `OMEGA_DEVICE_COOKIE_SECURE` vẫn đọc được | Một cờ cho mọi cookie của bản web |

Bảo mật: lỗi XSS không còn đọc được token để dùng ở máy khác (vẫn gọi được API trong lúc trang đang mở, nên CSP chặt vẫn cần). CSRF có ba lớp: SameSite=Strict, header bản web bắt buộc (trang khác không gửi được header tuỳ chỉnh mà không qua CORS, máy chủ không bật CORS) và token đôi. Token đôi không gắn với phiên: trang khác cùng tên miền cha có thể ghi đè cookie `XSRF-TOKEN` (cookie tossing), nên đặt bản web ở tên miền riêng và chạy https (`Secure`). Cookie `__Host-` chưa dùng vì `OMEGA_SESSION` cần `Path=/api` và cờ `Secure` tắt được khi thử trên http.

### Còn lại

- Làm mới phiên trước khi hết 12 giờ (hiện hết hạn thì đăng nhập lại, như máy quầy).
- Gắn token CSRF với phiên (HMAC theo mã phiên) nếu phải chạy chung tên miền cha với trang khác.

## 21. W9b đã làm (23/12/2026): Đổi iText sang OpenPDF

Bỏ hẳn iText 5 (giấy phép AGPL; mục 11 và "Còn cho W9" của mục 19 ghi lại việc này) để phân phối máy chủ, máy quầy cho bên khác không vướng AGPL. Chứng từ in ra giữ nguyên bố cục.

### Thư viện

| Việc | Trước | Giờ | Giấy phép |
|---|---|---|---|
| Dựng PDF (`omega-book-documents`) | `com.itextpdf:itextpdf` 5.5.13.3 | `com.github.librepdf:openpdf` 3.0.8 (gói `org.openpdf.text.*`; thuộc tính `openpdf.version`, `dependencyManagement` ở pom gốc) | LGPL 2.1 / MPL 2.0 |
| Mã QR thanh toán trên máy quầy JavaFX (`QrMatrix` của client-core) | bộ mã hoá QR chép từ ZXing nằm trong iText 5 | `com.google.zxing:core` 3.6.0 (thuộc tính `zxing.version`) | Apache 2.0 |
| Mã vạch Code 128 trên hoá đơn, tem, phiếu voucher | Barbecue (ảnh PNG) | giữ nguyên Barbecue, để vạch giống hệt bản cũ | BSD |
| Đọc chữ của PDF trong test (`PdfContent`, `DocumentIntegrationTest`, `POST /pdf-text` của E2eServer) | `PdfTextExtractor` của iText 5 | `org.openpdf.text.pdf.parser.PdfTextExtractor` (cùng jar OpenPDF, không thêm PDFBox) | |

- OpenPDF 4.x (mới nhất lúc làm) cần Java 25; dự án chạy Java 21 nên dùng dòng 3.x mới nhất (3.0.8, `Java-Version: 21` trong manifest).
- OpenPDF không có bộ mã hoá QR, nên thêm ZXing core (chỉ ở `omega-book-client-core`; `omega-book-documents` dùng nó ở phạm vi test để giải mã mã vạch trong PDF). Chuỗi chỉ có kí tự ASCII (VietQR, liên kết MoMo) mã hoá không khai báo bảng mã, nên không có khối ECI: ma trận trùng từng ô với bản iText cũ (đã so một chuỗi VietQR và một liên kết MoMo: cùng cỡ, cùng mặt nạ). Có kí tự ngoài ASCII (máy chủ không gửi loại này) mới khai báo UTF-8, ZXing thêm khối ECI nên khác bản cũ nhưng ứng dụng đọc đúng dấu hơn.
- Bộ đọc chữ của OpenPDF đọc đúng chữ có dấu (font nhúng có `ToUnicode`); khác iText 5 ở chỗ chèn dấu cách theo khoảng hở giữa các chữ (có chỗ thành hai dấu cách, dòng bắt đầu bằng dấu cách) và không tách chữ của các ô cạnh nhau trong bảng, nên các hàm đọc chữ trong test gộp khoảng trắng trước khi so. Không cần PDFBox.
- `mvn dependency:tree` của mọi module không còn `itext`.

### Mã

- Mọi lớp của `omega-book-documents` (`BillPdf`, `ReturnPdf`, `CashPdf` cho phiếu kết ca và kết toán ngày, `BarcodeSheetPdf`, `VoucherSheetPdf`, `PdfFonts`) đổi gói `com.itextpdf.text` → `org.openpdf.text`; tên lớp, hàm công khai giữ nguyên, nên `*Writer` của client-core, `Downloads` của máy chủ chỉ đổi dòng import. `DocumentException` của OpenPDF là ngoại lệ không bắt buộc bắt; các chữ kí `throws ... DocumentException` để nguyên.
- Khác API cần bù: `BaseColor` → `java.awt.Color` (cùng giá trị màu); OpenPDF không có `LineSeparator(Font)` → `PdfFonts.separator(font)` tính như iText 5 (dày 1/15 cỡ chữ, thấp 1/3 cỡ chữ, rộng 100 %); `PdfWriter.setLanguage("VN")` → `PdfFonts.vietnamese(writer)` ghi `/Lang (VN)` vào catalog (`Document.setDocumentLanguage` của OpenPDF không ghi vào file).
- Phiếu voucher: OpenPDF đặt ảnh trong ô ngay dưới dòng chữ phía trên, iText 5 chừa thêm phần chân chữ (descent) của dòng đó → mã vạch có `spacingBefore` đúng bằng descent của font tiêu đề 15 pt. Các dòng điều kiện trước đây là đoạn con trong một đoạn `setLeading(8.5f)`: iText 5 giữ khoảng dòng riêng của đoạn con (10,5 pt), OpenPDF lấy 8,5 pt của đoạn ngoài → giờ thêm thẳng từng đoạn vào ô, khoảng dòng 10,5 pt như bản in cũ.
- Sửa một lỗi có từ bản cũ: ô phiếu voucher cao cố định, nên đợt có nhiều điều kiện (ví dụ 7 dòng điều kiện của máy chủ, cộng "Hạn dùng của mã") bị cắt mất các dòng cuối, kể cả câu bắt buộc "Không quy đổi thành tiền mặt, phần dư không hoàn lại". Giờ `VoucherSheetPdf` thử dàn nội dung trước (`ColumnText.go(true)`, không vẽ); không vừa thì in các dòng điều kiện sát hơn (khoảng dòng 8,5 pt, đúng con số mã cũ đặt nhưng iText 5 bỏ qua). Phiếu vừa ô thì in y như cũ.
- Đã so bố cục bản cũ (iText 5, commit d4fa6da) với bản mới cho hoá đơn (có / không voucher, dòng khuyến mãi, giá gạch), phiếu đổi hàng, phiếu kết ca, kết toán ngày, tem mã vạch, phiếu voucher 2 trang: vị trí, cỡ, font của từng dòng chữ, mọi nét kẻ / viền ô / nền ô, vị trí và cỡ ảnh mã vạch, khổ giấy, số trang, `/Lang` trùng khớp đến 0,1 pt (đọc bằng một công cụ ngoài repo, không vẽ ra ảnh). Khác còn lại: dòng `Producer` của file ghi OpenPDF, kích thước file nhỏ hơn 2–3 %.

### Test

- `omega-book-documents`: `PdfContent` (test) đọc chữ từng trang, khổ giấy, `/Lang`, font (phải là Arial Unicode MS nhúng, `Identity-H`, có `ToUnicode`) và giải mã mọi ảnh mã vạch trong PDF bằng ZXing. `BillPdfTest`, `ReturnPdfTest`, `CashPdfTest`, `BarcodeSheetPdfTest`, `VoucherSheetPdfTest`, `LetterheadPrintTest` kiểm chữ có dấu, số tiền, nhãn bảng, chữ kí, và mã vạch đúng số hoá đơn / mã sản phẩm / mã voucher đã chuẩn hoá (9 phiếu → 9 mã); phiếu có 7 điều kiện của máy chủ vẫn còn câu "Không quy đổi…" trên mọi phiếu.
- `omega-book-server`: `DocumentIntegrationTest` kiểm thêm tiêu đề, số tiền của hoá đơn, tiêu đề phiếu kết ca, dòng "Mã sản phẩm" của tem, tên đợt và câu "Không quy đổi thành tiền mặt…" của phiếu voucher; `E2eReleaseBundles.pdfText` (`POST /pdf-text` của e2e) dùng OpenPDF.
- `omega-book-client-core`: `QrMatrixTest` chạy với ZXing core không sửa.

### Kiểm bằng tay

In mỗi loại một lần (máy quầy JavaFX và web): hoá đơn tiền mặt có hàng khuyến mãi và voucher, phiếu đổi hàng có hoàn chuyển khoản, phiếu kết ca, phiếu kết toán ngày, trang tem mã vạch (quét thử một tem), phiếu voucher (quét thử một mã vào ô voucher); trên máy quầy JavaFX quét thử mã QR PayOS / MoMo bằng ứng dụng ngân hàng.

## 22. Lịch sử mua hàng của khách (chỉ web)

Chức năng mới đầu tiên chỉ có ở bản web (theo quyết định ở mục 10: JavaFX, Swing không thêm chức năng). Cách dùng ở `docs/huong-dan-su-dung.md` (mục Hàng hoá và khách hàng của bản web), API ở `docs/api.md` (mục Đơn bán, Đổi trả, Hoàn tiền).

### Máy chủ

- Gói mới `com.omegabook.server.customerhistory` (`CustomerHistoryController`, `CustomerHistoryService`), DTO ở `com.omegabook.common.dto.customerhistory` (`CustomerPurchaseSummaryDto`, `CustomerTopProductDto`, `CustomerBillDto`); đơn đổi trả dùng lại `ReturnOrderSummaryDto`. `ApiPaths`: `CUSTOMER_HISTORY_SUMMARY`, `CUSTOMER_BILLS`, `CUSTOMER_RETURNS` (hậu tố sau `/api/customers/{id}`).
- Ba API chỉ đọc: `GET /api/customers/{id}/history-summary` (tóm tắt, sản phẩm hay mua) và `/bills` cần `BILL_VIEW`; `/returns` cần `RETURN_VIEW` — cùng quyền, cùng phạm vi (mọi cửa hàng) với `/api/bills`, `/api/returns`. Cần API riêng vì `/api/bills?customer=` so mã khách **bắt đầu bằng** (KH1 khớp cả KH10…), không có cửa hàng / số sản phẩm của hoá đơn, và không có phép cộng nào cho tóm tắt; mọi phép cộng làm trong CSDL (JPQL), một trang hoá đơn thêm hai câu truy vấn (số lượng theo hoá đơn, số đơn đổi trả).
- Số điện thoại: các API này không trả số điện thoại (trang lấy từ `/api/customers/{id}` như màn hình Khách hàng); chỉ báo cáo Thống kê che giữa số.
- Test: `CustomerHistoryIntegrationTest` (chỉ hoá đơn đã thanh toán của đúng khách, không tính đơn tạm, khách vãng lai, khách khác; sản phẩm hay mua và thứ tự; hoá đơn mới nhất trước với số sản phẩm, cửa hàng, số đơn đổi trả; phân trang; lọc ngày; đơn đổi trả đang chờ / đã xác nhận, tiền hoàn; 400 / 404 / 401 / 403 theo quyền lẻ trừ `BILL_VIEW`, `RETURN_VIEW`).

### Web

- Route `/sales/customers/:id` (`features/sales/pages/customer-history-page.*`, thêm vào `sales.routes.ts` sau các route của `FEATURES`, `canMatch` theo `anyOf: BILL_VIEW, RETURN_VIEW`; vị trí trang vẫn là Bán hàng › Khách hàng). Store `CustomerHistoryStore` (`data/customer-history.store.ts`, ngrx signals, cấp ở trang); câu chữ, ô số thuần ở `data/customer-history.ts`.
- Ngăn kéo khách hàng (`/sales/customers`): khối **Mua hàng** (tổng chi tiêu, số hoá đơn, lần mua gần nhất; cần `BILL_VIEW`, không có ở khách vãng lai) và nút **Xem lịch sử mua hàng**.
- Chi tiết hoá đơn dùng chung: thân ngăn kéo của Quản lí đơn bán chuyển thành `shared/ui/bill-detail.ts` (`ob-bill-detail`), câu chữ hoá đơn (`methodTone`, `billTotals`, `promotionText`, `billPdfUrl`...) chuyển sang `shared/utils/bill-text.ts` (`order-text.ts` xuất lại để code cũ không đổi); hai tính năng không import nhau. Hoá đơn đang mở ghi ở `?bill=`. Đơn đổi trả mở sang `/sales/returns?q=<mã đơn>`: Quản lí đơn đổi trả nhận `q` (tìm đúng mã, có đúng một kết quả thì mở chi tiết).
- Giao diện theo `docs/thiet-ke-giao-dien-web.md`: `ob-page-header`, `ob-stat-card` trong `.ob-stat-grid`, `ob-date-range-filter`, `ob-list-view` không ô tìm (khoảng ngày là của cả trang nên hai bảng không có bộ lọc riêng, "Xoá bộ lọc" không lệch với chip ngày), `ob-section`, thanh `ob-progress-bar` cho sản phẩm hay mua; không thêm CSS riêng.
- Test: `customer-history.spec.ts`, `customer-history.store.spec.ts` (Vitest); e2e `e2e/customers.spec.ts`: thêm khách, bán hai đơn ở quầy cho khách, một đơn trả hàng lập bằng API như máy quầy; ngăn kéo và trang lịch sử đúng tổng tiền, trung bình, số hoá đơn, sản phẩm hay mua, trạng thái đổi trả; lọc *Tháng trước* rồi *Hôm nay*; mở hoá đơn (`?bill=`), in lại PDF (máy chủ tạo thật) từ ngăn kéo và từ dòng; tải lại trang có `?bill=`; mở đơn đổi trả ở Quản lí đơn đổi trả; từ chối đơn rồi ô Đổi trả về 0; kế toán bị trừ `BILL_VIEW` (quyền lẻ, trả lại sau test) chỉ thấy thẻ Đổi trả.

### Còn lại

- Xuất Excel lịch sử mua hàng của một khách (khi cửa hàng cần).
- Trên Quản lí đơn bán, liên kết từ tên khách sang trang lịch sử.

## 23. Quỹ tiền mặt (chỉ web)

Phiếu thu, phiếu chi ngoài bán hàng ([quy-tien-mat.md](quy-tien-mat.md)) là chức năng **mới chỉ có ở bản web**: máy
quầy JavaFX, Swing giữ nguyên, không có màn hình mới; máy chủ tính tiền phải có nên kết ca ở máy quầy cũ vẫn đúng
(`CashTotalsDto` thêm hai trường cuối, ứng dụng cũ bỏ qua trường lạ).

### Máy chủ

- V17: bảng `PettyCash`, `PettyCashEvent` (lịch sử), `DayClose.pettyCashOut/pettyCashIn`; quyền `PETTY_CASH_VIEW`,
  `PETTY_CASH_CREATE`, `PETTY_CASH_APPROVE` cấp cho vai trò mẫu; tham số `PETTY_CASH_APPROVAL_LIMIT` (500.000 đ).
- Gói `server/pettycash/` (`PettyCashService`, `PettyCashController`, thực thể, kho); PDF ở `DocumentController`
  (`/api/petty-cash/{id}/pdf`, `PettyCashPdf` + `MoneyWords` của `omega-book-documents`). `CashTotals` cộng phiếu thu chi
  đã ghi quỹ của ca; `CashSessionService.close` dùng `drawerChange()`; `CashPdf` in hai dòng khi có.
- Test: `PettyCashIntegrationTest` (hạn mức, duyệt bằng quyền / mật khẩu, quá tiền trong két, đếm mù, tiền phải có
  khi kết ca từ máy quầy JavaFX, huỷ, quyền, máy quầy web, PDF đọc chữ bằng OpenPDF), `PettyCashPdfTest`,
  `MoneyWordsTest`; `TransferIntegrationTest` bỏ qua các dòng quyền V17 thêm.

### Web

- `core/cash/petty-cash-rules.ts` (quy tắc dùng chung), `petty-cash-dialog.ts` (hộp lập phiếu, nằm trong
  `ob-cash-dialogs` của thanh ca), `CashRegisterStore.showPetty / createPetty / printPetty`; mục "Lập phiếu thu / chi" ở
  menu chip ca và hộp chọn việc.
- Màn hình `/cash/petty-cash` (`features/cash/pages/petty-cash-page`, `data/petty-cash.store.ts`): KPI, bộ lọc, ngăn chi
  tiết có dòng thời gian (`ob-event-list`), huỷ bằng `ob-note-dialog`, xuất Excel qua `/api/exports/table`.
- Ca thu ngân: phần tổng và "Các bước" có phiếu thu chi của ca; hộp kết quả kết ca, kết toán ngày có hai dòng.
- Test: Vitest `petty-cash-rules.spec.ts`, `petty-cash.store.spec.ts`, thêm một ca trong `cash-register.store.spec.ts`;
  e2e `petty-cash.spec.ts` (chạy sau `orders`, trước `promotions`; Quầy 2, kết ca ở cuối, đăng xuất).

### Kiểm bằng tay

Ở máy quầy web đã đăng kí: mở ca, lập phiếu chi 120.000 (không cần duyệt), phiếu chi 600.000 bằng tài khoản thu ngân
(quản lí nhập mật khẩu), phiếu thu; in phiếu (chữ có dấu, số tiền bằng chữ, ba chỗ kí); quản lí huỷ một phiếu; kết ca:
tiền phải có đã trừ / cộng. Lập phiếu ở web cho một quầy rồi kết ca của quầy đó ở máy quầy JavaFX: tiền phải có, phiếu
kết ca in ra đã tính phiếu thu chi. Đổi hạn mức ở Cài đặt hệ thống rồi lập lại.

