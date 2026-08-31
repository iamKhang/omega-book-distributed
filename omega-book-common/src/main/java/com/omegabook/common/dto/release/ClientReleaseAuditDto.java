package com.omegabook.common.dto.release;

import java.time.LocalDateTime;

import com.omegabook.common.enums.ClientReleaseAuditAction;

/** Một dòng nhật ký phiên bản máy quầy. */
public record ClientReleaseAuditDto(long auditId, LocalDateTime at, String actorId, String actorName,
		String platform, String version, ClientReleaseAuditAction action, String detail) {
}
