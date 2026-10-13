package com.omegabook.server.devices;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.support.FakeGateways;
import com.omegabook.server.support.IntegrationTest;

import jakarta.servlet.http.Cookie;

/**
 * Tiền của quầy từ bản web (W1): thanh toán, mã QR PayOS / MoMo, nộp tiền giữa ca, thu thêm khi đổi trả đều lấy quầy
 * theo máy (cookie mã máy), không theo {@code registerId} trình duyệt gửi. JavaFX, Swing giữ cách chọn quầy cũ.
 */
class WebRegisterPaymentIntegrationTest extends IntegrationTest {

	private static final String REGISTER_1 = "ST001-Q1";
	private static final String REGISTER_2 = "ST001-Q2";
	private static final String SEEDED_SESSION = "CATEST0001";
	private static final String PEN = "SP21010001";
	private static final String BOOK = "SP11020001";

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
	}

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		FakeGateways.PAYOS.reset();
		FakeGateways.MOMO.reset();
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	// ---------------------------------------------------------------- helpers

	private static MockHttpServletRequestBuilder web(MockHttpServletRequestBuilder request, String token,
			Cookie device) {
		request.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0");
		if (token != null) {
			request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
		}
		if (device != null) {
			request.cookie(device);
		}
		return request;
	}

	private ResultActions webPost(String token, Cookie device, String path, Object body) throws Exception {
		return mvc.perform(web(post(path), token, device).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(body)));
	}

	private Cookie register(String registerId) throws Exception {
		MvcResult result = webPost(manager, null, ApiPaths.DEVICES, new RegisterDeviceRequest(registerId, "Máy"))
				.andExpect(status().isCreated()).andReturn();
		return new Cookie(ApiHeaders.DEVICE_COOKIE,
				result.getResponse().getCookie(ApiHeaders.DEVICE_COOKIE).getValue());
	}

	/** Mở ca ở quầy của máy, trả mã ca. */
	private String openAt(Cookie device) throws Exception {
		MvcResult opened = webPost(staff, device, ApiPaths.CASH_SESSIONS,
				new OpenCashSessionRequest(null, List.of(new CashCountLine(500_000, 1)), null))
				.andExpect(status().isCreated()).andReturn();
		return json.readTree(opened.getResponse().getContentAsByteArray()).path("sessionId").asString();
	}

	private static CheckoutRequest cash(String registerId, CartItem... items) {
		return new CheckoutRequest(DEFAULT_CUSTOMER, List.of(items), null, PaymentMethod.CASH, 500_000d, null,
				registerId, null);
	}

	private static CheckoutRequest qr(PaymentMethod method, String registerId, CartItem... items) {
		return new CheckoutRequest(DEFAULT_CUSTOMER, List.of(items), null, method, null, null, registerId, null);
	}

	private String sessionOfBill(String orderId) {
		return jdbc.queryForObject("select cashSessionID from Bill where orderID = ?", String.class, orderId);
	}

	// ---------------------------------------------------------------- thanh toán

	@Test
	void webCheckoutGoesToTheDevicesRegisterAndIgnoresNoOther() throws Exception {
		CartItem pen = new CartItem(PEN, 1);
		// Chưa đăng kí máy: không thanh toán được từ web, dù cửa hàng có một quầy đang mở ca.
		webPost(staff, null, ApiPaths.SALES_CHECKOUT, cash(null, pen)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));

		Cookie q2 = register(REGISTER_2);
		// Quầy 2 chưa mở ca: báo cần mở ca (không rơi vào ca đang mở của Quầy 1).
		webPost(staff, q2, ApiPaths.SALES_CHECKOUT, cash(null, pen)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		// Gửi quầy khác: bị từ chối.
		webPost(staff, q2, ApiPaths.SALES_CHECKOUT, cash(REGISTER_1, pen)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"))
				.andExpect(jsonPath("$.registerId").value(REGISTER_2));

		String session = openAt(q2);
		BillDto bill = read(webPost(staff, q2, ApiPaths.SALES_CHECKOUT, cash(null, pen))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(sessionOfBill(bill.orderId())).isEqualTo(session);
		BillDto same = read(webPost(staff, q2, ApiPaths.SALES_CHECKOUT, cash(REGISTER_2, pen))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(sessionOfBill(same.orderId())).isEqualTo(session);

		// Máy bị thu hồi: không bán được nữa.
		long id = jdbc.queryForObject("select deviceID from RegisterDevice where registerID = ?", Long.class,
				REGISTER_2);
		webPost(manager, null, ApiPaths.DEVICES + "/" + id + ApiPaths.REVOKE, Map.of()).andExpect(status().isOk());
		webPost(staff, q2, ApiPaths.SALES_CHECKOUT, cash(null, pen)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_REVOKED"));
	}

	@Test
	void fxCheckoutStillChoosesTheRegister() throws Exception {
		register(REGISTER_2);
		BillDto bill = read(postJson(staff, ApiPaths.SALES_CHECKOUT, cash(REGISTER_1, new CartItem(PEN, 1)))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(sessionOfBill(bill.orderId())).isEqualTo(SEEDED_SESSION);
		// Không gửi quầy: quầy duy nhất đang mở ca của cửa hàng, như trước.
		BillDto only = read(postJson(staff, ApiPaths.SALES_CHECKOUT, cash(null, new CartItem(PEN, 1)))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
		assertThat(sessionOfBill(only.orderId())).isEqualTo(SEEDED_SESSION);
	}

	@Test
	void tokenOfAWebLoginCannotDropTheHeaderToChooseAnotherRegister() throws Exception {
		Cookie q2 = register(REGISTER_2);
		MvcResult login = mvc.perform(withCsrf(web(post(ApiPaths.AUTH_LOGIN), null, q2))
				.contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(STAFF, PASSWORD, true)))).andExpect(status().isOk())
				.andReturn();
		assertThat(read(login, LoginResponse.class).accessToken()).isNull();
		// Token của phiên web chỉ nằm trong cookie HttpOnly; lấy ra như kẻ đọc được cookie của trình duyệt.
		String webToken = login.getResponse().getCookie(ApiHeaders.SESSION_COOKIE).getValue();
		// Như máy quầy JavaFX (không header web, không cookie), chọn Quầy 1 đang mở ca: vẫn bị coi là bản web.
		postJson(webToken, ApiPaths.SALES_CHECKOUT, cash(REGISTER_1, new CartItem(PEN, 1)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
		postJson(webToken, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.DROPS,
				new CashDropRequest(List.of(new CashCountLine(500_000, 1)), null, new Confirmation(MANAGER, PASSWORD)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
	}

	// ---------------------------------------------------------------- mã QR

	@Test
	void webPaymentAttemptsBelongToTheDevicesRegister() throws Exception {
		CartItem pen = new CartItem(PEN, 2);
		Cookie q2 = register(REGISTER_2);
		webPost(staff, q2, ApiPaths.PAYMENT_ATTEMPTS, qr(PaymentMethod.PAYOS, null, pen))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CASH_SESSION_REQUIRED"));
		webPost(staff, q2, ApiPaths.PAYMENT_ATTEMPTS, qr(PaymentMethod.PAYOS, REGISTER_1, pen))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));
		webPost(staff, null, ApiPaths.PAYMENT_ATTEMPTS, qr(PaymentMethod.MOMO, null, pen))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));

		String session = openAt(q2);
		PaymentAttemptDto attempt = read(webPost(staff, q2, ApiPaths.PAYMENT_ATTEMPTS,
				qr(PaymentMethod.PAYOS, null, pen)).andExpect(status().isCreated()).andReturn(),
				PaymentAttemptDto.class);
		assertThat(row("select registerID, cashSessionID from PaymentAttempt where attemptID = ?",
				attempt.attemptId())).containsEntry("registerid", REGISTER_2).containsEntry("cashsessionid", session);

		// Máy của quầy khác (cùng cửa hàng) không hỏi, huỷ, xác nhận tay được mã của quầy này.
		Cookie q1 = register(REGISTER_1);
		String attemptPath = ApiPaths.PAYMENT_ATTEMPTS + "/" + attempt.attemptId();
		mvc.perform(web(get(attemptPath), staff, q1)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));
		webPost(staff, q1, attemptPath + ApiPaths.CANCEL, Map.of()).andExpect(status().isConflict());
		webPost(staff, q1, attemptPath + ApiPaths.MANUAL_CONFIRM,
				new ManualConfirmRequest("Khách đưa màn hình", null, new Confirmation(MANAGER, PASSWORD)))
				.andExpect(status().isConflict());
		// Máy của Quầy 2 vẫn hỏi được.
		mvc.perform(web(get(attemptPath), staff, q2)).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("PENDING"));
		// Người đối soát xem được từ máy nào cũng được.
		mvc.perform(web(get(attemptPath), manager, null)).andExpect(status().isOk());

		// Khách trả: máy quầy hỏi thấy hoá đơn vào đúng ca của Quầy 2.
		FakeGateways.PAYOS.pay(jdbc.queryForObject("select orderCode from PaymentAttempt where attemptID = ?",
				Long.class, attempt.attemptId()), 40_000);
		PaymentAttemptDto paid = read(mvc.perform(web(get(attemptPath), staff, q2)).andExpect(status().isOk())
				.andReturn(), PaymentAttemptDto.class);
		assertThat(paid.orderId()).isNotNull();
		assertThat(sessionOfBill(paid.orderId())).isEqualTo(session);
	}

	// ---------------------------------------------------------------- nộp tiền, đổi trả

	@Test
	void webCashDropOnlyAtTheRegistersDevice() throws Exception {
		Cookie q2 = register(REGISTER_2);
		CashDropRequest drop = new CashDropRequest(List.of(new CashCountLine(500_000, 1)), null,
				new Confirmation(MANAGER, PASSWORD));
		webPost(staff, null, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.DROPS, drop)
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
		webPost(staff, q2, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.DROPS, drop)
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));
		Cookie q1 = register(REGISTER_1);
		webPost(staff, q1, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.DROPS, drop)
				.andExpect(status().isCreated()).andExpect(jsonPath("$.amount").value(500_000));
		// Máy quầy JavaFX: như trước.
		postJson(staff, ApiPaths.CASH_SESSIONS + "/" + SEEDED_SESSION + ApiPaths.DROPS,
				new CashDropRequest(List.of(new CashCountLine(200_000, 1)), null, new Confirmation(MANAGER, PASSWORD)))
				.andExpect(status().isCreated());
	}

	@Test
	void webReturnApprovalCollectsTheDifferenceAtTheDevicesRegister() throws Exception {
		BillDto bill = read(postJson(manager, ApiPaths.SALES_CHECKOUT, new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 2)), null, PaymentMethod.ATM, null, null)).andExpect(status().isCreated())
				.andReturn(), BillDto.class);
		ReturnOrderDto pending = read(postJson(staff, "/api/returns", new ReturnRequest(bill.orderId(),
				ReturnType.EXCHANGE, "Sách bị lỗi in", List.of(new ReturnLineRequest(PEN, 1, 1)),
				List.of(new CartItem(BOOK, 1)), null)).andExpect(status().isCreated()).andReturn(),
				ReturnOrderDto.class);
		String approve = "/api/returns/" + pending.returnOrderId() + "/approve";
		webPost(manager, null, approve, new ApproveReturnRequest(PaymentMethod.CASH))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("DEVICE_NOT_REGISTERED"));
		Cookie q2 = register(REGISTER_2);
		webPost(manager, q2, approve, new ApproveReturnRequest(PaymentMethod.CASH, REGISTER_1))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEVICE_REGISTER_MISMATCH"));
		Cookie q1 = register(REGISTER_1);
		webPost(manager, q1, approve, new ApproveReturnRequest(PaymentMethod.CASH)).andExpect(status().isOk());
		assertThat(row("select cashSessionID from ReturnOrder where returnOrderID = ?", pending.returnOrderId()))
				.containsEntry("cashsessionid", SEEDED_SESSION);
	}
}
