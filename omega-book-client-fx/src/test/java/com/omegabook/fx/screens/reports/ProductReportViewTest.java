package com.omegabook.fx.screens.reports;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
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

import com.omegabook.client.report.ProductGroups.GroupRow;
import com.omegabook.client.report.ProductGroups.Grouping;
import com.omegabook.client.report.ProductGroups.Measure;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Ui;

/**
 * Thống kê hàng hoá với máy chủ giả: tham số kỳ / cửa hàng, ô số, lọc trên máy (tìm, loại khoá ô lọc, nhà xuất bản
 * gộp hoa thường), theo nhóm (biểu đồ, chỉ số theo quyền), hàng chậm bán (tải khi mở thẻ, số ngày, kết quả muộn bị
 * bỏ, lỗi), xuất Excel theo thẻ đang mở.
 */
class ProductReportViewTest {

	private static final ReportPeriod.Range THIS_MONTH = ReportPeriod.THIS_MONTH.range(LocalDate.now());

	private final PromoUi ui = new PromoUi();
	private final AtomicReference<Path> saveFile = new AtomicReference<>();
	private final AtomicBoolean profit = new AtomicBoolean(true);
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
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(ReportFixtures.HOME)));
		stub.on("GET", "/api/reports/products", (r, p) -> json(ReportFixtures
				.products(ReportTesting.param(r, "from"), ReportTesting.param(r, "to"), profit.get())));
		stub.on("GET", "/api/reports/slow-movers",
				(r, p) -> json(ReportFixtures.slowMovers(Integer.parseInt(r.param("days")), profit.get())));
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

	private ProductReportView open(Permission... permissions) {
		stub.install(permissions);
		stage = TestStage.show(ProductReportView::new);
		return ReportTesting.waitLoaded(stage.content());
	}

	@Test
	void loadsProductsTilesAndGroups() {
		ProductReportView view = open(Permission.REPORT_VIEW, Permission.REPORT_PROFIT_VIEW);
		PromoStub.Request request = ReportTesting.last(stub, "/api/reports/products");
		assertEquals(THIS_MONTH.from(), ReportTesting.param(request, "from"));
		assertEquals(THIS_MONTH.to(), ReportTesting.param(request, "to"));
		assertTrue(stub.requests("GET", "/api/reports/slow-movers").isEmpty(), "Hàng chậm bán chỉ tải khi mở thẻ");
		Fx.run(() -> {
			assertEquals("3", view.tile("tile-products").value());
			assertEquals("52", view.tile("tile-net-quantity").value());
			assertEquals(List.of("SP3", "SP1", "SP2"),
					view.productTable().node().getItems().stream().map(ProductSalesRow::productId).toList(),
					"Mặc định sắp theo SL thực bán giảm dần");
			assertTrue(view.productTable().columnNames().contains("Lợi nhuận gộp"));
			assertEquals(3, view.measureChip().choices().size(), "Có quyền: sắp theo lợi nhuận được");
			assertEquals(List.of("Thiếu nhi", "Văn học"),
					view.groupTable().rows().stream().map(GroupRow::label).toList());
			assertEquals(1, view.groupChart().seriesCount());
			assertEquals(List.of("Thiếu nhi", "Văn học"), view.groupChart().categories());
			assertTrue(view.salesTotalsText().startsWith("3 sản phẩm  ·  SL thực bán: 52"));
			assertEquals(List.of("Tất cả nhà xuất bản", "NXB Kim Đồng"),
					view.publisherChip().choices().stream().map(c -> c.label()).toList(), "Gộp hoa thường");
		});

		Fx.run(() -> view.salesTabs().getSelectionModel().select(1));
		ui.chip("filter-" + Ui.slug("Nhóm theo"), "Thương hiệu");
		Fx.waitUntil("nhóm theo thương hiệu",
				() -> view.groupChart().categories().equals(List.of("Thiên Long")));
		assertTrue(Fx.call(view::groupNoteText).startsWith("Chỉ tính văn phòng phẩm"));
		assertEquals(Grouping.BRAND, Fx.call(() -> view.groupingChip().value()));
	}

	@Test
	void localFiltersNarrowTablesWithoutReload() {
		profit.set(false);
		ProductReportView view = open(Permission.REPORT_VIEW);
		int requests = stub.requests("GET", "/api/reports/products").size();
		ui.type("#product-search", "dế");
		Fx.waitUntil("lọc theo tên", () -> view.productTable().rows().size() == 1);
		assertTrue(Fx.call(view::salesTotalsText).startsWith("1 sản phẩm (lọc từ 3)"));
		assertEquals("1", Fx.call(() -> view.tile("tile-products").value()));

		ui.type("#product-search", "");
		ui.chip("filter-" + Ui.slug("Loại"), ProductKind.STATIONERY.displayName());
		Fx.waitUntil("lọc văn phòng phẩm", () -> view.productTable().rows().size() == 1
				&& view.productTable().rows().get(0).productId().equals("SP3"));
		Fx.run(() -> {
			assertTrue(view.categoryChip().node().isDisabled(), "Văn phòng phẩm: khoá ô thể loại sách");
			assertTrue(view.publisherChip().node().isDisabled());
			assertFalse(view.brandChip().node().isDisabled());
			assertEquals("Không có sách nào bán trong kỳ (theo bộ lọc)", view.groupChart().emptyText());
		});

		ui.click("#product-clear-filters");
		Fx.waitUntil("bỏ lọc", () -> view.productTable().rows().size() == 3);
		ui.chip("filter-" + Ui.slug("Nhà xuất bản"), "NXB Kim Đồng");
		Fx.waitUntil("lọc nhà xuất bản", () -> view.productTable().rows().size() == 2);
		assertEquals(requests, stub.requests("GET", "/api/reports/products").size(), "Lọc trên máy, không gọi lại");

		Fx.run(() -> {
			assertFalse(view.productTable().columnNames().contains("Lợi nhuận gộp"), "Không có quyền lợi nhuận");
			assertEquals(List.of(Measure.NET_REVENUE, Measure.NET_QUANTITY),
					view.measureChip().choices().stream().map(c -> c.value()).toList());
		});
	}

	@Test
	void slowMoversLoadOnTabWithOwnDaysExportAndStaleGuard() throws Exception {
		saveFile.set(dir);
		CountDownLatch release = new CountDownLatch(1);
		stub.on("GET", "/api/reports/slow-movers", (r, p) -> {
			if ("30".equals(r.param("days"))) {
				release.await(10, TimeUnit.SECONDS);
			}
			return json(ReportFixtures.slowMovers(Integer.parseInt(r.param("days")), true));
		});
		ProductReportView view = open(Permission.REPORT_VIEW, Permission.REPORT_PROFIT_VIEW);
		Fx.run(() -> view.tabs().getSelectionModel().select(1));
		Fx.waitUntil("tải hàng chậm bán", () -> view.slowTable().rows().size() == 2);
		assertEquals("90", ReportTesting.last(stub, "/api/reports/slow-movers").param("days"), "Mặc định 90 ngày");
		assertTrue(Fx.call(view::slowStatusText).contains("không bán từ 01/09/2026"));
		assertTrue(Fx.call(view::slowTotalsText).startsWith("2 dòng  ·  Tồn: 15  ·  Giá trị tồn"));
		Fx.run(() -> assertEquals("SP9", view.slowTable().node().getItems().get(0).productId(),
				"Chưa bán đứng đầu (bán gần nhất tăng dần)"));

		// Đổi 30 ngày (chậm) rồi 180 ngày: chỉ kết quả 180 ngày được hiện
		ui.chip("filter-" + Ui.slug("Không bán trong"), "30 ngày");
		ui.chip("filter-" + Ui.slug("Không bán trong"), "180 ngày");
		Fx.waitUntil("kết quả 180 ngày", () -> view.slowTable().rows().size() == 2
				&& view.slowStatusText().startsWith("Cửa hàng"));
		release.countDown();
		Fx.sleep(300);

		ui.click("#report-export");
		Path file = dir.resolve("HangChamBan_180ngay_2026-09-01.xlsx");
		ReportTesting.waitFile(file);
		assertTrue(ReportTesting.workbookXml(file).contains("Hàng chậm bán"));

		// Thẻ bán hàng: xuất theo kỳ
		Fx.run(() -> view.tabs().getSelectionModel().select(0));
		ui.click("#report-export");
		Path sales = dir.resolve("ThongKeHangHoa_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(sales);
		String workbook = ReportTesting.workbookXml(sales);
		assertTrue(workbook.contains("Theo sản phẩm") && workbook.contains("Theo nhóm"));
	}

	@Test
	void slowMoversErrorShowsStatus() {
		stub.on("GET", "/api/reports/slow-movers", (r, p) -> problem(500, "INTERNAL_ERROR", "Lỗi tồn kho"));
		ProductReportView view = open(Permission.REPORT_VIEW);
		Fx.run(() -> view.tabs().getSelectionModel().select(1));
		Fx.waitUntil("báo lỗi", () -> view.slowStatusText().contains("Không tải được hàng chậm bán"));
		assertTrue(Fx.call(() -> view.exportButton().isDisabled()));
	}
}
