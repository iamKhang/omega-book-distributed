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
 * @param orderDiscount   tiền giảm của khuyến mãi hoá đơn (không gồm voucher)
 * @param voucherCode     mã voucher đã dùng (dạng hiển thị), {@code null} nếu không dùng
 * @param voucherDiscount tiền giảm của voucher. {@code totalDue = subTotal − orderDiscount − voucherDiscount}
 * @param storePhone      số điện thoại của cửa hàng bán (in trên hoá đơn), có thể {@code null}
 */
public record BillDto(String orderId, LocalDateTime orderAt, String employeeId, String employeeName,
		String storeName, String storeAddress, CustomerDto customer, List<BillLineDto> lines, double subTotal,
		PromotionOption promotion, double orderDiscount, double totalDue, PaymentMethod paymentMethod,
		double moneyGiven, double change, int pointsEarned, String voucherCode, double voucherDiscount,
		String storePhone) {

	public BillDto(String orderId, LocalDateTime orderAt, String employeeId, String employeeName, String storeName,
			String storeAddress, CustomerDto customer, List<BillLineDto> lines, double subTotal,
			PromotionOption promotion, double orderDiscount, double totalDue, PaymentMethod paymentMethod,
			double moneyGiven, double change, int pointsEarned, String voucherCode, double voucherDiscount) {
		this(orderId, orderAt, employeeId, employeeName, storeName, storeAddress, customer, lines, subTotal, promotion,
				orderDiscount, totalDue, paymentMethod, moneyGiven, change, pointsEarned, voucherCode, voucherDiscount,
				null);
	}
}
