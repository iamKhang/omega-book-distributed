package com.omegabook.common.dto.sales;

/**
 * Một dòng trong giỏ hàng đã được server tính tiền.
 *
 * @param unitPrice      giá bán một sản phẩm (đã gồm VAT)
 * @param vat            VAT (%)
 * @param unitDiscount   số tiền giảm trên một sản phẩm (khuyến mãi sản phẩm tốt nhất)
 * @param grossAmount    {@code unitPrice * quantity}
 * @param discountAmount {@code unitDiscount * quantity}
 * @param lineTotal      {@code grossAmount - discountAmount}
 * @param inventory      tồn kho hiện tại
 */
public record QuoteLine(String productId, String productName, int quantity, double unitPrice, double vat,
		double unitDiscount, double grossAmount, double discountAmount, double lineTotal, int inventory) {
}
