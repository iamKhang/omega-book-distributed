package com.omegabook.fx.shell;

import java.util.EnumMap;
import java.util.Map;
import java.util.function.Supplier;

import com.omegabook.client.menu.Feature;

import javafx.scene.Node;

/**
 * Bảng màn hình của client JavaFX theo chức năng. Mỗi giai đoạn FX1..FX7 đăng ký màn hình mới làm ở
 * {@link #registerBuiltIn()}; chức năng chưa đăng ký mở trang "Đang chuyển sang giao diện mới".
 */
public final class Screens {

	private static final Map<Feature, Supplier<Node>> FACTORIES = new EnumMap<>(Feature.class);

	static {
		registerBuiltIn();
	}

	private Screens() {
	}

	/** Các màn hình đã chuyển xong. FX0 chưa có màn hình nghiệp vụ nào. */
	private static void registerBuiltIn() {
		// Ví dụ (FX2): register(Feature.PRODUCTS, ProductsView::new);
		register(Feature.SALES, com.omegabook.fx.screens.sales.SalesScreen::create);
		register(Feature.PRODUCTS, com.omegabook.fx.screens.catalog.products.ProductsView::new);
		register(Feature.CUSTOMERS, com.omegabook.fx.screens.catalog.customers.CustomersView::new);
		register(Feature.SUPPLIERS, com.omegabook.fx.screens.catalog.suppliers.SuppliersView::new);
		register(Feature.BRANDS, com.omegabook.fx.screens.catalog.brands.BrandsView::new);
		register(Feature.BILLS, com.omegabook.fx.screens.orders.bills.BillsView::new);
		register(Feature.RETURN_CREATE, com.omegabook.fx.screens.orders.create.CreateReturnView::new);
		register(Feature.RETURNS, com.omegabook.fx.screens.orders.returns.ReturnsView::new);
		register(Feature.REFUNDS, com.omegabook.fx.screens.orders.refunds.RefundsView::new);
		register(Feature.PAYMENT_TRANSACTIONS, com.omegabook.fx.screens.cash.PaymentTransactionsView::new);
		register(Feature.PURCHASE_ORDERS, com.omegabook.fx.screens.purchasing.PurchaseOrdersView::new);
		register(Feature.GOODS_RECEIPTS, com.omegabook.fx.screens.purchasing.GoodsReceiptsView::new);
		register(Feature.SUPPLIER_RETURNS, com.omegabook.fx.screens.purchasing.SupplierReturnsView::new);
		register(Feature.PAYABLES, com.omegabook.fx.screens.purchasing.PayablesView::new);
		register(Feature.STOCK_LEVELS, com.omegabook.fx.screens.inventory.StockLevelsView::new);
		register(Feature.STOCK_CARD, com.omegabook.fx.screens.inventory.StockCardView::new);
		register(Feature.TRANSFERS, com.omegabook.fx.screens.inventory.TransfersView::new);
		register(Feature.STOCKTAKES, com.omegabook.fx.screens.inventory.StocktakesView::new);
		register(Feature.WRITE_OFFS, com.omegabook.fx.screens.inventory.WriteOffsView::new);
		register(Feature.PROMOTIONS, com.omegabook.fx.screens.promotions.program.PromotionsView::new);
		register(Feature.VOUCHERS, com.omegabook.fx.screens.promotions.voucher.VouchersView::new);
		register(Feature.EMPLOYEES, com.omegabook.fx.screens.staff.EmployeesView::new);
		register(Feature.ROLES, com.omegabook.fx.screens.staff.RolesView::new);
		register(Feature.LOGIN_SESSIONS, com.omegabook.fx.screens.staff.LoginSessionsView::new);
		register(Feature.CASH_SESSIONS, com.omegabook.fx.screens.cash.CashSessionsView::new);
		register(Feature.DAY_CLOSE, com.omegabook.fx.screens.cash.DayCloseView::new);
		register(Feature.LEGACY_CASH, com.omegabook.fx.screens.cash.LegacyCashView::new);
		register(Feature.REGISTERS, com.omegabook.fx.screens.cash.RegistersView::new);
		register(Feature.SALES_REPORT, com.omegabook.fx.screens.reports.SalesReportView::new);
		register(Feature.PRODUCT_REPORT, com.omegabook.fx.screens.reports.ProductReportView::new);
		register(Feature.PROMOTION_REPORT, com.omegabook.fx.screens.reports.PromotionReportView::new);
		register(Feature.VOUCHER_REPORT, com.omegabook.fx.screens.reports.VoucherReportView::new);
		register(Feature.CUSTOMER_REPORT, com.omegabook.fx.screens.reports.CustomerReportView::new);
		register(Feature.EMPLOYEE_REPORT, com.omegabook.fx.screens.reports.EmployeeReportView::new);
		register(Feature.STORES, com.omegabook.fx.screens.admin.StoresView::new);
		register(Feature.SYSTEM_SETTINGS, com.omegabook.fx.screens.admin.SystemSettingsView::new);
		register(Feature.COMPANY_INFO, com.omegabook.fx.screens.admin.CompanyInfoView::new);
		register(Feature.CLIENT_RELEASES, com.omegabook.fx.screens.admin.ClientReleasesView::new);
	}

	/** Đăng ký (hoặc thay) màn hình của một chức năng; {@code factory} chạy trên luồng JavaFX mỗi lần mở. */
	public static void register(Feature feature, Supplier<Node> factory) {
		FACTORIES.put(feature, factory);
	}

	/** Bỏ đăng ký (cho test). */
	public static void unregister(Feature feature) {
		FACTORIES.remove(feature);
	}

	public static boolean isBuilt(Feature feature) {
		return FACTORIES.containsKey(feature);
	}

	static Node create(Feature feature) {
		Supplier<Node> factory = FACTORIES.get(feature);
		return factory == null ? new PlaceholderPage(feature) : factory.get();
	}
}
