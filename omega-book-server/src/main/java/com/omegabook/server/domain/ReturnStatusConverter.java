package com.omegabook.server.domain;

import com.omegabook.common.enums.ReturnStatus;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Cột {@code ReturnOrder.status} (smallint, có thể NULL ở dữ liệu cũ - coi như đang chờ). */
@Converter
public class ReturnStatusConverter implements AttributeConverter<ReturnStatus, Short> {

	@Override
	public Short convertToDatabaseColumn(ReturnStatus status) {
		return (short) (status == null ? ReturnStatus.PENDING : status).code();
	}

	@Override
	public ReturnStatus convertToEntityAttribute(Short code) {
		return code == null ? ReturnStatus.PENDING : ReturnStatus.fromCode(code);
	}
}
