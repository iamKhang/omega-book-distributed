package com.omegabook.server.vouchers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.data.Offset.offset;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.server.vouchers.VoucherCalculator.Evaluation;
import com.omegabook.server.vouchers.VoucherCalculator.Line;
import com.omegabook.server.vouchers.VoucherCalculator.OrderPromotion;
import com.omegabook.server.vouchers.VoucherCalculator.Terms;

class VoucherCalculatorTest {

	private static Terms price(double value, double minSubtotal) {
		return new Terms(DiscountType.PRICE, value, null, minSubtotal, false, false);
	}

	private static Terms percent(double value, Double max) {
		return new Terms(DiscountType.PERCENT, value, max, 0, false, false);
	}

	private static Line line(double total) {
		return new Line(total, false);
	}

	private static Line discounted(double total) {
		return new Line(total, true);
	}

	private static double sum(List<Double> shares) {
		return shares.stream().mapToDouble(Double::doubleValue).sum();
	}

	// ---------------------------------------------------------------- mức giảm

	@Test
	void priceVoucherTakesItsValue() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(50_000, 0), List.of(line(120_000), line(80_000)),
				null);
		assertThat(evaluation.applicable()).isTrue();
		assertThat(evaluation.base()).isEqualTo(200_000);
		assertThat(evaluation.discount()).isEqualTo(50_000);
		assertThat(evaluation.shares()).containsExactly(30_000.0, 20_000.0);
		assertThat(evaluation.shortfall()).isZero();
	}

	@Test
	void priceVoucherNeverExceedsTheBill() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(100_000, 0), List.of(line(30_000), line(25_000)),
				null);
		assertThat(evaluation.discount()).isEqualTo(55_000);
		assertThat(evaluation.shares()).containsExactly(30_000.0, 25_000.0);
	}

	@Test
	void percentVoucherIsCappedByMaxDiscount() {
		Evaluation uncapped = VoucherCalculator.evaluate(percent(10, 50_000.0), List.of(line(300_000)), null);
		assertThat(uncapped.discount()).isEqualTo(30_000);
		Evaluation capped = VoucherCalculator.evaluate(percent(20, 50_000.0), List.of(line(300_000)), null);
		assertThat(capped.discount()).isEqualTo(50_000);
		Evaluation noCap = VoucherCalculator.evaluate(percent(20, null), List.of(line(300_000)), null);
		assertThat(noCap.discount()).isEqualTo(60_000);
	}

	@Test
	void hundredPercentMakesTheEligibleLinesFree() {
		Evaluation evaluation = VoucherCalculator.evaluate(percent(100, null), List.of(line(75_768.4), line(1_000)),
				null);
		// Không vượt tổng phần nguyên các dòng: 75.768 + 1.000.
		assertThat(evaluation.discount()).isEqualTo(76_768);
		assertThat(evaluation.shares()).containsExactly(75_768.0, 1_000.0);
	}

	@Test
	void discountIsRoundedToWholeDong() {
		// 7% của 12.345 = 864,15 → 864.
		assertThat(VoucherCalculator.evaluate(percent(7, null), List.of(line(12_345)), null).discount())
				.isEqualTo(864);
		// 5% của 12.350 = 617,5 → 618 (làm tròn nửa lên).
		assertThat(VoucherCalculator.evaluate(percent(5, null), List.of(line(12_350)), null).discount())
				.isEqualTo(618);
	}

	@Test
	void rawDiscountStaysWithinBase() {
		assertThat(VoucherCalculator.rawDiscount(price(50_000, 0), 20_000)).isEqualTo(20_000);
		assertThat(VoucherCalculator.rawDiscount(percent(150, null), 20_000)).isEqualTo(20_000);
		assertThat(VoucherCalculator.rawDiscount(price(-5, 0), 20_000)).isZero();
		assertThat(VoucherCalculator.rawDiscount(price(5_000, 0), 0)).isZero();
		assertThat(VoucherCalculator.rawDiscount(new Terms(DiscountType.FIXED_PRICE, 5_000, null, 0, false, false),
				20_000)).isZero();
		assertThat(VoucherCalculator.rawDiscount(new Terms(null, 5_000, null, 0, false, false), 20_000)).isZero();
	}

	// ---------------------------------------------------------------- đơn tối thiểu, dòng được giảm

	@Test
	void minimumSubtotalReportsTheShortfall() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(20_000, 200_000), List.of(line(150_000)), null);
		assertThat(evaluation.applicable()).isFalse();
		assertThat(evaluation.reason()).isEqualTo(VoucherRejectReason.MIN_SUBTOTAL);
		assertThat(evaluation.base()).isEqualTo(150_000);
		assertThat(evaluation.shortfall()).isEqualTo(50_000);
		assertThat(evaluation.discount()).isZero();
		assertThat(evaluation.shares()).containsExactly(0.0);
	}

	@Test
	void minimumSubtotalIsInclusive() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(20_000, 200_000), List.of(line(200_000)), null);
		assertThat(evaluation.applicable()).isTrue();
		assertThat(evaluation.discount()).isEqualTo(20_000);
	}

	@Test
	void excludedDiscountedItemsDoNotCountNorReceiveShares() {
		Terms terms = new Terms(DiscountType.PERCENT, 10, null, 100_000, true, false);
		List<Line> lines = List.of(discounted(200_000), line(80_000), line(40_000));
		Evaluation evaluation = VoucherCalculator.evaluate(terms, lines, null);
		// Chỉ tính 2 dòng không giảm giá: 120.000, đã đạt đơn tối thiểu 100.000.
		assertThat(evaluation.base()).isEqualTo(120_000);
		assertThat(evaluation.discount()).isEqualTo(12_000);
		assertThat(evaluation.shares()).containsExactly(0.0, 8_000.0, 4_000.0);

		Terms strict = new Terms(DiscountType.PERCENT, 10, null, 150_000, true, false);
		Evaluation notEnough = VoucherCalculator.evaluate(strict, lines, null);
		assertThat(notEnough.reason()).isEqualTo(VoucherRejectReason.MIN_SUBTOTAL);
		assertThat(notEnough.shortfall()).isEqualTo(30_000);
	}

	@Test
	void nothingEligibleWhenEveryLineIsDiscounted() {
		Terms terms = new Terms(DiscountType.PRICE, 10_000, null, 0, true, false);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, List.of(discounted(50_000), discounted(10_000)),
				null);
		assertThat(evaluation.reason()).isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
		assertThat(evaluation.discount()).isZero();
		assertThat(evaluation.shares()).containsExactly(0.0, 0.0);
	}

	@Test
	void nothingEligibleForAnEmptyOrFreeCart() {
		assertThat(VoucherCalculator.evaluate(price(10_000, 0), List.of(), null).reason())
				.isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
		assertThat(VoucherCalculator.evaluate(price(10_000, 0), List.of(line(0)), null).reason())
				.isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
		// Dòng dưới 1 đồng: không có đồng chẵn nào để giảm.
		assertThat(VoucherCalculator.evaluate(price(10_000, 0), List.of(line(0.4)), null).reason())
				.isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
	}

	@Test
	void negativeLineTotalsCountAsZero() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(10_000, 0), List.of(line(-5_000), line(30_000)),
				null);
		assertThat(evaluation.base()).isEqualTo(30_000);
		assertThat(evaluation.shares()).containsExactly(0.0, 10_000.0);
	}

	// ---------------------------------------------------------------- khuyến mãi hoá đơn

	@Test
	void replacingVoucherIgnoresTheOrderPromotion() {
		Terms terms = percent(10, null);
		OrderPromotion promotion = new OrderPromotion(50_000, false);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, List.of(line(200_000), line(100_000)), promotion);
		assertThat(evaluation.base()).isEqualTo(300_000);
		assertThat(evaluation.discount()).isEqualTo(30_000);
	}

	@Test
	void combinedVoucherIsComputedOnWhatRemains() {
		Terms terms = new Terms(DiscountType.PERCENT, 10, null, 0, false, true);
		OrderPromotion promotion = new OrderPromotion(60_000, false);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, List.of(line(200_000), line(100_000)), promotion);
		// Còn lại 240.000, chia theo tỉ lệ: 160.000 và 80.000.
		assertThat(evaluation.base()).isCloseTo(240_000, offset(0.001));
		assertThat(evaluation.discount()).isEqualTo(24_000);
		assertThat(evaluation.shares()).containsExactly(16_000.0, 8_000.0);
	}

	@Test
	void combinedVoucherMinimumSubtotalUsesTheRemainder() {
		Terms terms = new Terms(DiscountType.PRICE, 20_000, null, 250_000, false, true);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, List.of(line(300_000)),
				new OrderPromotion(60_000, false));
		assertThat(evaluation.reason()).isEqualTo(VoucherRejectReason.MIN_SUBTOTAL);
		assertThat(evaluation.shortfall()).isCloseTo(10_000, offset(0.001));
	}

	@Test
	void orderPromotionExcludingDiscountedItemsOnlyReducesTheOtherLines() {
		Terms terms = new Terms(DiscountType.PRICE, 30_000, null, 0, false, true);
		OrderPromotion promotion = new OrderPromotion(20_000, true);
		List<Line> lines = List.of(discounted(100_000), line(100_000));
		double[] bases = VoucherCalculator.lineBases(lines, promotion);
		assertThat(bases).containsExactly(100_000, 80_000);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, lines, promotion);
		assertThat(evaluation.base()).isEqualTo(180_000);
		// 30.000 × 100/180 = 16.666,7 → 16.666; 30.000 × 80/180 = 13.333,3 → 13.333; lẻ 1 cho dòng lớn nhất.
		assertThat(evaluation.shares()).containsExactly(16_667.0, 13_333.0);
	}

	@Test
	void orderPromotionTakingEverythingLeavesNothing() {
		Terms terms = new Terms(DiscountType.PRICE, 30_000, null, 0, false, true);
		Evaluation evaluation = VoucherCalculator.evaluate(terms, List.of(line(50_000)),
				new OrderPromotion(50_000, false));
		assertThat(evaluation.reason()).isEqualTo(VoucherRejectReason.NOTHING_ELIGIBLE);
	}

	// ---------------------------------------------------------------- chia cho các dòng

	@Test
	void remainderGoesToTheLargestLine() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(10_000, 0),
				List.of(line(10_000), line(10_000), line(30_000)), null);
		// 2.000, 2.000, 6.000: chia hết.
		assertThat(evaluation.shares()).containsExactly(2_000.0, 2_000.0, 6_000.0);

		Evaluation odd = VoucherCalculator.evaluate(price(10_000, 0), List.of(line(10_000), line(20_000), line(30_000)),
				null);
		// 1.666,7 → 1.666; 3.333,3 → 3.333; 5.000; lẻ 1 cho dòng lớn nhất (30.000).
		assertThat(odd.shares()).containsExactly(1_666.0, 3_333.0, 5_001.0);
	}

	@Test
	void tiesGiveTheRemainderToTheEarlierLine() {
		Evaluation evaluation = VoucherCalculator.evaluate(price(10_000, 0),
				List.of(line(30_000), line(30_000), line(30_000)), null);
		assertThat(evaluation.shares()).containsExactly(3_334.0, 3_333.0, 3_333.0);
	}

	@Test
	void remainderSpillsOverWhenTheLargestLineIsFull() {
		Terms terms = price(1_000, 0);
		// Dòng lớn nhất 500,9 đồng chỉ nhận tối đa 500.
		List<Line> lines = List.of(line(500.9), line(500.8), line(1.0));
		double[] bases = VoucherCalculator.lineBases(lines, null);
		List<Double> shares = VoucherCalculator.allocate(1_001, terms, lines, bases);
		assertThat(shares).containsExactly(500.0, 500.0, 1.0);
		assertThat(sum(shares)).isEqualTo(1_001);
	}

	@Test
	void sharesAreWholeDongAndNeverExceedTheLine() {
		Random random = new Random(42);
		for (int round = 0; round < 2_000; round++) {
			int count = 1 + random.nextInt(8);
			List<Line> lines = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				double total = random.nextInt(5) == 0 ? random.nextDouble() * 100
						: Math.round(random.nextDouble() * 500_000 * 100) / 100.0;
				lines.add(new Line(total, random.nextBoolean()));
			}
			boolean exclude = random.nextBoolean();
			boolean combine = random.nextBoolean();
			Terms terms = random.nextBoolean()
					? new Terms(DiscountType.PRICE, 1 + random.nextInt(400_000), null, 0, exclude, combine)
					: new Terms(DiscountType.PERCENT, 1 + random.nextInt(100),
							random.nextBoolean() ? (double) (1 + random.nextInt(200_000)) : null, 0, exclude, combine);
			OrderPromotion promotion = random.nextBoolean()
					? new OrderPromotion(random.nextInt(100_000), random.nextBoolean())
					: null;
			Evaluation evaluation = VoucherCalculator.evaluate(terms, lines, promotion);
			assertThat(evaluation.shares()).hasSize(count);
			if (!evaluation.applicable()) {
				assertThat(evaluation.discount()).isZero();
				assertThat(sum(evaluation.shares())).isZero();
				continue;
			}
			double[] bases = VoucherCalculator.lineBases(lines, combine ? promotion : null);
			assertThat(evaluation.discount()).isEqualTo(Math.rint(evaluation.discount())).isPositive();
			assertThat(sum(evaluation.shares())).isEqualTo(evaluation.discount());
			for (int i = 0; i < count; i++) {
				double share = evaluation.shares().get(i);
				assertThat(share).isEqualTo(Math.rint(share)).isGreaterThanOrEqualTo(0);
				assertThat(share).isLessThanOrEqualTo(Math.floor(bases[i] + VoucherCalculator.EPSILON));
				if (exclude && lines.get(i).discounted()) {
					assertThat(share).isZero();
				}
			}
		}
	}
}
