package com.omegabook.fx.screens.staff;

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
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.EnumSet;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.PasswordResetDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.CheckBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.ListView;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.HBox;

/** Nhân viên, phân quyền, vai trò, nhật ký, phiên đăng nhập với máy chủ giả (chạy không màn hình). */
class StaffViewTest {

	private final StockUi ui = new StockUi();
	private InventoryStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stub.on("GET", "/api/stores", (r, p) -> json(StaffData.STORES));
		stub.on("GET", "/api/employees", (r, p) -> json(page(StaffData.employees().stream()
				.filter(e -> r.param("active") == null || Boolean.parseBoolean(r.param("active")) == e.active())
				.toList(), r)));
		stub.on("GET", "/api/employees/(NV\\d+)", (r, p) -> json(StaffData.detail(p.group(1),
				StaffData.employees().stream().filter(e -> e.employeeId().equals(p.group(1))).findFirst()
						.map(e -> e.name()).orElse("Phạm Thị Dung"),
				!p.group(1).equals("NV0003"))));
		stub.on("GET", "/api/employees/(NV\\d+)/access", (r, p) -> json(StaffData.access(p.group(1), "Trần Thị Bình")));
		stub.on("GET", "/api/roles", (r, p) -> json(List.of(StaffData.ADMIN, StaffData.CASHIER, StaffData.EMPTY)));
		stub.on("GET", "/api/access-audit", (r, p) -> json(page(StaffData.audit(), r)));
	}

	@AfterEach
	void stop() {
		stub.close();
		StaffFiles.use(null);
		StockUi.closeOwnedWindows();
	}

	private void openEmployee(EmployeesView view, String id) {
		ui.open(view, e -> e.employeeId().equals(id));
		Fx.waitUntil("chi tiết " + id, () -> ui.text("#doc-sub") != null && ui.text("#doc-sub").startsWith(id));
	}

	// ---------------------------------------------------------------- nhân viên

	@Test
	void createEmployeeValidatesAgeAndShowsTemporaryPasswordOnce(@TempDir Path folder) throws Exception {
		stub.install(Permission.EMPLOYEE_VIEW, Permission.EMPLOYEE_MANAGE, Permission.ACCESS_ASSIGN);
		stub.on("POST", "/api/employees", (r, p) -> json(new EmployeeCreatedDto(
				StaffData.detail("NV0004", "Phạm Thị Dung", true), "Tam@1234")));
		Path file = folder.resolve("NhanVien.xlsx");
		StaffFiles.use((owner, name) -> name.equals("NhanVien.xlsx") ? file : null);
		try (TestStage window = TestStage.show(EmployeesView::new)) {
			ui.robot().targetWindow(window.stage());
			EmployeesView view = window.content();
			waitLoaded(view);
			// Mặc định chỉ người đang làm việc
			assertEquals("true", stub.requests("GET", "/api/employees").get(0).param("active"));
			assertEquals(2, Fx.call(() -> view.table().getItems().size()));
			ui.chip("filter-trang-thai", "Tất cả");
			Fx.waitUntil("cả người đã nghỉ", () -> !view.loadingProperty().get() && view.table().getItems().size() == 3);

			ui.click("#action-xuat-excel");
			waitToast("Đã xuất 3 nhân viên ra NhanVien.xlsx");
			assertTrue(Files.size(file) > 0);

			ui.click("#action-them-nhan-vien");
			ui.type("#employee-name", "Phạm Thị Dung");
			ui.type("#employee-phone", "0912 345 678");
			ui.type("#employee-citizen-id", "079200099999");
			Fx.run(() -> ((DatePicker) ui.find("#employee-birth")).setValue(LocalDate.now().minusYears(14)));
			ui.click("#form-ok");
			Fx.waitUntil("báo chưa đủ 15 tuổi", () -> ui.dialogText("Nhân viên phải đủ 15 tuổi"));
			assertTrue(stub.requests("POST", "/api/employees").isEmpty());
			Fx.run(() -> ((DatePicker) ui.find("#employee-birth")).setValue(LocalDate.of(2004, 3, 2)));
			ui.click("#form-ok");

			ui.waitFor("#password-dialog");
			assertEquals("Tam@1234", ui.text("#temp-password"));
			assertTrue(ui.text("#password-message").contains("Nhân viên chưa có vai trò nào"));
			String body = stub.requests("POST", "/api/employees").get(0).text();
			assertTrue(body.contains("\"phoneNumber\":\"0912345678\""), body);
			assertTrue(body.contains("\"storeId\":\"CH01\""), body);
			ui.dialogButton("Đã giao mật khẩu");
			Fx.waitUntil("đóng hộp mật khẩu", () -> !ui.present("#password-dialog"));
			waitToast("Đã thêm nhân viên Phạm Thị Dung (NV0004)");
		}
	}

	@Test
	void resetPasswordTerminateAndGuardMessages() {
		stub.install(Permission.EMPLOYEE_VIEW, Permission.EMPLOYEE_MANAGE, Permission.ACCESS_ASSIGN);
		stub.on("POST", "/api/employees/NV0002/reset-password", (r, p) -> json(new PasswordResetDto("Moi@5678")));
		Deque<InventoryStub.Response> updates = new ArrayDeque<>(List.of(
				problem(403, "EMPLOYEE_OUTRANKS", "Nhân viên này có quyền mà bạn không có"),
				json(StaffData.detail("NV0002", "Trần Thị Bình", false))));
		stub.on("PUT", "/api/employees/NV0002", (r, p) -> updates.poll());
		try (TestStage window = TestStage.show(EmployeesView::new)) {
			ui.robot().targetWindow(window.stage());
			EmployeesView view = window.content();
			waitLoaded(view);

			// Chính mình: không tự phân quyền, đặt lại mật khẩu, cho thôi việc
			openEmployee(view, "NV0001");
			Fx.waitUntil("nút phân quyền", () -> ui.present("#action-phan-quyen"));
			assertTrue(ui.find("#action-phan-quyen").isDisabled());
			assertTrue(ui.find("#action-dat-lai-mat-khau").isDisabled());
			assertTrue(ui.find("#action-cho-thoi-viec").isDisabled());
			assertFalse(ui.find("#action-sua-ho-so").isDisabled());

			openEmployee(view, "NV0002");
			// Thẻ Phân quyền và Nhật ký (nhật ký cần "Quản lý vai trò")
			Fx.run(() -> ((TabPane) ui.find("#employee-tabs")).getSelectionModel().select(1));
			Fx.waitUntil("lưới quyền thực tế", () -> ui.present("#eff-CASH_VIEW-CH01"));
			assertEquals(Boolean.TRUE, Fx.call(() -> ui.find("#eff-CASH_VIEW-CH01").getUserData()));
			Fx.run(() -> ((TabPane) ui.find("#employee-tabs")).getSelectionModel().select(2));
			Fx.waitUntil("nhật ký bị khoá", () -> StockUi.hasText(Fx.call(() -> (javafx.scene.Parent) ui.find(
					"#employee-tabs")), "Không xem được nhật ký"));

			ui.click("#action-dat-lai-mat-khau");
			ui.dialogButton("Đặt lại mật khẩu");
			ui.waitFor("#temp-password");
			assertEquals("Moi@5678", ui.text("#temp-password"));
			assertTrue(ui.text("#password-message").contains("Đã đặt lại mật khẩu."));
			ui.dialogButton("Đã giao mật khẩu");
			Fx.waitUntil("đóng hộp mật khẩu", () -> !ui.present("#password-dialog"));

			// Server chặn: hiện lời giải thích
			ui.click("#action-cho-thoi-viec");
			ui.dialogButton("Cho thôi việc");
			Fx.waitUntil("giải thích EMPLOYEE_OUTRANKS",
					() -> ui.dialogText("Chỉ người có đủ các quyền đó (hoặc Quản trị hệ thống)"));
			ui.dialogButton("Đóng");
			ui.click("#action-cho-thoi-viec");
			ui.dialogButton("Cho thôi việc");
			waitToast("Đã cho Trần Thị Bình thôi việc");
			String body = stub.requests("PUT", "/api/employees/NV0002").get(1).text();
			assertTrue(body.contains("\"active\":false"), body);
			Fx.waitUntil("nút làm lại", () -> ui.present("#action-cho-lam-viec-lai"));
		}
	}

	@Test
	void accessEditorPreviewsAndExplainsEveryGuard() {
		stub.install(Permission.EMPLOYEE_VIEW, Permission.ACCESS_ASSIGN);
		List<ApiErrorCode> guards = List.of(ApiErrorCode.SELF_ACCESS_CHANGE, ApiErrorCode.EMPLOYEE_OUTRANKS,
				ApiErrorCode.PERMISSION_NOT_HELD, ApiErrorCode.LAST_ADMIN, ApiErrorCode.ADMIN_ROLE_LOCKED);
		Deque<InventoryStub.Response> saves = new ArrayDeque<>();
		guards.forEach(code -> saves.add(problem(403, code.name(), "Bị chặn: " + code.name())));
		EmployeeAccessDto after = new EmployeeAccessDto("NV0002", "Trần Thị Bình", "CH01",
				List.of(new RoleAssignmentDto("VT02", "Thu ngân", "CH01", "Omega Quận 1"),
						new RoleAssignmentDto("VT02", "Thu ngân", "CH02", "Omega Thủ Đức")),
				List.of(), StaffData.access("NV0002", "Trần Thị Bình").effective());
		saves.add(json(after));
		stub.on("PUT", "/api/employees/NV0002/access", (r, p) -> saves.poll());
		try (TestStage window = TestStage.show(EmployeesView::new)) {
			ui.robot().targetWindow(window.stage());
			EmployeesView view = window.content();
			waitLoaded(view);
			openEmployee(view, "NV0002");
			ui.click("#action-phan-quyen");
			ui.waitFor("#access-dialog");
			ui.waitFor("#assignment-VT02-CH01");
			ui.waitFor("#adjustment-STOCK_VIEW-CH01");

			// Trùng phân công
			ui.choose("#add-role", StaffData.CASHIER);
			ui.choose("#add-role-scope", "CH01");
			ui.click("#add-role-button");
			Fx.waitUntil("báo trùng", () -> "Nhân viên đã có vai trò này ở phạm vi đó".equals(ui.text("#add-role-error")));
			// Thêm ở cửa hàng khác: xem trước ngay
			ui.choose("#add-role-scope", "CH02");
			ui.click("#add-role-button");
			ui.waitFor("#assignment-VT02-CH02");
			ui.waitFor("#access-preview");
			Fx.waitUntil("xem trước quyền ở CH02",
					() -> Boolean.TRUE.equals(Fx.call(() -> ui.find("#eff-CASH_VIEW-CH02") == null ? null
							: ui.find("#eff-CASH_VIEW-CH02").getUserData())));
			// Gỡ quyền lẻ
			ui.click("#remove-adjustment-STOCK_VIEW-CH01");
			Fx.waitUntil("gỡ quyền lẻ", () -> !ui.present("#adjustment-STOCK_VIEW-CH01"));

			for (ApiErrorCode code : guards) {
				ui.click("#access-save");
				Fx.waitUntil("giải thích " + code, () -> AccessErrors.hint(code).equals(ui.text("#access-error-hint")));
				assertEquals("Bị chặn: " + code.name(), ui.text("#access-error-message"));
			}
			ui.click("#access-save");
			waitToast("Đã lưu phân quyền của Trần Thị Bình");
			String body = stub.requests("PUT", "/api/employees/NV0002/access").get(guards.size()).text();
			assertTrue(body.contains("\"storeId\":\"CH02\""), body);
			assertTrue(body.contains("\"overrides\":[]"), body);
			Fx.waitUntil("đã lưu, hết xem trước", () -> !ui.present("#access-preview"));
			ui.click("#access-close");
			Fx.waitUntil("đóng hộp phân quyền", () -> !ui.present("#access-dialog"));
		}
	}

	@Test
	void unsavedAccessChangesAskBeforeClosing() {
		stub.install(Permission.EMPLOYEE_VIEW, Permission.ACCESS_ASSIGN);
		try (TestStage window = TestStage.show(EmployeesView::new)) {
			ui.robot().targetWindow(window.stage());
			EmployeesView view = window.content();
			waitLoaded(view);
			openEmployee(view, "NV0002");
			ui.click("#action-phan-quyen");
			ui.waitFor("#assignment-VT02-CH01");
			ui.click("#remove-assignment-VT02-CH01");
			Fx.waitUntil("gỡ phân công", () -> !ui.present("#assignment-VT02-CH01"));
			ui.click("#access-close");
			ui.dialogButton("Quay lại");
			Fx.sleep(200);
			assertTrue(ui.present("#access-dialog"));
			ui.click("#access-close");
			ui.dialogButton("Bỏ thay đổi");
			Fx.waitUntil("đóng hộp phân quyền", () -> !ui.present("#access-dialog"));
			assertTrue(stub.requests("PUT", "/api/employees/NV0002/access").isEmpty());
		}
	}

	@Test
	void viewOnlyWithoutManagePermissions() {
		stub.install(Permission.EMPLOYEE_VIEW);
		try (TestStage window = TestStage.show(EmployeesView::new)) {
			ui.robot().targetWindow(window.stage());
			EmployeesView view = window.content();
			waitLoaded(view);
			assertFalse(ui.present("#action-them-nhan-vien"));
			openEmployee(view, "NV0002");
			assertFalse(ui.present("#action-sua-ho-so"));
			assertFalse(ui.present("#action-dat-lai-mat-khau"));
			assertFalse(ui.present("#action-phan-quyen"));
			assertFalse(ui.present("#action-cho-thoi-viec"));
		}
	}

	// ---------------------------------------------------------------- vai trò

	@SuppressWarnings("unchecked")
	private ListView<RoleDto> roleList() {
		return (ListView<RoleDto>) ui.find("#role-list");
	}

	private void selectRole(String id) {
		Fx.waitUntil("danh sách vai trò", () -> roleList() != null && roleList().getItems().size() >= 3);
		Fx.run(() -> roleList().getItems().stream().filter(r -> r.roleId().equals(id)).findFirst()
				.ifPresent(r -> roleList().getSelectionModel().select(r)));
		Fx.waitUntil("chọn " + id, () -> ui.find("#role-title") != null
				&& roleList().getSelectionModel().getSelectedItem() != null
				&& roleList().getSelectionModel().getSelectedItem().roleId().equals(id));
	}

	@Test
	void roleMatrixLocksAndSaves() {
		stub.install(Permission.ROLE_MANAGE, Permission.BILL_VIEW);
		Deque<InventoryStub.Response> saves = new ArrayDeque<>(List.of(
				problem(403, "PERMISSION_NOT_HELD", "Bạn không có quyền Tra cứu hoá đơn ở mọi cửa hàng"),
				json(new RoleDto("VT02", "Thu ngân", "Bán hàng tại quầy", false,
						EnumSet.of(Permission.SALE_CREATE, Permission.CASH_VIEW, Permission.BILL_VIEW), 3))));
		stub.on("PUT", "/api/roles/VT02", (r, p) -> saves.poll());
		try (TestStage window = TestStage.show(RolesView::new)) {
			ui.robot().targetWindow(window.stage());
			RolesView view = window.content();

			// Quản trị: khoá cả ma trận
			selectRole("VT01");
			Fx.waitUntil("ô của quản trị", () -> ui.find("#perm-BILL_VIEW") != null);
			assertTrue(ui.find("#perm-BILL_VIEW").isDisabled());
			assertTrue(Fx.call(() -> ((CheckBox) ui.find("#perm-BILL_VIEW")).isSelected()));

			selectRole("VT02");
			Fx.waitUntil("ô sửa được", () -> ui.find("#perm-BILL_VIEW") != null && !ui.find("#perm-BILL_VIEW").isDisabled());
			// Quyền gắn cửa hàng mà mình chỉ có ở CH01: khoá, có nhãn
			assertTrue(ui.find("#perm-STOCK_VIEW").isDisabled());
			assertTrue(Fx.call(() -> StockUi.hasText((HBox) ui.find("#flag-STOCK_VIEW"), "Bạn chưa có ở mọi cửa hàng")));
			// Quyền vai trò đang có vẫn bỏ được
			assertFalse(ui.find("#perm-SALE_CREATE").isDisabled());

			ui.click("#perm-BILL_VIEW");
			Fx.waitUntil("có thay đổi", () -> "Có 1 vai trò thay đổi chưa lưu".equals(ui.text("#roles-status")));
			assertTrue(view.hasUnsavedChanges());
			// Tải lại hỏi trước khi bỏ thay đổi
			ui.click("#roles-reload");
			ui.dialogButton("Quay lại");
			assertTrue(view.hasUnsavedChanges());

			ui.click("#roles-save");
			Fx.waitUntil("server chặn", () -> ui.dialogText("Vai trò \"Thu ngân\": Bạn không có quyền Tra cứu hoá đơn"));
			assertTrue(ui.dialogText(AccessErrors.hint(ApiErrorCode.PERMISSION_NOT_HELD)));
			ui.dialogButton("Đóng");
			assertTrue(view.hasUnsavedChanges());
			ui.click("#roles-save");
			waitToast("Đã lưu quyền của 1 vai trò");
			String body = stub.requests("PUT", "/api/roles/VT02").get(1).text();
			assertTrue(body.contains("BILL_VIEW") && body.contains("SALE_CREATE"), body);
			Fx.waitUntil("hết thay đổi", () -> !view.hasUnsavedChanges());

			// Chọn cả nhóm: bỏ qua quyền chưa có ở mọi cửa hàng
			selectRole("VT03");
			ui.click("#group-ORDERS");
			waitToast("Bỏ qua 4 quyền bạn chưa có ở mọi cửa hàng");
			assertTrue(Fx.call(() -> view.matrix().has("VT03", Permission.BILL_VIEW)));
			assertFalse(Fx.call(() -> view.matrix().has("VT03", Permission.RETURN_VIEW)));
			ui.click("#roles-discard");
			ui.dialogButton("Bỏ thay đổi");
			Fx.waitUntil("bỏ thay đổi", () -> !view.hasUnsavedChanges());

			// Tìm không dấu
			ui.type("#permission-search", "hoan tien");
			Fx.waitUntil("lọc quyền", () -> ui.present("#perm-REFUND_PROCESS") && !ui.present("#perm-BILL_VIEW"));
			ui.type("#permission-search", "");
		}
	}

	@Test
	void roleCreateDeleteAndAudit() {
		stub.install(Permission.ROLE_MANAGE, Permission.BILL_VIEW);
		stub.on("POST", "/api/roles", (r, p) -> json(new RoleDto("VT04", "Kho", null, false, EnumSet.noneOf(
				Permission.class), 0)));
		stub.on("DELETE", "/api/roles/VT03", (r, p) -> InventoryStub.noContent());
		try (TestStage window = TestStage.show(RolesView::new)) {
			ui.robot().targetWindow(window.stage());
			selectRole("VT02");

			// Còn phân công: không cho xoá
			ui.click("#role-delete");
			Fx.waitUntil("chặn xoá", () -> ui.dialogText("đang có 3 phân công"));
			ui.dialogButton("Đóng");
			// Vai trò quản trị: khoá
			selectRole("VT01");
			ui.click("#role-rename");
			Fx.waitUntil("khoá quản trị", () -> ui.dialogText(AccessErrors.hint(ApiErrorCode.ADMIN_ROLE_LOCKED)));
			ui.dialogButton("Đóng");

			ui.click("#role-add");
			ui.waitFor("#role-dialog");
			ui.click("#form-ok");
			Fx.waitUntil("báo tên trống", () -> ui.dialogText("Tên vai trò không được để trống"));
			ui.type("#role-name", "Kho");
			ui.choose("#role-copy", "VT02");
			ui.click("#form-ok");
			waitToast("Đã thêm vai trò Kho");
			waitToast("Bỏ qua 2 quyền bạn chưa có ở mọi cửa hàng");
			String body = stub.requests("POST", "/api/roles").get(0).text();
			assertTrue(body.contains("\"permissions\":[]"), body);
			Fx.waitUntil("vai trò mới được chọn", () -> roleList().getItems().size() == 4
					&& "VT04".equals(roleList().getSelectionModel().getSelectedItem().roleId()));

			selectRole("VT03");
			ui.click("#role-delete");
			ui.dialogButton("Xoá vai trò");
			waitToast("Đã xoá vai trò Kế toán");
			Fx.waitUntil("đã bỏ khỏi danh sách", () -> roleList().getItems().size() == 3);

			// Nhật ký phân quyền
			Fx.run(() -> ((TabPane) ui.find("#roles-tabs")).getSelectionModel().select(1));
			ui.waitFor("#audit-view");
			TableView<?> audit = (TableView<?>) Fx.call(() -> ui.find("#audit-view").lookup("#list-table"));
			Fx.waitUntil("nhật ký", () -> audit.getItems().size() == 2);
			Fx.waitUntil("người thực hiện hệ thống", () -> StockUi.hasText(audit, "(hệ thống)"));
			ui.chip("filter-hanh-dong", "Đổi phân công, quyền lẻ");
			Fx.waitUntil("lọc hành động", () -> stub.requests("GET", "/api/access-audit").stream()
					.anyMatch(r -> "ACCESS_CHANGED".equals(r.param("action"))));
		}
	}

	@Test
	void rolesReadOnlyWithoutRoleManage() {
		stub.install(Permission.ACCESS_ASSIGN);
		try (TestStage window = TestStage.show(RolesView::new)) {
			ui.robot().targetWindow(window.stage());
			selectRole("VT02");
			Fx.waitUntil("ma trận", () -> ui.find("#perm-SALE_CREATE") != null);
			assertTrue(ui.find("#perm-SALE_CREATE").isDisabled());
			assertFalse(ui.present("#role-add"));
			assertFalse(ui.present("#roles-save"));
			assertEquals(1, Fx.call(() -> ((TabPane) ui.find("#roles-tabs")).getTabs().size()));
		}
	}

	// ---------------------------------------------------------------- phiên đăng nhập

	@Test
	void loginSessionsRemoteLogout() {
		stub.install(Permission.SHIFT_VIEW, Permission.EMPLOYEE_MANAGE);
		stub.on("GET", "/api/sessions", (r, p) -> json(page(StaffData.sessions().stream()
				.filter(s -> !"true".equals(r.param("openOnly")) || s.endedAt() == null).toList(), r)));
		stub.on("POST", "/api/sessions/PH02/end", (r, p) -> json(StaffData.sessions().get(1)));
		try (TestStage window = TestStage.show(LoginSessionsView::new)) {
			ui.robot().targetWindow(window.stage());
			LoginSessionsView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("trạng thái", () -> StockUi.hasText(view.table(), "Đang đăng nhập (phiên của bạn)")
					&& StockUi.hasText(view.table(), "Quản lý đăng xuất từ xa"));
			ui.chip("filter-trang-thai", "Đang đăng nhập");
			Fx.waitUntil("chỉ phiên mở", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);

			ui.open(view, s -> s.sessionId().equals("PH03"));
			Fx.waitUntil("phiên của mình", () -> ui.present("#action-dang-xuat-tu-xa"));
			assertTrue(ui.find("#action-dang-xuat-tu-xa").isDisabled());

			ui.open(view, s -> s.sessionId().equals("PH02"));
			Fx.waitUntil("phiên người khác", () -> ui.present("#action-dang-xuat-tu-xa")
					&& !ui.find("#action-dang-xuat-tu-xa").isDisabled());
			ui.click("#action-dang-xuat-tu-xa");
			Fx.waitUntil("hỏi lại", () -> ui.dialogText("Đăng xuất phiên của Trần Thị Bình trên máy 10.0.0.2?"));
			ui.dialogButton("Đăng xuất");
			waitToast("Đã đăng xuất phiên PH02");
			assertEquals(1, stub.requests("POST", "/api/sessions/PH02/end").size());
		}
	}

	@Test
	void loginSessionsViewOnly() {
		stub.install(Permission.SHIFT_VIEW);
		stub.on("GET", "/api/sessions", (r, p) -> json(page(StaffData.sessions(), r)));
		try (TestStage window = TestStage.show(LoginSessionsView::new)) {
			ui.robot().targetWindow(window.stage());
			LoginSessionsView view = window.content();
			waitLoaded(view);
			ui.open(view, s -> s.sessionId().equals("PH02"));
			Fx.waitUntil("chi tiết", () -> ui.present("#doc-id"));
			assertFalse(ui.present("#action-dang-xuat-tu-xa"));
		}
	}
}
