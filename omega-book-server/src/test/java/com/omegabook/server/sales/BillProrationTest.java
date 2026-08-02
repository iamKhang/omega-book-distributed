package com.omegabook.server.sales;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.server.sales.BillProration.Line;

class BillProrationTest {

	/** 2 sách giảm giá sản phẩm (170.000đ) và 1 bút (20.000đ), giảm 20.000đ trên hoá đơn: khách trả 170.000đ. */
	private static final List<Line> LINES = List.of(new Line(170_000, 30_000), new Line(20_000, 0));

	@Test
	void orderDiscountIsSharedByLineValue() {
		BillProration proration = BillProration.of(false, 170_000, LINES);
		double book = proration.net(170_000, 30_000);
		double pen = proration.net(20_000, 0);
		assertThat(book).isCloseTo(152_105.26, within(0.01));
		assertThat(pen).isCloseTo(17_894.74, within(0.01));
		assertThat(book + pen).isCloseTo(170_000, within(1e-6));
	}

	@Test
	void promotionExcludingDiscountedItemsOnlyReducesUndiscountedLines() {
		BillProration proration = BillProration.of(true, 170_000, LINES);
		assertThat(proration.net(170_000, 30_000)).isEqualTo(170_000);
		assertThat(proration.net(20_000, 0)).isZero();
	}

	@Test
	void billWithoutOrderDiscountKeepsLineTotals() {
		BillProration proration = BillProration.of(false, 190_000, LINES);
		assertThat(proration.net(170_000, 30_000)).isCloseTo(170_000, within(1e-6));
		assertThat(proration.net(20_000, 0)).isCloseTo(20_000, within(1e-6));
	}
}
