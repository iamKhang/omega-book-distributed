package com.omegabook.server.payments;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.payment.CancelPaymentRequest;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.payment.PaymentProviderDto;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.ResolvePaymentRequest;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.FakeGateways;
import com.omegabook.server.support.FakeGateways.FakeMomo.RefundMode;
import com.omegabook.server.support.IntegrationTest;

/**
 * Thanh toán PayOS, MoMo với máy chủ giả của cổng ({@link FakeGateways}): tạo mã, cổng gọi về (chữ kí đúng / sai,
 * lặp lại, sai thứ tự), server tự hỏi cổng, sai số tiền, huỷ rồi tiền tới muộn, hết hạn, lỗi / hết thời gian chờ của
 * cổng, xác nhận tay, đối soát, hoàn tiền MoMo (thành công, lỗi, chưa rõ kết quả), kết ca và báo cáo.
 */
class PaymentIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001"; // 20.000đ
	private static final String BOOK = "SP11020001"; // 85.000đ sau giảm giá
	private static final String SESSION = "CATEST0001"; // ST001-Q1, mở bởi STAFF, đầu ca 1.000.000đ

	@DynamicPropertySource
	static void gateways(DynamicPropertyRegistry registry) {
		registry.add("omega.payments.payos.base-url", FakeGateways.PAYOS::baseUrl);
		registry.add("omega.payments.payos.client-id", () -> FakeGateways.PAYOS_CLIENT_ID);
		registry.add("omega.payments.payos.api-key", () -> FakeGateways.PAYOS_API_KEY);
		registry.add("omega.payments.payos.checksum-key", () -> FakeGateways.PAYOS_CHECKSUM_KEY);
		registry.add("omega.payments.momo.endpoint", FakeGateways.MOMO::baseUrl);
		registry.add("omega.payments.momo.partner-code", () -> FakeGateways.MOMO_PARTNER);
		registry.add("omega.payments.momo.access-key", () -> FakeGateways.MOMO_ACCESS_KEY);
		registry.add("omega.payments.momo.secret-key", () -> FakeGateways.MOMO_SECRET_KEY);
		registry.add("omega.payments.reconcile-enabled", () -> "false");
		registry.add("omega.payments.poll-interval", () -> "0s");
		registry.add("omega.payments.request-timeout", () -> "1500ms");
		registry.add("omega.payments.public-base-url", () -> "https://omega.example.test");
	}

	@Autowired
	private PaymentReconciler reconciler;

	private String staff;
	private String manager;

	@BeforeEach
	void setUp() throws Exception {
		FakeGateways.PAYOS.reset();
		FakeGateways.MOMO.reset();
		staff = login(STAFF);
		manager = login(MANAGER);
	}

	// ----------------------------------------------------------------------------- helpers

	private static CheckoutRequest cart(PaymentMethod method, String draftId, CartItem... items) {
		return new CheckoutRequest(DEFAULT_CUSTOMER, List.of(items), null, method, null, draftId, null, null);
	}

	private ResultActions startRequest(String token, CheckoutRequest request) throws Exception {
		return postJson(token, "/api/payment-attempts", request);
	}

	private PaymentAttemptDto start(PaymentMethod method, CartItem... items) throws Exception {
		return read(startRequest(staff, cart(method, null, items)).andExpect(status().isCreated()).andReturn(),
				PaymentAttemptDto.class);
	}

	private PaymentAttemptDto poll(String attemptId) throws Exception {
		return read(getWith(staff, "/api/payment-attempts/{id}", attemptId).andExpect(status().isOk()).andReturn(),
				PaymentAttemptDto.class);
	}

	private long orderCodeOf(String attemptId) {
		return jdbc.queryForObject("select orderCode from PaymentAttempt where attemptID = ?", Long.class, attemptId);
	}

	private String providerOrderOf(String attemptId) {
		return jdbc.queryForObject("select providerOrderID from PaymentAttempt where attemptID = ?", String.class,
				attemptId);
	}

	private ResultActions payosWebhook(String body) throws Exception {
		return mvc.perform(post("/api/payment-webhooks/payos").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private ResultActions momoIpn(String body) throws Exception {
		return mvc.perform(post("/api/payment-webhooks/momo").contentType(MediaType.APPLICATION_JSON).content(body));
	}

	private int billCount() {
		return jdbc.queryForObject("select count(*) from Bill where status = true", Integer.class);
	}

	private Map<String, Object> attemptRow(String attemptId) {
		return row("select * from PaymentAttempt where attemptID = ?", attemptId);
	}

	private void expireNow(String attemptId) {
		jdbc.update("update PaymentAttempt set expiresAt = expiresAt - interval '1 hour', "
				+ "createdAt = createdAt - interval '1 hour' where attemptID = ?", attemptId);
	}

	private static java.time.LocalDate today() {
		return java.time.LocalDate.now(java.time.ZoneId.of("Asia/Ho_Chi_Minh"));
	}

	// ----------------------------------------------------------------------------- cổng

	@Test
	void providersShowConfigurationWithoutSecrets() throws Exception {
		String body = getWith(staff, "/api/payment-providers").andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		List<PaymentProviderDto> providers = List.of(json.readValue(body, PaymentProviderDto[].class));
		assertThat(providers).extracting(PaymentProviderDto::provider).containsExactly(PaymentProvider.PAYOS,
				PaymentProvider.MOMO);
		assertThat(providers).allMatch(PaymentProviderDto::enabled);
		assertThat(providers.get(0).sandbox()).isFalse();
		assertThat(providers.get(0).refundSupported()).isFalse();
		assertThat(providers.get(1).refundSupported()).isTrue();
		assertThat(body).doesNotContain(FakeGateways.PAYOS_API_KEY, FakeGateways.PAYOS_CHECKSUM_KEY,
				FakeGateways.PAYOS_CLIENT_ID, FakeGateways.MOMO_SECRET_KEY, FakeGateways.MOMO_ACCESS_KEY);
	}

	// ----------------------------------------------------------------------------- PayOS

	@Test
	void payosWebhookCompletesOrderExactlyOnce() throws Exception {
		int stockBefore = stockOf(STORE, PEN);
		int billsBefore = billCount();
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 2));
		assertThat(attempt.status()).isEqualTo(PaymentAttemptStatus.PENDING);
		assertThat(attempt.amount()).isEqualTo(40_000);
		assertThat(attempt.qrCode()).startsWith("000201");
		assertThat(attempt.secondsLeft()).isBetween(590L, 600L);
		assertThat(attempt.description()).isEqualTo("OB " + attempt.attemptId());
		// Chưa trả: tồn kho, hoá đơn chưa đổi.
		assertThat(stockOf(STORE, PEN)).isEqualTo(stockBefore);
		// Gửi payOS địa chỉ đưa khách về của server; webhook đăng kí một lần trên trang payOS.
		assertThat(FakeGateways.PAYOS.requests.get(0)).contains("https://omega.example.test/api/payment-return");

		String webhook = FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 40_000);
		payosWebhook(webhook).andExpect(status().isOk()).andExpect(jsonPath("$.success").value(true));
		// Cổng gửi lại cùng lời gọi (lặp, hoặc tới sau lần hỏi): không tạo thêm hoá đơn.
		payosWebhook(webhook).andExpect(status().isOk());

		PaymentAttemptDto paid = poll(attempt.attemptId());
		assertThat(paid.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(paid.issue()).isNull();
		assertThat(paid.qrCode()).isNull();
		assertThat(paid.bill()).isNotNull();
		assertThat(paid.bill().paymentMethod()).isEqualTo(PaymentMethod.PAYOS);
		assertThat(paid.bill().totalDue()).isEqualTo(40_000);
		assertThat(paid.bill().change()).isZero();
		assertThat(billCount()).isEqualTo(billsBefore + 1);
		assertThat(stockOf(STORE, PEN)).isEqualTo(stockBefore - 2);
		Map<String, Object> bill = row("select paymentMethod, payment, cashSessionID from Bill where orderID = ?",
				paid.orderId());
		assertThat(bill).containsEntry("paymentMethod", "PAYOS").containsEntry("payment", true)
				.containsEntry("cashSessionID", SESSION);
		assertThat(attemptRow(attempt.attemptId())).containsEntry("providerTransactionID", "FT1001")
				.containsEntry("paidAmount", 40_000.0);

		// Nhật ký ghi đủ, không có khoá hay chữ kí.
		List<String> payloads = jdbc.queryForList("select coalesce(payload, '') || ' ' || coalesce(message, '') "
				+ "from PaymentEvent where attemptID = ?", String.class, attempt.attemptId());
		assertThat(jdbc.queryForList("select kind || ':' || outcome from PaymentEvent where attemptID = ?",
				String.class, attempt.attemptId())).contains("CREATE:OK", "WEBHOOK:SUCCESS", "WEBHOOK:PAID",
						"WEBHOOK:DUPLICATE", "BILL:OK");
		for (String payload : payloads) {
			assertThat(payload).doesNotContain(FakeGateways.PAYOS_API_KEY, FakeGateways.PAYOS_CHECKSUM_KEY,
					FakeGateways.PAYOS_CLIENT_ID);
		}
		assertThat(String.join(" ", payloads)).contains("\"signature\":\"***\"");
	}

	@Test
	void webhookWithBadSignatureIsRejectedAndLogged() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		long orderCode = orderCodeOf(attempt.attemptId());
		// Kẻ gian gửi "đã trả" không có chữ kí đúng.
		payosWebhook(FakeGateways.PAYOS.webhook(orderCode, 20_000, "FAKE1", "x", false))
				.andExpect(status().isBadRequest());
		payosWebhook("not json").andExpect(status().isBadRequest());
		// Dữ liệu bị sửa số tiền sau khi kí.
		String tampered = FakeGateways.PAYOS.webhook(orderCode, 20_000, "FAKE2", "OB " + attempt.attemptId(), true)
				.replace("\"amount\":20000", "\"amount\":2000000");
		payosWebhook(tampered).andExpect(status().isBadRequest());

		assertThat(attemptRow(attempt.attemptId())).containsEntry("status", "PENDING");
		assertThat(jdbc.queryForObject("select count(*) from PaymentEvent where outcome = 'INVALID_SIGNATURE'",
				Integer.class)).isEqualTo(2);
		assertThat(jdbc.queryForObject("select count(*) from PaymentEvent where outcome = 'MALFORMED'",
				Integer.class)).isEqualTo(1);
	}

	@Test
	void unknownOrderInWebhookIsAcknowledged() throws Exception {
		// payOS gửi lời gọi thử khi đăng kí địa chỉ webhook.
		payosWebhook(FakeGateways.PAYOS.webhook(123, 3000, "TF1", "VQRIO123", true)).andExpect(status().isOk());
		assertThat(jdbc.queryForObject("select count(*) from PaymentEvent where outcome = 'UNKNOWN_ORDER'",
				Integer.class)).isEqualTo(1);
	}

	@Test
	void pollingFindsPaymentWithoutWebhook() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		assertThat(poll(attempt.attemptId()).status()).isEqualTo(PaymentAttemptStatus.PENDING);

		FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 20_000); // cổng không gọi về được

		PaymentAttemptDto paid = poll(attempt.attemptId());
		assertThat(paid.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(paid.orderId()).isNotNull();
		// Webhook tới muộn sau khi đã hỏi được: không tạo thêm hoá đơn.
		int bills = billCount();
		var link = FakeGateways.PAYOS.links.get(orderCodeOf(attempt.attemptId()));
		payosWebhook(FakeGateways.PAYOS.webhook(link.orderCode, 20_000,
				(String) link.transactions.get(0).get("reference"), link.description, true))
				.andExpect(status().isOk());
		assertThat(billCount()).isEqualTo(bills);
		assertThat(attemptRow(attempt.attemptId()).get("issue")).isNull();
	}

	@Test
	void wrongAmountIsFlaggedAndCreatesNoBill() throws Exception {
		int bills = billCount();
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 2));
		payosWebhook(FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 30_000)).andExpect(status().isOk());

		PaymentAttemptDto result = poll(attempt.attemptId());
		assertThat(result.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(result.issue()).isEqualTo(PaymentIssue.AMOUNT_MISMATCH);
		assertThat(result.orderId()).isNull();
		assertThat(billCount()).isEqualTo(bills);

		// Đối soát: quản lí thấy giao dịch lệch, đánh dấu đã xử lí.
		String body = getWith(manager, "/api/payment-transactions?issuesOnly=true").andExpect(status().isOk())
				.andReturn().getResponse().getContentAsString();
		assertThat(body).contains(attempt.attemptId()).contains("AMOUNT_MISMATCH");
		postJson(manager, "/api/payment-transactions/" + attempt.attemptId() + "/resolve",
				new ResolvePaymentRequest("")).andExpect(status().isBadRequest());
		PaymentTransactionDetailDto resolved = read(postJson(manager,
				"/api/payment-transactions/" + attempt.attemptId() + "/resolve",
				new ResolvePaymentRequest("Đã chuyển khoản trả khách 30.000đ")).andExpect(status().isOk()).andReturn(),
				PaymentTransactionDetailDto.class);
		assertThat(resolved.transaction().needsAttention()).isFalse();
		assertThat(resolved.transaction().resolutionNote()).contains("30.000");
		assertThat(resolved.events()).extracting(e -> e.kind()).contains("CREATE", "WEBHOOK", "RESOLVE");
		assertThat(getWith(manager, "/api/payment-transactions?issuesOnly=true").andReturn().getResponse()
				.getContentAsString()).doesNotContain(attempt.attemptId());
	}

	@Test
	void reconciliationNeedsPermission() throws Exception {
		getWith(staff, "/api/payment-transactions").andExpect(status().isForbidden());
		getWith(login(ACCOUNTANT), "/api/payment-transactions").andExpect(status().isOk());
		getWith(login(OTHER_STORE_STAFF), "/api/payment-transactions").andExpect(status().isForbidden());
	}

	@Test
	void cancelledThenPaidLateIsFlaggedNotBilled() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		PaymentAttemptDto cancelled = read(postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/cancel",
				new CancelPaymentRequest("Khách đổi ý")).andExpect(status().isOk()).andReturn(),
				PaymentAttemptDto.class);
		assertThat(cancelled.status()).isEqualTo(PaymentAttemptStatus.CANCELLED);
		long orderCode = orderCodeOf(attempt.attemptId());
		assertThat(FakeGateways.PAYOS.links.get(orderCode).status).isEqualTo("CANCELLED");
		// Huỷ lần nữa: không còn chờ.
		postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/cancel", new CancelPaymentRequest(null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_NOT_PENDING"));

		int bills = billCount();
		payosWebhook(FakeGateways.PAYOS.pay(orderCode, 20_000)).andExpect(status().isOk());
		Map<String, Object> row = attemptRow(attempt.attemptId());
		assertThat(row).containsEntry("status", "PAID").containsEntry("issue", "LATE_PAYMENT");
		assertThat(row.get("orderID")).isNull();
		assertThat(billCount()).isEqualTo(bills);
	}

	@Test
	void lateMoneyFoundByBackgroundReconciliation() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/cancel", null).andExpect(status().isOk());
		var link = FakeGateways.PAYOS.links.get(orderCodeOf(attempt.attemptId()));
		link.status = "PENDING"; // giả lập: lệnh huỷ không tới được payOS, khách vẫn trả
		FakeGateways.PAYOS.pay(link.orderCode, 20_000);
		jdbc.update("update PaymentAttempt set lastCheckedAt = null where attemptID = ?", attempt.attemptId());

		reconciler.run();

		assertThat(attemptRow(attempt.attemptId())).containsEntry("issue", "LATE_PAYMENT");
	}

	@Test
	void expiredCodeStopsWaitingAndCanBeRegenerated() throws Exception {
		PaymentAttemptDto first = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		expireNow(first.attemptId());
		PaymentAttemptDto expired = poll(first.attemptId());
		assertThat(expired.status()).isEqualTo(PaymentAttemptStatus.EXPIRED);
		assertThat(expired.secondsLeft()).isZero();
		assertThat(expired.qrCode()).isNull();

		// Tạo lại mã cho cùng giỏ hàng.
		PaymentAttemptDto second = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		assertThat(second.attemptId()).isNotEqualTo(first.attemptId());
		assertThat(orderCodeOf(second.attemptId())).isNotEqualTo(orderCodeOf(first.attemptId()));
		// Mã mới thay mã còn chờ của quầy.
		PaymentAttemptDto third = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		assertThat(attemptRow(second.attemptId())).containsEntry("status", "CANCELLED");
		assertThat(FakeGateways.PAYOS.links.get(orderCodeOf(second.attemptId())).status).isEqualTo("CANCELLED");
		assertThat(poll(third.attemptId()).status()).isEqualTo(PaymentAttemptStatus.PENDING);
	}

	@Test
	void gatewayErrorsAndTimeoutsFailTheAttempt() throws Exception {
		FakeGateways.PAYOS.failCreateCode = "231";
		startRequest(staff, cart(PaymentMethod.PAYOS, null, new CartItem(PEN, 1))).andExpect(status().isBadGateway())
				.andExpect(jsonPath("$.code").value("PAYMENT_GATEWAY_ERROR"));
		FakeGateways.PAYOS.failCreateCode = null;

		FakeGateways.PAYOS.delayMillis = 2500; // quá request-timeout 1,5 giây
		startRequest(staff, cart(PaymentMethod.PAYOS, null, new CartItem(PEN, 1))).andExpect(status().isBadGateway());
		FakeGateways.PAYOS.delayMillis = 0;

		FakeGateways.PAYOS.badResponseSignature = true; // phản hồi bị sửa trên đường truyền
		startRequest(staff, cart(PaymentMethod.PAYOS, null, new CartItem(PEN, 1))).andExpect(status().isBadGateway());
		FakeGateways.PAYOS.badResponseSignature = false;

		assertThat(jdbc.queryForList("select status from PaymentAttempt", String.class)).containsOnly("FAILED");
		assertThat(jdbc.queryForObject("select count(*) from PaymentEvent where kind = 'CREATE' and outcome = "
				+ "'INVALID_SIGNATURE'", Integer.class)).isEqualTo(1);
		// Cổng lỗi khi đang chờ: vẫn chờ, không mất trạng thái.
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		FakeGateways.PAYOS.down = true;
		assertThat(poll(attempt.attemptId()).status()).isEqualTo(PaymentAttemptStatus.PENDING);
	}

	@Test
	void requiresOpenShiftAndRejectsGatewayMethodsOnCashCheckout() throws Exception {
		startRequest(staff, new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)), null,
				PaymentMethod.PAYOS, null, null, "ST001-Q2", null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		postJson(staff, "/api/sales/checkout", cart(PaymentMethod.MOMO, null, new CartItem(PEN, 1)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PAYMENT_METHOD_NOT_SUPPORTED"));
		startRequest(staff, cart(PaymentMethod.CASH, null, new CartItem(PEN, 1)))
				.andExpect(status().isUnprocessableContent());
		assertThat(FakeGateways.PAYOS.requests).isEmpty();
	}

	@Test
	void pendingCodeBlocksCashCheckoutAndShiftClose() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		postJson(staff, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)),
				null, PaymentMethod.CASH, 20_000.0, null)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_PENDING"));
		CloseCashSessionRequest close = new CloseCashSessionRequest(
				List.of(new CashCountLine(500_000, 2)), 0, null, new Confirmation(ACCOUNTANT, PASSWORD));
		postJson(staff, "/api/cash-sessions/" + SESSION + "/close", close).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_PENDING"));

		// Khách trả xong: kết ca được; tiền qua cổng không vào két (tiền phải có = tiền đầu ca).
		payosWebhook(FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 20_000)).andExpect(status().isOk());
		CashSessionDto closed = read(postJson(staff, "/api/cash-sessions/" + SESSION + "/close", close)
				.andExpect(status().isOk()).andReturn(), CashSessionDto.class);
		assertThat(closed.expected()).isEqualTo(1_000_000);
		assertThat(closed.totals().payosSales()).isEqualTo(20_000);
		assertThat(closed.totals().cashSales()).isZero();
		assertThat(closed.totals().gatewayIn()).isEqualTo(20_000);
		assertThat(closed.variance()).isZero();
	}

	@Test
	void draftWithPendingCodeIsLockedAndRemovedWhenPaid() throws Exception {
		DraftDto draft = read(postJson(staff, "/api/sales/drafts",
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)))).andExpect(status().isCreated())
				.andReturn(), DraftDto.class);
		PaymentAttemptDto attempt = read(startRequest(staff, cart(PaymentMethod.PAYOS, draft.orderId(),
				new CartItem(PEN, 1))).andExpect(status().isCreated()).andReturn(), PaymentAttemptDto.class);
		putJson(staff, "/api/sales/drafts/" + draft.orderId(), new DraftRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 3)))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("PAYMENT_PENDING"));
		deleteWith(staff, "/api/sales/drafts/" + draft.orderId()).andExpect(status().isConflict());

		payosWebhook(FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 20_000)).andExpect(status().isOk());
		assertThat(poll(attempt.attemptId()).orderId()).isNotNull();
		getWith(staff, "/api/sales/drafts/{id}", draft.orderId()).andExpect(status().isNotFound());
	}

	@Test
	void paymentForOrderThatCannotBeCreatedIsKeptForReconciliation() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 2));
		setStock(STORE, PEN, 1); // quầy khác vừa bán hết
		payosWebhook(FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 40_000)).andExpect(status().isOk());

		PaymentAttemptDto result = poll(attempt.attemptId());
		assertThat(result.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(result.issue()).isEqualTo(PaymentIssue.ORDER_NOT_CREATED);
		assertThat(result.issueDetail()).contains("Đã nhận tiền");
		assertThat(result.orderId()).isNull();
		assertThat(stockOf(STORE, PEN)).isEqualTo(1);
		// payOS không có API hoàn tiền: hoàn qua cổng bị từ chối, phải chuyển khoản tay.
		postJson(manager, "/api/payment-transactions/" + attempt.attemptId() + "/gateway-refund",
				Map.of("reason", "Hết hàng")).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("GATEWAY_REFUND_NOT_ALLOWED"));
	}

	@Test
	void manualConfirmNeedsPermissionAndIsClearedByGateway() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 1));
		postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/manual-confirm",
				new ManualConfirmRequest("Khách đưa màn hình CK", null, null)).andExpect(status().isForbidden());
		postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/manual-confirm",
				new ManualConfirmRequest("Khách đưa màn hình CK", null, new Confirmation(MANAGER, "sai")))
				.andExpect(status().isUnprocessableContent());

		PaymentAttemptDto confirmed = read(postJson(staff,
				"/api/payment-attempts/" + attempt.attemptId() + "/manual-confirm",
				new ManualConfirmRequest("Khách đưa màn hình CK thành công 10:42", "FT999",
						new Confirmation(MANAGER, PASSWORD))).andExpect(status().isOk()).andReturn(),
				PaymentAttemptDto.class);
		assertThat(confirmed.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(confirmed.orderId()).isNotNull();
		assertThat(confirmed.issue()).isEqualTo(PaymentIssue.MANUAL_CONFIRMED);
		assertThat(attemptRow(attempt.attemptId())).containsEntry("manualConfirmedBy", MANAGER);
		assertThat(jdbc.queryForObject("select count(*) from PaymentEvent where kind = 'MANUAL_CONFIRM' "
				+ "and employeeID = ?", Integer.class, MANAGER)).isEqualTo(1);

		// Tiền về tới payOS sau đó: tác vụ nền thấy cổng xác nhận, xoá vấn đề, không tạo hoá đơn thứ hai.
		int bills = billCount();
		FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 20_000);
		jdbc.update("update PaymentAttempt set lastCheckedAt = null where attemptID = ?", attempt.attemptId());
		reconciler.run();
		Map<String, Object> row = attemptRow(attempt.attemptId());
		assertThat(row.get("resolvedAt")).isNotNull();
		assertThat(row).containsEntry("providerTransactionID", "FT1001");
		assertThat(billCount()).isEqualTo(bills);
	}

	// ----------------------------------------------------------------------------- MoMo

	@Test
	void momoIpnCompletesOrder() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.MOMO, new CartItem(BOOK, 1));
		assertThat(attempt.sandbox()).isFalse(); // máy chủ giả không phải test-payment.momo.vn
		assertThat(attempt.qrCode()).startsWith("momo://");
		assertThat(attempt.deeplink()).startsWith("momo://");
		String orderId = providerOrderOf(attempt.attemptId());
		assertThat(orderId).startsWith("OB");
		assertThat(FakeGateways.MOMO.requests.get(0)).contains("https://omega.example.test/api/payment-webhooks/momo");

		String ipn = FakeGateways.MOMO.pay(orderId);
		momoIpn(ipn).andExpect(status().isNoContent());
		momoIpn(ipn).andExpect(status().isNoContent()); // MoMo gửi lại

		PaymentAttemptDto paid = poll(attempt.attemptId());
		assertThat(paid.status()).isEqualTo(PaymentAttemptStatus.PAID);
		assertThat(paid.bill().paymentMethod()).isEqualTo(PaymentMethod.MOMO);
		assertThat(paid.bill().totalDue()).isEqualTo(85_000);
		assertThat(jdbc.queryForObject("select count(*) from PaymentAttempt where orderID is not null",
				Integer.class)).isEqualTo(1);
	}

	@Test
	void momoIpnWithWrongSignatureOrPartnerIsRejected() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.MOMO, new CartItem(PEN, 1));
		var order = FakeGateways.MOMO.orders.get(providerOrderOf(attempt.attemptId()));
		momoIpn(FakeGateways.MOMO.ipn(order, 0, order.amount, "wrong-secret", FakeGateways.MOMO_PARTNER))
				.andExpect(status().isBadRequest());
		momoIpn(FakeGateways.MOMO.ipn(order, 0, order.amount, FakeGateways.MOMO_SECRET_KEY, "OTHERPARTNER"))
				.andExpect(status().isBadRequest());
		// Thất bại (khách từ chối): không đổi gì.
		momoIpn(FakeGateways.MOMO.ipn(order, 1006, order.amount, FakeGateways.MOMO_SECRET_KEY,
				FakeGateways.MOMO_PARTNER)).andExpect(status().isNoContent());
		assertThat(attemptRow(attempt.attemptId())).containsEntry("status", "PENDING");
	}

	@Test
	void momoPollingAndExpiry() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.MOMO, new CartItem(PEN, 1));
		var order = FakeGateways.MOMO.orders.get(providerOrderOf(attempt.attemptId()));
		order.resultCode = 1005; // MoMo báo hết hạn
		assertThat(poll(attempt.attemptId()).status()).isEqualTo(PaymentAttemptStatus.EXPIRED);

		PaymentAttemptDto second = start(PaymentMethod.MOMO, new CartItem(PEN, 1));
		FakeGateways.MOMO.pay(providerOrderOf(second.attemptId()));
		assertThat(poll(second.attemptId()).status()).isEqualTo(PaymentAttemptStatus.PAID);
	}

	private String momoBill(CartItem... items) throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.MOMO, items);
		momoIpn(FakeGateways.MOMO.pay(providerOrderOf(attempt.attemptId()))).andExpect(status().isNoContent());
		return poll(attempt.attemptId()).orderId();
	}

	private ReturnOrderDto returnPen(String orderId, BankAccount bank) throws Exception {
		ReturnOrderDto created = read(postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND,
				"Khách đổi ý", List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(), bank))
				.andExpect(status().isCreated()).andReturn(), ReturnOrderDto.class);
		return read(postJson(manager, "/api/returns/" + created.returnOrderId() + "/approve",
				new ApproveReturnRequest(null)).andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);
	}

	@Test
	void momoReturnIsRefundedThroughMomo() throws Exception {
		String orderId = momoBill(new CartItem(PEN, 2));
		ReturnOrderDto approved = returnPen(orderId, null); // không cần tài khoản ngân hàng

		assertThat(approved.refund()).isEqualTo(20_000);
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.REFUNDED);
		assertThat(approved.refundReference()).startsWith("MoMo ");
		assertThat(FakeGateways.MOMO.refunds.values()).containsExactly(20_000L);
		assertThat(row("select status, amount from GatewayRefund where returnOrderID = ?", approved.returnOrderId()))
				.containsEntry("status", "SUCCEEDED").containsEntry("amount", 20_000.0);

		SalesReportDto report = read(getWith(manager, "/api/reports/sales?storeId=" + STORE + "&from=" + today() + "&to=" + today()).andExpect(status().isOk())
				.andReturn(), SalesReportDto.class);
		assertThat(report.payments().momoBills()).isEqualTo(1);
		assertThat(report.payments().momoSales()).isEqualTo(40_000);
		assertThat(report.payments().refundsGateway()).isEqualTo(20_000);
		assertThat(report.payments().refundsTransferred()).isZero();
	}

	@Test
	void failedMomoRefundStaysPendingAndCanBeRetried() throws Exception {
		String orderId = momoBill(new CartItem(PEN, 2));
		FakeGateways.MOMO.refundMode = RefundMode.FAIL;
		ReturnOrderDto approved = returnPen(orderId, null);
		assertThat(approved.status().name()).isEqualTo("APPROVED");
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.PENDING);
		String attemptId = jdbc.queryForObject("select attemptID from PaymentAttempt where orderID = ?", String.class,
				orderId);
		assertThat(attemptRow(attemptId)).containsEntry("issue", "REFUND_FAILED");

		String accountant = login(ACCOUNTANT);
		String pending = getWith(accountant, "/api/refunds").andReturn().getResponse().getContentAsString();
		assertThat(pending).contains(approved.returnOrderId()).contains("\"gatewayStatus\":\"FAILED\"")
				.contains("\"paymentMethod\":\"MOMO\"");

		FakeGateways.MOMO.refundMode = RefundMode.SUCCESS;
		RefundDto retried = read(postJson(accountant, "/api/refunds/" + approved.returnOrderId() + "/gateway-retry",
				null).andExpect(status().isOk()).andReturn(), RefundDto.class);
		assertThat(retried.status()).isEqualTo(RefundStatus.REFUNDED);
		assertThat(retried.gatewayStatus()).isEqualTo(GatewayRefundStatus.SUCCEEDED);
		assertThat(attemptRow(attemptId).get("resolvedAt")).isNotNull();
		// Đã hoàn qua MoMo: kế toán không ghi chuyển khoản tay thêm.
		postJson(accountant, "/api/refunds/" + approved.returnOrderId() + "/complete", Map.of("reference", "FT1"))
				.andExpect(status().isConflict());
	}

	@Test
	void momoRefundTimeoutIsResolvedByQueryNotResent() throws Exception {
		String orderId = momoBill(new CartItem(PEN, 2));
		FakeGateways.MOMO.refundMode = RefundMode.TIMEOUT;
		ReturnOrderDto approved = returnPen(orderId, null);
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.PENDING);
		assertThat(row("select status from GatewayRefund where returnOrderID = ?", approved.returnOrderId()))
				.containsEntry("status", "PENDING");
		// Kế toán không ghi chuyển khoản tay khi chưa rõ kết quả.
		postJson(login(ACCOUNTANT), "/api/refunds/" + approved.returnOrderId() + "/complete",
				Map.of("reference", "FT1")).andExpect(status().isConflict());

		FakeGateways.MOMO.refundMode = RefundMode.SUCCESS;
		jdbc.update("update GatewayRefund set lastCheckedAt = now() - interval '1 hour'");
		reconciler.run();

		assertThat(row("select status from GatewayRefund where returnOrderID = ?", approved.returnOrderId()))
				.containsEntry("status", "SUCCEEDED");
		assertThat(((Number) row("select refundStatus from ReturnOrder where returnOrderID = ?",
				approved.returnOrderId()).get("refundStatus")).intValue()).isEqualTo(RefundStatus.REFUNDED.code());
		// Chỉ một lệnh hoàn được gửi.
		assertThat(FakeGateways.MOMO.refunds).hasSize(1);
	}

	@Test
	void payosReturnStillNeedsBankTransfer() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.PAYOS, new CartItem(PEN, 2));
		payosWebhook(FakeGateways.PAYOS.pay(orderCodeOf(attempt.attemptId()), 40_000)).andExpect(status().isOk());
		String orderId = poll(attempt.attemptId()).orderId();
		postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND, "Khách đổi ý",
				List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(), null)).andExpect(status().isBadRequest());
		ReturnOrderDto approved = returnPen(orderId, new BankAccount("MB Bank", "0001112223", "NGUYEN VAN KHACH"));
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.PENDING);
		assertThat(jdbc.queryForObject("select count(*) from GatewayRefund", Integer.class)).isZero();
	}

	@Test
	void exchangeExtraPaymentCannotUseGateway() throws Exception {
		String orderId = momoBill(new CartItem(PEN, 1));
		ReturnOrderDto created = read(postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.EXCHANGE,
				"Đổi sang sách", List.of(new ReturnLineRequest(PEN, 1, 1)), List.of(new CartItem(BOOK, 1)), null))
				.andExpect(status().isCreated()).andReturn(), ReturnOrderDto.class);
		postJson(manager, "/api/returns/" + created.returnOrderId() + "/approve",
				new ApproveReturnRequest(PaymentMethod.MOMO)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("PAYMENT_METHOD_NOT_SUPPORTED"));
	}

	@Test
	void unbilledMomoPaymentCanBeRefundedFromReconciliation() throws Exception {
		PaymentAttemptDto attempt = start(PaymentMethod.MOMO, new CartItem(PEN, 1));
		postJson(staff, "/api/payment-attempts/" + attempt.attemptId() + "/cancel", null).andExpect(status().isOk());
		momoIpn(FakeGateways.MOMO.pay(providerOrderOf(attempt.attemptId()))).andExpect(status().isNoContent());
		assertThat(attemptRow(attempt.attemptId())).containsEntry("issue", "LATE_PAYMENT");

		PaymentTransactionDetailDto detail = read(postJson(manager,
				"/api/payment-transactions/" + attempt.attemptId() + "/gateway-refund",
				Map.of("reason", "Khách trả sau khi huỷ")).andExpect(status().isOk()).andReturn(),
				PaymentTransactionDetailDto.class);
		assertThat(detail.refunds()).singleElement()
				.satisfies(r -> assertThat(r.status()).isEqualTo(GatewayRefundStatus.SUCCEEDED));
		assertThat(detail.transaction().refundedAmount()).isEqualTo(20_000);
		assertThat(detail.transaction().needsAttention()).isFalse();
		// Đã hoàn hết.
		postJson(manager, "/api/payment-transactions/" + attempt.attemptId() + "/gateway-refund",
				Map.of("reason", "lần 2")).andExpect(status().isUnprocessableContent());
	}
}
