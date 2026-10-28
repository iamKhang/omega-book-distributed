package com.omegabook.common.dto.customerhistory;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Tóm tắt lịch sử mua hàng của một khách trong một khoảng ngày (bỏ trống: từ trước tới nay). Chỉ tính hoá đơn đã
 * thanh toán; đơn đổi trả tính theo ngày lập đơn.
 *
 * @param billCount          số hoá đơn
 * @param totalSpent         tổng tiền khách đã trả trên các hoá đơn
 * @param averageBill        giá trị trung bình một hoá đơn (0 khi chưa có hoá đơn)
 * @param itemCount          tổng số lượng sản phẩm đã mua
 * @param firstPurchaseAt    lần mua đầu tiên trong khoảng, {@code null} khi chưa mua
 * @param lastPurchaseAt     lần mua gần nhất trong khoảng, {@code null} khi chưa mua
 * @param returnCount        số đơn đổi trả đang chờ hoặc đã xác nhận
 * @param pendingReturnCount trong đó, số đơn đang chờ xác nhận
 * @param refunded           tiền hoàn cho khách của các đơn đã xác nhận
 * @param netSpent           {@code totalSpent - refunded}
 * @param topProducts        tối đa 5 sản phẩm khách mua nhiều nhất (theo số lượng)
 */
public record CustomerPurchaseSummaryDto(String customerId, int billCount, double totalSpent, double averageBill,
		int itemCount, LocalDateTime firstPurchaseAt, LocalDateTime lastPurchaseAt, int returnCount,
		int pendingReturnCount, double refunded, double netSpent, List<CustomerTopProductDto> topProducts) {
}
