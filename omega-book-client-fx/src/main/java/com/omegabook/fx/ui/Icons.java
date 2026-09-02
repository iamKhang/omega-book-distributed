package com.omegabook.fx.ui;

import org.kordamp.ikonli.Ikon;
import org.kordamp.ikonli.javafx.FontIcon;
import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import com.omegabook.client.menu.Area;
import com.omegabook.client.menu.Feature;

/**
 * Bộ icon duy nhất của ứng dụng: Material Design 2, nét outlined (Ikonli). Icon là font nên đổi màu theo theme
 * ({@code -fx-icon-color} trong CSS). Tên icon theo nghĩa dùng trong ứng dụng, để mọi màn hình chọn cùng một icon.
 */
public final class Icons {

	public static final Ikon ADD = Material2OutlinedAL.ADD;
	public static final Ikon BACK = Material2OutlinedAL.ARROW_BACK;
	public static final Ikon CLOSE = Material2OutlinedAL.CLOSE;
	public static final Ikon SEARCH = Material2OutlinedMZ.SEARCH;
	public static final Ikon FILTER = Material2OutlinedAL.FILTER_LIST;
	public static final Ikon REFRESH = Material2OutlinedMZ.REFRESH;
	public static final Ikon PREVIOUS = Material2OutlinedAL.CHEVRON_LEFT;
	public static final Ikon NEXT = Material2OutlinedAL.CHEVRON_RIGHT;
	public static final Ikon MENU = Material2OutlinedMZ.MENU;
	public static final Ikon MENU_OPEN = Material2OutlinedMZ.MENU_OPEN;
	public static final Ikon MORE = Material2OutlinedMZ.MORE_VERT;
	public static final Ikon EDIT = Material2OutlinedAL.EDIT;
	public static final Ikon DELETE = Material2OutlinedAL.DELETE_OUTLINE;
	public static final Ikon SAVE = Material2OutlinedAL.CHECK_CIRCLE;
	public static final Ikon EXPORT = Material2OutlinedAL.DESCRIPTION;
	public static final Ikon PRINT = Material2OutlinedMZ.PRINT;
	public static final Ikon CALENDAR = Material2OutlinedAL.CALENDAR_TODAY;
	public static final Ikon SUCCESS = Material2OutlinedAL.CHECK_CIRCLE;
	public static final Ikon INFO = Material2OutlinedAL.INFO;
	public static final Ikon WARNING = Material2OutlinedMZ.WARNING;
	public static final Ikon ERROR = Material2OutlinedAL.ERROR_OUTLINE;
	public static final Ikon HELP = Material2OutlinedAL.HELP_OUTLINE;
	public static final Ikon OFFLINE = Material2OutlinedAL.CLOUD_OFF;
	public static final Ikon EMPTY = Material2OutlinedAL.INBOX;
	public static final Ikon LOCK = Material2OutlinedAL.LOCK;
	public static final Ikon KEY = Material2OutlinedMZ.VPN_KEY;
	public static final Ikon PERSON = Material2OutlinedMZ.PERSON;
	public static final Ikon STORE = Material2OutlinedMZ.STOREFRONT;
	public static final Ikon REGISTER = Material2OutlinedMZ.POINT_OF_SALE;
	public static final Ikon LOGOUT = Material2OutlinedAL.EXIT_TO_APP;
	public static final Ikon LIGHT = Material2OutlinedMZ.WB_SUNNY;
	public static final Ikon DARK = Material2OutlinedAL.BEDTIME;
	public static final Ikon PALETTE = Material2OutlinedMZ.PALETTE;
	public static final Ikon CONSTRUCTION = Material2OutlinedAL.CONSTRUCTION;
	public static final Ikon WIDGETS = Material2OutlinedMZ.WIDGETS;
	public static final Ikon HOME = Material2OutlinedAL.DASHBOARD;
	public static final Ikon BRAND = Material2OutlinedMZ.MENU_BOOK;
	public static final Ikon UP = Material2OutlinedMZ.TRENDING_UP;
	public static final Ikon DOWN = Material2OutlinedMZ.TRENDING_DOWN;
	public static final Ikon FLAT = Material2OutlinedMZ.TRENDING_FLAT;
	public static final Ikon MONEY = Material2OutlinedMZ.PAYMENTS;
	public static final Ikon RECEIPT = Material2OutlinedMZ.RECEIPT_LONG;
	public static final Ikon RETURN = Material2OutlinedAL.ASSIGNMENT_RETURN;
	public static final Ikon STOCK_LOW = Material2OutlinedAL.LOCAL_SHIPPING;
	public static final Ikon IMAGE = Material2OutlinedAL.IMAGE;
	public static final Ikon UPDATE = Material2OutlinedMZ.SYSTEM_UPDATE;
	public static final Ikon UPLOAD = Material2OutlinedAL.CLOUD_UPLOAD;

	private Icons() {
	}

	public static FontIcon of(Ikon ikon) {
		return new FontIcon(ikon);
	}

	public static FontIcon of(Ikon ikon, int size) {
		FontIcon icon = new FontIcon(ikon);
		icon.setIconSize(size);
		return icon;
	}

	/** Icon của từng chức năng (thanh bên, bảng lệnh, lối tắt). */
	public static Ikon feature(Feature feature) {
		return switch (feature) {
		case SALES -> Material2OutlinedMZ.POINT_OF_SALE;
		case BILLS -> Material2OutlinedMZ.RECEIPT_LONG;
		case RETURN_CREATE -> Material2OutlinedAL.ASSIGNMENT_RETURN;
		case RETURNS -> Material2OutlinedMZ.SWAP_HORIZ;
		case REFUNDS -> Material2OutlinedAL.ACCOUNT_BALANCE_WALLET;
		case CUSTOMERS -> Material2OutlinedAL.GROUP;
		case PRODUCTS -> Material2OutlinedAL.BOOK;
		case PROMOTIONS -> Material2OutlinedAL.LOCAL_OFFER;
		case VOUCHERS -> Material2OutlinedAL.CONFIRMATION_NUMBER;
		case SUPPLIERS -> Material2OutlinedAL.BUSINESS;
		case BRANDS -> Material2OutlinedAL.LABEL;
		case PURCHASE_ORDERS -> Material2OutlinedMZ.REQUEST_QUOTE;
		case GOODS_RECEIPTS -> Material2OutlinedMZ.MOVE_TO_INBOX;
		case SUPPLIER_RETURNS -> Material2OutlinedMZ.UNDO;
		case PAYABLES -> Material2OutlinedMZ.PAYMENTS;
		case STOCK_LEVELS -> Material2OutlinedAL.CATEGORY;
		case STOCK_CARD -> Material2OutlinedAL.HISTORY;
		case TRANSFERS -> Material2OutlinedAL.LOCAL_SHIPPING;
		case STOCKTAKES -> Material2OutlinedAL.FACT_CHECK;
		case WRITE_OFFS -> Material2OutlinedAL.DELETE_SWEEP;
		case CASH_SESSIONS -> Material2OutlinedMZ.POINT_OF_SALE;
		case DAY_CLOSE -> Material2OutlinedAL.EVENT_AVAILABLE;
		case REGISTERS -> Material2OutlinedMZ.STOREFRONT;
		case PAYMENT_TRANSACTIONS -> Material2OutlinedMZ.QR_CODE_2;
		case LEGACY_CASH -> Material2OutlinedAL.ARCHIVE;
		case SALES_REPORT -> Material2OutlinedAL.INSIGHTS;
		case PRODUCT_REPORT -> Material2OutlinedAL.BAR_CHART;
		case PROMOTION_REPORT -> Material2OutlinedAL.LOYALTY;
		case VOUCHER_REPORT -> Material2OutlinedAL.CARD_GIFTCARD;
		case CUSTOMER_REPORT -> Material2OutlinedMZ.PERSON_OUTLINE;
		case EMPLOYEE_REPORT -> Material2OutlinedMZ.SUPERVISOR_ACCOUNT;
		case EMPLOYEES -> Material2OutlinedMZ.PEOPLE;
		case ROLES -> Material2OutlinedAL.ADMIN_PANEL_SETTINGS;
		case LOGIN_SESSIONS -> Material2OutlinedMZ.VPN_KEY;
		case STORES -> Material2OutlinedMZ.STORE;
		case SYSTEM_SETTINGS -> Material2OutlinedMZ.TUNE;
		case COMPANY_INFO -> Material2OutlinedAL.DOMAIN;
		case CLIENT_RELEASES -> Material2OutlinedMZ.SYSTEM_UPDATE;
		};
	}

	public static Ikon area(Area area) {
		return switch (area) {
		case SALES -> Material2OutlinedMZ.SHOPPING_CART;
		case CATALOG -> Material2OutlinedAL.BOOK;
		case PURCHASING -> Material2OutlinedMZ.REQUEST_QUOTE;
		case INVENTORY -> Material2OutlinedAL.CATEGORY;
		case CASH -> Material2OutlinedMZ.PAYMENTS;
		case REPORTS -> Material2OutlinedAL.INSIGHTS;
		case STAFF -> Material2OutlinedMZ.PEOPLE;
		case SYSTEM -> Material2OutlinedMZ.SETTINGS;
		};
	}
}
