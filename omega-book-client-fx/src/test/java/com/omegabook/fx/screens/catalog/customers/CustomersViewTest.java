package com.omegabook.fx.screens.catalog.customers;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.DatePicker;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Khách hàng với máy chủ giả: trùng số điện thoại báo dưới ô, khách mặc định không sửa được, quyền. */
class CustomersViewTest {

	private final FxRobot robot = new FxRobot();
	private final List<CustomerDto> customers = new CopyOnWriteArrayList<>(List.of(
			new CustomerDto("KH0000", "Khách vãng lai", "0000000000", 0, CustomerRank.NOTHING, true, Gender.MALE,
					LocalDate.of(2000, 1, 1), "—"),
			new CustomerDto("KH0001", "Trần Thị Bình", "0901234567", 1500, CustomerRank.SILVER, false,
					Gender.FEMALE, LocalDate.of(1995, 5, 20), "Quận 1")));
	private CatalogStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub();
		stub.on("GET", "/api/customers", (request, path) -> json(CatalogData.page(customers, c -> true,
				request.query())));
		stub.on("GET", "/api/customers/([^/]+)", (request, path) -> json(customers.stream()
				.filter(c -> c.customerId().equals(path.group(1))).findFirst().orElseThrow()));
	}

	@AfterEach
	void stop() {
		stub.close();
		Fx.run(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() != null)
				.toList().forEach(w -> ((Stage) w).close()));
	}

	private static CustomersView waitLoaded(TestStage window) {
		CustomersView view = window.content();
		Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);
		return view;
	}

	@Test
	void duplicatePhoneIsShownUnderThePhoneField() {
		stub.install(Permission.CUSTOMER_EDIT);
		stub.on("POST", "/api/customers", (request, path) -> CatalogStub.problem(409, "PHONE_NUMBER_IN_USE",
				"Số điện thoại 0901234567 đã được dùng cho khách hàng KH0001"));
		try (TestStage window = TestStage.show(CustomersView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			waitLoaded(window);
			robot.clickOn("#action-them-khach-hang");
			Fx.waitUntil("mở biểu mẫu", () -> robot.lookup("#form-ok").tryQuery()
					.map(n -> n.isVisible() && n.getScene().getWindow().isShowing()).orElse(false));
			robot.clickOn("#form-ok");
			Fx.waitUntil("báo ô trống", () -> robot.lookup("Chưa nhập số điện thoại").tryQuery().isPresent()
					&& robot.lookup("Chưa chọn ngày sinh của khách hàng").tryQuery().isPresent());
			assertTrue(stub.requests("POST", "/api/customers").isEmpty());

			Fx.run(() -> {
				text("#customer-name").setText("Lê Văn Cường");
				text("#customer-phone").setText("0901 234 567");
				robot.lookup("#customer-birthday").queryAs(DatePicker.class).setValue(LocalDate.of(1990, 2, 3));
				text("#customer-address").setText("Quận 3");
			});
			robot.clickOn("#form-ok");
			Fx.waitUntil("trùng số điện thoại", () -> robot
					.lookup("Số điện thoại 0901234567 đã được dùng cho khách hàng KH0001").tryQuery()
					.map(Node::isVisible).orElse(false));
			assertTrue(Fx.call(() -> robot.lookup("#customer-phone").query().getStyleClass().contains("ob-invalid")));
			assertTrue(stub.requests("POST", "/api/customers").get(0).text().contains("\"phoneNumber\":\"0901234567\""),
					"bỏ khoảng trắng trước khi gửi");
			assertTrue(robot.lookup("#customer-name").tryQuery().isPresent(), "biểu mẫu vẫn mở");
		}
	}

	@Test
	void defaultCustomerCannotBeEditedAndPermissionHidesActions() {
		stub.install(Permission.CUSTOMER_EDIT);
		try (TestStage window = TestStage.show(CustomersView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			CustomersView view = waitLoaded(window);
			open(view, 0);
			Fx.waitUntil("chi tiết khách mặc định", () -> robot.lookup("#action-sua").tryQuery()
					.map(n -> n.isVisible()).orElse(false) && robot.lookup("Khách vãng lai").tryQuery().isPresent());
			Fx.waitUntil("nút Sửa bị khoá", () -> robot.lookup("#action-sua").queryAs(Button.class).isDisabled());
		}
		stub.install();
		try (TestStage window = TestStage.show(CustomersView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			CustomersView view = waitLoaded(window);
			assertTrue(robot.lookup("#action-them-khach-hang").tryQuery().isEmpty());
			assertTrue(robot.lookup("#action-xuat-excel").tryQuery().isPresent());
			open(view, 1);
			String next = "Còn " + com.omegabook.client.format.Formats.number(8500) + " điểm để lên hạng "
					+ CustomerRank.GOLD.displayName();
			Fx.waitUntil("điểm tới hạng sau", () -> robot.lookup(next).tryQuery().isPresent());
			assertTrue(robot.lookup("#action-sua").tryQuery().isEmpty());
		}
	}

	private void open(CustomersView view, int index) {
		Fx.run(() -> {
			view.table().getSelectionModel().select(index);
			view.table().requestFocus();
		});
		robot.type(KeyCode.ENTER);
	}

	private TextInputControl text(String id) {
		return robot.lookup(id).queryAs(TextInputControl.class);
	}
}
