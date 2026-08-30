package com.omegabook.fx.screens.admin;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.problem;
import static com.omegabook.fx.screens.inventory.StockUi.waitLoaded;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.client.menu.Feature;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.StoreAdminDto;
import com.omegabook.common.dto.admin.StoreAuditDto;
import com.omegabook.common.dto.admin.StoreBlockerDto;
import com.omegabook.common.dto.admin.StoreDeactivationDto;
import com.omegabook.common.dto.admin.SystemSettingAuditDto;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StoreAuditAction;
import com.omegabook.common.enums.StoreBlocker;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.shell.Screens;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.Label;
import javafx.scene.control.TabPane;

/** Ba màn hình Quản trị hệ thống với máy chủ giả: cửa hàng, cài đặt hệ thống, thông tin doanh nghiệp. */
class AdminViewTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 9, 0);

	private final StockUi ui = new StockUi();
	private InventoryStub stub;
	private final Map<String, StoreAdminDto> stores = new ConcurrentHashMap<>();

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stores.put("ST001", store("ST001", "Omega Nguyễn Văn Bảo", true, 1));
		stores.put("ST002", store("ST002", "Omega Lê Đức Thọ", false, 0));
		stub.on("GET", "/api/admin/stores", (r, p) -> json(stores.values().stream()
				.sorted((a, b) -> a.storeId().compareTo(b.storeId())).toList()));
		stub.on("GET", "/api/admin/stores/(ST\\d+)", (r, p) -> json(stores.get(p.group(1))));
		stub.on("GET", "/api/admin/stores/(ST\\d+)/history", (r, p) -> json(List.of(new StoreAuditDto(1, NOW,
				"NV1", "Đỗ Chủ Chuỗi", StoreAuditAction.UPDATED, "Địa chỉ: cũ → mới"))));
	}

	@AfterEach
	void stop() {
		stub.close();
		StockUi.closeOwnedWindows();
	}

	private static StoreAdminDto store(String id, String name, boolean active, int openSessions) {
		return new StoreAdminDto(id, name, "12 Nguyễn Văn Bảo, Gò Vấp", "02838123456", active, 2, active ? 2 : 0,
				openSessions, 3, NOW.minusYears(1), NOW.minusDays(1), active ? null : NOW.minusDays(2));
	}

	@Test
	void systemScreensAreRegisteredAndNeedTheirPermission() {
		for (Feature feature : List.of(Feature.STORES, Feature.SYSTEM_SETTINGS, Feature.COMPANY_INFO)) {
			assertTrue(Screens.isBuilt(feature), feature.name());
			assertFalse(feature.allowedFor(StubServer.access(Permission.ROLE_MANAGE, Permission.EMPLOYEE_VIEW)),
					"Quyền nhân sự không mở được " + feature);
		}
		assertTrue(Feature.STORES.allowedFor(StubServer.access(Permission.STORE_MANAGE)));
		assertTrue(Feature.COMPANY_INFO.allowedFor(StubServer.access(Permission.SYSTEM_SETTINGS)));
	}

	@Test
	void storesListShowStatusCreateWithServerErrorsAndDeactivate() {
		stub.install(Permission.STORE_MANAGE);
		List<String> created = new CopyOnWriteArrayList<>();
		stub.on("POST", "/api/admin/stores", (r, p) -> {
			if (r.text().contains("\"name\":\"Omega Lê Đức Thọ\"")) {
				return problem(400, "VALIDATION_FAILED", "Dữ liệu không hợp lệ",
						Map.of("name", "Đã có cửa hàng tên này (ST002)"));
			}
			created.add(r.text());
			StoreAdminDto store = new StoreAdminDto("ST003", "Omega Thủ Đức", "1 Võ Văn Ngân", null, true, 1, 1, 0, 0,
					NOW, NOW, null);
			stores.put("ST003", store);
			return json(store);
		});
		stub.on("GET", "/api/admin/stores/ST001/deactivation", (r, p) -> json(new StoreDeactivationDto("ST001",
				"Omega Nguyễn Văn Bảo", List.of(new StoreBlockerDto(StoreBlocker.OPEN_CASH_SESSION, 1,
						List.of("CA151220260001"))), 3, 2, 2)));
		stub.on("GET", "/api/admin/stores/ST003/deactivation", (r, p) -> json(new StoreDeactivationDto("ST003",
				"Omega Thủ Đức", List.of(), 0, 0, 1)));
		stub.on("PUT", "/api/admin/stores/ST003/status", (r, p) -> {
			StoreAdminDto closed = new StoreAdminDto("ST003", "Omega Thủ Đức", "1 Võ Văn Ngân", null, false, 1, 1, 0,
					0, NOW, NOW, NOW);
			stores.put("ST003", closed);
			return json(closed);
		});
		try (TestStage window = TestStage.show(StoresView::new)) {
			ui.robot().targetWindow(window.stage());
			StoresView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("trạng thái", () -> StockUi.hasText(view.table(), "Ngừng hoạt động")
					&& StockUi.hasText(view.table(), "Đang hoạt động"));
			ui.chip("filter-trang-thai", "Ngừng hoạt động");
			Fx.waitUntil("chỉ cửa hàng ngừng", () -> !view.loadingProperty().get() && view.table().getItems().size() == 1
					&& view.table().getItems().get(0).storeId().equals("ST002"));
			ui.chip("filter-trang-thai", "Tất cả");
			Fx.waitUntil("đủ", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);

			// Biểu mẫu: kiểm tra trên máy, rồi lỗi server hiện dưới ô tên
			ui.click("#action-them-cua-hang");
			ui.waitFor("#store-name");
			ui.type("#store-id", "S 1");
			ui.click("#form-ok");
			Fx.waitUntil("báo ô sai", () -> ui.find("#store-id").getStyleClass().contains("ob-invalid")
					&& ui.find("#store-name").getStyleClass().contains("ob-invalid"));
			assertTrue(stub.requests("POST", "/api/admin/stores").isEmpty());
			ui.type("#store-id", "");
			ui.type("#store-name", "Omega Lê Đức Thọ");
			ui.type("#store-address", "1 Võ Văn Ngân");
			ui.click("#form-ok");
			Fx.waitUntil("lỗi server dưới ô tên", () -> ui.find("#store-name").getStyleClass().contains("ob-invalid")
					&& StockUi.hasText(ui.find("#store-name").getParent(), "Đã có cửa hàng tên này"));
			ui.type("#store-name", "Omega Thủ Đức");
			ui.type("#store-phone", "0283 812 3456");
			ui.click("#form-ok");
			waitToast("ST003-Q1");
			assertTrue(created.get(0).contains("\"storeId\":null") && created.get(0).contains("\"phoneNumber\":\"02838123456\""),
					created.get(0));

			// Còn ca đang mở: giải thích, không gửi lệnh
			ui.open(view, s -> s.storeId().equals("ST001"));
			Fx.waitUntil("chi tiết ST001", () -> "Omega Nguyễn Văn Bảo".equals(ui.text("#doc-id")));
			Fx.waitUntil("nhật ký", () -> StockUi.hasText(window.stage().getScene().getRoot(), "Địa chỉ: cũ → mới"));
			assertEquals("2/2", ui.text("#store-registers"));
			assertFalse(ui.present("#action-cho-hoat-dong-lai"));
			ui.click("#action-ngung-hoat-dong");
			Fx.waitUntil("giải thích việc dở", () -> ui.dialogText("CA151220260001")
					&& ui.dialogText("Kết ca (hoặc quản lý kết ca hộ)"));
			ui.dialogButton("Đóng");
			assertTrue(stub.requests("PUT", "/api/admin/stores/ST001/status").isEmpty());

			// Không còn việc dở: xác nhận rồi gửi
			ui.open(view, s -> s.storeId().equals("ST003"));
			Fx.waitUntil("chi tiết ST003", () -> "Omega Thủ Đức".equals(ui.text("#doc-id")));
			ui.click("#action-ngung-hoat-dong");
			Fx.waitUntil("hỏi xác nhận", () -> ui.dialogText("1 quầy thu ngân không mở ca được nữa"));
			ui.dialogButton("Ngừng hoạt động");
			waitToast("Đã ngừng hoạt động Omega Thủ Đức");
			assertTrue(stub.requests("PUT", "/api/admin/stores/ST003/status").get(0).text().contains("\"active\":false"));
			Fx.waitUntil("nút cho hoạt động lại", () -> ui.present("#action-cho-hoat-dong-lai")
					&& !ui.present("#action-ngung-hoat-dong"));
		}
	}

	@Test
	void storesAreReadOnlyWithoutPermission() {
		stub.install(Permission.STORE_MANAGE);
		ClientContext.updateAccess(StubServer.access(Permission.EMPLOYEE_VIEW));
		try (TestStage window = TestStage.show(StoresView::new)) {
			ui.robot().targetWindow(window.stage());
			waitLoaded(window.content());
			assertFalse(ui.present("#action-them-cua-hang"));
		}
	}

	private static List<SystemSettingDto> settings(int returnDays) {
		return List.of(
				new SystemSettingDto(SystemSettingKey.RETURN_WINDOW_DAYS, "Đổi trả", "Hạn đổi trả", "ngày", 0, 365,
						"Khách được đổi trả trong số ngày này.", returnDays, 7, returnDays == 7 ? null : NOW, "NV1",
						"Đỗ Chủ Chuỗi"),
				new SystemSettingDto(SystemSettingKey.MAX_IMAGES_PER_PRODUCT, "Ảnh sản phẩm",
						"Số ảnh tối đa mỗi sản phẩm", "ảnh", 1, 30, "Ảnh đầu là ảnh chính.", 10, 10, null, null, null));
	}

	@Test
	void settingsValidateRangeConfirmDiffAndShowHistory() {
		stub.install(Permission.SYSTEM_SETTINGS);
		stub.on("GET", "/api/admin/settings", (r, p) -> json(settings(7)));
		stub.on("PUT", "/api/admin/settings", (r, p) -> json(settings(10)));
		stub.on("GET", "/api/admin/settings/history", (r, p) -> json(new PageResponse<>(List.of(
				new SystemSettingAuditDto(1, NOW, "NV1", "Đỗ Chủ Chuỗi", "RETURN_WINDOW_DAYS", "Hạn đổi trả", "7", "10")),
				0, 50, 1, 1)));
		try (TestStage window = TestStage.show(SystemSettingsView::new)) {
			ui.robot().targetWindow(window.stage());
			SystemSettingsView view = window.content();
			ui.waitFor("#setting-return-window-days");
			assertTrue(Fx.call(() -> StockUi.hasText(view, "Từ 0 đến 365 ngày · Mặc định 7 ngày")));
			assertTrue(Fx.call(() -> StockUi.hasText(view, "Ảnh sản phẩm")));

			ui.type("#setting-return-window-days", "400");
			assertEquals("1 thay đổi chưa lưu", ui.text("#settings-changes"));
			ui.click("#settings-save");
			Fx.waitUntil("báo ngoài giới hạn", () -> ui.find("#setting-return-window-days").getStyleClass()
					.contains("ob-invalid"));
			assertTrue(stub.requests("PUT", "/api/admin/settings").isEmpty());

			ui.type("#setting-return-window-days", "10");
			ui.click("#settings-save");
			Fx.waitUntil("hỏi xác nhận thay đổi", () -> ui.dialogText("Hạn đổi trả: 7 → 10 ngày"));
			ui.dialogButton("Lưu cài đặt");
			waitToast("Đã lưu 1 thay đổi");
			assertEquals("{\"values\":{\"RETURN_WINDOW_DAYS\":10}}",
					stub.requests("PUT", "/api/admin/settings").get(0).text());
			Fx.waitUntil("hiện giá trị đã lưu", () -> "10".equals(ui.text("#setting-return-window-days"))
					&& "Không có thay đổi chưa lưu".equals(ui.text("#settings-changes")));

			Fx.run(() -> ((TabPane) ui.find("#settings-tabs")).getSelectionModel().select(1));
			Fx.waitUntil("lịch sử", () -> StockUi.hasText(ui.table("#settings-history"), "10 ngày")
					&& StockUi.hasText(ui.table("#settings-history"), "Đỗ Chủ Chuỗi"));
		}
	}

	@Test
	void companyInfoPreviewsLiveValidatesAndSaves() {
		stub.install(Permission.SYSTEM_SETTINGS);
		stub.on("GET", "/api/company", (r, p) -> json(CompanyInfoDto.DEFAULT));
		stub.on("PUT", "/api/company", (r, p) -> json(new CompanyInfoDto("Nhà sách Ánh Dương", null, "0312345678",
				"12 Nguyễn Văn Bảo, Phường 4, Gò Vấp, Hồ Chí Minh", "1800 0000", null, "Cảm ơn quý khách. Hẹn gặp lại")));
		try (TestStage window = TestStage.show(CompanyInfoView::new)) {
			ui.robot().targetWindow(window.stage());
			Fx.waitUntil("đã tải", () -> "Omega Book".equals(ui.text("#company-name")));
			assertEquals("OMEGA BOOK", ui.text("#preview-heading"));
			assertEquals("Tổng đài góp ý/khiếu nại: 1800 0000", ui.text("#preview-hotline"));

			ui.type("#company-name", "Nhà sách Ánh Dương");
			ui.type("#company-slogan", "");
			ui.type("#company-tax-code", "12345");
			Fx.waitUntil("xem trước theo phím gõ", () -> "NHÀ SÁCH ÁNH DƯƠNG".equals(ui.text("#preview-heading"))
					&& !ui.present("#preview-slogan"));
			assertEquals("Có thay đổi chưa lưu", ui.text("#company-status"));
			ui.click("#company-save");
			Fx.waitUntil("báo MST sai", () -> ui.find("#company-tax-code").getStyleClass().contains("ob-invalid"));
			assertTrue(stub.requests("PUT", "/api/company").isEmpty());

			ui.type("#company-tax-code", "0312345678");
			Fx.waitUntil("dòng MST", () -> "MST: 0312345678".equals(ui.text("#preview-legal")));
			ui.click("#company-save");
			waitToast("Đã lưu thông tin doanh nghiệp");
			String body = stub.requests("PUT", "/api/company").get(0).text();
			assertTrue(body.contains("\"name\":\"Nhà sách Ánh Dương\"") && body.contains("\"slogan\":null"), body);
			assertEquals("Nhà sách Ánh Dương", ClientContext.cachedCompany().name(), "Bản in sau đó dùng tên mới");
			Fx.waitUntil("đã lưu", () -> "Đã lưu".equals(ui.text("#company-status")));
			assertTrue(Fx.call(() -> ((Label) ui.find("#preview-note")).getText().contains("Nhà sách Ánh Dương")));
		}
	}
}
