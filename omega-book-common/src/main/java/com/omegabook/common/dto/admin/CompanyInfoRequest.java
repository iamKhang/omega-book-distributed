package com.omegabook.common.dto.admin;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Sửa thông tin doanh nghiệp. Chỉ tên là bắt buộc. */
public record CompanyInfoRequest(
		@NotBlank(message = "Tên doanh nghiệp không được để trống") @Size(max = 100, message = "Tên doanh nghiệp tối đa 100 kí tự") String name,
		@Size(max = 150, message = "Khẩu hiệu tối đa 150 kí tự") String slogan,
		@Pattern(regexp = "^$|^\\d{10}(-\\d{3})?$|^\\d{12}$", message = "Mã số thuế gồm 10, 12 chữ số hoặc dạng 10 chữ số-3 chữ số") String taxCode,
		@Size(max = 255, message = "Địa chỉ tối đa 255 kí tự") String address,
		@Pattern(regexp = "^$|^[0-9 .+()-]{4,20}$", message = "Hotline chỉ gồm chữ số, dấu cách, dấu chấm, gạch nối (4-20 kí tự)") String hotline,
		@Pattern(regexp = "^$|^(https?://)?[A-Za-z0-9.-]+\\.[A-Za-z]{2,}(/\\S*)?$", message = "Website không hợp lệ, ví dụ omegabook.vn") String website,
		@Size(max = 200, message = "Lời chào tối đa 200 kí tự") String receiptFooter) {
}
