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

	@Test
	void voucherShareIsTakenOffItsOwnLineAfterTheOrderPromotion() {
		// Dùng chung: KM hoá đơn 20.000đ chia theo thành tiền, voucher 10.000đ đã chia sẵn (8.947đ + 1.053đ).
		List<Line> lines = List.of(new Line(170_000, 30_000, 8_947), new Line(20_000, 0, 1_053));
		BillProration proration = BillProration.of(false, 160_000, lines);
		double book = proration.net(lines.get(0));
		double pen = proration.net(lines.get(1));
		assertThat(book).isCloseTo(152_105.26 - 8_947, within(0.01));
		assertThat(pen).isCloseTo(17_894.74 - 1_053, within(0.01));
		assertThat(book + pen).isCloseTo(160_000, within(1e-6));
		assertThat(proration.orderShare(170_000, 30_000) + proration.orderShare(20_000, 0))
				.isCloseTo(20_000, within(1e-6));
	}

	@Test
	void voucherReplacingTheOrderPromotionLeavesNoOrderDiscount() {
		// Không dùng chung: hoá đơn không có KM hoá đơn, chỉ có voucher 30.000đ chỉ chia cho bút (hàng không giảm giá).
		List<Line> lines = List.of(new Line(170_000, 30_000, 0), new Line(20_000, 0, 20_000));
		BillProration proration = BillProration.of(false, 170_000, lines);
		assertThat(proration.net(lines.get(0))).isCloseTo(170_000, within(1e-6));
		assertThat(proration.net(lines.get(1))).isCloseTo(0, within(1e-6));
	}

	@Test
	void billsWithoutVoucherAreUnchanged() {
		BillProration old = BillProration.of(false, 170_000, LINES);
		BillProration withZeroVoucher = BillProration.of(false, 170_000,
				List.of(new Line(170_000, 30_000, 0), new Line(20_000, 0, 0)));
		assertThat(withZeroVoucher).isEqualTo(old);
		assertThat(withZeroVoucher.net(170_000, 30_000, 0)).isEqualTo(old.net(170_000, 30_000));
	}
}
