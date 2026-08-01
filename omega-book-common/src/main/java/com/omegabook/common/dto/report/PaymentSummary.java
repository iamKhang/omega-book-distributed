package com.omegabook.common.dto.report;

/**
 * Tiền thu, chi trong kỳ theo hình thức (gồm VAT).
 *
 * @param cashBills          số hoá đơn thanh toán tiền mặt
 * @param cashSales          tiền hoá đơn thanh toán tiền mặt
 * @param atmBills           số hoá đơn thanh toán ATM
 * @param atmSales           tiền hoá đơn thanh toán ATM
 * @param exchangeCash       tiền mặt khách trả thêm khi đổi hàng (đơn duyệt trong kỳ)
 * @param exchangeAtm        tiền ATM khách trả thêm khi đổi hàng
 * @param refundsTransferred tiền hoàn đã chuyển khoản cho khách trong kỳ (theo ngày kế toán chuyển)
 * @param pendingReturns     số đơn đổi trả đang chờ duyệt (hiện tại, không theo kỳ)
 */
public record PaymentSummary(int cashBills, double cashSales, int atmBills, double atmSales, double exchangeCash,
		double exchangeAtm, double refundsTransferred, int pendingReturns) {
}
