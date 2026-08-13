package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.report.PromotionReportDto;
import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.report.VoucherReportDto;
import com.omegabook.common.dto.report.VoucherReportRow;
import com.omegabook.common.dto.report.VoucherVatLine;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.GenerateCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.UnlockVoucherEntryRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.databind.JsonNode;

/**
 * Voucher ở bán hàng, đơn tạm, đổi trả, thống kê (giai đoạn 10, docs/nghiep-vu-voucher.md mục 3.4 - 3.7).
 */
class VoucherSalesIntegrationTest extends IntegrationTest {

	private static final String BATCHES = "/api/voucher-batches";
	private static final String BOOK = "SP11020001"; // 100.000đ, giảm 15.000đ/cuốn, VAT 10%
	private static final String PEN = "SP21010001"; // 20.000đ, VAT 8%
	private static final String NEW_CUSTOMER = "KH199200002";
	private static final BankAccount BANK = new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A");

	private String admin;
	private String manager;
	private String staff;
	private LocalDate today;

	@BeforeEach
	void setUp() throws Exception {
		admin = login(ADMIN);
		manager = login(MANAGER);
		staff = login(STAFF);
		today = LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	// ----------------------------------------------------------------------------- helpers

	private VoucherBatchRequest terms(String name, DiscountType type, double value, Double max, double minSubtotal,
			boolean combine, boolean exclude, List<String> stores) {
		return new VoucherBatchRequest(name, null, "", type, value, max, minSubtotal, false, null, combine, exclude,
				false, null, today.plusDays(30), null, stores);
	}

	private VoucherBatchRequest price(double value) {
		return terms("Giảm " + value, DiscountType.PRICE, value, null, 0, false, false, List.of());
	}

	private String createBatch(VoucherBatchRequest request) throws Exception {
		return read(postJson(admin, BATCHES, request).andExpect(status().isCreated()).andReturn(),
				VoucherBatchDetailDto.class).batch().batchId();
	}

	private VoucherCodesResult codesResult(ResultActions actions) throws Exception {
		return read(actions.andExpect(status().isOk()).andReturn(), VoucherCodesResult.class);
	}

	/** Đợt mới, sinh {@code count} mã, kích hoạt, phát hành hết: các mã dạng hiển thị. */
	private List<String> issuedCodes(String batchId, int count) throws Exception {
		codesResult(postJson(admin, BATCHES + "/" + batchId + "/codes/generate", new GenerateCodesRequest(count)));
		postJson(admin, BATCHES + "/" + batchId + "/activate", Map.of()).andExpect(status().isOk());
		return codesResult(postJson(admin, BATCHES + "/" + batchId + "/codes/issue", IssueCodesRequest.allCodes(null)))
				.codes().stream().map(VoucherCodeDto::code).toList();
	}

	private String issuedCode(VoucherBatchRequest request) throws Exception {
		return issuedCodes(createBatch(request), 1).get(0);
	}

	private ResultActions quoteCall(String token, String customerId, String code, CartItem... items) throws Exception {
		return postJson(token, "/api/sales/quote", new QuoteRequest(customerId, List.of(items), null, code));
	}

	private QuoteResponse quote(String customerId, String code, CartItem... items) throws Exception {
		return read(quoteCall(manager, customerId, code, items).andExpect(status().isOk()).andReturn(),
				QuoteResponse.class);
	}

	private ResultActions checkoutCall(String token, String customerId, String code, String draftId,
			CartItem... items) throws Exception {
		return postJson(token, "/api/sales/checkout", new CheckoutRequest(customerId, List.of(items), null,
				PaymentMethod.ATM, null, draftId, null, code));
	}

	private BillDto checkout(String customerId, String code, CartItem... items) throws Exception {
		return read(checkoutCall(manager, customerId, code, null, items).andExpect(status().isCreated()).andReturn(),
				BillDto.class);
	}

	/** Lí do ({@code errors.reason}) khi báo giá với mã không dùng được. */
	private String rejection(String token, String customerId, String code, CartItem... items) throws Exception {
		MockHttpServletResponse response = quoteCall(token, customerId, code, items)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("VOUCHER_NOT_APPLICABLE")).andExpect(jsonPath("$.detail").exists())
				.andReturn().getResponse();
		return json.readTree(response.getContentAsByteArray()).path("errors").path("reason").asString();
	}

	private String codeStatus(String code) {
		return jdbc.queryForObject("select status from VoucherCode where code = ?", String.class,
				VoucherCodes.normalize(code));
	}

	private int count(String sql, Object... args) {
		return jdbc.queryForObject(sql, Integer.class, args);
	}

	private ReturnOrderDto refund(String orderId, ReturnLineRequest... lines) throws Exception {
		ReturnOrderDto order = read(postJson(manager, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND,
				"Khách đổi ý", List.of(lines), List.of(), BANK)).andExpect(status().isCreated()).andReturn(),
				ReturnOrderDto.class);
		return read(postJson(manager, "/api/returns/" + order.returnOrderId() + "/approve",
				new ApproveReturnRequest(null)).andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);
	}

	private static ReturnLineRequest line(String productId, int quantity) {
		return new ReturnLineRequest(productId, quantity, quantity);
	}

	private <T> T report(String token, String path, Class<T> type) throws Exception {
		return read(getWith(token, path + "?from={from}&to={to}", today.toString(), today.toString())
				.andExpect(status().isOk()).andReturn(), type);
	}

	// ----------------------------------------------------------------------------- báo giá, thanh toán

	@Test
	void amountVoucherReplacesTheOrderPromotionAndIsMarkedUsedAtCheckout() throws Exception {
		String code = issuedCode(price(30_000));
		String typed = code.replace("-", " ").toLowerCase();

		QuoteResponse quote = quote(SILVER_CUSTOMER, typed, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(quote.subTotal()).isEqualTo(190_000);
		assertThat(quote.appliedPromotion()).isNull(); // voucher thay KM hoá đơn 20.000đ
		assertThat(quote.orderDiscount()).isZero();
		assertThat(quote.availablePromotions()).isNotEmpty();
		assertThat(quote.voucher().code()).isEqualTo(code);
		assertThat(quote.voucher().discountAmount()).isEqualTo(30_000);
		assertThat(quote.voucher().combinable()).isFalse();
		assertThat(quote.voucher().description()).isNotBlank();
		assertThat(quote.betterPromotion()).isNull();
		// Chia theo thành tiền: 30.000 × 170/190 = 26.842,1 → 26.842 (+1đ lẻ dồn vào dòng lớn nhất), bút 3.157đ.
		assertThat(quote.lines()).extracting(QuoteLine::voucherDiscount).containsExactly(26_843.0, 3_157.0);
		assertThat(quote.totalDue()).isEqualTo(160_000);
		// Báo giá chỉ kiểm tra.
		assertThat(codeStatus(code)).isEqualTo("ISSUED");

		BillDto bill = checkout(SILVER_CUSTOMER, typed, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(bill.voucherCode()).isEqualTo(code);
		assertThat(bill.voucherDiscount()).isEqualTo(30_000);
		assertThat(bill.promotion()).isNull();
		assertThat(bill.orderDiscount()).isZero();
		assertThat(bill.totalDue()).isEqualTo(160_000);
		assertThat(bill.pointsEarned()).isEqualTo(1_600);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_500 + 1_600);

		Map<String, Object> saved = row("select * from Bill where orderID = ?", bill.orderId());
		assertThat(saved).containsEntry("voucherDiscount", 30_000.0).containsEntry("totalDue", 160_000.0)
				.containsEntry("promotionID", null);
		long codeId = jdbc.queryForObject("select codeID from VoucherCode where code = ?", Long.class,
				VoucherCodes.normalize(code));
		assertThat(saved.get("voucherCodeID")).isEqualTo(codeId);
		assertThat(jdbc.queryForList("select voucherDiscount from OrderDetail where orderID = ? order by productID",
				Double.class, bill.orderId())).containsExactly(26_843.0, 3_157.0);
		assertThat(codeStatus(code)).isEqualTo("USED");
		assertThat(row("select * from VoucherRedemption where codeID = ?", codeId))
				.containsEntry("orderID", bill.orderId()).containsEntry("storeID", STORE)
				.containsEntry("employeeID", MANAGER).containsEntry("discount", 30_000.0)
				.containsEntry("reversedAt", null);
		assertThat(count("select count(*) from VoucherEvent where codeID = ? and action = 'USED' and orderID = ?",
				codeId, bill.orderId())).isEqualTo(1);

		// Xem lại hoá đơn: giảm giá hoá đơn không gồm voucher.
		getWith(staff, "/api/bills/{id}", bill.orderId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.voucherCode").value(code)).andExpect(jsonPath("$.voucherDiscount").value(30_000))
				.andExpect(jsonPath("$.orderDiscount").value(0)).andExpect(jsonPath("$.totalDue").value(160_000));
		getWith(staff, "/api/bills?orderId={o}", bill.orderId())
				.andExpect(jsonPath("$.content[0].voucherCode").value(code))
				.andExpect(jsonPath("$.content[0].voucherDiscount").value(30_000));

		// Dùng lại: báo hoá đơn đã dùng.
		quoteCall(manager, DEFAULT_CUSTOMER, code, new CartItem(PEN, 1)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errors.reason").value("USED"))
				.andExpect(jsonPath("$.detail").value(containsString(bill.orderId())));
	}

	@Test
	void smallerVoucherSuggestsTheBetterOrderPromotion() throws Exception {
		String code = issuedCode(price(10_000));
		QuoteResponse quote = quote(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(quote.appliedPromotion()).isNull();
		assertThat(quote.voucher().discountAmount()).isEqualTo(10_000);
		assertThat(quote.totalDue()).isEqualTo(180_000);
		assertThat(quote.betterPromotion().promotion().promotionId()).isEqualTo("KM-HD-ALL-20K");
		assertThat(quote.betterPromotion().discountAmount()).isEqualTo(20_000);

		// Không nhập mã: như cũ.
		QuoteResponse without = quote(SILVER_CUSTOMER, " ", new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(without.voucher()).isNull();
		assertThat(without.voucherDiscount()).isZero();
		assertThat(without.betterPromotion()).isNull();
		assertThat(without.totalDue()).isEqualTo(170_000);
	}

	@Test
	void combinablePercentVoucherIsCappedAndComputedAfterTheOrderPromotion() throws Exception {
		String code = issuedCode(terms("10% tối đa 15.000đ", DiscountType.PERCENT, 10, 15_000.0, 0, true, false,
				List.of()));
		QuoteResponse quote = quote(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(quote.appliedPromotion().promotion().promotionId()).isEqualTo("KM-HD-ALL-20K");
		assertThat(quote.orderDiscount()).isEqualTo(20_000);
		// Còn 170.000đ sau KM hoá đơn: 10% = 17.000đ, tối đa 15.000đ.
		assertThat(quote.voucher().discountAmount()).isEqualTo(15_000);
		assertThat(quote.voucher().combinable()).isTrue();
		assertThat(quote.lines()).extracting(QuoteLine::voucherDiscount).containsExactly(13_422.0, 1_578.0);
		assertThat(quote.totalDue()).isEqualTo(155_000);

		BillDto bill = checkout(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(bill.promotion().promotion().promotionId()).isEqualTo("KM-HD-ALL-20K");
		assertThat(bill.orderDiscount()).isEqualTo(20_000);
		assertThat(bill.voucherDiscount()).isEqualTo(15_000);
		assertThat(bill.totalDue()).isEqualTo(155_000);

		// Tiền thực trả từng dòng = thành tiền − phần KM hoá đơn − phần voucher.
		ReturnableBillDto returnable = read(getWith(staff, "/api/bills/{id}/returnable", bill.orderId())
				.andExpect(status().isOk()).andReturn(), ReturnableBillDto.class);
		// Sách: (152.105,26 − 13.422) / 2 = 69.341,63; bút: 17.894,74 − 1.578 = 16.316,74.
		assertThat(returnable.lines()).filteredOn(l -> l.productId().equals(BOOK))
				.extracting(ReturnableLineDto::unitRefund).containsExactly(69_342.0);
		assertThat(returnable.lines()).filteredOn(l -> l.productId().equals(PEN))
				.extracting(ReturnableLineDto::unitRefund).containsExactly(16_317.0);
	}

	@Test
	void voucherExcludingDiscountedItemsOnlyReducesTheOtherLines() throws Exception {
		String code = issuedCode(terms("Không áp dụng hàng giảm giá", DiscountType.PRICE, 50_000, null, 0, false, true,
				List.of()));
		QuoteResponse quote = quote(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		// Chỉ bút được giảm, giảm tối đa bằng giá trị bút; phần dư mất.
		assertThat(quote.voucher().discountAmount()).isEqualTo(20_000);
		assertThat(quote.lines()).extracting(QuoteLine::voucherDiscount).containsExactly(0.0, 20_000.0);
		assertThat(quote.totalDue()).isEqualTo(170_000);

		assertThat(rejection(manager, SILVER_CUSTOMER, code, new CartItem(BOOK, 1))).isEqualTo("NOTHING_ELIGIBLE");
	}

	@Test
	void belowTheMinimumSubtotalTheShortfallIsShown() throws Exception {
		String code = issuedCode(terms("Đơn từ 100.000đ", DiscountType.PRICE, 20_000, null, 100_000, false, false,
				List.of()));
		quoteCall(manager, DEFAULT_CUSTOMER, code, new CartItem(PEN, 1)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errors.reason").value("MIN_SUBTOTAL"))
				.andExpect(jsonPath("$.detail").value(containsString("còn thiếu 80")));
		// Lỗi của giỏ hàng không tính là nhập sai.
		assertThat(count("select count(*) from VoucherFailedAttempt")).isZero();

		QuoteResponse enough = quote(DEFAULT_CUSTOMER, code, new CartItem(PEN, 5));
		assertThat(enough.voucher().discountAmount()).isEqualTo(20_000);
		assertThat(enough.totalDue()).isEqualTo(80_000);
	}

	@Test
	void eachRejectionReasonIsReported() throws Exception {
		String batch = createBatch(price(5_000));
		List<String> codes = issuedCodes(batch, 5);
		codesResult(postJson(admin, BATCHES + "/" + batch + "/codes/generate", new GenerateCodesRequest(1)));
		String fresh = jdbc.queryForObject("select code from VoucherCode where batchID = ? and status = 'NEW'",
				String.class, batch);
		long cancelledId = jdbc.queryForObject("select codeID from VoucherCode where code = ?", Long.class,
				VoucherCodes.normalize(codes.get(0)));
		codesResult(postJson(admin, BATCHES + "/" + batch + "/codes/cancel",
				new CancelCodesRequest(List.of(cancelledId), null, null, "Mất phiếu")));
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where code = ?", today.minusDays(5),
				today.minusDays(1), VoucherCodes.normalize(codes.get(1)));
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where code = ?", today.plusDays(2),
				today.plusDays(5), VoucherCodes.normalize(codes.get(2)));
		String otherStore = issuedCode(terms("Chỉ ST002", DiscountType.PRICE, 5_000, null, 0, false, false,
				List.of(OTHER_STORE)));
		String bound;
		String boundBatch = createBatch(new VoucherBatchRequest("Gắn khách 2", null, "", DiscountType.PRICE, 5_000,
				null, 0, false, null, false, false, true, null, today.plusDays(30), null, List.of()));
		codesResult(postJson(admin, BATCHES + "/" + boundBatch + "/codes/generate", new GenerateCodesRequest(1)));
		postJson(admin, BATCHES + "/" + boundBatch + "/activate", Map.of()).andExpect(status().isOk());
		bound = codesResult(postJson(admin, BATCHES + "/" + boundBatch + "/codes/issue",
				IssueCodesRequest.customer(SILVER_CUSTOMER, null))).codes().get(0).code();
		String members = issuedCode(new VoucherBatchRequest("Thành viên", null, "", DiscountType.PRICE, 5_000, null, 0,
				true, null, false, false, false, null, today.plusDays(30), null, List.of()));

		CartItem pen = new CartItem(PEN, 1);
		assertThat(rejection(manager, DEFAULT_CUSTOMER, "ABCD2345EF", pen)).isEqualTo("NOT_FOUND");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, fresh, pen)).isEqualTo("NOT_ISSUED");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, codes.get(0), pen)).isEqualTo("CANCELLED");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, codes.get(1), pen)).isEqualTo("EXPIRED");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, codes.get(2), pen)).isEqualTo("NOT_STARTED");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, otherStore, pen)).isEqualTo("OTHER_STORE");
		assertThat(rejection(manager, DEFAULT_CUSTOMER, bound, pen)).isEqualTo("CUSTOMER_MISMATCH");
		assertThat(rejection(manager, NEW_CUSTOMER, bound, pen)).isEqualTo("CUSTOMER_MISMATCH");
		assertThat(quote(SILVER_CUSTOMER, bound, pen).voucher().discountAmount()).isEqualTo(5_000);
		assertThat(rejection(manager, DEFAULT_CUSTOMER, members, pen)).isEqualTo("MEMBERS_ONLY");
		// Sai định dạng (client đã chặn, server vẫn kiểm tra).
		assertThat(rejection(manager, DEFAULT_CUSTOMER, "@@", pen)).isEqualTo("INVALID_FORMAT");
		// Chỉ không có mã, chưa phát hành, đã huỷ, sai định dạng là nhập sai (chống dò mã).
		assertThat(count("select count(*) from VoucherFailedAttempt where employeeID = ?", MANAGER)).isEqualTo(4);

		postJson(admin, BATCHES + "/" + batch + "/stop", new ReasonRequest("Hết ngân sách")).andExpect(status().isOk());
		assertThat(rejection(manager, DEFAULT_CUSTOMER, codes.get(3), pen)).isEqualTo("BATCH_STOPPED");
		// Thanh toán cũng xét lại: không có gì được ghi.
		checkoutCall(manager, DEFAULT_CUSTOMER, codes.get(3), null, pen).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.errors.reason").value("BATCH_STOPPED"));
		assertThat(count("select count(*) from Bill")).isZero();
	}

	@Test
	void twoRegistersUsingOneCodeEndWithExactlyOneBill() throws Exception {
		String code = issuedCode(price(5_000));
		int threads = 4;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch start = new CountDownLatch(1);
		List<MockHttpServletResponse> responses = new ArrayList<>();
		try {
			List<Future<MockHttpServletResponse>> results = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				String token = i % 2 == 0 ? manager : staff;
				Callable<MockHttpServletResponse> checkout = () -> {
					start.await(10, TimeUnit.SECONDS);
					return checkoutCall(token, DEFAULT_CUSTOMER, code, null, new CartItem(PEN, 1)).andReturn()
							.getResponse();
				};
				results.add(pool.submit(checkout));
			}
			start.countDown();
			for (Future<MockHttpServletResponse> result : results) {
				responses.add(result.get(60, TimeUnit.SECONDS));
			}
		} finally {
			pool.shutdownNow();
		}
		assertThat(responses).filteredOn(r -> r.getStatus() == 201).hasSize(1);
		for (MockHttpServletResponse response : responses) {
			if (response.getStatus() != 201) {
				assertThat(response.getStatus()).isEqualTo(422);
				JsonNode body = json.readTree(response.getContentAsByteArray());
				assertThat(body.path("code").asString()).isEqualTo("VOUCHER_NOT_APPLICABLE");
				assertThat(body.path("errors").path("reason").asString()).isEqualTo("USED");
			}
		}
		assertThat(count("select count(*) from Bill where status = true")).isEqualTo(1);
		assertThat(count("select count(*) from VoucherRedemption")).isEqualTo(1);
		assertThat(count("select count(*) from Bill where voucherCodeID is not null")).isEqualTo(1);
		assertThat(stockOf(STORE, PEN)).isEqualTo(99);
	}

	@Test
	void repeatedWrongCodesLockTheCashierUntilAManagerUnlocks() throws Exception {
		String code = issuedCode(price(5_000));
		CartItem pen = new CartItem(PEN, 1);
		for (int i = 0; i < 5; i++) {
			assertThat(rejection(staff, DEFAULT_CUSTOMER, "SAI" + i + "2345", pen)).isEqualTo("NOT_FOUND");
		}
		quoteCall(staff, DEFAULT_CUSTOMER, code, pen).andExpect(status().isTooManyRequests())
				.andExpect(jsonPath("$.code").value("VOUCHER_ENTRY_LOCKED"))
				.andExpect(jsonPath("$.errors.lockedUntil").exists());
		checkoutCall(staff, DEFAULT_CUSTOMER, code, null, pen).andExpect(status().isTooManyRequests());
		// Bán không dùng voucher vẫn được; người khác không bị khoá.
		quoteCall(staff, DEFAULT_CUSTOMER, null, pen).andExpect(status().isOk());
		quoteCall(manager, DEFAULT_CUSTOMER, code, pen).andExpect(status().isOk());
		assertThat(codeStatus(code)).isEqualTo("ISSUED");

		postJson(manager, "/api/voucher-codes/unlock", new UnlockVoucherEntryRequest(STAFF))
				.andExpect(status().isOk());
		quoteCall(staff, DEFAULT_CUSTOMER, code, pen).andExpect(status().isOk())
				.andExpect(jsonPath("$.voucher.discountAmount").value(5_000));
	}

	// ----------------------------------------------------------------------------- đơn tạm

	@Test
	void draftRemembersTheCodeWithoutReservingIt() throws Exception {
		String code = issuedCode(price(5_000));
		String typed = " " + code.toLowerCase() + " ";
		DraftDto draft = read(postJson(manager, "/api/sales/drafts",
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), typed))
				.andExpect(status().isCreated()).andReturn(), DraftDto.class);
		assertThat(draft.voucherCode()).isEqualTo(code);
		assertThat(row("select draftVoucherCode, voucherCodeID, voucherDiscount from Bill where orderID = ?",
				draft.orderId())).containsEntry("draftVoucherCode", VoucherCodes.normalize(code))
				.containsEntry("voucherCodeID", null).containsEntry("voucherDiscount", 0.0);
		assertThat(codeStatus(code)).isEqualTo("ISSUED");
		getWith(staff, "/api/sales/drafts/{id}", draft.orderId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.voucherCode").value(code));

		// Chỉ kiểm tra định dạng; mã chưa phát hành, không có... vẫn nhớ (mở lại đơn thì báo giá lại).
		putJson(manager, "/api/sales/drafts/" + draft.orderId(),
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), "@@ sai"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.voucherCode").exists());
		putJson(manager, "/api/sales/drafts/" + draft.orderId(),
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), "KHONGCO2345"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.voucherCode").value(VoucherCodes.format("KHONGCO2345")));
		assertThat(count("select count(*) from VoucherFailedAttempt")).isZero();
		putJson(manager, "/api/sales/drafts/" + draft.orderId(),
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), null))
				.andExpect(status().isOk()).andExpect(jsonPath("$.voucherCode").doesNotExist());
		assertThat(row("select draftVoucherCode from Bill where orderID = ?", draft.orderId()))
				.containsEntry("draftVoucherCode", null);

		// Mở lại đơn tạm và thanh toán với mã: đơn tạm bị xoá, hoá đơn dùng mã.
		putJson(manager, "/api/sales/drafts/" + draft.orderId(),
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 2)), code)).andExpect(status().isOk());
		BillDto bill = read(checkoutCall(staff, DEFAULT_CUSTOMER, code, draft.orderId(), new CartItem(PEN, 2))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(bill.voucherDiscount()).isEqualTo(5_000);
		assertThat(bill.totalDue()).isEqualTo(35_000);
		assertThat(count("select count(*) from Bill where status = false")).isZero();
		assertThat(codeStatus(code)).isEqualTo("USED");

		// Đơn tạm nhớ cả mã đã dùng: không giữ chỗ nên không kiểm tra; báo giá lại mới báo.
		DraftDto again = read(postJson(manager, "/api/sales/drafts",
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)), code))
				.andExpect(status().isCreated()).andReturn(), DraftDto.class);
		assertThat(again.voucherCode()).isEqualTo(code);
		assertThat(rejection(manager, DEFAULT_CUSTOMER, again.voucherCode(), new CartItem(PEN, 1))).isEqualTo("USED");
	}

	// ----------------------------------------------------------------------------- đổi trả

	@Test
	void refundsArePaidAmountsAndOnlyAWholeReturnRestoresTheCode() throws Exception {
		String code = issuedCode(price(30_000));
		BillDto bill = checkout(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		long codeId = jdbc.queryForObject("select codeID from VoucherCode where code = ?", Long.class,
				VoucherCodes.normalize(code));

		// Thực trả: sách 170.000 − 26.843 = 143.157đ (2 cuốn), bút 20.000 − 3.157 = 16.843đ.
		ReturnableBillDto returnable = read(getWith(staff, "/api/bills/{id}/returnable", bill.orderId())
				.andExpect(status().isOk()).andReturn(), ReturnableBillDto.class);
		assertThat(returnable.lines()).extracting(ReturnableLineDto::unitRefund).containsExactly(71_579.0, 16_843.0);

		ReturnOrderDto first = refund(bill.orderId(), line(BOOK, 1));
		assertThat(first.refund()).isEqualTo(71_579); // round(143.157 / 2)
		assertThat(codeStatus(code)).isEqualTo("USED"); // trả một phần: không khôi phục

		ReturnOrderDto second = refund(bill.orderId(), line(BOOK, 1), line(PEN, 1));
		assertThat(second.refund()).isEqualTo(71_578 + 16_843);
		// Tổng tiền hoàn đúng bằng tiền khách đã trả: giá trị voucher không được hoàn.
		assertThat(first.refund() + second.refund()).isEqualTo(bill.totalDue());

		assertThat(codeStatus(code)).isEqualTo("ISSUED");
		Map<String, Object> redemption = row("select * from VoucherRedemption where codeID = ?", codeId);
		assertThat(redemption.get("reversedAt")).isNotNull();
		assertThat(redemption).containsEntry("returnOrderID", second.returnOrderId());
		assertThat(count("select count(*) from VoucherEvent where codeID = ? and action = 'RESTORED'", codeId))
				.isEqualTo(1);
		// Hoá đơn gốc giữ lịch sử.
		assertThat(row("select voucherCodeID, voucherDiscount from Bill where orderID = ?", bill.orderId()))
				.containsEntry("voucherCodeID", codeId).containsEntry("voucherDiscount", 30_000.0);

		// Mã dùng lại được trên hoá đơn khác.
		BillDto reuse = checkout(SILVER_CUSTOMER, code, new CartItem(BOOK, 1), new CartItem(PEN, 1));
		assertThat(reuse.voucherDiscount()).isEqualTo(30_000);
		assertThat(codeStatus(code)).isEqualTo("USED");
		assertThat(count("select count(*) from VoucherRedemption where codeID = ? and reversedAt is null", codeId))
				.isEqualTo(1);

		// Báo cáo voucher: lần dùng đã khôi phục không tính.
		VoucherReportDto report = report(admin, ApiPaths.REPORTS_VOUCHERS, VoucherReportDto.class);
		assertThat(report.billsWithVoucher()).isEqualTo(1);
		assertThat(report.voucherDiscount()).isEqualTo(30_000);
		assertThat(report.rows()).singleElement().satisfies(row -> {
			assertThat(row.used()).isEqualTo(1);
			assertThat(row.salesAmount()).isEqualTo(reuse.totalDue());
		});
	}

	@Test
	void expiredCodeOrStoppedBatchIsNotRestored() throws Exception {
		String expired = issuedCode(price(5_000));
		String stoppedBatch = createBatch(price(5_000));
		String stopped = issuedCodes(stoppedBatch, 1).get(0);
		BillDto first = checkout(SILVER_CUSTOMER, expired, new CartItem(PEN, 1));
		BillDto second = checkout(SILVER_CUSTOMER, stopped, new CartItem(PEN, 1));
		// Mã hết hạn từ hôm qua (hoá đơn mua trong hạn).
		jdbc.update("update VoucherCode set validFrom = ?, validTo = ? where code = ?", today.minusDays(5),
				today.minusDays(1), VoucherCodes.normalize(expired));
		postJson(admin, BATCHES + "/" + stoppedBatch + "/stop", new ReasonRequest("Lộ mã")).andExpect(status().isOk());

		assertThat(refund(first.orderId(), line(PEN, 1)).refund()).isEqualTo(15_000);
		assertThat(refund(second.orderId(), line(PEN, 1)).refund()).isEqualTo(15_000);
		assertThat(codeStatus(expired)).isEqualTo("USED");
		assertThat(codeStatus(stopped)).isEqualTo("USED");
		assertThat(count("select count(*) from VoucherRedemption where reversedAt is null")).isEqualTo(2);
		assertThat(count("select count(*) from VoucherEvent where action = 'RESTORED'")).isZero();
	}

	// ----------------------------------------------------------------------------- thống kê

	@Test
	void reportsKeepTheVoucherDiscountApartFromTheOrderPromotion() throws Exception {
		String batch = createBatch(price(30_000));
		String code = issuedCodes(batch, 3).get(0);
		BillDto withVoucher = checkout(SILVER_CUSTOMER, code, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		BillDto withPromotion = checkout(SILVER_CUSTOMER, null, new CartItem(BOOK, 1), new CartItem(PEN, 1));
		assertThat(withPromotion.orderDiscount()).isEqualTo(20_000);
		assertThat(withPromotion.totalDue()).isEqualTo(85_000);
		String otherStoreBatch = createBatch(terms("Chỉ ST002", DiscountType.PRICE, 5_000, null, 0, false, false,
				List.of(OTHER_STORE)));
		issuedCodes(otherStoreBatch, 2);

		SalesFigures totals = report(admin, ApiPaths.REPORTS_SALES, SalesReportDto.class).totals();
		assertThat(totals.grossAmount()).isCloseTo(340_000, within(0.01));
		assertThat(totals.productDiscount()).isCloseTo(45_000, within(0.01));
		assertThat(totals.orderDiscount()).isCloseTo(20_000, within(0.01));
		assertThat(totals.voucherDiscount()).isCloseTo(30_000, within(0.01));
		assertThat(totals.salesAmount()).isCloseTo(245_000, within(0.01));
		assertThat(totals.grossAmount() - totals.productDiscount() - totals.orderDiscount() - totals.voucherDiscount())
				.isCloseTo(totals.salesAmount(), within(0.01));

		PromotionReportDto promotions = report(admin, ApiPaths.REPORTS_PROMOTIONS, PromotionReportDto.class);
		assertThat(promotions.rows()).filteredOn(r -> r.promotionId().equals("KM-HD-ALL-20K"))
				.singleElement().satisfies(r -> assertThat(r.discountAmount()).isCloseTo(20_000, within(0.01)));

		VoucherReportDto report = report(admin, ApiPaths.REPORTS_VOUCHERS, VoucherReportDto.class);
		assertThat(report.billsWithVoucher()).isEqualTo(1);
		assertThat(report.salesWithVoucher()).isEqualTo(160_000);
		assertThat(report.voucherDiscount()).isEqualTo(30_000);
		assertThat(report.billsWithoutVoucher()).isEqualTo(1);
		assertThat(report.salesWithoutVoucher()).isEqualTo(85_000);
		assertThat(report.averageWithVoucher()).isEqualTo(160_000);
		// Theo thuế suất: sách 10%, bút 8%.
		assertThat(report.discountByVat()).containsExactly(new VoucherVatLine(8.0, 3_157), new VoucherVatLine(10.0,
				26_843));
		assertThat(report.rows()).extracting(VoucherReportRow::batchId).containsExactly(batch, otherStoreBatch);
		VoucherReportRow row = report.rows().get(0);
		assertThat(row.status()).isEqualTo(VoucherBatchStatus.ACTIVE);
		assertThat(row.created()).isEqualTo(3);
		assertThat(row.issued()).isEqualTo(3);
		assertThat(row.used()).isEqualTo(1);
		assertThat(row.billCount()).isEqualTo(1);
		assertThat(row.discountAmount()).isEqualTo(30_000);
		assertThat(row.salesAmount()).isEqualTo(160_000);
		assertThat(row.useRate()).isCloseTo(100.0 / 3, within(1e-9));
		assertThat(report.rows().get(1).issued()).isEqualTo(2);
		assertThat(report.rows().get(1).used()).isZero();

		// Xem riêng ST001: không có đợt chỉ dùng ở ST002.
		VoucherReportDto own = read(getWith(manager, ApiPaths.REPORTS_VOUCHERS + "?storeId={s}&from={f}&to={t}", STORE,
				today.toString(), today.toString()).andExpect(status().isOk()).andReturn(), VoucherReportDto.class);
		assertThat(own.header().storeId()).isEqualTo(STORE);
		assertThat(own.rows()).extracting(VoucherReportRow::batchId).containsExactly(batch);
		assertThat(own.voucherDiscount()).isEqualTo(30_000);
		getWith(staff, ApiPaths.REPORTS_VOUCHERS + "?from={f}&to={t}", today.toString(), today.toString())
				.andExpect(status().isForbidden());
	}
}
