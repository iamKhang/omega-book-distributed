package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.ProductKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Thêm hoặc cập nhật sản phẩm.
 * <p>
 * Đúng một trong hai trường {@code book} / {@code stationery} phải có, theo {@code kind}. Tồn kho không sửa ở
 * đây (chỉ thay đổi qua phiếu nhập, bán hàng, kiểm kê...), giá vốn do các phiếu nhập tính.
 *
 * @param price giá bán đã gồm VAT: với sách là giá bìa, với văn phòng phẩm do cửa hàng trưởng đặt
 */
public record ProductRequest(@NotBlank(message = "Tên sản phẩm không được để trống") String name,
		@NotNull(message = "Chưa chọn loại sản phẩm") ProductKind kind,
		@NotNull(message = "Chưa nhập giá bán") @Positive(message = "Giá bán phải lớn hơn 0") Double price,
		@NotNull(message = "Chưa nhập VAT") @PositiveOrZero(message = "VAT phải lớn hơn hoặc bằng 0") @DecimalMax(value = "100", message = "VAT không được lớn hơn 100%") Double vat,
		@Valid BookDetails book,
		@Valid StationeryDetails stationery) {
}
