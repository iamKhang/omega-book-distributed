package com.omegabook.server.sales;

import java.util.Collection;

import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.OrderDetail;

/**
 * Chia khuyến mãi hoá đơn cho các dòng theo thành tiền dòng, để biết khách thực trả bao nhiêu cho từng dòng. Khuyến
 * mãi hoá đơn "không áp dụng cho hàng đang giảm giá" chỉ chia cho các dòng không được giảm giá sản phẩm; các dòng đó
 * giữ nguyên thành tiền. Tổng tiền thực trả các dòng bằng tổng tiền hoá đơn.
 * <p>
 * Đổi trả dùng để tính tiền hoàn, thống kê dùng để tính doanh thu theo sản phẩm, theo thuế suất: hai nơi phải cùng một
 * quy tắc.
 *
 * @param ratio             tỉ lệ tiền thực trả trên thành tiền của các dòng được chia khuyến mãi
 * @param excludeDiscounted khuyến mãi hoá đơn không chia cho dòng đang giảm giá sản phẩm
 */
public record BillProration(double ratio, boolean excludeDiscounted) {

	/** Một dòng hoá đơn: thành tiền (sau giảm giá sản phẩm) và tiền giảm giá sản phẩm của cả dòng. */
	public record Line(double lineTotal, double productDiscount) {
	}

	public static BillProration of(Bill bill) {
		boolean exclude = bill.getPromotion() != null && bill.getPromotion().isExcludeDiscountedItems();
		return of(exclude, bill.getTotalDue(),
				bill.getDetails().stream().map(d -> new Line(d.getLineTotal(), d.getSeasonalDiscount())).toList());
	}

	public static BillProration of(boolean excludeDiscounted, double totalDue, Collection<Line> lines) {
		double all = 0;
		double base = 0;
		for (Line line : lines) {
			all += line.lineTotal();
			if (!excludeDiscounted || !discounted(line.productDiscount())) {
				base += line.lineTotal();
			}
		}
		double orderDiscount = Math.max(0, all - totalDue);
		return new BillProration(payRatio(base, base - orderDiscount), excludeDiscounted);
	}

	/** Tỉ lệ tiền khách thực trả trên tổng thành tiền ({@code 0} khi không có gì để chia). */
	public static double payRatio(double sumOfLineTotals, double totalDue) {
		if (sumOfLineTotals <= 0 || totalDue <= 0) {
			return 0;
		}
		return totalDue / sumOfLineTotals;
	}

	/** Tiền khách thực trả cho một dòng. */
	public double net(double lineTotal, double productDiscount) {
		return excludeDiscounted && discounted(productDiscount) ? lineTotal : lineTotal * ratio;
	}

	public double net(OrderDetail detail) {
		return net(detail.getLineTotal(), detail.getSeasonalDiscount());
	}

	private static boolean discounted(double productDiscount) {
		return productDiscount > 0;
	}
}
