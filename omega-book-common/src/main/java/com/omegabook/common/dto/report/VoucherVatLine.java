package com.omegabook.common.dto.report;

/**
 * Tiền voucher đã giảm theo thuế suất của dòng hàng (giảm giá làm giảm giá tính thuế).
 *
 * @param rate           thuế suất (%); {@code null} = không rõ
 * @param discountAmount tiền voucher đã giảm (gồm VAT)
 */
public record VoucherVatLine(Double rate, double discountAmount) {
}
