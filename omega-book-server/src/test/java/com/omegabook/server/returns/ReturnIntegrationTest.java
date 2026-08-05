package com.omegabook.server.returns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.server.support.IntegrationTest;

class ReturnIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001"; // 100.000đ, giảm 15.000đ/cuốn, tồn 10
	private static final String LOW_STOCK = "SP11020002"; // 50.000đ, tồn 2
	private static final String PEN = "SP21010001"; // 20.000đ, tồn 100
	private static final BankAccount BANK = new BankAccount("Vietcombank", "0123456789", "NGUYEN VAN A");

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	// ----------------------------------------------------------------------------- helpers

	private BillDto checkout(String customerId, CartItem... items) throws Exception {
		return read(postJson(manager, "/api/sales/checkout",
				new CheckoutRequest(customerId, List.of(items), null, PaymentMethod.ATM, null, null))
				.andExpect(status().isCreated()).andReturn(), BillDto.class);
	}

	/**
	 * Khách hạng Bạc mua 2 sách (170.000đ sau giảm giá) + 1 bút (20.000đ), được giảm 20.000đ trên hóa đơn:
	 * trả 170.000đ, tích 1.700 điểm (1.500 → 3.200). Tiền thực trả: sách 152.105,26đ, bút 17.894,74đ.
	 */
	private BillDto silverBill() throws Exception {
		BillDto bill = checkout(SILVER_CUSTOMER, new CartItem(BOOK, 2), new CartItem(PEN, 1));
		assertThat(bill.totalDue()).isEqualTo(170_000);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(3_200);
		return bill;
	}

	private static ReturnRequest refund(String orderId, BankAccount bank, ReturnLineRequest... lines) {
		return new ReturnRequest(orderId, ReturnType.REFUND, "Khách đổi ý", List.of(lines), List.of(), bank);
	}

	private static ReturnRequest exchange(String orderId, BankAccount bank, List<CartItem> exchangeItems,
			ReturnLineRequest... lines) {
		return new ReturnRequest(orderId, ReturnType.EXCHANGE, "Sách bị lỗi in", List.of(lines), exchangeItems, bank);
	}

	private static ReturnLineRequest line(String productId, int quantity, int restock) {
		return new ReturnLineRequest(productId, quantity, restock);
	}

	private ReturnOrderDto create(String token, ReturnRequest request) throws Exception {
		return read(postJson(token, "/api/returns", request).andExpect(status().isCreated()).andReturn(),
				ReturnOrderDto.class);
	}

	private ReturnOrderDto approve(String token, String returnOrderId, PaymentMethod paymentMethod) throws Exception {
		return read(postJson(token, "/api/returns/" + returnOrderId + "/approve",
				new ApproveReturnRequest(paymentMethod)).andExpect(status().isOk()).andReturn(),
				ReturnOrderDto.class);
	}

	private ReturnableBillDto returnable(String orderId) throws Exception {
		return read(getWith(staff, "/api/bills/{id}/returnable", orderId).andExpect(status().isOk()).andReturn(),
				ReturnableBillDto.class);
	}

	private static ReturnableLineDto lineOf(ReturnableBillDto bill, String productId) {
		return bill.lines().stream().filter(l -> l.productId().equals(productId)).findFirst().orElseThrow();
	}

	private int returnStatusOf(String returnOrderId) {
		return jdbc.queryForObject("select status from ReturnOrder where returnOrderID = ?", Integer.class,
				returnOrderId);
	}

	// ----------------------------------------------------------------------------- tests

	@Test
	void returnableBillShowsDeadlineRemainingQuantitiesAndWhatWasActuallyPaid() throws Exception {
		BillDto bill = silverBill();

		ReturnableBillDto returnable = returnable(bill.orderId());

		assertThat(returnable.returnable()).isTrue();
		assertThat(returnable.notReturnableReason()).isNull();
		assertThat(returnable.returnDeadline()).isEqualTo(bill.orderAt().toLocalDate().plusDays(7));
		assertThat(returnable.customer().customerId()).isEqualTo(SILVER_CUSTOMER);
		ReturnableLineDto book = lineOf(returnable, BOOK);
		assertThat(book.purchasedQuantity()).isEqualTo(2);
		assertThat(book.remainingQuantity()).isEqualTo(2);
		assertThat(book.unitPrice()).isEqualTo(100_000);
		// Hệ thống cũ hoàn 100.000đ/cuốn theo giá niêm yết; khách chỉ trả 76.052,63đ.
		assertThat(book.unitRefund()).isEqualTo(76_053);
		assertThat(lineOf(returnable, PEN).unitRefund()).isEqualTo(17_895);
	}

	@Test
	void billCanBeReturnedSeveralTimesAndRefundsAddUpToWhatWasPaid() throws Exception {
		BillDto bill = silverBill();
		String today = DateTimeFormatter.ofPattern("ddMMyyyy").format(LocalDate.now(ZoneId.of("Asia/Ho_Chi_Minh")));

		ReturnOrderDto first = create(staff, refund(bill.orderId(), BANK, line(BOOK, 1, 1)));
		assertThat(first.returnOrderId()).isEqualTo("HDT" + today + "0000");
		assertThat(first.status()).isEqualTo(ReturnStatus.PENDING);
		assertThat(first.refundStatus()).isEqualTo(RefundStatus.NONE);
		assertThat(first.refund()).isEqualTo(76_053);
		assertThat(first.bankAccount()).isEqualTo(BANK);
		assertThat(first.employeeId()).isEqualTo(STAFF);
		assertThat(first.legacy()).isFalse();
		// Đơn đang chờ chưa làm thay đổi kho và điểm.
		assertThat(inventoryOf(BOOK)).isEqualTo(8);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(3_200);

		ReturnOrderDto second = create(staff, refund(bill.orderId(), BANK, line(BOOK, 1, 1), line(PEN, 1, 1)));
		assertThat(second.returnOrderId()).isEqualTo("HDT" + today + "0001");
		assertThat(second.lines()).extracting(l -> l.amount()).containsExactly(76_052.0, 17_895.0);
		assertThat(first.refund() + second.refund()).isEqualTo(bill.totalDue());

		// Đơn đang chờ cũng được tính: không lập được đơn thứ ba vượt số lượng đã mua.
		postJson(staff, "/api/returns", refund(bill.orderId(), BANK, line(BOOK, 1, 1)))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("RETURN_QUANTITY_EXCEEDED"))
				.andExpect(jsonPath("$.productId").value(BOOK)).andExpect(jsonPath("$.remaining").value(0));
		ReturnableBillDto returnable = returnable(bill.orderId());
		assertThat(returnable.returnable()).isFalse();
		assertThat(lineOf(returnable, BOOK).returnedQuantity()).isEqualTo(2);
		assertThat(returnable.notReturnableReason()).contains("đã được đổi trả");
	}

	@Test
	void approvingRefundRestocksIntactItemsDeductsPointsAndOpensRefundForAccountant() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 2, 1)));
		assertThat(pending.refund()).isEqualTo(152_105);

		// Nhân viên bán hàng được xác nhận đơn.
		ReturnOrderDto approved = approve(staff, pending.returnOrderId(), null);

		assertThat(approved.status()).isEqualTo(ReturnStatus.APPROVED);
		assertThat(approved.decidedById()).isEqualTo(STAFF);
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.PENDING);
		assertThat(approved.refundDueAt()).isEqualTo(approved.decidedAt().plusDays(7));
		assertThat(approved.pointsChange()).isEqualTo(-1_521);
		assertThat(approved.customer().score()).isEqualTo(1_679);
		assertThat(inventoryOf(BOOK)).isEqualTo(9); // 1 cuốn còn nguyên vẹn được nhập lại, 1 cuốn hỏng
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_679);

		postJson(manager, "/api/returns/" + pending.returnOrderId() + "/approve", Map.of())
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("RETURN_ORDER_NOT_PENDING"));
		assertThat(inventoryOf(BOOK)).isEqualTo(9);
	}

	@Test
	void pointsAreNeverDeductedBelowZero() throws Exception {
		BillDto bill = silverBill();
		jdbc.update("update Customer set score = 100 where customerID = ?", SILVER_CUSTOMER);
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 2, 2)));

		ReturnOrderDto approved = approve(manager, pending.returnOrderId(), null);

		assertThat(approved.pointsChange()).isEqualTo(-100);
		assertThat(scoreOf(SILVER_CUSTOMER)).isZero();
	}

	@Test
	void invalidReturnRequestsAreRejected() throws Exception {
		BillDto bill = silverBill();
		String orderId = bill.orderId();

		postJson(staff, "/api/returns", refund(orderId, null, line(BOOK, 1, 1))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.bankAccount").exists());
		postJson(staff, "/api/returns", refund(orderId, new BankAccount("VCB", "12ab", "A"), line(BOOK, 1, 1)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND, "x",
				List.of(line(BOOK, 1, 1)), List.of(new CartItem(PEN, 1)), BANK)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.exchangeItems").exists());
		postJson(staff, "/api/returns", exchange(orderId, BANK, List.of(), line(BOOK, 1, 1)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.exchangeItems").exists());
		postJson(staff, "/api/returns", refund(orderId, BANK, line(LOW_STOCK, 1, 1)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[0].productId']").exists());
		postJson(staff, "/api/returns", refund(orderId, BANK, line(BOOK, 1, 2))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['lines[0].restockQuantity']").exists());
		postJson(staff, "/api/returns", refund(orderId, BANK, line(BOOK, 1, 1), line(BOOK, 1, 0)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[1].productId']").exists());
		postJson(staff, "/api/returns", new ReturnRequest(orderId, ReturnType.REFUND, " ", List.of(line(BOOK, 1, 1)),
				List.of(), BANK)).andExpect(status().isBadRequest());
		postJson(staff, "/api/returns", refund("HD000", BANK, line(BOOK, 1, 1))).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BILL_NOT_FOUND"));

		assertThat(jdbc.queryForObject("select count(*) from ReturnOrder", Integer.class)).isZero();
	}

	@Test
	void returnsAreAllowedForSevenDaysAfterPurchase() throws Exception {
		BillDto bill = silverBill();
		jdbc.update("update Bill set orderAt = orderAt - interval '7 days' where orderID = ?", bill.orderId());
		assertThat(returnable(bill.orderId()).returnable()).isTrue(); // hôm nay là ngày cuối

		jdbc.update("update Bill set orderAt = orderAt - interval '1 day' where orderID = ?", bill.orderId());
		ReturnableBillDto expired = returnable(bill.orderId());
		assertThat(expired.returnable()).isFalse();
		assertThat(expired.notReturnableReason()).contains("quá hạn");
		postJson(staff, "/api/returns/quote", new ReturnQuoteRequest(bill.orderId(), ReturnType.REFUND,
				List.of(line(BOOK, 1, 1)), List.of())).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("RETURN_WINDOW_EXPIRED"));
		postJson(staff, "/api/returns", refund(bill.orderId(), BANK, line(BOOK, 1, 1)))
				.andExpect(status().isUnprocessableContent());
	}

	@Test
	void draftsCannotBeReturned() throws Exception {
		DraftDto draft = read(postJson(staff, "/api/sales/drafts",
				new DraftRequest(DEFAULT_CUSTOMER, List.of(new CartItem(PEN, 1)))).andExpect(status().isCreated())
				.andReturn(), DraftDto.class);

		getWith(staff, "/api/bills/{id}/returnable", draft.orderId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("BILL_NOT_FOUND"));
		postJson(staff, "/api/returns", refund(draft.orderId(), BANK, line(PEN, 1, 1)))
				.andExpect(status().isNotFound());
	}

	@Test
	void exchangeForPricierProductChargesDifferenceAndMovesStock() throws Exception {
		BillDto bill = checkout(DEFAULT_CUSTOMER, new CartItem(PEN, 2));
		List<CartItem> newBook = List.of(new CartItem(BOOK, 1));

		ReturnQuoteDto quote = read(postJson(staff, "/api/returns/quote",
				new ReturnQuoteRequest(bill.orderId(), ReturnType.EXCHANGE, List.of(line(PEN, 1, 1)), newBook))
				.andExpect(status().isOk()).andReturn(), ReturnQuoteDto.class);
		assertThat(quote.returnValue()).isEqualTo(20_000);
		assertThat(quote.exchangeItems().get(0).unitDiscount()).isEqualTo(15_000);
		assertThat(quote.exchangeValue()).isEqualTo(85_000);
		assertThat(quote.amountDue()).isEqualTo(65_000);
		assertThat(quote.refund()).isZero();

		ReturnOrderDto pending = create(staff, exchange(bill.orderId(), null, newBook, line(PEN, 1, 1)));
		assertThat(pending.amountDue()).isEqualTo(65_000);
		assertThat(pending.bankAccount()).isNull();

		postJson(staff, "/api/returns/" + pending.returnOrderId() + "/approve", Map.of())
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.paymentMethod").exists());
		ReturnOrderDto approved = approve(staff, pending.returnOrderId(), PaymentMethod.CASH);

		assertThat(approved.amountDuePaymentMethod()).isEqualTo(PaymentMethod.CASH);
		// Tiền khách trả thêm vào ca đang mở của cửa hàng lập đơn.
		assertThat(row("select storeID, cashSessionID from ReturnOrder where returnOrderID = ?",
				approved.returnOrderId())).containsEntry("storeID", STORE).containsEntry("cashSessionID", "CATEST0001");
		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.NONE);
		assertThat(approved.pointsChange()).isZero(); // khách lẻ không tích điểm
		assertThat(inventoryOf(PEN)).isEqualTo(99);
		assertThat(inventoryOf(BOOK)).isEqualTo(9);
	}

	@Test
	void exchangeForCheaperProductRefundsDifferenceByTransfer() throws Exception {
		BillDto bill = checkout(SILVER_CUSTOMER, new CartItem(BOOK, 1)); // 85.000đ - 20.000đ = 65.000đ
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(2_150);
		List<CartItem> pen = List.of(new CartItem(PEN, 1));

		postJson(staff, "/api/returns", exchange(bill.orderId(), null, pen, line(BOOK, 1, 0)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.bankAccount").exists());
		ReturnOrderDto pending = create(staff, exchange(bill.orderId(), BANK, pen, line(BOOK, 1, 0)));
		assertThat(pending.refund()).isEqualTo(45_000);
		assertThat(pending.amountDue()).isZero();

		ReturnOrderDto approved = approve(manager, pending.returnOrderId(), null);

		assertThat(approved.refundStatus()).isEqualTo(RefundStatus.PENDING);
		assertThat(approved.pointsChange()).isEqualTo(-450);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1_700);
		assertThat(inventoryOf(BOOK)).isEqualTo(9); // sách lỗi không nhập lại kho
		assertThat(inventoryOf(PEN)).isEqualTo(99);
	}

	@Test
	void approvalRollsBackWhenExchangeProductRunsOutOfStock() throws Exception {
		BillDto bill = checkout(DEFAULT_CUSTOMER, new CartItem(PEN, 1));
		ReturnOrderDto pending = create(staff,
				exchange(bill.orderId(), null, List.of(new CartItem(LOW_STOCK, 2)), line(PEN, 1, 1)));
		setStock(STORE, LOW_STOCK, 1);

		postJson(staff, "/api/returns/" + pending.returnOrderId() + "/approve",
				new ApproveReturnRequest(PaymentMethod.ATM)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
				.andExpect(jsonPath("$.productId").value(LOW_STOCK)).andExpect(jsonPath("$.available").value(1));

		assertThat(returnStatusOf(pending.returnOrderId())).isEqualTo(ReturnStatus.PENDING.code());
		assertThat(inventoryOf(PEN)).isEqualTo(99); // bút trả lại chưa được nhập kho
		assertThat(inventoryOf(LOW_STOCK)).isEqualTo(1);
		assertThat(jdbc.queryForObject("select decidedBy from ReturnOrder where returnOrderID = ?", String.class,
				pending.returnOrderId())).isNull();
	}

	@Test
	void concurrentApprovalsApplyStockAndPointsOnce() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 2, 2)));

		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				String token = i % 2 == 0 ? manager : staff;
				Callable<Integer> call = () -> postJson(token,
						"/api/returns/" + pending.returnOrderId() + "/approve", Map.of()).andReturn().getResponse()
						.getStatus();
				results.add(pool.submit(call));
			}
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> result : results) {
				statuses.add(result.get());
			}
			assertThat(statuses).filteredOn(s -> s == 200).hasSize(1);
			assertThat(statuses).filteredOn(s -> s != 200).allMatch(s -> s == 409);
		} finally {
			pool.shutdownNow();
		}
		assertThat(inventoryOf(BOOK)).isEqualTo(10);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(3_200 - 1_521);
	}

	@Test
	void rejectedReturnChangesNothingAndFreesQuantity() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 2, 2)));

		ReturnOrderDto rejected = read(postJson(manager, "/api/returns/" + pending.returnOrderId() + "/reject",
				Map.of()).andExpect(status().isOk()).andReturn(), ReturnOrderDto.class);

		assertThat(rejected.status()).isEqualTo(ReturnStatus.REJECTED);
		assertThat(rejected.decidedById()).isEqualTo(MANAGER);
		assertThat(rejected.refundStatus()).isEqualTo(RefundStatus.NONE);
		assertThat(lineOf(returnable(bill.orderId()), BOOK).remainingQuantity()).isEqualTo(2);
		postJson(staff, "/api/returns/" + pending.returnOrderId() + "/approve", Map.of())
				.andExpect(status().isConflict());
		assertThat(inventoryOf(BOOK)).isEqualTo(8);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(3_200);
	}

	@Test
	void onlyAccountantSeesAndCompletesRefunds() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 1, 1)));
		approve(manager, pending.returnOrderId(), null);
		String accountant = login(ACCOUNTANT);
		String completePath = "/api/refunds/" + pending.returnOrderId() + "/complete";

		getWith(staff, "/api/refunds").andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		postJson(manager, completePath, new CompleteRefundRequest("FT1")).andExpect(status().isForbidden());

		getWith(accountant, "/api/refunds").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].returnOrderId").value(pending.returnOrderId()))
				.andExpect(jsonPath("$.content[0].amount").value(76_053))
				.andExpect(jsonPath("$.content[0].customerPhone").value("0901111111"))
				.andExpect(jsonPath("$.content[0].bankAccount.accountNumber").value(BANK.accountNumber()))
				.andExpect(jsonPath("$.content[0].overdue").value(false));
		jdbc.update("update ReturnOrder set refundDueAt = refundDueAt - interval '8 days' where returnOrderID = ?",
				pending.returnOrderId());
		getWith(accountant, "/api/refunds").andExpect(jsonPath("$.content[0].overdue").value(true));

		postJson(accountant, completePath, new CompleteRefundRequest(" ")).andExpect(status().isBadRequest());
		RefundDto refunded = read(postJson(accountant, completePath, new CompleteRefundRequest(" FT2612140001 "))
				.andExpect(status().isOk()).andReturn(), RefundDto.class);
		assertThat(refunded.status()).isEqualTo(RefundStatus.REFUNDED);
		assertThat(refunded.reference()).isEqualTo("FT2612140001");
		assertThat(refunded.refundedByName()).isEqualTo("Võ Kế Toán");
		assertThat(refunded.overdue()).isFalse();

		postJson(accountant, completePath, new CompleteRefundRequest("FT2")).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("REFUND_NOT_PENDING"));
		getWith(accountant, "/api/refunds").andExpect(jsonPath("$.totalElements").value(0));
		getWith(accountant, "/api/refunds?status=REFUNDED").andExpect(jsonPath("$.totalElements").value(1));
		getWith(accountant, "/api/refunds?status=NONE").andExpect(status().isBadRequest());
		getWith(accountant, "/api/returns/{id}", pending.returnOrderId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.refundStatus").value("REFUNDED"))
				.andExpect(jsonPath("$.refundedById").value(ACCOUNTANT));
	}

	@Test
	void accountantCanViewButNotSellOrHandleReturns() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto pending = create(staff, refund(bill.orderId(), BANK, line(BOOK, 1, 1)));
		String accountant = login(ACCOUNTANT);

		getWith(accountant, "/api/bills").andExpect(status().isOk());
		getWith(accountant, "/api/returns").andExpect(status().isOk());
		postJson(accountant, "/api/sales/checkout", new CheckoutRequest(DEFAULT_CUSTOMER,
				List.of(new CartItem(PEN, 1)), null, PaymentMethod.ATM, null, null)).andExpect(status().isForbidden());
		postJson(accountant, "/api/returns", refund(bill.orderId(), BANK, line(PEN, 1, 1)))
				.andExpect(status().isForbidden());
		postJson(accountant, "/api/returns/" + pending.returnOrderId() + "/approve", Map.of())
				.andExpect(status().isForbidden());
		postJson(accountant, "/api/auth/logout", Map.of()).andExpect(status().is2xxSuccessful());
	}

	@Test
	void legacyPendingReturnCanOnlyBeRejected() throws Exception {
		BillDto bill = silverBill();
		jdbc.update("""
				insert into ReturnOrder (returnOrderID, orderID, employeeID, orderDate, status, type, reason, refund)
				values ('HDT010120250000', ?, ?, localtimestamp, 0, true, 'Đơn cũ', 100000)""", bill.orderId(), STAFF);
		jdbc.update("insert into ReturnOrderDetail (returnOrderID, productID, quantity, price) values (?, ?, 1, 100000)",
				"HDT010120250000", BOOK);

		getWith(manager, "/api/returns/{id}", "HDT010120250000").andExpect(status().isOk())
				.andExpect(jsonPath("$.legacy").value(true)).andExpect(jsonPath("$.refund").value(100_000));
		postJson(manager, "/api/returns/HDT010120250000/approve", Map.of())
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("LEGACY_RETURN_ORDER"));
		postJson(manager, "/api/returns/HDT010120250000/reject", Map.of()).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("REJECTED"));
		assertThat(inventoryOf(BOOK)).isEqualTo(8);
	}

	@Test
	void searchReturnOrders() throws Exception {
		BillDto bill = silverBill();
		ReturnOrderDto refundOrder = create(staff, refund(bill.orderId(), BANK, line(BOOK, 1, 1)));
		create(staff, exchange(bill.orderId(), null, List.of(new CartItem(LOW_STOCK, 1)), line(PEN, 1, 1)));
		approve(manager, refundOrder.returnOrderId(), null);

		getWith(manager, "/api/returns").andExpect(jsonPath("$.totalElements").value(2));
		getWith(manager, "/api/returns?type=EXCHANGE").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].amountDue").value(50_000 - 17_895));
		getWith(manager, "/api/returns?status=PENDING").andExpect(jsonPath("$.totalElements").value(1));
		getWith(manager, "/api/returns?refundStatus=PENDING").andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].returnOrderId").value(refundOrder.returnOrderId()));
		getWith(manager, "/api/returns?q={q}", "0901").andExpect(jsonPath("$.totalElements").value(2));
		getWith(manager, "/api/returns?q={q}", "hạng bạc").andExpect(jsonPath("$.totalElements").value(2));
		getWith(manager, "/api/returns?q={q}", bill.orderId()).andExpect(jsonPath("$.totalElements").value(2))
				.andExpect(jsonPath("$.content[0].customerName").value("Khách Hạng Bạc"));
		getWith(manager, "/api/returns?q={q}", refundOrder.returnOrderId())
				.andExpect(jsonPath("$.totalElements").value(1));
		getWith(manager, "/api/returns?from=2026-02-01&to=2026-01-01").andExpect(status().isBadRequest());
		getWith(manager, "/api/returns/{id}", "HDT000").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("RETURN_ORDER_NOT_FOUND"));
	}
}
