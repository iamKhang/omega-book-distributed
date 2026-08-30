package com.omegabook.common.dto.admin;

import java.time.LocalDateTime;

import com.omegabook.common.enums.StoreAuditAction;

/** Một dòng nhật ký cửa hàng: ai, lúc nào, làm gì. */
public record StoreAuditDto(long id, LocalDateTime at, String actorId, String actorName, StoreAuditAction action,
		String detail) {
}
