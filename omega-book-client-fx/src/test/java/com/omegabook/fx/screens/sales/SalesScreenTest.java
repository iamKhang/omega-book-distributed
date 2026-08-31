package com.omegabook.fx.screens.sales;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Overlays;
import com.omegabook.fx.ui.Toasts;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyCode;

/** Màn hình Bán hàng với máy chủ giả: quét, báo giá, voucher, thanh toán, đơn tạm, ca thu ngân. */
class SalesScreenTest {

	private final FxRobot robot = new FxRobot();
	private SalesStub stub;
	private TestStage window;

	@BeforeAll
	static void toolkit() {
		// Robot gõ chậm hơn máy quét thật
		System.setProperty(ScanBuffer.MAX_GAP_PROPERTY, "3000");
		Fx.start();
	}

	@BeforeEach
	void open() throws Exception {
		stub = new SalesStub();
	}

	private SalesController show(boolean openSession) {
		if (openSession) {
			stub.withOpenSession();
		}
		stub.login(Permission.SALE_CREATE, Permission.CUSTOMER_EDIT);
		SalesScreen.reset();
		window = TestStage.show(SalesScreen::create);
		SalesController controller = SalesScreen.current();
		Fx.waitUntil("tải quầy", () -> text("#cash-state").contains("Quầy 1"));
		Fx.waitUntil("tải lưới", () -> robot.lookup("#product-SP001").tryQuery().isPresent());
		idle(controller);
		// Lần bấm đầu tiên vào cửa sổ mới (Monocle) có thể chỉ kích hoạt cửa sổ: bấm vào chỗ trống trước
		robot.clickOn("#order-info");
		Fx.run(controller::focusSearch);
		return controller;
	}

	@AfterEach
	void close() {
		if (window != null) {
			Fx.run(Overlays::hide);
			window.close();
		}
		stub.close();
		ClientContext.endSession();
		RegisterPreference.set(StubServer.STORE, null);
		SalesScreen.reset();
	}

	private String text(String query) {
		return Fx.call(() -> robot.lookup(query).tryQuery().map(node -> node instanceof Label label ? label.getText()
				: node instanceof TextField field ? field.getText() : String.valueOf(node)).orElse(""));
	}

	/** Toast nằm góc trên bên phải, có thể che ô cần bấm: xoá trước khi bấm. */
	private static void clearToasts() {
		Fx.run(() -> {
			javafx.scene.layout.VBox layer = (javafx.scene.layout.VBox) Overlays.modal().getScene().lookup("#toast-layer");
			if (layer != null) {
				layer.getChildren().clear();
			}
		});
	}

	private org.testfx.api.FxRobotInterface click(String query) {
		clearToasts();
		return robot.clickOn(query);
	}

	private org.testfx.api.FxRobotInterface doubleClick(String query) {
		clearToasts();
		return robot.doubleClickOn(query);
	}

	/** Bấm vào ô nhập và chắc chắn con trỏ ở đó (lần bấm đầu tiên vào cửa sổ có thể chỉ kích hoạt cửa sổ). */
	private void focus(String query) {
		click(query);
		Node node = robot.lookup(query).query();
		if (!Fx.call(node::isFocused)) {
			click(query);
		}
		Fx.waitUntil("con trỏ ở " + query, node::isFocused);
	}

	private static void idle(SalesController controller) {
		Fx.waitUntil("hàng đợi rảnh", () -> !controller.requests().isBusy());
	}

	private static String money(double value) {
		return SalesText.money(value);
	}

	private static boolean toast(String start) {
		return Fx.call(() -> Toasts.visible().stream().anyMatch(text -> text.startsWith(start)));
	}

	private void waitToast(String start) {
		try {
			Fx.waitUntil("toast", () -> toast(start));
		} catch (AssertionError e) {
			List<String> requests = stub.requests();
			throw new AssertionError("Không thấy toast \"" + start + "\", đang có " + Fx.call(Toasts::visible)
					+ ", yêu cầu cuối " + requests.subList(Math.max(0, requests.size() - 4), requests.size()), e);
		}
	}

	private void chooseWalkIn(SalesController controller) {
		click("#customer-default");
		Fx.waitUntil("chọn khách lẻ", () -> controller.order().hasCustomer());
	}

	private void chooseMember(SalesController controller) {
		focus("#customer-phone");
		robot.write(SalesStub.PHONE);
		try {
			Fx.waitUntil("tìm khách theo số điện thoại", () -> controller.order().hasCustomer());
		} catch (AssertionError e) {
			throw new AssertionError("ô SĐT: " + text("#customer-phone") + ", focus "
					+ Fx.call(() -> String.valueOf(window.stage().getScene().getFocusOwner())) + ", toast "
					+ Fx.call(Toasts::visible) + ", yêu cầu " + stub.requests(), e);
		}
		assertEquals("Trần Thị Bình", text("#customer-name"));
	}

	private void add(SalesController controller, String productId) {
		long before = Fx.call(() -> controller.order().quoteVersion());
		click("#product-" + productId);
		Fx.waitUntil("thêm " + productId, () -> controller.order().quoteVersion() > before);
		idle(controller);
	}

	@Test
	void scannerAddsLineWhereverFocusIs() {
		SalesController controller = show(false);
		Fx.run(() -> robot.lookup("#product-SP001").query().requestFocus());
		robot.write(SalesStub.BOOK.isbn()).type(KeyCode.ENTER);
		assertEquals("", Fx.call(() -> controller.scanner().pending()));
		waitToast("Bạn phải thêm thông tin khách hàng trước tiên");

		chooseWalkIn(controller);
		// Con trỏ không ở ô nhập chữ: máy quét vẫn thêm được hàng
		Fx.run(() -> robot.lookup("#customer-change").query().requestFocus());
		robot.write(SalesStub.BOOK.isbn()).type(KeyCode.ENTER);
		Fx.waitUntil("dòng SP001", () -> controller.order().cart().getOrDefault("SP001", 0) == 1);
		idle(controller);
		assertTrue(robot.lookup("#cart-line-SP001").tryQuery().isPresent());
		assertEquals(money(50_000), text("#sum-total"));

		// Trong ô tìm: mã đi vào ô, Enter thêm theo mã
		Fx.run(controller::focusSearch);
		robot.write(SalesStub.BOOK.isbn()).type(KeyCode.ENTER);
		Fx.waitUntil("SP001 x2", () -> controller.order().cart().getOrDefault("SP001", 0) == 2);
		assertEquals("", text("#sales-search"));

		// Mã sản phẩm gõ trong ô tìm, mã không có
		robot.write("sp002").type(KeyCode.ENTER);
		Fx.waitUntil("SP002", () -> controller.order().cart().containsKey("SP002"));
		robot.write("8930000000000").type(KeyCode.ENTER);
		waitToast("Không tìm thấy sản phẩm có mã, ISBN hoặc mã vạch 8930000000000");
		idle(controller);
		assertEquals(List.of(new CartItem("SP001", 2), new CartItem("SP002", 1)),
				Fx.call(() -> controller.order().items()));
	}

	@Test
	void quoteUpdatesTotalsAndQuantityEditing() {
		SalesController controller = show(false);
		chooseMember(controller);
		add(controller, "SP001");
		add(controller, "SP001");
		assertEquals(money(100_000), text("#sum-subtotal"));
		waitToast("Đã áp dụng khuyến mãi và giảm được " + money(10_000));
		assertEquals(money(10_000), text("#sum-order-discount"));
		assertEquals(money(90_000), text("#sum-total"));
		add(controller, "SP003");
		waitToast("Sản phẩm này được giảm " + money(10_000) + " trên 1 sản phẩm");
		assertEquals(money(10_000), text("#sum-line-discount"));
		assertEquals(money(153_000), text("#sum-total"));
		assertEquals("3", text("#cart-count"));

		// Sửa số lượng ngay trên dòng
		doubleClick("#qty-SP001").write("5").type(KeyCode.ENTER);
		Fx.waitUntil("số lượng 5", () -> controller.order().cart().get("SP001") == 5);
		idle(controller);
		assertEquals(money(288_000), text("#sum-total"));

		// Quá tồn kho: giỏ giữ nguyên, báo số còn
		doubleClick("#qty-SP001").write("11").type(KeyCode.ENTER);
		waitToast("Số lượng sản phẩm không đủ! Sản phẩm SP001 chỉ còn 10");
		idle(controller);
		assertEquals(5, Fx.call(() -> controller.order().cart().get("SP001")));
		assertEquals("5", text("#qty-SP001"));

		// Nút + / − và bỏ dòng
		click("#minus-SP003");
		Fx.waitUntil("hỏi xoá dòng", () -> robot.lookup("Xoá").tryQuery().isPresent());
		click("Xoá");
		Fx.waitUntil("bỏ SP003", () -> !controller.order().contains("SP003"));
		idle(controller);
		click("#plus-SP001");
		Fx.waitUntil("SP001 x6", () -> controller.order().cart().get("SP001") == 6);
		idle(controller);
		assertEquals(money(270_000), text("#sum-total"));
	}

	@Test
	void voucherRejectedThenApplied() {
		SalesController controller = show(false);
		chooseMember(controller);
		add(controller, "SP001");
		click("#voucher-input").write(SalesStub.VOUCHER_EXPIRED).type(KeyCode.ENTER);
		waitToast("Không áp dụng được mã voucher: " + SalesStub.VOUCHER_REASON);
		idle(controller);
		assertNull(Fx.call(() -> controller.order().voucherCode()));
		assertEquals(money(50_000), text("#sum-total"));

		// Chữ chưa áp dụng còn trong ô: chưa cho thanh toán
		robot.push(KeyCode.F9);
		waitToast("Mã voucher trong ô chưa được áp dụng");
		assertFalse(Fx.call(() -> controller.checkoutPanel().isOpen()));

		click("#voucher-clear");
		click("#voucher-input").write("tet2026").type(KeyCode.ENTER);
		waitToast("Đã áp dụng voucher " + SalesStub.VOUCHER_OK);
		idle(controller);
		assertEquals(SalesStub.VOUCHER_OK, Fx.call(() -> controller.order().voucherCode()));
		assertTrue(text("#voucher-chip").startsWith(SalesStub.VOUCHER_OK + " · −" + money(20_000)));
		assertEquals(money(20_000), text("#sum-voucher"));
		assertEquals(money(30_000), text("#sum-total"));

		click("#voucher-remove");
		waitToast("Đã bỏ mã voucher " + SalesStub.VOUCHER_OK);
		idle(controller);
		assertEquals(money(50_000), text("#sum-total"));
		assertFalse(stub.last("POST /api/sales/quote").contains(SalesStub.VOUCHER_OK));
	}

	@Test
	void checkoutWritesBill() throws Exception {
		SalesController controller = show(true);
		assertTrue(text("#cash-state").contains("ca CS0001"));
		chooseWalkIn(controller);
		add(controller, "SP001");
		robot.push(KeyCode.F9);
		Fx.waitUntil("mở bảng thanh toán", () -> controller.checkoutPanel().isOpen());
		assertEquals(money(50_000), text("#checkout-due"));
		// Chưa nhập tiền khách đưa
		robot.push(KeyCode.ENTER);
		Fx.waitUntil("báo thiếu tiền", () -> text("#checkout-problem").equals("Vui lòng nhập số tiền khách đã đưa!"));
		assertEquals(0, stub.count("POST /api/sales/checkout"));

		// Alt+3 = thêm một tờ 100.000; thêm tờ 20.000 (Alt+5) rồi bớt (Alt+Shift+5); nút bấm của tờ tiền
		robot.push(KeyCode.ALT, KeyCode.DIGIT3);
		Fx.waitUntil("một tờ 100k", () -> Double.valueOf(100_000).equals(controller.checkoutPanel().givenValue()));
		assertEquals("× 1", text("#note-count-100000"));
		assertEquals(money(50_000), text("#checkout-change"));
		assertEquals("Thối: 1 × 50.000", text("#checkout-change-notes"));
		robot.press(KeyCode.ALT).press(KeyCode.DIGIT5).release(KeyCode.DIGIT5).release(KeyCode.ALT);
		Fx.waitUntil("thêm tờ 20k", () -> Double.valueOf(120_000).equals(controller.checkoutPanel().givenValue()));
		assertEquals("Thối: 1 × 50.000, 1 × 20.000", text("#checkout-change-notes"));
		robot.press(KeyCode.ALT, KeyCode.SHIFT).press(KeyCode.DIGIT5).release(KeyCode.DIGIT5)
				.release(KeyCode.SHIFT, KeyCode.ALT);
		Fx.waitUntil("bớt tờ 20k", () -> Double.valueOf(100_000).equals(controller.checkoutPanel().givenValue()));
		Fx.run(() -> ((javafx.scene.control.Button) robot.lookup("#note-10000").query()).fire());
		Fx.waitUntil("nút tờ 10k", () -> Double.valueOf(110_000).equals(controller.checkoutPanel().givenValue()));
		Fx.run(() -> ((javafx.scene.control.Button) robot.lookup("#note-minus-10000").query()).fire());
		Fx.waitUntil("nút bớt 10k", () -> Double.valueOf(100_000).equals(controller.checkoutPanel().givenValue()));
		assertEquals(money(50_000), text("#checkout-change"));
		robot.push(KeyCode.ENTER);
		waitToast("Đã tạo thành công đơn hàng HD0001. Tiền trả lại: " + money(50_000));
		assertEquals(1, stub.count("POST /api/sales/checkout"));
		assertTrue(stub.last("POST /api/sales/checkout").contains("\"registerId\":\"Q01\""));
		assertTrue(stub.last("POST /api/sales/checkout").contains("\"moneyGiven\":100000"));
		assertFalse(Fx.call(() -> controller.checkoutPanel().isOpen()));
		assertFalse(Fx.call(() -> controller.order().hasCustomer()), "đơn mới sau khi thanh toán");
		assertTrue(robot.lookup("#last-sale").tryQuery().isPresent());

		Fx.waitUntil("xuất hoá đơn PDF", () -> controller.lastBillFile() != null);
		Path file = Fx.call(controller::lastBillFile);
		assertTrue(Files.size(file) > 0);
		assertEquals("HD0001.pdf", file.getFileName().toString());
		waitToast("Đã lưu hóa đơn tại");
		Files.deleteIfExists(file);

		// Nhấn lại nhanh không tạo thêm đơn
		chooseWalkIn(controller);
		add(controller, "SP002");
		robot.push(KeyCode.F9);
		Fx.waitUntil("mở bảng thanh toán", () -> controller.checkoutPanel().isOpen());
		robot.push(KeyCode.ALT, KeyCode.A);
		robot.push(KeyCode.ENTER).push(KeyCode.ENTER).push(KeyCode.ENTER);
		waitToast("Đã tạo thành công đơn hàng HD0002");
		idle(controller);
		assertEquals(2, stub.count("POST /api/sales/checkout"));
		assertTrue(stub.last("POST /api/sales/checkout").contains("\"paymentMethod\":\"ATM\""));
		Files.deleteIfExists(com.omegabook.client.print.BillPdfWriter.defaultDirectory().resolve("HD0002.pdf"));
	}

	@Test
	void checkoutWithStaleVoucherIsRejectedAndRequoted() {
		SalesController controller = show(true);
		chooseMember(controller);
		add(controller, "SP001");
		click("#voucher-input").write(SalesStub.VOUCHER_OK).type(KeyCode.ENTER);
		waitToast("Đã áp dụng voucher");
		idle(controller);
		stub.rejectVoucherAtCheckout = true;
		robot.push(KeyCode.F9);
		Fx.waitUntil("mở bảng thanh toán", () -> controller.checkoutPanel().isOpen());
		assertEquals(money(30_000), text("#checkout-due"));
		robot.push(KeyCode.ALT, KeyCode.DIGIT5);
		robot.push(KeyCode.ALT, KeyCode.DIGIT6);
		Fx.waitUntil("đủ 30k", () -> Double.valueOf(30_000).equals(controller.checkoutPanel().givenValue()));
		robot.push(KeyCode.ENTER);
		waitToast("Chưa thanh toán, đã bỏ mã voucher " + SalesStub.VOUCHER_OK);
		idle(controller);
		assertNull(Fx.call(() -> controller.order().voucherCode()));
		// Bảng còn mở, số tiền đã cập nhật, tiền khách đưa bị xoá để nhập lại
		assertTrue(Fx.call(() -> controller.checkoutPanel().isOpen()));
		assertEquals(money(50_000), text("#checkout-due"));
		assertNull(Fx.call(() -> controller.checkoutPanel().givenValue()));
		stub.rejectVoucherAtCheckout = false;
		robot.push(KeyCode.ALT, KeyCode.DIGIT4);
		robot.push(KeyCode.ENTER);
		waitToast("Đã tạo thành công đơn hàng");
		String checkout = stub.last("POST /api/sales/checkout");
		assertFalse(checkout.contains(SalesStub.VOUCHER_OK), checkout);
		assertTrue(checkout.contains("\"moneyGiven\":50000"), checkout);
	}

	@Test
	void draftSaveAndResume() {
		SalesController controller = show(false);
		chooseMember(controller);
		add(controller, "SP001");
		add(controller, "SP002");
		click("#voucher-input").write(SalesStub.VOUCHER_OK).type(KeyCode.ENTER);
		waitToast("Đã áp dụng voucher");
		idle(controller);

		robot.push(KeyCode.F2);
		Fx.waitUntil("hỏi lưu tạm", () -> robot.lookup("Lưu tạm").tryQuery().isPresent());
		robot.clickOn(robot.lookup(".dialog-pane .button").match(node -> "Lưu tạm".equals(
				((javafx.scene.control.Button) node).getText())).queryButton());
		waitToast("Đã lưu tạm thành công đơn hàng HDT001");
		Fx.waitUntil("tab đơn tạm", () -> robot.lookup("#draft-tab-HDT001").tryQuery().isPresent());
		idle(controller);
		assertTrue(Fx.call(() -> controller.order().isEmpty()));
		assertFalse(Fx.call(() -> controller.order().hasCustomer()));
		assertEquals(SalesStub.VOUCHER_OK, stub.drafts().get("HDT001").voucherCode());

		click("#draft-tab-HDT001");
		waitToast("Đã tải lên thông tin của hóa đơn HDT001");
		idle(controller);
		assertEquals("HDT001", Fx.call(() -> controller.order().draftId()));
		assertEquals(List.of(new CartItem("SP001", 1), new CartItem("SP002", 1)),
				Fx.call(() -> controller.order().items()));
		assertEquals(SalesStub.VOUCHER_OK, Fx.call(() -> controller.order().voucherCode()));
		assertEquals("Trần Thị Bình", text("#customer-name"));
		assertEquals("Đơn tạm HDT001", text("#order-info"));
		assertEquals(money(35_000), text("#sum-total"));

		// Huỷ đơn tạm đang mở: xoá trên server
		robot.push(KeyCode.F4);
		Fx.waitUntil("hỏi huỷ", () -> robot.lookup("Huỷ đơn").tryQuery().isPresent());
		robot.clickOn(robot.lookup(".dialog-pane .button").match(node -> "Huỷ đơn".equals(
				((javafx.scene.control.Button) node).getText())).queryButton());
		waitToast("Đã hủy thành công hóa đơn lưu tạm");
		idle(controller);
		assertTrue(stub.drafts().isEmpty());
		Fx.waitUntil("bỏ tab", () -> robot.lookup("#draft-tab-HDT001").tryQuery().isEmpty());
	}

	@Test
	void checkoutWithoutOpenShiftOpensShiftDialog() {
		SalesController controller = show(false);
		assertTrue(text("#cash-state").contains("chưa mở ca"));
		chooseWalkIn(controller);
		add(controller, "SP001");
		robot.push(KeyCode.F9);
		Fx.waitUntil("mở bảng thanh toán", () -> controller.checkoutPanel().isOpen());
		robot.push(KeyCode.ALT, KeyCode.DIGIT1);
		robot.push(KeyCode.ENTER);
		Fx.waitUntil("hộp thoại mở ca", () -> robot.lookup("#cash-dialog").tryQuery().isPresent());
		waitToast("Quầy 1 chưa mở ca. Vui lòng mở ca trước khi thanh toán");
		click("#count-100000").write("5");
		click("#form-ok");
		waitToast("Đã mở ca CS0002 tại Quầy 1, tiền đầu ca " + money(500_000));
		assertTrue(stub.sessionOpen());
		assertTrue(stub.last("POST /api/cash-sessions").contains("\"registerId\":\"Q01\""));
		Fx.waitUntil("thanh ca cập nhật", () -> text("#cash-state").contains("ca CS0002"));

		// Bảng thanh toán vẫn mở: xác nhận lại (Enter; trên Monocle lần bấm chuột đầu sau khi đóng hộp thoại chỉ
		// kích hoạt lại cửa sổ)
		assertTrue(Fx.call(() -> controller.checkoutPanel().isOpen()));
		robot.push(KeyCode.ENTER);
		waitToast("Đã tạo thành công đơn hàng HD0001");
		assertEquals(2, stub.count("POST /api/sales/checkout"));
	}

	@Test
	void blindCloseFlow() {
		SalesController controller = show(true);
		click("#cash-close");
		Fx.waitUntil("hộp thoại kết ca", () -> robot.lookup("#cash-kept").tryQuery().isPresent());
		Fx.waitUntil("tiền để lại mặc định", () -> text("#cash-kept").equals("500.000"));
		// Đếm mù: chưa thấy tiền phải có trước khi kết ca
		assertTrue(robot.lookup(node -> node instanceof Label label && label.getText() != null
				&& label.getText().startsWith("Tiền phải có:")).tryQuery().isEmpty());

		click("#count-500000").write("1");
		click("#count-200000").write("2");
		click("#count-50000").write("1");
		click("#count-20000").write("2");
		click("#count-5000").write("1");
		assertEquals("Tổng cộng: " + money(995_000), text("#cash-count-total"));
		click("#close-witness-id").write("NV0001");
		click("#close-witness-password").write("matkhau");
		click("#form-ok");
		Fx.waitUntil("không cho tự đồng kiểm", () -> robot.lookup("Người xác nhận phải là nhân viên khác")
				.tryQuery().isPresent());
		doubleClick("#close-witness-id").write("NV0002");
		click("#form-ok");
		Fx.waitUntil("hỏi kết ca", () -> robot.lookup("Sau khi kết ca không sửa lại được.").tryQuery().isPresent());
		robot.type(KeyCode.ENTER);
		Fx.waitUntil("kết quả kết ca", () -> robot.lookup("Đã kết ca CS0001").tryQuery().isPresent());
		String close = stub.last("POST /api/cash-sessions/CS0001/close");
		assertNotNull(close, stub.requests().toString());
		assertTrue(close.contains("\"witness\":{\"employeeId\":\"NV0002\""), close);
		assertTrue(close.contains("\"keptFloat\":500000"), close);
		assertTrue(robot.lookup(node -> node instanceof Label label && label.getText() != null
				&& label.getText().contains("Chênh lệch: Thiếu " + money(5_000))).tryQuery().isPresent());
		robot.type(KeyCode.ENTER);
		Fx.waitUntil("hỏi giải trình", () -> robot.lookup("#cash-explanation").tryQuery().isPresent());
		click("#cash-explanation").write("Thối nhầm");
		click("#form-ok");
		Fx.waitUntil("hỏi in phiếu", () -> robot.lookup("In phiếu").tryQuery().isPresent());
		click("Quay lại");
		assertTrue(stub.count("PUT /api/cash-sessions/CS0001/explanation") == 1);
		assertFalse(stub.sessionOpen());
		Fx.waitUntil("thanh ca: chưa mở ca", () -> text("#cash-state").contains("chưa mở ca"));
		assertNull(Fx.call(controller::logoutWarning));
	}

	@Test
	void shortcutSheetAndLogoutWarning() {
		SalesController controller = show(true);
		Fx.run(() -> robot.lookup("#product-SP001").query().requestFocus());
		robot.push(KeyCode.F1);
		Fx.waitUntil("bảng phím tắt", () -> robot.lookup("#shortcut-sheet").tryQuery().isPresent()
				&& Overlays.modal().isDisplay());
		Fx.run(Overlays::hide);
		Fx.waitUntil("đóng bảng", () -> !Overlays.modal().isDisplay());
		Node sheet = ShortcutSheet.content();
		assertNotNull(sheet);
		assertTrue(Fx.call(controller::logoutWarning).startsWith("Quầy 1 (ca CS0001) còn ca đang mở"));
	}

	@Test
	void orderSurvivesNavigationUntilNextLogin() {
		SalesController controller = show(false);
		chooseWalkIn(controller);
		Fx.run(() -> robot.lookup("#product-SP002").query().requestFocus());
		robot.push(KeyCode.ENTER);
		Fx.waitUntil("Enter trên ô sản phẩm", () -> controller.order().contains("SP002"));
		idle(controller);
		Node view = Fx.call(controller::view);
		// Mở màn hình khác rồi quay lại: cùng màn hình, giỏ hàng còn nguyên
		Fx.run(() -> ((javafx.scene.layout.StackPane) window.stage().getScene().getRoot()).getChildren().remove(view));
		Fx.waitUntil("gỡ phím tắt", () -> !controller.isAttached());
		assertTrue(Fx.call(() -> SalesScreen.create() == view));
		assertTrue(Fx.call(() -> controller.order().contains("SP002")));
		// Đăng nhập lại: màn hình mới
		stub.login(Permission.SALE_CREATE);
		assertFalse(Fx.call(() -> SalesScreen.create() == view));
	}
}
