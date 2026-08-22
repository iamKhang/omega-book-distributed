package com.omegabook.fx.screens.purchasing;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.fx.screens.inventory.StockData;
import com.omegabook.fx.view.LineEditor;

/** Tính tiền đơn đặt hàng, kiểm tra số nhận hàng, quy tắc thanh toán công nợ (không cần giao diện). */
class PurchaseRulesTest {

	private static LineEditor.Row book(String id, double price, int quantity) {
		return new LineEditor.Row(id, "Sách " + id, ProductKind.BOOK, price, quantity);
	}

	private static LineEditor.Row pen(String id, double price, int quantity, double cost) {
		return new LineEditor.Row(id, "Bút " + id, ProductKind.STATIONERY, price, quantity).costPrice(cost);
	}

	// ---------------------------------------------------------------- đơn đặt hàng

	@Test
	void booksTakeSupplierDiscountOthersTakeCostPrice() {
		LineEditor.Row book = book("SP01", 100000, 3);
		LineEditor.Row pen = pen("SP02", 10000, 10, 6000);
		PurchaseCosts.applyDefault(book, StockData.supplier("NCC01", 30));
		PurchaseCosts.applyDefault(pen, StockData.supplier("NCC01", 30));
		assertEquals(30.0, book.discount());
		assertEquals(70000.0, book.effectiveCost());
		assertNull(pen.discount());
		assertEquals(6000.0, pen.effectiveCost());
		assertEquals(3 * 70000 + 10 * 6000, PurchaseCosts.total(List.of(book, pen)), 0.001);
		assertEquals(13, PurchaseCosts.quantity(List.of(book, pen)));
	}

	@Test
	void supplierWithoutDiscountLeavesBookOnCostPrice() {
		LineEditor.Row book = book("SP01", 100000, 1).costPrice(65000);
		PurchaseCosts.applyDefault(book, StockData.supplier("NCC02", 0));
		assertNull(book.discount());
		assertEquals(65000.0, book.effectiveCost());
	}

	@Test
	void changingSupplierMovesOnlyRowsOnTheOldDefaultDiscount() {
		LineEditor.Row onDefault = book("SP01", 100000, 1).discount(30.0);
		LineEditor.Row custom = book("SP02", 100000, 1).discount(25.0);
		PurchaseCosts.supplierChanged(List.of(onDefault, custom), StockData.supplier("NCC01", 30),
				StockData.supplier("NCC02", 35));
		assertEquals(35.0, onDefault.discount());
		assertEquals(25.0, custom.discount());
	}

	@Test
	void termsText() {
		assertEquals("Chiết khấu sách 30% · nợ 45 ngày", PurchaseCosts.terms(StockData.supplier()));
		assertEquals("Không có chiết khấu mặc định · nợ 30 ngày", PurchaseCosts.terms(StockData.supplier("X", 0)));
	}

	@Test
	void requestCarriesDiscountOrUnitCostAndTrimsNote() {
		LineEditor.Row book = book("SP01", 100000, 2).discount(30.0);
		LineEditor.Row pen = pen("SP02", 10000, 5, 6000).unitCost(6500.0);
		PurchaseOrderRequest request = PurchaseCosts.request("NCC01", "  ", List.of(book, pen));
		assertNull(request.note());
		assertEquals(List.of(new PurchaseOrderLineRequest("SP01", 2, null, 30.0),
				new PurchaseOrderLineRequest("SP02", 5, 6500.0, null)), request.lines());
	}

	@Test
	void draftRowsKeepDiscountOrUnitCost() {
		var order = StockData.order("DH01", PurchaseOrderStatus.DRAFT, StockData.HOME,
				List.of(StockData.line("SP01", 4, 0, 70000)), List.of());
		List<LineEditor.Row> rows = PurchaseCosts.rowsOf(order);
		assertEquals(1, rows.size());
		assertEquals(30.0, rows.get(0).discount());
		assertEquals(4, rows.get(0).quantity());
	}

	// ---------------------------------------------------------------- nhận hàng

	private static ReceiptLines receiving() {
		return new ReceiptLines(StockData.order("DH01", PurchaseOrderStatus.RECEIVING, StockData.HOME,
				List.of(StockData.line("SP01", 10, 4, 50000), StockData.line("SP02", 5, 5, 20000),
						StockData.line("SP03", 3, 0, 30000)),
				List.of()));
	}

	@Test
	void receiptDefaultsToRemainingAndSkipsCompletedLines() {
		ReceiptLines plan = receiving();
		assertEquals(2, plan.lines().size());
		assertEquals(6 + 3, plan.acceptedQuantity());
		assertEquals(6 * 50000 + 3 * 30000, plan.acceptedValue(), 0.001);
		assertNull(plan.validate());
		GoodsReceiptRequest request = plan.request(" HD123 ", "");
		assertEquals("HD123", request.supplierDocument());
		assertNull(request.note());
		assertEquals(List.of(new ReceiptLineRequest("SP01", 6, 0, null), new ReceiptLineRequest("SP03", 3, 0, null)),
				request.lines());
	}

	@Test
	void partialReceiptSendsOnlyLinesWithQuantities() {
		ReceiptLines plan = receiving();
		plan.lines().get(1).accepted.set(0);
		plan.lines().get(0).accepted.set(2);
		assertEquals(4, plan.lines().get(0).leftAfter());
		assertNull(plan.validate());
		assertEquals(List.of(new ReceiptLineRequest("SP01", 2, 0, null)), plan.request(null, null).lines());
	}

	@Test
	void receiptValidationMessages() {
		ReceiptLines plan = receiving();
		plan.lines().get(0).accepted.set(7);
		assertEquals("SP01 chỉ còn 6 cái chưa giao, không nhận quá số đã đặt (hàng giao thừa cần lập đơn bổ sung)",
				plan.validate().message());
		plan.lines().get(0).accepted.set(-1);
		assertEquals("Số lượng của SP01 không được âm", plan.validate().message());
		plan.lines().get(0).accepted.set(5);
		plan.lines().get(0).rejected.set(1);
		assertEquals("Ghi chú lí do hỏng/thiếu của SP01", plan.validate().message());
		plan.lines().get(0).note.set("Rách bìa");
		assertNull(plan.validate());
		plan.fill(false);
		assertEquals(-1, plan.validate().index());
		assertTrue(plan.validate().message().startsWith("Chưa nhận được sản phẩm nào"));
		plan.fill(true);
		assertEquals(9, plan.acceptedQuantity());
	}

	// ---------------------------------------------------------------- thanh toán

	@Test
	void paymentSuggestsOverdueFirstAndRejectsOverpay() {
		SupplierBalanceDto balance = new SupplierBalanceDto("NCC01", "NXB Trẻ", 45, 5_000_000, 2_000_000,
				LocalDate.of(2026, 12, 1));
		assertEquals(2_000_000, PaymentRules.suggested(balance), 0.001);
		assertEquals(5_000_000, PaymentRules.suggested(new SupplierBalanceDto("NCC01", "NXB Trẻ", 45, 5_000_000, 0,
				null)), 0.001);
		assertEquals("Số tiền phải lớn hơn 0", PaymentRules.amountError(0.0, 5_000_000));
		assertEquals("Số tiền phải lớn hơn 0", PaymentRules.amountError(null, 5_000_000));
		assertEquals("Số tiền vượt quá công nợ còn lại " + Formats.money(5_000_000),
				PaymentRules.amountError(5_000_001.0, 5_000_000));
		assertNull(PaymentRules.amountError(5_000_000.0, 5_000_000));
		assertTrue(PaymentRules.OLDEST_FIRST.contains("cũ nhất trước"));
		assertTrue(PaymentRules.missingReference(SupplierPaymentMethod.BANK_TRANSFER, " "));
		assertFalse(PaymentRules.missingReference(SupplierPaymentMethod.CASH, null));
		assertFalse(PaymentRules.missingReference(SupplierPaymentMethod.BANK_TRANSFER, "FT123"));
	}
}
