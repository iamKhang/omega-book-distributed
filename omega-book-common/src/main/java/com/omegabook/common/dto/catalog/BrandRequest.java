package com.omegabook.common.dto.catalog;

import jakarta.validation.constraints.NotBlank;

public record BrandRequest(@NotBlank(message = "Tên thương hiệu không được để trống") String name,
		@NotBlank(message = "Quốc gia không được để trống") String country) {
}
