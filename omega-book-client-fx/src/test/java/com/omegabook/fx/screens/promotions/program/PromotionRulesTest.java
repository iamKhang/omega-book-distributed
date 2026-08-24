package com.omegabook.fx.screens.promotions.program;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;

/** Kiểm tra biểu mẫu khuyến mãi trên máy và yêu cầu gửi server. */
class PromotionRulesTest {

	private static final LocalDate START = LocalDate.of(2026, 12, 20);

	private static PromotionRules.Input order(String discount, String max, String min) {
		return new PromotionRules.Input(PromotionKind.ORDER, "Giáng sinh", " ", DiscountType.PERCENT, discount, max,
				min, true, CustomerRank.SILVER, true, true, START, START.plusDays(5), false, List.of("CH01"),
				List.of("SP01"));
	}

	@Test
	void validOrderBuildsRequest() {
		PromotionRules.Input in = order("10,5", "50.000", "300.000");
		assertTrue(PromotionRules.validate(in).isEmpty());
		PromotionRequest r = PromotionRules.request(in);
		assertEquals("Giáng sinh", r.name());
		assertNull(r.description());
		assertEquals(10.5, r.discount());
		assertEquals(50000.0, r.maxDiscount());
		assertEquals(300000.0, r.minSubtotal());
		assertTrue(r.membersOnly());
		assertEquals(CustomerRank.SILVER, r.minimumRank());
		assertTrue(r.excludeDiscountedItems());
		assertFalse(r.allowReturns(), "cho đổi trả chỉ dùng với khuyến mãi sản phẩm");
		assertEquals(List.of("CH01"), r.storeIds());
		assertEquals(List.of(), r.productIds(), "khuyến mãi hoá đơn không gửi sản phẩm");
	}

	@Test
	void reportsEveryFieldError() {
		PromotionRules.Input bad = new PromotionRules.Input(PromotionKind.PRODUCT, " ", null, DiscountType.PERCENT,
				"120", null, null, false, null, false, false, null, START, false, List.of(), List.of());
		Map<String, String> errors = PromotionRules.validate(bad);
		assertEquals("Vui lòng nhập tên chương trình", errors.get("name"));
		assertEquals("Mức giảm theo % không được lớn hơn 100", errors.get("discount"));
		assertEquals("Vui lòng chọn ngày bắt đầu", errors.get("startedDate"));
		assertEquals("Hãy chọn ít nhất một cửa hàng", errors.get("storeIds"));
		assertEquals("Hãy thêm sản phẩm cho chương trình", errors.get("productIds"));

		Map<String, String> order = PromotionRules.validate(new PromotionRules.Input(PromotionKind.ORDER, "A", null,
				DiscountType.PERCENT, "abc", "0", "-5", false, null, false, false, START, START.minusDays(1), true,
				List.of(), List.of()));
		assertEquals("Mức giảm phải là số lớn hơn 0", order.get("discount"));
		assertEquals("Giảm tối đa phải là số tiền lớn hơn 0", order.get("maxDiscount"));
		assertEquals("Đơn tối thiểu phải là số tiền không âm", order.get("minSubtotal"));
		assertEquals("Ngày kết thúc phải từ ngày bắt đầu trở đi", order.get("endedDate"));
		assertFalse(order.containsKey("storeIds"), "toàn chuỗi không cần chọn cửa hàng");
	}

	@Test
	void productRequestIgnoresOrderFields() {
		PromotionRules.Input in = new PromotionRules.Input(PromotionKind.PRODUCT, "Sách thiếu nhi", "Giảm sách",
				DiscountType.PRICE, "20.000", "999", "999", true, CustomerRank.GOLD, true, true, START, START, true,
				List.of("CH01"), List.of("SP01", "SP02"));
		assertTrue(PromotionRules.validate(in).isEmpty());
		PromotionRequest r = PromotionRules.request(in);
		assertEquals(20000.0, r.discount());
		assertNull(r.maxDiscount());
		assertEquals(0.0, r.minSubtotal());
		assertFalse(r.membersOnly());
		assertNull(r.minimumRank());
		assertTrue(r.allowReturns());
		assertEquals(List.of(), r.storeIds(), "toàn chuỗi gửi danh sách rỗng");
		assertEquals(List.of("SP01", "SP02"), r.productIds());
	}

	@Test
	void draftFollowsTypingAndEditableStatuses() {
		PromotionText.Draft draft = PromotionRules.draft(order("", "", ""), List.of("Omega Quận 1"));
		assertEquals("Nhập mức giảm để xem trước chương trình", PromotionText.headline(draft));
		assertEquals(12.5, PromotionRules.percent("12.5%"));
		assertNull(PromotionRules.percent("mười"));
		assertTrue(PromotionRules.editable(PromotionStatus.RUNNING));
		assertTrue(PromotionRules.editable(PromotionStatus.DRAFT));
		assertFalse(PromotionRules.editable(PromotionStatus.ENDED));
		assertFalse(PromotionRules.editable(PromotionStatus.STOPPED));
	}
}
