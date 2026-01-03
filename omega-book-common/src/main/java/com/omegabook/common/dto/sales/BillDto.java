package com.omegabook.common.dto.sales;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.enums.PaymentMethod;

/**
 * Hóa đơn đã thanh toán.
 *
 * @param change       tiền thừa trả khách
 * @param pointsEarned điểm tích lũy khách nhận được từ hóa đơn này
 */
public record BillDto(String orderId, LocalDateTime orderAt, String employeeId, String employeeName,
		String storeName, String storeAddress, CustomerDto customer, List<BillLineDto> lines, double subTotal,
		PromotionOption promotion, double orderDiscount, double totalDue, PaymentMethod paymentMethod,
		double moneyGiven, double change, int pointsEarned) {
}
