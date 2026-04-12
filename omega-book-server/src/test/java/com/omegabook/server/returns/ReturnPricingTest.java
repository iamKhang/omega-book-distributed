package com.omegabook.server.returns;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ReturnPricingTest {

	@Test
	void orderPromotionIsSpreadOverLinesByValue() {
		// 2 sách (170.000đ sau giảm giá sản phẩm) + 1 bút (20.000đ), khuyến mãi hóa đơn 20.000đ.
		double ratio = ReturnPricing.payRatio(190_000, 170_000);
		double book = ReturnPricing.netLineTotal(170_000, ratio);
		double pen = ReturnPricing.netLineTotal(20_000, ratio);

		assertThat(book + pen).isCloseTo(170_000, org.assertj.core.data.Offset.offset(0.000_1));
		assertThat(ReturnPricing.refundAmount(pen, 1, 0, 1)).isEqualTo(17_895);
		assertThat(ReturnPricing.unitRefund(book, 2)).isEqualTo(76_053);
	}

	@Test
	void returningInSeveralTimesAddsUpExactlyToWhatWasPaid() {
		double net = 100_000.0; // 3 sản phẩm: 33.333,33đ mỗi sản phẩm
		double first = ReturnPricing.refundAmount(net, 3, 0, 1);
		double second = ReturnPricing.refundAmount(net, 3, 1, 1);
		double third = ReturnPricing.refundAmount(net, 3, 2, 1);

		assertThat(first).isEqualTo(33_333);
		assertThat(second).isEqualTo(33_334);
		assertThat(third).isEqualTo(33_333);
		assertThat(first + second + third).isEqualTo(100_000);
		assertThat(ReturnPricing.refundAmount(net, 3, 0, 3)).isEqualTo(100_000);
	}

	@Test
	void neverRefundsMoreThanPurchasedOrForEmptyLines() {
		assertThat(ReturnPricing.refundAmount(90_000, 2, 1, 5)).isEqualTo(45_000);
		assertThat(ReturnPricing.refundAmount(90_000, 0, 0, 1)).isZero();
		assertThat(ReturnPricing.refundAmount(90_000, 2, 0, 0)).isZero();
		assertThat(ReturnPricing.payRatio(0, 50_000)).isZero();
		assertThat(ReturnPricing.payRatio(50_000, 0)).isZero();
	}
}
