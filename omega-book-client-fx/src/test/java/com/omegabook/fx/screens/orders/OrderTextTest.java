package com.omegabook.fx.screens.orders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.fx.screens.orders.OrderText.Headline;
import com.omegabook.fx.ui.Tone;

/** Cách hiện số tiền và trạng thái của đơn bán, đổi trả, hoàn tiền. */
class OrderTextTest {

	@Test
	void headlinePicksRefundCollectOrNothing() {
		Headline refund = OrderText.headline(160_000, 0);
		assertEquals("Hoàn cho khách", refund.label());
		assertEquals(Tone.SUCCESS, refund.tone());
		assertEquals(160_000, refund.amount());
		Headline collect = OrderText.headline(0, 40_000);
		assertEquals("Khách trả thêm", collect.label());
		assertEquals(Tone.WARNING, collect.tone());
		Headline even = OrderText.headline(0, 0);
		assertEquals("Không phát sinh tiền", even.label());
		assertEquals(0, even.amount());
	}

	@Test
	void orderHeadlineShowsHowDifferenceWasPaid() {
		ReturnOrderDto approved = OrdersData.returnOrder("DT1", ReturnType.EXCHANGE, ReturnStatus.APPROVED, 0,
				40_000, false);
		assertEquals("Đã thu: ATM", OrderText.headline(approved).caption());
		ReturnOrderDto legacy = OrdersData.returnOrder("DT2", ReturnType.REFUND, ReturnStatus.PENDING, 90_000, 0,
				true);
		assertEquals("Đơn hệ thống cũ", OrderText.headline(legacy).caption());
		assertTrue(OrderText.moneySummary(legacy).endsWith("(đơn hệ thống cũ)"));
		assertEquals("Trả " + Formats.money(160_000) + " / Đổi " + Formats.money(120_000) + " → khách trả thêm "
				+ Formats.money(40_000) + " (ATM)", OrderText.moneySummary(approved));
	}

	@Test
	void approvalEffectsListStockAndMoney() {
		ReturnOrderDto exchange = OrdersData.returnOrder("DT1", ReturnType.EXCHANGE, ReturnStatus.PENDING, 0,
				40_000, false);
		assertEquals(List.of("Nhập lại kho 1 sản phẩm còn nguyên vẹn", "Xuất kho 1 sản phẩm giao cho khách",
				"Thu thêm " + Formats.money(40_000) + " (Tiền mặt)"),
				OrderText.approvalEffects(exchange, PaymentMethod.CASH));
		ReturnOrderDto refund = OrdersData.returnOrder("DT2", ReturnType.REFUND, ReturnStatus.PENDING, 160_000, 0,
				false);
		assertEquals("Chuyển " + Formats.money(160_000) + " cho kế toán hoàn tiền (không chi tiền mặt tại quầy)",
				OrderText.approvalEffects(refund, null).get(1));
	}

	@Test
	void createdMessageMentionsTransferAndApproval() {
		String message = OrderText.createdMessage(
				OrdersData.returnOrder("DT9", ReturnType.REFUND, ReturnStatus.PENDING, 160_000, 0, false));
		assertTrue(message.startsWith("Đã tạo đơn DT9, đang chờ xác nhận."));
		assertTrue(message.contains("Khách được hoàn " + Formats.money(160_000) + " qua chuyển khoản"));
		assertTrue(message.endsWith("Xác nhận đơn tại \"Quản lí đơn đổi trả\"."));
	}

	@Test
	void smallTexts() {
		assertEquals("Không", OrderText.voucherText(null, 0));
		assertEquals("VC1 (-" + Formats.money(10_000) + ")", OrderText.voucherText("VC1", 10_000));
		assertEquals("Trần Thị Bình - 0901234567", OrderText.customer(OrdersData.customer()));
		assertEquals("+1.820", OrderText.points(1820));
		assertEquals("−5", OrderText.points(-5));
		assertEquals("", OrderText.refundListText(RefundStatus.NONE));
		assertEquals("Chờ hoàn tiền", OrderText.refundListText(RefundStatus.PENDING));
		assertEquals("3 khoản chờ hoàn, 1 khoản quá hạn trong trang",
				OrderText.refundSummary(RefundStatus.PENDING, 3, 1));
		assertEquals("2 khoản đã hoàn", OrderText.refundSummary(RefundStatus.REFUNDED, 2, 1));
		assertEquals(Tone.WARNING, OrderText.statusTone(ReturnStatus.PENDING));
		assertEquals(Tone.DANGER, OrderText.statusTone(ReturnStatus.REJECTED));
		assertEquals(5, OrderText.priceRanges().size());
		assertTrue(OrderText.completePrompt(OrdersData.refund("DT1", false, RefundStatus.PENDING))
				.contains("TRAN THI BINH - 0123456789 - Vietcombank"));
	}
}
