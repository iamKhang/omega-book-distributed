package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

/** Bán hàng thanh toán qua PayOS / MoMo với máy chủ giả: tạo mã QR, chờ, đã nhận tiền, huỷ, hết hạn, xác nhận tay. */
class GatewayCheckoutTest {

	private final FxRobot robot = new FxRobot();
	private SalesStub stub;
	private TestStage window;

	@BeforeAll
	static void toolkit() {
		System.setProperty(ScanBuffer.MAX_GAP_PROPERTY, "3000");
		System.setProperty(GatewayCheckout.POLL_PROPERTY, "150");
		Fx.start();
	}

	@AfterAll
	static void restore() {
		System.clearProperty(GatewayCheckout.POLL_PROPERTY);
	}

	@BeforeEach
	void open() throws Exception {
		stub = new SalesStub();
	}

	@AfterEach
	void close() throws Exception {
		if (window != null) {
			Fx.run(Overlays::hide);
			window.close();
		}
		stub.close();
		ClientContext.endSession();
		RegisterPreference.set(StubServer.STORE, null);
		SalesScreen.reset();
		for (int i = 1; i <= 3; i++) {
			Files.deleteIfExists(BillPdfWriter.defaultDirectory().resolve("HD000" + i + ".pdf"));
		}
	}

	private SalesController show(boolean gateways, Permission... permissions) {
		stub.gateways = gateways;
		stub.withOpenSession();
		stub.login(permissions.length == 0 ? new Permission[] { Permission.SALE_CREATE } : permissions);
		SalesScreen.reset();
		window = TestStage.show(SalesScreen::create);
		SalesController controller = SalesScreen.current();
		Fx.waitUntil("tải quầy", () -> text("#cash-state").contains("Quầy 1"));
		Fx.waitUntil("tải lưới", () -> robot.lookup("#product-SP001").tryQuery().isPresent());
		Fx.waitUntil("hàng đợi rảnh", () -> !controller.requests().isBusy());
		robot.clickOn("#order-info");
		Fx.run(controller::focusSearch);
		return controller;
	}

	private String text(String query) {
		return Fx.call(() -> robot.lookup(query).tryQuery().map(node -> node instanceof Label label ? label.getText()
				: node instanceof TextField field ? field.getText()
						: node instanceof Button button ? button.getText() : String.valueOf(node))
				.orElse(""));
	}

	private boolean visible(String query) {
		return Fx.call(() -> robot.lookup(query).tryQuery().map(Node::isVisible).orElse(false));
	}

	private static boolean toast(String start) {
		return Fx.call(() -> Toasts.visible().stream().anyMatch(text -> text.startsWith(start)));
	}

	private void waitToast(String start) {
		try {
			Fx.waitUntil("toast " + start, () -> toast(start));
		} catch (AssertionError e) {
			throw new AssertionError("Không thấy toast \"" + start + "\", đang có " + Fx.call(Toasts::visible), e);
		}
	}

	private void fire(String query) {
		Fx.run(() -> ((Button) robot.lookup(query).query()).fire());
	}

	/** Khách lẻ, một cuốn SP001 (50.000 ₫), mở bảng thanh toán. */
	private void cartAndOpen(SalesController controller) {
		Fx.run(() -> ((Button) robot.lookup("#customer-default").query()).fire());
		Fx.waitUntil("chọn khách lẻ", () -> controller.order().hasCustomer());
		long before = Fx.call(() -> controller.order().quoteVersion());
		fire("#product-SP001");
		Fx.waitUntil("thêm SP001", () -> controller.order().quoteVersion() > before);
		Fx.waitUntil("hàng đợi rảnh", () -> !controller.requests().isBusy());
		robot.push(KeyCode.F9);
		Fx.waitUntil("mở bảng thanh toán", () -> controller.checkoutPanel().isOpen());
	}

	private GatewayPane pane(SalesController controller) {
		return Fx.call(() -> controller.checkoutPanel().gateway());
	}

	private void waitStatus(SalesController controller, String start) {
		try {
			Fx.waitUntil("trạng thái " + start, () -> controller.checkoutPanel().gateway().statusText().startsWith(start));
		} catch (AssertionError e) {
			throw new AssertionError("Trạng thái: " + Fx.call(() -> controller.checkoutPanel().gateway().statusText())
					+ ", yêu cầu " + stub.requests(), e);
		}
	}

	@Test
	void gatewayButtonsHiddenWhenServerHasNoProvider() {
		SalesController controller = show(false);
		cartAndOpen(controller);
		assertFalse(visible("#pay-payos"));
		assertFalse(visible("#pay-momo"));
		robot.push(KeyCode.ALT, KeyCode.P);
		assertEquals("CASH", Fx.call(() -> controller.checkoutPanel().method().name()));
	}

	@Test
	void payosQrPaidCompletesOrderAndPrintsBill() throws Exception {
		SalesController controller = show(true);
		cartAndOpen(controller);
		Fx.waitUntil("nút PayOS", () -> robot.lookup("#pay-payos").query().isVisible());
		assertTrue(visible("#pay-momo"));
		robot.push(KeyCode.ALT, KeyCode.P);
		Fx.waitUntil("chọn PayOS", () -> controller.checkoutPanel().method().name().equals("PAYOS"));
		assertEquals("Tạo mã QR", text("#checkout-confirm"));
		assertFalse(Fx.call(() -> robot.lookup("#cash-notes").query().getParent().isVisible()));
		robot.push(KeyCode.ENTER);
		waitStatus(controller, "Đang chờ khách thanh toán…");
		assertTrue(Fx.call(() -> pane(controller).qrShown()));
		Fx.waitUntil("đếm ngược", () -> controller.checkoutPanel().gateway().countdownText().startsWith("Mã hết hạn sau"));
		String created = stub.last("POST /api/payment-attempts");
		assertTrue(created.contains("\"paymentMethod\":\"PAYOS\"") && created.contains("\"registerId\":\"Q01\""),
				created);
		assertFalse(created.contains("moneyGiven\":5"), created);
		// Đang chờ: không đổi được hình thức, không bấm xác nhận lại, không tạo đơn ở /checkout
		robot.push(KeyCode.ALT, KeyCode.T);
		robot.push(KeyCode.ENTER);
		assertEquals("PAYOS", Fx.call(() -> controller.checkoutPanel().method().name()));
		assertEquals(1, stub.count("POST /api/payment-attempts"));
		assertEquals(0, stub.count("POST /api/sales/checkout"));
		assertTrue(Fx.call(controller::updateBlocker) != null);

		stub.pay(stub.lastAttempt());
		waitToast("Đã tạo thành công đơn hàng HD0001");
		assertFalse(Fx.call(() -> controller.checkoutPanel().isOpen()));
		assertFalse(Fx.call(() -> controller.order().hasCustomer()), "đơn mới sau khi thanh toán");
		Fx.waitUntil("hoá đơn", () -> text("#last-sale-text").contains("Chuyển khoản (PayOS)"));
		Fx.waitUntil("xuất hoá đơn PDF", () -> controller.lastBillFile() != null);
		assertEquals(0, stub.count("POST /api/payment-attempts/TT0001/cancel"));
	}

	@Test
	void cancelRegenerateAndExpiry() {
		SalesController controller = show(true);
		cartAndOpen(controller);
		Fx.waitUntil("nút MoMo", () -> robot.lookup("#pay-momo").query().isVisible());
		robot.push(KeyCode.ALT, KeyCode.M);
		robot.push(KeyCode.ENTER);
		waitStatus(controller, "Đang chờ khách thanh toán…");
		Fx.waitUntil("môi trường thử", () -> robot.lookup("#gateway-sandbox").query().isVisible());

		// Huỷ mã (Alt+X)
		robot.push(KeyCode.ALT, KeyCode.X);
		waitStatus(controller, "Đã huỷ mã");
		assertEquals(PaymentAttemptStatus.CANCELLED, stub.attempt("TT0001").status);
		assertFalse(Fx.call(() -> pane(controller).qrShown()));

		// Tạo lại mã (Alt+R)
		robot.push(KeyCode.ALT, KeyCode.R);
		Fx.waitUntil("mã mới", () -> stub.attempt("TT0002") != null);
		waitStatus(controller, "Đang chờ khách thanh toán…");

		// Hết hạn: server báo EXPIRED khi hỏi
		stub.attempt("TT0002").status = PaymentAttemptStatus.EXPIRED;
		waitStatus(controller, "Mã đã hết hạn");
		assertTrue(visible("#gateway-regenerate"));
		assertEquals("Tạo lại mã QR", text("#checkout-confirm"));
		robot.push(KeyCode.ENTER);
		Fx.waitUntil("mã thứ ba", () -> stub.attempt("TT0003") != null);
		waitStatus(controller, "Đang chờ khách thanh toán…");

		// Quay lại (Esc) khi mã đang chờ: huỷ mã
		Fx.run(() -> ((Button) robot.lookup("#checkout-back").query()).fire());
		Fx.waitUntil("huỷ khi đóng bảng", () -> stub.attempt("TT0003").status == PaymentAttemptStatus.CANCELLED);
		assertTrue(Fx.call(() -> controller.order().hasCustomer()), "giỏ hàng còn nguyên");
		assertEquals(0, stub.count("POST /api/sales/checkout"));
	}

	@Test
	void gatewayErrorAndPaidWithoutBill() {
		SalesController controller = show(true);
		cartAndOpen(controller);
		Fx.waitUntil("nút PayOS", () -> robot.lookup("#pay-payos").query().isVisible());
		robot.push(KeyCode.ALT, KeyCode.P);
		stub.gatewayDown = true;
		robot.push(KeyCode.ENTER);
		Fx.waitUntil("báo lỗi cổng", () -> text("#checkout-problem")
				.equals("Không tạo được mã thanh toán: Cổng thanh toán không trả lời kịp"));
		assertEquals("Tạo mã QR", text("#checkout-confirm"));

		stub.gatewayDown = false;
		robot.push(KeyCode.ENTER);
		waitStatus(controller, "Đang chờ khách thanh toán…");
		// Tiền về nhưng server không tạo được hoá đơn (vd. hết hàng): không báo thành công, chỉ đối soát
		stub.lastAttempt().status = PaymentAttemptStatus.PAID;
		waitStatus(controller, "Đã nhận tiền nhưng chưa tạo được hoá đơn");
		Fx.waitUntil("báo đối soát", () -> text("#checkout-problem").contains("Đối soát thanh toán"));
		assertTrue(Fx.call(() -> controller.checkoutPanel().isOpen()));
		assertTrue(Fx.call(() -> controller.order().hasCustomer()));
	}

	@Test
	void manualConfirmNeedsManagerWithoutPermission() {
		SalesController controller = show(true);
		cartAndOpen(controller);
		Fx.waitUntil("nút PayOS", () -> robot.lookup("#pay-payos").query().isVisible());
		robot.push(KeyCode.ALT, KeyCode.P);
		robot.push(KeyCode.ENTER);
		waitStatus(controller, "Đang chờ khách thanh toán…");
		robot.push(KeyCode.ALT, KeyCode.N);
		Fx.waitUntil("hộp thoại xác nhận tay", () -> robot.lookup("#manual-approver-id").tryQuery().isPresent());
		Fx.run(() -> {
			((TextField) robot.lookup("#manual-note").query()).setText("Đã thấy tiền vào tài khoản lúc 10:42");
			((TextField) robot.lookup("#manual-approver-id").query()).setText("NV0002");
			((TextField) robot.lookup("#manual-approver-password").query()).setText("matkhau");
		});
		fire("#form-ok");
		waitToast("Đã tạo thành công đơn hàng HD0001");
		String body = stub.last("POST /api/payment-attempts/TT0001/manual-confirm");
		assertTrue(body.contains("\"approver\":{\"employeeId\":\"NV0002\""), body);
		assertTrue(body.contains("10:42"), body);
	}

	@Test
	void managerConfirmsWithoutApprover() {
		SalesController controller = show(true, Permission.SALE_CREATE, Permission.PAYMENT_MANUAL_CONFIRM);
		cartAndOpen(controller);
		Fx.waitUntil("nút PayOS", () -> robot.lookup("#pay-payos").query().isVisible());
		robot.push(KeyCode.ALT, KeyCode.P);
		robot.push(KeyCode.ENTER);
		waitStatus(controller, "Đang chờ khách thanh toán…");
		robot.push(KeyCode.ALT, KeyCode.N);
		Fx.waitUntil("hộp thoại xác nhận tay", () -> robot.lookup("#manual-note").tryQuery().isPresent());
		assertFalse(robot.lookup("#manual-approver-id").tryQuery().isPresent());
		Fx.run(() -> robot.lookup("#form-ok").queryButton().fire());
		Fx.waitUntil("bắt nhập bằng chứng", () -> robot.lookup("#manual-note").tryQuery().isPresent()
				&& stub.count("POST /api/payment-attempts/TT0001/manual-confirm") == 0);
		Fx.run(() -> {
			javafx.scene.Scene dialog = robot.lookup("#form-ok").queryButton().getScene();
			robot.from(dialog.getRoot()).lookup((java.util.function.Predicate<Node>) node -> node instanceof Button b && "Đóng".equals(b.getText()))
					.queryButton().fire();
		});
		// Đóng hộp thoại: tiếp tục chờ
		waitStatus(controller, "Đang chờ khách thanh toán…");
		stub.pay(stub.lastAttempt());
		waitToast("Đã tạo thành công đơn hàng HD0001");
	}
}
