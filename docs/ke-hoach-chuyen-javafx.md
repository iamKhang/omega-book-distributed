# Kế hoạch chuyển client từ Swing sang JavaFX

Trạng thái: **đã chốt Q1–Q4** (mục 9), chưa bắt đầu làm.

## 1. Hiện trạng client

| Phần | Số file | Số dòng | Ghi chú |
|---|---|---|---|
| `ui/` (màn hình) | 46 | ~21.000 | 11 màn hình sinh từ NetBeans (`initComponents`, mất file `.form`), còn lại viết tay |
| `gui/menu/`, `main/` | 10 | ~1.700 | Khung ứng dụng, menu trượt, đổi sáng/tối (mẫu của "Raven") |
| `com/omegabook/client/swing/` | 14 | ~2.000 | Khung dùng chung: `ListDetailScreen`, `DocumentScreen`, `FormDialog`, `LineEditor`, `Choice`, `CashCountEditor`, `Background`, `BusyGuard`, `SerialRequestQueue`, `SalesKeyDispatcher`, `ImageFiles`, `Ui`, `Toasts`, `SVGIcon` |
| `com/omegabook/client/report/` | 10 | ~1.700 | Bảng, biểu đồ XChart, ô KPI, thanh lọc của 6 màn hình thống kê |
| `api/`, `config/`, `session/` | 13 | ~2.000 | Gọi REST (`ApiClient`, `OmegaBookApi`), cấu hình, phiên đăng nhập. **Không phụ thuộc Swing** |
| `export/`, `print/`, `catalog/` | 14 | ~2.200 | Excel (POI), PDF (iText 5), mã vạch. Gần như không phụ thuộc Swing (chỉ `ExcelFiles` dùng `JFileChooser`, `java.awt.Desktop` để mở file) |
| Test | 26 | | Test API, Excel, PDF, phím quét mã; không có test giao diện thật |

Tổng khoảng 30.500 dòng. Phần **phải viết lại** khoảng 26.000 dòng: màn hình, khung, menu, thống kê. Phần **giữ nguyên** khoảng 4.500 dòng: API, cấu hình, phiên, Excel, PDF.

Các vấn đề có sẵn mà lần chuyển này giải quyết luôn:

- Hai kiểu code song song (NetBeans sinh ra và viết tay), giao diện không đồng nhất.
- Ảnh và icon đọc bằng đường dẫn tương đối `new File("resources/imgs/...")` (38 chỗ). Phải chạy client từ đúng thư mục, không đóng gói được.
- FlatLaf 3.3 cũ, thư viện toast và menu sao chép từ mẫu.

## 2. Mục tiêu

- Thay **toàn bộ** client Swing bằng JavaFX, **giữ nguyên nghiệp vụ và API server** (server không đổi).
- **Thiết kế giao diện mới hoàn toàn**, không cần giống bản Swing: càng đẹp, hiện đại, dễ dùng càng tốt (mục 3a). Chỉ giữ **chức năng** (làm được mọi việc bản cũ làm).
- Mọi màn hình theo **một bộ khung chung và một hệ thống thiết kế**, trang trí bằng CSS, sáng/tối.
- Ảnh, icon, CSS nằm trong jar (classpath), client chạy được ở bất kỳ thư mục nào.
- Đóng gói bản cài Windows bằng `jpackage` (kèm sẵn Java, cửa hàng không cần cài JDK).
- Có test giao diện tự động chạy không cần màn hình (headless), không chụp màn hình.

Ngoài phạm vi: đổi nghiệp vụ, đổi API, thêm chức năng mới. Nếu thấy lỗi nghiệp vụ trong lúc chuyển thì ghi lại, sửa riêng.

## 3. Công nghệ

| Việc | Chọn | Phiên bản (Maven Central, 12/2026) | Lý do |
|---|---|---|---|
| JavaFX | OpenJFX | **21.0.13** (LTS, chạy trên JDK 21 đang dùng) | Bản 25 LTS cần JDK mới hơn 21; xem quyết định Q1 |
| Theme | AtlantaFX | **2.1.0** (bản 3.0.0 biên dịch cho Java 25 và cần OpenJFX 27, không chạy trên JDK 21) | Bộ theme phẳng giống FlatLaf (Primer, Nord, Cupertino; sáng/tối), thêm control: `Card`, `Tile`, `ModalPane`, `Notification`, `ToggleSwitch` |
| Control bổ sung | ControlsFX | 11.2.7 | `SearchableComboBox`, `CheckComboBox`, `Notifications`, `ValidationSupport` |
| Icon | Ikonli (`ikonli-javafx` + bộ Material Design 2) | 12.4.0 | Icon dạng font, đổi màu theo theme; thay 12 icon SVG và ảnh menu |
| Biểu đồ | `javafx.scene.chart` có sẵn | | Thay XChart (Swing). Đủ cột ngang, cột nhóm, đường |
| Chọn ngày | `DatePicker` có sẵn | | Thay JCalendar |
| Excel, PDF, mã vạch | Giữ POI, iText 5, Barbecue | | Không dính giao diện |
| Font | Inter 4.1 (OFL 1.1) | lấy từ `com.formdev:flatlaf-fonts-inter:4.1` (chỉ file `.otf`) | Đủ dấu tiếng Việt, nét hiện đại, dễ đọc ở cỡ nhỏ |
| Chạy, đóng gói | `javafx-maven-plugin` 0.0.8, `jpackage` | | `java -jar` (jar + `lib/`), `mvn javafx:run`; bản cài `.msi`/`.exe` |
| Test giao diện | TestFX 4.0.18 + Monocle 21.0.2 (headless) | | Tìm node, bấm, gõ phím, kiểm tra kết quả; không chụp màn hình |

**Cách viết màn hình:** xem quyết định Q3. Đề xuất: **code Java** cho màn hình dựng từ khung chung (danh sách, chi tiết, chứng từ), **FXML + Scene Builder** cho màn hình có bố cục riêng (Đăng nhập, Bán hàng, Chào mừng) nếu bạn muốn chỉnh bằng kéo thả.

## 3a. Hướng thiết kế

Không bám giao diện cũ. Mục tiêu: trông như một ứng dụng bán lẻ hiện đại (cỡ Shopify POS, Square, KiotViet bản mới), sạch, thoáng, dễ đọc ở quầy.

**Hệ thống thiết kế** (một file CSS biến + thành phần dùng chung, mọi màn hình dùng lại):

- **Màu:** nền trung tính sáng (`#F5F6F8`) / tối (`#111418`), bề mặt thẻ trắng / `#1A1E23`; màu nhấn **xanh chàm** (chốt ở FX0: `#4F46E5` chế độ sáng, `#818CF8` chế độ tối) trên nền AtlantaFX Primer; màu trạng thái thống nhất: thành công xanh lá, cảnh báo cam, lỗi đỏ, thông tin xanh dương, trung tính xám. Mặc định và bốn mẫu có sẵn đều đạt tương phản WCAG AA ở cả hai chế độ (có test kiểm tra).
- **Màu cấu hình được, dễ thay đổi:** mọi màu (nền ứng dụng, thẻ, thanh bên, thanh trên, chữ, viền, màu nhấn, màu trạng thái; riêng cho sáng và tối) là biến thiết kế đặt tên, không viết cứng trong code. Mặc định nằm ở một file có chú thích trong module FX; người dùng ghi đè bằng file trong thư mục cấu hình người dùng (không cần build lại) hoặc ở trang **Giao diện** trong ứng dụng: chọn màu bằng bảng màu, vài mẫu có sẵn, xem trước ngay, Lưu, Khôi phục mặc định, cảnh báo khi chữ khó đọc trên nền đã chọn.
- **Chữ:** **Inter 4.1** (chốt ở FX0, nhúng trong jar); thang cỡ chữ cố định (12, 13, 14 nội dung, 16, 20, 24, 32 tiêu đề / số lớn). Chữ số đều (tabular) không bật được: JavaFX không hỗ trợ tính năng OpenType `tnum`; cột tiền căn phải để số vẫn thẳng hàng.
- **Khoảng cách và bo góc:** lưới 4 px (4, 8, 12, 16, 24, 32); bo góc 8 (ô nhập, nút), 12 (thẻ), 16 (hộp thoại); bóng đổ nhẹ hai mức.
- **Thành phần:** thẻ (card), ô số liệu (KPI tile có mũi tên tăng/giảm), nhãn trạng thái dạng viên thuốc (badge), bảng gọn có hàng sọc nhẹ + thanh công cụ trên bảng (tìm, lọc dạng chip, cột), trạng thái rỗng có hình minh hoạ và nút hành động, khung xương (skeleton) khi đang tải, toast góc màn hình, ngăn kéo bên phải (drawer) cho chi tiết/sửa nhanh, hộp thoại xác nhận rõ hậu quả.
- **Icon:** một bộ duy nhất (Material Design 2 hoặc Feather qua Ikonli), cùng nét.
- **Chuyển động:** ngắn (150–200 ms) cho mở drawer, toast, đổi trang; tắt được.

**Đổi màu (đã làm ở FX0):**

- Trong ứng dụng: menu người dùng (góc phải trên) → **Giao diện**. Chọn sáng/tối, mẫu màu (Mặc định, Ấm, Xanh dịu, Tối sâu), chỉnh từng màu bằng bảng màu; thay đổi hiện ngay. **Lưu** ghi file, **Bỏ thay đổi** đọc lại file, **Khôi phục mặc định** bỏ mọi màu tự chọn. Màu đang chỉnh là của chế độ đang dùng. Trang báo cặp chữ/nền nào chưa đạt WCAG AA.
- Bằng file, không cần build lại: `~/.omegabook/theme.properties` (Windows: `%USERPROFILE%\.omegabook\theme.properties`; đổi chỗ bằng `-Domega.theme.file=...`). Mỗi dòng `<light|dark>.<tên màu>=#RRGGBB` (hoặc `#RRGGBBAA`, `rgb(...)`, tên màu CSS). Khoá hoặc màu sai bị bỏ qua (ghi cảnh báo vào log), ứng dụng vẫn chạy. Khởi động lại ứng dụng để nạp file sửa tay.
- Màu mặc định và chú thích từng khoá: `omega-book-client-fx/src/main/resources/com/omegabook/fx/theme/theme-default.properties`. Tên màu: `app.background`, `surface`, `surface.muted`, `sidebar.background`, `sidebar.text`, `topbar.background`, `text.primary`, `text.secondary`, `border`, `accent`, `accent.text`, `accent.hover`, `accent.subtle`, `sidebar.selected`, `success`, `warning`, `danger`, `info`, `neutral`, `success.subtle`, `warning.subtle`, `danger.subtle`, `info.subtle`, `neutral.subtle`, `shadow`. Các khoá `accent.hover`, `accent.subtle`, `sidebar.selected`, `*.subtle` tự tính từ màu gốc nếu không ghi.
- Trong code: CSS chỉ dùng biến `-ob-*` (và biến `-color-*` của AtlantaFX, được đặt theo cùng bảng màu); không viết mã màu trong Java hay CSS thành phần.

**Khung ứng dụng:**

- Thanh bên trái thu gọn được (chỉ icon / icon + chữ), nhóm theo nghiệp vụ, chỉ hiện mục người dùng có quyền; thanh trên: tìm nhanh toàn cục (`Ctrl+K`: mở màn hình, tìm sản phẩm, khách, hoá đơn theo mã), cửa hàng, trạng thái ca, thông báo, người dùng, sáng/tối.
- **Trang chủ** (thay màn hình Chào mừng): số liệu hôm nay theo quyền (doanh số, số hoá đơn, ca đang mở, hàng sắp hết, đơn đổi trả chờ duyệt), lối tắt việc hay làm.
- **Đăng nhập:** màn hình chia đôi, một nửa hình/thương hiệu, một nửa form; nhớ mã nhân viên, hiện lỗi ngay dưới ô.

**Màn hình chính:**

- **Bán hàng (POS):** bố cục ba vùng: lưới sản phẩm có ảnh + tìm/quét ở trái, giỏ hàng ở phải (sửa số lượng ngay trên dòng), thanh thanh toán dưới cùng với số tiền lớn; khách hàng, khuyến mãi, voucher dạng chip có thể bấm; thanh toán trong một bảng trượt (tiền khách đưa, tiền thối, gợi ý mệnh giá); hoá đơn tạm dạng tab trên cùng.
- **Danh mục, chứng từ:** danh sách bên trái hoặc toàn màn, chi tiết mở ở drawer hoặc trang riêng có breadcrumb; sản phẩm có thư viện ảnh (kéo thả, sắp xếp, ảnh chính); nhập Excel thành trình hướng dẫn từng bước (tải mẫu, tải lên, xem trước, kết quả).
- **Thống kê:** bảng điều khiển dạng lưới thẻ, biểu đồ màu theo bảng màu dữ liệu riêng (không trùng màu trạng thái), chọn kỳ nhanh (hôm nay, 7 ngày, tháng này, tháng trước, tuỳ chọn), so sánh kỳ hiện bằng % và màu.

**Cách làm thiết kế:** FX0 dựng **bảng mẫu thành phần** (một màn hình "Mẫu giao diện" chỉ dùng khi phát triển, hiện mọi thành phần ở cả sáng/tối) để bạn mở xem và góp ý trước khi làm các màn hình nghiệp vụ. Mỗi giai đoạn sau, bạn mở thử và góp ý; tôi không chụp màn hình để tự xem.

## 4. Cấu trúc module

```
omega-book-common          (không đổi)
omega-book-server          (không đổi)
omega-book-client-core     MỚI: tách từ client hiện tại, không phụ thuộc Swing/JavaFX
    api/  config/  session/  export/ (bỏ JFileChooser)  print/  catalog/ImportPreview
    report/ phần tính toán (ReportPeriod, ReportFormat, SummarySheet)
omega-book-client          Swing: giữ chạy được tới khi bỏ, dùng client-core
omega-book-client-fx       MỚI: JavaFX, dùng client-core
```

Hai client chạy song song trong lúc chuyển, cùng server, cùng cấu hình. Người dùng thử được bản JavaFX từng phần mà vẫn có bản Swing để làm việc. Hết giai đoạn cuối thì xoá module Swing và đổi tên `omega-book-client-fx` thành `omega-book-client`.

Trong `omega-book-client-fx` (gói `com.omegabook.fx`, như đã làm ở FX0):

```
app/          Launcher (main), OmegaBookApp: đăng nhập ↔ cửa sổ chính, làm mới quyền, hết phiên, đăng xuất, đóng
theme/        Theme (sáng/tối, áp màu lên mọi cửa sổ), Token (tên màu), ThemeColors, ThemeFile, ThemePreset, Colors, Fonts
ui/           thành phần: Card, KpiTile, StatusBadge, EmptyState, Skeleton, Toasts, Dialogs, Drawer, Overlays,
              MoneyField, DatePickers, FileDialogs, Icons, Images, Motion, Tone, Errors, Ui
concurrent/   Tasks (chạy nền + khoá thao tác), RequestQueue (thay SerialRequestQueue), FxExecutor
view/         khung: ListDetailView, DocumentView, FormDialog, Form, LineEditor, FilterChip, DateRangeFilter,
              ChoiceField, Columns, Action, DetailGrid, EditingCell
shell/        Shell (thanh bên theo quyền, thanh trên), Sidebar, CommandPalette (Ctrl+K), Screens, PlaceholderPage
screens/      login/ home/ settings/ (Giao diện) dev/ (Mẫu giao diện); FX1.. thêm sales/ catalog/ ...
resources/    theme/app.css, theme/theme-default.properties, screens/login/login.fxml, screens/home/home.fxml
```

Bảng quyền của menu chuyển vào `omega-book-client-core` (`com.omegabook.client.menu.Feature`, `Area`), Swing và JavaFX dùng chung. Đăng ký màn hình mới: `Screens.register(Feature.X, () -> new XView())`; chức năng chưa đăng ký hiện trang "Đang chuyển sang giao diện mới — dùng bản cũ".

## 5. Ánh xạ thành phần Swing sang JavaFX

| Swing hiện tại | JavaFX |
|---|---|
| `JFrame` + `setContentPane` đổi màn hình | Một `Stage`, `BorderPane` gốc; vùng giữa đổi `Node` khi chọn menu |
| `Menu`/`MenuItem`/`PopupSubmenu` (tự vẽ, animation) | `TreeView` hoặc `VBox` các `TitledPane`/`Accordion` trong thanh trái, thu gọn bằng `Timeline` |
| `JTable` + `TableModel` | `TableView<T>` + `ObservableList<T>`, cột bằng `TableColumn` và `cellValueFactory` |
| Phân trang tự làm | `Pagination` hoặc thanh trang riêng trong `ListDetailView` |
| `JTabbedPane` | `TabPane` |
| `JOptionPane` | `Alert`, `Dialog<R>` |
| `SwingWorker`, `Background`, `BusyGuard` | `javafx.concurrent.Task` + `Service`; `Tasks.run(...)` khoá nút, hiện tiến trình, báo lỗi |
| `SerialRequestQueue` (Bán hàng) | Giữ thuật toán, chạy kết quả bằng `Platform.runLater` |
| `KeyEventDispatcher` (quét mã vạch) | `Scene.addEventFilter(KeyEvent.KEY_TYPED, ...)`, cùng quy tắc nhận chuỗi số nhanh |
| Toast Raven | `Notification` của AtlantaFX hoặc `Notifications` của ControlsFX |
| FlatLaf `.properties`, `putClientProperty(STYLE)` | CSS: `app.css` + biến của AtlantaFX (`-color-accent-*`) |
| `JFileChooser` | `FileChooser`, `DirectoryChooser` |
| XChart `XChartPanel` | `BarChart`, `LineChart`, `PieChart` |
| `JDateChooser` | `DatePicker` (định dạng dd/MM/yyyy, tiếng Việt) |
| Ảnh sản phẩm (`ImageIcon`, thu nhỏ bằng AWT) | `ImageView` + `Image` nạp nền (`backgroundLoading=true`), bộ nhớ đệm |

## 6. Lộ trình

Mỗi giai đoạn: làm, viết test (TestFX headless + test logic), rà soát, cập nhật README, rồi bạn tự mở thử trước khi sang giai đoạn sau. Số dòng là ước tính.

| GĐ | Nội dung | Màn hình Swing được thay | Ước tính |
|---|---|---|---|
| **FX0** | Nền móng: tách `omega-book-client-core` (Swing vẫn build và chạy như cũ), tạo module FX, theme AtlantaFX + CSS, cửa sổ chính, thanh menu theo quyền, đăng nhập/đăng xuất, kiểm tra quyền định kỳ, đổi sáng/tối, toast, hộp lỗi, chạy nền, ảnh/icon từ classpath, khung `ListDetailView`/`DocumentView`/`FormDialog`/`LineEditor`; TestFX + Monocle trong build | `Application`, `Login_GUI`, `Welcome_GUI`, `MainView`, `gui/menu/*`, `swing/*` | 3.500 |
| **FX1** | Bán hàng: giỏ hàng, quét mã (SP, ISBN, mã vạch), khách hàng, khuyến mãi, voucher, hoá đơn tạm, thanh toán, in hoá đơn PDF; thanh ca thu ngân, mở ca, nộp tiền, kết ca đếm mù | `Sales_GUI`, `CashSessionBar`, `CashDialogs`, `CashCountEditor` | 3.500 |
| **FX2** | Danh mục: Sản phẩm (nhiều ảnh, kéo sắp xếp ảnh, ISBN/mã vạch, in mã vạch, xuất Excel), Nhập từ Excel, Khách hàng, Nhà cung cấp, Thương hiệu | `ProductManagement_GUI`, `ProductImportDialog`, `CustomerManagement_GUI`, `SupplierManagement_GUI`, `BrandManagement_GUI` | 3.500 |
| **FX3** | Đơn bán, Đổi trả (tạo, quản lí), Hoàn tiền | `OrderManagement_GUI`, `CreateReturnOrder_GUI`, `ReturnOrderManagemant_GUI`, `RefundManagement_GUI` | 1.800 |
| **FX4** | Nhập hàng và Kho: đơn đặt hàng, phiếu nhập, nhận hàng, trả NCC, công nợ, tồn kho, thẻ kho, chuyển kho, kiểm kê, xuất huỷ | `PurchaseOrder*`, `GoodsReceipt_GUI`, `ReceiveGoodsDialog`, `SupplierReturn_GUI`, `SupplierPayable_GUI`, `Stock*`, `Stocktake_GUI`, `WriteOff_GUI` | 2.500 |
| **FX5** | Khuyến mãi, Voucher (đợt, sinh/nhập/phát/huỷ mã, khoá nhập sai, in phiếu, xuất Excel) | `Promotion_GUI`, `PromotionEditor`, `Voucher_GUI`, `VoucherBatchEditor` | 2.200 |
| **FX6** | Nhân viên, Vai trò và quyền, phân quyền nhân viên, Phiên đăng nhập; Quỹ tiền mặt: ca thu ngân, kết toán ngày, phiếu cũ, quầy | `EmployeeManagement_GUI`, `RoleManagement_GUI`, `EmployeeAccessDialog`, `AccessViews`, `LoginSession_GUI`, `CashSession_GUI`, `DayClose_GUI`, `LegacyCash_GUI`, `Register_GUI` | 2.400 |
| **FX7** | Thống kê: Doanh thu, Hàng hoá, Khuyến mãi, Voucher, Khách hàng, Nhân viên; biểu đồ JavaFX, ô KPI, chứng từ, xuất Excel | `*Report_GUI`, `ReportDocumentsDialog`, `report/*` phần giao diện | 2.000 |
| **FX8** | Chuyển hẳn: xoá module Swing, đổi tên module FX, bỏ FlatLaf/JCalendar/XChart/toast Raven, `jpackage` bản cài Windows, README, hướng dẫn cài đặt | — | 500 |

**Trạng thái:** FX0 **xong** (12/2026): xem mục 10. FX1 **xong** (12/2026): xem mục 11. FX2 **xong** (12/2026): xem mục 12. FX3..FX8 chưa làm.

Thứ tự ưu tiên màn hình dùng nhiều nhất (Bán hàng, Sản phẩm) lên trước. Nhờ hai client chạy song song, có thể dừng ở bất kỳ giai đoạn nào mà hệ thống vẫn dùng được.

Có thể làm **song song**: sau FX0, các nhóm FX2..FX7 độc lập nhau (mỗi nhóm chỉ dùng khung chung và client-core), nên chia cho nhiều agent làm cùng lúc, mỗi nhóm một bản sao như các giai đoạn 9, 10.

## 7. Quy tắc chung khi chuyển

- **Không đổi nghiệp vụ, được đổi giao diện.** Bố cục, luồng thao tác, cách trình bày làm mới tuỳ ý; nhưng mỗi màn hình mới phải làm được đủ những gì màn hình Swing làm (danh sách kiểm tra lấy từ code Swing và README từng giai đoạn), cùng mã lỗi, cùng thông báo tiếng Việt.
- **Không gọi server trên luồng giao diện.** Mọi lời gọi qua `Tasks`; nút bị khoá trong lúc chờ; lỗi hiện đúng thông báo server.
- **Quyền:** menu, nút ẩn/khoá theo `ClientContext` như hiện nay; server vẫn là nơi kiểm tra cuối cùng.
- **Phím tắt** có thể làm lại cho hợp lí hơn, nhưng Bán hàng phải thao tác được hoàn toàn bằng bàn phím và đầu đọc mã vạch; có bảng phím tắt (phím `?` hoặc F1).
- **Số tiền, ngày** theo định dạng Việt Nam (`1.234.000 ₫`, `dd/MM/yyyy`), dùng chung một bộ định dạng.
- **Không chụp màn hình để tự xem.** Test giao diện bằng TestFX dò node và kiểm tra trạng thái; giao diện do bạn mở thử.

## 8. Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Thiếu chức năng nhỏ khi viết lại (màn hình Bán hàng, Sản phẩm hơn 2.000 dòng mỗi màn hình) | Lập danh sách chức năng từng màn hình trước khi viết; agent rà soát so sánh với bản Swing |
| Máy cửa hàng cấu hình yếu hoặc không có card đồ hoạ | JavaFX tự chuyển sang vẽ bằng phần mềm (`-Dprism.order=sw`); ghi vào hướng dẫn |
| Đầu đọc mã vạch gõ phím rất nhanh | Giữ quy tắc của `SalesKeyDispatcher`, có test TestFX gõ chuỗi nhanh |
| In PDF, mở file | Giữ iText; mở file bằng `HostServices.showDocument` hoặc `Desktop` |
| Font tiếng Việt | Nhúng font (Roboto hoặc Inter) vào jar, nạp bằng `Font.loadFont` |
| iText 5 giấy phép AGPL | Không đổi trong lần này; ghi lại để thay (OpenPDF) sau |

## 9. Quyết định đã chốt

| # | Câu hỏi | Chốt |
|---|---|---|
| Q1 | Phiên bản Java/JavaFX | **JDK 21 + JavaFX 21.0.13 LTS**, không đổi JDK của server |
| Q2 | Cách chuyển | **Module mới `omega-book-client-fx` chạy song song** với Swing, dùng chung `omega-book-client-core`; thay theo giai đoạn, cuối cùng xoá Swing |
| Q3 | Viết màn hình | **Code Java + khung chung**; FXML (Scene Builder) chỉ cho Đăng nhập, Bán hàng, Chào mừng |
| Q4 | Theme | **AtlantaFX Primer** sáng/tối |
| Q6 | Giao diện | **Thiết kế mới hoàn toàn**, không cần giống bản cũ, càng đẹp càng tốt (mục 3a) |
| Q5 | Làm song song nhiều nhóm màn hình sau FX0 | Đề xuất **có** (chưa hỏi; mặc định theo đề xuất) |

## 10. Kết quả FX0

Đã làm đủ phạm vi FX0. Khác so với kế hoạch:

- **AtlantaFX 2.1.0** thay cho 3.0.0 (3.0.0 cần Java 25 và OpenJFX 27). Đã dò mọi lớp/hàm JavaFX mà 2.1.0 gọi: đều có trong OpenJFX 21.
- **Font Inter 4.1** lấy từ gói Maven `flatlaf-fonts-inter` (chỉ dùng file `.otf`, loại thư viện FlatLaf). Chữ số đều (tabular) không bật được trong JavaFX.
- **Màu cấu hình được** (yêu cầu thêm trong lúc làm): trang Giao diện, file của người dùng, bốn mẫu có sẵn, cảnh báo tương phản (mục 3a).
- **Trạng thái ca** trên thanh trên chỉ để xem (quầy của máy này: quầy đã chọn ở bản Swing hoặc quầy duy nhất); mở ca, nộp tiền, kết ca làm ở FX1. Chưa có ô "thông báo" trên thanh trên (chưa có nguồn dữ liệu).
- **Tìm nhanh Ctrl+K** ở FX0 mở màn hình và lệnh; tìm sản phẩm, khách, hoá đơn theo mã thêm khi các màn hình đó được chuyển.
- **Hết phiên**: quay về đăng nhập, cảnh báo hiện ngay trên biểu mẫu (và toast), không dùng hộp thoại chặn như bản Swing.
- **`LineEditor`** thêm dòng theo mã sản phẩm bằng `productByCode` (gõ được mã, ISBN, mã vạch), bản Swing chỉ nhận mã sản phẩm.
- **Font PDF** (`arial-unicode-ms.ttf`) chuyển vào jar của `omega-book-client-core` và nạp từ classpath: in PDF không còn phụ thuộc thư mục làm việc.
- **`mvn javafx:run`** chỉ chạy được khi `omega-book-client-core` đã có trong kho Maven của máy (`mvn install`); cách chạy chắc chắn là `java -jar` (README).

## 11. Kết quả FX1 (Bán hàng, ca thu ngân)

Gói `com.omegabook.fx.screens.sales` (bố cục `sales.fxml`, màu chỉ dùng biến `-ob-*` trong `sales.css`) và `sales.cash`. Đối chiếu với `Sales_GUI`, `CashSessionBar`, `CashDialogs`, `CashCountEditor`, `SalesKeyDispatcher` của bản Swing:

**Khách hàng**
- [x] Gõ số điện thoại: đủ 10 số (hoặc Enter) thì tra; "Không tìm thấy khách hàng có số điện thoại …", "Đã thêm khách hàng …"
- [x] Khách lẻ (F6); khách lẻ không dùng khuyến mãi hoá đơn
- [x] Phải có khách trước khi thêm hàng ("Bạn phải thêm thông tin khách hàng trước tiên")
- [x] Mới: đổi khách khi giỏ còn trống; thêm khách mới ngay tại quầy (quyền Thêm, sửa khách hàng); hiện hạng và điểm

**Giỏ hàng, báo giá**
- [x] Thêm theo mã SP, ISBN, mã vạch (ô tìm + Enter, hoặc máy quét ở mọi chỗ trừ ô nhập chữ); hàng đợi chạy lần lượt nên quét liên tục vẫn đúng thứ tự
- [x] Mới: lưới sản phẩm có ảnh, tìm theo tên/đầu mã, lọc loại, tải thêm, nhãn tồn kho; Enter ở ô tìm theo tên thêm sản phẩm đầu tiên
- [x] Mọi số tiền do server tính; giỏ chỉ đổi khi server nhận; thiếu hàng, sai mã báo đúng câu bản cũ
- [x] "Sản phẩm này được giảm … trên 1 sản phẩm" khi thêm dòng có khuyến mãi sản phẩm
- [x] Sửa số lượng ngay trên dòng, nút +/− và phím +/−; số 0 hỏi "Xóa sản phẩm … ra khỏi giỏ hàng"; số âm bị chặn; nút bỏ dòng, phím Delete
- [x] Dòng hiện mã, VAT, đơn giá sau giảm (giá cũ gạch ngang), thành tiền, khuyến mãi sản phẩm ("không đổi trả"); mới: nhắc tồn kho sau đơn
- [x] Tạm tính, giảm giá sản phẩm, chiết khấu đơn, giảm voucher, khách phải trả
- [x] Khuyến mãi hoá đơn: server chọn tốt nhất; F5 chọn khuyến mãi khác hoặc "Tự chọn tốt nhất"; "Đã áp dụng khuyến mãi và giảm được …"; khuyến mãi không còn hợp lệ thì về tự chọn
- [x] Gợi ý "Mua thêm … để được giảm …", số hàng khuyến mãi không đổi trả, gợi ý bỏ voucher khi khuyến mãi hoá đơn có lợi hơn

**Voucher**
- [x] Kiểm tra định dạng tại máy (`VoucherCodes.checkInput`), mã "có thể gõ sai" vẫn gửi kèm cảnh báo; mỗi hoá đơn một mã; Áp dụng, Bỏ, xoá chữ chưa áp dụng
- [x] Mã không còn dùng được khi đổi giỏ: báo lí do, bỏ mã, tính lại; mã gõ mà chưa áp dụng thì không cho thanh toán
- [x] Chip mã đang áp dụng hiện số tiền giảm, di chuột xem đợt phát hành

**Thanh toán**
- [x] Tiền mặt / ATM; tiền khách đưa; 9 số tiền gợi ý (Alt+1..9); nhân 1000 (Alt+0); tiền thối (hoặc "khách còn thiếu") tính ngay; câu kiểm tra như bản cũ
- [x] Gửi đúng khuyến mãi đang hiện, quầy của máy, mã voucher đang áp dụng, mã đơn tạm
- [x] Không thu theo báo giá cũ: bảng nhớ phiên bản báo giá; báo giá đổi khi bảng đang mở thì số tiền cập nhật và tiền khách đưa bị xoá; voucher vừa bỏ mà chưa tính lại thì chặn (lỗi của giai đoạn 10 không quay lại); bấm nhiều lần chỉ gửi một lần
- [x] Lỗi: thiếu hàng/sai mã, đơn tạm đã xử lí, khuyến mãi không hợp lệ, voucher bị từ chối (bỏ mã, tính lại, "Chưa thanh toán, đã bỏ mã voucher …"), chưa mở ca (mở hộp thoại mở ca, bảng thanh toán vẫn mở để xác nhận lại), chưa chọn quầy (chọn quầy)
- [x] Thành công: "Đã tạo thành công đơn hàng … Tiền trả lại: …", đơn mới ngay; xuất PDF và mở (máy không mở được thì báo nơi lưu); lỗi xuất không ảnh hưởng đơn; mới: thanh "đơn vừa bán" có nút In lại hoá đơn, điểm tích luỹ

**Đơn tạm, huỷ**
- [x] Lưu tạm (F2) có hỏi; đơn tạm đang mở thì cập nhật; đơn đã bị xử lí nơi khác thì báo lưu lại như đơn mới
- [x] Đơn tạm của cửa hàng là các tab (F3 mở danh sách); di chuột xem các dòng; mở đơn tạm tính lại theo giá hiện tại, nhớ voucher (bỏ kèm lí do nếu không còn dùng được); xoá một đơn; xoá toàn bộ đơn tạm của tôi; đơn bị xoá ở máy khác thì đơn đang mở thành đơn mới
- [x] Khác: mở đơn tạm khi giỏ đang có hàng thì hỏi "Lưu tạm và chuyển" (bản cũ bắt huỷ hoặc thanh toán trước)
- [x] Huỷ (F4) có hỏi; đơn tạm đang mở thì xoá trên server

**Ca thu ngân**
- [x] Thanh ca: chưa có quầy / chưa chọn quầy / chưa mở ca / đang mở ca (người mở, giờ mở); tải lại; cập nhật ô trạng thái ca trên thanh trên
- [x] Chọn, đổi quầy, nhớ trên máy theo cửa hàng; cửa hàng có một quầy thì tự chọn
- [x] Mở ca: đếm theo mệnh giá, ghi chú, cảnh báo lệch tiền đầu ca
- [x] Nộp tiền giữa ca: đếm, quản lý xác nhận bằng mật khẩu
- [x] Kết ca đếm mù: tiền để lại mặc định của cửa hàng, tiền nộp tính ngay, người đồng kiểm (không được là chính mình), hỏi lại, kết quả (chênh lệch, cần duyệt), giải trình chênh lệch, in phiếu PDF; kết ca hộ cho người có quyền quản lý quỹ
- [x] F10 mở ca, hoặc menu nộp tiền / kết ca / đổi quầy

**Chung**
- [x] Phím tắt chỉ bắt khi màn hình Bán hàng đang hiện; hiện lại thì tải lại ca và đơn tạm
- [x] Đơn đang lập giữ khi chuyển màn hình, mất khi đăng nhập lại; đăng xuất khi quầy còn ca đang mở thì nhắc (bản cũ nhắc trong câu hỏi đăng xuất)
- [x] Bảng phím tắt (F1 hoặc ?)

Khác hoặc chưa chuyển:
- **Phím Thanh toán là F9** (Ctrl+Enter cũng được); F1 là bảng phím tắt theo yêu cầu thiết kế. Thu ngân quen bản cũ cần biết.
- Thứ tự Tab tự đặt của bản cũ (tìm → SĐT → tiền khách đưa) không làm lại: ô tiền khách đưa nằm trong ngăn thanh toán và tự có con trỏ khi mở.
- Đổi điểm tích luỹ lúc bán: bản cũ không có, FX1 giữ như cũ (chỉ hiện điểm của khách và điểm được cộng).
- Thêm: các kết quả về muộn của đơn cũ (sau khi huỷ, thanh toán, đổi đơn) bị bỏ; bản Swing có thể áp nhầm báo giá đang chạy vào đơn mới sau khi huỷ.

Thêm vào khung chung (chỉ thêm, không đổi hành vi cũ): `Shell.addLogoutWarning(Supplier<String>)` (đăng xuất từ menu người dùng và Ctrl+K hỏi lại khi có lời nhắc; không có lời nhắc thì như trước) và một dòng `Screens.register(Feature.SALES, SalesScreen::create)`.

## 12. Kết quả FX2 (Danh mục)

Màn hình: `screens.catalog.products.ProductsView` (+ `ProductEditor`, `ProductGallery`, `ProductExport`), `screens.catalog.importer.ImportWizard`, `customers.CustomersView`, `suppliers.SuppliersView`, `brands.BrandsView`; đăng ký trong `Screens`. Khung chung chỉ thêm `ListQuery.value(Filter)` (đọc giá trị của bộ lọc tự viết). Không sửa server.

Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Sản phẩm** (`ProductManagement_GUI`)
- [x] Tìm theo tên (chứa, không dấu) và theo mã sản phẩm/ISBN/mã vạch: gộp một ô, chữ trông như mã thì tìm theo mã
- [x] Lọc loại → thể loại sách / loại văn phòng phẩm, hết hàng ở cửa hàng; thêm lọc thương hiệu (bản Swing không có)
- [x] Chia trang 50 dòng; cột giá bán, giá vốn, tồn cửa hàng, toàn chuỗi; thêm ảnh chính thu nhỏ
- [x] Thêm, sửa cần `PRODUCT_EDIT` (không quyền: không hiện nút); không đổi được loại của sản phẩm đã có
- [x] Kiểm tra trên máy, cùng lời nhắn: tên, giá bán > 0 (giá bìa), VAT 0–100, tác giả, NXB, năm 1900..năm nay, ngôn ngữ, số trang > 0, xuất xứ, màu (≤ 255), chất liệu, trọng lượng > 0, chưa chọn thương hiệu
- [x] ISBN, mã vạch: bỏ trống được; sai định dạng/số kiểm tra báo trên máy (dùng `ProductCodes` như server); lỗi server `errors.isbn`, `errors.barcode` (trùng sản phẩm khác) và các trường khác hiện dưới đúng ô
- [x] Ảnh: tối đa 10, JPEG/PNG/GIF ≤ 5 MB, ≤ 40 triệu điểm ảnh, báo từng file bị từ chối; thêm (nút hoặc kéo thả), xoá, chuyển trái/phải, kéo để đổi chỗ, đặt ảnh chính; chỉ lưu khi bấm lưu; thứ tự lưu như Swing (xoá → tải lên → sắp xếp nếu cần; ảnh đã bị xoá ở nơi khác thì bỏ qua); lỗi ở bước ảnh: sản phẩm vẫn lưu, báo bước lỗi
- [x] Thêm xong danh sách chỉ còn sản phẩm mới; sửa xong cập nhật chi tiết và dòng
- [x] Tồn từng cửa hàng (bán được, hàng lỗi, tối thiểu): nằm luôn trong chi tiết thay cho hộp thoại riêng
- [x] Xuất Excel theo loại/danh mục (mặc định theo bộ lọc), tên file DanhSachSach/DanhSachVanPhongPham/DanhSachSanPham, ghi người xuất, "Không có sản phẩm nào thuộc loại đã chọn"
- [x] In tem mã vạch `MaVach_<mã>.pdf` rồi mở file; máy không mở được thì báo
- [x] Nút Nhập từ Excel cần `PRODUCT_IMPORT`; nhập xong tải lại danh sách
- [ ] Hỏi "ghi đè?" khi file đã có: hộp thoại lưu file của hệ điều hành đã hỏi

**Nhập từ Excel** (`ProductImportDialog`)
- [x] Tải file mẫu (ghi file tạm rồi đổi tên); chặn file > 50 MB trên máy (kèm gợi ý giảm ảnh); chỉ nhận `.xlsx`
- [x] Tải lên có vòng chờ và chữ "Đang tải lên … và kiểm tra (file nhiều ảnh có thể mất vài phút)"; lần kiểm tra cũ chưa nhập bị huỷ sau khi tải file mới thành công (hỏi trước)
- [x] File sai mẫu (`IMPORT_FILE_INVALID`) liệt kê từng vấn đề; `FILE_TOO_LARGE`
- [x] Tóm tắt, hạn giữ kết quả, cảnh báo cùng file đã nhập ở lần trước; trạng thái lần nhập
- [x] Hai sheet (số dòng trên thẻ), lọc Tất cả/Hợp lệ/Lỗi/Cảnh báo/Bỏ qua (thành các ô đếm bấm được), cột Dòng, Trạng thái (màu), Tên, ISBN/Mã vạch, Giá, Ảnh, Thông báo
- [x] Thông báo của dòng chọn; ảnh của dòng tải nền (ảnh tạm đã xoá thì báo)
- [x] "Nhập N dòng hợp lệ" hỏi lại đúng câu bản Swing; kết quả; `IMPORT_ALREADY_COMMITTED` (xem lại kết quả), `IMPORT_NOT_COMMITTABLE`, mất kết nối/hết 5 phút (tải lại trạng thái)
- [x] Tải file lỗi `<tên>-loi.xlsx`; Huỷ lần nhập; đang chạy thì không đóng; còn dòng hợp lệ chưa nhập thì hỏi rồi huỷ ở nền

**Khách hàng** (`CustomerManagement_GUI`)
- [x] Tìm mã/số điện thoại/tên; lọc giới tính, hạng, độ tuổi; xuất Excel đúng danh sách đang lọc (trống thì báo)
- [x] Thêm, sửa cần `CUSTOMER_EDIT`; khách vãng lai không sửa được (nút khoá kèm lí do)
- [x] Số điện thoại `0[235789]` + 8 số (bỏ khoảng trắng); ngày sinh bắt buộc, không sau hôm nay; trùng số điện thoại (`PHONE_NUMBER_IN_USE`) hiện dưới ô
- [x] Điểm, hạng; thêm thanh tiến độ và số điểm còn thiếu để lên hạng sau

**Nhà cung cấp** (`SupplierManagement_GUI`), **Thương hiệu** (`BrandManagement_GUI`)
- [x] Danh sách, tìm, thêm, sửa theo `SUPPLIER_EDIT` / `BRAND_EDIT`
- [x] Chiết khấu sách mặc định 0–100, số ngày nợ (số nguyên 0–365), điện thoại, email, mã số thuế (bỏ trống được)
- [x] Thương hiệu: tên, quốc gia; chi tiết có số văn phòng phẩm của thương hiệu

Khác thêm: hộp thoại biểu mẫu của Danh mục tự cao lên khi hiện lời nhắn lỗi (`DialogFit`), vì cửa sổ hộp thoại của JavaFX không tự đổi cỡ và nút xác nhận có thể bị cắt; nên đưa vào `FormDialog` của khung chung.

