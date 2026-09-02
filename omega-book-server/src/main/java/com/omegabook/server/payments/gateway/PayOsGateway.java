package com.omegabook.server.payments.gateway;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.server.config.OmegaProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * payOS: chuyển khoản VietQR, payOS báo về khi tiền vào tài khoản (webhook) và cho hỏi trạng thái.
 * <p>
 * Theo thư viện chính thức payos-lib-golang: {@code POST /v2/payment-requests} (tạo), {@code GET
 * /v2/payment-requests/{orderCode}} (trạng thái), {@code POST /v2/payment-requests/{orderCode}/cancel} (huỷ); header
 * {@code x-client-id}, {@code x-api-key}; phản hồi {@code {code:"00", desc, data, signature}} với chữ kí trên
 * {@code data}. payOS không có API hoàn tiền cho link thanh toán: hoàn bằng chuyển khoản tay.
 */
@Component
public class PayOsGateway implements PaymentGateway {

	private final OmegaProperties.PayOs config;
	private final GatewayHttp http;
	private final JsonMapper json;

	public PayOsGateway(OmegaProperties properties, JsonMapper json) {
		this.config = properties.payments().payos();
		this.http = new GatewayHttp(properties.payments().connectTimeout(), properties.payments().requestTimeout());
		this.json = json;
	}

	@Override
	public PaymentProvider provider() {
		return PaymentProvider.PAYOS;
	}

	@Override
	public boolean enabled() {
		return config.configured();
	}

	@Override
	public boolean sandbox() {
		// payOS không có môi trường thử: luôn là tiền thật.
		return false;
	}

	@Override
	public boolean supportsRefund() {
		return false;
	}

	@Override
	public CreatedPayment create(CreatePayment request, GatewayAudit audit) {
		String returnUrl = request.returnUrl();
		String signature = PayOsSignature.paymentRequest(config.checksumKey(), request.amount(), returnUrl,
				request.description(), request.orderCode(), returnUrl);
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("orderCode", request.orderCode());
		body.put("amount", request.amount());
		body.put("description", request.description());
		body.put("cancelUrl", returnUrl);
		body.put("returnUrl", returnUrl);
		body.put("expiredAt", request.expiresAt().getEpochSecond());
		body.put("signature", signature);
		JsonNode data = call("CREATE", "POST", "/v2/payment-requests", json.writeValueAsString(body), body, audit);
		String qr = text(data, "qrCode");
		if (qr == null || qr.isBlank()) {
			throw new GatewayException("payOS không trả về mã QR", false, "NO_QR");
		}
		return new CreatedPayment(text(data, "paymentLinkId"), qr, text(data, "checkoutUrl"), null);
	}

	@Override
	public PaymentStatus query(PaymentRef ref, GatewayAudit audit) {
		JsonNode data;
		try {
			data = call("QUERY", "GET", "/v2/payment-requests/" + ref.orderCode(), null, null, audit);
		} catch (GatewayException e) {
			if (!e.uncertain() && "NOT_FOUND".equals(e.resultCode())) {
				return new PaymentStatus(State.NOT_FOUND, null, null, null, e.resultCode(), e.getMessage());
			}
			throw e;
		}
		String status = text(data, "status");
		double paid = data.path("amountPaid").asDouble(0);
		String reference = null;
		String payer = null;
		JsonNode transactions = data.path("transactions");
		if (transactions.isArray() && !transactions.isEmpty()) {
			JsonNode last = transactions.get(transactions.size() - 1);
			reference = text(last, "reference");
			payer = payer(last);
		}
		State state = switch (status == null ? "" : status) {
		case "PAID", "UNDERPAID" -> State.PAID;
		case "CANCELLED" -> State.CANCELLED;
		case "EXPIRED" -> State.EXPIRED;
		case "FAILED" -> State.FAILED;
		default -> State.PENDING; // PENDING, PROCESSING
		};
		if (state != State.PAID && paid > 0) {
			// Có tiền vào dù link đã huỷ / hết hạn: vẫn là tiền đã nhận.
			state = State.PAID;
		}
		return new PaymentStatus(state, state == State.PAID ? paid : null, reference, payer, status,
				text(data, "cancellationReason"));
	}

	@Override
	public void cancel(PaymentRef ref, String reason, GatewayAudit audit) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("cancellationReason", reason == null ? "Huy tai quay" : reason);
		call("CANCEL", "POST", "/v2/payment-requests/" + ref.orderCode() + "/cancel", json.writeValueAsString(body),
				body, audit);
	}

	@Override
	public Notification verifyNotification(byte[] body) {
		JsonNode root;
		try {
			root = json.readTree(new String(body, StandardCharsets.UTF_8));
		} catch (JacksonException e) {
			throw new InvalidNotificationException("MALFORMED", "Nội dung không phải JSON");
		}
		JsonNode data = root.path("data");
		String signature = text(root, "signature");
		if (!data.isObject() || signature == null || signature.isBlank()) {
			throw new InvalidNotificationException("MALFORMED", "Thiếu data hoặc signature");
		}
		if (!Hmac.matches(PayOsSignature.sign(config.checksumKey(), data), signature)) {
			throw new InvalidNotificationException("INVALID_SIGNATURE", "Chữ kí payOS không đúng");
		}
		JsonNode orderCodeNode = data.path("orderCode");
		if (!orderCodeNode.isNumber()) {
			throw new InvalidNotificationException("MALFORMED", "Thiếu orderCode");
		}
		long orderCode = orderCodeNode.asLong();
		// Giao dịch thành công: mã trong data là "00" (mã ngoài cùng chỉ báo webhook hợp lệ).
		boolean success = "00".equals(text(data, "code")) && "00".equals(text(root, "code"));
		return new Notification(Long.toString(orderCode), orderCode, success, data.path("amount").asDouble(0),
				text(data, "reference"), payer(data), text(data, "code"), text(data, "desc"), sanitized(root));
	}

	@Override
	public RefundResult refund(RefundRequest request, GatewayAudit audit) {
		throw new GatewayException("payOS không có API hoàn tiền, vui lòng chuyển khoản hoàn cho khách", false,
				"NOT_SUPPORTED");
	}

	@Override
	public RefundResult queryRefund(RefundRequest request, GatewayAudit audit) {
		throw new GatewayException("payOS không có API hoàn tiền", false, "NOT_SUPPORTED");
	}

	// ---------------------------------------------------------------- HTTP

	private JsonNode call(String kind, String method, String path, String body, Map<String, Object> logBody,
			GatewayAudit audit) {
		Map<String, String> headers = Map.of("x-client-id", config.clientId(), "x-api-key", config.apiKey());
		GatewayHttp.Response response;
		try {
			response = http.send(method, config.baseUrl() + path, headers, body);
		} catch (GatewayException e) {
			audit.record(kind, "ERROR", null, e.resultCode(), e.getMessage(), logBody == null ? null : log(logBody));
			throw e;
		}
		JsonNode root;
		try {
			root = json.readTree(response.body() == null || response.body().isBlank() ? "{}" : response.body());
		} catch (JacksonException e) {
			audit.record(kind, "ERROR", response.status(), "MALFORMED", "payOS trả về nội dung không đọc được", null);
			throw new GatewayException("payOS trả về nội dung không đọc được", response.status() >= 500, "MALFORMED");
		}
		String code = text(root, "code");
		String desc = text(root, "desc");
		JsonNode data = root.path("data");
		if (response.status() >= 500) {
			audit.record(kind, "ERROR", response.status(), code, desc, log(root));
			throw new GatewayException("payOS đang lỗi: " + (desc == null ? response.status() : desc), true, code);
		}
		if (!"00".equals(code) || !data.isObject()) {
			audit.record(kind, "REJECTED", response.status(), code, desc, log(root));
			// 101: không tìm thấy link (theo mã lỗi của payOS; 404 với GET).
			boolean notFound = response.status() == 404 || "101".equals(code);
			throw new GatewayException("payOS từ chối: " + (desc == null ? code : desc), false,
					notFound ? "NOT_FOUND" : code);
		}
		String signature = text(root, "signature");
		if (signature == null || !Hmac.matches(PayOsSignature.sign(config.checksumKey(), data), signature)) {
			audit.record(kind, "INVALID_SIGNATURE", response.status(), code, "Chữ kí phản hồi của payOS không đúng",
					log(root));
			throw new GatewayException("Chữ kí phản hồi của payOS không đúng", false, "INVALID_SIGNATURE");
		}
		audit.record(kind, "OK", response.status(), code, desc, log(root));
		return data;
	}

	private String log(Object value) {
		try {
			if (value instanceof JsonNode node) {
				return Sanitizer.json(json, sanitized(node));
			}
			@SuppressWarnings("unchecked")
			Map<String, Object> map = (Map<String, Object>) value;
			return Sanitizer.json(json, map);
		} catch (RuntimeException e) {
			return null;
		}
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> sanitized(JsonNode node) {
		return Sanitizer.clean(json.convertValue(node, Map.class));
	}

	private static String payer(JsonNode data) {
		String name = text(data, "counterAccountName");
		String account = text(data, "counterAccountNumber");
		String bank = text(data, "counterAccountBankName");
		StringBuilder out = new StringBuilder();
		for (String part : new String[] { name, account, bank }) {
			if (part != null && !part.isBlank()) {
				if (!out.isEmpty()) {
					out.append(" · ");
				}
				out.append(part);
			}
		}
		return out.isEmpty() ? null : out.toString();
	}

	static String text(JsonNode node, String field) {
		JsonNode value = node.path(field);
		if (value.isNull() || value.isMissingNode()) {
			return null;
		}
		return value.isString() ? value.asString() : value.toString();
	}
}
