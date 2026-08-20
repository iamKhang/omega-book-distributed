package com.omegabook.fx.screens.catalog;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.brands.BrandsView;
import com.omegabook.fx.screens.catalog.suppliers.SuppliersView;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.view.ListDetailView;

import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Thương hiệu và nhà cung cấp với máy chủ giả: thêm mới, chi tiết, quyền. */
class BrandsSuppliersViewTest {

	private final FxRobot robot = new FxRobot();
	private final List<BrandDto> brands = new CopyOnWriteArrayList<>(List.of(new BrandDto("TH01", "Thiên Long",
			"Việt Nam")));
	private CatalogStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub();
		stub.on("GET", "/api/brands", (r, p) -> json(brands));
		stub.on("GET", "/api/products", (r, p) -> json(LocalPage.of(List.of(), 0, 1)));
		stub.on("GET", "/api/suppliers", (r, p) -> json(List.of(new SupplierDto("NCC01", "NXB Trẻ",
				"161B Lý Chính Thắng", "028 3931 6289", "info@nxbtre.vn", "0301234567", 30, 45))));
	}

	@AfterEach
	void stop() {
		stub.close();
		Fx.run(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() != null)
				.toList().forEach(w -> ((Stage) w).close()));
	}

	private static void waitLoaded(ListDetailView<?, ?> view) {
		Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get() && !view.table().getItems().isEmpty());
	}

	@Test
	void createsBrandAndShowsOnlyTheNewOne() {
		stub.install(Permission.BRAND_EDIT);
		stub.on("POST", "/api/brands", (r, p) -> {
			BrandDto brand = new BrandDto("TH02", "Hồng Hà", "Việt Nam");
			brands.add(brand);
			return json(brand);
		});
		try (TestStage window = TestStage.show(BrandsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			BrandsView view = window.content();
			waitLoaded(view);
			robot.clickOn("#action-them-thuong-hieu");
			Fx.waitUntil("mở biểu mẫu", () -> robot.lookup("#form-ok").tryQuery()
					.map(n -> n.isVisible() && n.getScene().getWindow().isShowing()).orElse(false));
			robot.clickOn("#form-ok");
			Fx.waitUntil("báo ô trống", () -> robot.lookup("#brand-name").query().getStyleClass().contains("ob-invalid"));
			assertTrue(stub.requests("POST", "/api/brands").isEmpty());
			Fx.run(() -> {
				robot.lookup("#brand-name").queryAs(TextInputControl.class).setText("Hồng Hà");
				robot.lookup("#brand-country").queryAs(TextInputControl.class).setText("Việt Nam");
			});
			robot.clickOn("#form-ok");
			Fx.waitUntil("đã thêm", () -> Toasts.visible().stream().anyMatch(t -> t.contains("TH02")));
			assertTrue(stub.requests("POST", "/api/brands").get(0).text().contains("\"name\":\"Hồng Hà\""));
			Fx.waitUntil("tìm thương hiệu mới", () -> stub.requests("GET", "/api/brands").stream()
					.anyMatch(r -> "TH02".equals(r.param("search"))));
		}
	}

	@Test
	void supplierDetailShowsTermsAndPermissionHidesEditing() {
		stub.install();
		try (TestStage window = TestStage.show(SuppliersView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			SuppliersView view = window.content();
			waitLoaded(view);
			assertTrue(robot.lookup("#action-them-nha-cung-cap").tryQuery().isEmpty());
			Fx.run(() -> {
				view.table().getSelectionModel().select(0);
				view.table().requestFocus();
			});
			robot.type(KeyCode.ENTER);
			Fx.waitUntil("chi tiết", () -> robot.lookup("45 ngày").tryQuery().isPresent()
					&& robot.lookup("30%").tryQuery().isPresent());
			assertTrue(robot.lookup("#action-sua").tryQuery().isEmpty());
		}
		stub.install(Permission.SUPPLIER_EDIT);
		try (TestStage window = TestStage.show(SuppliersView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			waitLoaded(window.content());
			assertTrue(robot.lookup("#action-them-nha-cung-cap").tryQuery().isPresent());
		}
	}
}
