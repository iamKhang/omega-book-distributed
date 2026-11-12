# Hệ thiết kế giao diện web (omega-book-web)

Bản web **không** chép giao diện máy quầy JavaFX. Mục tiêu: một ứng dụng quản lí bán lẻ hiện đại, gọn, chuyên nghiệp (tham chiếu: Shopify admin, Linear, Stripe dashboard), chữ tiếng Việt, dùng được trên máy tính bảng. Tài liệu này là bản hướng dẫn cho mọi màn hình: dùng token, thành phần và mẫu trang ở đây, **không** tự đặt màu, cỡ chữ, bóng, bo góc riêng.

Giữ nguyên khi làm lại một màn hình: hành vi, câu chữ của nhãn / nút / thông báo, route, quyền, phím tắt, `id` và `data-testid` mà e2e dùng (Playwright chọn theo vai trò và chữ). Chỉ đổi bố cục và lớp CSS.

**Một nguồn duy nhất.** Tài liệu này là nguồn chuẩn cho mọi mẫu giao diện. Mẫu nào đã có ở mục 5, 6 thì màn hình **dùng lại**, không chép CSS sang thư mục `features/` (xem mục 14 và test `src/styles/design-system.spec.ts`).

## 1. Tệp và thứ tự nạp

| Tệp | Nội dung |
|---|---|
| `src/styles.css` | Thứ tự lớp `theme, base, primeng, components, utilities`; nạp Tailwind, PrimeIcons rồi các tệp dưới |
| `src/styles/fonts.css` | Phông Inter (biến thiên, OFL) tự host từ `@fontsource-variable/inter`: bộ ký tự vietnamese, latin-ext, latin. Không CDN (CSP `font-src 'self'`) |
| `src/styles/theme.css` | **Mọi token** (`--ob-*`): màu sáng / tối, màu phái sinh, bóng, bo góc, khoảng cách, cỡ chữ, chuyển động, kích thước khung |
| `src/styles/base.css` | Chữ nền, màu chọn, vòng focus, thanh cuộn, tắt chuyển động |
| `src/styles/shell.css` | Khung: thanh bên, thanh trên, vùng nội dung, ngăn kéo menu màn hình hẹp, in |
| `src/styles/ui.css` | Lớp của thành phần dùng chung (`shared/ui`) và mẫu trang (thẻ, ô biểu tượng, ô hai dòng, chứng từ, nút phân đoạn, thanh bước, thanh lưu, tờ tiền, bảng dòng hàng...) |
| `src/styles/primeng.css` | Tinh chỉnh PrimeNG không làm được bằng token (bảng, p-tag, ngăn kéo, hộp thoại, toast, cỡ chữ tooltip) |
| `src/styles/app.css` | Lớp riêng của một nhóm màn hình mà nhiều component của nhóm cùng dùng (đổi trả, thanh mã voucher, công ty, phát hành, Giao diện, đăng nhập, tìm nhanh) |
| `src/app/core/layout/theme-preset.ts` | Preset PrimeNG (`definePreset` trên Aura): thang primary, thang trung tính, token thành phần |
| `src/app/core/layout/theme-colors.ts` | Màu mặc định của trang Giao diện (`DEFAULT_COLORS`, phải trùng `theme.css`), mẫu màu, kiểm tương phản |

Lớp riêng của một màn hình: trước hết dùng thành phần / lớp ở mục 5, 6; phần còn lại ưu tiên Tailwind trong template; khi cần CSS thật thì `styles:` / `styleUrl` của component (ngân sách 4 kB/component) hoặc `app.css` dưới mục của nhóm đó. Không thêm `style="..."` (CSP); màu dữ liệu (ô màu mẫu, cột biểu đồ) dùng ràng buộc `[style.background-color]`.

Lưu ý thứ tự lớp: CSS của component **không** nằm trong `@layer` nên thắng mọi lớp dùng chung (`@layer components`). Vì vậy CSS của màn hình không được đặt lại `background` / `color` / `border` của một lớp `ob-*` dùng chung trên cùng phần tử (giọng `-warn`, `-success`... sẽ mất); chỉ chỉnh kích thước, vị trí, hoặc dùng `:not(.ob-icon-box-warn)`.

## 2. Token

### 2.1 Màu

Màu cơ sở (sửa được ở trang **Giao diện**; người dùng đè bằng style trên `<html>`):

| Biến | Sáng | Tối | Dùng cho |
|---|---|---|---|
| `--ob-app-background` | `#f5f6f8` | `#0e1014` | nền trang |
| `--ob-surface` | `#ffffff` | `#16191f` | thẻ, bảng, hộp thoại, ngăn kéo |
| `--ob-surface-muted` | `#f2f4f7` | `#1e2229` | nền phụ: tiêu đề bảng, ô số, ô tìm |
| `--ob-sidebar-background` / `--ob-sidebar-text` | `#fbfbfc` / `#344054` | `#111318` / `#c8cdd6` | thanh bên |
| `--ob-topbar-background` | `#ffffff` | `#111318` | thanh trên (mờ 92%, blur) |
| `--ob-text-primary` | `#101828` | `#e8eaee` | chữ chính |
| `--ob-text-secondary` | `#475467` | `#a4abb8` | chữ phụ, nhãn, chú thích (đạt AA trên mọi nền) |
| `--ob-border` | `#e4e7ec` | `#2a2f38` | viền, đường kẻ |
| `--ob-accent` / `--ob-accent-text` | `#304b8e` / `#ffffff` | `#8fa8e3` / `#0e1630` | màu nhấn: nút chính, liên kết, mục đang chọn |

Ngữ nghĩa (chữ trên bề mặt đạt AA): `--ob-success` `#15803d`, `--ob-warning` `#b45309`, `--ob-danger` `#c62828`, `--ob-info` `#1d4ed8`, `--ob-neutral` (tối: `#4ade80`, `#fbbf24`, `#f87171`, `#60a5fa`). Biểu đồ: `--ob-chart-1..6`, `--ob-chart-compare`. Mã QR luôn `--ob-qr-dark` / `--ob-qr-light`.

Phái sinh (tính bằng `color-mix` nên tự đổi theo màu tự chọn và chế độ): `--ob-accent-soft` (nền nhạt của mục chọn, ô biểu tượng), `--ob-accent-softer`, `--ob-accent-border`, `--ob-success-soft`, `--ob-warning-soft`, `--ob-danger-soft`, `--ob-info-soft`, `--ob-border-strong` (viền khi rê chuột), `--ob-hover` / `--ob-pressed` (lớp phủ khi rê / nhấn), `--ob-focus`, `--ob-focus-ring`.

PrimeNG: primary là thang quanh `#304B8E` (bậc 600; tối bậc 300 `#8FA8E3`), trung tính hơi ngả xanh trùng các biến trên (sáng: 0 bề mặt, 100 bề mặt phụ, 200 viền; tối: 900 bề mặt, 800 bề mặt phụ, 700 viền, 950 nền). Nút `success / info / warn / danger` ở chế độ sáng dùng bậc đậm (700/600) để chữ trắng đạt AA. Tiện ích `tailwindcss-primeui` (`bg-primary`, `text-muted-color`, `bg-surface-0`...) vẫn dùng được nhưng **ưu tiên lớp `ob-*` và biến `--ob-*`** để trang Giao diện đổi được màu.

**Không** viết mã màu trực tiếp (`#...`, `text-blue-600`, `bg-gray-100`) trong màn hình. Cần màu thì dùng biến: `text-[var(--ob-text-secondary)]`, `bg-[var(--ob-accent-soft)]`, hoặc lớp có sẵn (`ob-muted`, `ob-accent`, `ob-tone-success`...).

### 2.2 Chữ

Phông **Inter** (đủ dấu tiếng Việt, chữ số dạng bảng). Cỡ: `--ob-text-2xs` 11px (tiêu đề nhóm viết hoa), `--ob-text-xs` 12px (chú thích, nhãn bảng), `--ob-text-sm` 13px (menu, phụ đề), `--ob-text-base` 14px (thân), `--ob-text-md` 16px (tiêu đề khối), `--ob-text-lg` 18px (tên trong chi tiết), `--ob-text-xl` 22px (tiêu đề trang h1), `--ob-text-2xl` 28px (lời chào), `--ob-text-3xl` 36px.

- Tiêu đề: đậm 650–700, `letter-spacing` âm nhẹ (đã đặt sẵn trong lớp).
- **Số tiền, số lượng, mã số trong bảng: luôn chữ số dạng bảng và canh phải**: lớp `ob-num` (canh phải + `tabular-nums` + không xuống dòng) cho `th`/`td`; `ob-tabular` khi chỉ cần chữ số dạng bảng. Mọi `p-table`, `.ob-tile-value`, `.ob-money-value`, `ob-breakdown`, `ob-mini-table` đã có sẵn.
- Không viết hoa toàn bộ tiêu đề cột bảng hay nút (dấu tiếng Việt khó đọc); chỉ `ob-section-title` và tiêu đề nhóm menu viết hoa cỡ 11px.

### 2.3 Bo góc, bóng, khoảng cách, chuyển động

- Bo góc: `--ob-radius-xs` 4, `-sm` 6 (ô màu nhỏ), `-md` 8 (nút, ô nhập, mục menu), `-lg` 12 (thẻ, khối), `-xl` 16 (khối lớn, thẻ đăng nhập), `-full` (viên, ảnh chữ). Hộp thoại 14px (preset).
- Bóng: `--ob-shadow-xs` (thẻ nằm yên), `-sm`, `-md` (thẻ khi rê chuột), `-lg` (menu bật lên, popover), `-xl` (hộp thoại, ngăn kéo menu). Tối: bóng đen đậm hơn kèm viền sáng rất nhẹ.
- Khoảng cách nhịp 4px: `--ob-space-1..10`; lề ngang trang `--ob-page-x` (16–32px theo bề rộng). Trong template dùng Tailwind (`gap-4`, `p-5`...) theo cùng nhịp: khoảng giữa các khối của trang `gap-4`/`gap-6`, trong khối `gap-3`.
- Chuyển động: `--ob-duration-fast` 120ms (màu nền khi rê), `--ob-duration` 200ms, `--ob-duration-slow` 320ms, `--ob-ease`. Trang Giao diện tắt được (`:root.ob-reduce-motion`, mặc định theo `prefers-reduced-motion` của máy); vòng xoay và hiệu ứng nhấp nháy của dòng giả cũng dừng.

### 2.4 Khung

`--ob-sidebar-width` 16.5rem, `--ob-sidebar-collapsed` 4.25rem, `--ob-topbar-height` 3.5rem, `--ob-page-max` 100rem (nội dung canh giữa trên màn hình rất rộng).

## 3. Khung ứng dụng (`core/layout/shell.*`)

- **Thanh bên** (`aside#ob-sidebar`, một `<nav class="ob-nav">` duy nhất): thương hiệu; thẻ ngữ cảnh `ob-context` (cửa hàng `data-testid="store-chip"`, quầy của máy `ob-device-indicator`); nhóm menu `h2.ob-nav-title` + `a.ob-nav-item` (mục đang mở `ob-nav-active`: nền `--ob-accent-soft`, vạch trái màu nhấn, `aria-current="page"`); chân là nút tài khoản `data-testid="user-menu-button"` (ảnh chữ `initials()`, tên, chức danh) mở menu Đổi sáng/tối, Giao diện, Phím tắt, Đăng xuất.
- **Ctrl+B / nút ☰**: màn hình ≥ 1024px thu thanh bên thành cột biểu tượng (nhớ ở `localStorage` `omega.sidebar`; chữ vẫn trong DOM cho trình đọc màn hình, có tooltip); màn hình < 1024px (máy tính bảng dọc, điện thoại) thanh bên là **ngăn kéo phủ** (nền mờ, Esc hoặc chọn mục thì đóng, con trỏ về nút ☰; khi đóng thanh bên `inert`).
- **Thanh trên**: nút ☰, vị trí trang `Nhóm › Màn hình` (`routeTrail()` trong `features.ts`, **không** phải heading, không phải nav), ô **Tìm nhanh màn hình Ctrl+K**, chip ca (`data-testid="cash-chip"`, thanh ca nạp lười), nút sáng/tối.
- Bảng tìm nhanh và bảng phím tắt nạp lười bằng `@defer` (giữ gói đầu nhẹ).
- Thêm màn hình: chỉ sửa `FEATURES` trong `core/layout/features.ts` (menu, tìm nhanh, vị trí trang, route, quyền đều đọc từ đó).

Lưu ý e2e: đừng thêm `<nav>` thứ hai, đừng thêm heading trùng tên màn hình ngoài `h1` của trang (Playwright `getByRole('heading', { name })` khớp chuỗi con).

## 4. Mẫu trang

```html
<ob-page-header title="Tồn kho" icon="pi-box">
  <p-tag badges value="3 cảnh báo" severity="warn" />        <!-- cạnh tiêu đề -->
  <p-button label="Xuất Excel" icon="pi pi-file-excel" severity="secondary" [outlined]="true" />
  <p-button label="Thêm" icon="pi pi-plus" />                <!-- nút chính đặt cuối -->
  <p-tabs tabs ...>...</p-tabs>                              <!-- (tuỳ chọn) dưới tiêu đề -->
</ob-page-header>

<div class="ob-stat-grid mb-6">  <ob-stat-card ... /> ... </div>   <!-- (tuỳ chọn) chỉ số -->

<ob-list-view [list]="list" searchHint="..." emptyTitle="..." emptyIcon="pi-box">
  <ob-doc-filters filters ... />
  <p-button toolbar-end ... />
  <p-table [value]="list.items()" ...> ... <tr obListRow (rowOpen)="open(x)"> ... </p-table>
</ob-list-view>

<p-drawer position="right" styleClass="w-full md:w-[30rem]" ...>    <!-- chi tiết -->
```

Quy tắc:
- Mỗi trang đúng **một `h1`** (do `ob-page-header`); khối trong trang `h2`; trong ngăn kéo / chi tiết `h3`, nhóm nhỏ `h4.ob-section-title`.
- Nút: **một** nút chính (màu nhấn) mỗi vùng, đặt cuối bên phải; nút phụ `severity="secondary"` + `[outlined]="true"`; thao tác nhẹ `[text]="true"`; nguy hiểm `severity="danger"` (chỉ khi thực sự xoá / huỷ). Nút chỉ có biểu tượng luôn có `ariaLabel` và `pTooltip`.
- Trang dạng bảng điều khiển: lưới `grid gap-4 lg:grid-cols-[minmax(0,1fr)_22rem]` (nội dung chính + cột phụ dính `sticky top-0`).

## 5. Thành phần dùng chung (`shared/ui`)

| Selector | API | Dùng khi |
|---|---|---|
| `ob-page-header` | `title` (bắt buộc), `subtitle` (chỉ cho dữ liệu, ví dụ tên khách; không viết câu giới thiệu trang), `eyebrow`, `icon` (`pi-...`); chiếu vào: mặc định = nút, `[badges]`, `[tabs]` | đầu mọi trang (một `h1`); trừ Bán hàng (h1 ẩn), Trang chủ, Đăng nhập |
| `ob-section` | `title`, `subtitle`, `level` (2/3), `flush`, `testId`; chiếu vào: mặc định = thân, `[actions]`, `[footer]` | khối có đầu, thân, chân nền nhạt; `flush` để bảng chạm mép |
| `ob-list-view` | `list` (PagedList), `searchHint`, `searchable`, `emptyTitle`, `emptyDetail`, `emptyIcon`, `density` (`comfortable` / `compact`), `skeletonColumns`; chiếu vào: mặc định = bảng, `[filters]`, `[toolbar-end]`, `[empty]` | mọi danh sách phân trang: thanh công cụ, dòng giả, trống / lỗi / không có kết quả, chân phân trang; Ctrl+F, Alt+Shift+R; `#list-search`, `list-page`, `list-clear-filters` giữ nguyên |
| `tr[obListRow]` | `(rowOpen)` | dòng mở chi tiết bằng Enter / bấm, ↑/↓ chuyển dòng |
| `ob-stat-card` | `label`, `value`, `icon`, `tone` (`StatTone`: `accent`/`success`/`warn`/`danger`/`info`/`neutral`), `loading`, `delta` (%), `deltaText`, `lowerIsBetter`, `caption`, `detail` (dòng phụ), `valueTestId` (đặt `data-testid` lên ô số; dòng phụ thêm `-detail`), `trend` (`StatTrend` `{ text, direction: 'UP'\|'DOWN'\|'FLAT'\|null, better: boolean\|null, caption }`: thay đổi tính sẵn, cờ tốt lên / xấu đi do máy chủ) | **ô chỉ số duy nhất** (trang chủ, đầu danh sách, thống kê). Xếp trong `.ob-stat-grid`. `ob-report-tile` của Thống kê chỉ chuyển `Tile` sang `ob-stat-card` (không có giao diện riêng) |
| `ob-badge` | `label`, `tone` (`BadgeTone` = `Tone` + `neutral` / `accent`), `dot`, `icon`; chiếu vào: chữ thêm (vd. `ob-sr-only`) | viên trạng thái / nhãn mềm (vai trò của nhân viên, trạng thái quầy...). `badgeClass(tone)` cho lớp CSS khi tự dựng (`<span class="ob-badge {{ badgeClass(t) }}">`, vd. nhãn tồn kho trên ảnh sản phẩm) |
| `ob-field` | `label`, `inputId`, `help`, `error`, `required`, `wide`, `reserveError` | mọi ô của biểu mẫu (cả hộp thoại ca): nhãn trên, gợi ý `<inputId>-help`, lỗi `<inputId>-error`; đặt trong `.ob-form-grid` |
| `ob-detail-header` | `title`, `subtitle`, `avatar`, `icon`, `muted`, `titleTestId`; chiếu vào: `[badges]`, mặc định = nút nhỏ | đầu chi tiết trong ngăn kéo |
| `ob-stepper` | `steps` (`StepperStep[]`: `{ label, hint? }`), `current` (chỉ số từ 0), `label` (nhãn danh sách), `interactive`, `reachable` (chỉ số xa nhất bấm được), `finished`, `locked`, `flat` (không khung, trong hộp thoại), `testIdPrefix` (nút có `data-testid` = tiền tố + số bước từ 1); `(go)` phát chỉ số | **thanh bước duy nhất**: `ol` có thứ tự, số trong vòng tròn / dấu tích, đường nối xanh khi đã qua, bước hiện tại `aria-current="step"`, trình đọc đọc "Bước 2: Tên". Tạo đơn đổi trả (`interactive`, `return-step-N`), Nhập sản phẩm từ Excel (`flat`) |
| `ob-save-bar` | `status` (bắt buộc), `dirty`, `statusTestId`, `inline`, `live` (`aria-live="polite"`); chiếu vào: nút (phụ trước, "Lưu ..." cuối) | **thanh lưu duy nhất** của trang sửa nhiều mục: dấu tích "đã lưu" hoặc chấm vàng + viền vàng khi `dirty`; mặc định dính đáy (Cài đặt, Vai trò và quyền), `inline` cho chân khối (Thông tin công ty) |
| `ob-empty-state` / `ob-error-state` / `ob-loading-state` | `title`, `detail`/`message`, `icon`, `compact`; lỗi có `(retry)` | trống / lỗi / đang tải ngoài danh sách |
| `ob-skeleton-rows` | `rows`, `columns`, `text` | dòng giả của bảng khi đang tải; `span.ob-skeleton` cho chỗ khác |
| `ob-money-box` | `headline` (`Headline`) hoặc `label` / `value` / `caption`, `tone` (`Tone`), `testId` | số tiền lớn của chi tiết. Giọng: `success` / `warn` / `danger` / `info`; `secondary` (nháp, đã đóng) là khung xám trung tính; không có = màu nhấn. `moneyToneClass(tone)` khi tự dựng `.ob-money` |
| `ob-breakdown` | `rows` (`[nhãn, số][]`) | bảng hai cột nhãn – số tiền canh phải |
| `ob-status-timeline` | `steps` | dòng trạng thái của chứng từ (ngang) |
| `ob-event-list` | `events` (`EventItem[]`), `empty`, `testId` | nhật ký thao tác (dọc, chấm + đường nối). Tự dựng khi cần trống bằng `ob-empty-state`: `ol.ob-events > li.ob-event` (nhật ký phân quyền của nhân viên) |
| `ob-bill-detail` | `bill` (`BillDto`, bắt buộc), `returnCount` | thân ngăn kéo chi tiết hoá đơn đã thanh toán (đầu chứng từ, số tiền khách trả `bill-total`, bảng sản phẩm `bill-lines`, thông tin thanh toán; `data-testid="bill-detail"`): Quản lí đơn bán, Lịch sử mua hàng của khách. Nút (In lại, Tạo đổi trả) đặt ở `#footer` của ngăn kéo; câu chữ ở `shared/utils/bill-text.ts` (`billPdfUrl`, `billTotals`...) |
| `ob-date-range-filter`, `ob-doc-filters` | như cũ | chip lọc; đang lọc thì `ob-chip-active` |
| `ob-reason-dialog`, `ob-note-dialog`, `ob-customer-form-dialog`, `ob-line-editor`, `ob-progress-cell`, `ob-stock-lines`, `ob-product-image`, `ob-qr-code` | như cũ | đã theo token |
| `ob-cash-count-editor` (`core/cash`) | `[(counts)]` (số tờ theo `DENOMINATIONS`), `total`, `focusFirst()` | bảng đếm tiền của mở ca / nộp tiền / kết ca: lưới tờ tiền `.ob-banknote`, ô số tờ cao 48px (`aria-label="Số tờ 100.000 ₫"`), tổng lớn `.ob-cash-total` (`cash-count-total`) |

Tiện ích: `initials(name)` (`shared/utils/text.ts`) cho ảnh chữ; `Tone`, `Headline` (`shared/utils/tone.ts`).

## 6. Lớp CSS mẫu (`src/styles/ui.css`)

| Nhóm | Lớp | Dùng khi |
|---|---|---|
| Chữ, màu | `ob-muted`, `ob-accent`, `ob-danger`, `ob-link`, `ob-note`, `ob-num`, `ob-tabular`, `ob-sr-only` | chữ phụ, liên kết, số canh phải |
| Giọng chữ | `ob-tone-{success,info,warn,danger,neutral,secondary,accent}` | tô chữ theo `Tone`; lớp cũng đặt biến `--ob-tone` để vạch / viền của thành phần dùng cùng màu (bộ đếm lọc của trình nhập Excel: `border-left: 3px solid var(--ob-tone)`) |
| Phím | `ob-kbd` (+ `ob-kbd-inverse` trên nút màu nhấn) | gợi ý phím trên nút / ô tìm: "Thanh toán **F9**", "Ctrl K", "Alt+1"; luôn `aria-hidden="true"` khi chữ phím đã có trong tooltip / nhãn |
| Mã | `ob-code` | mã máy đọc: mã voucher, ô tra mã, mã mẫu (phông `--ob-font-mono`) |
| Thẻ | `ob-card` (+ `ob-card-pad`, `ob-card-hover`), `ob-card-foot` | khối, thẻ bấm được, chân thẻ (xem thêm / tải thêm). Thẻ chứa bảng cần bo mép thì Tailwind `overflow-clip` |
| Ô biểu tượng | `ob-icon-box` + cỡ `-sm` (28px) / mặc định (36px) / `-lg` (44px) / `-xl` (52px), `-round`, giọng `-success` / `-warn` / `-danger` / `-info` / `-neutral` | **mọi** biểu tượng trong ô màu: ô chỉ số, đầu nhóm cài đặt, cửa hàng, quầy, máy, vai trò, khuyến mãi, đợt voucher, phát hành, cổng thanh toán. Đặt trên `span` bọc `<i class="pi">` |
| Ô trong bảng | `ob-cell-main` (dòng chính đậm), `ob-cell-sub` (dòng phụ nhỏ), `ob-cell-value` (số nổi bật: mức giảm), `ob-person` + `ob-avatar ob-avatar-sm` (ảnh chữ + tên), `ob-route` (A → B) | ô hai dòng của mọi bảng chứng từ, ca, thanh toán |
| Chứng từ (ngăn kéo) | `ob-doc`, `ob-doc-hero`, `ob-doc-meta`, `ob-figures` (dải khối số tiền), `ob-doc-panel` / `-head` / `-body` / `-foot`, `ob-doc-scroll`, `ob-count` (+ `ob-count-success`), `ob-copy-list` / `ob-copy-row` / `ob-copy-value` | chi tiết đơn hàng, đổi trả, hoàn tiền, nhập / chuyển / kiểm / huỷ kho, đặt hàng, nhận hàng, công nợ, kết toán quỹ |
| Biểu mẫu | `ob-form`, `ob-form-grid`, `ob-span-full`, `ob-form-section` / `-title` / `-desc`, `ob-field`, `ob-label`, `ob-required`, `ob-help`, `ob-field-error`, `ob-form-actions` | mọi form trong trang và hộp thoại |
| Chi tiết | `ob-detail-body`, `ob-section-title`, `ob-section-name` (tên khối cỡ 16px), `ob-detail-grid` (`ob-wide`), `ob-avatar`, `ob-avatar-sm`, `ob-avatar-lg`, `ob-avatar-off`, `ob-side-divider` (cột xem trước của trình soạn) | |
| Số nhỏ | `ob-stat-row` + `ob-stat` / `ob-stat-value` / `ob-stat-label`; `ob-stat-strip` (dải liền khối, ô ngăn bằng đường kẻ; con trực tiếp là ô) | giá vốn / tồn của sản phẩm, số mã của đợt voucher, quầy / ca / nhân viên của cửa hàng |
| Nhắc | `ob-callout` (+ `-warn`, `-success`, `-danger`), `ob-callout-card` (thẻ lớn: tóm tắt, xem trước), `ob-callout-stack` (xếp dọc), `ob-callout-lines` (dòng chấm) | lưu ý; tóm tắt chương trình / đợt voucher (`ob-icon-box ob-icon-box-round` đầu thẻ), xem trước khuyến mãi, kết quả tra mã voucher, đầu hộp thoại ca |
| Chip | `ob-chip`, `ob-chip-muted`, `ob-chip-success`, `ob-chip-warn`, `ob-chip-danger`, `ob-chip-active`, `ob-chip-close` | lọc, ngữ cảnh, chip ca (`ob-shift-chip` + `ob-shift-dot` ở `shell.css`: xanh đang mở, vàng chưa có quầy, xám chưa mở ca) |
| Nút phân đoạn | `ob-segmented` > `button.ob-segment` (+ `ob-segment-active`) | chọn một trong vài giá trị: loại sản phẩm ở Bán hàng (`role="radiogroup"` + `role="radio"` `aria-checked`), kỳ thống kê (`role="group"` + `aria-pressed`) |
| Ô chỉ số | `ob-stat-grid` / `ob-report-tiles`, `ob-tile`, `ob-tile-head`, `ob-tile-label`, `ob-tile-value`, `ob-tile-detail`, `ob-tile-delta`, `ob-delta`, `ob-delta-better`, `ob-delta-worse` | do `ob-stat-card` dựng; không tự dựng |
| Tiền | `ob-money` (+ `-success`, `-warn`, `-danger`, `-info`, `-neutral`), `ob-money-label` / `-value` / `-caption`, `ob-breakdown`; tờ tiền `ob-banknotes` > `ob-banknote` (+ `ob-banknote-picked`), `ob-banknote-value`, `ob-banknote-line`, `ob-banknote-input` (48px), `ob-cash-total` / `-label` / `-value` | khối số tiền; lưới tờ tiền **chung** cho đếm tiền của ca và tiền khách đưa ở Bán hàng |
| Tiến độ | `ob-progress`, `ob-progress-bar` (56px) + `ob-progress-bar-wide` (giãn, tối đa 12rem), `ob-progress-fill` | đã nhận / đặt, thời gian đã qua của khuyến mãi |
| Thanh bước, thanh lưu | `ob-stepper*`, `ob-save-bar*` | do `ob-stepper`, `ob-save-bar` dựng |
| Bảng nhỏ | `ob-mini-table`, `ob-mini-sub`; sửa được: `ob-line-table-wrap`, `ob-line-table`, `ob-line-selected`, `ob-line-error`, `ob-line-empty`, `ob-cell-input`, `ob-cell-edit`, `ob-native-select`; `ob-qty-in` / `ob-qty-out`, `ob-row-alert`, `ob-overdue`; chọn một: `ob-choice-list` / `ob-choice` / `ob-choice-selected` | dòng hàng của phiếu kho, nhận hàng, trả NCC, bảng giảm giá |

## 7. Bảng (p-table)

- Đặt trong `ob-list-view` (danh sách) hoặc `ob-section [flush]="true"` (bảng trong trang). Không bọc thêm `ob-card p-3`.
- Tiêu đề cột chữ thường cỡ 12px, nền bề mặt phụ, chữ phụ; dòng cao thoáng (12px trên/dưới), rê chuột đổi nền, **không** kẻ sọc. Bảng dài, nhiều cột: `density="compact"` hoặc `size="small"`.
- Cột số / tiền: `class="ob-num"` ở cả `th` và `td`. Mã chứng từ: `whitespace-nowrap`, có thể `font-medium`.
- Dòng đang mở chi tiết: `[class.p-highlight]="..."` (nền nhạt + vạch trái màu nhấn).
- Trạng thái trong ô: `p-tag` với `severity` từ hàm `*Tone()` của tính năng, hoặc `ob-badge`.

## 8. Nhãn trạng thái: quy ước màu

| Ý nghĩa | `Tone` | Ví dụ |
|---|---|---|
| Hoàn tất, đã thanh toán, khớp, đang hoạt động | `success` | Đã nhận đủ, Đã hoàn, Đang chạy, Khớp |
| Đang xử lí, đã gửi, đang về | `info` | Đã đặt, Đang chuyển, Đang kiểm |
| Chờ duyệt, cần chú ý, sắp hết, lệch nhỏ | `warn` | Chờ duyệt, Nhận một phần, Sắp hết hàng |
| Huỷ, từ chối, lỗi, thiếu, quá hạn | `danger` | Đã huỷ, Thiếu tiền, Quá hạn |
| Nháp, đã đóng, ngừng, không xác định | `secondary` | Nháp, Đã đóng, Ngừng hoạt động |
| Nhấn mạnh trung tính (loại, nhóm) | `undefined` (màu nhấn) | Sách, Văn phòng phẩm |

`p-tag` có `severity` success / info / warn / danger tự có chấm tròn phía trước (trừ khi có `icon`). Đừng dùng `contrast` trừ trường hợp đặc biệt.

**Một kiểu `Tone` cho mọi nơi.** Mỗi trạng thái nghiệp vụ có đúng một hàm `xxxTone(status): Tone` (trả `Tone` của `shared/utils/tone.ts`, hoặc tập con bằng `Extract<Tone, ...>`), đặt cạnh hàm nhãn của nó và dùng cho cả `p-tag [severity]`, `ob-badge [tone]`, `ob-money-box [tone]`:

| Hàm | Ở đâu |
|---|---|
| `orderTone`, `transferTone`, `stocktakeTone`, `movementTone`, `transactionTone` | `shared/utils/stock-text.ts` |
| `statusTone`, `typeTone` (đổi trả) | `shared/utils/return-labels.ts` |
| `methodTone` (hình thức thanh toán) | `shared/utils/bill-text.ts` |
| `refundTone` | `features/orders/data/order-text.ts` |
| `billState` (hoá đơn trong Lịch sử mua hàng) | `features/sales/data/customer-history.ts` |
| `varianceTone`, `handlingTone`, `previewTone`, `attemptStatusTone` | `features/cash/data/cash-rules.ts` |
| `promotionTone`, `promotionActionTone`, `batchTone`, `codeTone`, `voucherActionTone` | `features/promotions/data/promo-labels.ts` |
| `storeStatusTone`, `statusTone` (phát hành) | `features/admin/data/store-rules.ts`, `release-rules.ts` |
| `auditTone` | `features/staff/data/staff-rules.ts` |
| `rankTone`, `stockTone` (`NoticeTone \| 'neutral'`) | `features/sales/data/` |
| `statusTone`, `importStatusTone` (nhập Excel), `levelTone`, `balanceTone` | `features/catalog`, `inventory`, `purchasing` `data/` |

Chuyển `Tone` sang lớp: `badgeClass(tone)` (`ob-badge-*`, `secondary` → `neutral`), `moneyToneClass(tone)` (`ob-money-*`), `ob-tone-{tone}` (chữ), `ob-icon-box-{tone}` (ô biểu tượng; `secondary` → `-neutral`). Không viết bảng ánh xạ màu riêng trong màn hình.

## 9. Ngăn kéo chi tiết, hộp thoại, xác nhận, thông báo

- **Ngăn kéo** (`p-drawer position="right"`): bốn cỡ, chọn theo nội dung: `styleClass="w-full md:w-[28rem]"` (chi tiết ngắn: khách hàng, nhân viên, máy), `md:w-[36rem]` (chi tiết có bảng nhỏ), `md:w-[46rem]` (chứng từ có bảng dòng hàng), `md:w-[60rem]` (bảng rộng nhiều cột). Đầu có đường kẻ; thân `ob-detail-header` rồi `div.ob-detail-body` gồm các `section` (`h4.ob-section-title` + nội dung); nút chính ở `<ng-template #footer>` (chân dính đáy, nền nhạt, canh phải).
- **Hộp thoại** (`p-dialog [modal]="true" [draggable]="false"`): năm cỡ `[style]="{ width: 'min(32rem, 95vw)' }"` (xác nhận, một vài ô), `min(36rem, 95vw)` (biểu mẫu, đếm tiền), `min(42rem, 95vw)`, `min(56rem, 98vw)` (có bảng), `min(72rem, 98vw)` (trình nhiều bước, bảng lớn). Thân là `form.ob-form` với `ob-form-grid` + `ob-field`, hộp nhắc `ob-callout` ở đầu khi cần giải thích; nút ở `<ng-template #footer>` hoặc `div.ob-form-actions` cuối form. Nút Huỷ/Đóng `[text]="true" severity="secondary"` đứng trước nút chính.
- **Xác nhận** (`ask()` → `p-confirmdialog`): câu hỏi nhiều dòng giữ `\n` (pre-line), biểu tượng cảnh báo màu `--ob-warning`.
- **Thông báo nổi** (`Notifier`, `p-toast key="app"` góc trên phải): đã theo token (bo 10px, vạch trái theo loại). Thông báo ngắn: tiêu đề là kết quả, chi tiết là lí do.

## 10. Trạng thái trống, lỗi, đang tải

- Danh sách: `ob-list-view` tự lo (dòng giả `ob-skeleton-rows`; không có kết quả kèm nút Xoá bộ lọc; trống kèm nút chiếu vào `[empty]`).
- Khối khác: `ob-loading-state` (vòng xoay + chữ), `ob-empty-state` (biểu tượng phù hợp nội dung: `pi-inbox`, `pi-box`, `pi-receipt`...; tiêu đề nói điều gì trống, chi tiết nói làm gì tiếp, nút hành động), `ob-error-state` (luôn có Thử lại). Trong ngăn kéo / bảng nhỏ: `[compact]="true"`.

## 11. Trợ năng

- Tương phản AA ở cả sáng và tối (trang Giao diện kiểm 8 cặp; test `theme-colors.spec.ts`). Chữ phụ dùng `--ob-text-secondary`, không làm mờ bằng `opacity` chữ quan trọng.
- Vòng focus 2px màu nhấn trên mọi phần tử bấm được (`:focus-visible`); ô nhập có viền màu nhấn + vòng sáng 3px. Không `outline: none`.
- Điều hướng bàn phím: dòng bảng `obListRow`, tìm nhanh (↑/↓/Enter, `aria-activedescendant`), ngăn kéo menu (Esc). Nút chỉ biểu tượng có `ariaLabel`.
- Tôn trọng `prefers-reduced-motion` (qua trang Giao diện và media query của dòng giả).

## 12. Nên / không nên

| Nên | Không nên |
|---|---|
| Dùng `ob-page-header`, `ob-section`, `ob-list-view`, `ob-stat-card`, `ob-field` | Tự dựng tiêu đề trang bằng `h1.text-xl` |
| Màu qua biến `--ob-*` / lớp `ob-*` | Mã màu cứng, lớp màu Tailwind (`text-gray-500`) |
| Một nút chính mỗi vùng, nút phụ viền | Ba nút cùng màu nhấn cạnh nhau |
| Số canh phải `ob-num` | Số tiền canh trái, phông không bảng |
| Trống / lỗi có hướng dẫn và nút | Chỉ một dòng "Không có dữ liệu" |
| Bố cục co giãn (`grid`, `flex-wrap`, `minmax(0,1fr)`), thử ở 768px | Bề rộng cố định theo px cho cả trang |
| Giữ `id`, `data-testid`, câu chữ e2e dùng | Đổi chữ nút / thông báo khi làm lại giao diện |

## 13. Biểu tượng

Dùng **PrimeIcons** (`pi pi-*`, đã có, không tăng gói đầu). Cùng một khái niệm dùng cùng biểu tượng với menu (`FEATURES[].icon`): Bán hàng `pi-shopping-cart`, Hoá đơn `pi-receipt`, Sản phẩm `pi-book`, Kho `pi-box`, Quỹ `pi-wallet`, Thống kê `pi-chart-bar`, Nhân sự `pi-users`, Quản trị `pi-cog`. Biểu tượng trang trí luôn `aria-hidden="true"`.

## 14. Không chép mẫu dùng chung

- Mẫu xuất hiện ở hai màn hình trở lên phải nằm ở `shared/ui` (thành phần) hoặc `src/styles/ui.css` (lớp) và được ghi vào mục 5, 6 của tài liệu này. **Không** có bản sao trong `features/*` (đã bỏ ba bản `documents.css`, `return-stepper`, thanh bước của trình nhập Excel, ba thanh lưu, ô biểu tượng, ô hai dòng, `ob-code`, thẻ tóm tắt, thanh tiến độ riêng, nút phân đoạn riêng, viên vai trò, `ob-report-tile` có giao diện riêng).
- CSS của màn hình chỉ được định nghĩa lớp riêng của nó. Chỉnh một lớp dùng chung theo ngữ cảnh (`.ob-draft-tab .ob-chip-close`) được, nhưng không đặt lại lớp đó ở đầu bộ chọn (`.ob-chip-close { ... }`).
- Test `src/styles/design-system.spec.ts` (chạy trong `npm test`) kiểm: không còn tệp `documents.css` trong `features/`; không bộ chọn nào của `features/**` (tệp `.css` và `styles:` của component) bắt đầu bằng một lớp có trong `src/styles/*.css`; không lớp nào được hai nhóm màn hình cùng định nghĩa. Khi test báo lỗi: đưa mẫu vào `ui.css` (và mục 6) rồi xoá bản trong màn hình, hoặc đổi tên lớp riêng.

## 15. Lớp phủ (dropdown) bị cắt

Ô chọn `p-select` đặt trong thẻ có `overflow: hidden / clip` (`ob-list`, `ob-doc-panel`, thẻ `overflow-clip`, ngăn kéo) sẽ bị cắt mất danh sách nếu lớp phủ nằm tại chỗ (`appendTo` mặc định của PrimeNG là `self`). Quy tắc: **mọi `p-select` có `appendTo="body"`** (đã thêm cho tất cả). Không đặt `overlayAppendTo: 'body'` trong `providePrimeNG`: cấu hình đó áp cho cả `p-dialog`, `p-drawer`, `p-confirmdialog`, `p-menu`, sẽ dời hộp thoại ra khỏi phần tử có `data-testid` (e2e `getByTestId('note-dialog')`...) và làm mất CSS `:host ...` của component. Lớp phủ ở `body` vẫn giữ con trỏ trong ô chọn (bàn phím ↑/↓/Enter/Esc như cũ) và có `z-index` trên hộp thoại. Ô chọn mới cũng phải có `appendTo="body"`; menu bật lên (`p-menu [popup]`) đã dùng `appendTo="body"`.

## 16. Nguyên tắc chữ trên giao diện

Người dùng là thu ngân, thủ kho, quản lí: chữ trên màn hình nói **làm gì**, không giải thích hệ thống chạy thế nào.

- **Tiêu đề trang**: chỉ `title` (+ `icon`). Không viết dòng giới thiệu dưới tiêu đề; `subtitle` chỉ dùng cho dữ liệu (tên, mã của khách đang xem).
- **Đăng nhập**: logo, tên, tiêu đề, các ô nhập, nút, liên kết *Đổi mật khẩu* và thông báo lỗi. Không ghi phiên bản, địa chỉ máy chủ, cách giữ phiên.
- **Không bao giờ hiện**: cookie, CSRF, token, JWT, API, endpoint, địa chỉ / tên máy chủ, mã HTTP, mã lỗi thô (`CSRF_TOKEN_INVALID`, `INVALID_SIGNATURE`...), cơ sở dữ liệu, tên thư viện (Angular, PrimeNG), biến cấu hình, đường dẫn tệp, tên giai đoạn (W1, "giai đoạn 6"), so sánh với bản JavaFX / Swing / máy quầy cũ.
- **Lỗi**: dịch ở một chỗ (`core/errors/problem.ts`; mã của máy chủ đổi thành chữ trong tệp `*-rules.ts` của màn hình). Câu nói chuyện gì xảy ra và làm gì tiếp ("Mất kết nối" / "Kiểm tra kết nối mạng rồi thử lại."); không lộ mã.
- **Ghi chú, hộp lưu ý**: chỉ khi người dùng cần biết để làm đúng (tiền, quyền, việc không hoàn tác được), tối đa một hai câu. Không lặp lại điều nhãn ô hay nút đã nói; không giải thích máy chủ tự tính gì.
- **Trống**: một dòng nói điều gì trống (`emptyTitle`) và, nếu có, một dòng hoặc một nút cho việc tiếp theo. Không viết đoạn văn.
- **Xác nhận xoá, huỷ, phát hành**: giữ, nói rõ hậu quả ("Không hoàn tác được.").
- **Màn hình quản trị**: được hiện thông tin kĩ thuật gọn mà quản trị cần để quyết định (dấu vân tay khoá công khai, SHA-256 của gói, phiên bản tối thiểu), không giải thích cách hệ thống kiểm.
- **Giọng**: tiếng Việt ngắn, lịch sự, không "!" và không "bạn hãy" thừa. Khi đổi câu chữ, đổi cả test e2e / Vitest đang so chữ đó.
