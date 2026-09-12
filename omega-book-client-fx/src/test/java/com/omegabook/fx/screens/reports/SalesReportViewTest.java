package com.omegabook.fx.screens.reports;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.common.dto.report.ReportDocumentDto;
import com.omegabook.common.dto.report.SalesReportDto;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.common.enums.ReportGrouping;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Ui;

import javafx.scene.Node;
import javafx.scene.chart.XYChart;
import javafx.scene.control.Label;
import javafx.stage.Stage;

/**
 * Thống kê doanh thu với máy chủ giả: bộ lọc → tham số gửi server, ô số và so sánh, biểu đồ (số chuỗi, chú thích,
 * bấm cột), bảng, thẻ theo cửa hàng, quyền lợi nhuận, xem chứng từ (danh sách, chi tiết, lỗi, xuất Excel), xuất Excel,
 * trạng thái lỗi / kỳ trống, kết quả về muộn bị bỏ, tải lại nhiều lần không dồn node biểu đồ.
 */
class SalesReportViewTest {

	private static final LocalDate TODAY = LocalDate.now();
	private static final ReportPeriod.Range THIS_MONTH = ReportPeriod.THIS_MONTH.range(TODAY);
	private static final ReportPeriod.Range LAST_MONTH = ReportPeriod.LAST_MONTH.range(TODAY);

	private final PromoUi ui = new PromoUi();
	private final AtomicReference<Path> saveFile = new AtomicReference<>();
	private final AtomicBoolean profit = new AtomicBoolean(true);
	private final AtomicReference<Integer> stores = new AtomicReference<>(1);
	private PromoStub stub;
	private TestStage stage;

	@TempDir
	Path dir;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new PromoStub();
		ReportFiles.use((owner, name) -> saveFile.get() == null ? null : saveFile.get().resolve(name));
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(ReportFixtures.HOME, ReportFixtures.OTHER)));
		stub.on("GET", "/api/reports/sales", (r, p) -> json(sales(r)));
	}

	@AfterEach
	void stop() {
		if (stage != null) {
			stage.close();
		}
		PromoUi.closeOwnedWindows();
		stub.close();
		ReportFiles.use(null);
	}

	/** Mỗi ngày của kỳ một điểm, doanh thu tăng dần; kỳ so sánh bằng một nửa. */
	private SalesReportDto sales(PromoStub.Request r) {
		LocalDate from = ReportTesting.param(r, "from");
		LocalDate to = ReportTesting.param(r, "to");
		int days = (int) ChronoUnit.DAYS.between(from, to) + 1;
		double[] revenues = new double[days];
		for (int i = 0; i < days; i++) {
			revenues[i] = 100_000.0 * (i + 1);
		}
		return ReportFixtures.sales(from, profit.get(), !"NONE".equals(r.param("compare")), stores.get(), revenues);
	}

	private SalesReportView open(Permission... permissions) {
		stub.install(permissions.length == 0
				? new Permission[] { Permission.REPORT_VIEW, Permission.REPORT_PROFIT_VIEW }
				: permissions);
		stage = TestStage.show(SalesReportView::new);
		return ReportTesting.waitLoaded(stage.content());
	}

	private int days(ReportPeriod.Range range) {
		return (int) range.days();
	}

	@Test
	void showsTilesChartAndTablesWithCompareForThisMonth() {
		SalesReportView view = open();
		PromoStub.Request request = ReportTesting.last(stub, "/api/reports/sales");
		assertEquals(THIS_MONTH.from(), ReportTesting.param(request, "from"));
		assertEquals(THIS_MONTH.to(), ReportTesting.param(request, "to"));
		assertEquals("PREVIOUS_PERIOD", request.param("compare"));
		assertEquals("DAY", request.param("grouping"));
		assertNull(request.param("storeId"), "Mặc định: mọi cửa hàng được xem");

		SalesReportDto data = view.data();
		Fx.run(() -> {
			ReportTile revenue = view.tile("tile-revenue");
			assertEquals(ReportFormat.money(data.totals().netRevenue()), revenue.value());
			assertEquals("+100%", revenue.deltaText());
			assertEquals("up", revenue.deltaStyle());
			assertEquals("Kỳ so sánh: " + ReportFormat.money(data.compareTotals().netRevenue()),
					revenue.previousText());
			assertEquals("flat", view.tile("tile-returns").deltaStyle());
			assertTrue(view.tile("tile-profit").isVisible());

			assertEquals(2, view.chart().seriesCount());
			assertEquals(2, ((XYChart<?, ?>) view.chart().chart()).getData().size());
			assertEquals(days(THIS_MONTH), view.chart().categories().size());
			assertTrue(ReportChart.tooltipOf(view.chart().pointNodes(0).get(0)).contains("Doanh thu thuần"));
			assertEquals(2, view.paymentChart().series().get(0).points().size());

			assertEquals(days(THIS_MONTH), view.periodTable().rows().size());
			assertEquals("Tổng", view.periodTable().total().label());
			assertTrue(view.periodTable().columnNames().containsAll(
					List.of("Kỳ so sánh", "Thay đổi doanh thu thuần", "Lợi nhuận gộp", "% lợi nhuận gộp")));
			assertEquals(ReportFormat.percent(100.0), view.periodTable().cellText(0, "Thay đổi doanh thu thuần"));
			assertEquals(2, view.vatTable().rows().size());
			assertEquals(9, view.paymentTable().rows().size());
			assertFalse(view.tabs().getTabs().stream().anyMatch(t -> "sales-tab-store".equals(t.getId())),
					"Một cửa hàng: không có thẻ theo cửa hàng");
			assertTrue(view.filterBar().statusText().startsWith("Cửa hàng: Toàn chuỗi"));
			assertFalse(view.exportButton().isDisabled());
			assertEquals("", view.emptyText());
		});
	}

	@Test
	void filtersAreSentToServerAndGroupingFollowsPeriod() {
		SalesReportView view = open();
		ui.click("#period-last-month");
		Fx.waitUntil("tải tháng trước", () -> {
			PromoStub.Request last = ReportTesting.last(stub, "/api/reports/sales");
			return LAST_MONTH.from().equals(ReportTesting.param(last, "from"));
		});
		ReportTesting.waitLoaded(view);
		assertEquals(LAST_MONTH.to(), ReportTesting.param(ReportTesting.last(stub, "/api/reports/sales"), "to"));

		ui.click("#period-this-year");
		Fx.waitUntil("nhóm theo tháng khi xem cả năm",
				() -> "MONTH".equals(ReportTesting.last(stub, "/api/reports/sales").param("grouping")));
		ReportTesting.waitLoaded(view);
		assertEquals(ReportGrouping.MONTH, Fx.call(() -> view.groupingChip().value()));

		ui.chip("filter-" + Ui.slug("Nhóm theo"), "Tuần");
		Fx.waitUntil("nhóm theo tuần",
				() -> "WEEK".equals(ReportTesting.last(stub, "/api/reports/sales").param("grouping")));
		ReportTesting.waitLoaded(view);

		ui.chip("report-store", "Omega Quận 1");
		Fx.waitUntil("lọc cửa hàng",
				() -> "CH01".equals(ReportTesting.last(stub, "/api/reports/sales").param("storeId")));
		ReportTesting.waitLoaded(view);
		assertEquals(List.of("Tất cả cửa hàng được xem", "Omega Quận 1"),
				Fx.call(() -> view.filterBar().storeChip().choices().stream().map(c -> c.label()).toList()),
				"Chỉ cửa hàng có quyền xem thống kê");

		ui.chip("report-compare", ReportCompare.NONE.displayName());
		Fx.waitUntil("bỏ so sánh",
				() -> "NONE".equals(ReportTesting.last(stub, "/api/reports/sales").param("compare")));
		ReportTesting.waitLoaded(view);
		Fx.run(() -> {
			assertEquals(1, view.chart().seriesCount());
			assertFalse(view.periodTable().columnNames().contains("Kỳ so sánh"));
			assertEquals("", view.tile("tile-revenue").deltaText());
		});

		// Kỳ không hợp lệ: không gọi server, báo ở dòng trạng thái, xoá số liệu cũ
		int before = stub.requests("GET", "/api/reports/sales").size();
		Fx.run(() -> view.filterBar().fromPicker().setValue(view.filterBar().toPicker().getValue().plusDays(1)));
		Fx.waitUntil("báo lỗi kỳ", () -> view.filterBar().statusIsError());
		assertEquals("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc", Fx.call(() -> view.filterBar().statusText()));
		assertTrue(Fx.call(() -> view.filterBar().periodButton(ReportPeriod.CUSTOM).isSelected()));
		assertNull(view.data());
		assertTrue(Fx.call(() -> view.exportButton().isDisabled()));
		Fx.sleep(200);
		assertEquals(before, stub.requests("GET", "/api/reports/sales").size());
	}

	@Test
	void profitHiddenWithoutPermissionAndStoreTabForManyStores() {
		profit.set(false);
		stores.set(2);
		SalesReportView view = open(Permission.REPORT_VIEW);
		Fx.run(() -> {
			assertFalse(view.tile("tile-profit").isVisible());
			assertFalse(view.periodTable().columnNames().contains("Lợi nhuận gộp"));
			assertTrue(view.tabs().getTabs().stream().anyMatch(t -> "sales-tab-store".equals(t.getId())));
			assertEquals(2, view.storeTable().rows().size());
		});
	}

	@Test
	void chartBarOpensDocumentsWithDetailsAndExport() throws Exception {
		saveFile.set(dir);
		stub.on("GET", "/api/reports/documents", (r, p) -> json(ReportFixtures
				.documents(ReportTesting.param(r, "from"), ReportTesting.param(r, "to"), true)));
		stub.on("GET", "/api/bills/HD0001", (r, p) -> json(new BillDto("HD0001", LocalDateTime.of(2026, 12, 2, 9, 0),
				"NV0001", "Nguyễn Văn An", "Omega Quận 1", "1 Lê Lợi", null,
				List.of(new BillLineDto("SP1", "Dế Mèn", 2, 54_000, 8, 0, 108_000, null, true)), 108_000, null, 0,
				108_000, PaymentMethod.CASH, 200_000, 92_000, 10, null, 0)));
		stub.on("GET", "/api/returns/DT0001", (r, p) -> problem(403, "FORBIDDEN", "Không có quyền xem đơn đổi trả"));
		SalesReportView view = open();

		Node second = Fx.call(() -> view.chart().pointNodes(0).get(1));
		ReportTesting.click(second);
		Fx.waitUntil("mở cửa sổ chứng từ", () -> ReportTesting.documentsWindow().isPresent());
		Fx.waitUntil("tải chứng từ của dòng thứ hai", () -> {
			PromoStub.Request last = ReportTesting.last(stub, "/api/reports/documents");
			return last != null && THIS_MONTH.from().plusDays(1).equals(ReportTesting.param(last, "from"));
		});
		PromoStub.Request request = ReportTesting.last(stub, "/api/reports/documents");
		assertEquals(THIS_MONTH.from().plusDays(1), ReportTesting.param(request, "from"));
		assertEquals(THIS_MONTH.from().plusDays(1), ReportTesting.param(request, "to"));
		assertNull(request.param("storeId"));

		Stage window = ReportTesting.documentsWindow().orElseThrow();
		DocumentsDialog dialog = dialogOf(window);
		Fx.waitUntil("danh sách chứng từ", () -> dialog.table().rows().size() == 2);
		assertTrue(Fx.call(dialog::statusText).contains("chọn khoảng ngày ngắn hơn"), "Báo danh sách bị cắt bớt");
		assertTrue(Fx.call(() -> dialog.table().columnNames().contains("Lợi nhuận gộp")));

		Fx.run(() -> dialog.table().node().getSelectionModel().select(rowOf(dialog, "HD0001")));
		Fx.waitUntil("chi tiết hoá đơn", () -> PromoUi.hasText(dialog.detailPane(), "Hoá đơn HD0001"));
		assertTrue(Fx.call(() -> PromoUi.hasText(dialog.detailPane(), "Dế Mèn")));

		Fx.run(() -> dialog.table().node().getSelectionModel().select(rowOf(dialog, "DT0001")));
		Fx.waitUntil("lỗi chi tiết đơn đổi trả", () -> dialog.detailPane().lookup("#documents-detail-error") != null);
		assertTrue(Fx.call(() -> PromoUi.hasText(dialog.detailPane(), "Không có quyền xem đơn đổi trả")));

		Fx.run(() -> ((javafx.scene.control.Button) window.getScene().lookup("#documents-export")).fire());
		Path file = dir.resolve("ChungTu_" + THIS_MONTH.from().plusDays(1) + "_" + THIS_MONTH.from().plusDays(1)
				+ ".xlsx");
		ReportTesting.waitFile(file);
		PromoUi.waitToast("Đã xuất chứng từ ra");
		assertTrue(ReportTesting.workbookXml(file).contains("Chứng từ"));
		assertTrue(ReportTesting.sharedStrings(file).contains("HD0001"));

		// Mở một dòng của bảng theo thời gian cũng mở danh sách chứng từ của khoảng ngày đó
		Fx.run(window::close);
		Fx.run(() -> {
			view.periodTable().node().getSelectionModel().select(0);
			view.periodTable().node().fireEvent(new javafx.scene.input.KeyEvent(
					javafx.scene.input.KeyEvent.KEY_PRESSED, "", "", javafx.scene.input.KeyCode.ENTER, false, false,
					false, false));
		});
		Fx.waitUntil("mở chứng từ từ bảng", () -> ReportTesting.documentsWindows() == 1);
		Fx.waitUntil("tải chứng từ của dòng đầu", () -> THIS_MONTH.from().equals(
				ReportTesting.param(ReportTesting.last(stub, "/api/reports/documents"), "from")));
	}

	private static DocumentsDialog dialogOf(Stage window) {
		return Fx.call(() -> (DocumentsDialog) window.getScene().getRoot().getProperties().get(DocumentsDialog.class));
	}

	private static ReportDocumentDto rowOf(DocumentsDialog dialog, String id) {
		return dialog.table().rows().stream().filter(d -> d.documentId().equals(id)).findFirst().orElseThrow();
	}

	@Test
	void exportsWorkbookWithSheetsOfScreen() throws Exception {
		saveFile.set(dir);
		stores.set(2);
		open();
		ui.click("#report-export");
		Path file = dir.resolve("ThongKeDoanhThu_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(file);
		PromoUi.waitToast("Đã xuất số liệu ra " + file.getFileName());
		String workbook = ReportTesting.workbookXml(file);
		for (String sheet : List.of("Tổng quan", "Theo thời gian", "Theo cửa hàng", "Thuế GTGT", "Thanh toán")) {
			assertTrue(workbook.contains("name=\"" + sheet + "\""), sheet + " trong " + workbook);
		}
		String text = ReportTesting.sharedStrings(file);
		assertTrue(text.contains("Thống kê doanh thu"));
		assertTrue(text.contains("Cửa hàng: Toàn chuỗi"));
		assertTrue(text.contains("Lợi nhuận gộp"));
		assertTrue(text.contains("Nguyễn Văn An"), "Người xuất");

		// Huỷ chọn file: không ghi gì
		saveFile.set(null);
		ui.click("#report-export");
		Fx.sleep(200);
		try (var files = Files.list(dir)) {
			assertEquals(1, files.count());
		}
	}

	@Test
	void serverErrorClearsFiguresAndRetryLoads() {
		AtomicBoolean failing = new AtomicBoolean(true);
		stub.on("GET", "/api/reports/sales",
				(r, p) -> failing.get() ? problem(500, "INTERNAL_ERROR", "Máy chủ đang bảo trì") : json(sales(r)));
		stub.install(Permission.REPORT_VIEW);
		stage = TestStage.show(SalesReportView::new);
		SalesReportView view = stage.content();
		Fx.waitUntil("hiện lỗi", () -> view.errorState().isVisible());
		Fx.run(() -> {
			assertTrue(view.errorState().title().contains("Không tải được số liệu"));
			assertTrue(view.filterBar().statusIsError());
			assertTrue(view.filterBar().statusText().contains("Máy chủ đang bảo trì"));
			assertTrue(view.exportButton().isDisabled());
			assertEquals("—", view.tile("tile-revenue").value());
			assertTrue(view.periodTable().rows().isEmpty());
			assertEquals(0, view.chart().seriesCount());
		});
		PromoUi.waitToast("Không tải được số liệu thống kê");

		failing.set(false);
		ui.click("#report-retry");
		ReportTesting.waitLoaded(view);
		Fx.run(() -> {
			assertFalse(view.errorState().isVisible());
			assertFalse(view.filterBar().statusIsError());
			assertFalse(view.periodTable().rows().isEmpty());
		});
	}

	@Test
	void emptyPeriodShowsBanner() {
		stub.on("GET", "/api/reports/sales", (r, p) -> json(empty(r)));
		stub.install(Permission.REPORT_VIEW);
		stage = TestStage.show(SalesReportView::new);
		SalesReportView view = ReportTesting.waitLoaded(stage.content());
		Fx.run(() -> {
			assertEquals("Không có hoá đơn hay đơn đổi trả nào trong kỳ này", view.emptyText());
			assertEquals("Không có doanh thu trong kỳ", view.chart().emptyText());
			assertEquals("Chưa có hoá đơn trong kỳ", view.paymentChart().emptyText());
		});
	}

	private static SalesReportDto empty(PromoStub.Request r) {
		SalesReportDto base = ReportFixtures.sales(ReportTesting.param(r, "from"), false, false, 1, 0);
		var zero = new com.omegabook.common.dto.report.SalesFigures(0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, null,
				null, null, null, 0);
		return new SalesReportDto(base.header(), base.grouping(), zero, null,
				List.of(new com.omegabook.common.dto.report.SalesPoint(base.header().from(), base.header().from(),
						zero)),
				null, List.of(), List.of(), new com.omegabook.common.dto.report.PaymentSummary(0, 0, 0, 0, 0, 0, 0,
						0));
	}

	@Test
	void lateResultOfOldFilterIsIgnored() throws Exception {
		CountDownLatch release = new CountDownLatch(1);
		stub.on("GET", "/api/reports/sales", (r, p) -> {
			if (THIS_MONTH.from().equals(ReportTesting.param(r, "from"))) {
				release.await(10, TimeUnit.SECONDS);
			}
			return json(sales(r));
		});
		stub.install(Permission.REPORT_VIEW);
		stage = TestStage.show(SalesReportView::new);
		SalesReportView view = stage.content();
		Fx.waitUntil("đang tải tháng này", () -> !stub.requests("GET", "/api/reports/sales").isEmpty());
		ui.click("#period-last-month");
		ReportTesting.waitLoaded(view);
		assertEquals(LAST_MONTH.from(), view.loadedFilter().from());

		release.countDown();
		Fx.waitUntil("kết quả cũ đã về", () -> stub.requests("GET", "/api/reports/sales").size() >= 2);
		Fx.sleep(400);
		Fx.run(() -> {
			assertEquals(LAST_MONTH.from(), view.data().header().from(), "Kết quả về muộn của bộ lọc cũ bị bỏ");
			assertEquals(days(LAST_MONTH), view.periodTable().rows().size());
			assertFalse(view.isLoading());
		});
	}

	@Test
	void repeatedReloadReplacesChartNodes() {
		SalesReportView view = open();
		int bars = Fx.call(() -> view.chart().chart().lookupAll(".chart-bar").size());
		assertEquals(2 * days(THIS_MONTH), bars - Fx.call(() -> view.chart().chart()
				.lookupAll(".chart-legend-item-symbol").size()));
		for (int i = 0; i < 4; i++) {
			int count = stub.requests("GET", "/api/reports/sales").size();
			ui.click("#report-refresh");
			Fx.waitUntil("tải lại", () -> stub.requests("GET", "/api/reports/sales").size() > count);
			ReportTesting.waitLoaded(view);
		}
		Fx.run(() -> {
			assertEquals(2, ((XYChart<?, ?>) view.chart().chart()).getData().size());
			assertEquals(bars, view.chart().chart().lookupAll(".chart-bar").size(), "Không dồn node cũ");
			assertEquals(days(THIS_MONTH), view.periodTable().node().getItems().size() - 1);
		});
	}

	@Test
	void labelsAreVietnamese() {
		SalesReportView view = open();
		assertTrue(Fx.call(() -> PromoUi.hasText(view, "Thống kê doanh thu")));
		assertTrue(Fx.call(() -> ((Label) view.lookup(".ob-page-title")).getText().equals("Thống kê doanh thu")));
	}
}
