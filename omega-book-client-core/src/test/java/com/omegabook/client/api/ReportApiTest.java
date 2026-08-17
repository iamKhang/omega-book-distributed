package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.report.EmployeeReportDto;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ReportApiTest {

	private static final LocalDate FROM = LocalDate.of(2026, 12, 1);
	private static final LocalDate TO = LocalDate.of(2026, 12, 31);
	private static final String HEADER = """
			{"storeId":null,"storeName":"Tất cả cửa hàng","allStores":true,"from":"2026-12-01","to":"2026-12-31",
			 "effectiveTo":"2026-12-14","compareFrom":null,"compareTo":null,"profitVisible":false}""";

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		api = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private static void write(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type",
				status >= 400 ? "application/problem+json" : "application/json");
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	private void answer(int status, String body) {
		server.createContext("/api/", exchange -> {
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
			write(exchange, status, body);
		});
	}

	@Test
	void reportQueriesSendOnlyFilledParameters() {
		answer(403, """
				{"code":"ACCESS_DENIED","title":"Forbidden","status":403,"detail":"Không có quyền"}""");

		assertThrows(ApiException.class,
				() -> api.salesReport("ST001", FROM, TO, ReportCompare.PREVIOUS_YEAR, ReportGrouping.WEEK));
		assertThrows(ApiException.class, () -> api.reportDocuments(null, FROM, FROM));
		assertThrows(ApiException.class, () -> api.productReport(null, FROM, TO));
		assertThrows(ApiException.class, () -> api.slowMovers("ST002", 180));
		assertThrows(ApiException.class, () -> api.slowMovers(null, null));
		assertThrows(ApiException.class, () -> api.promotionReport(null, FROM, TO));
		assertThrows(ApiException.class, () -> api.customerReport(null, FROM, TO, ReportCompare.NONE));
		ApiException denied = assertThrows(ApiException.class, () -> api.employeeReport("ST001", FROM, TO));

		assertTrue(denied.is(ApiErrorCode.ACCESS_DENIED));
		assertEquals(List.of(
				"GET /api/reports/sales?storeId=ST001&from=2026-12-01&to=2026-12-31&compare=PREVIOUS_YEAR"
						+ "&grouping=WEEK",
				"GET /api/reports/documents?from=2026-12-01&to=2026-12-01",
				"GET /api/reports/products?from=2026-12-01&to=2026-12-31",
				"GET /api/reports/slow-movers?storeId=ST002&days=180",
				"GET /api/reports/slow-movers",
				"GET /api/reports/promotions?from=2026-12-01&to=2026-12-31",
				"GET /api/reports/customers?from=2026-12-01&to=2026-12-31&compare=NONE",
				"GET /api/reports/employees?storeId=ST001&from=2026-12-01&to=2026-12-31"), requests);
	}

	@Test
	void hiddenProfitAndMissingComparisonStayNull() {
		String figures = """
				{"billCount":2,"quantitySold":3,"returnCount":0,"quantityReturned":0,"quantityExchanged":0,
				 "grossAmount":330000,"productDiscount":0,"orderDiscount":0,"salesAmount":330000,"returnAmount":0,
				 "exchangeAmount":0,"netSalesAmount":330000,"vat":20000,"netRevenue":310000,"costedRevenue":null,
				 "uncostedRevenue":null,"cost":null,"grossProfit":null,"voucherDiscount":0}""";
		answer(200, "{\"header\":" + HEADER + ",\"grouping\":\"DAY\",\"totals\":" + figures
				+ ",\"compareTotals\":null,\"series\":[{\"from\":\"2026-12-01\",\"to\":\"2026-12-01\",\"figures\":"
				+ figures + "}],\"compareSeries\":[null],\"byStore\":[],\"byVatRate\":[{\"rate\":null,"
				+ "\"netSalesAmount\":330000,\"vat\":0,\"netRevenue\":330000}],\"payments\":{\"cashBills\":2,"
				+ "\"cashSales\":330000,\"atmBills\":0,\"atmSales\":0,\"exchangeCash\":0,\"exchangeAtm\":0,"
				+ "\"refundsTransferred\":0,\"pendingReturns\":1}}");

		SalesReportDto report = api.salesReport(null, FROM, TO, ReportCompare.NONE, ReportGrouping.DAY);

		assertFalse(report.header().profitVisible());
		assertNull(report.totals().grossProfit());
		assertNull(report.totals().grossMargin());
		assertNull(report.compareTotals());
		assertNull(report.compareSeries().get(0));
		assertNull(report.byVatRate().get(0).rate());
		assertEquals(310000, report.series().get(0).figures().netRevenue());
		assertEquals(1, report.payments().pendingReturns());
	}

	@Test
	void cashiersAreNullWithoutCashPermission() {
		answer(200, "{\"header\":" + HEADER + ",\"sellers\":[{\"employeeId\":null,\"name\":\"Không rõ nhân viên\","
				+ "\"storeName\":null,\"activeDays\":1,\"billCount\":2,\"quantitySold\":3,\"salesAmount\":330000,"
				+ "\"discountAmount\":0,\"returnAmount\":0,\"netRevenue\":310000,\"grossProfit\":null}],"
				+ "\"cashiers\":null}");

		EmployeeReportDto report = api.employeeReport(null, FROM, TO);

		assertNull(report.cashiers());
		assertNull(report.sellers().get(0).employeeId());
		assertEquals(165000, report.sellers().get(0).averageBill());
	}
}
