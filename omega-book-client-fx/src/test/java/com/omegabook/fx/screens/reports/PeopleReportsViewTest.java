package com.omegabook.fx.screens.reports;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.report.ReportPeriod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.screens.reports.CustomerData.RankLine;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.Ui;

/**
 * Thống kê khách hàng và nhân viên với máy chủ giả: kỳ so sánh gửi server, ô số (tỉ lệ so bằng điểm %), bảng theo
 * hạng, biểu đồ giới tính × tuổi đổi chỉ số không tải lại, khách mua nhiều nhất; người bán (biểu đồ theo tên, dòng
 * tổng, lợi nhuận theo quyền), thẻ ca thu ngân chỉ khi server trả, xuất Excel, lỗi.
 */
class PeopleReportsViewTest {

	private static final ReportPeriod.Range THIS_MONTH = ReportPeriod.THIS_MONTH.range(LocalDate.now());

	private final PromoUi ui = new PromoUi();
	private final AtomicReference<Path> saveFile = new AtomicReference<>();
	private final AtomicBoolean cashiers = new AtomicBoolean(true);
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
		stub.on("GET", "/api/reports/customers", (r, p) -> json(ReportFixtures.customers(
				ReportTesting.param(r, "from"), ReportTesting.param(r, "to"), !"NONE".equals(r.param("compare")))));
		stub.on("GET", "/api/reports/employees", (r, p) -> json(ReportFixtures.employees(
				ReportTesting.param(r, "from"), ReportTesting.param(r, "to"), profit.get(), cashiers.get())));
		stub.install(Permission.REPORT_VIEW);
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

	@Test
	void customerReportComparesRatesInPointsAndSwitchesMeasureLocally() throws Exception {
		saveFile.set(dir);
		stage = TestStage.show(CustomerReportView::new);
		CustomerReportView view = ReportTesting.waitLoaded(stage.content());
		assertEquals("PREVIOUS_PERIOD", ReportTesting.last(stub, "/api/reports/customers").param("compare"));
		Fx.run(() -> {
			assertEquals("+3 điểm %", view.tile("tile-member-share").deltaText());
			assertEquals("up", view.tile("tile-member-share").deltaStyle());
			assertEquals("+5 điểm %", view.tile("tile-repeat").deltaText());
			assertEquals("+33,3%", view.tile("tile-customers").deltaText());
			assertEquals(List.of("Chưa có hạng", "Bạc", "Vàng"),
					view.rankTable().rows().stream().map(RankLine::label).toList());
			assertEquals(3, view.rankChart().series().get(0).points().size());
			assertEquals(12, view.demographicTable().rows().size());
			assertEquals(3, view.demographicChart().seriesCount(), "Nam, Nữ, Không rõ");
			assertEquals(List.of("Dưới 18 tuổi", "Từ 18 đến 40 tuổi", "Trên 40 tuổi", "Không rõ"),
					view.demographicChart().categories());
			assertEquals(2, view.topTable().rows().size());
		});

		int requests = stub.requests("GET", "/api/reports/customers").size();
		Fx.run(() -> view.tabs().getSelectionModel().select(1));
		ui.chip("filter-" + Ui.slug("Biểu đồ theo"), "Doanh thu thuần");
		Fx.waitUntil("biểu đồ theo doanh thu",
				() -> view.demographicChart().series().get(1).points().get(1).value() == 2_500_000);
		assertEquals(requests, stub.requests("GET", "/api/reports/customers").size(), "Không tải lại");

		ui.chip("report-compare", ReportCompare.NONE.displayName());
		Fx.waitUntil("bỏ so sánh",
				() -> "NONE".equals(ReportTesting.last(stub, "/api/reports/customers").param("compare")));
		ReportTesting.waitLoaded(view);
		assertEquals("", Fx.call(() -> view.tile("tile-member-share").deltaText()));
		assertEquals("", Fx.call(() -> view.tile("tile-member-share").previousText()));

		ui.click("#report-export");
		Path file = dir.resolve("ThongKeKhachHang_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(file);
		String workbook = ReportTesting.workbookXml(file);
		for (String sheet : List.of("Tổng quan", "Theo hạng", "Theo giới tính, tuổi", "Khách mua nhiều nhất")) {
			assertTrue(workbook.contains("name=\"" + sheet + "\""), sheet);
		}
		assertTrue(ReportTesting.sharedStrings(file).contains("090****123"));
	}

	@Test
	void employeeReportShowsCashierTabOnlyWhenServerSendsIt() throws Exception {
		saveFile.set(dir);
		stage = TestStage.show(EmployeeReportView::new);
		EmployeeReportView view = ReportTesting.waitLoaded(stage.content());
		Fx.run(() -> {
			assertEquals(2, view.tabs().getTabs().size(), "Có ca thu ngân");
			assertEquals(1, view.cashierTable().rows().size());
			assertEquals(List.of("Nguyễn Văn An · Omega Quận 1", "Trần Bình · Omega Quận 1"),
					view.chart().categories(), "Theo tên; xem nhiều cửa hàng thì ghi kèm cửa hàng");
			assertEquals("2", view.tile("tile-employee-sellers").value());
			assertEquals("100", view.tile("tile-employee-bills").value());
			assertTrue(view.sellerTable().columnNames().contains("Lợi nhuận gộp"));
			assertTrue(view.sellerTotalsText().startsWith("2 dòng  ·  Số hoá đơn: 100"));
		});
		ui.click("#report-export");
		Path file = dir.resolve("ThongKeNhanVien_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(file);
		assertTrue(ReportTesting.workbookXml(file).contains("name=\"Ca thu ngân\""));

		cashiers.set(false);
		profit.set(false);
		ui.click("#report-refresh");
		Fx.waitUntil("ẩn thẻ ca thu ngân", () -> view.tabs().getTabs().size() == 1 && !view.isLoading());
		Fx.run(() -> {
			assertTrue(view.cashierTable().rows().isEmpty());
			assertFalse(view.sellerTable().columnNames().contains("Lợi nhuận gộp"));
			assertFalse(view.sellerTotalsText().contains("Lợi nhuận"));
		});
		Path second = dir.resolve("ThongKeNhanVien_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + "_2.xlsx");
		ReportFiles.use((owner, name) -> second);
		ui.click("#report-export");
		ReportTesting.waitFile(second);
		assertFalse(ReportTesting.workbookXml(second).contains("Ca thu ngân"));
		assertTrue(ReportTesting.sharedStrings(second).contains("cần quyền xem quỹ tiền mặt"));
	}

	@Test
	void employeeErrorState() {
		stub.on("GET", "/api/reports/employees", (r, p) -> problem(500, "INTERNAL_ERROR", "Lỗi máy chủ"));
		stage = TestStage.show(EmployeeReportView::new);
		EmployeeReportView view = stage.content();
		Fx.waitUntil("hiện lỗi", () -> view.errorState().isVisible());
		Fx.run(() -> {
			assertEquals(1, view.tabs().getTabs().size());
			assertTrue(view.sellerTable().rows().isEmpty());
			assertEquals(0, view.chart().seriesCount());
		});
	}
}
