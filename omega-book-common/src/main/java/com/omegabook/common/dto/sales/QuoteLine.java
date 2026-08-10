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
 * @param promotionId    khuyến mãi sản phẩm đang áp dụng cho dòng này, {@code null} nếu không có
 * @param promotionName  tên chương trình đó
 * @param returnable     {@code false}: hàng khuyến mãi không đổi trả (báo khách trước khi thanh toán)
 * @param voucherDiscount phần tiền giảm của voucher chia cho dòng này (đồng chẵn; 0 nếu không có voucher hoặc dòng
 *                        không được giảm)
 */
public record QuoteLine(String productId, String productName, int quantity, double unitPrice, double vat,
		double unitDiscount, double grossAmount, double discountAmount, double lineTotal, int inventory,
		String promotionId, String promotionName, boolean returnable, double voucherDiscount) {
}
