package com.omegabook.server.returns;

import com.omegabook.server.sales.BillProration;

/**
 * Công thức tiền đổi trả (thuần, không truy cập CSDL).
 * <p>
 * Hệ thống cũ hoàn {@code giá × số lượng} theo giá niêm yết, bỏ qua giảm giá sản phẩm và khuyến mãi hóa
 * đơn, nên khách được hoàn nhiều hơn số đã trả. Ở đây:
 * <ul>
 * <li>Mỗi dòng hóa đơn có "tiền thực trả" = thành tiền dòng (đã trừ giảm giá sản phẩm) nhân tỉ lệ
 * {@code tiền khách trả / tổng thành tiền} - tức khuyến mãi hóa đơn được chia đều theo giá trị dòng.</li>
 * <li>Trả {@code q} sản phẩm khi đã trả {@code r} trên tổng {@code Q}:
 * {@code round(net·(r+q)/Q) − round(net·r/Q)}. Trả nhiều lần cộng lại đúng bằng tiền thực trả của dòng,
 * không lệch do làm tròn.</li>
 * </ul>
 * Tiền làm tròn tới đồng.
 */
final class ReturnPricing {

	private ReturnPricing() {
	}

	/** Tỉ lệ tiền khách thực trả trên tổng thành tiền các dòng (phân bổ khuyến mãi hóa đơn). */
	static double payRatio(double sumOfLineTotals, double totalDue) {
		return BillProration.payRatio(sumOfLineTotals, totalDue);
	}

	/** Tiền khách thực trả cho một dòng hóa đơn. */
	static double netLineTotal(double lineTotal, double payRatio) {
		return lineTotal * payRatio;
	}

	/**
	 * Tiền hoàn cho {@code quantity} sản phẩm của một dòng.
	 *
	 * @param purchased       số lượng đã mua
	 * @param alreadyReturned số lượng đã nằm trong các đơn đổi trả trước (đang chờ hoặc đã xác nhận)
	 */
	static double refundAmount(double netLineTotal, int purchased, int alreadyReturned, int quantity) {
		if (purchased <= 0 || quantity <= 0) {
			return 0;
		}
		return cumulative(netLineTotal, purchased, alreadyReturned + quantity)
				- cumulative(netLineTotal, purchased, alreadyReturned);
	}

	/** Tiền hoàn ước tính cho một sản phẩm (để hiển thị). */
	static double unitRefund(double netLineTotal, int purchased) {
		return purchased <= 0 ? 0 : money(netLineTotal / purchased);
	}

	static double money(double amount) {
		return Math.round(amount);
	}

	private static double cumulative(double netLineTotal, int purchased, int count) {
		int bounded = Math.max(0, Math.min(count, purchased));
		return money(netLineTotal * bounded / purchased);
	}
}
