package com.omegabook.common.dto.voucher;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;

/**
 * Một mã voucher.
 *
 * @param code         mã để hiển thị ({@code TET26-K7QM-8XPA-R}), hoặc đã che ({@code TET26-****-**PA-R}) khi người
 *                     xem không có quyền xem toàn bộ mã
 * @param masked       {@code code} đã bị che
 * @param status       trạng thái, gồm {@link VoucherCodeStatus#EXPIRED} (đã phát hành, quá hạn, chưa dùng)
 * @param validFrom    ngày bắt đầu dùng được (gán khi phát hành)
 * @param validTo      ngày cuối dùng được, tính cả ngày đó (gán khi phát hành)
 * @param customerId   khách được gán khi phát hành, {@code null} nếu mã vô danh
 * @param usedAt       thời điểm dùng (lần dùng còn hiệu lực), {@code null} nếu chưa dùng
 * @param usedOrderId  hoá đơn đã dùng mã
 */
public record VoucherCodeDto(long codeId, String code, boolean masked, VoucherCodeSource source,
		VoucherCodeStatus status, LocalDate validFrom, LocalDate validTo, String customerId, String customerName,
		LocalDateTime createdAt, LocalDateTime issuedAt, String issuedByName, String issueNote, LocalDateTime usedAt,
		String usedOrderId, String usedStoreName, LocalDateTime cancelledAt, String cancelledByName,
		String cancelReason) {
}
