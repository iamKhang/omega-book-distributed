package com.omegabook.fx.screens.catalog.products;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static com.omegabook.fx.screens.catalog.CatalogStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Overlays;

import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.TextInputControl;
import javafx.scene.input.KeyCode;
import javafx.stage.Window;

/** Màn hình Sản phẩm với máy chủ giả: tìm và chia trang, thêm/sửa (lỗi ISBN dưới ô), ảnh, quyền. */
class ProductsViewTest {

	private final FxRobot robot = new FxRobot();
	private CatalogStub stub;
	private final List<ProductDto> products = new CopyOnWriteArrayList<>(CatalogData.books(120));

	@TempDir
	Path temp;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub();
		stub.on("GET", "/api/brands", (request, path) -> json(List.of()));
		stub.on("GET", "/api/products", (request, path) -> {
			String name = request.param("name");
			String id = request.param("id");
			return json(CatalogData.page(products,
					product -> (name == null || product.name().toLowerCase().contains(name.toLowerCase()))
							&& (id == null || product.productId().startsWith(id)),
					request.query()));
		});
		stub.on("GET", "/api/products/([^/]+)", (request, path) -> json(find(path.group(1))));
		stub.on("GET", "/api/products/([^/]+)/stock", (request, path) -> json(List.of()));
		stub.on("GET", "/api/products/([^/]+)/image", (request, path) -> CatalogStub.bytes(CatalogData.png(40, 30),
				"image/png"));
		stub.on("GET", "/api/products/([^/]+)/images/([^/]+)",
				(request, path) -> CatalogStub.bytes(CatalogData.png(60, 40), "image/png"));
	}

	private ProductDto find(String id) {
		return products.stream().filter(product -> product.productId().equals(id)).findFirst().orElseThrow();
	}

	@AfterEach
	void stop() {
		stub.close();
		// Hộp thoại còn mở khi test hỏng
		Fx.run(() -> Window.getWindows().stream()
				.filter(w -> w instanceof javafx.stage.Stage s && s.getOwner() != null).toList()
				.forEach(w -> ((javafx.stage.Stage) w).close()));
	}

	private static ProductsView waitLoaded(TestStage window) {
		ProductsView view = window.content();
		Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get() && !view.table().getItems().isEmpty());
		return view;
	}

	@Test
	void searchesByNameOrCodeAndPages() {
		stub.install(Permission.PRODUCT_EDIT);
		try (TestStage window = TestStage.show(ProductsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ProductsView view = waitLoaded(window);
			assertEquals(50, Fx.call(() -> view.table().getItems().size()));
			assertTrue(Fx.call(() -> view.pageInfo().getText()).contains("120"), Fx.call(() -> view.pageInfo().getText()));

			robot.clickOn("#list-next");
			Fx.waitUntil("trang 2", () -> view.currentPage() == 1 && !view.loadingProperty().get());
			assertEquals("SP0051", Fx.call(() -> view.table().getItems().get(0).productId()));

			robot.clickOn("#list-search").write("số 11").type(KeyCode.ENTER);
			Fx.waitUntil("tìm theo tên", () -> !view.loadingProperty().get() && view.currentPage() == 0
					&& view.table().getItems().size() == 11);
			assertTrue(stub.requests("GET", "/api/products").stream().anyMatch(r -> "số 11".equals(r.param("name"))));

			robot.clickOn("#list-search").eraseText(10).write("SP0007").type(KeyCode.ENTER);
			Fx.waitUntil("tìm theo mã", () -> !view.loadingProperty().get() && view.table().getItems().size() == 1);
			assertTrue(stub.requests("GET", "/api/products").stream()
					.anyMatch(r -> "SP0007".equals(r.param("id")) && r.param("name") == null));
		}
	}

	@Test
	void createShowsIsbnErrorsOnTheField() {
		stub.install(Permission.PRODUCT_EDIT);
		List<String> created = new ArrayList<>();
		stub.on("POST", "/api/products", (request, path) -> {
			if (created.isEmpty()) {
				created.add("lần 1");
				return problem(400, "VALIDATION_FAILED", "Dữ liệu không hợp lệ",
						Map.of("isbn", "ISBN " + CatalogData.ISBN + " đã dùng cho SP0001"));
			}
			ProductDto product = CatalogData.book("SP0121", "Mắt biếc", List.of());
			products.add(product);
			return json(product);
		});
		try (TestStage window = TestStage.show(ProductsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ProductsView view = waitLoaded(window);
			robot.clickOn("#action-them-san-pham");
			Fx.waitUntil("mở biểu mẫu", () -> robot.lookup("#product-name").tryQuery().isPresent());
			Fx.run(() -> {
				text("#product-name").setText("Mắt biếc");
				text("#product-isbn").setText("123");
				robot.lookup("#product-price").queryAs(MoneyField.class).setValue(86000.0);
				text("#product-vat").setText("5");
				text("#book-author").setText("Nguyễn Nhật Ánh");
				text("#book-publisher").setText("NXB Trẻ");
				text("#book-publish-year").setText("2019");
				text("#book-pages").setText("300");
				text("#book-language").setText("Tiếng Việt");
			});
			robot.clickOn("#form-ok");
			Fx.waitUntil("lỗi ISBN trên máy", () -> robot.lookup("ISBN phải có 10 hoặc 13 chữ số (đang có 3)")
					.tryQuery().map(Node::isVisible).orElse(false));
			assertTrue(invalid("#product-isbn"));
			assertTrue(stub.requests("POST", "/api/products").isEmpty(), "sai trên máy thì chưa gửi");

			Fx.run(() -> text("#product-isbn").setText("0-306-40615-2"));
			robot.clickOn("#form-ok");
			Fx.waitUntil("lỗi ISBN từ server", () -> robot.lookup("ISBN " + CatalogData.ISBN + " đã dùng cho SP0001")
					.tryQuery().map(Node::isVisible).orElse(false));
			assertTrue(invalid("#product-isbn"));
			assertTrue(robot.lookup("#product-editor").tryQuery().isPresent(), "biểu mẫu vẫn mở");
			assertTrue(stub.requests("POST", "/api/products").get(0).text().contains("\"isbn\":\"0-306-40615-2\""));

			robot.clickOn("#form-ok");
			Fx.waitUntil("đóng biểu mẫu", () -> robot.lookup("#product-editor").tryQuery().isEmpty());
			Fx.waitUntil("danh sách chỉ còn sản phẩm mới", () -> !view.loadingProperty().get()
					&& view.table().getItems().size() == 1
					&& view.table().getItems().get(0).productId().equals("SP0121"));
		}
	}

	@Test
	void editAddsAndReordersImagesThroughTheApi() {
		stub.install(Permission.PRODUCT_EDIT);
		products.set(0, CatalogData.book("SP0001", "Sách số 1", List.of("img1", "img2")));
		stub.on("PUT", "/api/products/SP0001", (request, path) -> json(find("SP0001")));
		stub.on("POST", "/api/products/SP0001/images",
				(request, path) -> json(new ProductImageDto("img3", 2, "image/png", request.body().length, 50, 50)));
		stub.on("PUT", "/api/products/SP0001/images/order", (request, path) -> {
			products.set(0, CatalogData.book("SP0001", "Sách số 1", List.of("img3", "img1", "img2")));
			return json(List.of());
		});
		Path file = CatalogData.pngFile(temp, "moi.png", 120, 80);
		try (TestStage window = TestStage.show(ProductsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ProductsView view = waitLoaded(window);
			Fx.run(() -> {
				view.table().getSelectionModel().select(0);
				view.table().requestFocus();
			});
			robot.type(KeyCode.ENTER);
			Fx.waitUntil("mở chi tiết", () -> Overlays.modal().isDisplay() && robot.lookup("#action-sua")
					.tryQuery().map(button -> !button.isDisabled()).orElse(false));
			// Chân ngăn kéo nằm dưới mép màn hình ảo của Monocle (cửa sổ test cao hơn màn hình): bấm bằng fire()
			fireLater("#action-sua");
			Fx.waitUntil("mở biểu mẫu", () -> robot.lookup("#gallery-editor").tryQuery().isPresent());
			ProductGallery gallery = robot.lookup("#gallery-editor").queryAs(ProductGallery.class);
			Fx.waitUntil("tải ảnh đã lưu", () -> gallery.items().stream().allMatch(ProductGallery.Item::loaded));

			Fx.run(() -> gallery.addFiles(List.of(file)));
			Fx.waitUntil("thêm ảnh", () -> gallery.items().size() == 3 && !gallery.readingProperty().get());
			assertEquals(2, Fx.call(gallery::selectedIndex), "ảnh mới được chọn");
			robot.clickOn("#gallery-main");
			Fx.waitUntil("ảnh mới thành ảnh chính", () -> gallery.items().get(0).isNew());
			assertTrue(Fx.call(gallery::hasChanges));
			assertTrue(stub.requests("POST", "/api/products/SP0001/images").isEmpty(), "chưa lưu thì chưa gửi ảnh");

			robot.clickOn("#form-ok");
			Fx.waitUntil("đóng biểu mẫu", () -> robot.lookup("#product-editor").tryQuery().isEmpty());
			List<String> calls = stub.requests().stream().map(r -> r.method() + " " + r.path())
					.filter(r -> !r.startsWith("GET")).toList();
			assertEquals(List.of("PUT /api/products/SP0001", "POST /api/products/SP0001/images",
					"PUT /api/products/SP0001/images/order"), calls);
			assertTrue(stub.requests("PUT", "/api/products/SP0001/images/order").get(0).text()
					.contains("[\"img3\",\"img1\",\"img2\"]"));
			assertFalse(stub.requests().stream().anyMatch(r -> r.method().equals("DELETE")));
		}
	}

	@Test
	void withoutPermissionEditActionsAreHidden() {
		stub.install();
		try (TestStage window = TestStage.show(ProductsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ProductsView view = waitLoaded(window);
			assertTrue(robot.lookup("#action-them-san-pham").tryQuery().isEmpty());
			assertTrue(robot.lookup("#action-nhap-tu-excel").tryQuery().isEmpty());
			assertTrue(robot.lookup("#action-xuat-excel").tryQuery().isPresent());
			Fx.run(() -> {
				view.table().getSelectionModel().select(0);
				view.table().requestFocus();
			});
			robot.type(KeyCode.ENTER);
			Fx.waitUntil("mở chi tiết", () -> robot.lookup("#action-in-tem-ma-vach").tryQuery().isPresent());
			assertTrue(robot.lookup("#action-sua").tryQuery().isEmpty());
		}
		stub.install(Permission.PRODUCT_IMPORT);
		try (TestStage window = TestStage.show(ProductsView::new)) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			waitLoaded(window);
			assertTrue(robot.lookup("#action-nhap-tu-excel").tryQuery().isPresent());
			assertTrue(robot.lookup("#action-them-san-pham").tryQuery().isEmpty());
			assertFalse(Fx.call(() -> robot.lookup("#action-nhap-tu-excel").queryAs(Button.class).isDisabled()));
		}
	}

	/** Bấm nút mà không chờ (nút mở hộp thoại chặn). */
	private void fireLater(String id) {
		Button button = Fx.call(() -> robot.lookup(id).queryAs(Button.class));
		javafx.application.Platform.runLater(button::fire);
	}

	private TextInputControl text(String id) {
		return robot.lookup(id).queryAs(TextInputControl.class);
	}

	private boolean invalid(String id) {
		return Fx.call(() -> robot.lookup(id).query().getStyleClass().contains("ob-invalid"));
	}
}
