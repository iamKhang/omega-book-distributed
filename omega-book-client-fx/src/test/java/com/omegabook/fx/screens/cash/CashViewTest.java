package com.omegabook.fx.screens.cash;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.page;
import static com.omegabook.fx.screens.inventory.StockUi.waitLoaded;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.MoneyField;

import javafx.scene.control.DatePicker;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;

/** Ca thu ngân, kết toán ngày, quầy và cài đặt quỹ, phiếu hệ thống cũ với máy chủ giả. */
class CashViewTest {

	private final StockUi ui = new StockUi();
	private InventoryStub stub;
	private final Map<String, CashSessionDto> sessions = new ConcurrentHashMap<>();

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi"),
				new StoreDto("CH02", "Omega Thủ Đức", "2 Võ Văn Ngân"))));
		// CA01 đang mở (của người khác), CA02 lệch chưa giải trình (của mình), CA03 chờ quản lý (của người khác)
		sessions.put("CA01", CashData.session("CA01", CashSessionStatus.OPEN, null, null, false, null, "NV0005",
				"Võ Thị Em"));
		sessions.put("CA02", CashData.session("CA02", CashSessionStatus.CLOSED, -20000.0, null, false, null));
		sessions.put("CA03", CashData.session("CA03", CashSessionStatus.CLOSED, -300000.0, "Thối nhầm cho khách",
				true, null, "NV0005", "Võ Thị Em"));
		stub.on("GET", "/api/cash-sessions", (r, p) -> json(page(sessions.values().stream()
				.sorted((a, b) -> a.sessionId().compareTo(b.sessionId())).map(CashData::summary)
				.filter(s -> !"true".equals(r.param("pendingReview")) || s.needsReview() && !s.reviewed())
				.toList(), r)));
		stub.on("GET", "/api/cash-sessions/(CA\\d+)", (r, p) -> json(sessions.get(p.group(1))));
		stub.on("GET", "/api/cash-settings/CH01",
				(r, p) -> json(new CashSettingsDto("CH01", "Omega Quận 1", 1500000, 100000)));
	}

	@AfterEach
	void stop() {
		stub.close();
		StockUi.closeOwnedWindows();
	}

	private static CashSessionDto with(CashSessionDto s, String explanation, String reviewedBy) {
		return new CashSessionDto(s.sessionId(), s.storeId(), s.storeName(), s.registerId(), s.registerName(),
				s.status(), s.businessDate(), s.blind(), s.openedAt(), s.openedById(), s.openedByName(),
				s.openingCounted(), s.openingExpected(), s.openingNote(), s.closedAt(), s.closedById(),
				s.closedByName(), s.witnessId(), s.witnessName(), s.closedOnBehalf(), s.expected(), s.counted(),
				s.variance(), s.keptFloat(), s.handedOver(), s.closingNote(), explanation, s.needsReview(), reviewedBy,
				reviewedBy == null ? null : LocalDateTime.of(2026, 12, 14, 18, 0), reviewedBy == null ? null : "Đã nhắc",
				s.totals(), s.openingCounts(), s.closingCounts(), s.drops());
	}

	@Test
	void cashSessionsExplainReviewAndCloseOnBehalf() {
		stub.install(Permission.CASH_VIEW, Permission.CASH_MANAGE);
		stub.on("PUT", "/api/cash-sessions/CA02/explanation", (r, p) -> {
			sessions.put("CA02", with(sessions.get("CA02"), "Thối nhầm", null));
			return json(sessions.get("CA02"));
		});
		stub.on("POST", "/api/cash-sessions/CA03/review", (r, p) -> {
			sessions.put("CA03", with(sessions.get("CA03"), sessions.get("CA03").explanation(), "Nguyễn Văn An"));
			return json(sessions.get("CA03"));
		});
		try (TestStage window = TestStage.show(CashSessionsView::new)) {
			ui.robot().targetWindow(window.stage());
			CashSessionsView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("cột xử lí", () -> StockUi.hasText(view.table(), "Chưa giải trình")
					&& StockUi.hasText(view.table(), "Chờ quản lý xác nhận") && StockUi.hasText(view.table(), "Thiếu"));
			// Dòng cần chú ý được tô
			Fx.waitUntil("tô dòng", () -> view.table().lookupAll(".table-row-cell").stream()
					.anyMatch(n -> n instanceof TableRow<?> row && row.getItem() != null
							&& n.getPseudoClassStates().stream().anyMatch(c -> c.getPseudoClassName().equals("attention"))));
			ui.chip("filter-trang-thai", "Chờ quản lý xác nhận");
			Fx.waitUntil("chỉ ca chờ", () -> !view.loadingProperty().get() && view.table().getItems().size() == 1);
			assertTrue(stub.requests("GET", "/api/cash-sessions").stream()
					.anyMatch(r -> "true".equals(r.param("pendingReview")) && r.param("status") == null));
			ui.chip("filter-trang-thai", "Tất cả");
			Fx.waitUntil("đủ ca", () -> !view.loadingProperty().get() && view.table().getItems().size() == 3);

			// Ca của mình, lệch, chưa có lí do: giải trình (hộp thoại dùng chung với màn hình bán hàng)
			ui.open(view, s -> s.sessionId().equals("CA02"));
			Fx.waitUntil("chi tiết CA02", () -> "Ca CA02".equals(ui.text("#doc-id")));
			TableView<?> steps = ui.table("#cash-steps");
			assertEquals(3, Fx.call(() -> steps.getItems().size()));
			Fx.waitUntil("bước theo mệnh giá", () -> StockUi.hasText(steps, "500.000×3")
					&& StockUi.hasText(steps, "Nộp tiền NT01"));
			assertFalse(ui.present("#action-xac-nhan-chenh-lech"));
			ui.click("#action-giai-trinh-chenh-lech");
			ui.type("#cash-explanation", "Thối nhầm");
			ui.click("#form-ok");
			waitToast("Đã ghi lí do chênh lệch");
			assertTrue(stub.requests("PUT", "/api/cash-sessions/CA02/explanation").get(0).text().contains("Thối nhầm"));

			// Ca của người khác, đã có lí do: quản lý xác nhận, ý kiến bắt buộc
			ui.open(view, s -> s.sessionId().equals("CA03"));
			Fx.waitUntil("chi tiết CA03", () -> "Ca CA03".equals(ui.text("#doc-id")));
			ui.click("#action-xac-nhan-chenh-lech");
			ui.waitFor("#cash-review-dialog");
			assertTrue(ui.dialogText("Lí do của thu ngân: Thối nhầm cho khách"));
			ui.click("#form-ok");
			Fx.waitUntil("ý kiến bắt buộc", () -> ui.dialogText("Vui lòng nhập ý kiến xử lí"));
			ui.type("#cash-review-note", "Đã nhắc nhở thu ngân");
			ui.click("#form-ok");
			waitToast("Đã xác nhận chênh lệch của ca CA03");
			assertTrue(stub.requests("POST", "/api/cash-sessions/CA03/review").get(0).text().contains("Đã nhắc nhở"));
			Fx.waitUntil("hết chờ xác nhận", () -> !ui.present("#action-xac-nhan-chenh-lech"));

			// Ca đang mở của người khác: kết ca hộ
			ui.open(view, s -> s.sessionId().equals("CA01"));
			Fx.waitUntil("chi tiết CA01", () -> "Ca CA01".equals(ui.text("#doc-id")));
			ui.click("#action-ket-ca");
			Fx.waitUntil("hộp kết ca hộ", () -> ui.dialogText("Bạn đang kết ca hộ người mở ca."));
			assertEquals(1500000.0, Fx.call(() -> ((MoneyField) ui.find("#cash-kept")).getValue()));
			ui.dialogButton("Đóng");
			Fx.waitUntil("đóng hộp kết ca", () -> !ui.present("#cash-kept"));
			assertTrue(stub.requests("POST", "/api/cash-sessions/CA01/close").isEmpty());
		}
	}

	@Test
	void cashSessionsWithoutManage() {
		stub.install(Permission.CASH_VIEW);
		try (TestStage window = TestStage.show(CashSessionsView::new)) {
			ui.robot().targetWindow(window.stage());
			CashSessionsView view = window.content();
			waitLoaded(view);
			ui.open(view, s -> s.sessionId().equals("CA01"));
			Fx.waitUntil("chi tiết CA01", () -> "Ca CA01".equals(ui.text("#doc-id")));
			Fx.waitUntil("nút kết ca", () -> ui.present("#action-ket-ca"));
			assertTrue(ui.find("#action-ket-ca").isDisabled());
			ui.open(view, s -> s.sessionId().equals("CA03"));
			Fx.waitUntil("chi tiết CA03", () -> "Ca CA03".equals(ui.text("#doc-id")));
			assertFalse(ui.present("#action-xac-nhan-chenh-lech"));
			assertTrue(ui.find("#action-giai-trinh-chenh-lech").isDisabled());
			assertFalse(ui.find("#action-in-phieu").isDisabled());
		}
	}

	@Test
	void dayCloseChecksBlockersAtmAndCreates() {
		stub.install(Permission.CASH_VIEW, Permission.CASH_MANAGE);
		stub.on("GET", "/api/day-closes", (r, p) -> json(page(List.of(CashData.dayClose("KT0001", 290000)), r)));
		stub.on("GET", "/api/day-closes/KT0001", (r, p) -> json(CashData.dayClose("KT0001", 290000)));
		stub.on("GET", "/api/day-closes/preview", (r, p) -> {
			LocalDate date = LocalDate.parse(r.param("date"));
			return json(date.equals(CashData.DAY) ? CashData.preview(date, List.of(), null)
					: CashData.preview(date, List.of("Quầy 1 còn ca CA09 đang mở"), null));
		});
		stub.on("POST", "/api/day-closes", (r, p) -> json(CashData.dayClose("KT0002", 290000)));
		try (TestStage window = TestStage.show(DayCloseView::new)) {
			ui.robot().targetWindow(window.stage());
			DayCloseView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("chênh lệch tô màu", () -> StockUi.hasText(view.table(), "Thiếu 20.000"));
			ui.open(view, d -> d.dayCloseId().equals("KT0001"));
			Fx.waitUntil("tóm tắt", () -> ui.present("#day-atm-difference"));
			assertTrue(ui.text("#day-atm-difference").startsWith("Thiếu 10.000"), ui.text("#day-atm-difference"));
			assertTrue(Fx.call(() -> ui.find("#day-variance").getParent().getStyleClass()
					.contains(com.omegabook.fx.ui.Tone.DANGER.styleClass())));

			ui.click("#action-ket-toan-ngay");
			ui.waitFor("#day-close-dialog");
			Fx.waitUntil("điều còn chặn", () -> ui.dialogText("Chưa chốt được:\n- Quầy 1 còn ca CA09 đang mở"));
			ui.click("#form-ok");
			Fx.waitUntil("chặn chốt", () -> ui.text("#form-error") != null
					&& ui.text("#form-error").startsWith("Chưa chốt được ngày này"));
			Fx.run(() -> ((DatePicker) ui.find("#day-close-date")).setValue(CashData.DAY));
			Fx.waitUntil("đủ điều kiện", () -> ui.dialogText("Ngày này đã đủ điều kiện kết toán"));
			ui.click("#form-ok");
			Fx.waitUntil("thiếu tiền POS",
					() -> ui.dialogText("Vui lòng nhập tổng tiền theo phiếu chốt máy POS (0 nếu không có)"));
			Fx.run(() -> ((MoneyField) ui.find("#day-close-atm")).setValue(290000.0));
			Fx.waitUntil("lệch POS", () -> ui.text("#day-close-atm-diff") != null
					&& ui.text("#day-close-atm-diff").startsWith("Thiếu 10.000"));
			ui.type("#day-close-note", "POS lệch phí");
			ui.click("#form-ok");
			Fx.waitUntil("hỏi chốt", () -> ui.dialogText("Chốt kết toán ngày 14/12/2026?"));
			ui.dialogButton("Chốt sổ");
			waitToast("Đã kết toán ngày 14/12/2026 (KT0002)");
			ui.dialogButton("Quay lại");
			String body = stub.requests("POST", "/api/day-closes").get(0).text();
			assertTrue(body.contains("\"atmSettlement\":290000") && body.contains("\"businessDate\":\"2026-12-14\"")
					&& body.contains("POS lệch phí"), body);
		}
	}

	@Test
	void dayCloseViewOnlyPreview() {
		stub.install(Permission.CASH_VIEW);
		stub.on("GET", "/api/day-closes", (r, p) -> json(page(List.of(), r)));
		stub.on("GET", "/api/day-closes/preview", (r, p) -> json(CashData.preview(LocalDate.parse(r.param("date")),
				List.of(), "KT0001")));
		try (TestStage window = TestStage.show(DayCloseView::new)) {
			ui.robot().targetWindow(window.stage());
			assertFalse(ui.present("#action-ket-toan-ngay"));
			ui.click("#action-xem-so-lieu-ngay");
			ui.waitFor("#day-preview-dialog");
			Fx.waitUntil("đã kết toán", () -> ui.dialogText("Ngày này đã kết toán: phiếu KT0001"));
			assertFalse(ui.present("#day-close-atm"));
			ui.dialogButton("Đóng");
		}
	}

	@Test
	void registersAndSettings() {
		stub.install(Permission.CASH_VIEW, Permission.CASH_MANAGE);
		stub.on("GET", "/api/registers", (r, p) -> json(List.of(
				new RegisterDto("Q01", "CH01", "Omega Quận 1", "Quầy 1", true, "CA01", "NV0005", "Võ Thị Em",
						LocalDateTime.of(2026, 12, 14, 8, 0)),
				new RegisterDto("Q02", "CH01", "Omega Quận 1", "Quầy 2", false, null, null, null, null))));
		stub.on("POST", "/api/registers", (r, p) -> json(new RegisterDto("Q03", "CH01", "Omega Quận 1", "Quầy 3",
				true, null, null, null, null)));
		stub.on("PUT", "/api/cash-settings/CH01",
				(r, p) -> json(new CashSettingsDto("CH01", "Omega Quận 1", 2000000, 50000)));
		try (TestStage window = TestStage.show(RegistersView::new)) {
			ui.robot().targetWindow(window.stage());
			TableView<RegisterDto> table = ui.table("#registers-table");
			Fx.waitUntil("quầy", () -> table.getItems().size() == 2);
			assertEquals("CH01", stub.requests("GET", "/api/registers").get(0).param("storeId"));
			Fx.waitUntil("ca đang mở, ngừng dùng", () -> StockUi.hasText(table, "CA01") && StockUi.hasText(table, "Ngừng dùng"));
			Fx.waitUntil("cài đặt", () -> Double.valueOf(1500000).equals(Fx.call(() -> ((MoneyField) ui.find(
					"#settings-float")).getValue())));

			ui.click("#register-add");
			ui.waitFor("#register-dialog");
			ui.click("#form-ok");
			Fx.waitUntil("tên bắt buộc", () -> ui.dialogText("Vui lòng nhập tên quầy"));
			ui.type("#register-name", "Quầy 3");
			ui.click("#form-ok");
			waitToast("Đã lưu Quầy 3 (Q03)");
			assertTrue(stub.requests("POST", "/api/registers").get(0).text().contains("\"storeId\":\"CH01\""));

			Fx.run(() -> ((MoneyField) ui.find("#settings-float")).setValue(null));
			ui.click("#settings-save");
			waitToast("Tiền lẻ đầu ca không hợp lệ");
			Fx.run(() -> ((MoneyField) ui.find("#settings-float")).setValue(2000000.0));
			Fx.run(() -> ((MoneyField) ui.find("#settings-tolerance")).setValue(50000.0));
			ui.click("#settings-save");
			waitToast("Đã lưu cài đặt quỹ của Omega Quận 1");
			String body = stub.requests("PUT", "/api/cash-settings/CH01").get(0).text();
			assertTrue(body.contains("2000000") && body.contains("50000"), body);
		}
	}

	@Test
	void registersViewOnly() {
		stub.install(Permission.CASH_VIEW);
		stub.on("GET", "/api/registers", (r, p) -> json(List.of()));
		try (TestStage window = TestStage.show(RegistersView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("đã tải", () -> !stub.requests("GET", "/api/cash-settings/CH01").isEmpty());
			assertFalse(ui.present("#register-add"));
			assertFalse(ui.present("#settings-save"));
			Fx.waitUntil("ô cài đặt khoá", () -> ui.find("#settings-float").isDisabled());
		}
	}

	@Test
	void legacyCashIsReadOnly() {
		stub.install(Permission.CASH_VIEW);
		LocalDateTime t = LocalDateTime.of(2023, 5, 1, 7, 0);
		LegacyCashCountDto count = new LegacyCashCountDto("KT2305", t, t.plusHours(8), 3765000, 0, "Nguyễn Văn An",
				"Lê Văn Cường", List.of(new CashCountLine(500000, 4), new CashCountLine(200000, 5)));
		stub.on("GET", "/api/legacy/cash-counts", (r, p) -> json(page(List.of(count), r)));
		stub.on("GET", "/api/legacy/cash-counts/KT2305", (r, p) -> json(count));
		LegacyAccountingDto voucher = new LegacyAccountingDto("KTO01", t, t.plusHours(8), 5000000, 1000000, 0, 0,
				12, null);
		stub.on("GET", "/api/legacy/accounting-vouchers", (r, p) -> json(page(List.of(voucher), r)));
		stub.on("GET", "/api/legacy/accounting-vouchers/KTO01", (r, p) -> json(voucher));
		try (TestStage window = TestStage.show(LegacyCashView::new)) {
			ui.robot().targetWindow(window.stage());
			LegacyCashView view = window.content();
			assertTrue(Fx.call(() -> StockUi.hasText(view, "trừ cố định 1.765.000đ")));
			LegacyCashView.CashCounts counts = (LegacyCashView.CashCounts) Fx.call(() -> view.lookup("#legacy-counts-view"));
			waitLoaded(counts);
			ui.open(counts, c -> c.sheetId().equals("KT2305"));
			TableView<?> lines = ui.table("#legacy-counts");
			Fx.waitUntil("mệnh giá", () -> lines.getItems().size() == 2);
			assertFalse(ui.present("#action-in-phieu"));
			Fx.run(() -> ((TabPane) ui.find("#legacy-tabs")).getSelectionModel().select(1));
			Fx.waitUntil("thẻ phiếu kết toán", () -> view.lookup("#legacy-vouchers-view") != null);
			LegacyCashView.Vouchers vouchers = (LegacyCashView.Vouchers) Fx.call(() -> view.lookup("#legacy-vouchers-view"));
			waitLoaded(vouchers);
			ui.open(vouchers, v -> v.voucherId().equals("KTO01"));
			Fx.waitUntil("không có phiếu kiểm tiền", () -> StockUi.hasText(window.stage().getScene().getRoot(),
					"Không có") && StockUi.hasText(window.stage().getScene().getRoot(), "Tiền rút (cách tính cũ)"));
		}
	}
}
