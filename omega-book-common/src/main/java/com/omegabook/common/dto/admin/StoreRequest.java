package com.omegabook.common.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Thêm, sửa cửa hàng.
 *
 * @param storeId chỉ dùng khi thêm: bỏ trống thì server sinh mã kế tiếp (ST001, ST002...); gõ tay thì 2-20 chữ hoa,
 *                chữ số. Khi sửa, mã không đổi được (bỏ qua trường này).
 */
public record StoreRequest(
		@Pattern(regexp = "^$|^[A-Za-z0-9]{2,20}$", message = "Mã cửa hàng gồm 2 đến 20 chữ cái không dấu hoặc chữ số") String storeId,
		@NotBlank(message = "Tên cửa hàng không được để trống") @Size(max = 100, message = "Tên cửa hàng tối đa 100 kí tự") String name,
		@NotBlank(message = "Địa chỉ không được để trống") @Size(max = 255, message = "Địa chỉ tối đa 255 kí tự") String address,
		@Pattern(regexp = "^$|^0\\d{9,10}$", message = "Số điện thoại gồm 10 hoặc 11 chữ số, bắt đầu bằng 0") String phoneNumber) {
}
