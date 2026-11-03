package com.omegabook.common.error;

/**
 * Mã lỗi nghiệp vụ trả về trong trường {@code code} của ProblemDetail
 * (RFC 9457). Client dựa vào mã này để xử lý, còn {@code detail} là thông báo
 * tiếng Việt để hiển thị.
 */
public enum ApiErrorCode {
	// Chung
	VALIDATION_FAILED("Dữ liệu gửi lên không hợp lệ"),
	MALFORMED_REQUEST("Yêu cầu không đúng định dạng"),
	NOT_FOUND("Không tìm thấy tài nguyên"),
	INTERNAL_ERROR("Có lỗi không mong muốn ở máy chủ, vui lòng thử lại"),
	CONCURRENT_UPDATE("Dữ liệu vừa bị thay đổi bởi thao tác khác, vui lòng thử lại"),

	// Xác thực & phân quyền
	UNAUTHENTICATED("Phiên đăng nhập không hợp lệ hoặc đã hết hạn, vui lòng đăng nhập lại"),
	ACCESS_DENIED("Bạn không có quyền thực hiện chức năng này"),
	/**
	 * Bản web: yêu cầu đổi dữ liệu xác thực bằng cookie thiếu hoặc sai header chống CSRF ({@code X-XSRF-TOKEN} phải
	 * bằng cookie {@code XSRF-TOKEN}). Máy chủ đặt lại cookie trong chính câu trả lời này.
	 */
	CSRF_TOKEN_INVALID("Trang đã cũ hoặc yêu cầu không đến từ trang Omega Book, vui lòng thử lại"),
	INVALID_CREDENTIALS("Mã nhân viên hoặc mật khẩu không chính xác"),
	ACCOUNT_DISABLED("Tài khoản đã bị vô hiệu hóa do nhân viên đã thôi việc"),
	ALREADY_LOGGED_IN("Tài khoản đang đăng nhập ở thiết bị khác"),
	WEAK_PASSWORD("Mật khẩu phải có ít nhất 8 kí tự, bao gồm chữ hoa, chữ thường và số"),
	PASSWORD_UNCHANGED("Mật khẩu mới phải khác mật khẩu hiện tại"),
	/**
	 * Phiên bản ứng dụng máy quầy thấp hơn phiên bản tối thiểu máy chủ cho đăng nhập; {@code errors.requiredVersion} là
	 * phiên bản tối thiểu, {@code errors.latestVersion} là bản mới nhất đã phát hành cho nền tảng đó (nếu có).
	 */
	CLIENT_UPDATE_REQUIRED("Phiên bản ứng dụng máy quầy đã cũ, cần cập nhật trước khi đăng nhập"),

	// Danh mục
	PRODUCT_NOT_FOUND("Không tìm thấy sản phẩm"),
	CUSTOMER_NOT_FOUND("Không tìm thấy khách hàng"),
	PROMOTION_NOT_APPLICABLE("Khuyến mãi không thể áp dụng cho hóa đơn này"),
	PROMOTION_NOT_FOUND("Không tìm thấy chương trình khuyến mãi"),
	PROMOTION_NOT_EDITABLE("Chương trình khuyến mãi không ở trạng thái cho phép thao tác này"),
	BRAND_NOT_FOUND("Không tìm thấy thương hiệu"),
	SUPPLIER_NOT_FOUND("Không tìm thấy nhà cung cấp"),
	PRODUCT_IMAGE_NOT_FOUND("Sản phẩm chưa có hình ảnh"),
	INVALID_IMAGE("Hình ảnh phải là file JPEG, PNG hoặc GIF đọc được, không vượt quá dung lượng và kích thước cho phép"),
	TOO_MANY_IMAGES("Sản phẩm đã có đủ số ảnh tối đa"),
	IMAGE_LIST_CHANGED("Danh sách ảnh của sản phẩm đã thay đổi, vui lòng tải lại sản phẩm"),
	PHONE_NUMBER_IN_USE("Số điện thoại đã được dùng cho khách hàng khác"),
	DEFAULT_CUSTOMER_LOCKED("Không thể sửa thông tin khách hàng mặc định"),

	// Voucher
	VOUCHER_BATCH_NOT_FOUND("Không tìm thấy đợt phát hành voucher"),
	VOUCHER_BATCH_NOT_EDITABLE("Đợt phát hành voucher không ở trạng thái cho phép thao tác này"),
	VOUCHER_CODE_NOT_FOUND("Không tìm thấy mã voucher"),
	/** Chi tiết lí do trong {@code errors.reason} (tên hằng của {@code VoucherRejectReason}). */
	VOUCHER_NOT_APPLICABLE("Mã voucher không dùng được cho hoá đơn này"),
	VOUCHER_ENTRY_LOCKED("Nhập sai mã voucher quá nhiều lần, ô voucher đang bị khoá; nhờ quản lí mở khoá"),
	VOUCHER_NO_CODE_AVAILABLE("Không còn mã voucher phù hợp để thao tác"),
	// Nhập sản phẩm từ Excel
	IMPORT_NOT_FOUND("Không tìm thấy lần nhập sản phẩm"),
	IMPORT_FILE_INVALID("File nhập không đúng mẫu"),
	IMPORT_NOT_COMMITTABLE("Lần nhập này không còn ghi được (đã hết hạn hoặc đã bị huỷ), hãy tải file lên lại"),
	/** Bấm ghi lần thứ hai (hoặc hai máy cùng bấm): lần ghi đầu đã hoặc đang chạy; xem lại kết quả bằng GET. */
	IMPORT_ALREADY_COMMITTED("Lần nhập này đã được ghi rồi"),
	FILE_TOO_LARGE("File vượt quá dung lượng cho phép"),

	// Bán hàng
	EMPTY_CART("Bạn chưa thêm sản phẩm vào danh sách"),
	INSUFFICIENT_STOCK("Số lượng sản phẩm trong kho không đủ"),
	INSUFFICIENT_PAYMENT("Tiền khách đưa ít hơn số tiền cần thanh toán"),
	DRAFT_NOT_FOUND("Không tìm thấy đơn lưu tạm (có thể đã được xử lí)"),
	DRAFT_LIMIT_REACHED("Bạn đã lưu tối đa số đơn tạm cho phép, vui lòng xử lí các đơn lưu tạm trước đó"),

	// Hóa đơn & đổi trả
	BILL_NOT_FOUND("Không tìm thấy hóa đơn"),
	RETURN_ORDER_NOT_FOUND("Không tìm thấy đơn đổi trả"),
	RETURN_WINDOW_EXPIRED("Hóa đơn đã quá hạn đổi trả"),
	RETURN_QUANTITY_EXCEEDED("Số lượng đổi trả vượt quá số lượng còn lại của hóa đơn"),
	RETURN_ORDER_NOT_PENDING("Đơn đổi trả đã được xử lí trước đó"),
	LEGACY_RETURN_ORDER("Đơn đổi trả lập từ hệ thống cũ chỉ có thể từ chối, vui lòng lập đơn mới"),
	REFUND_NOT_PENDING("Đơn này không ở trạng thái chờ hoàn tiền"),
	PROMOTION_ITEM_NOT_RETURNABLE("Hàng mua theo khuyến mãi không được đổi trả, chỉ đổi được hàng lỗi cùng sản phẩm"),

	// Nhập hàng & kho
	STORE_NOT_FOUND("Không tìm thấy cửa hàng"),
	/** Cửa hàng đã ngừng hoạt động: không bán, mở ca, nhận hàng hay chọn cho chứng từ, chương trình mới. */
	STORE_INACTIVE("Cửa hàng đã ngừng hoạt động"),
	/** Còn việc dở ở cửa hàng (ca chưa kết, phiếu chuyển đang đi...): xem {@code GET /api/admin/stores/{id}/deactivation}. */
	STORE_DEACTIVATION_BLOCKED("Cửa hàng còn việc chưa xong, chưa ngừng hoạt động được"),
	NO_STORE_ASSIGNED("Tài khoản chưa thuộc cửa hàng nào"),
	OTHER_STORE("Chứng từ thuộc cửa hàng khác"),
	INVALID_DOCUMENT_STATUS("Chứng từ không ở trạng thái cho phép thao tác này"),
	PURCHASE_ORDER_NOT_FOUND("Không tìm thấy đơn đặt hàng"),
	GOODS_RECEIPT_NOT_FOUND("Không tìm thấy phiếu nhập kho"),
	RECEIPT_QUANTITY_EXCEEDED("Số lượng nhận vượt quá số còn lại của đơn đặt hàng"),
	SUPPLIER_RETURN_NOT_FOUND("Không tìm thấy phiếu trả hàng nhà cung cấp"),
	TRANSFER_NOT_FOUND("Không tìm thấy phiếu chuyển kho"),
	STOCKTAKE_NOT_FOUND("Không tìm thấy phiếu kiểm kê"),
	WRITE_OFF_NOT_FOUND("Không tìm thấy phiếu xuất huỷ"),
	PAYMENT_EXCEEDS_BALANCE("Số tiền thanh toán lớn hơn công nợ hiện tại"),

	// Nhân sự, phân quyền
	EMPLOYEE_NOT_FOUND("Không tìm thấy nhân viên"),
	ROLE_NOT_FOUND("Không tìm thấy vai trò"),
	ROLE_NAME_TAKEN("Tên vai trò đã được dùng"),
	ROLE_IN_USE("Vai trò đang được phân công, hãy gỡ các phân công trước khi xoá"),
	ADMIN_ROLE_LOCKED("Vai trò Quản trị hệ thống không sửa, xoá được"),
	LAST_ADMIN("Phải còn ít nhất một Quản trị hệ thống đang làm việc"),
	SELF_ACCESS_CHANGE("Không thể tự đổi quyền, cửa hàng gốc hay trạng thái làm việc của chính mình"),
	PERMISSION_NOT_HELD("Bạn chỉ giao được những quyền mình đang có"),
	EMPLOYEE_OUTRANKS("Nhân viên này có quyền vượt quá bạn"),
	LOGIN_SESSION_NOT_FOUND("Không tìm thấy phiên đăng nhập"),

	// Quỹ tiền mặt
	REGISTER_NOT_FOUND("Không tìm thấy quầy thu ngân"),
	REGISTER_INACTIVE("Quầy thu ngân đã ngưng sử dụng"),
	REGISTER_REQUIRED("Cửa hàng có nhiều quầy đang mở ca, vui lòng chọn quầy cho máy này"),
	CASH_SESSION_REQUIRED("Quầy chưa mở ca, vui lòng mở ca trước khi thu tiền"),
	CASH_SESSION_NOT_FOUND("Không tìm thấy ca thu ngân"),
	CASH_SESSION_ALREADY_OPEN("Quầy đang có ca chưa kết"),
	CASH_SESSION_NOT_OPEN("Ca thu ngân đã kết"),
	CONFIRMATION_FAILED("Mã nhân viên hoặc mật khẩu của người xác nhận không đúng"),
	CONFIRMER_NOT_ALLOWED("Người xác nhận không hợp lệ"),
	DAY_ALREADY_CLOSED("Ngày này đã kết toán"),
	DAY_CLOSE_BLOCKED("Chưa kết toán được ngày này"),
	DAY_CLOSE_NOT_FOUND("Không tìm thấy phiếu kết toán"),
	LEGACY_CASH_DOCUMENT_NOT_FOUND("Không tìm thấy phiếu của hệ thống cũ"),
	PETTY_CASH_NOT_FOUND("Không tìm thấy phiếu thu / phiếu chi"),
	/** Phiếu chi lớn hơn hạn mức mà chưa có người duyệt; {@code errors.approvalLimit} là hạn mức. */
	PETTY_CASH_APPROVAL_REQUIRED("Phiếu chi vượt hạn mức, cần quản lí duyệt"),
	/** Phiếu chi (hoặc huỷ phiếu thu) làm tiền trong két theo hệ thống âm. */
	PETTY_CASH_EXCEEDS_DRAWER("Số tiền vượt quá tiền mặt đang có trong két"),
	/** Phiếu đã huỷ, hoặc ca của phiếu đã kết. */
	PETTY_CASH_NOT_VOIDABLE("Phiếu không huỷ được"),

	// Máy quầy web (trình duyệt được đăng kí làm một quầy)
	DEVICE_NOT_FOUND("Không tìm thấy máy quầy"),
	/** Trình duyệt chưa được đăng kí làm quầy (không có mã máy, hoặc mã lạ). */
	DEVICE_NOT_REGISTERED("Máy này chưa được đăng kí làm quầy thu ngân, nhờ quản lý đăng kí trước khi mở ca"),
	DEVICE_REVOKED("Máy này đã bị thu hồi khỏi quầy thu ngân, nhờ quản lý đăng kí lại"),
	/** Ca hoặc quầy được chọn không phải quầy của máy này; {@code registerId} là quầy của máy. */
	DEVICE_REGISTER_MISMATCH("Máy này được đăng kí cho quầy khác"),

	// Thanh toán qua cổng (PayOS, MoMo)
	/** Cổng chưa cấu hình ở server (thiếu biến môi trường) hoặc không dùng được cho thao tác này. */
	PAYMENT_PROVIDER_DISABLED("Hình thức thanh toán này chưa được cấu hình ở máy chủ"),
	/** Gọi /checkout với PAYOS, MOMO (phải tạo mã qua /payment-attempts), hoặc chọn cổng cho tiền khách trả thêm. */
	PAYMENT_METHOD_NOT_SUPPORTED("Hình thức thanh toán không dùng được cho thao tác này"),
	PAYMENT_ATTEMPT_NOT_FOUND("Không tìm thấy giao dịch thanh toán"),
	/** Giao dịch không còn chờ thanh toán; {@code errors.status} là trạng thái hiện tại. */
	PAYMENT_NOT_PENDING("Giao dịch không còn ở trạng thái chờ thanh toán"),
	/** Đơn tạm, ca đang có mã QR chờ khách thanh toán; {@code errors.attemptId}. */
	PAYMENT_PENDING("Đơn đang chờ khách thanh toán qua mã QR"),
	/** Cổng từ chối hoặc không trả lời; {@code detail} có lời nhắn của cổng. */
	PAYMENT_GATEWAY_ERROR("Không kết nối được cổng thanh toán, vui lòng thử lại hoặc chọn hình thức khác"),
	/** Không còn gì để hoàn, hoặc cổng không có API hoàn tiền. */
	GATEWAY_REFUND_NOT_ALLOWED("Không hoàn được qua cổng thanh toán"),

	// Phiên bản máy quầy
	CLIENT_RELEASE_NOT_FOUND("Không tìm thấy bản phát hành máy quầy"),
	/** Gói tải lên sai: bản kê, chữ ký, SHA-256, đường dẫn file; chi tiết trong {@code detail}. */
	CLIENT_RELEASE_INVALID("Gói phát hành máy quầy không hợp lệ"),
	CLIENT_RELEASE_EXISTS("Phiên bản này đã được tải lên cho nền tảng này"),
	CLIENT_RELEASE_NOT_EDITABLE("Bản phát hành không ở trạng thái cho phép thao tác này");

	private final String defaultMessage;

	ApiErrorCode(String defaultMessage) {
		this.defaultMessage = defaultMessage;
	}

	public String defaultMessage() {
		return defaultMessage;
	}
}
