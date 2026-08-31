package com.omegabook.fx.screens.admin;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.problem;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.release.ClientPlatformPolicyDto;
import com.omegabook.common.dto.release.ClientReleaseAuditDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.ClientReleaseDto;
import com.omegabook.common.dto.release.ClientReleaseFileDto;
import com.omegabook.common.dto.release.ClientReleaseOverviewDto;
import com.omegabook.common.dto.release.ClientUsageDto;
import com.omegabook.common.enums.ClientReleaseAuditAction;
import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.release.ReleaseBundle.SignatureState;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.shell.Screens;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;

/** Màn hình Phiên bản máy quầy với máy chủ giả: danh sách, chi tiết, tải lên, phát hành, phiên bản tối thiểu. */
class ClientReleasesViewTest {

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 15, 9, 0);
	private static final String KEY = "1a2b:3c4d:5e6f:7a8b";

	private final StockUi ui = new StockUi();
	private InventoryStub stub;
	private final Map<Long, ClientReleaseDto> releases = new ConcurrentHashMap<>();
	private volatile String minimum;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	private static ClientReleaseDto release(long id, String version, ClientReleaseStatus status) {
		return new ClientReleaseDto(id, version, "win", status, "Sửa lỗi in hoá đơn", NOW.minusDays(1), 2, 3_500_000,
				SignatureState.VERIFIED, false, "Đỗ Chủ Chuỗi", NOW.minusHours(5),
				status == ClientReleaseStatus.DRAFT ? null : "Đỗ Chủ Chuỗi",
				status == ClientReleaseStatus.DRAFT ? null : NOW.minusHours(4), null, null, null);
	}

	private static ClientReleaseDetailDto detail(ClientReleaseDto release) {
		return new ClientReleaseDetailDto(release, "omega-book-client-fx.jar", List.of(),
				List.of(new ClientReleaseFileDto("omega-book-client-fx.jar", 1_000_000, "ab".repeat(32)),
						new ClientReleaseFileDto("lib/omega-book-common.jar", 2_500_000, "cd".repeat(32))),
				KEY);
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		releases.put(1L, release(1, "2.0.0", ClientReleaseStatus.PUBLISHED));
		releases.put(2L, release(2, "2.1.0", ClientReleaseStatus.DRAFT));
		stub.on("GET", "/api/admin/client-releases/policy", (r, p) -> json(new ClientReleaseOverviewDto(KEY, false,
				300L * 1024 * 1024, List.of(new ClientPlatformPolicyDto("win", "Windows", minimum, latest(), null,
						null), new ClientPlatformPolicyDto("mac", "macOS (Intel)", null, null, null, null)))));
		stub.on("GET", "/api/admin/client-releases", (r, p) -> json(releases.values().stream()
				.sorted((a, b) -> b.version().compareTo(a.version())).toList()));
		stub.on("GET", "/api/admin/client-releases/(\\d+)",
				(r, p) -> json(detail(releases.get(Long.parseLong(p.group(1))))));
		stub.on("POST", "/api/admin/client-releases/(\\d+)/publish", (r, p) -> {
			long id = Long.parseLong(p.group(1));
			releases.put(id, release(id, releases.get(id).version(), ClientReleaseStatus.PUBLISHED));
			return json(detail(releases.get(id)));
		});
		stub.on("GET", "/api/admin/client-releases/usage", (r, p) -> json(List.of(
				new ClientUsageDto("fx", "win", "2.0.0", 3, NOW), new ClientUsageDto(null, null, null, 1, NOW))));
		stub.on("GET", "/api/admin/client-releases/history", (r, p) -> json(new PageResponse<>(List.of(
				new ClientReleaseAuditDto(1, NOW, "NV1", "Đỗ Chủ Chuỗi", "win", "2.0.0",
						ClientReleaseAuditAction.PUBLISHED, "Bản đầu tiên của Windows")), 0, 50, 1, 1)));
		stub.on("PUT", "/api/admin/client-releases/minimum/win", (r, p) -> {
			minimum = r.text().contains("\"2.0.0\"") ? "2.0.0" : null;
			return json(new ClientPlatformPolicyDto("win", "Windows", minimum, latest(), NOW, "Đỗ Chủ Chuỗi"));
		});
		stub.install(Permission.CLIENT_RELEASE_MANAGE);
	}

	private String latest() {
		return releases.values().stream().filter(r -> r.status() == ClientReleaseStatus.PUBLISHED)
				.map(ClientReleaseDto::version).max(String::compareTo).orElse(null);
	}

	@AfterEach
	void stop() {
		stub.close();
		StockUi.closeOwnedWindows();
	}

	@Test
	void screenIsRegisteredAndNeedsItsPermission() {
		assertTrue(Screens.isBuilt(Feature.CLIENT_RELEASES));
		assertTrue(Feature.CLIENT_RELEASES.allowedFor(StubServer.access(Permission.CLIENT_RELEASE_MANAGE)));
		assertFalse(Feature.CLIENT_RELEASES.allowedFor(StubServer.access(Permission.SYSTEM_SETTINGS,
				Permission.STORE_MANAGE)));
	}

	@Test
	void listDetailAndPublishWithConfirmation() {
		try (TestStage window = TestStage.show(ClientReleasesView::new)) {
			ui.robot().targetWindow(window.stage());
			ClientReleasesView view = window.content();
			Fx.waitUntil("danh sách", () -> Fx.call(() -> view.releaseTable().getItems().size() == 2));
			assertTrue(ui.text("#release-key").contains(KEY));
			Fx.run(() -> view.releaseTable().getSelectionModel().select(view.releaseTable().getItems().stream()
					.filter(r -> r.releaseId() == 2).findFirst().orElseThrow()));
			Fx.waitUntil("chi tiết 2.1.0", () -> ui.text("#release-title") != null
					&& ui.text("#release-title").startsWith("2.1.0"));
			assertTrue(StockUi.hasText(view, "SHA-256 của cả 2 file khớp"));
			assertTrue(StockUi.hasText(view, "Chữ ký đúng với khoá công khai " + KEY));
			assertTrue(ui.present("#release-delete"));
			assertFalse(ui.present("#release-withdraw"));

			// Quay lại: không gửi gì.
			ui.click("#release-publish");
			Fx.waitUntil("hỏi phát hành", () -> ui.dialogText("Máy quầy Windows sẽ thấy phiên bản 2.1.0"));
			ui.dialogButton("Quay lại");
			Fx.sleep(200);
			assertTrue(stub.requests("POST", "/api/admin/client-releases/2/publish").isEmpty());

			ui.click("#release-publish");
			Fx.waitUntil("hỏi phát hành", () -> ui.dialogText("Máy quầy Windows sẽ thấy phiên bản 2.1.0"));
			ui.dialogButton("Phát hành");
			waitToast("Đã phát hành 2.1.0 cho Windows");
			assertEquals(1, stub.requests("POST", "/api/admin/client-releases/2/publish").size());
			Fx.waitUntil("nút thu hồi", () -> ui.present("#release-withdraw") && !ui.present("#release-publish"));
		}
	}

	@Test
	void uploadShowsServerCheckOrRejection(@TempDir Path dir) throws Exception {
		Path bundle = Files.write(dir.resolve("omega-book-2.2.0-win.zip"), new byte[] { 'P', 'K', 3, 4 });
		stub.on("POST", "/api/admin/client-releases", (r, p) -> {
			if (releases.containsKey(3L)) {
				return problem(422, "CLIENT_RELEASE_INVALID",
						"File lib/omega-book-common.jar không khớp SHA-256 trong bản kê");
			}
			releases.put(3L, release(3, "2.2.0", ClientReleaseStatus.DRAFT));
			return json(detail(releases.get(3L)));
		});
		try (TestStage window = TestStage.show(ClientReleasesView::new)) {
			ui.robot().targetWindow(window.stage());
			ClientReleasesView view = window.content();
			Fx.waitUntil("danh sách", () -> Fx.call(() -> view.releaseTable().getItems().size() == 2));
			Fx.run(() -> view.upload(bundle));
			waitToast("Đã tải lên 2.2.0 (Windows): chữ ký đúng");
			Fx.waitUntil("chọn bản vừa tải", () -> ui.text("#release-title") != null
					&& ui.text("#release-title").startsWith("2.2.0"));
			assertTrue(stub.requests("POST", "/api/admin/client-releases").get(0).text()
					.contains("filename=\"omega-book-2.2.0-win.zip\""));

			Fx.run(() -> view.upload(bundle));
			Fx.waitUntil("báo gói sai", () -> ui.dialogText("không khớp SHA-256"));
			ui.dialogButton("Đóng");
		}
	}

	@Test
	void platformsUsageAndMinimumVersion() {
		try (TestStage window = TestStage.show(ClientReleasesView::new)) {
			ui.robot().targetWindow(window.stage());
			ClientReleasesView view = window.content();
			Fx.waitUntil("danh sách", () -> Fx.call(() -> view.releaseTable().getItems().size() == 2));
			Fx.run(() -> view.tabs().getSelectionModel().select(1));
			Fx.waitUntil("số máy", () -> Fx.call(() -> view.usageTable().getItems().size() == 2));
			Fx.waitUntil("dòng bản cũ", () -> Fx.call(() -> StockUi.hasText(view, "Không rõ (bản cũ)")));
			Fx.run(() -> view.platformTable().getSelectionModel().select(0));

			// Cao hơn bản mới nhất: báo ngay trong hộp thoại, không gửi.
			ui.click("#release-set-minimum");
			ui.type("#minimum-version", "3.0");
			ui.dialogButton("Lưu");
			Fx.waitUntil("báo lỗi", () -> ui.dialogText("Không được cao hơn bản mới nhất đã phát hành (2.0.0)"));
			assertTrue(stub.requests("PUT", "/api/admin/client-releases/minimum/win").isEmpty());
			ui.type("#minimum-version", "2.0.0");
			ui.dialogButton("Lưu");
			waitToast("Máy quầy Windows cần tối thiểu 2.0.0");
			assertTrue(stub.requests("PUT", "/api/admin/client-releases/minimum/win").get(0).text()
					.contains("\"minimumVersion\":\"2.0.0\""));
			Fx.waitUntil("bảng cập nhật", () -> StockUi.hasText(view.platformTable(), "2.0.0")
					&& Fx.call(() -> "2.0.0".equals(view.platformTable().getItems().get(0).minimumVersion())));

			Fx.run(() -> view.tabs().getSelectionModel().select(2));
			Fx.waitUntil("nhật ký", () -> Fx.call(() -> view.historyTable().getItems().size() == 1));
		}
	}

	@Test
	void minimumVersionIsCheckedLocally() {
		assertNull(ClientReleasesView.minimumError("", "2.0.0"));
		assertNull(ClientReleasesView.minimumError("2.0", "2.0.0"));
		assertTrue(ClientReleasesView.minimumError("dev", "2.0.0").contains("dạng số"));
		assertTrue(ClientReleasesView.minimumError("abc", "2.0.0").contains("dạng số"));
		assertTrue(ClientReleasesView.minimumError("2.0.1", "2.0.0").contains("cao hơn"));
		assertTrue(ClientReleasesView.minimumError("1.0", null).contains("Chưa có bản nào"));
		assertEquals("3.3 MB", ClientReleasesView.size(3_500_000).replace(',', '.'));
	}
}
