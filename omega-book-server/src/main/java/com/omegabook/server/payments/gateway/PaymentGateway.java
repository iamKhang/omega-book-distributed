package com.omegabook.server.payments.gateway;

import java.time.Instant;
import java.util.Map;

import com.omegabook.common.enums.PaymentProvider;

/**
 * Một cổng thanh toán. Luồng bán hàng chỉ biết giao diện này: thêm cổng mới (VNPay, ZaloPay, VietQR tĩnh...) là thêm
 * một {@code @Component} cài đặt nó cùng hằng ở {@link PaymentProvider}.
 * <p>
 * Mọi lời gọi ra cổng ghi nhật ký qua {@link GatewayAudit} (đã bỏ chữ kí, khoá). Không phương thức nào được chạy trong
 * transaction CSDL (gọi mạng có thể mất nhiều giây).
 */
public interface PaymentGateway {

	PaymentProvider provider();

	/** Đủ thông tin kết nối (biến môi trường). */
	boolean enabled();

	/** Môi trường thử của cổng (tiền không thật). */
	boolean sandbox();

	/** Cổng có API hoàn tiền. */
	boolean supportsRefund();

	/** Tạo mã thanh toán. Lỗi: {@link GatewayException}. */
	CreatedPayment create(CreatePayment request, GatewayAudit audit);

	/** Hỏi trạng thái ở cổng. Lỗi: {@link GatewayException}. */
	PaymentStatus query(PaymentRef ref, GatewayAudit audit);

	/** Huỷ mã ở cổng nếu cổng hỗ trợ (không hỗ trợ thì không làm gì). Lỗi: {@link GatewayException}. */
	void cancel(PaymentRef ref, String reason, GatewayAudit audit);

	/**
	 * Đọc và kiểm tra chữ kí lời gọi về của cổng. Chữ kí sai, thiếu trường: {@link InvalidNotificationException}.
	 * Không ghi gì, không đổi trạng thái gì.
	 */
	Notification verifyNotification(byte[] body);

	/** Hoàn tiền. Lỗi kết nối / hết thời gian chờ: {@link GatewayException} (kết quả chưa rõ, phải hỏi lại). */
	RefundResult refund(RefundRequest request, GatewayAudit audit);

	/** Hỏi kết quả một lệnh hoàn đã gửi mà chưa rõ kết quả. */
	RefundResult queryRefund(RefundRequest request, GatewayAudit audit);

	/**
	 * @param attemptId       mã lần thanh toán (ghi nhật ký)
	 * @param orderCode       số nguyên duy nhất (payOS dùng làm mã đơn)
	 * @param providerOrderId mã đơn gửi cổng (MoMo orderId)
	 * @param amount          số tiền (đồng, số nguyên)
	 * @param description     nội dung chuyển khoản (ngắn, không dấu)
	 * @param expiresAt       hạn của mã
	 * @param notifyUrl       địa chỉ cổng gọi về ({@code null}: không có, server tự hỏi)
	 * @param returnUrl       trang đưa khách về sau khi trả trên trang của cổng
	 */
	record CreatePayment(String attemptId, long orderCode, String providerOrderId, long amount, String description,
			Instant expiresAt, String notifyUrl, String returnUrl) {
	}

	/**
	 * @param providerRef mã của cổng cho lần tạo (payOS paymentLinkId, MoMo requestId)
	 * @param qrCode      nội dung mã QR (máy quầy vẽ ảnh)
	 */
	record CreatedPayment(String providerRef, String qrCode, String checkoutUrl, String deeplink) {
	}

	record PaymentRef(String attemptId, long orderCode, String providerOrderId, String providerRef) {
	}

	enum State {
		PENDING, PAID, CANCELLED, EXPIRED, FAILED,
		/** Cổng không biết mã này (chưa tạo được, hoặc đã xoá). */
		NOT_FOUND
	}

	/**
	 * @param paidAmount    tổng tiền cổng báo đã nhận ({@code null} khi chưa nhận)
	 * @param transactionId mã giao dịch của cổng
	 * @param payer         người trả (tên, tài khoản) nếu cổng báo
	 */
	record PaymentStatus(State state, Double paidAmount, String transactionId, String payer, String resultCode,
			String message) {
	}

	/**
	 * Lời gọi về đã kiểm tra chữ kí.
	 *
	 * @param success   cổng báo đã nhận tiền
	 * @param amount    số tiền của giao dịch được báo
	 * @param sanitized nội dung để ghi nhật ký (đã bỏ chữ kí)
	 */
	record Notification(String providerOrderId, Long orderCode, boolean success, double amount,
			String transactionId, String payer, String resultCode, String message, Map<String, Object> sanitized) {
	}

	/**
	 * @param providerRefundId mã đơn hoàn gửi cổng (duy nhất)
	 * @param transactionId    mã giao dịch gốc của cổng (MoMo transId)
	 */
	record RefundRequest(String attemptId, Long refundId, String providerRefundId, String providerOrderId,
			String transactionId, long amount, String description) {
	}

	enum RefundState {
		SUCCEEDED, FAILED, PENDING
	}

	record RefundResult(RefundState state, String refundTransactionId, String resultCode, String message) {
	}
}
