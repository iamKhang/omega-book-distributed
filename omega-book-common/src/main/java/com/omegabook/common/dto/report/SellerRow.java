package com.omegabook.common.dto.report;

/**
 * Số liệu của một người bán trong kỳ. Đơn đổi trả (hàng trả và hàng giao khi đổi) tính cho người bán hoá đơn gốc,
 * vào ngày duyệt.
 *
 * @param storeName       cửa hàng gốc của nhân viên
 * @param activeDays      số ngày có hoá đơn
 * @param billCount       số hoá đơn
 * @param quantitySold    số lượng hàng trên hoá đơn
 * @param salesAmount     doanh số bán (gồm VAT)
 * @param discountAmount  giảm giá sản phẩm và hoá đơn đã cho
 * @param returnAmount    hàng trả của hoá đơn người đó bán (gồm VAT)
 * @param netRevenue      doanh thu thuần chưa VAT
 * @param grossProfit     lợi nhuận gộp ({@code null} khi không có quyền)
 */
public record SellerRow(String employeeId, String name, String storeName, int activeDays, int billCount,
		int quantitySold, double salesAmount, double discountAmount, double returnAmount, double netRevenue,
		Double grossProfit) {

	public double averageBill() {
		return billCount == 0 ? 0 : salesAmount / billCount;
	}

	public double averageQuantity() {
		return billCount == 0 ? 0 : (double) quantitySold / billCount;
	}
}
