package com.omegabook.common.dto.catalog;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * Thông tin riêng của sách. Năm xuất bản không được sau năm hiện tại (server kiểm tra theo múi giờ nghiệp vụ).
 *
 * @param translator  dịch giả, có thể bỏ trống
 * @param description tóm tắt, có thể bỏ trống
 */
public record BookDetails(@NotBlank(message = "Tác giả không được để trống") String author,
		@NotBlank(message = "Nhà xuất bản không được để trống") String publisher,
		@NotNull(message = "Chưa nhập năm xuất bản") @Min(value = 1900, message = "Năm xuất bản phải từ năm 1900") Integer publishYear,
		String description,
		@NotNull(message = "Chưa nhập số trang") @Positive(message = "Số trang phải lớn hơn 0") Integer pageQuantity,
		boolean hardCover,
		@NotBlank(message = "Ngôn ngữ không được để trống") String language,
		String translator,
		@NotNull(message = "Chưa chọn nguồn gốc sách") BookOrigin origin,
		@NotNull(message = "Chưa chọn thể loại sách") BookCategory category) {
}
