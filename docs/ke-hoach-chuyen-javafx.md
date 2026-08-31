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

- **Màu:** nền trung tính sáng (`#F5F6F8`) / tối (`#111418`), bề mặt thẻ trắng / `#1A1E23`; màu nhấn **xanh lam đậm** (`#304B8E` chế độ sáng, `#8FA8E3` chế độ tối; FX0 dùng xanh chàm `#4F46E5`/`#818CF8`, đổi theo yêu cầu sau FX7) trên nền AtlantaFX Primer; màu trạng thái thống nhất: thành công xanh lá, cảnh báo cam, lỗi đỏ, thông tin xanh dương, trung tính xám. Mặc định và bốn mẫu có sẵn đều đạt tương phản WCAG AA ở cả hai chế độ (có test kiểm tra).
- **Màu cấu hình được, dễ thay đổi:** mọi màu (nền ứng dụng, thẻ, thanh bên, thanh trên, chữ, viền, màu nhấn, màu trạng thái; riêng cho sáng và tối) là biến thiết kế đặt tên, không viết cứng trong code. Mặc định nằm ở một file có chú thích trong module FX; người dùng ghi đè bằng file trong thư mục cấu hình người dùng (không cần build lại) hoặc ở trang **Giao diện** trong ứng dụng: chọn màu bằng bảng màu, vài mẫu có sẵn, xem trước ngay, Lưu, Khôi phục mặc định, cảnh báo khi chữ khó đọc trên nền đã chọn.
- **Chữ:** **Inter 4.1** (chốt ở FX0, nhúng trong jar); thang cỡ chữ cố định (12, 13, 14 nội dung, 16, 20, 24, 32 tiêu đề / số lớn). Chữ số đều (tabular) không bật được: JavaFX không hỗ trợ tính năng OpenType `tnum`; cột tiền căn phải để số vẫn thẳng hàng.
- **Khoảng cách và bo góc:** lưới 4 px (4, 8, 12, 16, 24, 32); bo góc 8 (ô nhập, nút), 12 (thẻ), 16 (hộp thoại); bóng đổ nhẹ hai mức.
- **Thành phần:** thẻ (card), ô số liệu (KPI tile có mũi tên tăng/giảm), nhãn trạng thái dạng viên thuốc (badge), bảng gọn có hàng sọc nhẹ + thanh công cụ trên bảng (tìm, lọc dạng chip, cột), trạng thái rỗng có hình minh hoạ và nút hành động, khung xương (skeleton) khi đang tải, toast góc màn hình, ngăn kéo bên phải (drawer) cho chi tiết/sửa nhanh, hộp thoại xác nhận rõ hậu quả.
- **Icon:** một bộ duy nhất (Material Design 2 hoặc Feather qua Ikonli), cùng nét.
- **Chuyển động:** ngắn (150–200 ms) cho mở drawer, toast, đổi trang; tắt được.

**Đổi màu (đã làm ở FX0):**

- Trong ứng dụng: menu người dùng (góc phải trên) → **Giao diện**. Chọn sáng/tối, mẫu màu (Mặc định, Ấm, Xanh dịu, Tối sâu), chỉnh từng màu bằng bảng màu; thay đổi hiện ngay. **Lưu** ghi file, **Bỏ thay đổi** đọc lại file, **Khôi phục mặc định** bỏ mọi màu tự chọn. Màu đang chỉnh là của chế độ đang dùng. Trang báo cặp chữ/nền nào chưa đạt WCAG AA.
- Bằng file, không cần build lại: `~/.omegabook/theme.properties` (Windows: `%USERPROFILE%\.omegabook\theme.properties`; đổi chỗ bằng `-Domega.theme.file=...`). Mỗi dòng `<light|dark>.<tên màu>=#RRGGBB` (hoặc `#RRGGBBAA`, `rgb(...)`, tên màu CSS). Khoá hoặc màu sai bị bỏ qua (ghi cảnh báo vào log), ứng dụng vẫn chạy. Khởi động lại ứng dụng để nạp file sửa tay.
- Màu mặc định và chú thích từng khoá: `omega-book-client-fx/src/main/resources/com/omegabook/fx/theme/theme-default.properties`. Tên màu: `app.background`, `surface`, `surface.muted`, `sidebar.background`, `sidebar.text`, `topbar.background`, `text.primary`, `text.secondary`, `border`, `accent`, `accent.text`, `accent.hover`, `accent.subtle`, `sidebar.selected`, `success`, `warning`, `danger`, `info`, `neutral`, `success.subtle`, `warning.subtle`, `danger.subtle`, `info.subtle`, `neutral.subtle`, `shadow`, màu biểu đồ `chart.1` … `chart.6`, `chart.compare` (kỳ so sánh). Các khoá `accent.hover`, `accent.subtle`, `sidebar.selected`, `*.subtle` tự tính từ màu gốc nếu không ghi.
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

**Trạng thái:** FX0 **xong** (12/2026): xem mục 10. FX1 **xong** (12/2026): xem mục 11. FX2 **xong** (12/2026): xem mục 12. FX3 **xong** (12/2026): xem mục 13. FX4 **xong** (12/2026): xem mục 14. FX5 **xong** (12/2026): xem mục 15. FX6 **xong** (12/2026): xem mục 16. FX7 **xong** (12/2026): xem mục 17. FX8 **một phần** (12/2026): bộ cài `jpackage` cho macOS, Windows, Linux kèm trình cập nhật tự tải bản JavaFX đã ký từ server (`omega-book-launcher`, `packaging/`, README mục Cài ứng dụng máy quầy và Phát hành bản máy quầy); phần xoá module Swing tạm hoãn: vẫn giữ client Swing.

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
- [x] Tiền mặt / ATM; tiền khách đưa; tiền thối (hoặc "khách còn thiếu") tính ngay; câu kiểm tra như bản cũ. Khác bản cũ (đổi sau FX7): bỏ số tiền gợi ý và ô gõ số tiền, thu ngân chọn số tờ của từng mệnh giá VND khách đưa (bấm tờ tiền hoặc Alt+1..9, Alt+0 để thêm; nút − hoặc Alt+Shift+số để bớt; Alt+Backspace xoá hết), kèm cách thối bằng ít tờ nhất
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

## 13. Kết quả FX3 (Đơn bán, đổi trả, hoàn tiền)

Màn hình: `screens.orders.bills.BillsView`, `screens.orders.create.CreateReturnView` (+ `ReturnDraft`, `LineRow`), `screens.orders.returns.ReturnsView` (+ `ApproveDialog`), `screens.orders.refunds.RefundsView`; phần dùng chung của gói ở `screens.orders` (`OrderText`, `OrderParts`, `OrderExcel`, `OrderFiles`, `OrdersNav`, `TextFilter`, `orders.css`). Đăng ký trong `Screens` (bốn dòng). Khung chung không sửa gì khác. Không sửa server.

Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Quản lí đơn bán** (`OrderManagement_GUI`)
- [x] Danh sách hoá đơn mới nhất trước, chia trang ở server; cột mã, ngày mua, nhân viên, khách, SĐT, thanh toán, khách trả, số đơn đổi trả (nhãn "N đơn")
- [x] Lọc mã hoá đơn (ô tìm), mã/tên/SĐT khách, khoảng ngày mua (ngày đầu sau ngày cuối thì báo), năm khoảng tổng tiền như bản Swing
- [x] Chi tiết: cửa hàng, nhân viên, khách, thanh toán, tiền khách đưa/tiền thối, khuyến mãi hoá đơn, voucher (mã và tiền giảm), điểm tích luỹ, các dòng (đơn giá, giảm giá, thành tiền, khuyến mãi của dòng, "không đổi trả"), tạm tính → khách trả
- [x] In lại hoá đơn PDF rồi mở; máy không mở được thì báo "Đã lưu hóa đơn tại …"; lỗi "Không thể xuất file hóa đơn: …"
- [x] Xuất Excel mọi hoá đơn khớp bộ lọc (không chỉ trang đang xem), `DanhSachHoaDon.xlsx`, ghi người xuất; "Không có hóa đơn nào khớp điều kiện lọc"
- [x] Thêm: nút "Tạo đổi trả" (quyền `RETURN_CREATE`) mở Tạo đơn đổi trả với hoá đơn đang xem được tìm sẵn
- [ ] Nhấp đúp vào hoá đơn để in: bấm một dòng mở ngăn kéo chi tiết, nút "In lại hoá đơn" nằm trong đó
- [ ] Không có hoá đơn khớp vẫn ghi file Excel rỗng: nay chỉ báo, không ghi file

**Tạo đơn đổi trả** (`CreateReturnOrder_GUI`), thành bốn bước: Hoá đơn → Hàng trả → Hình thức → Xác nhận, cột bên phải luôn hiện số tiền
- [x] Tìm hoá đơn theo mã (Enter hoặc nút Tìm); thẻ hoá đơn có khách, khách đã trả, hạn đổi trả (tính cả ngày đó), nhãn "Còn được đổi trả"/"Không đổi trả được" kèm lí do (quá 7 ngày, đã đổi trả hết) và không đi tiếp được
- [x] Mỗi dòng: đã mua, đã đổi trả, còn lại, tiền hoàn/1 SP; "SL trả" 0..còn lại, "Nguyên vẹn" 0..SL trả (phần còn lại là hàng lỗi, hiện ngay số hàng lỗi), nguyên vẹn tự tăng theo SL trả như bản Swing; thêm nút "Trả hết"
- [x] Hàng khuyến mãi không đổi trả: chỉ đổi hàng lỗi 1-1 (nguyên vẹn luôn 0), đơn tự chuyển "Đổi hàng", tự thêm hàng đổi cùng số lượng, không bỏ riêng được (đặt SL trả về 0); câu nhắc như bản Swing
- [x] Trả hàng (hoàn tiền) / Đổi hàng; đổi hàng: nhập mã sản phẩm, ISBN hoặc mã vạch + số lượng, cộng dồn khi thêm lại cùng mã, chỉ thêm khi server tính được giá (đủ tồn), bỏ dòng; chuyển về Trả hàng thì bỏ hàng đã chọn
- [x] Số tiền do server tính (`/api/returns/quote`) mỗi khi đổi lựa chọn (gom các lần bấm liên tục): tiền hàng trả, tiền hàng đổi, hoàn cho khách (xanh) hoặc khách trả thêm (cam) hoặc không phát sinh tiền; chưa tính xong thì không gửi được đơn
- [x] Lí do bắt buộc (≤ 500 kí tự); tài khoản ngân hàng chỉ hiện và chỉ bắt buộc khi có tiền hoàn (ngân hàng, số tài khoản 6–20 chữ số bỏ khoảng trắng, chủ tài khoản); lỗi hiện dưới từng ô, lỗi kiểm tra của server cũng vậy
- [x] Ghi chú voucher: trả hết hoá đơn thì mã được khôi phục khi đơn được xác nhận (nếu còn hạn), phần giảm voucher không hoàn bằng tiền
- [x] Tạo xong: câu báo như bản Swing (hoàn qua chuyển khoản, khách trả thêm khi xác nhận, xác nhận tại "Quản lí đơn đổi trả"); thêm In phiếu, Mở danh sách đơn đổi trả, Lập đơn khác cho hoá đơn này, Hoá đơn khác
- [x] Hoá đơn vừa hết hạn, quầy khác vừa trả hết số lượng, hoá đơn không còn: báo lỗi rồi tự tải lại hoá đơn
- [ ] Tìm hàng đổi theo tên sản phẩm: chỉ theo mã/ISBN/mã vạch như bản Swing (máy quét dùng được ở ô mã)

**Quản lí đơn đổi trả** (`ReturnOrderManagemant_GUI`)
- [x] Tìm mã đơn, hoá đơn, SĐT, tên khách; lọc loại, trạng thái, hoàn tiền, khoảng ngày lập; cột hoàn cho khách / khách trả thêm để trống khi bằng 0; nhãn màu cho loại, trạng thái, hoàn tiền
- [x] Chi tiết: hàng khách trả (SL, nhập lại kho, hàng lỗi, tiền hoàn), hàng khách nhận (đơn giá, giảm/SP, thành tiền), lí do, tài khoản hoàn, trạng thái hoàn tiền (hạn chót, người hoàn, mã giao dịch), người xử lí và lúc nào, điểm tích luỹ thay đổi; số tiền nổi bật (và đã thu bằng gì)
- [x] Xác nhận / Từ chối cần `RETURN_APPROVE`, chỉ đơn đang chờ; đơn hệ thống cũ chỉ từ chối được (nút xác nhận khoá kèm lí do)
- [x] Xác nhận: hộp thoại liệt kê việc sẽ xảy ra (nhập lại kho, xuất hàng đổi, thu thêm, chuyển kế toán hoàn); khách trả thêm thì chọn Tiền mặt/ATM; gửi quầy của máy này; chưa mở ca/chưa chọn quầy thì kèm gợi ý mở ca ở màn hình Bán hàng
- [x] Từ chối hỏi lại ("Kho, điểm và tiền không thay đổi")
- [x] Người khác vừa xử lí đơn (`RETURN_ORDER_NOT_PENDING`) hoặc lỗi khác: báo lỗi, tải lại danh sách và hiện trạng thái mới nhất của đơn (kể cả khi đơn không còn trong trang đang lọc)
- [x] In phiếu đổi trả PDF ở mọi trạng thái; kế toán chỉ xem và in

**Hoàn tiền** (`RefundManagement_GUI`, quyền `REFUND_PROCESS`)
- [x] Chờ hoàn tiền (xếp theo hạn chót) / Đã hoàn tiền; cột như bản Swing; quá hạn tô đỏ kèm "Quá hạn"; dòng tóm tắt "N khoản chờ hoàn, M khoản quá hạn trong trang"; thêm ô số liệu (số khoản, quá hạn, tổng tiền trong trang)
- [x] Chi tiết có số tiền lớn, tài khoản nhận tiền với nút chép từng ô; nút "Sao chép số tài khoản"
- [x] "Đã chuyển khoản": hộp thoại có số tiền, tài khoản, mã giao dịch bắt buộc (≤ 100 kí tự); "Đã ghi nhận hoàn tiền cho đơn …"; khoản đã được người khác hoàn thì báo, đóng chi tiết cũ và tải lại
- [x] Xuất Excel danh sách đang xem (mọi trang), `ChoHoanTien.xlsx`/`DaHoanTien.xlsx`

Khác hoặc chưa chuyển:
- Lối tắt tìm hoá đơn trong `Ctrl+K` chưa có (cần sửa bảng lệnh của khung chung); mở Tạo đổi trả từ Quản lí đơn bán dùng nút trong chi tiết.
- Số liệu quá hạn và tổng tiền của Hoàn tiền tính trong trang đang xem như bản Swing (server chưa có API tổng).

Thêm vào khung chung: không (chỉ đăng ký bốn màn hình trong `Screens`). `AppFlowTest` đổi chỗ kiểm tra màn hình chờ chuyển của Quản lí đơn bán thành kiểm tra màn hình thật.

## 14. Kết quả FX4 (Nhập hàng và kho)

Màn hình mới ở `com.omegabook.fx.screens.purchasing` (Đơn đặt hàng, Nhận hàng, Trả hàng NCC, Công nợ NCC) và `com.omegabook.fx.screens.inventory` (Tồn kho, Thẻ kho, Chuyển kho, Kiểm kê, Xuất huỷ, cùng các mảnh dùng chung: bộ lọc chứng từ, dòng các bước trạng thái, tổng tiền lớn, `stock.css` chỉ dùng biến màu `-ob-*`). Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Đơn đặt hàng** (`PurchaseOrderManagement_GUI`, `PurchaseOrderEditor`)
- [x] Lọc trạng thái, nhà cung cấp, cửa hàng (khi xem được hơn một cửa hàng), khoảng ngày; tìm theo mã đơn/tên NCC
- [x] Lập, sửa nháp (`PURCHASE_ORDER_MANAGE`, chỉ đơn của cửa hàng mình): chọn NCC (hiện chiết khấu, số ngày nợ), thêm dòng theo mã/ISBN/mã vạch, sách lấy chiết khấu mặc định, hàng khác lấy giá vốn; đổi NCC thì dòng đang theo chiết khấu cũ chuyển sang chiết khấu mới; sửa chiết khấu hoặc giá nhập trên dòng; tổng tiền dự kiến cỡ lớn
- [x] "Thêm hàng sắp hết (gợi ý)" từ `reorderSuggestions`, bỏ dòng đã có, báo khi không có gì để thêm
- [x] Sửa nháp tải lại đơn trước; đơn không còn là nháp thì báo và không mở
- [x] Đặt hàng (hỏi lại, kèm tổng tiền), đóng đơn đang nhận (hỏi lí do, nói rõ số chưa giao), huỷ đơn nháp/đã đặt chưa nhận lần nào (hỏi lí do); nút khoá kèm lí do khi không đúng cửa hàng hoặc đã nhận hàng
- [x] Chi tiết: dòng các bước, tổng tiền, giá trị đã nhận, còn chờ giao, tiến độ nhận từng dòng, các phiếu nhập kho của đơn; câu thông báo như bản Swing

**Nhận hàng** (`GoodsReceipt_GUI`, `ReceiveGoodsDialog`)
- [x] Danh sách phiếu nhập (lọc NCC, cửa hàng, ngày), chi tiết dòng nhận đạt, hỏng/thiếu, ghi chú
- [x] "Nhận hàng theo đơn": chọn trong các đơn Đã đặt/Đang nhận của cửa hàng (cũ nhất trước); không có đơn thì báo; cũng mở được từ chi tiết đơn đặt hàng
- [x] Bảng đặt – đã nhận – còn lại – nhận đạt – hỏng/thiếu – còn sau lần này, mặc định nhận đủ số còn lại; "Nhận đủ tất cả", "Xoá số nhận"; số hoá đơn NCC, ghi chú
- [x] Kiểm tra như bản Swing: không âm, không nhận quá số còn lại (server cũng chặn `RECEIPT_QUANTITY_EXCEEDED`), hỏng/thiếu cần ghi chú, phải nhận ít nhất một sản phẩm; chỉ gửi dòng có số; luôn tải lại đơn trước khi mở

**Trả hàng NCC** (`SupplierReturn_GUI`)
- [x] Danh sách, chi tiết; lập phiếu (`SUPPLIER_RETURN_CREATE`): NCC, lí do, dòng hàng có cột "Lấy từ" (bán được/hàng lỗi); hỏi lại trước khi xuất kho và trừ công nợ; báo giá trị trừ công nợ

**Công nợ NCC** (`SupplierPayable_GUI`)
- [x] Danh sách toàn chuỗi, lọc "chỉ còn nợ"/tất cả, tìm; ba ô tổng (phải trả, quá hạn, số NCC còn nợ); dòng quá hạn tô đỏ, nhãn tình trạng
- [x] Sổ chi tiết công nợ có chia trang, số tiền có dấu, số dư sau từng dòng
- [x] Thanh toán (`PAYABLE_PAY`): mặc định phần quá hạn (không thì toàn bộ), nút "Trả phần quá hạn"/"Trả hết", giải thích trừ nợ cũ nhất trước, số tiền > 0 và không quá công nợ (báo dưới ô; lỗi `PAYMENT_EXCEEDS_BALANCE` của server cũng hiện dưới ô), chuyển khoản không có mã giao dịch thì hỏi lại

**Tồn kho** (`StockLevel_GUI`)
- [x] Cửa hàng mặc định (cửa hàng gốc nếu xem được), chọn cửa hàng khác khi có quyền; lọc loại, "chỉ hàng cần nhập thêm"; tìm mã/tên; dòng dưới tồn tối thiểu tô đỏ, thêm nhãn tình trạng
- [x] Đặt tồn tối thiểu (`STOCK_LEVEL_EDIT`, chỉ ở cửa hàng mình; số nguyên 0–100.000); xem thẻ kho của sản phẩm ở cửa sổ riêng (không chặn); xuất Excel `TonKho.xlsx` đúng bộ lọc, cùng cột với bản Swing
- [x] Thêm: chi tiết có các số tồn, giá trị tồn và 10 dòng thẻ kho gần nhất

**Thẻ kho** (`StockCard_GUI`)
- [x] Thẻ kho: lọc cửa hàng (thêm "Tất cả cửa hàng" khi xem được nhiều nơi), mã sản phẩm, nghiệp vụ, kho, mã chứng từ, khoảng ngày; số nhập/xuất có dấu và màu, tồn sau in đậm; xuất Excel `TheKho.xlsx`
- [x] Nhập – xuất – tồn: cửa hàng, kho, từ ngày (mặc định đầu tháng) – đến ngày (hôm nay), kiểm tra ngày, "Không có phát sinh hay tồn kho trong kỳ", dòng tổng, xuất Excel `NhapXuatTon.xlsx` (phải xem báo cáo trước)

**Chuyển kho** (`StockTransfer_GUI`)
- [x] Lọc trạng thái, cửa hàng, ngày; dòng các bước; chi tiết thực nhận và lệch từng dòng
- [x] Lập phiếu (`TRANSFER_CREATE`): chỉ chọn cửa hàng khác ("Không có cửa hàng nào khác để chuyển hàng tới"), xuất kho ngay
- [x] Nhận hàng (`TRANSFER_RECEIVE`, chỉ cửa hàng nhận): số thực nhận mặc định bằng số chuyển, 0..số chuyển, nhận thiếu cần ghi chú, tổng thiếu; tải lại phiếu trước khi mở
- [x] Huỷ phiếu đang chuyển (`TRANSFER_CANCEL` ở cửa hàng chuyển): hỏi lí do, hàng về lại kho cửa hàng chuyển

**Kiểm kê** (`Stocktake_GUI`)
- [x] Mở phiếu (`STOCKTAKE_OPEN`): toàn bộ, theo loại, hoặc danh sách mã (cách nhau bởi dấu phẩy, chấm phẩy, khoảng trắng, xuống dòng; bỏ trùng); ghi chú
- [x] Đếm (`STOCKTAKE_COUNT`, chỉ cửa hàng gốc) trên bảng đếm riêng: quét/gõ mã rồi Enter để +1 (thêm: mã vạch/ISBN được hỏi server ra mã sản phẩm), sửa thực đếm (để trống: chưa đếm) và nguyên nhân, dòng sửa chưa lưu được tô và ghi "chưa lưu", lọc dòng chưa đếm/bị lệch/chưa lưu; lưu chỉ gửi dòng đã sửa, bảng vẫn mở để đếm tiếp; đóng khi còn dòng chưa lưu thì hỏi
- [x] Cân bằng (`STOCKTAKE_BALANCE`, mọi cửa hàng có quyền): tải lại phiếu, lệch chưa ghi nguyên nhân thì liệt kê (tối đa 10 mã), chưa đếm sản phẩm nào thì báo, hỏi lại với số thừa/thiếu như bản Swing; huỷ phiếu hỏi lại
- [x] Chi tiết: đã đếm x/y, thừa, thiếu (số lượng và tiền), chênh lệch tô xanh/đỏ, cảnh báo còn dòng lệch chưa ghi nguyên nhân
- [ ] Lưu số đếm ngay trong chi tiết rồi cân bằng một lần (bản Swing hỏi "Lưu số đếm rồi cân bằng kho?"): ở FX số đếm chỉ sửa trong bảng đếm, đóng bảng đếm là đã lưu hoặc đã bỏ, nên không còn trường hợp này

**Xuất huỷ** (`WriteOff_GUI`)
- [x] Danh sách, chi tiết; lập phiếu (`WRITE_OFF_CREATE`): lí do, dòng hàng mặc định lấy từ hàng lỗi (quét lại cùng mã cộng vào đúng dòng), đổi được sang hàng bán được; hỏi lại "không khôi phục được"; báo giá trị

Khác hoặc lưu ý:
- Các thao tác mở hộp thoại (sửa nháp, nhận hàng, nhận chuyển kho, đếm, cân bằng) đều tải lại chứng từ trên luồng nền rồi mới mở, bấm nhiều lần chỉ mở một hộp thoại; thao tác trên chi tiết khoá nút khi đang gửi.
- Thông báo (toast) của cửa sổ thẻ kho riêng hiện ở cửa sổ chính.

Bổ sung vào khung chung (chỉ thêm, không đổi hành vi cũ): `ListDetailView.drawerWidth()` (chứng từ nhiều cột cần ngăn kéo rộng hơn 480), `LineEditor.defaultBucket(StockBucket)` (loại hàng mặc định của dòng thêm bằng mã, để xuất huỷ mặc định hàng lỗi mà quét lại vẫn cộng dồn đúng dòng); `Screens.registerBuiltIn()` thêm chín dòng đăng ký.

## 15. Kết quả FX5 (Khuyến mãi, voucher)

Màn hình mới ở `com.omegabook.fx.screens.promotions`: `program` (Chương trình khuyến mãi) và `voucher` (Voucher), cùng các mảnh dùng chung của nhóm (ô chọn cửa hàng theo quyền, nơi hiện lỗi theo tên trường cho cả lỗi trên máy và lỗi `VALIDATION_FAILED` của server, phần chi tiết, ô số liệu, khung xem trước, dòng thời gian, `promotions.css` chỉ dùng biến màu `-ob-*`). Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Chương trình khuyến mãi** (`Promotion_GUI`, `PromotionEditor`)
- [x] Danh sách chung cho khuyến mãi sản phẩm và hoá đơn (bản Swing tách hai thẻ): lọc loại, trạng thái, cửa hàng; tìm mã/tên; cột mức giảm, điều kiện ngắn, khoảng ngày, nơi áp dụng, nhãn trạng thái màu
- [x] Chi tiết trong ngăn kéo: câu tóm tắt chương trình làm gì, ô số liệu (mức giảm, số sản phẩm hoặc đơn tối thiểu, khoảng ngày và "còn bao lâu"), thông tin, cảnh báo (trùng chương trình, dưới giá vốn), bảng sản phẩm tô giá dưới giá vốn, lịch sử dạng dòng thời gian
- [x] Thêm khuyến mãi sản phẩm / hoá đơn (`PROMOTION_MANAGE`): biểu mẫu chia phần Thông tin, Mức giảm, Điều kiện (hoá đơn) hoặc Đổi trả (sản phẩm), Thời gian, Nơi áp dụng; khung xem trước bên phải viết thành câu ("Giảm 10% tối đa 50.000 ₫ cho đơn từ 300.000 ₫ tại 3 cửa hàng") cập nhật khi gõ; mặc định hôm nay → 7 ngày, toàn chuỗi nếu có quyền mọi cửa hàng (không thì cửa hàng gốc, ô cửa hàng không có quyền bị khoá)
- [x] Sản phẩm: thêm theo mã/ISBN/mã vạch (báo dưới ô khi trùng hoặc không thấy), "Thêm theo bộ lọc…" (loại, tên, thể loại, NXB, loại VPP, thương hiệu), bỏ dòng chọn, bỏ hết
- [x] Kiểm tra trên máy cùng lời nhắn với bản Swing; lỗi server theo trường (`endedDate`, `discount`...) hiện dưới đúng ô, hộp thoại vẫn mở
- [x] Sửa: tải lại chương trình trước; nháp/sắp diễn ra sửa hết, đang diễn ra chỉ sửa tên, mô tả, ngày kết thúc, cho đổi trả (các ô khác khoá, có lời giải thích); không còn sửa được thì báo
- [x] Kích hoạt (hỏi lại kèm tối đa 8 cảnh báo), Dừng (hỏi lí do), Xoá nháp (hỏi lại); nút khoá kèm lí do khi thiếu quyền ở một cửa hàng của chương trình (toàn chuỗi cần quyền mọi cửa hàng)

**Voucher** (`Voucher_GUI`, `VoucherBatchEditor`)
- [x] Danh sách đợt: lọc trạng thái, cửa hàng; tìm mã/tên; cột mức giảm, đơn tối thiểu, hạn dùng, nơi áp dụng, thanh tiến độ mã xếp chồng (đã dùng, đã phát hành, hết hạn, đã huỷ trên tổng; chưa phát hành để nền) kèm dòng chữ, nhãn trạng thái
- [x] Thêm, sửa đợt (`VOUCHER_MANAGE`): phần Thông tin, Mã voucher (tiền tố, ví dụ mã sinh ra hoặc lí do tiền tố sai ngay khi gõ), Mức giảm, Điều kiện (đối tượng, hạng, dùng cùng khuyến mãi hoá đơn, hàng đang giảm giá, mã gắn tên), Thời hạn (từ, đến, số ngày dùng), Nơi áp dụng; phiếu xem trước (mã mẫu, câu chính, hạn dùng); mặc định hôm nay → 30 ngày; kiểm tra như bản Swing, lỗi server dưới ô; cảnh báo sau khi lưu (giảm sâu...) hiện trong hộp thoại
- [x] Đợt đã kích hoạt chỉ sửa tên, mô tả, ngày kết thúc (các trường khác gửi lại đúng như server đang lưu); đợt đã có mã không đổi tiền tố
- [x] Kích hoạt (hỏi lại, nói rõ khi đợt chưa có mã, kèm cảnh báo), Dừng (hỏi lí do, "mọi mã chưa dùng mất hiệu lực"), Xoá nháp; quyền theo `manageable`/`exportable` của đợt
- [x] Chi tiết đợt: tên, nhãn, câu tóm tắt, ô số liệu (mức giảm, tổng, chưa phát hành, đã phát hành, đã dùng), thanh tiến độ lớn có chú thích; thẻ **Mã**, **Phát hành**, **Điều kiện**, **Lịch sử**; khung chi tiết giữ nguyên sau mỗi thao tác (không mất thẻ đang mở, bộ lọc mã)
- [x] Thẻ Mã: lọc trạng thái, tìm một phần của mã, chia trang 100 mã, chọn nhiều dòng; Sinh mã (1–10.000, báo dưới ô), Nhập mã (tải file mẫu, chọn file, liệt kê lỗi từng dòng trong file; lỗi server `codes[i]` đổi thành "Dòng n" trong danh sách lỗi; cả file hoặc không mã nào), Huỷ mã (mã đang chọn hoặc khoảng mã, lí do bắt buộc, hỏi lại), Xuất Excel (`Voucher_<mã đợt>.xlsx`, ghi người xuất), In phiếu (mã đang chọn còn dùng được hoặc mọi mã chưa dùng, hỏi số phiếu và số trang A4, lưu PDF rồi mở); nút khoá kèm dòng giải thích khi thiếu quyền quản lí hoặc xuất
- [x] Thẻ Phát hành (bản Swing là hộp thoại): mọi mã chưa phát hành, các mã đang chọn ở thẻ Mã, khoảng mã (điền sẵn từ mã chọn nếu thấy được mã đầy đủ), hoặc một mã cho khách tìm theo số điện thoại (không phát hành cho khách lẻ); ghi chú; hỏi lại; đợt gắn tên khách chỉ cho phát hành theo khách; mã vừa phát hành cho khách hiện lớn kèm hạn dùng (bị che nếu không có quyền xem); nút "Phát hành…" ở thẻ Mã mở sẵn thẻ này
- [x] Thẻ Điều kiện: điều kiện in trên phiếu, cảnh báo, thông tin đợt (tiền tố, khuyến mãi hoá đơn, hàng đang giảm giá, số mã, mô tả); thẻ Lịch sử: dòng thời gian thao tác trên đợt, chia trang
- [x] Tra mã (người quản lí voucher): gõ hoặc quét; chuỗi chắc chắn không phải mã thì báo ngay (dạng mã sản phẩm, sai định dạng); kết quả: mã lớn, nhãn trạng thái mã và đợt, thông tin, dòng thời gian gộp lịch sử mã và các lần dùng/khôi phục; tra liên tiếp nhiều mã trong một hộp thoại
- [x] Mở khoá nhập voucher: danh sách nhân viên đang bị đếm lần sai (lần sai gần nhất, đang khoá, tự mở lúc), chọn rồi mở khoá (hỏi lại), danh sách tải lại ngay
- [ ] Lấy cảnh báo của đợt đang soạn trước khi lưu (`voucherBatchWarnings`): bản Swing cũng chưa dùng, cảnh báo hiện sau khi lưu như bản Swing

Khác hoặc lưu ý:
- Mở biểu mẫu sửa luôn tải lại chương trình/đợt trên luồng nền; bấm nhiều lần chỉ mở một hộp thoại. Xuất Excel, in phiếu, phát hành khoá các nút thao tác mã khi đang chạy. Kết quả đến muộn (đổi trang mã, tra mã, tìm khách) bị bỏ qua nếu đã có yêu cầu mới hơn.
- Báo cáo khuyến mãi, báo cáo voucher không thuộc chặng này (nhóm báo cáo).
- Kích hoạt, dừng đợt voucher không dùng `ListDetailView.act()`: `act()` tải lại danh sách rồi mở lại chi tiết, và kết quả lần mở lại đó có thể về sau một thao tác mã ngay sau đó (phát hành, huỷ) và đè số mã mới bằng số cũ. Màn hình Voucher chỉ hiện đợt server trả về rồi tải lại danh sách (không mở lại chi tiết). Các màn hình khác dùng `act()` vẫn có khả năng này nếu thao tác tiếp ngay khi chi tiết đang tải lại.

Thêm vào khung chung (chỉ thêm, không đổi hành vi cũ): `Form.mark(Control, String)` báo lỗi một ô mà không chuyển con trỏ. Lí do: `Form.invalid` chuyển con trỏ tới ô lỗi, nên khi báo lỗi nhiều ô liên tiếp, ô vừa mất con trỏ tự kiểm tra lại và mất lời nhắn vừa đặt (chỉ còn lỗi của ô cuối, ô `required()` đổi sang lời nhắn chung "… không được để trống"). Nhóm Khuyến mãi báo mọi ô bằng `mark` rồi chỉ đưa con trỏ tới ô lỗi đầu tiên. `Screens.registerBuiltIn()` thêm hai dòng đăng ký.

## 16. Kết quả FX6 (Nhân viên, phân quyền, phiên, quỹ tiền mặt)

Màn hình mới ở `com.omegabook.fx.screens.staff` (Nhân viên, Vai trò và quyền, Phiên đăng nhập, cùng hộp thoại hồ sơ, mật khẩu tạm, phân quyền, `staff.css` chỉ dùng biến màu `-ob-*`) và `com.omegabook.fx.screens.cash` (Ca thu ngân, Kết toán ngày, Phiếu hệ thống cũ, Quầy thu ngân). Kết ca, giải trình, in phiếu ca dùng lại nguyên `screens.sales.cash.CashDialogs` của FX1, không đổi hành vi. Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Nhân viên** (`EmployeeManagement_GUI`)
- [x] Tìm mã/họ tên/SĐT, lọc cửa hàng (khi xem được hơn một cửa hàng), trạng thái Đang làm việc (mặc định)/Đã nghỉ việc/Tất cả, chia trang 50; cột như bản Swing, vai trò "(chưa phân công)"; thêm ảnh đại diện chữ cái đầu, nhãn trạng thái
- [x] Chi tiết trong ngăn kéo ba thẻ: Thông tin (hồ sơ, vai trò), Phân quyền (vai trò được phân công, quyền lẻ, lưới quyền thực tế theo cửa hàng), Nhật ký (30 thay đổi gần nhất, cần "Quản lý vai trò")
- [x] Thêm (`EMPLOYEE_MANAGE`): kiểm tra như Swing (họ tên, "Vui lòng chọn ngày sinh", "Nhân viên phải đủ 15 tuổi", SĐT 10 số bắt đầu bằng 0, CCCD 12 số, cửa hàng gốc là nơi mình có quyền); mật khẩu tạm hiện một lần trong hộp riêng (ô chỉ đọc, nút chép, xoá khỏi ô khi đóng, không ghi log) kèm câu "Nhân viên chưa có vai trò nào…"
- [x] Sửa hồ sơ (chỉ khi có quyền tại cửa hàng của nhân viên), hồ sơ của mình không đổi được cửa hàng gốc
- [x] Đặt lại mật khẩu (hỏi lại như Swing, không cho chính mình), mật khẩu mới hiện một lần
- [x] Cho thôi việc / cho làm việc lại: thành hai nút riêng có hỏi lại (bản Swing là ô "Đang làm việc" trong biểu mẫu sửa); không tự cho mình thôi việc
- [x] Xuất Excel `NhanVien.xlsx` mọi trang theo bộ lọc, tiêu đề "Danh sách nhân viên"
- [x] Lỗi chốt chặn của server (`EMPLOYEE_OUTRANKS`, `SELF_ACCESS_CHANGE`…) hiện hộp thoại có câu gợi ý cách làm tiếp

**Phân quyền một nhân viên** (`EmployeeAccessDialog`, `AccessViews`)
- [x] Vai trò được phân công (thêm theo phạm vi toàn chuỗi/cửa hàng, gỡ; Quản trị chỉ toàn chuỗi; trùng thì báo), quyền lẻ Cộng/Trừ (quyền toàn chuỗi chỉ ở phạm vi toàn chuỗi; trùng thì báo), quyền thực tế; sửa được khi có "Phân công" và không phải chính mình, còn lại chỉ xem
- [x] Thêm: một hộp thoại hai cột thay ba thẻ; quyền thực tế xem trước ngay khi sửa (tính trên máy theo đúng quy tắc server, nhãn "Xem trước, chưa lưu"; server vẫn quyết định khi lưu), lọc "Chỉ hiện quyền đang có"
- [x] Lưu: lỗi `SELF_ACCESS_CHANGE`, `EMPLOYEE_OUTRANKS`, `PERMISSION_NOT_HELD`, `LAST_ADMIN`, `ADMIN_ROLE_LOCKED` hiện ngay trong hộp thoại kèm gợi ý, bản đang sửa giữ nguyên để sửa tiếp; lưu xong hiện kết quả server trả về; đóng khi chưa lưu thì hỏi

**Vai trò và quyền** (`RoleManagement_GUI`)
- [x] Danh sách vai trò (số quyền, số phân công, dấu "chưa lưu", Quản trị có khoá) và ma trận quyền của vai trò đang chọn, chia theo nhóm, tìm không dấu theo tên/nhóm/mã, chọn cả nhóm (ô ba trạng thái), nhãn phạm vi từng quyền
- [x] Ô khoá hiện rõ lí do: vai trò Quản trị (luôn đủ quyền), chỉ xem (không có `ROLE_MANAGE`), "Bạn chưa có ở mọi cửa hàng" (chỉ thêm được quyền mình có ở mọi nơi; quyền vai trò đã có vẫn bỏ được); chọn cả nhóm bỏ qua ô khoá và báo số ô bỏ qua
- [x] Sửa nhiều vai trò rồi "Lưu thay đổi" lần lượt từng vai trò; lỗi báo "Vai trò "X": … (đã lưu: …)" kèm gợi ý; bỏ thay đổi, tải lại hỏi khi còn thay đổi chưa lưu; dòng trạng thái "Có N vai trò thay đổi chưa lưu"
- [x] Thêm vai trò (tên bắt buộc, mô tả, chép quyền từ vai trò khác), sửa tên/mô tả (giữ thay đổi quyền chưa lưu), xoá (chặn khi còn phân công với câu như Swing, hỏi lại), vai trò Quản trị không sửa/xoá được
- [x] Thẻ Nhật ký phân quyền (chỉ khi có `ROLE_MANAGE`): tìm mã nhân viên, lọc hành động, khoảng ngày, chia trang; "(hệ thống)" cho bản ghi tự sinh; chi tiết trong ngăn kéo
- [ ] Ma trận mọi vai trò × mọi quyền trên một bảng như Swing: FX hiện từng vai trò một (dễ đọc hơn khi có nhiều quyền); so sánh nhiều vai trò cùng lúc phải chuyển qua lại
- [x] Khác: chép quyền khi thêm vai trò chỉ chép những quyền mình có ở mọi cửa hàng (bản Swing gửi hết rồi server từ chối) và báo số quyền bỏ qua

**Phiên đăng nhập** (`LoginSession_GUI`)
- [x] Tìm mã nhân viên, lọc cửa hàng, "Đang đăng nhập", khoảng ngày; cột và chữ trạng thái như Swing ("Đang đăng nhập (phiên của bạn)", cách kết thúc); chi tiết lấy từ dòng (server không có API một phiên)
- [x] Đăng xuất từ xa (`EMPLOYEE_MANAGE` tại cửa hàng của phiên, không phải phiên đang dùng), hỏi lại như Swing

**Ca thu ngân** (`CashSession_GUI`)
- [x] Lọc cửa hàng, trạng thái Đang mở/Đã kết ca/Chờ quản lý xác nhận, khoảng ngày; cột Chênh lệch tô màu (khớp/thừa/thiếu), Xử lí chênh lệch là nhãn màu; dòng lệch chưa xử lí được tô
- [x] Chi tiết: tổng tiền phải có/đếm được/chênh lệch cỡ lớn, thông tin như Swing (tiền đầu ca kèm "(ca trước để lại …)", kết hộ, đồng kiểm, tổng thu, để lại/nộp, lí do, quản lý xác nhận), bảng các bước Mở ca – Nộp tiền – Kết ca theo mệnh giá
- [x] Giải trình (có lệch, người trong ca hoặc `CASH_MANAGE` tại cửa hàng), xác nhận chênh lệch (ý kiến bắt buộc; chỉ khi đã có lí do, không phải người mở ca), kết ca / kết ca hộ (tải lại ca trước khi mở), in phiếu
- [ ] Chữ nút đổi thành "Sửa giải trình"/"Kết ca hộ" theo ca: khung `Action` có chữ cố định; hộp thoại vẫn mở sẵn lí do cũ và ghi rõ "Kết ca hộ"

**Kết toán ngày** (`DayClose_GUI`)
- [x] Danh sách (lọc cửa hàng, ngày), cột như Swing, chênh lệch các ca và lệch máy POS tô màu; chi tiết là bản tóm tắt: tiền phải nộp, chênh lệch các ca, lệch POS cỡ lớn, các khoản thu, bảng các ca (dòng cần chú ý tô màu); in phiếu
- [x] Xem số liệu ngày (`CASH_VIEW`) và Kết toán ngày (`CASH_MANAGE`, chỉ cửa hàng có quyền): đổi cửa hàng/ngày tải lại (kết quả cũ về muộn bị bỏ), điều còn chặn/đã kết toán/đủ điều kiện, tiền POS với chênh lệch so với hệ thống tính ngay khi gõ, các kiểm tra và câu hỏi lại như Swing, xong thì hỏi in phiếu

**Phiếu hệ thống cũ** (`LegacyCash_GUI`)
- [x] Hai thẻ Phiếu kiểm tiền / Phiếu kết toán, chỉ xem, lọc khoảng ngày, cột và chi tiết như Swing, bảng mệnh giá, câu ghi chú về cách tính cũ

**Quầy thu ngân** (`Register_GUI`)
- [x] Chọn cửa hàng (nơi có quyền xem hoặc quản lý quỹ, mặc định cửa hàng gốc), bảng quầy với ca đang mở; thêm/sửa quầy (tên bắt buộc, ngừng dùng) khi có `CASH_MANAGE` tại cửa hàng; cài đặt tiền lẻ đầu ca và ngưỡng chênh lệch, kiểm tra như Swing; lưu quầy không đè ô cài đặt đang sửa

Khác hoặc lưu ý:
- Thao tác mở hộp thoại đều chống bấm hai lần; lỗi chốt chặn phân quyền luôn kèm câu gợi ý (`AccessErrors`).
- Server không đổi.

Bổ sung vào khung chung (chỉ thêm, không đổi hành vi cũ): `Screens.registerBuiltIn()` thêm bảy dòng đăng ký.

## 17. Kết quả FX7 (Thống kê)

Màn hình mới ở `com.omegabook.fx.screens.reports`: Doanh thu, Hàng hoá, Khuyến mãi, Voucher, Khách hàng, Nhân viên và cửa sổ Chứng từ. Khung chung của nhóm: `ReportPage` (tiêu đề, Làm mới / F5, Xuất Excel, bộ lọc, thanh tiến trình, dải "kỳ không có số liệu", trạng thái lỗi có nút Thử lại; chỉ hiện kết quả của lần tải mới nhất), `ReportFilterBar` (cửa hàng, kỳ chọn nhanh dạng nút liền, khoảng ngày, so sánh), `ReportTile` (ô số kèm viên thay đổi tô tốt/xấu và giá trị kỳ so sánh), `ReportTable` (sắp xếp được, dòng tổng luôn ở cuối và in đậm, xuất Excel đúng cột và thứ tự đang hiện), `ReportChart` (cột, thanh ngang, thanh xếp chồng, tròn trên `javafx.scene.chart`, có chú thích khi di chuột), `reports.css` chỉ dùng biến màu `-ob-*`. Chữ, kiểm tra kỳ, so sánh kỳ, lọc và gộp nhóm hàng hoá chép sang client-core (`ReportText`, `ReportDelta`, `ProductGroups`) để bản Swing giữ nguyên. Đối chiếu với bản Swing (`[x]` đã có ở FX, `[ ]` chưa có, kèm lí do):

**Khung chung** (`ReportScreen`, `ReportFilterBar`, `KpiTile`, `ReportTable`, `CategoryBarChart`, `HorizontalBarChart`)
- [x] Cửa hàng: "Tất cả cửa hàng được xem" và các cửa hàng có quyền xem thống kê (không tải được danh sách thì dùng mã cửa hàng trong quyền, báo lỗi); kỳ chọn nhanh Hôm nay, Hôm qua, 7 ngày, Tháng này (mặc định), Tháng trước, Năm nay, Tuỳ chọn; sửa ngày thì chuyển sang Tuỳ chọn; kỳ dài tối đa 366 ngày, ngày đầu sau ngày cuối thì báo ở dòng trạng thái, không gọi server và xoá số liệu cũ
- [x] So sánh (Kỳ trước mặc định, Cùng kỳ năm trước, Không so sánh) ở Doanh thu và Khách hàng, là hai báo cáo server có kỳ so sánh; các báo cáo khác không có ô này
- [x] Dòng trạng thái: cửa hàng, kỳ ("số liệu tới ..." khi kỳ chưa hết), kỳ so sánh server đã tính; lỗi tô đỏ
- [x] Làm mới (và F5) tính lại kỳ chọn nhanh theo hôm nay rồi tải lại; kết quả về muộn của bộ lọc cũ bị bỏ; lỗi thì xoá hết số liệu cũ và hiện trạng thái lỗi kèm Thử lại (bản Swing chỉ báo ở dòng trạng thái)
- [x] Ô số: viên thay đổi xanh khi tốt lên, đỏ khi xấu đi (hàng trả tăng là xấu), xám khi không đổi; tiền và số đếm so bằng %, tỉ lệ so bằng điểm % (45% lên 48% là "+3 điểm %"); kỳ trước bằng 0 thì chỉ ghi giá trị kỳ so sánh
- [x] Xuất Excel: tiêu đề báo cáo, các dòng phạm vi số liệu, người xuất, giờ xuất; tên file `<Báo cáo>_<từ>_<đến>.xlsx`; các trang tính như bản Swing; chọn huỷ thì không ghi; ghi trên luồng nền, nút khoá khi đang ghi hoặc đang tải
- [x] Quyền: menu chỉ hiện khi có "Xem thống kê"; cột, ô giá vốn / lợi nhuận chỉ hiện khi server báo `profitVisible`; ca thu ngân chỉ khi server trả (cần quyền xem quỹ); phạm vi cửa hàng do server kiểm tra như bản Swing
- [x] Thêm: thanh tiến trình và khung xương ở ô số lần tải đầu; dải thông tin khi kỳ không có số liệu; bảng trống ghi rõ lí do; mọi bảng sắp xếp được (bản Swing khoá sắp xếp ở bảng có dòng tổng)

**Doanh thu** (`SalesReport_GUI`)
- [x] Sáu ô số: doanh thu thuần (gồm VAT ở dòng phụ), số hoá đơn (số đơn đổi trả), trung bình / hoá đơn, số lượng / hoá đơn, hàng bán bị trả lại (% doanh số), lợi nhuận gộp (tỉ suất; chỉ khi có quyền); cảnh báo doanh thu chưa có giá vốn
- [x] Nhóm theo Ngày / Tuần / Tháng, tự chọn lại theo độ dài kỳ khi đổi kỳ (người dùng vẫn đổi được)
- [x] Biểu đồ cột doanh thu thuần theo nhóm, cột kỳ so sánh cạnh bên (màu `chart.compare`), nhãn trục ngày/tháng (thêm năm khi kỳ qua hai năm), chú thích khoảng ngày, doanh thu, số hoá đơn; bấm cột mở chứng từ của khoảng ngày đó
- [x] Bảng theo thời gian đủ chuỗi tiền hàng → giảm giá → hàng trả → VAT → doanh thu thuần → giá vốn → lợi nhuận, cột kỳ so sánh ("Không có ngày tương ứng"), % thay đổi, dòng tổng; mở một dòng (nhấp đúp, Enter) xem chứng từ
- [x] Thẻ Theo cửa hàng (chỉ khi xem nhiều hơn một cửa hàng), Thuế GTGT theo thuế suất, Thanh toán (sáu khoản như bản Swing); thêm biểu đồ tròn tiền mặt / ATM
- [x] Excel: Tổng quan (kỳ này, kỳ so sánh, % thay đổi), Theo thời gian, Theo cửa hàng (nếu có), Thuế GTGT, Thanh toán

**Chứng từ** (`ReportDocumentsDialog`)
- [x] Danh sách hoá đơn và đơn đổi trả đã duyệt của khoảng ngày (cột như bản Swing, lợi nhuận theo quyền, "Chưa có giá vốn"), dòng trạng thái (cửa hàng, số chứng từ, doanh thu thuần; báo đỏ khi bị cắt bớt), xuất Excel `ChungTu_<từ>_<đến>.xlsx`
- [x] Chi tiết chứng từ ngay bên phải khi chọn dòng (bản Swing mở hộp thoại riêng khi nhấp đúp): hoá đơn (thời gian, cửa hàng, nhân viên, khách, thanh toán, tạm tính, giảm giá, voucher, tổng, các dòng hàng), đơn đổi trả (hoá đơn gốc, loại, trạng thái, người lập, duyệt, khách, giá trị, lí do, hàng trả, hàng giao); chọn nhanh nhiều dòng chỉ hiện dòng chọn sau cùng; lỗi (ví dụ không có quyền xem) hiện trong khung chi tiết
- [ ] Mở hoá đơn / đơn đổi trả trong màn hình Quản lí đơn bán / Đổi trả của FX3: các màn hình đó chưa có cách mở sẵn một chứng từ từ màn hình khác, thêm vào là sửa file của nhóm FX3; chi tiết hiện ngay trong cửa sổ chứng từ (dùng lại `OrderParts`, `OrderText`, `orders.css`)

**Hàng hoá** (`ProductReport_GUI`)
- [x] Thẻ Bán hàng: ô số (số sản phẩm, SL thực bán, doanh thu thuần và lợi nhuận) theo bộ lọc; lọc trên máy theo mã/tên, loại, thể loại sách, loại VPP, nhà xuất bản, thương hiệu (danh sách lấy từ số liệu, gộp hoa thường và khoảng trắng, giữ lựa chọn khi tải lại), chọn sách thì khoá ô của văn phòng phẩm và ngược lại, Bỏ lọc; dòng tổng dưới bảng
- [x] Theo sản phẩm (mặc định sắp SL thực bán giảm dần, giá vốn / lợi nhuận "Chưa có"), Theo nhóm (thể loại, NXB, loại VPP, thương hiệu; sắp theo doanh thu, SL hoặc lợi nhuận khi có quyền; biểu đồ thanh ngang; ghi chú như bản Swing)
- [x] Thẻ Hàng chậm bán: không bán trong 30/60/90 (mặc định)/180/365 ngày, không phụ thuộc kỳ, tải khi mở thẻ (đổi bộ lọc thì tải lại nếu đang xem, không thì khi mở), kết quả muộn bị bỏ, dòng trạng thái và lỗi riêng, tổng tồn và giá trị tồn (theo quyền); Xuất Excel theo thẻ đang mở (`HangChamBan_<số ngày>ngay_<từ ngày>.xlsx`)
- [x] Excel: Theo sản phẩm, Theo nhóm; đầu file ghi bộ lọc trên máy và dòng tổng
- [ ] Biểu đồ nhóm vẽ đủ mọi nhóm như bản Swing: FX chỉ vẽ 15 nhóm đầu (biểu đồ JavaFX nhiều thanh khó đọc), ghi chú dưới biểu đồ, bảng ngay dưới vẫn đủ mọi nhóm

**Khuyến mãi** (`PromotionReport_GUI`)
- [x] Bảng hoá đơn có / không có khuyến mãi (tỉ lệ, doanh số, trung bình, dòng tổng), bảng chương trình sắp theo tiền giảm (số lượng trống với khuyến mãi hoá đơn), câu tổng số chương trình và tiền giảm, ghi chú về giai đoạn 6
- [x] Thêm: ô số (hoá đơn có khuyến mãi, tổng tiền giảm, số chương trình), biểu đồ tròn có / không có, biểu đồ 10 chương trình giảm nhiều nhất
- [x] Excel một trang hai bảng, thêm dòng "chỉ có số liệu từ giai đoạn 6"

**Voucher** (`VoucherReport_GUI`)
- [x] Bảng hoá đơn có / không có mã, tiền voucher đã giảm theo thuế suất (dòng tổng), các đợt (mã tạo, phát hành, đã dùng, tỉ lệ dùng, hết hạn, huỷ, tiền giảm, doanh số, trung bình) sắp theo tiền giảm; ghi chú như bản Swing
- [x] Thêm: ô số (hoá đơn dùng mã, tiền đã giảm, mã đã dùng / phát hành), biểu đồ tròn, biểu đồ đợt giảm nhiều nhất
- [x] Excel một trang ba bảng, dòng ghi chú giai đoạn 10

**Khách hàng** (`CustomerReport_GUI`)
- [x] Sáu ô số có so sánh: tỉ lệ hoá đơn có khách thành viên, khách mua, khách mới, khách quay lại, tỉ lệ mua lại (tỉ lệ so bằng điểm %), doanh thu / khách
- [x] Theo hạng (theo thứ tự hạng, "Chưa có hạng", dòng tổng) kèm biểu đồ tròn tỉ trọng doanh thu; theo giới tính × nhóm tuổi đủ mọi nhóm kể cả "Không rõ", biểu đồ thanh xếp chồng (mỗi nhóm tuổi một thanh, mỗi giới tính một phần) chọn số khách hoặc doanh thu (vẽ lại, không tải lại); 20 khách mua nhiều nhất (số điện thoại đã che)
- [x] Excel: Tổng quan, Theo hạng, Theo giới tính, tuổi, Khách mua nhiều nhất

**Nhân viên** (`EmployeeReport_GUI`)
- [x] Người bán sắp theo tên (không xếp hạng), cột như bản Swing, lợi nhuận theo quyền, dòng tổng; thẻ Ca thu ngân chỉ khi server trả số liệu ca
- [x] Thêm: ô số (người bán, số hoá đơn, doanh thu thuần và lợi nhuận), biểu đồ doanh thu thuần từng người theo tên (xem nhiều cửa hàng thì ghi kèm cửa hàng)
- [x] Excel: Người bán, Ca thu ngân (nếu có); đầu file ghi dòng tổng và "Không có số liệu ca thu ngân (cần quyền xem quỹ tiền mặt)"

Khác hoặc lưu ý:
- Màu biểu đồ là biến màu mới `chart.1` … `chart.6` và `chart.compare` (sáng và tối trong `theme-default.properties`; ghi đè được bằng `theme.properties`, không hiện ở trang Giao diện như các màu trạng thái), không dùng màu trạng thái. Biểu đồ không có hiệu ứng chuyển động; mỗi lần tải thay toàn bộ chuỗi số liệu (không dồn node cũ, có test).
- Cửa sổ Chứng từ là cửa sổ riêng chặn cửa sổ chính (như bản Swing); đóng cửa sổ khi đang tải thì kết quả về sau bị bỏ.
- Bảng có dòng tổng: bấm tiêu đề cột để sắp, dòng tổng luôn nằm cuối; bấm lần ba trở lại thứ tự server trả.
- Server không đổi. Bản Swing không đổi (chữ dùng chung chỉ được chép sang client-core).

Bổ sung vào khung chung (chỉ thêm, không đổi hành vi cũ): bảy biến màu biểu đồ trong `Token` và `theme-default.properties`; `Screens.registerBuiltIn()` thêm sáu dòng đăng ký; client-core thêm `ReportText`, `ReportDelta`, `ProductGroups`.
