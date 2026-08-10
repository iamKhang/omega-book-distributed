package com.omegabook.common.dto.sales;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Lưu tạm giỏ hàng (không giữ khuyến mãi; khuyến mãi được tính lại khi xử lí đơn tạm).
 *
 * @param voucherCode mã voucher đang nhập: đơn tạm chỉ nhớ mã, không giữ chỗ (mở lại đơn thì báo giá lại, mã không
 *                    còn dùng được thì bỏ); {@code null} = không có
 */
public record DraftRequest(@NotBlank(message = "Chưa chọn khách hàng") String customerId, @NotNull(message = "Thiếu danh sách sản phẩm") List<@Valid CartItem> items,
		@Size(max = 60, message = "Mã voucher quá dài") String voucherCode) {

	public DraftRequest(String customerId, List<CartItem> items) {
		this(customerId, items, null);
	}
}
