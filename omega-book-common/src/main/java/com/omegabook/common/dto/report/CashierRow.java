package com.omegabook.common.dto.report;

/**
 * Ca thu ngân do một nhân viên mở, theo ngày làm việc của ca.
 *
 * @param sessions          số ca đã mở
 * @param closedSessions    số ca đã kết
 * @param overage           tổng tiền thừa
 * @param shortage          tổng tiền thiếu (số dương)
 * @param overThreshold     số ca lệch quá ngưỡng của cửa hàng
 */
public record CashierRow(String employeeId, String name, String storeName, int sessions, int closedSessions,
		double overage, double shortage, int overThreshold) {
}
