package com.omegabook.common.dto.payment;

import java.time.LocalDateTime;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;

/**
 * Một lần tạo mã thanh toán qua cổng, như máy quầy thấy khi đang chờ khách quét mã.
 *
 * @param attemptId   mã lần thanh toán ({@code TT...})
 * @param qrCode      nội dung mã QR (chuỗi VietQR của PayOS, hoặc nội dung QR của MoMo); máy quầy tự vẽ ảnh QR
 * @param checkoutUrl trang thanh toán của cổng (mở trên điện thoại hoặc trình duyệt nếu không quét được)
 * @param deeplink    liên kết mở thẳng ứng dụng (MoMo), có thể {@code null}
 * @param expiresAt   giờ server: mã hết hạn lúc này
 * @param secondsLeft số giây còn lại tính trên đồng hồ server (máy quầy đếm ngược theo số này, không theo đồng hồ máy)
 * @param orderId     hoá đơn đã tạo khi đã nhận tiền
 * @param bill        hoá đơn đầy đủ để in (khi đã tạo)
 * @param issue       vấn đề cần đối soát, {@code null} nếu không có
 * @param sandbox     cổng đang ở môi trường thử
 */
public record PaymentAttemptDto(String attemptId, PaymentProvider provider, PaymentAttemptStatus status, double amount,
		String description, String qrCode, String checkoutUrl, String deeplink, LocalDateTime createdAt,
		LocalDateTime expiresAt, long secondsLeft, LocalDateTime paidAt, String orderId, BillDto bill,
		PaymentIssue issue, String issueDetail, boolean sandbox) {
}
