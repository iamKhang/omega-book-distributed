package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.dto.payment.ManualConfirmRequest;
import com.omegabook.common.dto.payment.PaymentAttemptDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpServer;

/** API thanh toán qua cổng của client: đường dẫn, thân yêu cầu, đọc kết quả, lỗi. */
class PaymentApiTest {

	private static final String ATTEMPT = """
			{"attemptId":"TT221220260001","provider":"PAYOS","status":"PENDING","amount":40000,
			 "description":"OB TT221220260001","qrCode":"000201","checkoutUrl":"https://pay.example.test/x",
			 "deeplink":null,"createdAt":"2026-12-22T10:00:00","expiresAt":"2026-12-22T10:10:00","secondsLeft":598,
			 "paidAt":null,"orderId":null,"bill":null,"issue":null,"issueDetail":null,"sandbox":false}""";

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private volatile int status = 200;
	private volatile String body = ATTEMPT;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/api/", exchange -> {
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " "
					+ new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
			byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
			exchange.getResponseHeaders().add("Content-Type",
					status >= 400 ? "application/problem+json" : "application/json");
			exchange.sendResponseHeaders(status, bytes.length);
			try (OutputStream out = exchange.getResponseBody()) {
				out.write(bytes);
			}
		});
		server.start();
		api = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	@Test
	void startPollCancelAndConfirm() {
		status = 201;
		PaymentAttemptDto started = api.startPayment(new CheckoutRequest("KH0000", List.of(new CartItem("SP01", 2)),
				null, PaymentMethod.PAYOS, null, null, "Q01", null));
		assertEquals("TT221220260001", started.attemptId());
		assertEquals(PaymentProvider.PAYOS, started.provider());
		assertEquals(598, started.secondsLeft());
		status = 200;
		api.payment("tt221220260001");
		api.cancelPayment("TT221220260001", "Khách đổi ý");
		api.confirmPaymentManually("TT221220260001",
				new ManualConfirmRequest("Đã thấy tiền", "FT1", new Confirmation("NV02", "matkhau")));
		assertTrue(requests.get(0).startsWith("POST /api/payment-attempts {"), requests.get(0));
		assertTrue(requests.get(0).contains("\"paymentMethod\":\"PAYOS\""));
		assertTrue(requests.get(1).startsWith("GET /api/payment-attempts/tt221220260001"));
		assertTrue(requests.get(2).startsWith("POST /api/payment-attempts/TT221220260001/cancel {\"reason\":\"Khách đổi ý\"}"),
				requests.get(2));
		assertTrue(requests.get(3).startsWith("POST /api/payment-attempts/TT221220260001/manual-confirm"));
		assertTrue(requests.get(3).contains("\"approver\":{\"employeeId\":\"NV02\""));
	}

	@Test
	void transactionFiltersAndErrors() {
		body = "{\"content\":[],\"page\":0,\"size\":50,\"totalElements\":0,\"totalPages\":0}";
		api.paymentTransactions("ST001", PaymentProvider.MOMO, PaymentAttemptStatus.PAID, true,
				LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 22), 0, 50);
		api.paymentTransactions(null, null, null, false, null, null, 1, 20);
		assertEquals("GET /api/payment-transactions?storeId=ST001&provider=MOMO&status=PAID&issuesOnly=true"
				+ "&from=2026-12-01&to=2026-12-22&page=0&size=50 ", requests.get(0));
		assertEquals("GET /api/payment-transactions?page=1&size=20 ", requests.get(1));

		status = 502;
		body = "{\"title\":\"Lỗi\",\"status\":502,\"detail\":\"Cổng thanh toán không trả lời kịp\","
				+ "\"code\":\"PAYMENT_GATEWAY_ERROR\"}";
		ApiException error = assertThrows(ApiException.class, () -> api.startPayment(new CheckoutRequest("KH0000",
				List.of(new CartItem("SP01", 1)), null, PaymentMethod.MOMO, null, null, "Q01", null)));
		assertTrue(error.is(ApiErrorCode.PAYMENT_GATEWAY_ERROR));
		assertEquals("Cổng thanh toán không trả lời kịp", error.getMessage());
	}

	@Test
	void providersCarryNoSecrets() {
		body = "[{\"provider\":\"MOMO\",\"method\":\"MOMO\",\"displayName\":\"MoMo\",\"enabled\":true,"
				+ "\"sandbox\":true,\"refundSupported\":true,\"expirySeconds\":600}]";
		var providers = api.paymentProviders();
		assertEquals(1, providers.size());
		assertEquals(PaymentMethod.MOMO, providers.get(0).method());
		assertTrue(providers.get(0).sandbox());
		assertEquals("GET /api/payment-providers ", requests.get(0));
	}
}
