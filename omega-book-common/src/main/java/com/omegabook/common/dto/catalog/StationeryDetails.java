package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.StationeryType;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Thông tin riêng của văn phòng phẩm.
 *
 * @param weight    trọng lượng (gam)
 * @param brandName tên thương hiệu, chỉ có trong dữ liệu server trả về (bỏ qua khi gửi lên)
 */
public record StationeryDetails(
		@NotBlank(message = "Màu sắc không được để trống") @Size(max = 255, message = "Màu sắc tối đa 255 kí tự") String color,
		@NotNull(message = "Chưa nhập trọng lượng") @Positive(message = "Trọng lượng phải lớn hơn 0") Double weight,
		@NotBlank(message = "Chất liệu không được để trống") String material,
		@NotBlank(message = "Xuất xứ không được để trống") String origin,
		@NotNull(message = "Chưa chọn loại văn phòng phẩm") StationeryType type,
		@NotBlank(message = "Chưa chọn thương hiệu") String brandId,
		String brandName) {
}
