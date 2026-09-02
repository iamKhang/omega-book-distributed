package com.omegabook.server.payments.gateway;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.springframework.stereotype.Component;

import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.server.config.OmegaProperties;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Ví MoMo, cổng thanh toán API v2 ({@code /v2/gateway/api/*}). Môi trường thử {@code test-payment.momo.vn}, thật
 * {@code payment.momo.vn}: chỉ đổi {@code OMEGA_MOMO_ENDPOINT} và bộ khoá.
 * <p>
 * Chữ kí: HMAC-SHA256 hex bằng secretKey trên chuỗi {@code khoá=giá trị} nối {@code &}, các khoá theo thứ tự MoMo quy
 * định cho từng API (luôn có {@code accessKey}).
 */
@Component
public class MomoGateway implements PaymentGateway {

	/** Mã kết quả còn đang xử lí (chưa xong, không phải lỗi). */
	private static final Set<Integer> PROCESSING = Set.of(1000, 7000, 7002, 9000);

	private final OmegaProperties.Momo config;
	private final GatewayHttp http;
	private final JsonMapper json;

	public MomoGateway(OmegaProperties properties, JsonMapper json) {
		this.config = properties.payments().momo();
		this.http = new GatewayHttp(properties.payments().connectTimeout(), properties.payments().requestTimeout());
		this.json = json;
	}

	@Override
	public PaymentProvider provider() {
		return PaymentProvider.MOMO;
	}

	@Override
	public boolean enabled() {
		return config.configured();
	}

	@Override
	public boolean sandbox() {
		return config.sandbox();
	}

	@Override
	public boolean supportsRefund() {
		return true;
	}

	@Override
	public CreatedPayment create(CreatePayment request, GatewayAudit audit) {
		String requestId = UUID.randomUUID().toString();
		String amount = Long.toString(request.amount());
		String extraData = "";
		String ipnUrl = request.notifyUrl() == null ? request.returnUrl() : request.notifyUrl();
		String raw = "accessKey=" + config.accessKey() + "&amount=" + amount + "&extraData=" + extraData + "&ipnUrl="
				+ ipnUrl + "&orderId=" + request.providerOrderId() + "&orderInfo=" + request.description()
				+ "&partnerCode=" + config.partnerCode() + "&redirectUrl=" + request.returnUrl() + "&requestId="
				+ requestId + "&requestType=" + config.requestType();
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("partnerCode", config.partnerCode());
		body.put("partnerName", config.partnerName());
		body.put("storeId", config.partnerCode());
		body.put("requestId", requestId);
		body.put("amount", request.amount());
		body.put("orderId", request.providerOrderId());
		body.put("orderInfo", request.description());
		body.put("redirectUrl", request.returnUrl());
		body.put("ipnUrl", ipnUrl);
		body.put("lang", "vi");
		body.put("requestType", config.requestType());
		body.put("autoCapture", true);
		body.put("extraData", extraData);
		body.put("signature", Hmac.sha256Hex(config.secretKey(), raw));
		JsonNode response = call("CREATE", "/v2/gateway/api/create", body, audit);
		int resultCode = response.path("resultCode").asInt(-1);
		if (resultCode != 0) {
			throw new GatewayException("MoMo từ chối: " + message(response), false, Integer.toString(resultCode));
		}
		String payUrl = PayOsGateway.text(response, "payUrl");
		String qr = PayOsGateway.text(response, "qrCodeUrl");
		if (qr == null || qr.isBlank()) {
			qr = payUrl;
		}
		if (qr == null || qr.isBlank()) {
			throw new GatewayException("MoMo không trả về mã QR", false, "NO_QR");
		}
		return new CreatedPayment(requestId, qr, payUrl, PayOsGateway.text(response, "deeplink"));
	}

	@Override
	public PaymentStatus query(PaymentRef ref, GatewayAudit audit) {
		String requestId = UUID.randomUUID().toString();
		String raw = "accessKey=" + config.accessKey() + "&orderId=" + ref.providerOrderId() + "&partnerCode="
				+ config.partnerCode() + "&requestId=" + requestId;
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("partnerCode", config.partnerCode());
		body.put("requestId", requestId);
		body.put("orderId", ref.providerOrderId());
		body.put("lang", "vi");
		body.put("signature", Hmac.sha256Hex(config.secretKey(), raw));
		JsonNode response = call("QUERY", "/v2/gateway/api/query", body, audit);
		int resultCode = response.path("resultCode").asInt(-1);
		String transId = transId(response);
		State state;
		if (resultCode == 0) {
			state = State.PAID;
		} else if (PROCESSING.contains(resultCode)) {
			state = State.PENDING;
		} else if (resultCode == 1005) {
			state = State.EXPIRED;
		} else if (resultCode == 1003 || resultCode == 1006 || resultCode == 1017) {
			state = State.CANCELLED;
		} else if (resultCode == 42) {
			// Mã đơn không tồn tại ở MoMo.
			state = State.NOT_FOUND;
		} else {
			state = State.FAILED;
		}
		return new PaymentStatus(state, state == State.PAID ? response.path("amount").asDouble(0) : null, transId,
				null, Integer.toString(resultCode), message(response));
	}

	@Override
	public void cancel(PaymentRef ref, String reason, GatewayAudit audit) {
		// MoMo không có API huỷ đơn chưa thanh toán (đơn tự hết hạn); khách trả sau khi huỷ thì vào đối soát.
		audit.record("CANCEL", "SKIPPED", null, null, "MoMo không có API huỷ đơn chưa thanh toán", null);
	}

	@Override
	public Notification verifyNotification(byte[] body) {
		JsonNode root;
		try {
			root = json.readTree(new String(body, StandardCharsets.UTF_8));
		} catch (JacksonException e) {
			throw new InvalidNotificationException("MALFORMED", "Nội dung không phải JSON");
		}
		if (!root.isObject()) {
			throw new InvalidNotificationException("MALFORMED", "Nội dung không phải đối tượng JSON");
		}
		String signature = PayOsGateway.text(root, "signature");
		String orderId = PayOsGateway.text(root, "orderId");
		if (signature == null || orderId == null) {
			throw new InvalidNotificationException("MALFORMED", "Thiếu orderId hoặc signature");
		}
		String raw = "accessKey=" + config.accessKey() + "&amount=" + raw(root, "amount") + "&extraData="
				+ raw(root, "extraData") + "&message=" + raw(root, "message") + "&orderId=" + orderId + "&orderInfo="
				+ raw(root, "orderInfo") + "&orderType=" + raw(root, "orderType") + "&partnerCode="
				+ raw(root, "partnerCode") + "&payType=" + raw(root, "payType") + "&requestId="
				+ raw(root, "requestId") + "&responseTime=" + raw(root, "responseTime") + "&resultCode="
				+ raw(root, "resultCode") + "&transId=" + raw(root, "transId");
		if (!Hmac.matches(Hmac.sha256Hex(config.secretKey(), raw), signature)) {
			throw new InvalidNotificationException("INVALID_SIGNATURE", "Chữ kí MoMo không đúng");
		}
		if (!config.partnerCode().equals(PayOsGateway.text(root, "partnerCode"))) {
			throw new InvalidNotificationException("INVALID_SIGNATURE", "Sai mã đối tác MoMo");
		}
		int resultCode = root.path("resultCode").asInt(-1);
		return new Notification(orderId, null, resultCode == 0, root.path("amount").asDouble(0), transId(root), null,
				Integer.toString(resultCode), PayOsGateway.text(root, "message"), sanitized(root));
	}

	@Override
	public RefundResult refund(RefundRequest request, GatewayAudit audit) {
		String requestId = UUID.randomUUID().toString();
		String description = request.description() == null ? "" : request.description();
		String raw = "accessKey=" + config.accessKey() + "&amount=" + request.amount() + "&description="
				+ description + "&orderId=" + request.providerRefundId() + "&partnerCode=" + config.partnerCode()
				+ "&requestId=" + requestId + "&transId=" + request.transactionId();
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("partnerCode", config.partnerCode());
		body.put("orderId", request.providerRefundId());
		body.put("requestId", requestId);
		body.put("amount", request.amount());
		body.put("transId", Long.parseLong(request.transactionId()));
		body.put("lang", "vi");
		body.put("description", description);
		body.put("signature", Hmac.sha256Hex(config.secretKey(), raw));
		return refundResult(call("REFUND", "/v2/gateway/api/refund", body, audit));
	}

	@Override
	public RefundResult queryRefund(RefundRequest request, GatewayAudit audit) {
		String requestId = UUID.randomUUID().toString();
		String raw = "accessKey=" + config.accessKey() + "&orderId=" + request.providerRefundId() + "&partnerCode="
				+ config.partnerCode() + "&requestId=" + requestId;
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("partnerCode", config.partnerCode());
		body.put("orderId", request.providerRefundId());
		body.put("requestId", requestId);
		body.put("lang", "vi");
		body.put("signature", Hmac.sha256Hex(config.secretKey(), raw));
		JsonNode response = call("REFUND_QUERY", "/v2/gateway/api/refund/query", body, audit);
		int resultCode = response.path("resultCode").asInt(-1);
		if (resultCode == 0) {
			// Lệnh hoàn tìm thấy: kết quả của lệnh nằm trong refundTrans (lấy dòng của đúng mã đơn hoàn nếu có).
			JsonNode trans = response.path("refundTrans");
			if (trans.isArray()) {
				for (JsonNode item : trans) {
					if (request.providerRefundId().equals(PayOsGateway.text(item, "orderId"))) {
						return refundResult(item);
					}
				}
			}
			return refundResult(response);
		}
		if (PROCESSING.contains(resultCode) || resultCode == 99) {
			return new RefundResult(RefundState.PENDING, null, Integer.toString(resultCode), message(response));
		}
		return new RefundResult(RefundState.FAILED, null, Integer.toString(resultCode), message(response));
	}

	private RefundResult refundResult(JsonNode response) {
		int resultCode = response.path("resultCode").asInt(-1);
		String code = Integer.toString(resultCode);
		if (resultCode == 0) {
			return new RefundResult(RefundState.SUCCEEDED, transId(response), code, message(response));
		}
		if (PROCESSING.contains(resultCode) || resultCode == 99) {
			return new RefundResult(RefundState.PENDING, null, code, message(response));
		}
		return new RefundResult(RefundState.FAILED, null, code, message(response));
	}

	// ---------------------------------------------------------------- HTTP

	private JsonNode call(String kind, String path, Map<String, Object> body, GatewayAudit audit) {
		String logBody = Sanitizer.json(json, body);
		GatewayHttp.Response response;
		try {
			response = http.send("POST", config.endpoint() + path, Map.of(), json.writeValueAsString(body));
		} catch (GatewayException e) {
			audit.record(kind, "ERROR", null, e.resultCode(), e.getMessage(), logBody);
			throw e;
		}
		JsonNode root;
		try {
			root = json.readTree(response.body() == null || response.body().isBlank() ? "{}" : response.body());
		} catch (JacksonException e) {
			audit.record(kind, "ERROR", response.status(), "MALFORMED", "MoMo trả về nội dung không đọc được", logBody);
			throw new GatewayException("MoMo trả về nội dung không đọc được", response.status() >= 500, "MALFORMED");
		}
		String resultCode = PayOsGateway.text(root, "resultCode");
		if (response.status() >= 500 || resultCode == null) {
			audit.record(kind, "ERROR", response.status(), resultCode, message(root), Sanitizer.json(json, sanitized(root)));
			throw new GatewayException("MoMo đang lỗi: " + message(root), true,
					resultCode == null ? "HTTP_" + response.status() : resultCode);
		}
		audit.record(kind, "0".equals(resultCode) ? "OK" : "RESULT", response.status(), resultCode, message(root),
				Sanitizer.json(json, sanitized(root)));
		return root;
	}

	@SuppressWarnings("unchecked")
	private Map<String, Object> sanitized(JsonNode node) {
		return Sanitizer.clean(json.convertValue(node, Map.class));
	}

	private static String transId(JsonNode node) {
		JsonNode value = node.path("transId");
		if (value.isNull() || value.isMissingNode()) {
			return null;
		}
		String text = value.isString() ? value.asString() : value.toString();
		return text.isBlank() || "0".equals(text) ? null : text;
	}

	/** Giá trị đúng như MoMo gửi (số in nguyên văn, thiếu trường là chuỗi rỗng). */
	private static String raw(JsonNode node, String field) {
		JsonNode value = node.path(field);
		if (value.isNull() || value.isMissingNode()) {
			return "";
		}
		return value.isString() ? value.asString() : value.toString();
	}

	private static String message(JsonNode node) {
		String message = PayOsGateway.text(node, "message");
		return message == null ? "" : message;
	}
}
