# Hệ thiết kế giao diện web (omega-book-web)

Bản web **không** chép giao diện máy quầy JavaFX. Mục tiêu: một ứng dụng quản lí bán lẻ hiện đại, gọn, chuyên nghiệp (tham chiếu: Shopify admin, Linear, Stripe dashboard), chữ tiếng Việt, dùng được trên máy tính bảng. Tài liệu này là bản hướng dẫn cho mọi màn hình: dùng token, thành phần và mẫu trang ở đây, **không** tự đặt màu, cỡ chữ, bóng, bo góc riêng.

Giữ nguyên khi làm lại một màn hình: hành vi, câu chữ của nhãn / nút / thông báo, route, quyền, phím tắt, `id` và `data-testid` mà e2e dùng (Playwright chọn theo vai trò và chữ). Chỉ đổi bố cục và lớp CSS.

## 1. Tệp và thứ tự nạp

| Tệp | Nội dung |
|---|---|
| `src/styles.css` | Thứ tự lớp `theme, base, primeng, components, utilities`; nạp Tailwind, PrimeIcons rồi các tệp dưới |
| `src/styles/fonts.css` | Phông Inter (biến thiên, OFL) tự host từ `@fontsource-variable/inter`: bộ ký tự vietnamese, latin-ext, latin. Không CDN (CSP `font-src 'self'`) |
| `src/styles/theme.css` | **Mọi token** (`--ob-*`): màu sáng / tối, màu phái sinh, bóng, bo góc, khoảng cách, cỡ chữ, chuyển động, kích thước khung |
| `src/styles/base.css` | Chữ nền, màu chọn, vòng focus, thanh cuộn, tắt chuyển động |
| `src/styles/shell.css` | Khung: thanh bên, thanh trên, vùng nội dung, ngăn kéo menu màn hình hẹp, in |
| `src/styles/ui.css` | Lớp của thành phần dùng chung (`shared/ui`) và mẫu trang |
| `src/styles/primeng.css` | Tinh chỉnh PrimeNG không làm được bằng token (bảng, p-tag, ngăn kéo, hộp thoại, toast) |
| `src/styles/app.css` | Lớp riêng từng nhóm màn hình (đơn hàng, kho, voucher, thống kê, quản trị, Giao diện, đăng nhập, tìm nhanh) |
| `src/app/core/layout/theme-preset.ts` | Preset PrimeNG (`definePreset` trên Aura): thang primary, thang trung tính, token thành phần |
| `src/app/core/layout/theme-colors.ts` | Màu mặc định của trang Giao diện (`DEFAULT_COLORS`, phải trùng `theme.css`), mẫu màu, kiểm tương phản |

Lớp riêng của một màn hình: ưu tiên Tailwind trong template; khi cần CSS thật thì `styles:` của component (ngân sách 4 kB/component) hoặc thêm vào `app.css` dưới mục của nhóm đó. Không thêm `style="..."` (CSP); màu dữ liệu (ô màu mẫu, cột biểu đồ) dùng ràng buộc `[style.background-color]`.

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
<ob-page-header title="Tồn kho" subtitle="..." icon="pi-box">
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

| Selector | API | Ghi chú |
|---|---|---|
| `ob-page-header` | `title` (bắt buộc), `subtitle`, `eyebrow`, `icon` (`pi-...`); chiếu vào: mặc định = nút, `[badges]`, `[tabs]` | h1 cỡ `--ob-text-xl` |
| `ob-section` | `title`, `subtitle`, `level` (2/3), `flush`, `testId`; chiếu vào: mặc định = thân, `[actions]`, `[footer]` | thẻ khối có đầu, thân, chân nền nhạt; `flush` để bảng chạm mép |
| `ob-list-view` | `list` (PagedList), `searchHint`, `searchable`, `emptyTitle`, `emptyDetail`, `emptyIcon`, `density` (`comfortable` / `compact`), `skeletonColumns`; chiếu vào: mặc định = bảng, `[filters]`, `[toolbar-end]`, `[empty]` | thanh công cụ, dòng giả khi tải lần đầu, trống / lỗi / không có kết quả, bảng chạm mép, tiêu đề dính, chân phân trang; Ctrl+F, Alt+Shift+R; `#list-search`, `list-page`, `list-clear-filters` giữ nguyên |
| `tr[obListRow]` | `(rowOpen)` | dòng mở bằng Enter / bấm, ↑/↓ chuyển dòng |
| `ob-stat-card` | `label`, `value`, `icon`, `tone` (`accent`/`success`/`warn`/`danger`/`info`/`neutral`), `loading`, `delta` (%), `deltaText`, `caption`, `lowerIsBetter`; `data-testid` đặt trên thẻ | ô KPI: số `.ob-tile-value`, đang tải "…" nhấp nháy; xếp trong `.ob-stat-grid` |
| `ob-badge` | `label`, `tone` (`Tone` hoặc `neutral`/`accent`), `dot`, `icon` | viên trạng thái mềm có chấm; `badgeClass(tone)` cho lớp CSS |
| `ob-field` | `label`, `inputId`, `help`, `error`, `required`, `wide`, `reserveError` | nhãn trên, ô nhập chiếu vào, gợi ý `<inputId>-help`, lỗi ngay dưới `<inputId>-error`; đặt trong `.ob-form-grid` |
| `ob-detail-header` | `title`, `subtitle`, `avatar` (chữ viết tắt), `icon`, `muted`, `titleTestId`; chiếu vào: `[badges]`, mặc định = nút nhỏ | đầu chi tiết trong ngăn kéo |
| `ob-empty-state` / `ob-error-state` / `ob-loading-state` | `title`, `detail`/`message`, `icon`, `compact`; lỗi có `(retry)` | biểu tượng trong vòng tròn, nút chiếu vào |
| `ob-skeleton-rows` | `rows`, `columns`, `text` | dòng giả của bảng khi đang tải; `span.ob-skeleton` cho chỗ khác |
| `ob-money-box`, `ob-breakdown` | như cũ (`headline` hoặc `label`/`value`/`caption`, `tone`) | số tiền lớn có nền màu nhạt theo giọng |
| `ob-status-timeline` | `steps` | các bước có đường nối, bước hiện tại có vòng sáng |
| `ob-event-list` | `events`, `empty`, `testId` | dòng thời gian dọc có chấm và đường nối |
| `ob-date-range-filter`, `ob-doc-filters` | như cũ | chip lọc; đang lọc thì `ob-chip-active` |
| `ob-reason-dialog`, `ob-note-dialog`, `ob-customer-form-dialog`, `ob-line-editor`, `ob-progress-cell`, `ob-stock-lines`, `ob-product-image`, `ob-qr-code` | như cũ | đã theo token mới |

Tiện ích: `initials(name)` (`shared/utils/text.ts`) cho ảnh chữ; `Tone` (`shared/utils/tone.ts`).

## 6. Lớp CSS mẫu

- Thẻ: `ob-card` (+ `ob-card-pad` lề 20px, `ob-card-hover` nổi khi rê chuột, dùng cho thẻ bấm được).
- Chữ: `ob-muted`, `ob-accent`, `ob-danger`, `ob-tone-{success,info,warn,danger,neutral}`, `ob-link`, `ob-note`, `ob-num`, `ob-tabular`, `ob-kbd`, `ob-sr-only`.
- Biểu mẫu: `ob-form` (cột, cách 16px), `ob-form-grid` (2 cột từ 640px), `ob-span-full`, `ob-form-section` / `ob-form-section-title` / `ob-form-section-desc`, `ob-field`, `ob-label`, `ob-required`, `ob-help`, `ob-field-error`, `ob-form-actions` (nút canh phải).
- Chi tiết: `ob-detail-body` (các nhóm cách 24px), `ob-section-title`, `ob-detail-grid` (`dt`/`dd` hai cột, `ob-wide`), `ob-stat-row` + `ob-stat` / `ob-stat-value` / `ob-stat-label` (số nhỏ), `ob-avatar`, `ob-avatar-lg`, `ob-avatar-off`.
- Nhắc: `ob-callout` (+ `-warn`, `-success`, `-danger`; biểu tượng `.pi` đầu dòng tự lấy màu).
- Chip: `ob-chip`, `ob-chip-muted`, `ob-chip-success`, `ob-chip-danger`, `ob-chip-active`, `ob-chip-close`.
- Ô chỉ số: `ob-stat-grid` / `ob-report-tiles`, `ob-tile`, `ob-tile-head`, `ob-tile-label`, `ob-tile-icon(-success|-warn|-danger|-info|-neutral)`, `ob-tile-value`, `ob-tile-delta`, `ob-delta`, `ob-delta-better`, `ob-delta-worse`.
- Bảng nhỏ chỉ đọc: `ob-mini-table`, `ob-mini-sub`; bảng dòng hàng sửa được: `ob-line-table-wrap`, `ob-line-table`.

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

## 9. Ngăn kéo chi tiết, hộp thoại, xác nhận, thông báo

- **Ngăn kéo** (`p-drawer position="right"`, `styleClass="w-full md:w-[28rem]"`, rộng hơn `md:w-[36rem]` khi có bảng): đầu có đường kẻ; thân `ob-detail-header` rồi `div.ob-detail-body` gồm các `section` (`h4.ob-section-title` + nội dung); nút chính ở `<ng-template #footer>` (chân dính đáy, nền nhạt, canh phải).
- **Hộp thoại** (`p-dialog [modal]="true" [draggable]="false"`, rộng `min(32rem, 95vw)`): thân là `form.ob-form` với `ob-form-grid` + `ob-field`; nút ở `<ng-template #footer>` hoặc `div.ob-form-actions` cuối form. Nút Huỷ/Đóng `[text]="true" severity="secondary"` đứng trước nút chính.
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
