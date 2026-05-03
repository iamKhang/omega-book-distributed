package com.omegabook.common.dto.inventory;

import com.omegabook.common.enums.TransferStatus;
import java.time.LocalDateTime;
import java.util.List;

/** Phiếu chuyển kho. */
public record TransferDto(String transferId, TransferStatus status, String fromStoreId, String fromStoreName,
		String toStoreId, String toStoreName, LocalDateTime createdAt, String createdByName, LocalDateTime closedAt,
		String closedByName, String note, String receiveNote, int totalQuantity, int shortage,
		List<TransferLineDto> lines) {
}
