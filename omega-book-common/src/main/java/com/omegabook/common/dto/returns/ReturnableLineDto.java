package com.omegabook.common.dto.returns;

/**
 * Một dòng của hóa đơn khi lập đơn đổi trả.
 *
 * @param returnedQuantity   số lượng đã nằm trong các đơn đổi trả đang chờ hoặc đã xác nhận
 * @param unitRefund         giá trị hoàn tham khảo cho một sản phẩm (số chính xác do server tính khi lập đơn)
 * @param promotionName      khuyến mãi sản phẩm dòng này được hưởng lúc bán, {@code null} nếu không có
 * @param defectExchangeOnly hàng khuyến mãi không đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó, cùng số lượng
 */
public record ReturnableLineDto(String productId, String productName, int purchasedQuantity, int returnedQuantity,
		int remainingQuantity, double unitPrice, double unitRefund, String promotionName,
		boolean defectExchangeOnly) {
}
