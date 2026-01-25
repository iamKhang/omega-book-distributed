package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.DiscountType;
import com.omegabook.server.sales.PricingCalculator.Choice;
import com.omegabook.server.sales.PricingCalculator.Discount;

class PricingCalculatorTest {

	@Test
	void percentAndFixedDiscounts() {
		assertThat(PricingCalculator.discountAmount(DiscountType.PERCENT, 10, 75_768)).isEqualTo(7_576.8);
		assertThat(PricingCalculator.discountAmount(DiscountType.PRICE, 15_000, 75_768)).isEqualTo(15_000);
	}

	@Test
	void discountNeverExceedsTheDiscountedAmount() {
		assertThat(PricingCalculator.discountAmount(DiscountType.PRICE, 50_000, 20_000)).isEqualTo(20_000);
		assertThat(PricingCalculator.discountAmount(DiscountType.PERCENT, 150, 20_000)).isEqualTo(20_000);
		assertThat(PricingCalculator.discountAmount(DiscountType.PRICE, -5, 20_000)).isZero();
		assertThat(PricingCalculator.discountAmount(DiscountType.PRICE, 5_000, 0)).isZero();
	}

	@Test
	void bestUnitDiscountPicksLargestAmount() {
		List<Discount> discounts = List.of(new Discount(DiscountType.PERCENT, 10), new Discount(DiscountType.PRICE, 15_000));
		assertThat(PricingCalculator.bestUnitDiscount(100_000, discounts)).isEqualTo(15_000);
		assertThat(PricingCalculator.bestUnitDiscount(200_000, discounts)).isEqualTo(20_000);
		assertThat(PricingCalculator.bestUnitDiscount(100_000, List.of())).isZero();
	}

	@Test
	void lineTotalFollowsLegacyFormula() {
		PricingCalculator.Line line = PricingCalculator.priceLine(100_000, 3, 15_000);
		assertThat(line.grossAmount()).isEqualTo(300_000);
		assertThat(line.discountAmount()).isEqualTo(45_000);
		assertThat(line.lineTotal()).isEqualTo(255_000);
	}

	@Test
	void bestChoiceIgnoresZeroAndKeepsFirstOnTie() {
		assertThat(PricingCalculator.best(List.of(new Choice<>("A", 0.0)))).isEmpty();
		assertThat(PricingCalculator.best(List.of(new Choice<>("A", 5.0), new Choice<>("B", 9.0), new Choice<>("C", 9.0))))
				.get().extracting(Choice::promotion).isEqualTo("B");
	}
}
