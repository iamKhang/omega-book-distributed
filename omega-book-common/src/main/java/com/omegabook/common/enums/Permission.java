package com.omegabook.common.enums;

import static com.omegabook.common.enums.PermissionGroup.CASH;
import static com.omegabook.common.enums.PermissionGroup.CATALOG;
import static com.omegabook.common.enums.PermissionGroup.INVENTORY;
import static com.omegabook.common.enums.PermissionGroup.ORDERS;
import static com.omegabook.common.enums.PermissionGroup.PROMOTION;
import static com.omegabook.common.enums.PermissionGroup.PURCHASING;
import static com.omegabook.common.enums.PermissionGroup.REPORTS;
import static com.omegabook.common.enums.PermissionGroup.SALES;
import static com.omegabook.common.enums.PermissionGroup.STAFF;
import static com.omegabook.common.enums.PermissionGroup.SYSTEM;
import static com.omegabook.common.enums.PermissionScope.CHAIN;
import static com.omegabook.common.enums.PermissionScope.HOME;
import static com.omegabook.common.enums.PermissionScope.STORE;

/**
 * Quyền trong hệ thống. Danh sách cố định trong code vì mỗi quyền ứng với một chỗ kiểm tra ở server; chủ chuỗi gom
 * quyền thành vai trò trên giao diện. Tên hằng được lưu trong CSDL (bảng RolePermission, PermissionOverride): đổi
 * tên hay bỏ một quyền phải kèm migration chuyển dữ liệu (V7 đổi {@code CASH_REPORT} thành {@link #CASH_VIEW}, V8 đổi
 * {@code STATISTICS_VIEW} thành {@link #REPORT_VIEW}).
 */
public enum Permission {
	/** Bán hàng; cũng là quyền mở, kết ca thu ngân và lập phiếu nộp tiền tại quầy của cửa hàng gốc. */
	SALE_CREATE(SALES, HOME, "Bán hàng, mở và kết ca thu ngân"),
	/**
	 * Xác nhận tay "đã nhận tiền" của mã QR (PayOS, MoMo) khi cổng báo chậm, tại cửa hàng của giao dịch. Mọi lần xác
	 * nhận tay được ghi nhật ký và đưa vào đối soát tới khi cổng xác nhận.
	 */
	PAYMENT_MANUAL_CONFIRM(SALES, STORE, "Xác nhận tay đã nhận tiền chuyển khoản, ví điện tử"),

	BILL_VIEW(ORDERS, CHAIN, "Tra cứu hoá đơn"),
	RETURN_VIEW(ORDERS, CHAIN, "Xem đơn đổi trả"),
	RETURN_CREATE(ORDERS, HOME, "Lập đơn đổi trả"),
	RETURN_APPROVE(ORDERS, STORE, "Xác nhận, từ chối đơn đổi trả"),
	REFUND_PROCESS(ORDERS, CHAIN, "Hoàn tiền chuyển khoản cho khách"),

	PRODUCT_EDIT(CATALOG, CHAIN, "Thêm, sửa sản phẩm"),
	/** Nhập hàng loạt sản phẩm mới từ file Excel (thêm tay từng sản phẩm chỉ cần {@link #PRODUCT_EDIT}). */
	PRODUCT_IMPORT(CATALOG, CHAIN, "Nhập sản phẩm từ Excel"),
	CUSTOMER_EDIT(CATALOG, CHAIN, "Thêm, sửa khách hàng"),
	SUPPLIER_EDIT(CATALOG, CHAIN, "Thêm, sửa nhà cung cấp"),
	BRAND_EDIT(CATALOG, CHAIN, "Thêm, sửa thương hiệu"),

	// Khuyến mãi: chương trình cho cửa hàng nào thì cần quyền tại cửa hàng đó (toàn chuỗi: mọi cửa hàng)
	PROMOTION_MANAGE(PROMOTION, STORE, "Tạo, sửa, dừng chương trình khuyến mãi"),
	// Voucher: như khuyến mãi, đợt toàn chuỗi cần quyền ở mọi cửa hàng
	VOUCHER_MANAGE(PROMOTION, STORE, "Tạo đợt voucher, sinh, nhập, phát hành, huỷ mã, dừng đợt, mở khoá nhập voucher"),
	/** Mã đầy đủ cho phép dùng ngay nên quyền xem, xuất, in toàn bộ mã cấp riêng. */
	VOUCHER_EXPORT(PROMOTION, STORE, "Xem toàn bộ mã voucher, xuất file, in phiếu"),

	PURCHASE_ORDER_VIEW(PURCHASING, STORE, "Xem đơn đặt hàng"),
	PURCHASE_ORDER_MANAGE(PURCHASING, HOME, "Lập, sửa, đặt, đóng, huỷ đơn đặt hàng"),
	GOODS_RECEIPT_VIEW(PURCHASING, STORE, "Xem phiếu nhập kho"),
	GOODS_RECEIPT_CREATE(PURCHASING, HOME, "Nhận hàng (lập phiếu nhập kho)"),
	SUPPLIER_RETURN_VIEW(PURCHASING, STORE, "Xem phiếu trả hàng nhà cung cấp"),
	SUPPLIER_RETURN_CREATE(PURCHASING, HOME, "Trả hàng nhà cung cấp"),
	PAYABLE_VIEW(PURCHASING, CHAIN, "Xem công nợ nhà cung cấp"),
	PAYABLE_PAY(PURCHASING, CHAIN, "Ghi nhận trả nợ nhà cung cấp"),

	STOCK_VIEW(INVENTORY, STORE, "Xem tồn kho, thẻ kho, báo cáo nhập - xuất - tồn"),
	STOCK_LEVEL_EDIT(INVENTORY, HOME, "Đặt tồn tối thiểu"),
	TRANSFER_VIEW(INVENTORY, STORE, "Xem phiếu chuyển kho"),
	TRANSFER_CREATE(INVENTORY, HOME, "Chuyển hàng đi"),
	TRANSFER_RECEIVE(INVENTORY, HOME, "Nhận hàng chuyển đến"),
	TRANSFER_CANCEL(INVENTORY, STORE, "Huỷ phiếu chuyển đang đi đường"),
	STOCKTAKE_VIEW(INVENTORY, STORE, "Xem phiếu kiểm kê"),
	STOCKTAKE_OPEN(INVENTORY, HOME, "Mở phiếu kiểm kê"),
	STOCKTAKE_COUNT(INVENTORY, HOME, "Nhập số đếm kiểm kê"),
	STOCKTAKE_BALANCE(INVENTORY, STORE, "Cân bằng kho, huỷ phiếu kiểm kê"),
	WRITE_OFF_VIEW(INVENTORY, STORE, "Xem phiếu xuất huỷ"),
	WRITE_OFF_CREATE(INVENTORY, HOME, "Xuất huỷ hàng"),

	CASH_VIEW(CASH, STORE, "Xem ca thu ngân, kết toán ngày"),
	CASH_MANAGE(CASH, STORE, "Duyệt nộp tiền và chênh lệch quỹ, kết ca hộ, kết toán ngày, cấu hình quầy"),
	/** Màn hình Đối soát thanh toán: xem giao dịch PayOS, MoMo, xử lí giao dịch lệch, hoàn tiền giao dịch lệch qua cổng. */
	PAYMENT_RECONCILE(CASH, STORE, "Đối soát thanh toán chuyển khoản, ví điện tử"),
	/** Xem phiếu thu, phiếu chi quỹ tiền mặt (ngoài bán hàng) của cửa hàng; chỉ bản web có màn hình (V17). */
	PETTY_CASH_VIEW(CASH, STORE, "Xem phiếu thu, phiếu chi quỹ tiền mặt"),
	/**
	 * Lập phiếu thu, phiếu chi trong ca đang mở ở quầy của cửa hàng gốc. Phiếu chi vượt hạn mức (Cài đặt hệ thống
	 * {@code PETTY_CASH_APPROVAL_LIMIT}) cần thêm {@link #PETTY_CASH_APPROVE} hoặc quản lí duyệt bằng mật khẩu.
	 */
	PETTY_CASH_CREATE(CASH, HOME, "Lập phiếu thu, phiếu chi tại quầy"),
	/** Duyệt phiếu chi vượt hạn mức (tại quầy, lúc lập) và huỷ phiếu thu, phiếu chi khi ca còn mở. */
	PETTY_CASH_APPROVE(CASH, STORE, "Duyệt phiếu chi vượt hạn mức, huỷ phiếu thu chi"),

	REPORT_VIEW(REPORTS, STORE, "Xem thống kê"),
	/** Chỉ có tác dụng ở cửa hàng mà người đó cũng có {@link #REPORT_VIEW}. */
	REPORT_PROFIT_VIEW(REPORTS, STORE, "Xem giá vốn, lợi nhuận trong thống kê"),

	EMPLOYEE_VIEW(STAFF, STORE, "Xem nhân viên"),
	EMPLOYEE_MANAGE(STAFF, STORE, "Thêm, sửa, cho thôi việc, đặt lại mật khẩu nhân viên"),
	ACCESS_ASSIGN(STAFF, STORE, "Phân công vai trò, quyền lẻ"),
	ROLE_MANAGE(STAFF, CHAIN, "Tạo, sửa, xoá vai trò; xem nhật ký phân quyền"),
	SHIFT_VIEW(STAFF, STORE, "Xem phiên đăng nhập"),

	/** Thêm, sửa, ngừng hoạt động, mở lại cửa hàng (xem danh sách cửa hàng không cần quyền). */
	STORE_MANAGE(SYSTEM, CHAIN, "Thêm, sửa, ngừng hoạt động cửa hàng"),
	/** Cài đặt hệ thống (hạn đổi trả, đơn tạm, voucher, ảnh sản phẩm) và thông tin doanh nghiệp in trên hoá đơn. */
	SYSTEM_SETTINGS(SYSTEM, CHAIN, "Cài đặt hệ thống, thông tin doanh nghiệp"),
	/**
	 * Tải lên, phát hành, thu hồi bản cập nhật của ứng dụng máy quầy và đặt phiên bản tối thiểu được đăng nhập (máy quầy
	 * tự tải bản đã phát hành về, không cần cài lại).
	 */
	CLIENT_RELEASE_MANAGE(SYSTEM, CHAIN, "Phát hành phiên bản máy quầy"),
	/**
	 * Đăng kí trình duyệt làm một quầy thu ngân của cửa hàng (bản web), xem và thu hồi máy quầy web của cửa hàng. Máy
	 * đã đăng kí mới mở, kết ca được từ web.
	 */
	DEVICE_MANAGE(SYSTEM, STORE, "Đăng kí, thu hồi máy quầy web");

	private final PermissionGroup group;
	private final PermissionScope scope;
	private final String displayName;

	Permission(PermissionGroup group, PermissionScope scope, String displayName) {
		this.group = group;
		this.scope = scope;
		this.displayName = displayName;
	}

	public PermissionGroup group() {
		return group;
	}

	public PermissionScope scope() {
		return scope;
	}

	public String displayName() {
		return displayName;
	}

	/** Quyền gắn với cửa hàng (theo cửa hàng hoặc tại cửa hàng gốc). */
	public boolean storeScoped() {
		return scope != PermissionScope.CHAIN;
	}
}
