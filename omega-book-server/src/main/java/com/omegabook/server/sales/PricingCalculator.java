package com.omegabook.server.sales;

import java.util.List;
import java.util.Optional;

import com.omegabook.common.enums.DiscountType;

/**
 * Công thức tính tiền thuần (không truy cập CSDL) - dễ kiểm thử.
 * <p>
 * Giữ cách tính của hệ thống cũ:
 * <ul>
 * <li>Mỗi sản phẩm được giảm theo khuyến mãi sản phẩm TỐT NHẤT, tính trên 1 sản phẩm
 * (phần trăm của giá bán hoặc số tiền cố định), rồi nhân với số lượng.</li>
 * <li>Khuyến mãi hóa đơn tính trên tổng tiền các dòng (sau giảm giá sản phẩm).</li>
 * </ul>
 * Khác hệ thống cũ: số tiền giảm không bao giờ vượt quá số tiền được giảm
 * (hệ thống cũ có thể ra giá âm khi khuyến mãi cố định lớn hơn giá).
 */
public final class PricingCalculator {

	private PricingCalculator() {
	}

	/** Số tiền giảm của một khuyến mãi trên {@code base}, giới hạn trong [0, base]. */
	public static double discountAmount(DiscountType type, double value, double base) {
		if (base <= 0 || value <= 0 || type == null) {
			return 0;
		}
		double amount = type == DiscountType.PERCENT ? base * value / 100 : value;
		return Math.min(amount, base);
	}

	/** Số tiền giảm tốt nhất cho MỘT sản phẩm có giá {@code unitPrice}. */
	public static double bestUnitDiscount(double unitPrice, List<Discount> productDiscounts) {
		double best = 0;
		for (Discount discount : productDiscounts) {
			best = Math.max(best, discountAmount(discount.type(), discount.value(), unitPrice));
		}
		return best;
	}

	public static Line priceLine(double unitPrice, int quantity, double unitDiscount) {
		double gross = unitPrice * quantity;
		double discount = unitDiscount * quantity;
		return new Line(unitPrice, quantity, unitDiscount, gross, discount, gross - discount);
	}

	/**
	 * Chọn khuyến mãi hóa đơn giảm được nhiều nhất (bằng nhau thì lấy cái đứng trước).
	 * Không chọn khuyến mãi giảm 0 đồng.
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

	public record Discount(DiscountType type, double value) {
	}

	public record Line(double unitPrice, int quantity, double unitDiscount, double grossAmount,
			double discountAmount, double lineTotal) {
	}

	public record Choice<T>(T promotion, double amount) {
	}
}
