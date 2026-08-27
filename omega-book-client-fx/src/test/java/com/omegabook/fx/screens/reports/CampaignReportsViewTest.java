package com.omegabook.fx.screens.reports;

import static com.omegabook.fx.screens.promotions.PromoStub.json;
import static com.omegabook.fx.screens.promotions.PromoStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.report.ReportFormat;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.common.dto.report.PromotionReportRow;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.promotions.PromoStub;
import com.omegabook.fx.screens.promotions.PromoUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

/**
 * Thống kê khuyến mãi và voucher với máy chủ giả: không có ô so sánh, tham số kỳ / cửa hàng, ô số, biểu đồ tròn và
 * thanh (tối đa 10), bảng (sắp theo tiền giảm), xuất Excel kèm dòng ghi chú, lỗi, kết quả muộn bị bỏ.
 */
class CampaignReportsViewTest {

	private static final LocalDate TODAY = LocalDate.now();
	private static final ReportPeriod.Range THIS_MONTH = ReportPeriod.THIS_MONTH.range(TODAY);
	private static final ReportPeriod.Range LAST_7 = ReportPeriod.LAST_7_DAYS.range(TODAY);

	private final PromoUi ui = new PromoUi();
	private final AtomicReference<Path> saveFile = new AtomicReference<>();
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
		stub.on("GET", "/api/reports/promotions", (r, p) -> json(
				ReportFixtures.promotions(ReportTesting.param(r, "from"), ReportTesting.param(r, "to"))));
		stub.on("GET", "/api/reports/vouchers", (r, p) -> json(
				ReportFixtures.vouchers(ReportTesting.param(r, "from"), ReportTesting.param(r, "to"))));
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
	void promotionReportTilesChartsTableAndExport() throws Exception {
		saveFile.set(dir);
		stage = TestStage.show(PromotionReportView::new);
		PromotionReportView view = ReportTesting.waitLoaded(stage.content());
		PromoStub.Request request = ReportTesting.last(stub, "/api/reports/promotions");
		assertEquals(THIS_MONTH.from(), ReportTesting.param(request, "from"));
		assertNull(request.param("compare"), "Báo cáo không có so sánh");
		assertFalse(Fx.call(() -> view.filterBar().compareChip().node().isVisible()
				&& view.filterBar().compareChip().node().getParent() != null), "Không có ô so sánh");

		Fx.run(() -> {
			assertEquals("30", view.tile("tile-promotion-bills").value());
			assertEquals(ReportFormat.percent(30.0) + " số hoá đơn trong kỳ", view.tile("tile-promotion-bills")
					.detail());
			assertEquals("", view.tile("tile-promotion-bills").deltaText());
			assertEquals(ReportFormat.money(78_000), view.tile("tile-promotion-discount").value());
			assertEquals("12", view.tile("tile-promotion-programs").value());
			assertEquals(2, view.billChart().series().get(0).points().size());
			assertEquals(1, view.discountChart().seriesCount());
			assertEquals(CampaignData.CHART_LIMIT, view.discountChart().categories().size());
			assertEquals("KM12", view.promotionTable().node().getItems().get(0).promotionId(),
					"Sắp theo tiền giảm giảm dần");
			assertEquals("Tổng", view.billTable().total().label());
			assertTrue(view.programTitle().startsWith("Các chương trình khuyến mãi: 12 chương trình"));
			PromotionReportRow order = view.promotionTable().rows().stream()
					.filter(r -> r.promotionId().equals("KM2")).findFirst().orElseThrow();
			int row = view.promotionTable().node().getItems().indexOf(order);
			assertEquals("", view.promotionTable().cellText(row, "Số lượng hàng"), "KM hoá đơn: không có số lượng");
		});

		ui.click("#report-export");
		Path file = dir.resolve("ThongKeKhuyenMai_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(file);
		assertTrue(ReportTesting.workbookXml(file).contains("name=\"Khuyến mãi\""));
		String text = ReportTesting.sharedStrings(file);
		assertTrue(text.contains("chỉ có số liệu từ giai đoạn 6"));
		assertTrue(text.contains("Hoá đơn có và không có khuyến mãi"));
	}

	@Test
	void promotionLateResultIgnored() {
		CountDownLatch release = new CountDownLatch(1);
		stub.on("GET", "/api/reports/promotions", (r, p) -> {
			if (THIS_MONTH.from().equals(ReportTesting.param(r, "from"))) {
				release.await(10, TimeUnit.SECONDS);
			}
			return json(ReportFixtures.promotions(ReportTesting.param(r, "from"), ReportTesting.param(r, "to")));
		});
		stage = TestStage.show(PromotionReportView::new);
		PromotionReportView view = stage.content();
		Fx.waitUntil("đang tải", () -> !stub.requests("GET", "/api/reports/promotions").isEmpty());
		ui.click("#period-last-7-days");
		ReportTesting.waitLoaded(view);
		release.countDown();
		Fx.sleep(400);
		assertEquals(LAST_7.from(), Fx.call(() -> view.data().header().from()));
	}

	@Test
	void voucherReportTilesTablesAndExport() throws Exception {
		saveFile.set(dir);
		stage = TestStage.show(VoucherReportView::new);
		VoucherReportView view = ReportTesting.waitLoaded(stage.content());
		ui.chip("report-store", "Omega Quận 1");
		Fx.waitUntil("lọc cửa hàng",
				() -> "CH01".equals(ReportTesting.last(stub, "/api/reports/vouchers").param("storeId")));
		ReportTesting.waitLoaded(view);
		Fx.run(() -> {
			assertEquals("25", view.tile("tile-voucher-bills").value());
			assertEquals(ReportFormat.money(450_000), view.tile("tile-voucher-discount").value());
			assertEquals("25 / 100", view.tile("tile-voucher-used").value());
			assertEquals("Tỉ lệ dùng " + ReportFormat.percent(25.0), view.tile("tile-voucher-used").detail());
			assertEquals(List.of("0% / không chịu thuế", com.omegabook.client.report.ReportText.voucherVatRate(8.0)),
					view.vatTable().rows().stream().map(CampaignData.VatRow::label).toList());
			assertEquals(ReportFormat.money(450_000), view.vatTable().cellText(2, "Tiền voucher đã giảm (gồm VAT)"));
			assertEquals("DV1", view.batchTable().node().getItems().get(0).batchId());
			assertEquals(2, view.discountChart().categories().size());
			assertEquals(2, view.billChart().series().get(0).points().size());
			assertTrue(view.batchTitle().contains("2 đợt"));
		});
		ui.click("#report-export");
		Path file = dir.resolve("ThongKeVoucher_" + THIS_MONTH.from() + "_" + THIS_MONTH.to() + ".xlsx");
		ReportTesting.waitFile(file);
		String text = ReportTesting.sharedStrings(file);
		assertTrue(text.contains("Cửa hàng: Toàn chuỗi"));
		assertTrue(text.contains("Tiền voucher đã giảm theo thuế suất"));
		assertTrue(text.contains("giai đoạn 10"));
	}

	@Test
	void voucherErrorState() {
		stub.on("GET", "/api/reports/vouchers", (r, p) -> problem(403, "FORBIDDEN", "Không có quyền xem thống kê"));
		stage = TestStage.show(VoucherReportView::new);
		VoucherReportView view = stage.content();
		Fx.waitUntil("hiện lỗi", () -> view.errorState().isVisible());
		Fx.run(() -> {
			assertTrue(view.filterBar().statusText().contains("Không có quyền xem thống kê"));
			assertTrue(view.batchTable().rows().isEmpty());
			assertEquals("—", view.tile("tile-voucher-discount").value());
			assertTrue(view.exportButton().isDisabled());
		});
	}
}
