package com.omegabook.fx.screens.inventory;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.page;
import static com.omegabook.fx.screens.inventory.InventoryStub.problem;
import static com.omegabook.fx.screens.inventory.StockUi.waitLoaded;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StockLineDto;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.view.LineEditor;

import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

/** Kho với máy chủ giả: tồn kho và bộ lọc, thẻ kho, nhập – xuất – tồn, chuyển kho, kiểm kê, xuất huỷ, quyền. */
class InventoryViewTest {

	private final StockUi ui = new StockUi();
	private InventoryStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stub.on("GET", "/api/stores", (r, p) -> json(StockData.stores()));
		stub.on("GET", "/api/products/lookup", (r, p) -> switch (r.param("code").toUpperCase()) {
		case "SP01" -> json(StockData.book("SP01", "Mắt biếc", 100000, 60000));
		case "893SP02", "SP02" -> json(StockData.pen("SP02", "Bút bi", 5000, 3000));
		default -> problem(404, "NOT_FOUND", "Không tìm thấy sản phẩm " + r.param("code"));
		});
		stub.on("GET", "/api/stock/movements", (r, p) -> json(page(movements(), r)));
	}

	@AfterEach
	void stop() {
		stub.close();
		StockFiles.use(null);
		StockUi.closeOwnedWindows();
	}

	private static List<StockMovementDto> movements() {
		LocalDateTime t = LocalDateTime.of(2026, 12, 10, 9, 0);
		return List.of(
				new StockMovementDto(3, t.plusHours(3), StockData.HOME, "SP01", "Mắt biếc", MovementType.SALE,
						StockBucket.SELLABLE, -2, 8, 60000, "HD0001", "Nguyễn Văn An", null),
				new StockMovementDto(2, t.plusHours(1), StockData.HOME, "SP01", "Mắt biếc",
						MovementType.PURCHASE_RECEIPT, StockBucket.SELLABLE, 10, 10, 60000, "PN01", "Nguyễn Văn An",
						null),
				new StockMovementDto(1, t, StockData.HOME, "SP01", "Mắt biếc", MovementType.OPENING,
						StockBucket.SELLABLE, 0, 0, 60000, null, null, "Tồn đầu kỳ"));
	}

	// ---------------------------------------------------------------- tồn kho

	private static final List<StockLevelDto> LEVELS = List.of(
			new StockLevelDto(StockData.HOME, "SP01", "Mắt biếc", ProductKind.BOOK, 100000, 60000, 8, 1, 5, 0, false),
			new StockLevelDto(StockData.HOME, "SP02", "Bút bi", ProductKind.STATIONERY, 5000, 3000, 1, 0, 10, 2, true),
			new StockLevelDto(StockData.HOME, "SP03", "Tô màu", ProductKind.BOOK, 30000, 20000, 0, 0, 3, 0, true));

	private static List<StockLevelDto> levels(InventoryStub.Request r) {
		return LEVELS.stream().filter(l -> !"true".equals(r.param("lowOnly")) || l.low())
				.filter(l -> r.param("kind") == null || l.kind().name().equals(r.param("kind")))
				.filter(l -> r.param("q") == null || l.productName().toLowerCase().contains(r.param("q").toLowerCase()))
				.toList();
	}

	@Test
	void stockLevelsFilterHighlightExportAndSetMinimum(@TempDir Path folder) throws Exception {
		stub.install(Permission.STOCK_VIEW, Permission.STOCK_LEVEL_EDIT);
		List<String> mins = new ArrayList<>();
		stub.on("GET", "/api/stock/levels", (r, p) -> json(page(levels(r), r)));
		stub.on("PUT", "/api/stock/levels/SP02/min-quantity", (r, p) -> {
			mins.add(r.text());
			return json(new StockLevelDto(StockData.HOME, "SP02", "Bút bi", ProductKind.STATIONERY, 5000, 3000, 1, 0,
					12, 2, true));
		});
		Path file = folder.resolve("TonKho.xlsx");
		StockFiles.use((owner, name) -> name.equals("TonKho.xlsx") ? file : null);
		try (TestStage window = TestStage.show(StockLevelsView::new)) {
			ui.robot().targetWindow(window.stage());
			StockLevelsView view = window.content();
			waitLoaded(view);
			assertEquals(3, Fx.call(() -> view.table().getItems().size()));
			assertEquals(StockData.HOME, stub.requests("GET", "/api/stock/levels").get(0).param("storeId"));
			// Dòng dưới tồn tối thiểu được tô đỏ
			Fx.waitUntil("tô dòng cần nhập", () -> view.table().lookupAll(".table-row-cell").stream()
					.filter(n -> n instanceof TableRow<?> row && row.getItem() != null
							&& ((StockLevelDto) row.getItem()).low())
					.allMatch(n -> n.getPseudoClassStates().stream().anyMatch(c -> c.getPseudoClassName().equals("low")))
					&& view.table().lookupAll(".table-row-cell").stream().anyMatch(n -> n instanceof TableRow<?> row
							&& row.getItem() != null && ((StockLevelDto) row.getItem()).low()));

			ui.chip("filter-ton", "Chỉ hàng cần nhập thêm");
			Fx.waitUntil("lọc hàng cần nhập", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);
			assertTrue(stub.requests("GET", "/api/stock/levels").stream().anyMatch(r -> "true".equals(r.param("lowOnly"))));
			ui.chip("filter-loai", "Văn phòng phẩm");
			Fx.waitUntil("lọc theo loại", () -> !view.loadingProperty().get() && view.table().getItems().size() == 1);
			assertEquals("SP02", Fx.call(() -> view.table().getItems().get(0).productId()));

			// Xuất Excel đúng bộ lọc đang xem
			ui.click("#action-xuat-excel");
			waitToast("Đã xuất 1 sản phẩm ra TonKho.xlsx");
			assertTrue(Files.size(file) > 0);
			assertTrue(stub.requests("GET", "/api/stock/levels").stream().anyMatch(r -> "true".equals(r.param(
					"lowOnly")) && "STATIONERY".equals(r.param("kind")) && "500".equals(r.param("size"))
					|| "true".equals(r.param("lowOnly")) && "STATIONERY".equals(r.param("kind"))
							&& !"50".equals(r.param("size"))));

			// Đặt tồn tối thiểu: sai thì báo dưới ô, đúng thì gửi server
			ui.open(view, l -> l.productId().equals("SP02"));
			Fx.waitUntil("chi tiết", () -> "Bút bi".equals(ui.text("#doc-id")));
			TableView<StockMovementDto> recent = ui.table("#level-recent");
			assertEquals(3, Fx.call(() -> recent.getItems().size()));
			ui.click("#action-dat-ton-toi-thieu");
			ui.type("#min-quantity", "2,5");
			ui.click("#form-ok");
			Fx.waitUntil("báo không phải số nguyên", () -> ui.dialogText("Tồn tối thiểu phải là số nguyên"));
			ui.type("#min-quantity", "12");
			ui.click("#form-ok");
			waitToast("Đã đặt tồn tối thiểu 12 cho SP02");
			assertTrue(mins.get(0).contains("12"), mins.get(0));
		}
	}

	@Test
	void stockCardLedgerAndPeriodSummary() {
		stub.install(Permission.STOCK_VIEW);
		List<StockSummaryDto> summary = new ArrayList<>();
		stub.on("GET", "/api/stock/summary", (r, p) -> json(summary));
		try (TestStage window = TestStage.show(() -> new StockCardView(StockData.HOME, "SP01"))) {
			ui.robot().targetWindow(window.stage());
			StockCardView view = window.content();
			StockCardView.Ledger ledger = view.ledger();
			waitLoaded(ledger);
			InventoryStub.Request first = stub.requests("GET", "/api/stock/movements").get(0);
			assertEquals("SP01", first.param("productId"));
			assertEquals(StockData.HOME, first.param("storeId"));
			assertEquals(List.of(8, 10, 0), Fx.call(() -> ledger.table().getItems().stream()
					.map(StockMovementDto::balanceAfter).toList()));
			Fx.waitUntil("số có dấu, tên cửa hàng", () -> StockUi.hasText(ledger.table(), "−2")
					&& StockUi.hasText(ledger.table(), "+10") && StockUi.hasText(ledger.table(), "Omega Quận 1"));

			// Lọc theo mã chứng từ
			ui.enter("#card-reference", "PN01");
			Fx.waitUntil("lọc chứng từ", () -> stub.requests("GET", "/api/stock/movements").stream()
					.anyMatch(r -> "PN01".equals(r.param("referenceId")) && "SP01".equals(r.param("productId"))));

			// Nhập – xuất – tồn: kiểm tra ngày, kỳ không có phát sinh, rồi có số liệu
			Fx.run(() -> view.summary().from.setValue(LocalDate.of(2026, 12, 31)));
			Fx.run(() -> view.summary().to.setValue(LocalDate.of(2026, 12, 1)));
			Fx.run(() -> view.summary().run.fire());
			waitToast("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			assertTrue(stub.requests("GET", "/api/stock/summary").isEmpty());
			Fx.run(() -> view.summary().from.setValue(LocalDate.of(2026, 12, 1)));
			Fx.run(() -> view.summary().run.fire());
			waitToast("Không có phát sinh hay tồn kho trong kỳ");
			summary.add(new StockSummaryDto("SP01", "Mắt biếc", 0, 10, 2, 8, 60000, 480000));
			summary.add(new StockSummaryDto("SP02", "Bút bi", 5, 0, 4, 1, 3000, 3000));
			Fx.run(() -> view.summary().run.fire());
			Fx.waitUntil("báo cáo", () -> view.summary().table.getItems().size() == 2);
			InventoryStub.Request report = stub.requests("GET", "/api/stock/summary").get(1);
			assertEquals("SELLABLE", report.param("bucket"));
			assertEquals("2026-12-01", report.param("from"));
			assertEquals(StockData.HOME, report.param("storeId"));
			assertEquals("2 sản phẩm · nhập 10 · xuất 6 · tồn cuối 9 · giá trị " + Formats.money(483000),
					Fx.call(() -> view.summary().total.getText()));
		}
	}

	// ---------------------------------------------------------------- chuyển kho

	@Test
	void transferIsShippedThenReceivedWithShortage() {
		stub.install(Permission.TRANSFER_VIEW, Permission.TRANSFER_CREATE, Permission.TRANSFER_RECEIVE);
		Map<String, TransferDto> transfers = new ConcurrentHashMap<>();
		transfers.put("CK02", StockData.transfer("CK02", TransferStatus.IN_TRANSIT, StockData.OTHER, StockData.HOME,
				List.of(new TransferLineDto("SP01", "Mắt biếc", 5, null, null),
						new TransferLineDto("SP02", "Bút bi", 2, null, null))));
		List<TransferRequest> created = new ArrayList<>();
		List<ReceiveTransferRequest> received = new ArrayList<>();
		stub.on("GET", "/api/transfers", (r, p) -> json(page(transfers.values().stream()
				.sorted((a, b) -> b.transferId().compareTo(a.transferId())).toList(), r)));
		stub.on("GET", "/api/transfers/([^/]+)", (r, p) -> json(transfers.get(p.group(1))));
		stub.on("POST", "/api/transfers", (r, p) -> {
			TransferRequest request = InventoryStub.JSON.readValue(r.body(), TransferRequest.class);
			created.add(request);
			TransferDto transfer = StockData.transfer("CK03", TransferStatus.IN_TRANSIT, StockData.HOME,
					request.toStoreId(), List.of(new TransferLineDto("SP01", "Mắt biếc", 1, null, null)));
			transfers.put("CK03", transfer);
			return json(transfer);
		});
		stub.on("POST", "/api/transfers/CK02/receive", (r, p) -> {
			ReceiveTransferRequest request = InventoryStub.JSON.readValue(r.body(), ReceiveTransferRequest.class);
			received.add(request);
			List<TransferLineDto> lines = new ArrayList<>();
			for (var line : request.lines()) {
				TransferLineDto sent = transfers.get("CK02").lines().stream()
						.filter(l -> l.productId().equals(line.productId())).findFirst().orElseThrow();
				lines.add(new TransferLineDto(sent.productId(), sent.productName(), sent.quantity(),
						line.receivedQuantity(), line.note()));
			}
			transfers.put("CK02", StockData.transfer("CK02", TransferStatus.RECEIVED, StockData.OTHER, StockData.HOME,
					lines));
			return json(transfers.get("CK02"));
		});
		try (TestStage window = TestStage.show(TransfersView::new)) {
			ui.robot().targetWindow(window.stage());
			TransfersView view = window.content();
			waitLoaded(view);

			// Xuất chuyển: chỉ chọn được cửa hàng khác, dòng hàng không kèm loại hàng
			ui.click("#action-lap-phieu-chuyen");
			ui.waitFor("#transfer-to");
			assertEquals(1, Fx.call(() -> ((javafx.scene.control.ComboBox<?>) ui.find("#transfer-to")).getItems().size()));
			ui.click("#form-ok");
			Fx.waitUntil("chưa có dòng", () -> "Chưa có sản phẩm nào".equals(ui.text("#form-error")));
			ui.enter("#line-product", "SP01");
			Fx.waitUntil("thêm dòng", () -> ((TableView<?>) ui.find("#line-table")).getItems().size() == 1);
			ui.click("#form-ok");
			waitToast("Đã xuất chuyển CK03 đến Omega Thủ Đức");
			assertEquals(StockData.OTHER, created.get(0).toStoreId());
			assertEquals(StockBucket.SELLABLE, created.get(0).lines().get(0).bucket());

			// Phiếu mình vừa chuyển: cửa hàng chuyển không nhận được, không có quyền huỷ thì không có nút huỷ
			ui.open(view, t -> t.transferId().equals("CK03"));
			Fx.waitUntil("chi tiết CK03", () -> "CK03".equals(ui.text("#doc-id")));
			assertTrue(Fx.call(() -> ui.find("#action-nhan-hang").isDisabled()));
			assertFalse(ui.present("#action-huy-phieu"));

			// Nhận hàng chuyển tới: thiếu phải ghi chú
			ui.open(view, t -> t.transferId().equals("CK02"));
			Fx.waitUntil("chi tiết CK02", () -> "CK02".equals(ui.text("#doc-id")));
			ui.click("#action-nhan-hang");
			TableView<TransferReceipt.Line> table = ui.table("#transfer-receive-table");
			assertEquals(5, Fx.call(() -> table.getItems().get(0).received.get()));
			Fx.run(() -> table.getItems().get(0).received.set(3));
			Fx.waitUntil("tổng thiếu", () -> "2".equals(ui.text("#transfer-receive-shortage")));
			ui.click("#form-ok");
			Fx.waitUntil("cần ghi chú", () -> "SP01 nhận thiếu 2, cần ghi chú lí do".equals(ui.text("#form-error")));
			assertTrue(received.isEmpty());
			Fx.run(() -> table.getItems().get(0).note.set("Rơi vỡ khi vận chuyển"));
			ui.click("#form-ok");
			waitToast("Đã nhận hàng CK02, thiếu 2 sản phẩm");
			assertEquals(3, received.get(0).lines().get(0).receivedQuantity());
			assertEquals(2, received.get(0).lines().get(1).receivedQuantity());
			Fx.waitUntil("đã nhận", () -> "Đã nhận".equals(ui.text("#doc-status")));
			assertFalse(ui.present("#action-nhan-hang"));
		}
	}

	// ---------------------------------------------------------------- kiểm kê

	@Test
	void stocktakeIsCountedOnSheetThenBalanced() {
		stub.install(Permission.STOCKTAKE_VIEW, Permission.STOCKTAKE_COUNT, Permission.STOCKTAKE_BALANCE);
		StocktakeDto[] current = { StockData.stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME,
				List.of(StockData.count("SP01", 5, null, null), StockData.count("SP02", 2, null, null))) };
		List<CountRequest> counts = new ArrayList<>();
		stub.on("GET", "/api/stocktakes", (r, p) -> json(page(List.of(current[0]), r)));
		stub.on("GET", "/api/stocktakes/KK01", (r, p) -> json(current[0]));
		stub.on("PUT", "/api/stocktakes/KK01/counts", (r, p) -> {
			CountRequest request = InventoryStub.JSON.readValue(r.body(), CountRequest.class);
			counts.add(request);
			List<StocktakeLineDto> lines = new ArrayList<>();
			for (StocktakeLineDto line : current[0].lines()) {
				CountLine change = request.lines().stream().filter(c -> c.productId().equals(line.productId()))
						.findFirst().orElse(null);
				int system = "SP01".equals(line.productId()) ? 5 : 2;
				lines.add(change == null ? line : StockData.count(line.productId(), system, change.countedQuantity(),
						change.reason()));
			}
			current[0] = StockData.stocktake("KK01", StocktakeStatus.OPEN, StockData.HOME, lines);
			return json(current[0]);
		});
		stub.on("POST", "/api/stocktakes/KK01/balance", (r, p) -> {
			current[0] = StockData.stocktake("KK01", StocktakeStatus.BALANCED, StockData.HOME, current[0].lines());
			return json(current[0]);
		});
		try (TestStage window = TestStage.show(StocktakesView::new)) {
			ui.robot().targetWindow(window.stage());
			StocktakesView view = window.content();
			waitLoaded(view);
			ui.open(view, s -> s.stocktakeId().equals("KK01"));
			ui.click("#action-dem-hang");
			ui.waitFor("#count-scan");

			// Đếm nhanh: mã sản phẩm, mã vạch (hỏi server), mã không thuộc phiếu
			ui.enter("#count-scan", "SP01");
			ui.enter("#count-scan", "sp01");
			ui.enter("#count-scan", "SP01");
			ui.enter("#count-scan", "893SP02");
			ui.enter("#count-scan", "SP99");
			waitToast("Sản phẩm SP99 không thuộc phiếu kiểm kê này");
			TableView<CountSheet.Row> sheet = ui.table("#count-table");
			Fx.waitUntil("đếm mã vạch", () -> sheet.getItems().get(1).counted() != null);
			assertEquals(3, Fx.call(() -> sheet.getItems().get(0).counted()));
			assertEquals(1, Fx.call(() -> sheet.getItems().get(1).counted()));
			assertEquals("Đã đếm 0/2 sản phẩm · 2 dòng chưa lưu", ui.text("#count-summary"));
			Fx.waitUntil("dòng chưa lưu", () -> StockUi.hasText(sheet, "chưa lưu"));

			ui.click("#count-save");
			waitToast("Đã lưu 2 dòng");
			assertEquals(List.of(new CountLine("SP01", 3, null), new CountLine("SP02", 1, null)),
					counts.get(0).lines());
			Fx.waitUntil("chênh lệch sau khi lưu", () -> StockUi.hasText(sheet, "−2") && StockUi.hasText(sheet, "−1"));
			assertEquals("Đã đếm 2/2 sản phẩm", ui.text("#count-summary"));

			// Đóng khi còn dòng chưa lưu thì hỏi lại; quay lại vẫn giữ số đếm
			Fx.run(() -> sheet.getItems().get(0).reason("Mất"));
			ui.click("#count-close");
			Fx.waitUntil("hỏi bỏ số đếm", () -> ui.dialogText("Có 1 dòng chưa lưu"));
			ui.dialogButton("Quay lại");
			Fx.waitUntil("vẫn mở bảng đếm", () -> ui.present("#count-scan") && !ui.dialogText("Có 1 dòng chưa lưu"));
			ui.click("#count-close");
			ui.dialogButton("Bỏ số đếm");
			Fx.waitUntil("đóng bảng đếm", () -> !ui.present("#count-scan"));
			assertEquals(1, counts.size());

			// Cân bằng: lệch chưa ghi nguyên nhân thì chặn
			ui.click("#action-can-bang-kho");
			Fx.waitUntil("báo thiếu nguyên nhân", () -> ui.dialogText(
					"Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: SP01, SP02"));
			assertTrue(stub.requests("POST", "/api/stocktakes/KK01/balance").isEmpty());
			ui.dialogButton("Đóng");

			// Ghi nguyên nhân rồi cân bằng
			ui.click("#action-dem-hang");
			TableView<CountSheet.Row> again = ui.table("#count-table");
			Fx.run(() -> {
				again.getItems().get(0).reason("Mất");
				again.getItems().get(1).reason("Hỏng");
			});
			ui.click("#count-save");
			Fx.waitUntil("lưu nguyên nhân", () -> counts.size() == 2 && !ui.find("#count-save").isDisabled()
					&& "Đã đếm 2/2 sản phẩm".equals(ui.text("#count-summary")));
			assertEquals(List.of(new CountLine("SP01", 3, "Mất"), new CountLine("SP02", 1, "Hỏng")),
					counts.get(1).lines());
			ui.click("#count-close");
			Fx.waitUntil("đóng bảng đếm", () -> !ui.present("#count-scan"));
			ui.click("#action-can-bang-kho");
			Fx.waitUntil("hỏi cân bằng", () -> ui.dialogText("Đã đếm 2/2 sản phẩm (sản phẩm chưa đếm giữ nguyên tồn)"));
			ui.dialogButton("Cân bằng kho");
			waitToast("Đã cân bằng kho theo phiếu KK01");
			Fx.waitUntil("đã cân bằng", () -> "Đã cân bằng".equals(ui.text("#doc-status")));
			assertFalse(ui.present("#action-dem-hang"));
		}
	}

	@Test
	void managerAtAnotherStoreBalancesButDoesNotCount() {
		stub.install(new AccessDto(false, StockData.HOME, Set.of(),
				Map.of(StockData.HOME, Set.of(Permission.STOCKTAKE_VIEW, Permission.STOCKTAKE_COUNT,
						Permission.STOCKTAKE_BALANCE), StockData.OTHER,
						Set.of(Permission.STOCKTAKE_VIEW, Permission.STOCKTAKE_BALANCE))));
		StocktakeDto other = StockData.stocktake("KK02", StocktakeStatus.OPEN, StockData.OTHER,
				List.of(StockData.count("SP01", 5, 5, null)));
		stub.on("GET", "/api/stocktakes", (r, p) -> json(page(List.of(other), r)));
		stub.on("GET", "/api/stocktakes/KK02", (r, p) -> json(other));
		try (TestStage window = TestStage.show(StocktakesView::new)) {
			ui.robot().targetWindow(window.stage());
			StocktakesView view = window.content();
			waitLoaded(view);
			assertTrue(ui.present("#filter-cua-hang"));
			ui.open(view, s -> s.stocktakeId().equals("KK02"));
			Fx.waitUntil("chi tiết", () -> "KK02".equals(ui.text("#doc-id")));
			assertTrue(Fx.call(() -> ui.find("#action-dem-hang").isDisabled()));
			assertFalse(Fx.call(() -> ui.find("#action-can-bang-kho").isDisabled()));
			assertFalse(Fx.call(() -> ui.find("#action-huy-phieu").isDisabled()));
		}
	}

	// ---------------------------------------------------------------- xuất huỷ

	@Test
	void writeOffDefaultsToDamagedAndConfirms() {
		stub.install(Permission.WRITE_OFF_VIEW, Permission.WRITE_OFF_CREATE);
		List<WriteOffRequest> requests = new ArrayList<>();
		stub.on("GET", "/api/write-offs", (r, p) -> json(page(List.of(), r)));
		stub.on("POST", "/api/write-offs", (r, p) -> {
			WriteOffRequest request = InventoryStub.JSON.readValue(r.body(), WriteOffRequest.class);
			requests.add(request);
			return json(new WriteOffDto("XH01", StockData.HOME, "Omega Quận 1", LocalDateTime.now(), "Nguyễn Văn An",
					request.reason(), 120000, List.of(new StockLineDto("SP01", "Mắt biếc", StockBucket.DAMAGED, 2,
							60000, 120000))));
		});
		try (TestStage window = TestStage.show(WriteOffsView::new)) {
			ui.robot().targetWindow(window.stage());
			WriteOffsView view = window.content();
			Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get());
			ui.click("#action-lap-phieu-xuat-huy");
			ui.enter("#line-product", "SP01");
			ui.enter("#line-product", "SP01");
			TableView<LineEditor.Row> lines = ui.table("#line-table");
			Fx.waitUntil("cộng dồn vào dòng hàng lỗi", () -> lines.getItems().size() == 1
					&& lines.getItems().get(0).quantity() == 2
					&& lines.getItems().get(0).bucket() == StockBucket.DAMAGED);
			ui.click("#form-ok");
			Fx.waitUntil("thiếu lí do", () -> "Vui lòng nhập lí do xuất huỷ".equals(ui.text("#form-error")));
			ui.type("#write-off-reason", "Sách ướt");
			ui.click("#form-ok");
			Fx.waitUntil("hỏi lại", () -> ui.dialogText("Tiếp tục?"));
			ui.dialogButton("Quay lại");
			Fx.waitUntil("về biểu mẫu", () -> !ui.dialogText("Tiếp tục?"));
			assertTrue(requests.isEmpty());
			ui.click("#form-ok");
			Fx.waitUntil("hỏi lại", () -> ui.dialogText("Tiếp tục?"));
			ui.dialogButton("Xuất huỷ");
			waitToast("Đã xuất huỷ XH01, giá trị " + Formats.money(120000));
			assertEquals(StockBucket.DAMAGED, requests.get(0).lines().get(0).bucket());
			assertEquals(2, requests.get(0).lines().get(0).quantity());
		}
	}

	@Test
	void inventoryButtonsFollowPermissions() {
		stub.install(Permission.STOCK_VIEW, Permission.TRANSFER_VIEW, Permission.STOCKTAKE_VIEW,
				Permission.WRITE_OFF_VIEW);
		stub.on("GET", "/api/stock/levels", (r, p) -> json(page(LEVELS, r)));
		stub.on("GET", "/api/transfers", (r, p) -> json(page(List.of(), r)));
		stub.on("GET", "/api/stocktakes", (r, p) -> json(page(List.of(), r)));
		stub.on("GET", "/api/write-offs", (r, p) -> json(page(List.of(), r)));
		try (TestStage window = TestStage.show(StockLevelsView::new)) {
			ui.robot().targetWindow(window.stage());
			StockLevelsView view = window.content();
			waitLoaded(view);
			assertFalse(ui.present("#filter-cua-hang"));
			ui.open(view, l -> l.productId().equals("SP01"));
			Fx.waitUntil("chi tiết", () -> ui.present("#level-value"));
			assertFalse(ui.present("#action-dat-ton-toi-thieu"));
			assertTrue(ui.present("#action-xem-the-kho"));
		}
		try (TestStage window = TestStage.show(TransfersView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("tải", () -> !((TransfersView) window.content()).loadingProperty().get());
			assertFalse(ui.present("#action-lap-phieu-chuyen"));
		}
		try (TestStage window = TestStage.show(StocktakesView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("tải", () -> !((StocktakesView) window.content()).loadingProperty().get());
			assertFalse(ui.present("#action-mo-phieu-kiem-ke"));
		}
		try (TestStage window = TestStage.show(WriteOffsView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("tải", () -> !((WriteOffsView) window.content()).loadingProperty().get());
			assertFalse(ui.present("#action-lap-phieu-xuat-huy"));
		}
	}

	@Test
	void stocktakeOpensByProductList() {
		stub.install(Permission.STOCKTAKE_VIEW, Permission.STOCKTAKE_OPEN);
		List<String> bodies = new ArrayList<>();
		stub.on("GET", "/api/stocktakes", (r, p) -> json(page(List.of(), r)));
		stub.on("POST", "/api/stocktakes", (r, p) -> {
			bodies.add(r.text());
			return json(StockData.stocktake("KK05", StocktakeStatus.OPEN, StockData.HOME,
					List.of(StockData.count("SP01", 5, null, null), StockData.count("SP02", 2, null, null))));
		});
		try (TestStage window = TestStage.show(StocktakesView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("tải", () -> !((StocktakesView) window.content()).loadingProperty().get());
			ui.click("#action-mo-phieu-kiem-ke");
			ui.waitFor("#stocktake-scope-list");
			Fx.run(() -> ((javafx.scene.control.RadioButton) ui.find("#stocktake-scope-list")).setSelected(true));
			ui.click("#form-ok");
			Fx.waitUntil("thiếu mã", () -> "Nhập ít nhất một mã sản phẩm".equals(ui.text("#form-error")));
			ui.type("#stocktake-ids", "SP01, SP02\nSP01");
			ui.click("#form-ok");
			waitToast("Đã mở phiếu KK05 với 2 sản phẩm");
			assertTrue(bodies.get(0).contains("\"productIds\":[\"SP01\",\"SP02\"]"), bodies.get(0));
			assertTrue(bodies.get(0).contains("\"kind\":null") || !bodies.get(0).contains("\"kind\""), bodies.get(0));
		}
	}
}
