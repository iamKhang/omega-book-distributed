package com.omegabook.server.payments;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.server.access.PublicEndpoint;
import com.omegabook.server.payments.gateway.InvalidNotificationException;
import com.omegabook.server.payments.gateway.PaymentGateway;
import com.omegabook.server.payments.gateway.PaymentGateway.Notification;
import com.omegabook.server.payments.gateway.Sanitizer;
import com.omegabook.server.repository.PaymentAttemptRepository;

import jakarta.servlet.http.HttpServletRequest;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cổng thanh toán gọi về (webhook payOS, IPN MoMo). Không cần đăng nhập: chỉ lời gọi có chữ kí HMAC đúng (khoá bí mật
 * chỉ server và cổng biết) mới được xét; số tiền, mã đơn lấy từ nội dung đã kí. Lời gọi lặp lại hay tới sai thứ tự
 * không tạo thêm hoá đơn ({@link PaymentFinalizer}). Mọi lời gọi, kể cả chữ kí sai, đều được ghi nhật ký.
 */
@RestController
public class PaymentWebhookController {

	/** Lời gọi về của cổng chỉ vài trăm byte. */
	private static final int MAX_BODY = 64 * 1024;

	private final PaymentGateways gateways;
	private final PaymentAttemptRepository attempts;
	private final PaymentFinalizer finalizer;
	private final PaymentAudit audit;
	private final JsonMapper json;

	public PaymentWebhookController(PaymentGateways gateways, PaymentAttemptRepository attempts,
			PaymentFinalizer finalizer, PaymentAudit audit, JsonMapper json) {
		this.gateways = gateways;
		this.attempts = attempts;
		this.finalizer = finalizer;
		this.audit = audit;
		this.json = json;
	}

	/** payOS: trả 200 kèm JSON để payOS không gửi lại. */
	@PublicEndpoint
	@PostMapping(ApiPaths.PAYMENT_WEBHOOK_PAYOS)
	public ResponseEntity<Map<String, Object>> payos(@RequestBody(required = false) byte[] body,
			HttpServletRequest request) {
		HttpStatus status = handle(PaymentProvider.PAYOS, body, request);
		return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("success", status.is2xxSuccessful()));
	}

	/** MoMo: trả 204 (không nội dung) khi đã nhận. */
	@PublicEndpoint
	@PostMapping(ApiPaths.PAYMENT_WEBHOOK_MOMO)
	public ResponseEntity<Void> momo(@RequestBody(required = false) byte[] body, HttpServletRequest request) {
		HttpStatus status = handle(PaymentProvider.MOMO, body, request);
		return ResponseEntity.status(status == HttpStatus.OK ? HttpStatus.NO_CONTENT : status).build();
	}

	/** Trang khách được đưa về sau khi trả trên trang của cổng. Không đổi trạng thái gì (kết quả lấy từ cổng). */
	@PublicEndpoint
	@GetMapping(ApiPaths.PAYMENT_RETURN)
	public ResponseEntity<String> returnPage() {
		String html = """
				<!DOCTYPE html><html lang="vi"><head><meta charset="utf-8">
				<meta name="viewport" content="width=device-width, initial-scale=1"><title>Omega Book</title></head>
				<body style="font-family:sans-serif;text-align:center;padding:3em 1em">
				<h2>Omega Book</h2><p>Cảm ơn quý khách. Kết quả thanh toán hiển thị trên màn hình tại quầy.</p>
				</body></html>
				""";
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
				.contentType(new MediaType(MediaType.TEXT_HTML, StandardCharsets.UTF_8)).body(html);
	}

	private HttpStatus handle(PaymentProvider provider, byte[] body, HttpServletRequest request) {
		String remote = request.getRemoteAddr();
		PaymentGateway gateway = gateways.get(provider);
		if (gateway == null || !gateway.enabled()) {
			audit.record(null, null, provider, "WEBHOOK", "DISABLED", null, null, "Cổng chưa cấu hình", null, remote,
					null);
			return HttpStatus.NOT_FOUND;
		}
		if (body == null || body.length == 0 || body.length > MAX_BODY) {
			audit.record(null, null, provider, "WEBHOOK", "MALFORMED", null, null,
					"Nội dung trống hoặc quá lớn (" + (body == null ? 0 : body.length) + " byte)", null, remote, null);
			return HttpStatus.BAD_REQUEST;
		}
		Notification notification;
		try {
			notification = gateway.verifyNotification(body);
		} catch (InvalidNotificationException e) {
			audit.record(null, null, provider, "WEBHOOK", e.outcome(), null, null, e.getMessage(), null, remote,
					unverifiedPayload(body));
			return HttpStatus.BAD_REQUEST;
		}
		String payload = Sanitizer.json(json, notification.sanitized());
		Optional<String> attemptId = attempts.findIdByProviderOrder(provider, notification.providerOrderId());
		if (attemptId.isEmpty()) {
			// payOS gửi một lời gọi thử khi đăng kí địa chỉ webhook (mã đơn không có trong hệ thống).
			audit.record(null, null, provider, "WEBHOOK", "UNKNOWN_ORDER", null, notification.resultCode(),
					"Không có giao dịch mã " + notification.providerOrderId(), null, remote, payload);
			return HttpStatus.OK;
		}
		String id = attemptId.get();
		audit.record(id, null, provider, "WEBHOOK", notification.success() ? "SUCCESS" : "NOT_SUCCESS", null,
				notification.resultCode(), notification.message(), null, remote, payload);
		if (notification.success()) {
			finalizer.paymentReceived(id, notification.amount(), false, notification.transactionId(),
					notification.payer(), "WEBHOOK");
		}
		// Báo không thành công (khách huỷ, lỗi): trạng thái cuối do server hỏi cổng (lần hỏi kế tiếp).
		return HttpStatus.OK;
	}

	/** Nội dung chưa kiểm chứng: chỉ ghi khi đọc được JSON, đã bỏ chữ kí, cắt ngắn. */
	@SuppressWarnings("unchecked")
	private String unverifiedPayload(byte[] body) {
		try {
			Map<String, Object> map = json.readValue(body, Map.class);
			String text = Sanitizer.json(json, map);
			return text.length() > 4000 ? text.substring(0, 4000) : text;
		} catch (RuntimeException e) {
			return null;
		}
	}
}
