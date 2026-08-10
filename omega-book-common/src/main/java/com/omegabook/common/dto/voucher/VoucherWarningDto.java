package com.omegabook.common.dto.voucher;

/**
 * Cảnh báo về điều kiện của đợt (không chặn tạo, kích hoạt; không chặn tại quầy).
 *
 * @param type {@code DEEP_DISCOUNT}: voucher có thể làm hoá đơn được giảm quá 50% (giảm trên 50%, giảm tiền lớn hơn
 *             nửa đơn tối thiểu, hoặc dùng chung với khuyến mãi hoá đơn)
 */
public record VoucherWarningDto(String type, String message) {

	public static final String DEEP_DISCOUNT = "DEEP_DISCOUNT";
}
