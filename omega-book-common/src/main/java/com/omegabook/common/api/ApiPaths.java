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

	private ApiPaths() {
	}
}
