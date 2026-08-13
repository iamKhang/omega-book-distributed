package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.DiscountType;
import com.omegabook.server.sales.PricingCalculator.Choice;
import com.omegabook.server.sales.PricingCalculator.Line;
import com.omegabook.server.sales.PricingCalculator.Offer;
import com.omegabook.server.sales.PricingCalculator.OrderEvaluation;
import com.omegabook.server.sales.PricingCalculator.OrderOffer;
import com.omegabook.server.sales.PricingCalculator.VoucherPricing;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.server.vouchers.VoucherCalculator.Terms;

class PricingCalculatorTest {

	@Test
	void percentAndFixedDiscounts() {
		assertThat(PricingCalculator.unitDiscount(DiscountType.PERCENT, 10, 75_768)).isEqualTo(7_576.8);
		assertThat(PricingCalculator.unitDiscount(DiscountType.PRICE, 15_000, 75_768)).isEqualTo(15_000);
	}

	@Test
	void fixedPriceSellsAtThatPriceButNeverRaisesIt() {
		assertThat(PricingCalculator.unitDiscount(DiscountType.FIXED_PRICE, 20_000, 75_000)).isEqualTo(55_000);
		assertThat(PricingCalculator.unitDiscount(DiscountType.FIXED_PRICE, 20_000, 20_000)).isZero();
		assertThat(PricingCalculator.unitDiscount(DiscountType.FIXED_PRICE, 20_000, 15_000)).isZero();
	}

	@Test
	void discountNeverExceedsTheDiscountedAmount() {
		assertThat(PricingCalculator.unitDiscount(DiscountType.PRICE, 50_000, 20_000)).isEqualTo(20_000);
		assertThat(PricingCalculator.unitDiscount(DiscountType.PERCENT, 150, 20_000)).isEqualTo(20_000);
		assertThat(PricingCalculator.unitDiscount(DiscountType.PRICE, -5, 20_000)).isZero();
		assertThat(PricingCalculator.unitDiscount(DiscountType.PRICE, 5_000, 0)).isZero();
		assertThat(PricingCalculator.orderDiscount(DiscountType.PRICE, 50_000, null, 20_000)).isEqualTo(20_000);
	}

	@Test
	void orderPercentDiscountIsCapped() {
		assertThat(PricingCalculator.orderDiscount(DiscountType.PERCENT, 10, 30_000.0, 500_000)).isEqualTo(30_000);
		assertThat(PricingCalculator.orderDiscount(DiscountType.PERCENT, 10, 30_000.0, 200_000)).isEqualTo(20_000);
		assertThat(PricingCalculator.orderDiscount(DiscountType.PERCENT, 10, null, 500_000)).isEqualTo(50_000);
		assertThat(PricingCalculator.orderDiscount(DiscountType.FIXED_PRICE, 10_000, null, 500_000)).isZero();
	}

	@Test
	void bestUnitDiscountPicksLargestAmountAndKeepsThePromotion() {
		List<Offer<String>> offers = List.of(new Offer<>("A", DiscountType.PERCENT, 10),
				new Offer<>("B", DiscountType.PRICE, 15_000));
		assertThat(PricingCalculator.bestUnitDiscount(100_000, offers)).contains(new Choice<>("B", 15_000.0));
		assertThat(PricingCalculator.bestUnitDiscount(200_000, offers)).contains(new Choice<>("A", 20_000.0));
		assertThat(PricingCalculator.bestUnitDiscount(100_000, List.<Offer<String>>of())).isEmpty();
		assertThat(PricingCalculator.bestUnitDiscount(15_000,
				List.of(new Offer<>("C", DiscountType.FIXED_PRICE, 20_000)))).isEmpty();
	}

	@Test
	void lineTotalFollowsLegacyFormula() {
		Line line = PricingCalculator.priceLine(100_000, 3, 15_000);
		assertThat(line.grossAmount()).isEqualTo(300_000);
		assertThat(line.discountAmount()).isEqualTo(45_000);
		assertThat(line.lineTotal()).isEqualTo(255_000);
		assertThat(line.discounted()).isTrue();
		assertThat(PricingCalculator.priceLine(100_000, 1, 0).discounted()).isFalse();
	}

	@Test
	void orderBaseCanLeaveOutDiscountedLines() {
		List<Line> lines = List.of(PricingCalculator.priceLine(100_000, 2, 20_000),
				PricingCalculator.priceLine(50_000, 1, 0));
		assertThat(PricingCalculator.orderBase(lines, false)).isEqualTo(210_000);
		assertThat(PricingCalculator.orderBase(lines, true)).isEqualTo(50_000);
	}

	@Test
	void orderEvaluationSplitsEligiblePromotionsAndHints() {
		List<Line> lines = List.of(PricingCalculator.priceLine(100_000, 2, 20_000),
				PricingCalculator.priceLine(50_000, 1, 0));
		List<OrderOffer<String>> offers = List.of(
				new OrderOffer<>("ALL", DiscountType.PERCENT, 10, 15_000.0, 200_000, false),
				new OrderOffer<>("EXCLUDE", DiscountType.PRICE, 10_000, null, 100_000, true),
				new OrderOffer<>("BIG", DiscountType.PRICE, 50_000, null, 500_000, false),
				new OrderOffer<>("NEAR", DiscountType.PRICE, 30_000, null, 255_000, false));

		OrderEvaluation<String> evaluation = PricingCalculator.evaluateOrder(lines, offers);

		assertThat(evaluation.eligible()).containsExactly(new Choice<>("ALL", 15_000.0));
		assertThat(evaluation.hints()).extracting(PricingCalculator.Hint::promotion)
				.containsExactly("NEAR", "EXCLUDE", "BIG");
		assertThat(evaluation.hints().get(0).missingAmount()).isEqualTo(45_000);
		assertThat(evaluation.hints().get(0).discountAmount()).isEqualTo(30_000);
		assertThat(evaluation.hints().get(1).missingAmount()).isEqualTo(50_000);
	}

	@Test
	void bestChoiceIgnoresZeroAndKeepsFirstOnTie() {
		assertThat(PricingCalculator.best(List.of(new Choice<>("A", 0.0)))).isEmpty();
		assertThat(PricingCalculator.best(List.of(new Choice<>("A", 5.0), new Choice<>("B", 9.0), new Choice<>("C", 9.0))))
				.get().extracting(Choice::promotion).isEqualTo("B");
	}

	// ------------------------------------------------------------------ voucher

	/** 2 sách giảm giá sản phẩm (170.000đ) và 1 bút (20.000đ). */
	private static final List<Line> CART = List.of(PricingCalculator.priceLine(100_000, 2, 15_000),
			PricingCalculator.priceLine(20_000, 1, 0));

	private static Terms voucher(DiscountType type, double value, Double max, double minSubtotal, boolean exclude,
			boolean combine) {
		return new Terms(type, value, max, minSubtotal, exclude, combine);
	}

	@Test
	void voucherReplacesTheOrderPromotionAndSuggestsABetterOne() {
		Choice<String> promotion = new Choice<>("KM-50K", 50_000);
		VoucherPricing<String> pricing = PricingCalculator.withVoucher(CART,
				voucher(DiscountType.PRICE, 30_000, null, 0, false, false), promotion, false, List.of(promotion));
		assertThat(pricing.appliedPromotion()).isNull();
		assertThat(pricing.evaluation().discount()).isEqualTo(30_000);
		assertThat(pricing.evaluation().shares()).containsExactly(26_843.0, 3_157.0);
		assertThat(pricing.totalDiscount()).isEqualTo(30_000);
		assertThat(pricing.betterPromotion()).isEqualTo(promotion);

		VoucherPricing<String> big = PricingCalculator.withVoucher(CART,
				voucher(DiscountType.PRICE, 60_000, null, 0, false, false), promotion, false, List.of(promotion));
		assertThat(big.betterPromotion()).isNull();
	}

	@Test
	void combinableVoucherIsComputedOnWhatTheOrderPromotionLeaves() {
		Choice<String> promotion = new Choice<>("KM-19K", 19_000);
		// Sau KM hoá đơn 19.000đ: sách 153.000đ, bút 18.000đ. 10% = 17.100đ, tối đa 15.000đ.
		VoucherPricing<String> pricing = PricingCalculator.withVoucher(CART,
				voucher(DiscountType.PERCENT, 10, 15_000.0, 0, false, true), promotion, false, List.of(promotion));
		assertThat(pricing.appliedPromotion()).isEqualTo(promotion);
		assertThat(pricing.evaluation().base()).isCloseTo(171_000, org.assertj.core.api.Assertions.within(1e-6));
		assertThat(pricing.evaluation().discount()).isEqualTo(15_000);
		assertThat(pricing.evaluation().shares()).containsExactly(13_422.0, 1_578.0);
		assertThat(pricing.totalDiscount()).isEqualTo(34_000);
		assertThat(pricing.betterPromotion()).isNull();
	}

	@Test
	void percentVoucherIsRoundedToWholeDong() {
		List<Line> cart = List.of(PricingCalculator.priceLine(33_333, 1, 0), PricingCalculator.priceLine(11_111, 1, 0));
		VoucherPricing<String> pricing = PricingCalculator.withVoucher(cart,
				voucher(DiscountType.PERCENT, 15, null, 0, false, false), null, false, List.of());
		// 15% của 44.444 = 6.666,6 -> 6.667đ; phần lẻ dồn vào dòng lớn nhất.
		assertThat(pricing.evaluation().discount()).isEqualTo(6_667);
		assertThat(pricing.evaluation().shares()).containsExactly(5_001.0, 1_666.0);
	}

	@Test
	void voucherExcludingDiscountedItemsOnlyCountsOtherLines() {
		VoucherPricing<String> pricing = PricingCalculator.withVoucher(CART,
				voucher(DiscountType.PRICE, 50_000, null, 0, true, false), null, false, List.of());
		// Chỉ bút (20.000đ) được giảm: giảm tối đa bằng giá trị bút.
		assertThat(pricing.evaluation().base()).isEqualTo(20_000);
		assertThat(pricing.evaluation().discount()).isEqualTo(20_000);
		assertThat(pricing.evaluation().shares()).containsExactly(0.0, 20_000.0);

		VoucherPricing<String> short_ = PricingCalculator.withVoucher(CART,
				voucher(DiscountType.PRICE, 5_000, null, 50_000, true, false), null, false, List.of());
		assertThat(short_.evaluation().reason()).isEqualTo(VoucherRejectReason.MIN_SUBTOTAL);
		assertThat(short_.evaluation().shortfall()).isEqualTo(30_000);

		VoucherPricing<String> none = PricingCalculator.withVoucher(List.of(CART.get(0)),
				voucher(DiscountType.PRICE, 5_000, null, 0, true, false), null, false, List.of());
		assertThat(none.evaluation().reason()).isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
	}
}
