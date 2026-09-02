package com.omegabook.client.menu;

import static com.omegabook.common.enums.Permission.*;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.function.Predicate;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;

/**
 * Các chức năng (màn hình) của client và quyền cần để mở: có <b>một trong</b> các quyền ở ít nhất một nơi là được.
 * Chức năng không cần quyền nào thì ai đăng nhập cũng mở được: danh mục sản phẩm, khách hàng, nhà cung cấp, thương
 * hiệu, chương trình khuyến mãi xem được, sửa cần quyền riêng.
 * <p>
 * Đây là bảng quyền dùng chung của client Swing ({@code gui.menu.Menu}, theo vị trí "nhóm, mục" của menu cũ) và client
 * JavaFX (thanh menu theo {@link Area}). Menu chỉ để dễ dùng, server luôn kiểm tra lại (docs/phan-quyen.md).
 * <p>
 * Thứ tự khai báo là thứ tự menu Swing; {@link #firstAllowed} dựa vào thứ tự này. Chức năng mới chỉ có ở client
 * JavaFX (Quản trị hệ thống) không có vị trí trên menu Swing ({@link #NOT_IN_SWING}).
 */
public enum Feature {
	SALES(Area.SALES, "Bán hàng", 0, 0, SALE_CREATE),
	BILLS(Area.SALES, "Quản lí đơn bán", 1, 1, BILL_VIEW),
	PURCHASE_ORDERS(Area.PURCHASING, "Đơn đặt hàng", 2, 1, PURCHASE_ORDER_VIEW),
	GOODS_RECEIPTS(Area.PURCHASING, "Phiếu nhập kho", 2, 2, GOODS_RECEIPT_VIEW),
	SUPPLIER_RETURNS(Area.PURCHASING, "Trả hàng nhà cung cấp", 2, 3, SUPPLIER_RETURN_VIEW),
	PAYABLES(Area.PURCHASING, "Công nợ nhà cung cấp", 2, 4, PAYABLE_VIEW),
	STOCK_LEVELS(Area.INVENTORY, "Tồn kho", 3, 1, STOCK_VIEW),
	STOCK_CARD(Area.INVENTORY, "Thẻ kho", 3, 2, STOCK_VIEW),
	TRANSFERS(Area.INVENTORY, "Chuyển kho", 3, 3, TRANSFER_VIEW),
	STOCKTAKES(Area.INVENTORY, "Kiểm kê", 3, 4, STOCKTAKE_VIEW),
	WRITE_OFFS(Area.INVENTORY, "Xuất huỷ", 3, 5, WRITE_OFF_VIEW),
	RETURN_CREATE(Area.SALES, "Tạo đơn đổi trả", 4, 1, Permission.RETURN_CREATE),
	RETURNS(Area.SALES, "Quản lí đơn đổi trả", 4, 2, RETURN_VIEW),
	REFUNDS(Area.SALES, "Hoàn tiền", 4, 3, REFUND_PROCESS),
	PROMOTIONS(Area.CATALOG, "Chương trình khuyến mãi", 5, 1),
	VOUCHERS(Area.CATALOG, "Voucher", 5, 2, VOUCHER_MANAGE, VOUCHER_EXPORT),
	PRODUCTS(Area.CATALOG, "Sản phẩm", 6, 0),
	EMPLOYEES(Area.STAFF, "Quản lí nhân viên", 7, 1, EMPLOYEE_VIEW, ACCESS_ASSIGN),
	ROLES(Area.STAFF, "Vai trò và quyền", 7, 2, ROLE_MANAGE, ACCESS_ASSIGN),
	LOGIN_SESSIONS(Area.STAFF, "Phiên đăng nhập", 7, 3, SHIFT_VIEW),
	CUSTOMERS(Area.SALES, "Khách hàng", 8, 0),
	SALES_REPORT(Area.REPORTS, "Doanh thu", 9, 1, REPORT_VIEW),
	PRODUCT_REPORT(Area.REPORTS, "Hàng hoá", 9, 2, REPORT_VIEW),
	PROMOTION_REPORT(Area.REPORTS, "Khuyến mãi", 9, 3, REPORT_VIEW),
	VOUCHER_REPORT(Area.REPORTS, "Voucher", 9, 4, REPORT_VIEW),
	CUSTOMER_REPORT(Area.REPORTS, "Khách hàng", 9, 5, REPORT_VIEW),
	EMPLOYEE_REPORT(Area.REPORTS, "Nhân viên", 9, 6, REPORT_VIEW),
	CASH_SESSIONS(Area.CASH, "Ca thu ngân", 10, 1, CASH_VIEW),
	DAY_CLOSE(Area.CASH, "Kết toán ngày", 10, 2, CASH_VIEW),
	LEGACY_CASH(Area.CASH, "Phiếu hệ thống cũ", 10, 3, CASH_VIEW),
	REGISTERS(Area.CASH, "Quầy thu ngân", 10, 4, CASH_VIEW, CASH_MANAGE),
	PAYMENT_TRANSACTIONS(Area.CASH, "Đối soát thanh toán", Feature.NOT_IN_SWING, Feature.NOT_IN_SWING,
			PAYMENT_RECONCILE),
	SUPPLIERS(Area.CATALOG, "Nhà cung cấp", 11, 1),
	BRANDS(Area.CATALOG, "Thương hiệu", 11, 2),
	STORES(Area.SYSTEM, "Cửa hàng", Feature.NOT_IN_SWING, Feature.NOT_IN_SWING, STORE_MANAGE),
	SYSTEM_SETTINGS(Area.SYSTEM, "Cài đặt hệ thống", Feature.NOT_IN_SWING, Feature.NOT_IN_SWING, Permission.SYSTEM_SETTINGS),
	COMPANY_INFO(Area.SYSTEM, "Thông tin doanh nghiệp", Feature.NOT_IN_SWING, Feature.NOT_IN_SWING, Permission.SYSTEM_SETTINGS),
	CLIENT_RELEASES(Area.SYSTEM, "Phiên bản máy quầy", Feature.NOT_IN_SWING, Feature.NOT_IN_SWING,
			Permission.CLIENT_RELEASE_MANAGE);

	/** Vị trí menu của chức năng không có trên client Swing. */
	public static final int NOT_IN_SWING = -1;

	private final Area area;
	private final String title;
	private final int menuIndex;
	private final int subIndex;
	private final Permission[] anyOf;

	Feature(Area area, String title, int menuIndex, int subIndex, Permission... anyOf) {
		this.area = area;
		this.title = title;
		this.menuIndex = menuIndex;
		this.subIndex = subIndex;
		this.anyOf = anyOf;
	}

	public Area area() {
		return area;
	}

	/** Tên chức năng. Một số tên trùng nhau giữa các nhóm (Thống kê "Khách hàng"): dùng {@link #fullTitle()}. */
	public String title() {
		return title;
	}

	/** Tên kèm nhóm khi tên ngắn dễ nhầm, ví dụ "Thống kê · Khách hàng". */
	public String fullTitle() {
		return area == Area.REPORTS ? area.displayName() + " · " + title : title;
	}

	/** Có trên menu client Swing (client cũ không có màn hình Quản trị hệ thống). */
	public boolean inSwingMenu() {
		return menuIndex != NOT_IN_SWING;
	}

	/** Vị trí trên menu Swing: nhóm. */
	public int menuIndex() {
		return menuIndex;
	}

	/** Vị trí trên menu Swing: mục trong nhóm (0 khi nhóm không có mục con). */
	public int subIndex() {
		return subIndex;
	}

	/** Các quyền mở được chức năng (có một là đủ); rỗng: ai đăng nhập cũng mở được. */
	public List<Permission> anyOf() {
		return List.of(anyOf);
	}

	/** Mở được với quyền {@code access} (không xét đã đăng nhập hay chưa). */
	public boolean allowedFor(AccessDto access) {
		return anyOf.length == 0 || access != null && Arrays.stream(anyOf).anyMatch(access::canAnywhere);
	}

	/** Nhân viên đang đăng nhập mở được. */
	public boolean allowed() {
		return ClientContext.isLoggedIn() && allowedFor(ClientContext.access());
	}

	/** Chức năng ở vị trí menu Swing "nhóm, mục". */
	public static Optional<Feature> at(int menuIndex, int subIndex) {
		for (Feature feature : values()) {
			if (feature.menuIndex == menuIndex && feature.subIndex == subIndex) {
				return Optional.of(feature);
			}
		}
		return Optional.empty();
	}

	/** Các chức năng mở được, theo thứ tự khai báo. */
	public static List<Feature> allowed(Predicate<Feature> allowed) {
		return Arrays.stream(values()).filter(allowed).toList();
	}

	/**
	 * Chức năng mở đầu tiên của client Swing: Bán hàng nếu được bán, không thì chức năng đầu tiên được mở có trên menu
	 * Swing.
	 */
	public static Feature firstAllowed(Predicate<Feature> allowed) {
		return Arrays.stream(values()).filter(Feature::inSwingMenu).filter(allowed).findFirst().orElse(PRODUCTS);
	}

	/** Thứ tự trên thanh menu JavaFX (việc hay làm lên trước). */
	public static List<Feature> sidebarOrder() {
		return Sidebar.ORDER;
	}

	/** Các chức năng của một nhóm, theo thứ tự hiện trên thanh menu JavaFX. */
	public static List<Feature> of(Area area) {
		return Sidebar.ORDER.stream().filter(feature -> feature.area == area).toList();
	}

	private static final class Sidebar {
		static final List<Feature> ORDER = List.of(SALES, BILLS, RETURN_CREATE, RETURNS, REFUNDS, CUSTOMERS, PRODUCTS,
				PROMOTIONS, VOUCHERS, SUPPLIERS, BRANDS, PURCHASE_ORDERS, GOODS_RECEIPTS, SUPPLIER_RETURNS, PAYABLES,
				STOCK_LEVELS, STOCK_CARD, TRANSFERS, STOCKTAKES, WRITE_OFFS, CASH_SESSIONS, DAY_CLOSE, REGISTERS,
				PAYMENT_TRANSACTIONS, LEGACY_CASH, SALES_REPORT, PRODUCT_REPORT, PROMOTION_REPORT, VOUCHER_REPORT, CUSTOMER_REPORT,
				EMPLOYEE_REPORT, EMPLOYEES, ROLES, LOGIN_SESSIONS, STORES, SYSTEM_SETTINGS, COMPANY_INFO,
				CLIENT_RELEASES);
	}
}
