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
}
