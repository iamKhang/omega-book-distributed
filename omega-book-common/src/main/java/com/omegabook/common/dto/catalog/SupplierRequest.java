package com.omegabook.common.dto.catalog;

import jakarta.validation.constraints.NotBlank;

public record SupplierRequest(@NotBlank(message = "Tên nhà cung cấp không được để trống") String name,
		@NotBlank(message = "Địa chỉ không được để trống") String address) {
}
