package com.omegabook.server.sales;

import java.util.Collection;

import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.OrderDetail;

/**
 * Chia hai khoản giảm của hoá đơn cho các dòng, để biết khách thực trả bao nhiêu cho từng dòng.
 * <ul>
 * <li>Khuyến mãi hoá đơn ({@code subTotal − totalDue − voucherDiscount}) chia theo thành tiền dòng. Khuyến mãi hoá
 * đơn "không áp dụng cho hàng đang giảm giá" chỉ chia cho các dòng không được giảm giá sản phẩm; các dòng đó giữ
 * nguyên thành tiền.</li>
 * <li>Voucher (giai đoạn 10): phần của từng dòng đã lưu khi thanh toán ({@code OrderDetail.voucherDiscount}), trừ
 * thẳng vào dòng đó.</li>
 * </ul>
 * Tiền thực trả của dòng = thành tiền − phần khuyến mãi hoá đơn − phần voucher. Tổng tiền thực trả các dòng bằng tổng
 * tiền hoá đơn. Hoá đơn không dùng voucher (mọi hoá đơn cũ) tính như trước giai đoạn 10.
 * <p>
 * Đổi trả dùng để tính tiền hoàn, thống kê dùng để tính doanh thu theo sản phẩm, theo thuế suất: hai nơi phải cùng một
 * quy tắc.
 *
 * @param ratio             tỉ lệ (tiền sau khuyến mãi hoá đơn) trên thành tiền của các dòng được chia khuyến mãi
 * @param excludeDiscounted khuyến mãi hoá đơn không chia cho dòng đang giảm giá sản phẩm
 */
public record BillProration(double ratio, boolean excludeDiscounted) {

	/**
	 * Một dòng hoá đơn: thành tiền (sau giảm giá sản phẩm), tiền giảm giá sản phẩm và phần voucher của cả dòng.
	 */
	public record Line(double lineTotal, double productDiscount, double voucherDiscount) {

		public Line(double lineTotal, double productDiscount) {
			this(lineTotal, productDiscount, 0);
		}
	}

	public static BillProration of(Bill bill) {
		boolean exclude = bill.getPromotion() != null && bill.getPromotion().isExcludeDiscountedItems();
		return of(exclude, bill.getTotalDue(), bill.getDetails().stream()
				.map(d -> new Line(d.getLineTotal(), d.getSeasonalDiscount(), d.getVoucherDiscount())).toList());
	}

	/**
	 * @param totalDue tiền khách trả cho cả hoá đơn (đã trừ cả khuyến mãi hoá đơn và voucher)
	 */
	public static BillProration of(boolean excludeDiscounted, double totalDue, Collection<Line> lines) {
		double all = 0;
		double base = 0;
		double voucher = 0;
		for (Line line : lines) {
			all += line.lineTotal();
			voucher += line.voucherDiscount();
			if (!excludeDiscounted || !discounted(line.productDiscount())) {
				base += line.lineTotal();
			}
		}
		double orderDiscount = Math.max(0, all - totalDue - voucher);
		return new BillProration(payRatio(base, base - orderDiscount), excludeDiscounted);
	}

	/** Tỉ lệ tiền khách thực trả trên tổng thành tiền ({@code 0} khi không có gì để chia). */
	public static double payRatio(double sumOfLineTotals, double totalDue) {
		if (sumOfLineTotals <= 0 || totalDue <= 0) {
			return 0;
		}
		return totalDue / sumOfLineTotals;
	}

	/** Tiền của một dòng sau khuyến mãi hoá đơn (chưa trừ voucher). */
	public double net(double lineTotal, double productDiscount) {
		return excludeDiscounted && discounted(productDiscount) ? lineTotal : lineTotal * ratio;
	}

	/** Tiền khách thực trả cho một dòng: sau khuyến mãi hoá đơn và phần voucher của dòng (không âm). */
	public double net(double lineTotal, double productDiscount, double voucherDiscount) {
		return Math.max(0, net(lineTotal, productDiscount) - voucherDiscount);
	}

	public double net(Line line) {
		return net(line.lineTotal(), line.productDiscount(), line.voucherDiscount());
	}

	/** Tiền khách thực trả cho một dòng hoá đơn (đã trừ phần voucher). */
	public double net(OrderDetail detail) {
		return net(detail.getLineTotal(), detail.getSeasonalDiscount(), detail.getVoucherDiscount());
	}

	/** Phần khuyến mãi hoá đơn chia cho một dòng. */
	public double orderShare(double lineTotal, double productDiscount) {
		return lineTotal - net(lineTotal, productDiscount);
	}

	private static boolean discounted(double productDiscount) {
		return productDiscount > 0;
	}
}
