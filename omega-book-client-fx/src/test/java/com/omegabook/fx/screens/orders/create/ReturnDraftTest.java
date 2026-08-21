package com.omegabook.fx.screens.orders.create;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.fx.screens.orders.OrdersData;

/** Quy tắc lập đơn đổi trả trên máy: số lượng, hàng lỗi, đổi hàng, kiểm tra dữ liệu. */
class ReturnDraftTest {

	private static final int BOOK = 0; // SP001, còn 3
	private static final int PEN = 1; // SP002, hàng khuyến mãi chỉ đổi hàng lỗi, còn 2
	private static final int DONE = 2; // SP003, đã đổi trả hết

	private final ReturnDraft draft = new ReturnDraft(OrdersData.returnable("HD0001", true));

	@Test
	void quantityIsClampedAndIntactFollowsUntilEdited() {
		draft.setQuantity(BOOK, 9);
		assertEquals(3, draft.quantity(BOOK));
		assertEquals(3, draft.restock(BOOK));
		draft.setRestock(BOOK, 1);
		assertEquals(2, draft.damaged(BOOK));
		draft.setQuantity(BOOK, 2); // giảm: giữ nguyên vẹn đã nhập
		assertEquals(1, draft.restock(BOOK));
		draft.setRestock(BOOK, 2);
		draft.setQuantity(BOOK, 3); // nguyên vẹn đang bằng SL trả cũ thì tăng theo
		assertEquals(3, draft.restock(BOOK));
		draft.setRestock(BOOK, 7);
		assertEquals(3, draft.restock(BOOK));
		draft.setQuantity(BOOK, -2);
		assertEquals(0, draft.quantity(BOOK));
		assertEquals(0, draft.restock(BOOK));
		assertFalse(draft.setQuantity(DONE, 1));
		assertEquals(0, draft.quantity(DONE));
	}

	@Test
	void partialRefundBuildsQuoteAndRequest() {
		assertNull(draft.quoteRequest());
		assertEquals("Chưa nhập số lượng sản phẩm khách trả", draft.problem());
		draft.setQuantity(BOOK, 2);
		draft.setRestock(BOOK, 1);
		ReturnQuoteRequest quote = draft.quoteRequest();
		assertEquals(ReturnType.REFUND, quote.type());
		assertEquals(List.of(new ReturnLineRequest("SP001", 2, 1)), quote.lines());
		assertTrue(quote.exchangeItems().isEmpty());
		assertNull(draft.problem());
		assertFalse(draft.returnsWholeBill());
		BankAccount bank = ReturnDraft.bankAccount(" Vietcombank ", "0123 456 789", " TRAN THI BINH ");
		ReturnRequest request = draft.request("  Sách rách  ", bank);
		assertEquals("Sách rách", request.reason());
		assertEquals("0123456789", request.bankAccount().accountNumber());
		assertEquals("Vietcombank", request.bankAccount().bankName());
		assertEquals(1, request.lines().size());
	}

	@Test
	void defectOnlyPromotionLineSwitchesToOneForOneExchange() {
		assertTrue(draft.setQuantity(PEN, 1));
		assertEquals(0, draft.restock(PEN));
		draft.setRestock(PEN, 1);
		assertEquals(0, draft.restock(PEN));
		assertEquals(ReturnType.EXCHANGE, draft.type());
		assertFalse(draft.setType(ReturnType.REFUND));
		assertEquals(Map.of("SP002", 1), draft.received());
		assertEquals(List.of(new CartItem("SP002", 1)), draft.quoteRequest().exchangeItems());
		assertTrue(draft.exchangeProblem("SP002").contains("đổi 1-1"));
		assertNull(draft.problem());
		assertFalse(draft.setQuantity(PEN, 2)); // đã là đổi hàng, không báo chuyển lại
		draft.setQuantity(PEN, 0);
		assertTrue(draft.setType(ReturnType.REFUND));
		assertEquals(ReturnType.REFUND, draft.type());
	}

	@Test
	void exchangeNeedsReturnedLinesAndReceivedItems() {
		assertEquals("Hãy chọn sản phẩm khách trả trước", draft.exchangeProblem("SP009"));
		draft.returnAll(BOOK);
		assertEquals(3, draft.quantity(BOOK));
		assertTrue(draft.setType(ReturnType.EXCHANGE));
		assertNull(draft.quoteRequest());
		assertEquals("Vui lòng chọn sản phẩm khách nhận khi đổi hàng", draft.problem());
		assertNull(draft.exchangeProblem("SP009"));
		draft.setExchange(draft.withExchange("SP009", 1));
		draft.setExchange(draft.withExchange("SP009", 2));
		assertEquals(Map.of("SP009", 3), draft.exchange());
		ReturnQuoteRequest quote = draft.quoteRequest();
		assertEquals(ReturnType.EXCHANGE, quote.type());
		assertEquals(List.of(new CartItem("SP009", 3)), quote.exchangeItems());
		assertTrue(draft.removeExchange("SP009"));
		assertFalse(draft.removeExchange("SP009"));
		draft.setExchange(Map.of("SP010", 1));
		assertTrue(draft.setType(ReturnType.REFUND));
		assertTrue(draft.exchange().isEmpty());
		assertTrue(draft.request("Lỗi", null).exchangeItems().isEmpty());
	}

	@Test
	void wholeBillRefundIsDetected() {
		draft.returnAll(BOOK);
		assertFalse(draft.returnsWholeBill());
		draft.setQuantity(PEN, 2); // tự sang đổi hàng
		assertFalse(draft.returnsWholeBill());
		ReturnDraft books = new ReturnDraft(new com.omegabook.common.dto.returns.ReturnableBillDto("HD1", null,
				null, 0, 0, null, true, null, List.of(OrdersData.returnable("HD1", true).lines().get(0))));
		books.returnAll(0);
		assertTrue(books.returnsWholeBill());
	}

	@Test
	void notReturnableBillIsReadOnly() {
		ReturnDraft expired = new ReturnDraft(OrdersData.returnable("HD0001", false));
		assertFalse(expired.editable());
		expired.setQuantity(BOOK, 1);
		assertEquals(0, expired.quantity(BOOK));
		assertNull(expired.quoteRequest());
	}

	@Test
	void validatesReasonAndBankAccount() {
		assertEquals("Vui lòng nhập lí do đổi trả", ReturnDraft.reasonProblem("  "));
		assertEquals("Lí do tối đa 500 kí tự", ReturnDraft.reasonProblem("a".repeat(501)));
		assertNull(ReturnDraft.reasonProblem("a".repeat(500)));
		Map<String, String> empty = ReturnDraft.bankProblems(ReturnDraft.bankAccount(null, null, null));
		assertEquals(3, empty.size());
		assertEquals("Vui lòng nhập số tài khoản", empty.get("accountNumber"));
		assertEquals("Số tài khoản chỉ gồm 6-20 chữ số",
				ReturnDraft.bankProblems(ReturnDraft.bankAccount("VCB", "12ab56", "A")).get("accountNumber"));
		assertEquals("Số tài khoản chỉ gồm 6-20 chữ số",
				ReturnDraft.bankProblems(ReturnDraft.bankAccount("VCB", "12345", "A")).get("accountNumber"));
		assertEquals("Tên ngân hàng tối đa 100 kí tự",
				ReturnDraft.bankProblems(ReturnDraft.bankAccount("x".repeat(101), "123456", "A")).get("bankName"));
		assertTrue(ReturnDraft.bankProblems(ReturnDraft.bankAccount("VCB", "123 456", "A")).isEmpty());
	}
}
