package com.omegabook.server.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.assertj.core.data.Offset;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.report.CustomerReportDto;
import com.omegabook.common.dto.report.DemographicRow;
import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.ProductReportDto;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.dto.report.RankRow;
import com.omegabook.common.dto.report.ReportDocumentsDto;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.SellerRow;
import com.omegabook.common.dto.report.SlowMoverRow;
import com.omegabook.common.dto.report.SlowMoversDto;
import com.omegabook.common.dto.report.StoreSales;
import com.omegabook.common.dto.report.VatRateLine;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.IntegrationTest;

class ReportIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001"; // 100.000đ, VAT 10%, giá vốn 65.000đ, giảm 15.000đ/cuốn
	private static final String LOW_STOCK = "SP11020002"; // 50.000đ, VAT 10%, giá vốn 32.000đ
	private static final String PEN = "SP21010001"; // 20.000đ, VAT 8%, giá vốn 12.000đ
	private static final String NEW_CUSTOMER = "KH199200002";
	private static final BankAccount BANK = new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A");
	private static final Offset<Double> CENT = within(0.01);

	/*
	 * Hoá đơn khách Bạc: 2 sách (giảm 15.000đ/cuốn: 170.000đ) + 1 bút (20.000đ), giảm 20.000đ trên hoá đơn: trả
	 * 170.000đ. Tiền thực trả: sách 152.105,26đ (chưa VAT 138.277,51đ), bút 17.894,74đ (chưa VAT 16.569,20đ). Giá
	 * vốn 2 × 65.000 + 12.000 = 142.000đ. Trả 1 sách: hoàn 76.053đ (chưa VAT 69.139,09đ), giá vốn trả 65.000đ.
	 */
	private static final double BOOK_NET = 170_000.0 * 170_000 / 190_000;
	private static final double PEN_NET = 170_000.0 * 20_000 / 190_000;
	private static final double BILL_REVENUE = BOOK_NET / 1.1 + PEN_NET / 1.08;
	private static final double BOOK_REFUND = 76_053;

	@Autowired
	private Clock clock;

	private String manager;
	private String admin;
	private LocalDate today;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		admin = login(ADMIN);
		today = LocalDate.now(clock);
	}

	// ----------------------------------------------------------------------------- helpers

	private BillDto checkout(String token, String customerId, PaymentMethod method, CartItem... items)
			throws Exception {
		return read(postJson(token, "/api/sales/checkout",
				new CheckoutRequest(customerId, List.of(items), null, method, method == PaymentMethod.CASH
						? 1_000_000.0
						: null, null)).andExpect(status().isCreated()).andReturn(), BillDto.class);
	}

	private BillDto silverBill() throws Exception {
		BillDto bill = checkout(manager, SILVER_CUSTOMER, PaymentMethod.ATM, new CartItem(BOOK, 2),
				new CartItem(PEN, 1));
		assertThat(bill.totalDue()).isEqualTo(170_000);
		return bill;
	}

	private ReturnOrderDto refundOneBook(String token, String orderId) throws Exception {
		ReturnOrderDto created = read(postJson(token, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND,
				"Khách đổi ý", List.of(new ReturnLineRequest(BOOK, 1, 1)), List.of(), BANK))
				.andExpect(status().isCreated()).andReturn(), ReturnOrderDto.class);
		assertThat(created.returnValue()).isEqualTo(BOOK_REFUND);
		return approve(token, created.returnOrderId(), null);
	}

	private ReturnOrderDto approve(String token, String returnOrderId, PaymentMethod method) throws Exception {
		return read(postJson(token, "/api/returns/" + returnOrderId + "/approve", new ApproveReturnRequest(method))
				.andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);
	}

	/** Chuyển hoá đơn (và thẻ kho của nó) về một thời điểm khác. */
	private void backdateBill(String orderId, LocalDateTime at) {
		jdbc.update("update Bill set orderAt = ? where orderID = ?", Timestamp.valueOf(at), orderId);
		jdbc.update("update StockMovement set createdAt = ? where referenceID = ?", Timestamp.valueOf(at), orderId);
	}

	private ResultActions get(String token, String path, String storeId, LocalDate from, LocalDate to,
			String extra) throws Exception {
		return getWith(token, path + "?storeId={store}&from={from}&to={to}" + extra, storeId == null ? "" : storeId,
				from.toString(), to.toString());
	}

	private SalesReportDto sales(String token, String storeId, LocalDate from, LocalDate to) throws Exception {
		return read(get(token, ApiPaths.REPORTS_SALES, storeId, from, to, "").andExpect(status().isOk()).andReturn(),
				SalesReportDto.class);
	}

	private <T> T report(String token, String path, String storeId, Class<T> type) throws Exception {
		return read(get(token, path, storeId, today, today, "").andExpect(status().isOk()).andReturn(), type);
	}

	// ----------------------------------------------------------------------------- doanh thu

	@Test
	void salesReportBuildsTheWaterfallFromListPriceToGrossProfit() throws Exception {
		BillDto bill = silverBill();
		refundOneBook(manager, bill.orderId());

		SalesReportDto report = sales(manager, STORE, today, today);
		assertThat(report.header().profitVisible()).isTrue();
		assertThat(report.header().storeName()).isEqualTo("OmegaBook Nguyễn Văn Bảo");
		SalesFigures totals = report.totals();
		assertThat(totals.billCount()).isEqualTo(1);
		assertThat(totals.quantitySold()).isEqualTo(3);
		assertThat(totals.grossAmount()).isCloseTo(220_000, CENT);
		assertThat(totals.productDiscount()).isCloseTo(30_000, CENT);
		assertThat(totals.orderDiscount()).isCloseTo(20_000, CENT);
		assertThat(totals.salesAmount()).isCloseTo(170_000, CENT);
		assertThat(totals.returnCount()).isEqualTo(1);
		assertThat(totals.quantityReturned()).isEqualTo(1);
		assertThat(totals.returnAmount()).isCloseTo(BOOK_REFUND, CENT);
		assertThat(totals.exchangeAmount()).isZero();
		assertThat(totals.netSalesAmount()).isCloseTo(170_000 - BOOK_REFUND, CENT);
		double netRevenue = BILL_REVENUE - BOOK_REFUND / 1.1;
		assertThat(totals.netRevenue()).isCloseTo(netRevenue, CENT);
		assertThat(totals.vat()).isCloseTo(170_000 - BOOK_REFUND - netRevenue, CENT);
		assertThat(totals.cost()).isCloseTo(142_000 - 65_000, CENT);
		assertThat(totals.costedRevenue()).isCloseTo(netRevenue, CENT);
		assertThat(totals.uncostedRevenue()).isCloseTo(0, CENT);
		assertThat(totals.grossProfit()).isCloseTo(netRevenue - 77_000, CENT);

		assertThat(report.series()).hasSize(1);
		assertThat(report.series().get(0).figures().netRevenue()).isCloseTo(netRevenue, CENT);
		assertThat(report.compareTotals()).isNull();

		// Thuế suất: bút 8%, sách 10% (đã trừ cuốn trả).
		assertThat(report.byVatRate()).extracting(VatRateLine::rate).containsExactly(8.0, 10.0);
		assertThat(report.byVatRate().get(0).netSalesAmount()).isCloseTo(PEN_NET, CENT);
		assertThat(report.byVatRate().get(1).netRevenue()).isCloseTo((BOOK_NET - BOOK_REFUND) / 1.1, CENT);

		assertThat(report.payments().atmBills()).isEqualTo(1);
		assertThat(report.payments().atmSales()).isEqualTo(170_000);
		assertThat(report.payments().cashBills()).isZero();
		assertThat(report.payments().refundsTransferred()).isZero(); // kế toán chưa chuyển khoản
		assertThat(report.byStore()).extracting(StoreSales::storeId).containsExactly(STORE);
	}

	@Test
	void returnsCountOnTheApprovalDayAtTheStoreThatTookTheGoodsBack() throws Exception {
		BillDto bill = silverBill();
		LocalDate yesterday = today.minusDays(1);
		backdateBill(bill.orderId(), yesterday.atTime(10, 0));
		// Nhân viên cửa hàng ST002 nhận lại hàng của hoá đơn ST001, duyệt hôm nay.
		refundOneBook(login(OTHER_STORE_STAFF), bill.orderId());

		SalesFigures yesterdayAtStore = sales(admin, STORE, yesterday, yesterday).totals();
		assertThat(yesterdayAtStore.salesAmount()).isCloseTo(170_000, CENT);
		assertThat(yesterdayAtStore.returnAmount()).isZero();

		SalesFigures todayAtStore = sales(admin, STORE, today, today).totals();
		assertThat(todayAtStore.billCount()).isZero();
		assertThat(todayAtStore.returnAmount()).isZero();

		SalesFigures todayAtOther = sales(admin, OTHER_STORE, today, today).totals();
		assertThat(todayAtOther.returnAmount()).isCloseTo(BOOK_REFUND, CENT);
		assertThat(todayAtOther.netRevenue()).isCloseTo(-BOOK_REFUND / 1.1, CENT);
		assertThat(todayAtOther.cost()).isCloseTo(-65_000, CENT); // hoàn đúng giá vốn lúc bán
		assertThat(todayAtOther.grossProfit()).isCloseTo(-BOOK_REFUND / 1.1 + 65_000, CENT);

		// Cả hai ngày, cả chuỗi: so sánh với hôm kia (không có gì).
		SalesReportDto twoDays = read(get(admin, ApiPaths.REPORTS_SALES, null, yesterday, today,
				"&compare=PREVIOUS_PERIOD").andExpect(status().isOk()).andReturn(), SalesReportDto.class);
		assertThat(twoDays.header().allStores()).isTrue();
		assertThat(twoDays.header().compareFrom()).isEqualTo(yesterday.minusDays(2));
		assertThat(twoDays.header().compareTo()).isEqualTo(yesterday.minusDays(1));
		assertThat(twoDays.compareTotals().billCount()).isZero();
		assertThat(twoDays.series()).hasSize(2);
		assertThat(twoDays.compareSeries()).hasSize(2);
		assertThat(twoDays.totals().netSalesAmount()).isCloseTo(170_000 - BOOK_REFUND, CENT);
		assertThat(twoDays.byStore()).extracting(StoreSales::storeId).containsExactly(STORE, OTHER_STORE);
	}

	@Test
	void exchangeAddsTheGoodsGivenOutWithTheirOwnVatAndCost() throws Exception {
		String staff = login(STAFF);
		BillDto bill = checkout(manager, DEFAULT_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 2));
		ReturnOrderDto created = read(postJson(staff, "/api/returns", new ReturnRequest(bill.orderId(),
				ReturnType.EXCHANGE, "Bút hỏng", List.of(new ReturnLineRequest(PEN, 1, 0)),
				List.of(new CartItem(BOOK, 1)), null)).andExpect(status().isCreated()).andReturn(),
				ReturnOrderDto.class);
		approve(staff, created.returnOrderId(), PaymentMethod.CASH);
		assertThat(jdbc.queryForObject("select VAT from ReturnOrderExchangeItem where returnOrderID = ?",
				Double.class, created.returnOrderId())).isEqualTo(10.0);
		// Thành tiền dòng hàng giao có thể lẻ (giá sau khuyến mãi %), còn giá trị trên đơn đã làm tròn và là số tính tiền
		// hoàn: báo cáo theo số trên đơn.
		jdbc.update("update ReturnOrderExchangeItem set lineTotal = lineTotal + 0.4 where returnOrderID = ?",
				created.returnOrderId());

		SalesReportDto report = sales(manager, STORE, today, today);
		SalesFigures totals = report.totals();
		assertThat(totals.salesAmount()).isCloseTo(40_000, CENT);
		assertThat(totals.returnAmount()).isCloseTo(20_000, CENT);
		assertThat(totals.exchangeAmount()).isCloseTo(85_000, CENT);
		assertThat(totals.quantityExchanged()).isEqualTo(1);
		assertThat(totals.netSalesAmount()).isCloseTo(105_000, CENT);
		double netRevenue = 20_000 / 1.08 + 85_000 / 1.1;
		assertThat(totals.netRevenue()).isCloseTo(netRevenue, CENT);
		assertThat(totals.cost()).isCloseTo(12_000 + 65_000, CENT);
		assertThat(report.payments().cashSales()).isEqualTo(40_000);
		assertThat(report.payments().exchangeCash()).isCloseTo(65_000, CENT);

		ReportDocumentsDto documents = read(get(manager, ApiPaths.REPORTS_DOCUMENTS, STORE, today, today, "")
				.andExpect(status().isOk()).andReturn(), ReportDocumentsDto.class);
		assertThat(documents.documents()).hasSize(2);
		assertThat(documents.truncated()).isFalse();
		var exchange = documents.documents().stream().filter(d -> d.returnOrder()).findFirst().orElseThrow();
		assertThat(exchange.documentId()).isEqualTo(created.returnOrderId());
		assertThat(exchange.netSalesAmount()).isCloseTo(65_000, CENT);
		assertThat(exchange.employeeName()).isEqualTo("Trần Thị Bán");
		assertThat(exchange.grossProfit()).isCloseTo(85_000 / 1.1 - 20_000 / 1.08 - 65_000 + 12_000, CENT);
	}

	@Test
	void legacyBillsWithoutStoreOrCostAreShownApartAndOnlyChainWide() throws Exception {
		silverBill();
		LocalDateTime morning = today.atTime(0, 0);
		jdbc.update("insert into Bill (orderID, orderAt, status, subTotal, totalDue, payment, moneyGiven, employeeID,"
				+ " customerID, storeID) values ('HDLEGACY0001', ?, true, 50000, 50000, false, 50000, ?, ?, null)",
				Timestamp.valueOf(morning), STAFF, DEFAULT_CUSTOMER);
		jdbc.update("insert into OrderDetail (orderID, productID, quantity, price, VAT, seasonalDiscount, lineTotal,"
				+ " returnable) values ('HDLEGACY0001', ?, 1, 50000, 10, 0, 50000, true)", LOW_STOCK);
		// Đơn trả của hệ thống cũ: chỉ có tiền hoàn, không có ngày duyệt.
		jdbc.update("insert into ReturnOrder (returnOrderID, orderID, employeeID, orderDate, status, type, reason,"
				+ " refund, amountDue, refundStatus, pointsChange, storeID) values ('DTLEGACY0001', 'HDLEGACY0001', ?,"
				+ " ?, 1, true, 'Cũ', 10000, 0, 2, 0, null)", STAFF, Timestamp.valueOf(morning.plusHours(1)));
		jdbc.update("insert into ReturnOrderDetail (returnOrderID, productID, quantity, price) values"
				+ " ('DTLEGACY0001', ?, 1, 50000)", LOW_STOCK);

		SalesReportDto chain = sales(admin, null, today, today);
		assertThat(chain.header().allStores()).isTrue();
		assertThat(chain.header().profitVisible()).isTrue();
		SalesFigures totals = chain.totals();
		assertThat(totals.billCount()).isEqualTo(2);
		assertThat(totals.salesAmount()).isCloseTo(220_000, CENT);
		assertThat(totals.returnAmount()).isCloseTo(10_000, CENT);
		assertThat(totals.uncostedRevenue()).isCloseTo(40_000 / 1.1, CENT);
		assertThat(totals.costedRevenue()).isCloseTo(BILL_REVENUE, CENT);
		assertThat(totals.grossProfit()).isCloseTo(BILL_REVENUE - 142_000, CENT);
		StoreSales unknown = chain.byStore().get(chain.byStore().size() - 1);
		assertThat(unknown.storeId()).isNull();
		assertThat(unknown.storeName()).isEqualTo("Không rõ cửa hàng");
		assertThat(unknown.figures().netSalesAmount()).isCloseTo(40_000, CENT);

		SalesFigures store = sales(admin, STORE, today, today).totals();
		assertThat(store.billCount()).isEqualTo(1);
		assertThat(store.returnAmount()).isZero();
	}

	@Test
	void legacyGapsStillAddUpToWhatCustomersPaid() throws Exception {
		LocalDateTime morning = today.atTime(8, 0);
		// Hoá đơn cũ không còn dòng nào, không rõ người bán: tạm tính 60.000đ, khách trả 50.000đ.
		jdbc.update("insert into Bill (orderID, orderAt, status, subTotal, totalDue, payment, moneyGiven, employeeID,"
				+ " customerID, storeID) values ('HDLEGACY0002', ?, true, 60000, 50000, false, 50000, null, ?, ?)",
				Timestamp.valueOf(morning), DEFAULT_CUSTOMER, STORE);
		// Hoá đơn cũ mất bớt dòng: còn 1 bút 20.000đ nhưng khách trả 50.000đ.
		jdbc.update("insert into Bill (orderID, orderAt, status, subTotal, totalDue, payment, moneyGiven, employeeID,"
				+ " customerID, storeID) values ('HDLEGACY0003', ?, true, 50000, 50000, false, 50000, ?, ?, ?)",
				Timestamp.valueOf(morning.plusMinutes(5)), STAFF, DEFAULT_CUSTOMER, STORE);
		jdbc.update("insert into OrderDetail (orderID, productID, quantity, price, VAT, seasonalDiscount, lineTotal,"
				+ " returnable) values ('HDLEGACY0003', ?, 1, 20000, 8, 0, 20000, true)", PEN);
		// Đơn đổi của hệ thống cũ: đổi bút lấy đúng bút khác, không có tiền.
		jdbc.update("insert into ReturnOrder (returnOrderID, orderID, employeeID, orderDate, status, type, reason,"
				+ " refund, amountDue, refundStatus, pointsChange, storeID) values ('DTLEGACY0002', 'HDLEGACY0003', ?,"
				+ " ?, 1, false, 'Bút hỏng', 0, 0, 0, 0, ?)", STAFF, Timestamp.valueOf(morning.plusHours(1)), STORE);
		jdbc.update("insert into ReturnOrderDetail (returnOrderID, productID, quantity, price) values"
				+ " ('DTLEGACY0002', ?, 1, 20000)", PEN);

		SalesReportDto report = sales(admin, STORE, today, today);
		SalesFigures totals = report.totals();
		assertThat(totals.billCount()).isEqualTo(2);
		assertThat(totals.salesAmount()).isCloseTo(100_000, CENT);
		assertThat(totals.grossAmount()).isCloseTo(110_000, CENT);
		assertThat(totals.orderDiscount()).isCloseTo(10_000, CENT);
		assertThat(totals.returnCount()).isEqualTo(1);
		assertThat(totals.returnAmount()).isZero();
		assertThat(totals.quantityReturned()).isEqualTo(1);
		assertThat(totals.quantityExchanged()).isEqualTo(1);
		assertThat(totals.netRevenue()).isCloseTo(20_000 / 1.08 + 80_000, CENT);
		assertThat(totals.uncostedRevenue()).isCloseTo(totals.netRevenue(), CENT);
		assertThat(report.payments().cashSales()).isCloseTo(totals.salesAmount(), CENT);

		// Phần không gắn sản phẩm không rõ thuế suất: dòng cuối, không tách VAT (không vào dòng "không chịu thuế").
		assertThat(report.byVatRate()).extracting(VatRateLine::rate).containsExactly(8.0, null);
		VatRateLine unknown = report.byVatRate().get(1);
		assertThat(unknown.netSalesAmount()).isCloseTo(80_000, CENT);
		assertThat(unknown.vat()).isZero();

		// Đổi cùng sản phẩm: số lượng thực bán không bị trừ.
		ProductReportDto products = report(admin, ApiPaths.REPORTS_PRODUCTS, STORE, ProductReportDto.class);
		assertThat(products.rows()).extracting(ProductSalesRow::productId).containsExactly(PEN);
		assertThat(products.rows().get(0).returnedQuantity()).isEqualTo(1);
		assertThat(products.rows().get(0).netQuantity()).isEqualTo(1);

		EmployeeReportDto employees = report(admin, ApiPaths.REPORTS_EMPLOYEES, STORE, EmployeeReportDto.class);
		assertThat(employees.sellers()).extracting(SellerRow::name).containsExactly("Trần Thị Bán",
				"Không rõ nhân viên");
		assertThat(employees.sellers().get(1).employeeId()).isNull();
		assertThat(employees.sellers().get(1).salesAmount()).isCloseTo(50_000, CENT);
	}

	@Test
	void profitIsHiddenUnlessTheViewerHasItAtEveryStoreInScope() throws Exception {
		silverBill();
		// Cửa hàng trưởng ST001 (có lợi nhuận ở ST001) kiêm Xem toàn chuỗi (chỉ có thống kê ở mọi cửa hàng).
		SalesReportDto chain = sales(manager, null, today, today);
		assertThat(chain.header().allStores()).isTrue();
		assertThat(chain.header().profitVisible()).isFalse();
		assertThat(chain.totals().cost()).isNull();
		assertThat(chain.totals().grossProfit()).isNull();
		assertThat(chain.totals().grossMargin()).isNull();
		assertThat(chain.totals().netRevenue()).isCloseTo(BILL_REVENUE, CENT);

		assertThat(sales(manager, STORE, today, today).totals().grossProfit()).isCloseTo(BILL_REVENUE - 142_000,
				CENT);
		assertThat(sales(manager, OTHER_STORE, today, today).header().profitVisible()).isFalse();

		ProductReportDto products = report(manager, ApiPaths.REPORTS_PRODUCTS, null, ProductReportDto.class);
		assertThat(products.rows()).allSatisfy(row -> assertThat(row.cost()).isNull());
	}

	@Test
	void salesStaffNoLongerSeeReportsAndInvalidRangesAreRejected() throws Exception {
		String staff = login(STAFF);
		get(staff, ApiPaths.REPORTS_SALES, null, today, today, "").andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		get(login(ACCOUNTANT), ApiPaths.REPORTS_SALES, null, today, today, "").andExpect(status().isOk());

		get(manager, ApiPaths.REPORTS_SALES, null, today, today.minusDays(1), "")
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		get(manager, ApiPaths.REPORTS_SALES, null, today.minusDays(400), today, "")
				.andExpect(status().isBadRequest());
		get(manager, ApiPaths.REPORTS_SALES, "ST999", today, today, "").andExpect(status().isNotFound());

		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'SALES_STAFF'",
				String.class)).doesNotContain("REPORT_VIEW", "REPORT_PROFIT_VIEW", "STATISTICS_VIEW");
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'STORE_MANAGER'",
				String.class)).contains("REPORT_VIEW", "REPORT_PROFIT_VIEW").doesNotContain("STATISTICS_VIEW");
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'CHAIN_VIEWER'",
				String.class)).contains("REPORT_VIEW").doesNotContain("REPORT_PROFIT_VIEW");
		assertThat(jdbc.queryForList("select permission from RolePermission where roleID = 'ACCOUNTANT'",
				String.class)).contains("REPORT_VIEW", "REPORT_PROFIT_VIEW");
	}

	// ----------------------------------------------------------------------------- hàng hoá, khuyến mãi

	@Test
	void productReportNetsReturnsAndSlowMoversSkipFreshStock() throws Exception {
		BillDto bill = silverBill();
		refundOneBook(manager, bill.orderId());

		ProductReportDto products = report(manager, ApiPaths.REPORTS_PRODUCTS, STORE, ProductReportDto.class);
		assertThat(products.rows()).extracting(ProductSalesRow::productId).containsExactly(BOOK, PEN);
		ProductSalesRow book = products.rows().get(0);
		assertThat(book.soldQuantity()).isEqualTo(2);
		assertThat(book.returnedQuantity()).isEqualTo(1);
		assertThat(book.netQuantity()).isEqualTo(1);
		assertThat(book.netSalesAmount()).isCloseTo(BOOK_NET - BOOK_REFUND, CENT);
		assertThat(book.cost()).isCloseTo(65_000, CENT);
		assertThat(book.onHand()).isEqualTo(9); // 10 - 2 + 1 nhập lại
		ProductSalesRow pen = products.rows().get(1);
		assertThat(pen.netRevenue()).isCloseTo(PEN_NET / 1.08, CENT);
		assertThat(pen.brandName()).isEqualTo("Thiên Long");

		// Tồn đầu kỳ V4 ghi ngày chạy migration (hôm qua) nhưng không phải lần nhập: hàng cũ không bán trong 7 ngày vẫn là
		// chậm bán, ngày nhập "không rõ". Hàng vừa bán, vừa trả về thì không.
		SlowMoversDto slow = slowMovers(7);
		assertThat(slow.since()).isEqualTo(today.minusDays(7));
		assertThat(slow.rows()).extracting(SlowMoverRow::productId).containsExactly("SP11020002", "SP11020003");
		assertThat(slow.rows().get(0).lastSoldAt()).isNull();
		assertThat(slow.rows().get(0).lastReceivedAt()).isNull();
		assertThat(slow.rows().get(0).stockValue()).isCloseTo(2 * 32_000, CENT);

		// Vừa nhập hàng (phiếu nhập, hoặc tồn đầu kỳ có chứng từ) thì chưa tính là chậm bán.
		Timestamp received = Timestamp.valueOf(today.atTime(8, 0));
		String movement = """
				INSERT INTO StockMovement (storeID, productID, movementType, bucket, quantity, balanceAfter, unitCost,
					createdAt, referenceID, note)
				VALUES (?, ?, ?, 0, 1, 1, 0, ?, ?, 'test')
				""";
		jdbc.update(movement, STORE, "SP11020002", MovementType.PURCHASE_RECEIPT.code(), received, "PNTEST0001");
		assertThat(slowMovers(7).rows()).extracting(SlowMoverRow::productId).containsExactly("SP11020003");
		jdbc.update(movement, STORE, "SP11020003", MovementType.OPENING.code(), received, "NHTEST0001");
		assertThat(slowMovers(7).rows()).isEmpty();

		getWith(manager, ApiPaths.REPORTS_SLOW_MOVERS + "?days=0").andExpect(status().isBadRequest());
	}

	private SlowMoversDto slowMovers(int days) throws Exception {
		return read(getWith(manager, ApiPaths.REPORTS_SLOW_MOVERS + "?storeId={s}&days=" + days, STORE)
				.andExpect(status().isOk()).andReturn(), SlowMoversDto.class);
	}

	@Test
	void promotionReportSplitsOrderAndProductPromotions() throws Exception {
		silverBill();
		checkout(manager, DEFAULT_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 1));

		PromotionReportDto report = report(manager, ApiPaths.REPORTS_PROMOTIONS, STORE, PromotionReportDto.class);
		assertThat(report.rows()).extracting(PromotionReportRow::promotionId).containsExactly("KM-SP-15K",
				"KM-HD-ALL-20K");
		PromotionReportRow product = report.rows().get(0);
		assertThat(product.kind()).isEqualTo(PromotionKind.PRODUCT);
		assertThat(product.billCount()).isEqualTo(1);
		assertThat(product.quantity()).isEqualTo(2);
		assertThat(product.discountAmount()).isCloseTo(30_000, CENT);
		assertThat(product.salesAmount()).isCloseTo(BOOK_NET, CENT);
		PromotionReportRow order = report.rows().get(1);
		assertThat(order.kind()).isEqualTo(PromotionKind.ORDER);
		assertThat(order.name()).isEqualTo("Thành viên giảm 20.000đ");
		assertThat(order.discountAmount()).isCloseTo(20_000, CENT);
		assertThat(order.salesAmount()).isCloseTo(170_000, CENT);
		assertThat(report.billsWithPromotion()).isEqualTo(1);
		assertThat(report.billsWithoutPromotion()).isEqualTo(1);
		assertThat(report.salesWithoutPromotion()).isCloseTo(20_000, CENT);
	}

	// ----------------------------------------------------------------------------- khách hàng, nhân viên

	@Test
	void customerReportCountsNewReturningAndRepeatBuyersAndMasksPhones() throws Exception {
		// Khách Mới đã mua tháng trước nên hôm nay là khách quay lại; khách Bạc mua lần đầu, hai lần.
		BillDto earlier = checkout(manager, NEW_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 1));
		backdateBill(earlier.orderId(), today.minusDays(40).atTime(9, 0));
		silverBill();
		checkout(manager, SILVER_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 1));
		checkout(manager, NEW_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 1));
		checkout(manager, DEFAULT_CUSTOMER, PaymentMethod.CASH, new CartItem(PEN, 1));

		CustomerReportDto report = read(get(manager, ApiPaths.REPORTS_CUSTOMERS, STORE, today, today,
				"&compare=PREVIOUS_YEAR").andExpect(status().isOk()).andReturn(), CustomerReportDto.class);
		var totals = report.totals();
		assertThat(totals.billCount()).isEqualTo(4);
		assertThat(totals.memberBillCount()).isEqualTo(3);
		assertThat(totals.customers()).isEqualTo(2);
		assertThat(totals.newCustomers()).isEqualTo(1);
		assertThat(totals.returningCustomers()).isEqualTo(1);
		assertThat(totals.repeatCustomers()).isEqualTo(1);
		// Hai hoá đơn bút của thành viên được giảm 20.000đ nên bằng 0đ; chỉ khách lẻ trả đủ 20.000đ.
		assertThat(totals.memberNetRevenue()).isCloseTo(BILL_REVENUE, CENT);
		assertThat(totals.netRevenue()).isCloseTo(BILL_REVENUE + 20_000 / 1.08, CENT);
		assertThat(report.compareTotals().billCount()).isZero();

		assertThat(report.topCustomers()).hasSize(2);
		assertThat(report.topCustomers().get(0).name()).isEqualTo("Khách Hạng Bạc");
		assertThat(report.topCustomers().get(0).maskedPhone()).isEqualTo("090****111");
		assertThat(report.topCustomers().get(0).billCount()).isEqualTo(2);
		assertThat(report.topCustomers().get(1).maskedPhone()).isEqualTo("090****222");

		assertThat(report.byRank()).extracting(RankRow::rank).containsExactly(CustomerRank.values());
		assertThat(report.byRank().get(CustomerRank.SILVER.ordinal()).customers()).isEqualTo(1);
		assertThat(report.byRank().get(CustomerRank.NOTHING.ordinal()).customers()).isEqualTo(1);

		DemographicRow male = report.byDemographic().stream()
				.filter(row -> row.gender() == Gender.MALE && row.ageGroup() == AgeGroup.FROM_18_TO_40).findFirst()
				.orElseThrow();
		assertThat(male.customers()).isEqualTo(1);
		assertThat(report.byDemographic()).hasSize(8);
		assertThat(report.byDemographic().stream().mapToInt(DemographicRow::customers).sum()).isEqualTo(2);

		// Không có mã khách, ngày sinh trong dữ liệu trả về.
		String raw = get(manager, ApiPaths.REPORTS_CUSTOMERS, STORE, today, today, "").andReturn().getResponse()
				.getContentAsString();
		assertThat(raw).doesNotContain(SILVER_CUSTOMER, "0901111111", "1992-01-01");
	}

	@Test
	void employeeReportCreditsReturnsToTheSellerAndShowsCashiersWithCashPermission() throws Exception {
		BillDto bill = silverBill();
		refundOneBook(login(OTHER_STORE_STAFF), bill.orderId());

		EmployeeReportDto report = report(admin, ApiPaths.REPORTS_EMPLOYEES, null, EmployeeReportDto.class);
		SellerRow seller = report.sellers().stream().filter(row -> row.employeeId().equals(MANAGER)).findFirst()
				.orElseThrow();
		assertThat(seller.name()).isEqualTo("Lê Hoàng Khang");
		assertThat(seller.billCount()).isEqualTo(1);
		assertThat(seller.activeDays()).isEqualTo(1);
		assertThat(seller.salesAmount()).isCloseTo(170_000, CENT);
		assertThat(seller.discountAmount()).isCloseTo(50_000, CENT);
		assertThat(seller.returnAmount()).isCloseTo(BOOK_REFUND, CENT);
		assertThat(seller.netRevenue()).isCloseTo(BILL_REVENUE - BOOK_REFUND / 1.1, CENT);
		assertThat(seller.grossProfit()).isCloseTo(BILL_REVENUE - BOOK_REFUND / 1.1 - 77_000, CENT);

		// Ca đang mở sẵn ở hai cửa hàng (dữ liệu test).
		assertThat(report.cashiers()).hasSize(2);
		assertThat(report.cashiers()).allSatisfy(row -> {
			assertThat(row.sessions()).isEqualTo(1);
			assertThat(row.closedSessions()).isZero();
		});

		// Người không có quyền xem quỹ ở cửa hàng: không có bảng ca thu ngân.
		jdbc.update("insert into PermissionOverride (employeeID, permission, storeID, isGrant) values (?, 'CASH_VIEW',"
				+ " null, false)", MANAGER);
		accessService.invalidate();
		EmployeeReportDto withoutCash = report(manager, ApiPaths.REPORTS_EMPLOYEES, STORE, EmployeeReportDto.class);
		assertThat(withoutCash.cashiers()).isNull();
		assertThat(withoutCash.sellers()).extracting(SellerRow::employeeId).containsExactly(MANAGER);
	}

	@Test
	void documentsListBillsAndReturnsNewestFirst() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto returned = refundOneBook(manager, bill.orderId());

		ReportDocumentsDto documents = read(get(manager, ApiPaths.REPORTS_DOCUMENTS, STORE, today, today, "")
				.andExpect(status().isOk()).andReturn(), ReportDocumentsDto.class);
		assertThat(documents.documents()).extracting(d -> d.documentId()).containsExactly(returned.returnOrderId(),
				bill.orderId());
		var billRow = documents.documents().get(1);
		assertThat(billRow.returnOrder()).isFalse();
		assertThat(billRow.atm()).isTrue();
		assertThat(billRow.customerName()).isEqualTo("Khách Hạng Bạc");
		assertThat(billRow.netSalesAmount()).isCloseTo(170_000, CENT);
		assertThat(billRow.grossProfit()).isCloseTo(BILL_REVENUE - 142_000, CENT);
		var returnRow = documents.documents().get(0);
		assertThat(returnRow.netSalesAmount()).isCloseTo(-BOOK_REFUND, CENT);
		assertThat(returnRow.atm()).isNull();
	}
}
