package com.omegabook.server.domain;

import com.omegabook.common.enums.RefundStatus;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** Cột {@code ReturnOrder.refundStatus} (smallint). */
@Converter
public class RefundStatusConverter implements AttributeConverter<RefundStatus, Short> {

	@Override
	public Short convertToDatabaseColumn(RefundStatus status) {
		return (short) (status == null ? RefundStatus.NONE : status).code();
	}

	@Override
	public RefundStatus convertToEntityAttribute(Short code) {
		return code == null ? RefundStatus.NONE : RefundStatus.fromCode(code);
	}
}
