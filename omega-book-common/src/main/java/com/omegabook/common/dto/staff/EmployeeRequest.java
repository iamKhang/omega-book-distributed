package com.omegabook.common.dto.staff;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Thêm hoặc sửa hồ sơ nhân viên.
 *
 * @param storeId cửa hàng gốc: nơi nhân viên bán hàng, nhận hàng, mở ca
 * @param active  {@code false} = thôi việc (đóng mọi ca đang mở, không đăng nhập được nữa)
 */
public record EmployeeRequest(
		@NotBlank(message = "Họ tên không được để trống") @Size(max = 100, message = "Họ tên tối đa 100 kí tự") String name,
		@Size(max = 100, message = "Chức danh tối đa 100 kí tự") String title,
		@NotNull(message = "Vui lòng chọn giới tính") Boolean male,
		@NotNull(message = "Vui lòng chọn ngày sinh") @Past(message = "Ngày sinh phải trước hôm nay") LocalDate dateOfBirth,
		@NotBlank(message = "Số điện thoại không được để trống") @Pattern(regexp = "^0\\d{9}$", message = "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0") String phoneNumber,
		@NotBlank(message = "Số CCCD không được để trống") @Pattern(regexp = "^\\d{12}$", message = "Số CCCD gồm 12 chữ số") String citizenId,
		@Size(max = 255, message = "Địa chỉ tối đa 255 kí tự") String address,
		@NotBlank(message = "Vui lòng chọn cửa hàng") String storeId,
		Boolean active) {

	public EmployeeRequest {
		active = active == null ? Boolean.TRUE : active;
	}
}
