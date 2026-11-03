package com.omegabook.common.dto.pettycash;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PettyCashAction;

/** Một dòng lịch sử của phiếu (lập, duyệt, huỷ). */
public record PettyCashEventDto(PettyCashAction action, LocalDateTime at, String employeeId, String employeeName,
		String note) {
}
