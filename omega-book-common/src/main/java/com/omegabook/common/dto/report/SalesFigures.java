package com.omegabook.common.dto.report;

/**
 * Chuỗi số liệu bán hàng của một kỳ, một nhóm. Tiền tính bằng đồng, chưa làm tròn. Giá bán của cửa hàng đã gồm VAT.
 * <ul>
 * <li>{@code grossAmount − productDiscount − orderDiscount − voucherDiscount = salesAmount} (doanh số bán, khớp tổng
 * hoá đơn)</li>
 * <li>{@code salesAmount − returnAmount + exchangeAmount = netSalesAmount}</li>
 * <li>{@code netSalesAmount − vat = netRevenue} (doanh thu thuần chưa VAT)</li>
 * <li>{@code costedRevenue + uncostedRevenue = netRevenue}; {@code grossProfit = costedRevenue − cost}</li>
 * </ul>
 * Hàng trả, hàng giao khi đổi tính vào ngày duyệt đơn đổi trả, ở cửa hàng lập đơn.
 *
 * @param billCount         số hoá đơn đã thanh toán
 * @param quantitySold      số lượng hàng trên hoá đơn
 * @param returnCount       số đơn đổi trả đã duyệt
 * @param quantityReturned  số lượng hàng khách trả lại
 * @param quantityExchanged số lượng hàng giao cho khách khi đổi
 * @param grossAmount       tiền hàng: giá niêm yết × số lượng (gồm VAT)
 * @param productDiscount   giảm giá sản phẩm
 * @param orderDiscount     giảm giá hoá đơn (khuyến mãi hoá đơn, không gồm voucher)
 * @param salesAmount       doanh số bán (gồm VAT)
 * @param returnAmount      giá trị hàng bán bị trả lại (gồm VAT, theo giá khách đã trả)
 * @param exchangeAmount    giá trị hàng giao khi đổi (gồm VAT)
 * @param netSalesAmount    doanh số thuần (gồm VAT)
 * @param vat               thuế GTGT trong doanh số thuần
 * @param netRevenue        doanh thu thuần (chưa VAT)
 * @param costedRevenue     phần doanh thu thuần có giá vốn ({@code null} khi không có quyền xem lợi nhuận)
 * @param uncostedRevenue   phần doanh thu thuần chưa có giá vốn: hoá đơn trước khi có thẻ kho, sản phẩm chưa từng
 *                          nhập ({@code null} khi không có quyền)
 * @param cost              giá vốn hàng bán, đã trừ giá vốn hàng trả ({@code null} khi không có quyền)
 * @param grossProfit       lợi nhuận gộp trên phần có giá vốn ({@code null} khi không có quyền)
 * @param voucherDiscount   giảm giá bằng voucher (giai đoạn 10)
 */
public record SalesFigures(int billCount, int quantitySold, int returnCount, int quantityReturned,
		int quantityExchanged, double grossAmount, double productDiscount, double orderDiscount, double salesAmount,
		double returnAmount, double exchangeAmount, double netSalesAmount, double vat, double netRevenue,
		Double costedRevenue, Double uncostedRevenue, Double cost, Double grossProfit, double voucherDiscount) {

	/** Giá trị trung bình một hoá đơn (doanh số bán / số hoá đơn). */
	public double averageBill() {
		return billCount == 0 ? 0 : salesAmount / billCount;
	}

	/** Số lượng trung bình một hoá đơn. */
	public double averageQuantity() {
		return billCount == 0 ? 0 : (double) quantitySold / billCount;
	}

	/** % lợi nhuận gộp trên doanh thu có giá vốn; {@code null} khi không có quyền hoặc chưa có doanh thu. */
	public Double grossMargin() {
		return grossProfit == null || costedRevenue == null || costedRevenue == 0 ? null
				: grossProfit * 100 / costedRevenue;
	}
}
