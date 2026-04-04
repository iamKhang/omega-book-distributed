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

	private ApiPaths() {
	}
}
