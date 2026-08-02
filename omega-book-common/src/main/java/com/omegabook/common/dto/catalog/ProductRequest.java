package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.ProductKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

/**
 * Thêm hoặc cập nhật sản phẩm. Giá bán do server tính từ giá nhập, VAT và loại sản phẩm.
 * <p>
 * Đúng một trong hai trường {@code book} / {@code stationery} phải có, theo {@code kind}.
 *
 * @param inventory         số lượng tồn kho mong muốn
 * @param expectedInventory chỉ dùng khi cập nhật: số tồn kho đang hiển thị lúc mở sản phẩm. Nếu
 *                          {@code inventory} khác giá trị này, server chỉ ghi khi tồn kho trong CSDL vẫn
 *                          bằng {@code expectedInventory} (tránh ghi đè lượng vừa bán ở quầy khác).
 */
public record ProductRequest(@NotBlank(message = "Tên sản phẩm không được để trống") String name,
		@NotNull(message = "Chưa chọn loại sản phẩm") ProductKind kind,
		@NotNull(message = "Chưa nhập giá nhập") @Positive(message = "Giá nhập phải lớn hơn 0") Double costPrice,
		@NotNull(message = "Chưa nhập VAT") @PositiveOrZero(message = "VAT phải lớn hơn hoặc bằng 0") @DecimalMax(value = "100", message = "VAT không được lớn hơn 100%") Double vat,
		@NotNull(message = "Chưa nhập số lượng tồn") @PositiveOrZero(message = "Số lượng tồn phải lớn hơn hoặc bằng 0") Integer inventory,
		Integer expectedInventory,
		@Valid BookDetails book,
		@Valid StationeryDetails stationery) {
}
