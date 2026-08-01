package com.omegabook.common.dto.report;

/**
 * Số liệu khách hàng của một kỳ. Doanh thu là doanh thu thuần chưa VAT; hàng trả tính cho khách của hoá đơn gốc, vào
 * ngày duyệt.
 *
 * @param billCount          số hoá đơn
 * @param memberBillCount    số hoá đơn có khách thành viên (không phải khách lẻ)
 * @param netRevenue         doanh thu thuần
 * @param memberNetRevenue   doanh thu thuần của khách thành viên
 * @param customers          số khách thành viên có mua trong kỳ
 * @param newCustomers       trong đó: mua lần đầu (trên toàn chuỗi) trong kỳ
 * @param returningCustomers trong đó: đã mua trước kỳ
 * @param repeatCustomers    trong đó: mua từ 2 hoá đơn trở lên trong kỳ
 */
public record CustomerFigures(int billCount, int memberBillCount, double netRevenue, double memberNetRevenue,
		int customers, int newCustomers, int returningCustomers, int repeatCustomers) {

	/** % hoá đơn có khách thành viên. */
	public double memberBillShare() {
		return billCount == 0 ? 0 : memberBillCount * 100.0 / billCount;
	}

	/** % khách mua từ 2 lần trong kỳ. */
	public double repeatRate() {
		return customers == 0 ? 0 : repeatCustomers * 100.0 / customers;
	}

	/** Doanh thu trung bình một khách thành viên. */
	public double revenuePerCustomer() {
		return customers == 0 ? 0 : memberNetRevenue / customers;
	}
}
