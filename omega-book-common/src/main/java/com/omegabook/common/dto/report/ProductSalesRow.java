package com.omegabook.common.dto.report;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Số liệu bán của một sản phẩm trong kỳ.
 *
 * @param publisher        nhà xuất bản (sách)
 * @param brandName        thương hiệu (văn phòng phẩm)
 * @param soldQuantity     số lượng bán, kể cả hàng giao khi đổi
 * @param returnedQuantity số lượng khách trả lại
 * @param netSalesAmount   doanh số thuần gồm VAT (đã chia giảm giá hoá đơn cho dòng)
 * @param netRevenue       doanh thu thuần chưa VAT
 * @param costedRevenue    phần doanh thu có giá vốn ({@code null} khi không có quyền xem lợi nhuận)
 * @param cost             giá vốn ({@code null} khi không có quyền)
 * @param grossProfit      lợi nhuận gộp trên phần có giá vốn ({@code null} khi không có quyền)
 * @param onHand           tồn bán được hiện tại ở các cửa hàng trong phạm vi
 */
public record ProductSalesRow(String productId, String name, ProductKind kind, BookCategory bookCategory,
		StationeryType stationeryType, String publisher, String brandName, int soldQuantity, int returnedQuantity,
		double netSalesAmount, double netRevenue, Double costedRevenue, Double cost, Double grossProfit, int onHand) {

	/** Số lượng thực bán. */
	public int netQuantity() {
		return soldQuantity - returnedQuantity;
	}

	/** Giá bán trung bình thực tế (gồm VAT) của một sản phẩm thực bán. */
	public double averagePrice() {
		return netQuantity() == 0 ? 0 : netSalesAmount / netQuantity();
	}

	/** % lợi nhuận gộp; {@code null} khi không có quyền hoặc chưa có giá vốn. */
	public Double grossMargin() {
		return grossProfit == null || costedRevenue == null || costedRevenue == 0 ? null
				: grossProfit * 100 / costedRevenue;
	}
}
