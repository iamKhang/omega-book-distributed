package com.omegabook.common.dto.pettycash;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;

/**
 * Phiếu thu / phiếu chi quỹ tiền mặt.
 *
 * @param sessionOpen  ca của phiếu còn mở (chỉ khi đó mới huỷ được phiếu)
 * @param businessDate ngày làm việc của ca
 * @param approvedById người duyệt chi vượt hạn mức, {@code null} nếu không cần duyệt
 * @param events       lịch sử (rỗng trong danh sách)
 */
public record PettyCashDto(String pettyCashId, PettyCashKind kind, PettyCashCategory category, String categoryLabel,
		long amount, String reason, String counterparty, String reference, PettyCashStatus status, String storeId,
		String storeName, String registerId, String registerName, String sessionId, boolean sessionOpen,
		LocalDate businessDate, LocalDateTime createdAt, String createdById, String createdByName,
		String approvedById, String approvedByName, LocalDateTime approvedAt, LocalDateTime voidedAt,
		String voidedById, String voidedByName, String voidReason, List<PettyCashEventDto> events) {

	public PettyCashDto {
		events = events == null ? List.of() : List.copyOf(events);
	}
}
