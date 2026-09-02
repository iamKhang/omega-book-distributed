package com.omegabook.server.support;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicLong;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;

/**
 * Máy chủ giả của payOS và MoMo (JDK HttpServer) cho integration test: mạng của máy build không tới được cổng thật.
 * Chữ kí được tính ở đây bằng cách làm riêng (không dùng mã của server) để kiểm tra chéo. Khoá dưới đây là chuỗi thử,
 * không phải khoá thật.
 */
public final class FakeGateways {

	public static final String PAYOS_CLIENT_ID = "test-payos-client-id";
	public static final String PAYOS_API_KEY = "test-payos-api-key-value";
	public static final String PAYOS_CHECKSUM_KEY = "test-payos-checksum-key-value";
	public static final String MOMO_PARTNER = "MOMOTESTPARTNER";
	public static final String MOMO_ACCESS_KEY = "test-momo-access-key-value";
	public static final String MOMO_SECRET_KEY = "test-momo-secret-key-value";

	private static final JsonMapper JSON = JsonMapper.builder()
			.enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS).build();

	public static final FakePayOs PAYOS = new FakePayOs();
	public static final FakeMomo MOMO = new FakeMomo();

	private FakeGateways() {
	}

	static String hmac(String key, String data) {
		try {
			Mac mac = Mac.getInstance("HmacSHA256");
			mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
			StringBuilder out = new StringBuilder();
			for (byte b : mac.doFinal(data.getBytes(StandardCharsets.UTF_8))) {
				out.append(String.format("%02x", b));
			}
			return out.toString();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

	/** Chuỗi kí của payOS (dữ liệu thử không có kí tự cần escape, nên JSON xếp khoá của Jackson giống Go). */
	static String payosSign(Map<String, Object> data) {
		StringBuilder out = new StringBuilder();
		for (Map.Entry<String, Object> entry : new TreeMap<>(data).entrySet()) {
			if (!out.isEmpty()) {
				out.append('&');
			}
			out.append(entry.getKey()).append('=');
			Object value = entry.getValue();
			if (value == null) {
				continue;
			}
			if (value instanceof Map<?, ?> || value instanceof List<?>) {
				out.append(JSON.writeValueAsString(value));
			} else {
				out.append(value);
			}
		}
		return hmac(PAYOS_CHECKSUM_KEY, out.toString());
	}

	public abstract static class Fake {

		protected HttpServer server;
		/** Mọi lời gọi tới (đường dẫn + nội dung + header), để test kiểm tra. */
		public final List<String> requests = Collections.synchronizedList(new ArrayList<>());
		public volatile int delayMillis;
		public volatile boolean down;

		public synchronized String baseUrl() {
			if (server == null) {
				try {
					server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
				} catch (IOException e) {
					throw new IllegalStateException(e);
				}
				server.setExecutor(Executors.newFixedThreadPool(4));
				server.createContext("/", this::dispatch);
				server.start();
			}
			return "http://127.0.0.1:" + server.getAddress().getPort();
		}

		private void dispatch(HttpExchange exchange) throws IOException {
			try {
				String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
				requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getPath() + " "
						+ exchange.getRequestHeaders() + " " + body);
				if (delayMillis > 0) {
					Thread.sleep(delayMillis);
				}
				if (down) {
					send(exchange, 503, "{\"message\":\"down\"}");
					return;
				}
				Object response = handle(exchange.getRequestMethod(), exchange.getRequestURI().getPath(),
						body.isEmpty() ? null : JSON.readTree(body), exchange);
				send(exchange, 200, JSON.writeValueAsString(response));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
			} catch (RuntimeException e) {
				send(exchange, 500, "{\"message\":\"" + e.getMessage() + "\"}");
			}
		}

		private static void send(HttpExchange exchange, int status, String body) {
			try {
				byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().add("Content-Type", "application/json");
				exchange.sendResponseHeaders(status, bytes.length);
				try (OutputStream out = exchange.getResponseBody()) {
					out.write(bytes);
				}
			} catch (IOException e) {
				// Client đã ngắt (hết thời gian chờ).
			} finally {
				exchange.close();
			}
		}

		abstract Object handle(String method, String path, JsonNode body, HttpExchange exchange);

		public void reset() {
			requests.clear();
			delayMillis = 0;
			down = false;
		}
	}

	// ======================================================================== payOS

	public static final class FakePayOs extends Fake {

		public static final class Link {
			public final long orderCode;
			public final long amount;
			public final String description;
			public volatile String status = "PENDING";
			public volatile long amountPaid;
			public final List<Map<String, Object>> transactions = Collections.synchronizedList(new ArrayList<>());

			Link(long orderCode, long amount, String description) {
				this.orderCode = orderCode;
				this.amount = amount;
				this.description = description;
			}
		}

		public final Map<Long, Link> links = new ConcurrentHashMap<>();
		/** Mã lỗi trả về cho lần tạo link kế tiếp ({@code null}: thành công). */
		public volatile String failCreateCode;
		/** Kí sai phản hồi (giả lập bị sửa trên đường truyền). */
		public volatile boolean badResponseSignature;
		private final AtomicLong reference = new AtomicLong(1000);

		@Override
		public void reset() {
			super.reset();
			links.clear();
			reference.set(1000);
			failCreateCode = null;
			badResponseSignature = false;
		}

		@Override
		Object handle(String method, String path, JsonNode body, HttpExchange exchange) {
			if (!PAYOS_CLIENT_ID.equals(exchange.getRequestHeaders().getFirst("x-client-id"))
					|| !PAYOS_API_KEY.equals(exchange.getRequestHeaders().getFirst("x-api-key"))) {
				return Map.of("code", "401", "desc", "Sai thông tin xác thực");
			}
			if (method.equals("POST") && path.equals("/v2/payment-requests")) {
				long orderCode = body.get("orderCode").asLong();
				long amount = body.get("amount").asLong();
				String description = body.get("description").asString();
				String expected = hmac(PAYOS_CHECKSUM_KEY, "amount=" + amount + "&cancelUrl="
						+ body.get("cancelUrl").asString() + "&description=" + description + "&orderCode=" + orderCode
						+ "&returnUrl=" + body.get("returnUrl").asString());
				if (!expected.equals(body.get("signature").asString())) {
					return Map.of("code", "201", "desc", "Chữ kí không hợp lệ");
				}
				if (failCreateCode != null) {
					return Map.of("code", failCreateCode, "desc", "Đơn thanh toán đã tồn tại");
				}
				Link link = new Link(orderCode, amount, description);
				links.put(orderCode, link);
				Map<String, Object> data = new LinkedHashMap<>();
				data.put("bin", "970422");
				data.put("accountNumber", "113366668888");
				data.put("accountName", "OMEGA BOOK");
				data.put("amount", amount);
				data.put("description", description);
				data.put("orderCode", orderCode);
				data.put("currency", "VND");
				data.put("paymentLinkId", "plink" + orderCode);
				data.put("status", "PENDING");
				data.put("expiredAt", body.get("expiredAt").asLong());
				data.put("checkoutUrl", "https://pay.example.test/web/plink" + orderCode);
				data.put("qrCode", "00020101021238570010A000000727012700069704220113113366668888020" + orderCode);
				return envelope(data);
			}
			if (path.startsWith("/v2/payment-requests/")) {
				String[] parts = path.split("/");
				long orderCode = Long.parseLong(parts[3]);
				Link link = links.get(orderCode);
				if (link == null) {
					return Map.of("code", "101", "desc", "Không tìm thấy đơn thanh toán");
				}
				if (method.equals("POST") && parts.length == 5 && parts[4].equals("cancel")) {
					if (link.status.equals("PENDING")) {
						link.status = "CANCELLED";
					}
					return envelope(info(link));
				}
				return envelope(info(link));
			}
			return Map.of("code", "404", "desc", "Không có API " + path);
		}

		private Map<String, Object> info(Link link) {
			Map<String, Object> data = new LinkedHashMap<>();
			data.put("id", "plink" + link.orderCode);
			data.put("orderCode", link.orderCode);
			data.put("amount", link.amount);
			data.put("amountPaid", link.amountPaid);
			data.put("amountRemaining", Math.max(0, link.amount - link.amountPaid));
			data.put("status", link.status);
			data.put("createdAt", "2026-12-22T10:00:00+07:00");
			data.put("transactions", new ArrayList<>(link.transactions));
			data.put("cancellationReason", null);
			data.put("canceledAt", null);
			return data;
		}

		private Map<String, Object> envelope(Map<String, Object> data) {
			Map<String, Object> response = new LinkedHashMap<>();
			response.put("code", "00");
			response.put("desc", "success");
			response.put("data", data);
			response.put("signature", badResponseSignature ? "0".repeat(64) : payosSign(data));
			return response;
		}

		/** Khách chuyển khoản vào link (kể cả link đã huỷ / hết hạn); trả về thân webhook payOS đã kí. */
		public String pay(long orderCode, long amount) {
			Link link = links.get(orderCode);
			String ref = "FT" + reference.incrementAndGet();
			Map<String, Object> transaction = new LinkedHashMap<>();
			transaction.put("reference", ref);
			transaction.put("amount", amount);
			transaction.put("accountNumber", "113366668888");
			transaction.put("description", link.description);
			transaction.put("transactionDateTime", "2026-12-22 10:01:00");
			transaction.put("counterAccountName", "NGUYEN VAN KHACH");
			transaction.put("counterAccountNumber", "0001112223");
			link.transactions.add(transaction);
			link.amountPaid += amount;
			if (link.status.equals("PENDING") || link.status.equals("UNDERPAID")) {
				link.status = link.amountPaid >= link.amount ? "PAID" : "UNDERPAID";
			}
			return webhook(orderCode, amount, ref, link.description, true);
		}

		public String webhook(long orderCode, long amount, String ref, String description, boolean validSignature) {
			Map<String, Object> data = new LinkedHashMap<>();
			data.put("orderCode", orderCode);
			data.put("amount", amount);
			data.put("description", description);
			data.put("accountNumber", "113366668888");
			data.put("reference", ref);
			data.put("transactionDateTime", "2026-12-22 10:01:00");
			data.put("currency", "VND");
			data.put("paymentLinkId", "plink" + orderCode);
			data.put("code", "00");
			data.put("desc", "Thành công");
			data.put("counterAccountBankId", "");
			data.put("counterAccountBankName", "MB Bank");
			data.put("counterAccountName", "NGUYEN VAN KHACH");
			data.put("counterAccountNumber", "0001112223");
			data.put("virtualAccountName", null);
			data.put("virtualAccountNumber", null);
			Map<String, Object> root = new LinkedHashMap<>();
			root.put("code", "00");
			root.put("desc", "success");
			root.put("success", true);
			root.put("data", data);
			root.put("signature", validSignature ? payosSign(data) : payosSign(Map.of("x", 1)));
			return JSON.writeValueAsString(root);
		}
	}

	// ======================================================================== MoMo

	public static final class FakeMomo extends Fake {

		public static final class Order {
			public final String orderId;
			public final long amount;
			public final String orderInfo;
			public volatile int resultCode = 1000;
			public volatile long transId;

			Order(String orderId, long amount, String orderInfo) {
				this.orderId = orderId;
				this.amount = amount;
				this.orderInfo = orderInfo;
			}
		}

		public enum RefundMode {
			SUCCESS, FAIL,
			/** Hoàn xong ở MoMo nhưng trả lời quá chậm (server hết thời gian chờ). */
			TIMEOUT
		}

		public final Map<String, Order> orders = new ConcurrentHashMap<>();
		/** orderId của lệnh hoàn → số tiền đã hoàn. */
		public final Map<String, Long> refunds = new ConcurrentHashMap<>();
		public volatile RefundMode refundMode = RefundMode.SUCCESS;
		public volatile int timeoutMillis = 3000;
		private final AtomicLong trans = new AtomicLong(4_000_000_000L);

		@Override
		public void reset() {
			super.reset();
			orders.clear();
			refunds.clear();
			refundMode = RefundMode.SUCCESS;
		}

		@Override
		Object handle(String method, String path, JsonNode body, HttpExchange exchange) {
			if (!MOMO_PARTNER.equals(body.get("partnerCode").asString())) {
				return Map.of("resultCode", 13, "message", "Sai partnerCode");
			}
			String requestId = body.get("requestId").asString();
			String orderId = body.get("orderId").asString();
			switch (path) {
			case "/v2/gateway/api/create" -> {
				String raw = "accessKey=" + MOMO_ACCESS_KEY + "&amount=" + body.get("amount").asLong() + "&extraData="
						+ body.get("extraData").asString() + "&ipnUrl=" + body.get("ipnUrl").asString() + "&orderId="
						+ orderId + "&orderInfo=" + body.get("orderInfo").asString() + "&partnerCode=" + MOMO_PARTNER
						+ "&redirectUrl=" + body.get("redirectUrl").asString() + "&requestId=" + requestId
						+ "&requestType=" + body.get("requestType").asString();
				if (!hmac(MOMO_SECRET_KEY, raw).equals(body.get("signature").asString())) {
					return Map.of("resultCode", 11, "message", "Sai chữ kí");
				}
				if (orders.containsKey(orderId)) {
					return Map.of("resultCode", 41, "message", "Trùng orderId");
				}
				orders.put(orderId, new Order(orderId, body.get("amount").asLong(), body.get("orderInfo").asString()));
				Map<String, Object> response = new LinkedHashMap<>();
				response.put("partnerCode", MOMO_PARTNER);
				response.put("orderId", orderId);
				response.put("requestId", requestId);
				response.put("amount", body.get("amount").asLong());
				response.put("responseTime", System.currentTimeMillis());
				response.put("message", "Thành công.");
				response.put("resultCode", 0);
				response.put("payUrl", "https://test-payment.example.test/pay/" + orderId);
				response.put("deeplink", "momo://app?action=pay&orderId=" + orderId);
				response.put("qrCodeUrl", "momo://app?action=payWithApp&isScanQR=true&orderId=" + orderId);
				return response;
			}
			case "/v2/gateway/api/query" -> {
				String raw = "accessKey=" + MOMO_ACCESS_KEY + "&orderId=" + orderId + "&partnerCode=" + MOMO_PARTNER
						+ "&requestId=" + requestId;
				if (!hmac(MOMO_SECRET_KEY, raw).equals(body.get("signature").asString())) {
					return Map.of("resultCode", 11, "message", "Sai chữ kí");
				}
				Order order = orders.get(orderId);
				if (order == null) {
					return Map.of("resultCode", 42, "message", "Không tìm thấy đơn");
				}
				Map<String, Object> response = new LinkedHashMap<>();
				response.put("partnerCode", MOMO_PARTNER);
				response.put("orderId", orderId);
				response.put("requestId", requestId);
				response.put("amount", order.amount);
				response.put("transId", order.transId);
				response.put("resultCode", order.resultCode);
				response.put("message", order.resultCode == 0 ? "Thành công." : "Đang chờ");
				response.put("refundTrans", List.of());
				return response;
			}
			case "/v2/gateway/api/refund" -> {
				long amount = body.get("amount").asLong();
				String raw = "accessKey=" + MOMO_ACCESS_KEY + "&amount=" + amount + "&description="
						+ body.get("description").asString() + "&orderId=" + orderId + "&partnerCode=" + MOMO_PARTNER
						+ "&requestId=" + requestId + "&transId=" + body.get("transId").asLong();
				if (!hmac(MOMO_SECRET_KEY, raw).equals(body.get("signature").asString())) {
					return Map.of("resultCode", 11, "message", "Sai chữ kí");
				}
				if (refundMode == RefundMode.FAIL) {
					return Map.of("orderId", orderId, "requestId", requestId, "resultCode", 1080,
							"message", "Giao dịch hoàn tiền bị từ chối");
				}
				refunds.put(orderId, amount);
				if (refundMode == RefundMode.TIMEOUT) {
					try {
						Thread.sleep(timeoutMillis);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
				return Map.of("orderId", orderId, "requestId", requestId, "amount", amount, "transId",
						trans.incrementAndGet(), "resultCode", 0, "message", "Thành công.");
			}
			case "/v2/gateway/api/refund/query" -> {
				Long amount = refunds.get(orderId);
				if (amount == null) {
					return Map.of("orderId", orderId, "resultCode", 1001, "message", "Không có giao dịch hoàn");
				}
				return Map.of("orderId", orderId, "requestId", requestId, "resultCode", 0, "message", "Thành công.",
						"refundTrans", List.of(Map.of("orderId", orderId, "amount", amount, "resultCode", 0,
								"transId", trans.incrementAndGet(), "message", "Thành công.")));
			}
			default -> {
				return Map.of("resultCode", 99, "message", "Không có API " + path);
			}
			}
		}

		/** Khách trả trong ứng dụng MoMo; trả về thân IPN đã kí. */
		public String pay(String orderId) {
			Order order = orders.get(orderId);
			order.resultCode = 0;
			order.transId = trans.incrementAndGet();
			return ipn(order, 0, order.amount, MOMO_SECRET_KEY, MOMO_PARTNER);
		}

		public String ipn(Order order, int resultCode, long amount, String secret, String partner) {
			Map<String, Object> body = new LinkedHashMap<>();
			body.put("partnerCode", partner);
			body.put("orderId", order.orderId);
			body.put("requestId", "req-" + order.orderId);
			body.put("amount", amount);
			body.put("orderInfo", order.orderInfo);
			body.put("orderType", "momo_wallet");
			body.put("transId", order.transId);
			body.put("resultCode", resultCode);
			body.put("message", resultCode == 0 ? "Thành công." : "Giao dịch thất bại.");
			body.put("payType", "qr");
			body.put("responseTime", 1_766_000_000_000L);
			body.put("extraData", "");
			String raw = "accessKey=" + MOMO_ACCESS_KEY + "&amount=" + amount + "&extraData=&message="
					+ body.get("message") + "&orderId=" + order.orderId + "&orderInfo=" + order.orderInfo
					+ "&orderType=momo_wallet&partnerCode=" + partner + "&payType=qr&requestId=req-" + order.orderId
					+ "&responseTime=1766000000000&resultCode=" + resultCode + "&transId=" + order.transId;
			body.put("signature", hmac(secret, raw));
			return JSON.writeValueAsString(body);
		}
	}
}
