package com.omegabook.server.sales;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import com.omegabook.common.enums.DiscountType;
import com.omegabook.server.vouchers.VoucherCalculator;

/**
 * Công thức tính tiền thuần (không truy cập CSDL) - dễ kiểm thử.
 * <ul>
 * <li>Mỗi sản phẩm được giảm theo khuyến mãi sản phẩm TỐT NHẤT, tính trên 1 sản phẩm (phần trăm giá bán, số tiền
 * cố định, hoặc đồng giá), rồi nhân với số lượng.</li>
 * <li>Khuyến mãi hoá đơn tính trên tổng tiền các dòng sau giảm giá sản phẩm; chương trình "không áp dụng cho hàng
 * đang giảm giá" bỏ các dòng đó ra khỏi cả đơn tối thiểu lẫn phần được giảm.</li>
 * <li>Voucher (giai đoạn 10) tính sau cùng ({@link #withVoucher}): đợt không dùng chung thì voucher thay khuyến mãi
 * hoá đơn; đợt dùng chung thì voucher tính trên phần còn lại sau khuyến mãi hoá đơn.</li>
 * </ul>
 * Khác hệ thống cũ: số tiền giảm không bao giờ vượt quá số tiền được giảm (hệ thống cũ có thể ra giá âm khi
 * khuyến mãi cố định lớn hơn giá).
 */
public final class PricingCalculator {

	/** Sai số khi so sánh tiền (số thực). */
	static final double EPSILON = 0.000_1;

	private PricingCalculator() {
	}

	/**
	 * Số tiền giảm trên MỘT sản phẩm giá {@code unitPrice}, trong khoảng [0, giá]. Đồng giá: giảm phần giá vượt mức
	 * đồng giá; sản phẩm rẻ hơn mức đồng giá giữ nguyên giá.
	 */
	public static double unitDiscount(DiscountType type, double value, double unitPrice) {
		if (type == null || unitPrice <= 0 || value <= 0) {
			return 0;
		}
		double amount = switch (type) {
		case PERCENT -> unitPrice * value / 100;
		case PRICE -> value;
		case FIXED_PRICE -> unitPrice - value;
		};
		return clamp(amount, unitPrice);
	}

	/**
	 * Số tiền giảm của khuyến mãi hoá đơn trên giá trị {@code base}, trong khoảng [0, base].
	 *
	 * @param maxDiscount giảm tối đa (chỉ có nghĩa với kiểu %), {@code null} = không giới hạn
	 */
	public static double orderDiscount(DiscountType type, double value, Double maxDiscount, double base) {
		if (type == null || base <= 0 || value <= 0) {
			return 0;
		}
		double amount = switch (type) {
		case PERCENT -> base * value / 100;
		case PRICE -> value;
		case FIXED_PRICE -> 0;
		};
		if (maxDiscount != null) {
			amount = Math.min(amount, maxDiscount);
		}
		return clamp(amount, base);
	}

	/**
	 * Khuyến mãi sản phẩm giảm nhiều nhất cho một sản phẩm giá {@code unitPrice} (bằng nhau thì lấy cái đứng
	 * trước). Không chọn chương trình giảm 0 đồng.
	 */
	public static <T> Optional<Choice<T>> bestUnitDiscount(double unitPrice, List<Offer<T>> offers) {
		List<Choice<T>> choices = offers.stream()
				.map(offer -> new Choice<>(offer.promotion(), unitDiscount(offer.type(), offer.value(), unitPrice)))
				.toList();
		return best(choices);
	}

	public static Line priceLine(double unitPrice, int quantity, double unitDiscount) {
		double gross = unitPrice * quantity;
		double discount = unitDiscount * quantity;
		return new Line(unitPrice, quantity, unitDiscount, gross, discount, gross - discount);
	}

	/**
	 * Giá trị đơn mà khuyến mãi hoá đơn xét (đơn tối thiểu) và giảm trên đó.
	 *
	 * @param excludeDiscountedItems bỏ các dòng đang được giảm giá sản phẩm
	 */
	public static double orderBase(List<Line> lines, boolean excludeDiscountedItems) {
		return lines.stream().filter(line -> !excludeDiscountedItems || !line.discounted())
				.mapToDouble(Line::lineTotal).sum();
	}

	/**
	 * Xét các khuyến mãi hoá đơn khách được hưởng (đã lọc theo cửa hàng, ngày, đối tượng khách) trên các dòng của
	 * đơn: chương trình đủ đơn tối thiểu và giảm được tiền thì vào {@link OrderEvaluation#eligible()}; chương trình
	 * còn thiếu giá trị đơn thì vào {@link OrderEvaluation#hints()} (thiếu ít nhất trước).
	 */
	public static <T> OrderEvaluation<T> evaluateOrder(List<Line> lines, List<OrderOffer<T>> offers) {
		List<Choice<T>> eligible = new ArrayList<>();
		List<Hint<T>> hints = new ArrayList<>();
		for (OrderOffer<T> offer : offers) {
			double base = orderBase(lines, offer.excludeDiscountedItems());
			if (base + EPSILON >= offer.minSubtotal()) {
				double amount = orderDiscount(offer.type(), offer.value(), offer.maxDiscount(), base);
				if (amount > 0) {
					eligible.add(new Choice<>(offer.promotion(), amount));
				}
			} else {
				double atMinimum = orderDiscount(offer.type(), offer.value(), offer.maxDiscount(),
						offer.minSubtotal());
				hints.add(new Hint<>(offer.promotion(), offer.minSubtotal() - base, atMinimum));
			}
		}
		hints.sort(Comparator.comparingDouble(Hint::missingAmount));
		return new OrderEvaluation<>(eligible, hints);
	}

	/**
	 * Chọn khuyến mãi giảm được nhiều nhất (bằng nhau thì lấy cái đứng trước). Không chọn khuyến mãi giảm 0 đồng.
	 */
	public static <T> Optional<Choice<T>> best(List<Choice<T>> choices) {
		Choice<T> best = null;
		for (Choice<T> choice : choices) {
			if (choice.amount() > 0 && (best == null || choice.amount() > best.amount())) {
				best = choice;
			}
		}
		return Optional.ofNullable(best);
	}

	/**
	 * Tính voucher trên giỏ hàng sau khuyến mãi sản phẩm và khuyến mãi hoá đơn (docs/nghiep-vu-voucher.md mục 3.4).
	 * <ul>
	 * <li>Đợt dùng chung với khuyến mãi hoá đơn: giữ khuyến mãi hoá đơn đã chọn, voucher tính trên phần còn lại của các
	 * dòng được giảm.</li>
	 * <li>Đợt không dùng chung: hoá đơn không có khuyến mãi hoá đơn, voucher tính trên thành tiền các dòng được giảm.
	 * Khuyến mãi hoá đơn tốt nhất khách được hưởng mà giảm nhiều hơn voucher thì trả về để gợi ý bỏ mã.</li>
	 * </ul>
	 *
	 * @param selected                   khuyến mãi hoá đơn đã chọn (tự chọn hoặc thu ngân chọn), {@code null} nếu không có
	 * @param selectedExcludesDiscounted khuyến mãi hoá đơn đó không chia cho dòng đang giảm giá sản phẩm
	 * @param eligible                   các khuyến mãi hoá đơn khách được hưởng với giỏ hàng này
	 */
	public static <T> VoucherPricing<T> withVoucher(List<Line> lines, VoucherCalculator.Terms terms, Choice<T> selected,
			boolean selectedExcludesDiscounted, List<Choice<T>> eligible) {
		List<VoucherCalculator.Line> voucherLines = lines.stream()
				.map(line -> new VoucherCalculator.Line(line.lineTotal(), line.discounted())).toList();
		if (terms.combineWithOrderPromotion()) {
			VoucherCalculator.OrderPromotion orderPromotion = selected == null ? null
					: new VoucherCalculator.OrderPromotion(selected.amount(), selectedExcludesDiscounted);
			return new VoucherPricing<>(selected, VoucherCalculator.evaluate(terms, voucherLines, orderPromotion), null);
		}
		VoucherCalculator.Evaluation evaluation = VoucherCalculator.evaluate(terms, voucherLines, null);
		Choice<T> best = best(eligible).orElse(null);
		Choice<T> better = best != null && evaluation.applicable() && best.amount() > evaluation.discount() + EPSILON
				? best
				: null;
		return new VoucherPricing<>(null, evaluation, better);
	}

	private static double clamp(double amount, double max) {
		return Math.max(0, Math.min(amount, max));
	}

	/** Một khuyến mãi sản phẩm áp dụng được cho sản phẩm. */
	public record Offer<T>(T promotion, DiscountType type, double value) {
	}

	/** Một khuyến mãi hoá đơn khách được hưởng (chưa xét giá trị đơn). */
	public record OrderOffer<T>(T promotion, DiscountType type, double value, Double maxDiscount, double minSubtotal,
			boolean excludeDiscountedItems) {
	}

	public record Line(double unitPrice, int quantity, double unitDiscount, double grossAmount,
			double discountAmount, double lineTotal) {

		/** Dòng đang được giảm giá sản phẩm. */
		public boolean discounted() {
			return unitDiscount > 0;
		}
	}

	public record Choice<T>(T promotion, double amount) {
	}

	/**
	 * @param missingAmount  số tiền còn thiếu để đạt đơn tối thiểu
	 * @param discountAmount số tiền giảm khi đơn vừa đạt mức tối thiểu
	 */
	public record Hint<T>(T promotion, double missingAmount, double discountAmount) {
	}

	public record OrderEvaluation<T>(List<Choice<T>> eligible, List<Hint<T>> hints) {
	}

	/**
	 * Kết quả tính voucher.
	 *
	 * @param appliedPromotion khuyến mãi hoá đơn còn áp dụng ({@code null} khi voucher thay khuyến mãi hoá đơn)
	 * @param evaluation       tiền giảm của voucher, phần của từng dòng; hoặc lí do không áp dụng được (đơn tối thiểu,
	 *                         không có hàng được giảm)
	 * @param betterPromotion  khuyến mãi hoá đơn giảm nhiều hơn voucher (chỉ khi đợt không dùng chung)
	 */
	public record VoucherPricing<T>(Choice<T> appliedPromotion, VoucherCalculator.Evaluation evaluation,
			Choice<T> betterPromotion) {

		/** Tổng tiền giảm của khuyến mãi hoá đơn và voucher. */
		public double totalDiscount() {
			return (appliedPromotion == null ? 0 : appliedPromotion.amount()) + evaluation.discount();
		}
	}
}
