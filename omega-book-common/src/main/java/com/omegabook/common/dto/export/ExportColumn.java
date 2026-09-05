package com.omegabook.common.dto.export;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Một cột của bảng xuất Excel; {@code format} bỏ trống là {@link ExportFormat#TEXT}. */
public record ExportColumn(@NotBlank(message = "Tên cột không được trống") @Size(max = 200) String name,
		ExportFormat format) {

	public ExportFormat formatOrText() {
		return format == null ? ExportFormat.TEXT : format;
	}
}
