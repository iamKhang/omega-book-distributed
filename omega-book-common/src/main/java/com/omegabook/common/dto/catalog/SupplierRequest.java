package com.omegabook.common.dto.catalog;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Thêm hoặc sửa nhà cung cấp.
 *
 * @param defaultDiscount chiết khấu mặc định (%) trên giá bìa, mặc định 0
 * @param paymentTermDays số ngày được nợ, mặc định 30
 */
public record SupplierRequest(@NotBlank(message = "Tên nhà cung cấp không được để trống") String name,
		@NotBlank(message = "Địa chỉ không được để trống") String address,
		@Pattern(regexp = "^$|^\\+?[0-9 .-]{8,20}$", message = "Số điện thoại không hợp lệ") String phone,
		@Email(message = "Email không hợp lệ") @Size(max = 255, message = "Email tối đa 255 kí tự") String email,
		@Pattern(regexp = "^$|^\\d{10}(-\\d{3})?$|^\\d{12}$", message = "Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số") String taxCode,
		@DecimalMin(value = "0", message = "Chiết khấu phải từ 0 đến 100%") @DecimalMax(value = "100", message = "Chiết khấu phải từ 0 đến 100%") Double defaultDiscount,
		@PositiveOrZero(message = "Số ngày nợ phải lớn hơn hoặc bằng 0") @Max(value = 365, message = "Số ngày nợ tối đa 365") Integer paymentTermDays) {

	public SupplierRequest {
		defaultDiscount = defaultDiscount == null ? 0 : defaultDiscount;
		paymentTermDays = paymentTermDays == null ? 30 : paymentTermDays;
	}

	public SupplierRequest(String name, String address) {
		this(name, address, null, null, null, null, null);
	}
}
