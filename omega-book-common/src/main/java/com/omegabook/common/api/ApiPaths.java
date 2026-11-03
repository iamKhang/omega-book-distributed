package com.omegabook.common.api;

/** Đường dẫn REST dùng chung cho server và client. */
public final class ApiPaths {
	public static final String API = "/api";

	public static final String AUTH_LOGIN = API + "/auth/login";
	public static final String AUTH_LOGOUT = API + "/auth/logout";
	public static final String AUTH_ME = API + "/auth/me";
	public static final String AUTH_CHANGE_PASSWORD = API + "/auth/change-password";
	/** Bản web: nhận cookie chống CSRF ({@code XSRF-TOKEN}) trước khi đăng nhập; không cần đăng nhập, trả 204. */
	public static final String AUTH_CSRF = API + "/auth/csrf";

	public static final String PRODUCTS = API + "/products";
	/**
	 * Tìm một sản phẩm theo mã quét ở quầy: {@code GET /api/products/lookup?code=} nhận mã sản phẩm, ISBN (10 hoặc 13
	 * số) hoặc mã vạch.
	 */
	public static final String PRODUCTS_LOOKUP = PRODUCTS + "/lookup";
	/** Hậu tố đường dẫn ảnh chính (vị trí 0) của một sản phẩm: {@code /api/products/{id}/image}. */
	public static final String IMAGE = "/image";
	/**
	 * Hậu tố danh sách ảnh của một sản phẩm: {@code /api/products/{id}/images}, một ảnh:
	 * {@code /api/products/{id}/images/{imageId}}.
	 */
	public static final String IMAGES = "/images";
	/** Hậu tố sắp xếp lại ảnh: {@code PUT /api/products/{id}/images/order}. */
	public static final String IMAGES_ORDER = IMAGES + "/order";
	public static final String CUSTOMERS = API + "/customers";
	public static final String CUSTOMERS_DEFAULT = CUSTOMERS + "/default";
	/**
	 * Lịch sử mua hàng của một khách (bản web): {@code GET /api/customers/{id}/history-summary},
	 * {@code /api/customers/{id}/bills}, {@code /api/customers/{id}/returns}.
	 */
	public static final String CUSTOMER_HISTORY_SUMMARY = "/history-summary";
	public static final String CUSTOMER_BILLS = "/bills";
	public static final String CUSTOMER_RETURNS = "/returns";
	public static final String BRANDS = API + "/brands";
	public static final String SUPPLIERS = API + "/suppliers";

	/**
	 * Nhập sản phẩm từ Excel: POST (multipart, phần {@code file}) tải file lên để kiểm tra; GET, DELETE
	 * {@code /{id}} xem lại, huỷ; POST {@code /{id}}{@value #COMMIT} ghi các dòng hợp lệ; GET
	 * {@code /{id}}{@value #ERRORS_XLSX} file lỗi; GET {@code /{id}}{@value #ROWS}{@code /{sheet}/{dòng}}
	 * {@value #IMPORT_IMAGES}{@code /{n}} ảnh thu nhỏ.
	 */
	public static final String PRODUCT_IMPORTS = API + "/product-imports";
	/** File mẫu .xlsx. */
	public static final String PRODUCT_IMPORT_TEMPLATE = PRODUCT_IMPORTS + "/template";
	public static final String COMMIT = "/commit";
	public static final String ERRORS_XLSX = "/errors.xlsx";
	public static final String ROWS = "/rows";
	public static final String IMPORT_IMAGES = "/images";

	public static final String SALES = API + "/sales";
	public static final String SALES_QUOTE = SALES + "/quote";
	public static final String SALES_CHECKOUT = SALES + "/checkout";
	public static final String SALES_DRAFTS = SALES + "/drafts";
	public static final String SALES_DRAFTS_MINE = SALES_DRAFTS + "/mine";

	/** Hóa đơn đã thanh toán (không gồm đơn lưu tạm). */
	public static final String BILLS = API + "/bills";
	/** Hậu tố: {@code /api/bills/{id}/returnable} - thông tin để lập đơn đổi trả. */
	public static final String RETURNABLE = "/returnable";

	public static final String RETURNS = API + "/returns";
	public static final String RETURNS_QUOTE = RETURNS + "/quote";
	/** Hậu tố: {@code /api/returns/{id}/approve}. */
	public static final String APPROVE = "/approve";
	/** Hậu tố: {@code /api/returns/{id}/reject}. */
	public static final String REJECT = "/reject";

	/**
	 * Thanh toán qua cổng (PayOS, MoMo).
	 * <ul>
	 * <li>GET {@value #PAYMENT_PROVIDERS}: cổng nào đã cấu hình (ai đăng nhập cũng xem được)</li>
	 * <li>POST {@value #PAYMENT_ATTEMPTS} (thân là {@code CheckoutRequest} có {@code paymentMethod} PAYOS/MOMO): tạo mã
	 * QR; GET {@code /{id}} trạng thái (server hỏi cổng khi cần); POST {@code /{id}}{@value #CANCEL} huỷ; POST
	 * {@code /{id}}{@value #MANUAL_CONFIRM} xác nhận tay</li>
	 * <li>POST {@value #PAYMENT_WEBHOOKS}{@code /payos}, {@code /momo}: cổng gọi về, <b>không cần đăng nhập</b>, kiểm tra
	 * chữ kí</li>
	 * <li>Đối soát: GET {@value #PAYMENT_TRANSACTIONS}, GET {@code /{id}}, POST {@code /{id}}{@value #RESOLVE},
	 * {@code /{id}}{@value #RECHECK}, {@code /{id}}{@value #GATEWAY_REFUND}</li>
	 * </ul>
	 */
	public static final String PAYMENT_PROVIDERS = API + "/payment-providers";
	public static final String PAYMENT_ATTEMPTS = API + "/payment-attempts";
	public static final String MANUAL_CONFIRM = "/manual-confirm";
	public static final String PAYMENT_WEBHOOKS = API + "/payment-webhooks";
	public static final String PAYMENT_WEBHOOK_PAYOS = PAYMENT_WEBHOOKS + "/payos";
	public static final String PAYMENT_WEBHOOK_MOMO = PAYMENT_WEBHOOKS + "/momo";
	/** Trang khách được đưa về sau khi trả trên trang của cổng (trang tĩnh, không đổi trạng thái gì). */
	public static final String PAYMENT_RETURN = API + "/payment-return";
	public static final String PAYMENT_TRANSACTIONS = API + "/payment-transactions";
	public static final String RESOLVE = "/resolve";
	public static final String RECHECK = "/recheck";
	public static final String GATEWAY_REFUND = "/gateway-refund";

	/** Hoàn tiền chuyển khoản, chỉ dành cho kế toán. */
	public static final String REFUNDS = API + "/refunds";
	/** Hậu tố: {@code /api/refunds/{returnOrderId}/complete}. */
	public static final String COMPLETE = "/complete";
	/** Hậu tố: {@code POST /api/refunds/{returnOrderId}/gateway-retry} - gửi lại lệnh hoàn qua MoMo bị lỗi. */
	public static final String GATEWAY_RETRY = "/gateway-retry";

	public static final String STORES = API + "/stores";
	/** Hậu tố: {@code /api/products/{id}/stock} - tồn của sản phẩm ở từng cửa hàng. */
	public static final String STOCK = "/stock";

	/** Tồn kho theo cửa hàng; {@code /api/stock/levels/{storeId}/{productId}/min-quantity} để đặt tồn tối thiểu. */
	public static final String STOCK_LEVELS = API + "/stock/levels";
	public static final String MIN_QUANTITY = "/min-quantity";
	/** Thẻ kho. */
	public static final String STOCK_MOVEMENTS = API + "/stock/movements";
	/** Báo cáo nhập - xuất - tồn. */
	public static final String STOCK_SUMMARY = API + "/stock/summary";

	public static final String PURCHASE_ORDERS = API + "/purchase-orders";
	/** Gợi ý đặt hàng: sản phẩm sắp hết tại cửa hàng của người gọi. */
	public static final String PURCHASE_ORDER_SUGGESTIONS = PURCHASE_ORDERS + "/suggestions";
	/** Hậu tố: chốt đơn nháp gửi nhà cung cấp. */
	public static final String PLACE = "/place";
	/** Hậu tố: huỷ chứng từ. */
	public static final String CANCEL = "/cancel";
	/** Hậu tố: đóng đơn đặt hàng khi nhà cung cấp không giao nốt. */
	public static final String CLOSE = "/close";

	public static final String GOODS_RECEIPTS = API + "/goods-receipts";
	public static final String SUPPLIER_RETURNS = API + "/supplier-returns";

	public static final String TRANSFERS = API + "/transfers";
	/** Hậu tố: cửa hàng nhận xác nhận phiếu chuyển kho. */
	public static final String RECEIVE = "/receive";

	public static final String STOCKTAKES = API + "/stocktakes";
	/** Hậu tố: ghi số đếm. */
	public static final String COUNTS = "/counts";
	/** Hậu tố: duyệt cân bằng kho. */
	public static final String BALANCE = "/balance";

	public static final String WRITE_OFFS = API + "/write-offs";

	/** Công nợ nhà cung cấp; {@code /api/payables/{supplierId}/transactions} và {@code .../payments}. */
	public static final String PAYABLES = API + "/payables";
	public static final String TRANSACTIONS = "/transactions";
	public static final String PAYMENTS = "/payments";

	/** Nhân viên; {@code /api/employees/{id}/access} là phân công và quyền lẻ. */
	public static final String EMPLOYEES = API + "/employees";
	public static final String ACCESS = "/access";
	/** Hậu tố: đặt lại mật khẩu, trả về mật khẩu tạm. */
	public static final String RESET_PASSWORD = "/reset-password";
	public static final String ROLES = API + "/roles";
	/** Nhật ký phân quyền. */
	public static final String ACCESS_AUDIT = API + "/access-audit";

	public static final String PROMOTIONS = API + "/promotions";
	/** POST {@value #PROMOTIONS}/{id}{@value #ACTIVATE}: kích hoạt chương trình nháp. */
	public static final String ACTIVATE = "/activate";
	/** POST {@value #PROMOTIONS}/{id}{@value #STOP}: dừng chương trình ngay lập tức. */
	public static final String STOP = "/stop";
	/**
	 * Đợt phát hành voucher (mã giảm giá dùng một lần). Tên "voucher" cũ là phiếu kế toán
	 * ({@link #LEGACY_ACCOUNTING_VOUCHERS}), không liên quan.
	 * <ul>
	 * <li>GET, POST {@value #VOUCHER_BATCHES}; GET, PUT, DELETE {@value #VOUCHER_BATCHES}/{id}</li>
	 * <li>POST .../{id}{@value #ACTIVATE}, .../{id}{@value #STOP}</li>
	 * <li>POST {@value #VOUCHER_BATCHES_WARNINGS}: cảnh báo của điều kiện đang soạn (chưa lưu)</li>
	 * <li>GET .../{id}{@value #CODES}; POST .../{id}{@value #CODES}{@value #GENERATE}, {@value #IMPORT},
	 * {@value #ISSUE}, {@value #CANCEL}; GET .../{id}{@value #CODES}{@value #EXPORT}</li>
	 * <li>GET .../{id}{@value #EVENTS}: lịch sử thao tác của đợt</li>
	 * </ul>
	 */
	public static final String VOUCHER_BATCHES = API + "/voucher-batches";
	public static final String VOUCHER_BATCHES_WARNINGS = VOUCHER_BATCHES + "/warnings";
	/** Hậu tố: mã của một đợt. */
	public static final String CODES = "/codes";
	/** Hậu tố: sinh mã ngẫu nhiên. */
	public static final String GENERATE = "/generate";
	/** Hậu tố: nhập danh sách mã của đối tác (client đọc file Excel). */
	public static final String IMPORT = "/import";
	/** Hậu tố: phát hành mã. */
	public static final String ISSUE = "/issue";
	/** Hậu tố: xuất toàn bộ mã (đầy đủ, không che). */
	public static final String EXPORT = "/export";
	/** Hậu tố: lịch sử thao tác. */
	public static final String EVENTS = "/events";
	/** Tra một mã voucher: GET {@value #VOUCHER_CODES}/{code}. */
	public static final String VOUCHER_CODES = API + "/voucher-codes";
	/** Mở khoá ô voucher cho nhân viên nhập sai quá nhiều lần. */
	public static final String VOUCHER_CODES_UNLOCK = VOUCHER_CODES + "/unlock";
	/**
	 * Nhân viên đang bị khoá ô voucher. Không đặt dưới {@value #VOUCHER_CODES} vì GET {@value #VOUCHER_CODES}/{code}
	 * là tra mã (mã của đối tác có thể là một từ bất kì).
	 */
	public static final String VOUCHER_ENTRY_LOCKS = API + "/voucher-entry-locks";
	/** Quầy thu ngân; GET {@value #REGISTERS}/{id}{@value #SESSION} là ca đang mở của quầy. */
	public static final String REGISTERS = API + "/registers";
	public static final String SESSION = "/session";
	/** Cài đặt quỹ của cửa hàng: {@code /api/cash-settings/{storeId}}. */
	public static final String CASH_SETTINGS = API + "/cash-settings";
	/** Ca thu ngân: mở (POST), {@code /{id}/drops} nộp tiền, {@code /{id}/close} kết ca. */
	public static final String CASH_SESSIONS = API + "/cash-sessions";
	public static final String DROPS = "/drops";
	/** Hậu tố: ghi lí do chênh lệch của ca. */
	public static final String EXPLANATION = "/explanation";
	/** Hậu tố: quản lý xác nhận ca có chênh lệch vượt ngưỡng. */
	public static final String REVIEW = "/review";
	/** Kết toán ngày; GET {@value #DAY_CLOSES}{@value #PREVIEW}?storeId=&amp;date= xem trước khi chốt. */
	public static final String DAY_CLOSES = API + "/day-closes";
	public static final String PREVIEW = "/preview";
	/**
	 * Quỹ tiền mặt: phiếu thu, phiếu chi ngoài bán hàng (V17, chỉ bản web có màn hình). GET, POST
	 * {@value #PETTY_CASH}; GET {@code /{id}}, POST {@code /{id}}{@value #VOID} huỷ, GET {@code /{id}}{@value #PDF};
	 * GET {@value #PETTY_CASH_SUMMARY} tổng theo bộ lọc; GET {@value #PETTY_CASH_POLICY} hạn mức, khoản mục.
	 */
	public static final String PETTY_CASH = API + "/petty-cash";
	public static final String PETTY_CASH_SUMMARY = PETTY_CASH + "/summary";
	public static final String PETTY_CASH_POLICY = PETTY_CASH + "/policy";
	/** Hậu tố: huỷ phiếu thu / chi. */
	public static final String VOID = "/void";

	/** Phiếu kiểm tiền, phiếu kết toán của hệ thống cũ (chỉ xem). */
	public static final String LEGACY_CASH_COUNTS = API + "/legacy/cash-counts";
	public static final String LEGACY_ACCOUNTING_VOUCHERS = API + "/legacy/accounting-vouchers";
	/**
	 * Máy quầy web (quyền {@code DEVICE_MANAGE}): GET danh sách, POST đăng kí trình duyệt đang gọi làm một quầy (máy
	 * chủ đặt cookie {@value ApiHeaders#DEVICE_COOKIE}), POST {@code /{id}}{@value #REVOKE} thu hồi; GET
	 * {@value #DEVICES_CURRENT} máy của trình duyệt đang gọi (ai đăng nhập cũng xem được).
	 */
	public static final String DEVICES = API + "/devices";
	public static final String DEVICES_CURRENT = DEVICES + "/current";
	public static final String REVOKE = "/revoke";

	/**
	 * Hậu tố tải chứng từ PDF: {@code GET /api/bills/{id}/pdf}, {@code /api/returns/{id}/pdf},
	 * {@code /api/cash-sessions/{id}/pdf}, {@code /api/day-closes/{id}/pdf}.
	 */
	public static final String PDF = "/pdf";
	/** Trang tem mã vạch của sản phẩm (PDF): {@code GET /api/products/{id}/barcode-labels}. */
	public static final String BARCODE_LABELS = "/barcode-labels";
	/** Phiếu voucher (PDF): {@code POST /api/voucher-batches/{id}/codes/sheet}. */
	public static final String SHEET = "/sheet";
	/** Hậu tố file Excel: {@code GET /api/voucher-batches/{id}/codes/export/xlsx}. */
	public static final String XLSX = "/xlsx";
	/**
	 * Xuất Excel từ dữ liệu web đang hiện (bảng danh sách, báo cáo): POST {@value #EXPORTS_TABLE},
	 * {@value #EXPORTS_REPORT}, trả file .xlsx.
	 */
	public static final String EXPORTS = API + "/exports";
	public static final String EXPORTS_TABLE = EXPORTS + "/table";
	public static final String EXPORTS_REPORT = EXPORTS + "/report";

	/** Phiên đăng nhập; POST {@value #LOGIN_SESSIONS}/{id}{@value #END} đăng xuất từ xa. */
	public static final String LOGIN_SESSIONS = API + "/sessions";
	public static final String END = "/end";

	/** Thống kê; mọi báo cáo nhận {@code storeId} (bỏ trống: mọi cửa hàng được xem), {@code from}, {@code to}. */
	public static final String REPORTS = API + "/reports";
	public static final String REPORTS_SALES = REPORTS + "/sales";
	/** Hoá đơn, đơn đổi trả tạo nên số liệu của một khoảng ngày (bấm vào cột biểu đồ). */
	public static final String REPORTS_DOCUMENTS = REPORTS + "/documents";
	public static final String REPORTS_PRODUCTS = REPORTS + "/products";
	public static final String REPORTS_SLOW_MOVERS = REPORTS + "/slow-movers";
	public static final String REPORTS_PROMOTIONS = REPORTS + "/promotions";
	public static final String REPORTS_CUSTOMERS = REPORTS + "/customers";
	public static final String REPORTS_EMPLOYEES = REPORTS + "/employees";
	public static final String REPORTS_VOUCHERS = REPORTS + "/vouchers";

	/**
	 * Quản trị hệ thống: cửa hàng ({@code /api/admin/stores}, {@code /{id}/status}, {@code /{id}/deactivation},
	 * {@code /{id}/history}), cài đặt hệ thống ({@code /api/admin/settings}, {@code /history}).
	 */
	public static final String ADMIN_STORES = API + "/admin/stores";
	public static final String STATUS = "/status";
	public static final String DEACTIVATION = "/deactivation";
	public static final String HISTORY = "/history";
	public static final String ADMIN_SETTINGS = API + "/admin/settings";
	/** Thông tin doanh nghiệp: ai đăng nhập cũng đọc được (để in hoá đơn, phiếu); sửa cần quyền cài đặt hệ thống. */
	public static final String COMPANY = API + "/company";
	/** Giới hạn ảnh sản phẩm đang áp dụng (ai đăng nhập cũng đọc được), để máy quầy kiểm tra trước khi gửi ảnh. */
	public static final String CATALOG_LIMITS = API + "/catalog-limits";

	/**
	 * Phiên bản máy quầy (quyền {@code CLIENT_RELEASE_MANAGE}): GET danh sách, POST (multipart, phần {@code file}) tải
	 * gói lên; GET, DELETE {@code /{id}}; POST {@code /{id}}{@value #PUBLISH}, {@code /{id}}{@value #WITHDRAW}; GET
	 * {@value #CLIENT_RELEASE_POLICY} tổng quan theo nền tảng, PUT {@value #CLIENT_RELEASE_MINIMUM}{@code /{platform}}
	 * phiên bản tối thiểu, GET {@value #CLIENT_RELEASE_USAGE} số máy đang đăng nhập theo phiên bản, GET
	 * {@value #CLIENT_RELEASE_HISTORY} nhật ký.
	 */
	public static final String ADMIN_CLIENT_RELEASES = API + "/admin/client-releases";
	public static final String PUBLISH = "/publish";
	public static final String WITHDRAW = "/withdraw";
	public static final String CLIENT_RELEASE_POLICY = ADMIN_CLIENT_RELEASES + "/policy";
	public static final String CLIENT_RELEASE_MINIMUM = ADMIN_CLIENT_RELEASES + "/minimum";
	public static final String CLIENT_RELEASE_USAGE = ADMIN_CLIENT_RELEASES + "/usage";
	public static final String CLIENT_RELEASE_HISTORY = ADMIN_CLIENT_RELEASES + "/history";
	/**
	 * Cập nhật máy quầy, <b>không cần đăng nhập</b> (trình cập nhật chạy trước khi đăng nhập; an toàn nhờ chữ ký
	 * Ed25519 mà máy quầy tự kiểm tra): GET {@code /{platform}} thông tin JSON (bản mới nhất, phiên bản tối thiểu); GET
	 * {@code /{platform}}{@value #LATEST} chỉ số phiên bản (text, 204 khi chưa có); GET
	 * {@code /{platform}/{version}/release.manifest}, {@code /release.sig}, {@code /files/{đường dẫn}}.
	 */
	public static final String CLIENT_UPDATES = API + "/client-updates";
	public static final String LATEST = "/latest";

	private ApiPaths() {
	}
}
