package com.omegabook.common.dto.sales;

/**
 * Voucher áp dụng cho giỏ hàng.
 *
 * @param code           mã dạng hiển thị ({@code TET26-K7QM-8XPA-R}); thu ngân đã nhập nên không che
 * @param discountAmount số tiền giảm (đồng chẵn)
 * @param combinable     đợt cho dùng cùng khuyến mãi hoá đơn; {@code false}: hoá đơn không có khuyến mãi hoá đơn
 * @param description    điều kiện dùng mã viết gọn (mức giảm, đơn tối thiểu, hạn dùng của mã...)
 */
public record VoucherApplied(String code, String batchId, String batchName, double discountAmount,
		boolean combinable, String description) {
}
