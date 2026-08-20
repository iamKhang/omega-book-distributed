package com.omegabook.fx.screens.catalog.importer;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.RandomAccessFile;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportImageDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogFiles;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.ToggleButton;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.stage.Stage;
import javafx.stage.Window;

/** Trình nhập Excel với máy chủ giả: tải lên, xem trước (lọc, dòng lỗi, ảnh), ghi, file lỗi; lỗi cả file. */
class ImportWizardTest {

	private static final byte[] ERRORS_FILE = { 1, 2, 3, 4 };

	private final FxRobot robot = new FxRobot();
	private CatalogStub stub;

	@TempDir
	Path temp;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub().install(Permission.PRODUCT_IMPORT);
		CatalogFiles.use(new CatalogFiles.Picker() {
			@Override
			public Path saveExcel(Node owner, String suggestedName) {
				return temp.resolve(suggestedName);
			}

			@Override
			public Path savePdf(Node owner, String suggestedName) {
				return temp.resolve(suggestedName);
			}

			@Override
			public Path openExcel(Node owner) {
				return null;
			}

			@Override
			public List<Path> openImages(Node owner) {
				return List.of();
			}
		});
	}

	@AfterEach
	void stop() {
		CatalogFiles.use(null);
		stub.close();
		Fx.run(() -> Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() != null)
				.toList().forEach(w -> ((Stage) w).close()));
	}

	private static ProductImportRowDto row(String sheet, int number, ProductImportOutcome outcome, String name,
			Map<String, List<String>> errors, String productId, int images) {
		ProductKind kind = sheet.equals("Sach") ? ProductKind.BOOK : ProductKind.STATIONERY;
		List<ProductImportImageDto> list = images == 0 ? List.of()
				: List.of(new ProductImportImageDto(0, "image/png", 100, 60, 40));
		return new ProductImportRowDto(sheet, number, kind, outcome, name,
				Map.of(kind == ProductKind.BOOK ? "isbn" : "barcode", "978030640615" + number, "price", "86000"),
				errors, Map.of(), productId, list);
	}

	private static ProductImportDto validated() {
		return new ProductImportDto("IMP1", "sach-moi.xlsx", "NV0001", "An", ProductImportStatus.VALIDATED,
				LocalDateTime.now(), null, LocalDateTime.now().plusHours(24), 3, 1, 1, 1, 0, 0, 0, null,
				List.of(row("Sach", 2, ProductImportOutcome.CREATE, "Mắt biếc", Map.of(), null, 1),
						row("Sach", 3, ProductImportOutcome.ERROR, "Sách lỗi",
								Map.of("isbn", List.of("ISBN sai số kiểm tra")), null, 0),
						row("VanPhongPham", 2, ProductImportOutcome.SKIP, "Bút bi", Map.of(), "SP0005", 0)));
	}

	private static ProductImportDto committed() {
		return new ProductImportDto("IMP1", "sach-moi.xlsx", "NV0001", "An", ProductImportStatus.COMMITTED,
				LocalDateTime.now(), LocalDateTime.now(), LocalDateTime.now().plusHours(24), 3, 1, 1, 1, 0, 1, 0,
				null,
				List.of(row("Sach", 2, ProductImportOutcome.CREATED, "Mắt biếc", Map.of(), "SP0200", 1),
						row("Sach", 3, ProductImportOutcome.ERROR, "Sách lỗi",
								Map.of("isbn", List.of("ISBN sai số kiểm tra")), null, 0),
						row("VanPhongPham", 2, ProductImportOutcome.SKIP, "Bút bi", Map.of(), "SP0005", 0)));
	}

	/** Mở trình nhập không chặn (để test điều khiển). */
	private ImportWizard open(TestStage window) {
		OmegaBookApi api = ClientContext.api();
		ImportWizard wizard = Fx.call(() -> ImportWizard.create(window.content(), api));
		Fx.run(() -> wizard.dialog().show());
		Fx.waitUntil("mở trình nhập", () -> robot.lookup("#import-wizard").tryQuery().isPresent());
		return wizard;
	}

	@Test
	void uploadsPreviewsCommitsAndDownloadsErrors() throws Exception {
		stub.on("POST", "/api/product-imports", (request, path) -> json(validated()));
		stub.on("GET", "/api/product-imports/IMP1/rows/Sach/2/images/0",
				(request, path) -> CatalogStub.bytes(CatalogData.png(60, 40), "image/png"));
		stub.on("POST", "/api/product-imports/IMP1/commit", (request, path) -> json(committed()));
		stub.on("GET", "/api/product-imports/IMP1/errors.xlsx",
				(request, path) -> CatalogStub.bytes(ERRORS_FILE, OmegaBookApi.XLSX));
		Path file = Files.write(temp.resolve("sach-moi.xlsx"), new byte[] { 80, 75, 3, 4 });
		try (TestStage window = TestStage.show(() -> new Label("chủ"))) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ImportWizard wizard = open(window);
			assertTrue(Fx.call(() -> robot.lookup("#import-step-1").query().getStyleClass().contains("active")));

			Fx.run(() -> wizard.upload(file));
			Fx.waitUntil("xem trước", () -> wizard.current() != null);
			assertEquals(1, stub.requests("POST", "/api/product-imports").size());
			assertTrue(Fx.call(() -> robot.lookup("#import-step-2").query().getStyleClass().contains("active")));
			assertTrue(Fx.call(() -> robot.lookup("#import-summary").queryAs(Label.class).getText())
					.startsWith("3 dòng có dữ liệu: 1 hợp lệ"));
			assertEquals("Nhập 1 dòng hợp lệ", Fx.call(() -> robot.lookup("#import-commit").queryAs(
					javafx.scene.control.Button.class).getText()));
			// Nội dung thẻ chỉ vào cảnh sau lần dàn trang đầu của TabPane
			Fx.waitUntil("bảng sách", () -> robot.lookup("#import-table-books").tryQuery().isPresent());
			TableView<ProductImportRowDto> books = Fx.call(() -> robot.lookup("#import-table-books").queryAs(TableView.class));
			assertEquals(2, Fx.call(() -> books.getItems().size()));

			// Lọc dòng lỗi: chỉ còn dòng 3, thông báo ghi rõ cột
			Fx.run(() -> robot.lookup("#import-filter-errors").queryAs(ToggleButton.class).fire());
			Fx.waitUntil("lọc lỗi", () -> books.getItems().size() == 1 && books.getItems().get(0).rowNumber() == 3);
			Fx.run(() -> books.getSelectionModel().select(0));
			Fx.waitUntil("thông báo của dòng", () -> robot.lookup("Lỗi - ISBN: ISBN sai số kiểm tra").tryQuery()
					.isPresent());

			// Dòng hợp lệ có ảnh: ảnh thu nhỏ tải ở nền
			Fx.run(() -> robot.lookup("#import-filter-valid").queryAs(ToggleButton.class).fire());
			Fx.waitUntil("lọc hợp lệ", () -> books.getItems().size() == 1 && books.getItems().get(0).rowNumber() == 2);
			Fx.run(() -> books.getSelectionModel().select(0));
			FlowPane images = Fx.call(() -> robot.lookup("#import-row-images").queryAs(FlowPane.class));
			Fx.waitUntil("ảnh thu nhỏ", () -> images.lookup(".image-view") instanceof ImageView);
			assertEquals(1, stub.requests("GET", "/api/product-imports/IMP1/rows/Sach/2/images/0").size());

			fireLater("#import-commit");
			Fx.waitUntil("hỏi xác nhận", () -> robot.lookup("Nhập 1 sản phẩm").tryQuery().isPresent());
			robot.clickOn("Nhập 1 sản phẩm");
			Fx.waitUntil("kết quả", () -> wizard.current().status() == ProductImportStatus.COMMITTED);
			assertTrue(Fx.call(() -> robot.lookup("#import-step-3").query().getStyleClass().contains("active")));
			assertTrue(robot.lookup("#import-result").lookup(".label").queryAll().stream()
					.anyMatch(node -> ((Label) node).getText().startsWith("Đã thêm 1 sản phẩm.")));
			assertTrue(robot.lookup("#import-commit").tryQuery().map(n -> !n.isVisible() || n.getScene() == null)
					.orElse(true), "đã ghi thì không còn nút Nhập");

			// File lỗi: ghi đúng nội dung server trả, báo đã lưu
			fireLater("#import-errors");
			Path errors = temp.resolve("sach-moi-loi.xlsx");
			Fx.waitUntil("ghi file lỗi", () -> Files.exists(errors) && robot.lookup("Nhập sản phẩm").tryQuery().isPresent());
			assertArrayEquals(ERRORS_FILE, Files.readAllBytes(errors));
			Fx.run(() -> Window.getWindows().stream()
					.filter(w -> w instanceof Stage s && s.getOwner() == wizard.dialog().getDialogPane().getScene()
							.getWindow())
					.toList().forEach(w -> ((Stage) w).close()));

			fireLater("#import-done");
			Fx.waitUntil("đóng trình nhập", () -> !wizard.dialog().isShowing());
			assertEquals(Boolean.TRUE, Fx.call(() -> wizard.dialog().getResult()));
			assertTrue(stub.requests("DELETE", "/api/product-imports/.*").isEmpty(), "đã ghi thì không huỷ");
		}
	}

	@Test
	void rejectsWholeFileProblemsAndOversizedFilesOnStepOne() throws Exception {
		stub.on("POST", "/api/product-imports", (request, path) -> CatalogStub.problem(422, "IMPORT_FILE_INVALID",
				"Thiếu sheet Sach; Thiếu cột Tên sách"));
		Path file = Files.write(temp.resolve("sai.xlsx"), new byte[] { 80, 75, 3, 4 });
		Path big = temp.resolve("lon.xlsx");
		try (RandomAccessFile raf = new RandomAccessFile(big.toFile(), "rw")) {
			raf.setLength(OmegaBookApi.MAX_IMPORT_FILE_BYTES + 1);
		}
		try (TestStage window = TestStage.show(() -> new Label("chủ"))) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ImportWizard wizard = open(window);
			Label message = Fx.call(() -> robot.lookup("#import-file-message").queryAs(Label.class));

			Fx.run(() -> wizard.upload(big));
			assertTrue(Fx.call(message::isVisible));
			assertTrue(Fx.call(message::getText).startsWith("File lon.xlsx nặng 50,1 MB, tối đa 50 MB"),
					Fx.call(message::getText));
			assertTrue(stub.requests("POST", "/api/product-imports").isEmpty(), "file quá lớn không được gửi");

			Fx.run(() -> wizard.upload(file));
			Fx.waitUntil("báo sai mẫu", () -> message.getText().startsWith("File không đúng mẫu"));
			assertTrue(Fx.call(message::getText).contains("• Thiếu sheet Sach\n• Thiếu cột Tên sách"));
			assertEquals(null, wizard.current());

			fireLater("#import-close");
			Fx.waitUntil("đóng", () -> !wizard.dialog().isShowing());
			assertEquals(Boolean.FALSE, Fx.call(() -> wizard.dialog().getResult()));
		}
	}

	@Test
	void closingWithUncommittedRowsAsksAndCancels() throws Exception {
		stub.on("POST", "/api/product-imports", (request, path) -> json(validated()));
		stub.on("DELETE", "/api/product-imports/IMP1", (request, path) -> CatalogStub.noContent());
		Path file = Files.write(temp.resolve("sach-moi.xlsx"), new byte[] { 80, 75, 3, 4 });
		try (TestStage window = TestStage.show(() -> new Label("chủ"))) {
			robot.targetWindow(window.stage()); // test trước có thể đã đổi cửa sổ đích của robot
			ImportWizard wizard = open(window);
			Fx.run(() -> wizard.upload(file));
			Fx.waitUntil("xem trước", () -> wizard.current() != null);
			fireLater("#import-close");
			Fx.waitUntil("hỏi trước khi đóng", () -> robot.lookup("Đóng và huỷ").tryQuery().isPresent());
			robot.clickOn("Đóng và huỷ");
			Fx.waitUntil("đóng", () -> !wizard.dialog().isShowing());
			Fx.waitUntil("huỷ lần kiểm tra ở nền",
					() -> !stub.requests("DELETE", "/api/product-imports/IMP1").isEmpty());
		}
	}

	/** Bấm nút không chờ (nút mở hộp thoại chặn; hộp thoại lớn có thể vượt mép màn hình ảo). */
	private void fireLater(String id) {
		javafx.scene.control.ButtonBase button = Fx.call(() -> robot.lookup(id).queryAs(javafx.scene.control.ButtonBase.class));
		javafx.application.Platform.runLater(button::fire);
	}
}
