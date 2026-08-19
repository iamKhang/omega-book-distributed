package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.error.ApiError;
import com.omegabook.fx.ui.Tone;

/** Giỏ hàng, số tiền hiển thị và câu chữ của màn hình Bán hàng (không cần JavaFX). */
class SalesLogicTest {

	private static QuoteResponse quote(String voucher, CartItem... items) {
		return SalesStub.price(SalesStub.MEMBER.customerId(), List.of(items), null, voucher).response();
	}

	@Test
	void orderFollowsServerQuote() {
		SalesOrder order = new SalesOrder();
		order.setCustomer(SalesStub.MEMBER);
		assertTrue(order.isEmpty());
		long version = order.quoteVersion();
		order.apply(quote(null, new CartItem("SP001", 2), new CartItem("SP003", 1)));
		assertTrue(order.quoteVersion() > version);
		assertEquals(3, order.itemCount());
		assertEquals(List.of(new CartItem("SP001", 2), new CartItem("SP003", 1)), order.items());
		assertEquals(170_000, order.subTotal());
		assertEquals(10_000, order.lineDiscount(), "Nhà giả kim giảm 10.000 ₫ mỗi cuốn");
		assertEquals(17_000, order.orderDiscount(), "khuyến mãi 10% hoá đơn từ 100.000 ₫");
		assertEquals(153_000, order.totalDue());
		assertEquals("KM001", order.appliedPromotionId());
		assertNull(order.voucherCode());
		assertTrue(order.voucherMatchesQuote());
	}

	@Test
	void removedVoucherIsNotShownUntilRequoted() {
		SalesOrder order = new SalesOrder();
		order.setCustomer(SalesStub.MEMBER);
		order.apply(quote(SalesStub.VOUCHER_OK, new CartItem("SP001", 3)));
		assertEquals(SalesStub.VOUCHER_OK, order.voucherCode());
		assertEquals(20_000, order.voucherDiscount());
		// Thu ngân bỏ mã: báo giá cũ còn trên màn hình nhưng không được dùng để thanh toán
		order.setVoucherCode(null);
		assertFalse(order.voucherMatchesQuote());
		assertEquals(0, order.voucherDiscount());
	}

	@Test
	void resetStartsNewOrder() {
		SalesOrder order = new SalesOrder();
		order.setCustomer(SalesStub.MEMBER);
		order.apply(quote(null, new CartItem("SP001", 1)));
		order.setDraftId("HDT001");
		long version = order.quoteVersion();
		order.reset();
		assertFalse(order.hasCustomer());
		assertTrue(order.isEmpty());
		assertNull(order.draftId());
		assertEquals(0, order.totalDue());
		assertTrue(order.quoteVersion() > version, "báo giá cũ không còn dùng được");
	}

	@Test
	void stockWarnings() {
		QuoteLine line = quote(null, new CartItem("SP002", 3)).lines().get(0);
		assertEquals("Hết hàng sau đơn này", SalesText.stockWarning(line));
		QuoteLine two = quote(null, new CartItem("SP002", 1)).lines().get(0);
		assertEquals("Còn 2 sau đơn này", SalesText.stockWarning(two));
		QuoteLine plenty = quote(null, new CartItem("SP001", 1)).lines().get(0);
		assertNull(SalesText.stockWarning(plenty));
		assertEquals("Còn 3", SalesText.stockBadge(SalesStub.PEN));
		assertEquals(Tone.WARNING, SalesText.stockTone(SalesStub.PEN));
		assertEquals(Tone.NEUTRAL, SalesText.stockTone(SalesStub.BOOK));
		assertEquals(70_000, SalesText.unitNet(quote(null, new CartItem("SP003", 1)).lines().get(0)));
	}

	@Test
	void noticesUnderCart() {
		List<SalesText.Notice> notices = SalesText.notices(quote(SalesStub.VOUCHER_OK, new CartItem("SP001", 3)));
		assertEquals(2, notices.size(), notices.toString());
		assertTrue(notices.get(0).text().startsWith("Đang áp dụng \"Giảm 10% hoá đơn từ 100k\""));
		assertTrue(notices.get(1).text().startsWith("Voucher TET2026: giảm 20.000"), notices.get(1).text());
	}

	@Test
	void cashGivenChecks() {
		assertEquals("Vui lòng nhập số tiền khách đã đưa!", SalesText.cashProblem(null, 50_000));
		assertEquals("Tiền khách đưa ít hơn số tiền cần thanh toán!", SalesText.cashProblem(40_000.0, 50_000));
		assertNull(SalesText.cashProblem(50_000.0, 50_000));
		assertEquals(50_000, SalesText.change(100_000, 50_000));
		assertEquals(-1_000, SalesText.change(49_000, 50_000));
	}

	@Test
	void cartErrorsUseSwingWording() {
		ApiException stock = new ApiException(409,
				new ApiError("Lỗi", 409, "Không đủ hàng", "INSUFFICIENT_STOCK", null, "SP002", 3), "lỗi", null);
		assertEquals("Số lượng sản phẩm không đủ! Sản phẩm SP002 chỉ còn 3", SalesText.cartProblem(stock).text());
		ApiException gone = new ApiException(409,
				new ApiError("Lỗi", 409, "Hết", "INSUFFICIENT_STOCK", null, "SP002", 0), "lỗi", null);
		assertEquals("Sản phẩm SP002 hiện đã hết", SalesText.cartProblem(gone).text());
		ApiException voucher = new ApiException(422,
				new ApiError("Lỗi", 422, "Mã voucher đã hết hạn", "VOUCHER_NOT_APPLICABLE", null, null, null), "lỗi", null);
		assertTrue(SalesText.isVoucherError(voucher));
		assertEquals("Mã voucher đã hết hạn", SalesText.voucherReason(voucher));
		assertNull(SalesText.cartProblem(voucher));
	}

	@Test
	void cancelQuestion() {
		assertEquals("Bạn có muốn hủy hóa đơn hiện tại?", SalesText.cancelQuestion(null));
		assertEquals("Bạn có muốn hủy hóa đơn lưu tạm HDT001? Đơn lưu tạm sẽ bị xóa.",
				SalesText.cancelQuestion("HDT001"));
	}
}
