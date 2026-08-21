package com.omegabook.fx.screens.orders.create;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static com.omegabook.fx.screens.catalog.CatalogStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.screens.orders.OrdersData;
import com.omegabook.fx.screens.orders.OrdersFx;
import com.omegabook.fx.screens.orders.OrdersNav;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.Spinner;
import javafx.scene.control.TextInputControl;
import javafx.scene.control.ToggleButton;

/** Tạo đơn đổi trả với máy chủ giả: quá hạn, trả một phần, hàng lỗi, đổi hàng chênh giá, hàng khuyến mãi lỗi. */
class CreateReturnViewTest {

	private final FxRobot robot = new FxRobot();
	private final AtomicReference<ReturnableBillDto> returnable = new AtomicReference<>(
			OrdersData.returnable("HD0001", true));
	private CatalogStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub();
		stub.on("GET", "/api/bills/(HD\\d+)/returnable", (r, p) -> p.group(1).equals("HD0001")
				? json(returnable.get())
				: problem(404, "BILL_NOT_FOUND", "Không tìm thấy hóa đơn " + p.group(1)));
		stub.on("GET", "/api/bills/(HD\\d+)", (r, p) -> json(OrdersData.bill(p.group(1))));
		stub.on("POST", "/api/returns/quote", (r, p) -> json(
				OrdersData.quote(CatalogStub.JSON.readValue(r.body(), ReturnQuoteRequest.class))));
		stub.on("GET", "/api/products/lookup", (r, p) -> "SP009".equals(r.param("code"))
				? json(CatalogData.book("SP009", "Sách đắt", List.of()))
				: problem(404, "PRODUCT_NOT_FOUND", "Không tìm thấy sản phẩm " + r.param("code")));
		stub.on("POST", "/api/returns", (r, p) -> {
			ReturnRequest request = CatalogStub.JSON.readValue(r.body(), ReturnRequest.class);
			var quote = OrdersData.quote(new ReturnQuoteRequest(request.orderId(), request.type(), request.lines(),
					request.exchangeItems()));
			ReturnOrderDto base = OrdersData.returnOrder("DT0042", request.type(), ReturnStatus.PENDING,
					quote.refund(), quote.amountDue(), false);
			return json(base);
		});
	}

	@AfterEach
	void stop() {
		OrdersNav.setPendingReturnBill(null);
		stub.close();
		OrdersFx.closeDialogs();
	}

	private CreateReturnView open(TestStage window, String orderId) {
		robot.targetWindow(window.stage());
		CreateReturnView view = window.content();
		Fx.run(() -> view.billInput().setText(orderId));
		OrdersFx.fire("return-find");
		Fx.waitUntil("tải hoá đơn", () -> !view.busy() && view.draft() != null);
		return view;
	}

	@SuppressWarnings("unchecked")
	private static void spin(String id, int value) {
		Fx.run(() -> ((Spinner<Integer>) OrdersFx.findNode(id).get()).getValueFactory().setValue(value));
	}

	private static void waitQuote(CreateReturnView view) {
		Fx.waitUntil("tính tiền", () -> view.quoteFresh());
	}

	private static void type(String id, String text) {
		Fx.run(() -> ((TextInputControl) OrdersFx.findNode(id).get()).setText(text));
	}

	@Test
	void expiredBillShowsReasonAndBlocksNextSteps() {
		stub.install(Permission.RETURN_CREATE);
		returnable.set(OrdersData.returnable("HD0001", false));
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			CreateReturnView view = open(window, "HD0001");
			OrdersFx.waitToast("Hóa đơn đã quá hạn đổi trả");
			assertEquals("Không đổi trả được", OrdersFx.text("return-bill-state"));
			assertTrue(OrdersFx.exists("return-not-returnable"));
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-next").get().isDisabled()));
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-step-2").get().isDisabled()));
			assertEquals(1, view.step());
		}
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			CreateReturnView view = window.content();
			robot.targetWindow(window.stage());
			Fx.run(() -> view.billInput().setText("HD0404"));
			OrdersFx.fire("return-find");
			OrdersFx.waitToast("Không tìm thấy hóa đơn HD0404");
			assertNull(view.draft());
		}
	}

	@Test
	void partialRefundWithDamagedItemNeedsReasonAndBankAccount() {
		stub.install(Permission.RETURN_CREATE);
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			CreateReturnView view = open(window, "HD0001");
			assertEquals("Còn được đổi trả", OrdersFx.text("return-bill-state"));
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 2", () -> view.step() == 2);
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-qty-SP003").get().isDisabled()));
			spin("return-qty-SP001", 2);
			Fx.waitUntil("nguyên vẹn theo SL trả", () -> view.draft().restock(0) == 2);
			spin("return-intact-SP001", 1);
			Fx.waitUntil("hàng lỗi", () -> "Hàng lỗi: 1".equals(OrdersFx.text("return-damaged-SP001")));
			waitQuote(view);
			assertEquals("Hàng trả: 2 sản phẩm", OrdersFx.text("return-summary-count"));
			assertEquals(Formats.money(160_000), OrdersFx.text("return-headline"));
			assertTrue(OrdersFx.hasText("Hoàn cho khách"));
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 3", () -> view.step() == 3);
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 4", () -> view.step() == 4);
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-bank-card").get().isVisible()));
			assertTrue(OrdersFx.hasText("phần giảm voucher không hoàn bằng tiền"));

			OrdersFx.fire("return-submit");
			Fx.waitUntil("báo thiếu lí do", () -> OrdersFx.hasText("Vui lòng nhập lí do đổi trả"));
			OrdersFx.waitToast("Vui lòng nhập đủ tài khoản ngân hàng");
			type("return-reason", "Sách rách bìa");
			type("return-bank-name", "Vietcombank");
			type("return-bank-number", "0123 4567 89");
			type("return-bank-holder", "TRAN THI BINH");
			assertTrue(stub.requests("POST", "/api/returns").isEmpty());
			OrdersFx.fire("return-submit");
			Fx.waitUntil("đã tạo", () -> view.created() != null);
			String body = stub.requests("POST", "/api/returns").get(0).text();
			ReturnRequest sent = CatalogStub.JSON.readValue(body, ReturnRequest.class);
			assertEquals(ReturnType.REFUND, sent.type());
			assertEquals(1, sent.lines().size());
			assertEquals(2, sent.lines().get(0).quantity());
			assertEquals(1, sent.lines().get(0).restockQuantity());
			assertEquals("0123456789", sent.bankAccount().accountNumber());
			assertEquals("Sách rách bìa", sent.reason());
			Fx.waitUntil("trang kết quả", () -> OrdersFx.findNode("return-done-message").isPresent());
			assertTrue(OrdersFx.text("return-done-message").startsWith("Đã tạo đơn DT0042, đang chờ xác nhận."));
			// không trong cửa sổ chính thì không có nút mở danh sách
			assertFalse(Fx.call(() -> OrdersFx.findNode("return-open-list").map(n -> n.isVisible()).orElse(false)));
			OrdersFx.fire("return-new");
			Fx.waitUntil("về bước đầu", () -> view.created() == null && view.step() == 1 && view.draft() == null);
		}
	}

	@Test
	void exchangeForPricierItemShowsAmountToCollect() {
		stub.install(Permission.RETURN_CREATE);
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			CreateReturnView view = open(window, "HD0001");
			OrdersFx.fire("return-step-2");
			Fx.waitUntil("bước 2", () -> view.step() == 2);
			spin("return-qty-SP001", 1);
			waitQuote(view);
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 3", () -> view.step() == 3);
			Fx.run(() -> ((ToggleButton) OrdersFx.findNode("return-type-exchange").get()).fire());
			Fx.waitUntil("đổi hàng", () -> view.draft().type() == ReturnType.EXCHANGE);
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-next").get().isDisabled()));
			type("exchange-code", "SP404");
			OrdersFx.fire("exchange-add");
			OrdersFx.waitToast("Không thể thêm sản phẩm đổi: Không tìm thấy sản phẩm SP404");
			assertTrue(view.draft().exchange().isEmpty());
			type("exchange-code", "SP009");
			OrdersFx.fire("exchange-add");
			Fx.waitUntil("đã thêm hàng đổi", () -> OrdersFx.findNode("exchange-item-SP009").isPresent());
			waitQuote(view);
			assertEquals(Formats.money(40_000), OrdersFx.text("return-headline"));
			assertTrue(OrdersFx.hasText("Khách trả thêm"));
			assertTrue(OrdersFx.hasText(Formats.money(120_000)));
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 4", () -> view.step() == 4);
			assertFalse(Fx.call(() -> OrdersFx.findNode("return-bank-card").get().isVisible()));
			assertTrue(OrdersFx.hasText("khi đơn được xác nhận (tiền mặt hoặc ATM"));
			type("return-reason", "Khách đổi ý");
			OrdersFx.fire("return-submit");
			Fx.waitUntil("đã tạo", () -> view.created() != null);
			ReturnRequest sent = CatalogStub.JSON.readValue(stub.requests("POST", "/api/returns").get(0).text(),
					ReturnRequest.class);
			assertEquals(ReturnType.EXCHANGE, sent.type());
			assertEquals("SP009", sent.exchangeItems().get(0).productId());
			assertNull(sent.bankAccount());
			assertTrue(OrdersFx.text("return-done-message").contains("Khách cần trả thêm " + Formats.money(40_000)));
		}
	}

	@Test
	void defectivePromotionItemBecomesOneForOneExchange() {
		stub.install(Permission.RETURN_CREATE);
		OrdersNav.setPendingReturnBill("HD0001"); // mở từ Quản lí đơn bán
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			robot.targetWindow(window.stage());
			CreateReturnView view = window.content();
			Fx.waitUntil("tự tìm hoá đơn", () -> !view.busy() && view.draft() != null);
			assertEquals("HD0001", Fx.call(() -> view.billInput().getText()));
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 2", () -> view.step() == 2);
			spin("return-qty-SP002", 1);
			OrdersFx.waitToast("Hàng khuyến mãi không đổi trả");
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-intact-SP002").get().isDisabled()));
			assertEquals("Đổi 1-1", OrdersFx.text("return-amount-SP002"));
			waitQuote(view);
			assertTrue(OrdersFx.hasText("Không phát sinh tiền"));
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 3", () -> view.step() == 3);
			assertTrue(Fx.call(() -> OrdersFx.findNode("return-type-refund").get().isDisabled()));
			assertTrue(OrdersFx.exists("exchange-item-SP002"));
			assertFalse(OrdersFx.exists("exchange-remove-SP002"));
		}
	}

	@Test
	void quantityTakenByAnotherCounterReloadsBill() {
		stub.install(Permission.RETURN_CREATE);
		stub.on("POST", "/api/returns", (r, p) -> {
			ReturnableBillDto old = returnable.get();
			var line = old.lines().get(0);
			returnable.set(new ReturnableBillDto(old.orderId(), old.orderAt(), old.customer(), old.subTotal(),
					old.totalDue(), old.returnDeadline(), true, null, List.of(
							new com.omegabook.common.dto.returns.ReturnableLineDto(line.productId(), line.productName(),
									3, 2, 1, line.unitPrice(), line.unitRefund(), null, false),
							old.lines().get(1), old.lines().get(2))));
			return problem(409, "RETURN_QUANTITY_EXCEEDED", "Số lượng trả vượt quá số còn lại");
		});
		try (TestStage window = TestStage.show(CreateReturnView::new)) {
			CreateReturnView view = open(window, "HD0001");
			OrdersFx.fire("return-next");
			Fx.waitUntil("bước 2", () -> view.step() == 2);
			Fx.run(() -> ((javafx.scene.control.Button) OrdersFx.findNode("return-all-SP001").get()).fire());
			waitQuote(view);
			OrdersFx.fire("return-step-4");
			Fx.waitUntil("bước 4", () -> view.step() == 4);
			type("return-reason", "Lỗi in");
			type("return-bank-name", "ACB");
			type("return-bank-number", "123456");
			type("return-bank-holder", "A");
			OrdersFx.fire("return-submit");
			OrdersFx.waitToast("Không thể tạo đơn đổi trả: Số lượng trả vượt quá số còn lại");
			OrdersFx.waitToast("Đã tải lại hoá đơn HD0001");
			Fx.waitUntil("hoá đơn mới", () -> !view.busy() && view.draft() != null
					&& view.draft().lines().get(0).remainingQuantity() == 1 && view.step() == 1);
			assertNull(view.created());
			assertEquals(0, view.draft().quantity(0));
		}
	}
}
