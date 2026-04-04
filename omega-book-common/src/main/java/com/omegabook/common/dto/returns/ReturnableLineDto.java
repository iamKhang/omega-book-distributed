package com.omegabook.common.dto.returns;

/**
 * Một dòng của hóa đơn khi lập đơn đổi trả.
 *
 * @param returnedQuantity số lượng đã nằm trong các đơn đổi trả đang chờ hoặc đã xác nhận
 * @param unitRefund       giá trị hoàn tham khảo cho một sản phẩm (số chính xác do server tính khi lập đơn)
 */
public record ReturnableLineDto(String productId, String productName, int purchasedQuantity, int returnedQuantity,
		int remainingQuantity, double unitPrice, double unitRefund) {
}
