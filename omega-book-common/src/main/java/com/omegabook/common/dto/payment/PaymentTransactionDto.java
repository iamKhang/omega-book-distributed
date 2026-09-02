package com.omegabook.common.dto.payment;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;

/**
 * Một giao dịch cổng trên màn hình Đối soát thanh toán.
 *
 * @param paidAmount           số tiền cổng báo đã nhận ({@code null}: chưa nhận)
 * @param providerOrderId      mã đơn gửi cổng (orderCode của PayOS, orderId của MoMo)
 * @param providerTransactionId mã giao dịch của cổng (reference của PayOS, transId của MoMo)
 * @param issue                vấn đề cần đối soát, {@code null} nếu không có
 * @param resolvedAt           đã xử lí lúc nào ({@code null}: chưa xử lí)
 * @param manualConfirmedByName người xác nhận tay đã nhận tiền (nếu có)
 * @param payer                tên, tài khoản người chuyển (PayOS) hoặc số điện thoại che (MoMo) nếu cổng báo
 * @param refundedAmount       tổng đã hoàn qua cổng
 */
public record PaymentTransactionDto(String attemptId, PaymentProvider provider, PaymentAttemptStatus status,
		double amount, Double paidAmount, String providerOrderId, String providerTransactionId, String storeId,
		String storeName, String registerId, String employeeId, String employeeName, LocalDateTime createdAt,
		LocalDateTime expiresAt, LocalDateTime paidAt, String orderId, String draftId, PaymentIssue issue,
		String issueDetail, LocalDateTime resolvedAt, String resolvedByName, String resolutionNote,
		String manualConfirmedByName, String manualNote, String payer, double refundedAmount, boolean sandbox) {

	/** Có vấn đề chưa xử lí. */
	public boolean needsAttention() {
		return issue != null && resolvedAt == null;
	}
}
