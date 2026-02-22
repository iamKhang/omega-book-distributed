package com.omegabook.common.dto.catalog;

import java.time.LocalDate;

import com.omegabook.common.enums.Gender;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/**
 * Thêm hoặc cập nhật khách hàng. Điểm tích lũy do server quản lý (cộng khi thanh toán), không sửa qua API
 * này. Ngày sinh không được sau ngày hiện tại (server kiểm tra theo múi giờ nghiệp vụ).
 */
public record CustomerRequest(@NotBlank(message = "Họ tên không được để trống") String name,
		@NotBlank(message = "Chưa nhập số điện thoại") @Pattern(regexp = CustomerRequest.PHONE_PATTERN, message = CustomerRequest.PHONE_MESSAGE) String phoneNumber,
		@NotNull(message = "Chưa chọn giới tính") Gender gender,
		@NotNull(message = "Chưa chọn ngày sinh") LocalDate dateOfBirth,
		@NotBlank(message = "Địa chỉ không được để trống") String address) {

	/** Quy tắc số điện thoại của hệ thống cũ: 10 chữ số, đầu số 02, 03, 05, 07, 08 hoặc 09. */
	public static final String PHONE_PATTERN = "^0[235789]\\d{8}$";
	public static final String PHONE_MESSAGE = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 02, 03, 05, 07, 08 hoặc 09";
}
