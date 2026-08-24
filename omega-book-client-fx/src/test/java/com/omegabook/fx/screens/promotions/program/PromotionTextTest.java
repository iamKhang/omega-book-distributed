package com.omegabook.fx.screens.promotions.program;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.fx.ui.Tone;

/** Câu xem trước và câu chữ của chương trình khuyến mãi. */
class PromotionTextTest {

	private static final LocalDate START = LocalDate.of(2026, 12, 20);
	private static final LocalDate END = LocalDate.of(2026, 12, 31);

	private static PromotionText.Draft order(DiscountType type, Double discount, Double max, double min,
			boolean all, List<String> stores) {
		return new PromotionText.Draft(PromotionKind.ORDER, type, discount, max, min, false, null, false, false, START,
				END, all, stores, 0);
	}

	@Test
	void orderHeadlineReadsLikeASentence() {
		assertEquals("Giảm 10% tối đa " + Formats.money(50000) + " cho đơn từ " + Formats.money(300000)
				+ " tại 3 cửa hàng", PromotionText.headline(order(DiscountType.PERCENT, 10.0, 50000.0, 300000, false,
						List.of("A", "B", "C"))));
		assertEquals("Giảm " + Formats.money(20000) + " cho mọi đơn hàng trên toàn chuỗi",
				PromotionText.headline(order(DiscountType.PRICE, 20000.0, null, 0, true, List.of())));
		assertEquals("Giảm 12,5% cho mọi đơn hàng tại Omega Quận 1",
				PromotionText.headline(order(DiscountType.PERCENT, 12.5, null, 0, false, List.of("Omega Quận 1"))));
		assertEquals("Giảm 5% cho mọi đơn hàng (chưa chọn cửa hàng)",
				PromotionText.headline(order(DiscountType.PERCENT, 5.0, null, 0, false, List.of())));
		assertEquals("Nhập mức giảm để xem trước chương trình",
				PromotionText.headline(order(DiscountType.PERCENT, null, null, 0, true, List.of())));
	}

	@Test
	void productHeadlineCountsProducts() {
		PromotionText.Draft fixed = new PromotionText.Draft(PromotionKind.PRODUCT, DiscountType.FIXED_PRICE, 49000.0,
				null, 0, false, null, false, true, START, END, true, List.of(), 4);
		assertEquals("Đồng giá " + Formats.money(49000) + " cho 4 sản phẩm trên toàn chuỗi",
				PromotionText.headline(fixed));
		List<String> lines = PromotionText.details(fixed);
		assertEquals("Từ 20/12/2026 đến hết 31/12/2026 (12 ngày)", lines.get(0));
		assertTrue(lines.contains("Sản phẩm có giá bán thấp hơn mức đồng giá giữ giá cũ"));
		assertTrue(lines.contains("Hàng mua theo chương trình được đổi trả như thường"));
		PromotionText.Draft none = new PromotionText.Draft(PromotionKind.PRODUCT, DiscountType.PERCENT, 10.0, null,
				0, false, null, false, false, START, END, false, List.of("A", "B"), 0);
		assertEquals("Giảm 10% giá bán cho các sản phẩm được chọn tại 2 cửa hàng", PromotionText.headline(none));
	}

	@Test
	void detailsDescribeAudienceAndDates() {
		PromotionText.Draft members = new PromotionText.Draft(PromotionKind.ORDER, DiscountType.PERCENT, 10.0, null,
				0, true, CustomerRank.GOLD, true, false, END, START, true, List.of(), 0);
		List<String> lines = PromotionText.details(members);
		assertEquals("Chọn ngày bắt đầu và ngày kết thúc", lines.get(0));
		assertEquals("Dành cho thành viên từ hạng " + CustomerRank.GOLD.displayName().toLowerCase(Formats.VIETNAM),
				lines.get(1));
		assertTrue(lines.get(2).startsWith("Hàng đang giảm giá không tính"));
	}

	@Test
	void shortTexts() {
		assertEquals("10%", PromotionText.discount(DiscountType.PERCENT, 10));
		assertEquals("Đồng giá " + Formats.money(49000), PromotionText.discount(DiscountType.FIXED_PRICE, 49000));
		assertEquals("20/12/2026 – 31/12/2026", PromotionText.period(START, END));
		assertEquals("Toàn chuỗi", PromotionText.where(true, List.of("A")));
		assertEquals("A, B", PromotionText.where(false, List.of("A", "B")));
		assertEquals("Thành viên", PromotionText.audience(true, CustomerRank.NOTHING));
		assertEquals(Tone.SUCCESS, PromotionText.tone(PromotionStatus.RUNNING));
		assertEquals(Tone.DANGER, PromotionText.tone(PromotionStatus.STOPPED));
		assertEquals(Tone.INFO, PromotionText.tone(PromotionStatus.SCHEDULED));
	}

	@Test
	void timing() {
		assertEquals("Bắt đầu sau 5 ngày",
				PromotionText.timing(PromotionStatus.SCHEDULED, START, END, START.minusDays(5)));
		assertEquals("Bắt đầu ngày mai", PromotionText.timing(PromotionStatus.SCHEDULED, START, END, START.minusDays(1)));
		assertEquals("Kết thúc hôm nay", PromotionText.timing(PromotionStatus.RUNNING, START, END, END));
		assertEquals("Còn 2 ngày, tính cả hôm nay",
				PromotionText.timing(PromotionStatus.RUNNING, START, END, END.minusDays(1)));
		assertEquals("Đã kết thúc 3 ngày trước", PromotionText.timing(PromotionStatus.ENDED, START, END, END.plusDays(3)));
		assertEquals("Đã dừng", PromotionText.timing(PromotionStatus.STOPPED, START, END, START));
	}
}
