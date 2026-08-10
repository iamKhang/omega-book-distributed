package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.ProductKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Thêm hoặc cập nhật sản phẩm.
 * <p>
 * Đúng một trong hai trường {@code book} / {@code stationery} phải có, theo {@code kind}. Tồn kho không sửa ở
 * đây (chỉ thay đổi qua phiếu nhập, bán hàng, kiểm kê...), giá vốn do các phiếu nhập tính.
 *
 * @param price   giá bán đã gồm VAT: với sách là giá bìa, với văn phòng phẩm do cửa hàng trưởng đặt
 * @param isbn    ISBN-10 hoặc ISBN-13, có thể bỏ trống; server kiểm tra số kiểm tra, đổi ISBN-10 sang ISBN-13 và
 *                không cho trùng với sản phẩm khác (xem {@code ProductCodes})
 * @param barcode mã vạch EAN/GTIN 8, 12, 13 hoặc 14 chữ số, có thể bỏ trống; không trùng với sản phẩm khác. Form
 *                nhập tay không bắt buộc hai mã này (sản phẩm cũ chưa có), riêng nhập Excel bắt sách có một trong hai
 */
public record ProductRequest(
		@NotBlank(message = "Tên sản phẩm không được để trống") @Size(max = 500, message = "Tên sản phẩm tối đa 500 kí tự") String name,
		@NotNull(message = "Chưa chọn loại sản phẩm") ProductKind kind,
		@NotNull(message = "Chưa nhập giá bán") @Positive(message = "Giá bán phải lớn hơn 0") Double price,
		@NotNull(message = "Chưa nhập VAT") @PositiveOrZero(message = "VAT phải lớn hơn hoặc bằng 0") @DecimalMax(value = "100", message = "VAT không được lớn hơn 100%") Double vat,
		@Valid BookDetails book,
		@Valid StationeryDetails stationery,
		String isbn,
		String barcode) {
}
