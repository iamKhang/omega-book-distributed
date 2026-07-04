package com.omegabook.common.api;

/** Đường dẫn REST dùng chung cho server và client. */
public final class ApiPaths {
	public static final String API = "/api";

	public static final String AUTH_LOGIN = API + "/auth/login";
	public static final String AUTH_LOGOUT = API + "/auth/logout";
	public static final String AUTH_ME = API + "/auth/me";
	public static final String AUTH_CHANGE_PASSWORD = API + "/auth/change-password";

	public static final String PRODUCTS = API + "/products";
	/** Hậu tố đường dẫn ảnh của một sản phẩm: {@code /api/products/{id}/image}. */
	public static final String IMAGE = "/image";
	public static final String CUSTOMERS = API + "/customers";
	public static final String CUSTOMERS_DEFAULT = CUSTOMERS + "/default";
	public static final String BRANDS = API + "/brands";
	public static final String SUPPLIERS = API + "/suppliers";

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

	/** Hoàn tiền chuyển khoản, chỉ dành cho kế toán. */
	public static final String REFUNDS = API + "/refunds";
	/** Hậu tố: {@code /api/refunds/{returnOrderId}/complete}. */
	public static final String COMPLETE = "/complete";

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

	private ApiPaths() {
	}
}
