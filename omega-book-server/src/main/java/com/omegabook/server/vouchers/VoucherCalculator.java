package com.omegabook.server.vouchers;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.sales.BillProration;

/**
 * Công thức tiền giảm của voucher (thuần, không truy cập CSDL). Xem {@code docs/nghiep-vu-voucher.md} mục 3.4.
 * <ul>
 * <li>Dòng được giảm: mọi dòng, hoặc chỉ các dòng không hưởng khuyến mãi sản phẩm khi đợt "không áp dụng cho hàng
 * đang giảm giá".</li>
 * <li>Đợt không dùng chung với khuyến mãi hoá đơn: hoá đơn không có khuyến mãi hoá đơn, voucher tính trên thành tiền
 * các dòng được giảm. Đợt dùng chung: khuyến mãi hoá đơn tính như cũ, voucher tính sau trên phần còn lại của từng
 * dòng (thành tiền − phần khuyến mãi hoá đơn chia cho dòng, cùng cách chia của {@link BillProration}).</li>
 * <li>Đơn tối thiểu so với giá trị đó ({@link Evaluation#base()}). Giảm tiền: giá trị mã; giảm %: phần trăm của giá
 * trị đó, không quá mức giảm tối đa. Làm tròn tới đồng ({@link Math#round}), không vượt tổng phần nguyên các dòng
 * được giảm (khách không bao giờ trả số âm cho một dòng).</li>
 * <li>Chia tiền giảm cho các dòng được giảm theo tỉ lệ giá trị dòng, mỗi dòng đồng chẵn (làm tròn xuống), phần lẻ
 * dồn vào dòng lớn nhất (bằng nhau: dòng đứng trước); dòng lớn nhất không nhận quá giá trị của nó thì phần còn lại
 * sang dòng lớn kế tiếp.</li>
 * </ul>
 */
public final class VoucherCalculator {

	/** Sai số khi so sánh tiền (số thực). */
	static final double EPSILON = 0.000_1;

	private VoucherCalculator() {
	}

	/**
	 * Điều kiện tính tiền của đợt.
	 *
	 * @param maxDiscount giảm tối đa (chỉ với giảm %), {@code null} = không giới hạn
	 */
	public record Terms(DiscountType type, double value, Double maxDiscount, double minSubtotal,
			boolean excludeDiscountedItems, boolean combineWithOrderPromotion) {

		public static Terms of(VoucherBatch batch) {
			return new Terms(batch.getDiscountType(), batch.getDiscount(), batch.getMaxDiscount(),
					batch.getMinSubtotal(), batch.isExcludeDiscountedItems(), batch.isCombineWithOrderPromotion());
		}
	}

	/**
	 * Một dòng của giỏ hàng.
	 *
	 * @param lineTotal  thành tiền sau giảm giá sản phẩm
	 * @param discounted dòng đang hưởng khuyến mãi sản phẩm (giảm giá sản phẩm lớn hơn 0)
	 */
	public record Line(double lineTotal, boolean discounted) {
	}

	/**
	 * Khuyến mãi hoá đơn đã áp dụng (chỉ dùng khi đợt cho dùng chung).
	 *
	 * @param amount                 số tiền khuyến mãi hoá đơn giảm
	 * @param excludeDiscountedItems khuyến mãi hoá đơn không chia cho dòng đang giảm giá sản phẩm
	 */
	public record OrderPromotion(double amount, boolean excludeDiscountedItems) {
	}

	/**
	 * Kết quả.
	 *
	 * @param reason    {@code null} khi voucher áp dụng được; {@link VoucherRejectReason#MIN_SUBTOTAL} hoặc
	 *                  {@link VoucherRejectReason#NOTHING_ELIGIBLE} khi không
	 * @param base      giá trị các dòng được giảm (so với đơn tối thiểu)
	 * @param shortfall số tiền còn thiếu để đạt đơn tối thiểu (0 nếu đã đạt)
	 * @param discount  tiền giảm của voucher, đồng chẵn (0 khi không áp dụng được)
	 * @param shares    phần tiền giảm của từng dòng, cùng thứ tự với danh sách dòng (đồng chẵn, tổng bằng
	 *                  {@code discount})
	 */
	public record Evaluation(VoucherRejectReason reason, double base, double shortfall, double discount,
			List<Double> shares) {

		public boolean applicable() {
			return reason == null;
		}
	}

	/**
	 * Tính tiền giảm của voucher trên giỏ hàng.
	 *
	 * @param orderPromotion khuyến mãi hoá đơn đã áp dụng, {@code null} nếu không có; bỏ qua khi đợt không cho dùng
	 *                       chung (khi đó voucher thay khuyến mãi hoá đơn)
	 */
	public static Evaluation evaluate(Terms terms, List<Line> lines, OrderPromotion orderPromotion) {
		double[] bases = lineBases(lines, terms.combineWithOrderPromotion() ? orderPromotion : null);
		double base = 0;
		double wholeBase = 0;
		boolean any = false;
		for (int i = 0; i < lines.size(); i++) {
			if (eligible(terms, lines.get(i))) {
				any = true;
				base += bases[i];
				wholeBase += whole(bases[i]);
			}
		}
		List<Double> none = Collections.nCopies(lines.size(), 0.0);
		if (!any || base <= EPSILON) {
			return new Evaluation(VoucherRejectReason.NOTHING_ELIGIBLE, base, 0, 0, none);
		}
		if (base + EPSILON < terms.minSubtotal()) {
			return new Evaluation(VoucherRejectReason.MIN_SUBTOTAL, base, terms.minSubtotal() - base, 0, none);
		}
		double discount = Math.min(Math.round(rawDiscount(terms, base)), wholeBase);
		if (discount <= 0) {
			return new Evaluation(VoucherRejectReason.NOTHING_ELIGIBLE, base, 0, 0, none);
		}
		return new Evaluation(null, base, 0, discount, allocate(discount, terms, lines, bases));
	}

	/** Tiền giảm chưa làm tròn trên giá trị {@code base}, trong khoảng [0, base]. */
	static double rawDiscount(Terms terms, double base) {
		if (terms.type() == null || base <= 0 || terms.value() <= 0) {
			return 0;
		}
		double amount = switch (terms.type()) {
		case PERCENT -> base * terms.value() / 100;
		case PRICE -> terms.value();
		case FIXED_PRICE -> 0;
		};
		if (terms.type() == DiscountType.PERCENT && terms.maxDiscount() != null) {
			amount = Math.min(amount, terms.maxDiscount());
		}
		return Math.max(0, Math.min(amount, base));
	}

	/** Dòng được voucher giảm. */
	static boolean eligible(Terms terms, Line line) {
		return !terms.excludeDiscountedItems() || !line.discounted();
	}

	/**
	 * Giá trị từng dòng mà voucher tính trên đó: thành tiền, trừ phần khuyến mãi hoá đơn chia cho dòng (nếu dùng
	 * chung), chia theo tỉ lệ thành tiền như {@link BillProration}.
	 */
	static double[] lineBases(List<Line> lines, OrderPromotion orderPromotion) {
		double[] bases = new double[lines.size()];
		for (int i = 0; i < lines.size(); i++) {
			bases[i] = Math.max(0, lines.get(i).lineTotal());
		}
		if (orderPromotion == null || orderPromotion.amount() <= 0) {
			return bases;
		}
		double promotionBase = 0;
		for (int i = 0; i < lines.size(); i++) {
			if (inPromotion(orderPromotion, lines.get(i))) {
				promotionBase += bases[i];
			}
		}
		double ratio = BillProration.payRatio(promotionBase, promotionBase - orderPromotion.amount());
		for (int i = 0; i < lines.size(); i++) {
			if (inPromotion(orderPromotion, lines.get(i))) {
				bases[i] = bases[i] * ratio;
			}
		}
		return bases;
	}

	private static boolean inPromotion(OrderPromotion orderPromotion, Line line) {
		return !orderPromotion.excludeDiscountedItems() || !line.discounted();
	}

	/**
	 * Chia {@code discount} (đồng chẵn) cho các dòng được giảm theo tỉ lệ giá trị dòng: mỗi dòng phần nguyên của phần
	 * tỉ lệ, phần lẻ còn lại dồn vào dòng lớn nhất (không quá phần nguyên giá trị dòng, thừa thì sang dòng lớn kế
	 * tiếp).
	 */
	static List<Double> allocate(double discount, Terms terms, List<Line> lines, double[] bases) {
		int size = lines.size();
		long total = Math.round(discount);
		long[] shares = new long[size];
		double base = 0;
		List<Integer> eligible = new ArrayList<>();
		for (int i = 0; i < size; i++) {
			if (eligible(terms, lines.get(i)) && bases[i] > 0) {
				eligible.add(i);
				base += bases[i];
			}
		}
		long allocated = 0;
		for (int i : eligible) {
			long share = (long) Math.floor(total * bases[i] / base + EPSILON);
			shares[i] = Math.min(share, whole(bases[i]));
			allocated += shares[i];
		}
		long remainder = total - allocated;
		// Phần lẻ: dòng lớn nhất trước (bằng nhau thì dòng đứng trước).
		List<Integer> bySize = new ArrayList<>(eligible);
		bySize.sort(Comparator.<Integer>comparingDouble(i -> -bases[i]).thenComparingInt(i -> i));
		for (int i : bySize) {
			if (remainder <= 0) {
				break;
			}
			long room = whole(bases[i]) - shares[i];
			long add = Math.min(room, remainder);
			shares[i] += add;
			remainder -= add;
		}
		if (remainder > 0 && !bySize.isEmpty()) {
			// Không xảy ra khi discount không vượt tổng phần nguyên các dòng; giữ tổng đúng cho chắc.
			shares[bySize.get(0)] += remainder;
		}
		List<Double> result = new ArrayList<>(size);
		for (long share : shares) {
			result.add((double) share);
		}
		return List.copyOf(result);
	}

	/** Phần nguyên (đồng) của một giá trị tiền, có sai số cho số thực. */
	private static long whole(double amount) {
		return (long) Math.floor(amount + EPSILON);
	}
}
