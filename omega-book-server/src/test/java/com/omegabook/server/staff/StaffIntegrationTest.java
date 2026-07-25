package com.omegabook.server.staff;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;

import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.PasswordResetDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.support.IntegrationTest;

class StaffIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001";

	@Autowired
	private Clock clock;

	@Autowired
	private BootstrapAdmin bootstrapAdmin;

	private static AssignmentRequest assign(String roleId, String storeId) {
		return new AssignmentRequest(roleId, storeId);
	}

	private static AccessRequest access(List<AssignmentRequest> assignments, OverrideRequest... overrides) {
		return new AccessRequest(assignments, List.of(overrides));
	}

	/** Phân công của cửa hàng trưởng trong dữ liệu test. */
	private static List<AssignmentRequest> managerAssignments() {
		return List.of(assign("STORE_MANAGER", STORE), assign("CHAIN_VIEWER", null));
	}

	private EmployeeAccessDto putAccess(String token, String employeeId, AccessRequest request) throws Exception {
		return read(putJson(token, "/api/employees/" + employeeId + "/access", request).andExpect(status().isOk())
				.andReturn(), EmployeeAccessDto.class);
	}

	private SessionDto session(String token) throws Exception {
		return read(getWith(token, "/api/auth/me").andExpect(status().isOk()).andReturn(), SessionDto.class);
	}

	private LoginResponse loginWith(String employeeId, String password, int expectedStatus) throws Exception {
		var result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, password, true))))
				.andExpect(status().is(expectedStatus)).andReturn();
		return expectedStatus == 200 ? read(result, LoginResponse.class) : null;
	}

	private EmployeeDetailDto detail(String token, String employeeId) throws Exception {
		return read(getWith(token, "/api/employees/" + employeeId).andExpect(status().isOk()).andReturn(),
				EmployeeDetailDto.class);
	}

	private static EmployeeRequest edit(EmployeeDetailDto d, String storeId, String phoneNumber, boolean active) {
		return new EmployeeRequest(d.name(), d.title(), d.male(), d.dateOfBirth(), phoneNumber, d.citizenId(),
				d.address(), storeId, active);
	}

	private static EmployeeRequest newEmployee(String storeId) {
		return new EmployeeRequest("Ngô Thu Ngân", "Thu ngân", false, LocalDate.of(2000, 7, 7), "0909000111",
				"079300000111", "Gò Vấp", storeId, true);
	}

	// ------------------------------------------------------------------ V5: phân công theo chức danh cũ

	@Test
	void v5MapsLegacyTitlesToRoleAssignments() throws Exception {
		jdbc.update("""
				INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber,
					citizenIdentification, address, storeID) VALUES
				  (N'NV119952024001', N'Viết Thường', N' cửa hàng trưởng ', 1, '1995-01-01', 1, N'0331119001', N'079195000001', N'TP HCM', N'ST002'),
				  (N'NV119952024002', N'Không Dấu', N'Cua Hang Truong', 1, '1995-01-01', 1, N'0331119002', N'079195000002', N'TP HCM', N'ST002'),
				  (N'NV019952024003', N'Kế Toán Thường', N'kế toán', 1, '1995-01-01', 0, N'0331119003', N'079195000003', N'TP HCM', N'ST002'),
				  (N'NV019952024004', N'Chưa Có Chức Danh', NULL, 1, '1995-01-01', 0, N'0331119004', N'079195000004', N'TP HCM', N'ST002'),
				  (N'NV019952024005', N'Chưa Có Cửa Hàng', N'Nhân Viên Bán Hàng', 1, '1995-01-01', 0, N'0331119005', N'079195000005', N'TP HCM', NULL)
				""");
		jdbc.update("DELETE FROM RoleAssignment");

		// Chạy đúng phần 6 của migration (phân công theo chức danh cũ).
		String migration = new ClassPathResource("db/migration/V5__access_control.sql")
				.getContentAsString(StandardCharsets.UTF_8);
		String section = migration.substring(migration.indexOf("-- 6)"));
		for (String batch : section.split("(?m)^GO\\s*$")) {
			if (!batch.isBlank()) {
				jdbc.execute(batch);
			}
		}

		Map<String, Set<String>> assignments = new TreeMap<>();
		for (Map<String, Object> row : jdbc.queryForList("SELECT employeeID, roleID, storeID FROM RoleAssignment")) {
			Object store = row.get("storeID");
			assignments.computeIfAbsent((String) row.get("employeeID"), k -> new TreeSet<>())
					.add(row.get("roleID") + "@" + (store == null ? "*" : store));
		}

		assertThat(assignments).containsEntry(MANAGER, Set.of("STORE_MANAGER@ST001", "CHAIN_VIEWER@*"))
				.containsEntry(STAFF, Set.of("SALES_STAFF@ST001"))
				.containsEntry(OTHER_STORE_STAFF, Set.of("SALES_STAFF@ST002"))
				.containsEntry(INACTIVE, Set.of("SALES_STAFF@ST001"))
				.containsEntry(ACCOUNTANT, Set.of("ACCOUNTANT@*"))
				// Chức danh lạ ("Chủ chuỗi") như trước đây: nhân viên bán hàng. Không ai được gán Quản trị.
				.containsEntry(ADMIN, Set.of("SALES_STAFF@ST001"))
				.containsEntry("NV119952024001", Set.of("STORE_MANAGER@ST002", "CHAIN_VIEWER@*"))
				.containsEntry("NV119952024002", Set.of("STORE_MANAGER@ST002", "CHAIN_VIEWER@*"))
				.containsEntry("NV019952024003", Set.of("ACCOUNTANT@*"))
				.containsEntry("NV019952024004", Set.of("SALES_STAFF@ST002"))
				.doesNotContainKey("NV019952024005");
	}

	// ------------------------------------------------------------------ Vai trò

	@Test
	void rolesAreManagedOnlyWithRoleManageAndOnlyWithHeldPermissions() throws Exception {
		String admin = login(ADMIN);
		String manager = login(MANAGER);

		List<RoleDto> roles = List.of(read(getWith(manager, "/api/roles").andExpect(status().isOk()).andReturn(),
				RoleDto[].class));
		assertThat(roles).extracting(RoleDto::roleId).contains("ADMIN", "STORE_MANAGER", "SALES_STAFF",
				"ACCOUNTANT", "WAREHOUSE", "CHAIN_VIEWER");
		RoleDto adminRole = roles.stream().filter(RoleDto::admin).findFirst().orElseThrow();
		assertThat(adminRole.permissions()).containsExactlyInAnyOrder(Permission.values());
		assertThat(roles.stream().filter(r -> r.roleId().equals("SALES_STAFF")).findFirst().orElseThrow()
				.assignmentCount()).isEqualTo(3);
		getWith(login(STAFF), "/api/roles").andExpect(status().isForbidden());

		// Cửa hàng trưởng phân công được nhưng không sửa vai trò.
		RoleRequest cashier = new RoleRequest("Thu ngân", "Chỉ bán hàng", Set.of(Permission.SALE_CREATE,
				Permission.BILL_VIEW));
		postJson(manager, "/api/roles", cashier).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		RoleDto created = read(postJson(admin, "/api/roles", cashier).andExpect(status().isCreated()).andReturn(),
				RoleDto.class);
		assertThat(created.roleId()).isEqualTo("VT0000"); // số thứ tự bắt đầu từ 0000 như các mã khác
		assertThat(created.permissions()).containsExactlyInAnyOrder(Permission.SALE_CREATE, Permission.BILL_VIEW);
		postJson(admin, "/api/roles", new RoleRequest("THU NGÂN", null, Set.of())).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ROLE_NAME_TAKEN"));

		// Vai trò Quản trị không sửa, không xoá được.
		putJson(admin, "/api/roles/ADMIN", new RoleRequest("Quản trị", null, Set.of()))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ADMIN_ROLE_LOCKED"));
		deleteWith(admin, "/api/roles/ADMIN").andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ADMIN_ROLE_LOCKED"));

		// Có quyền "Quản lý vai trò" (quyền lẻ) vẫn chỉ đưa vào vai trò những quyền mình có ở mọi cửa hàng.
		putAccess(admin, MANAGER,
				access(managerAssignments(), new OverrideRequest(Permission.ROLE_MANAGE, null, true)));
		postJson(manager, "/api/roles", new RoleRequest("Duyệt kiểm kê", null, Set.of(Permission.STOCKTAKE_BALANCE)))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"))
				.andExpect(jsonPath("$.permissions[0]").value("STOCKTAKE_BALANCE"));
		postJson(manager, "/api/roles", new RoleRequest("Xem kho", null, Set.of(Permission.STOCK_VIEW)))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.roleId").value("VT0001"));
		putJson(manager, "/api/roles/" + created.roleId(),
				new RoleRequest("Thu ngân", null, Set.of(Permission.SALE_CREATE, Permission.BILL_VIEW,
						Permission.REFUND_PROCESS)))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"));
		// Bỏ bớt quyền thì được.
		putJson(manager, "/api/roles/" + created.roleId(), new RoleRequest("Thu ngân", null,
				Set.of(Permission.SALE_CREATE))).andExpect(status().isOk())
				.andExpect(jsonPath("$.permissions.length()").value(1));

		// Vai trò đang được phân công thì không xoá được.
		putAccess(admin, STAFF, access(List.of(assign("SALES_STAFF", STORE), assign(created.roleId(), STORE))));
		deleteWith(admin, "/api/roles/" + created.roleId()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("ROLE_IN_USE"));
		putAccess(admin, STAFF, access(List.of(assign("SALES_STAFF", STORE))));
		deleteWith(admin, "/api/roles/" + created.roleId()).andExpect(status().isNoContent());
		getWith(admin, "/api/roles/" + created.roleId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("ROLE_NOT_FOUND"));

		// Nhật ký giữ tên vai trò đã xoá.
		getWith(admin, "/api/access-audit?roleId=" + created.roleId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.content[0].action").value("ROLE_DELETED"))
				.andExpect(jsonPath("$.content[0].roleName").value("Thu ngân"))
				.andExpect(jsonPath("$.content[2].action").value("ROLE_CREATED"));
		getWith(manager, "/api/access-audit").andExpect(status().isOk());
		getWith(login(ACCOUNTANT), "/api/access-audit").andExpect(status().isForbidden());
	}

	// ------------------------------------------------------------------ Nhân viên

	@Test
	void managerCreatesEmployeesAtOwnStoreWithTemporaryPassword() throws Exception {
		String manager = login(MANAGER);

		EmployeeCreatedDto created = read(postJson(manager, "/api/employees", newEmployee(STORE))
				.andExpect(status().isCreated()).andReturn(), EmployeeCreatedDto.class);
		int year = LocalDate.now(clock).getYear();
		assertThat(created.employee().employeeId()).isEqualTo("NV02000" + year + "001");
		assertThat(created.employee().storeId()).isEqualTo(STORE);
		assertThat(created.temporaryPassword()).hasSize(10).matches(".*[A-Z].*").matches(".*[a-z].*")
				.matches(".*\\d.*");
		assertThat(jdbc.queryForObject("select password from Account where employeeID = ?", String.class,
				created.employee().employeeId())).startsWith("{bcrypt}");

		// Đăng nhập được bằng mật khẩu tạm; chưa được phân công nên chưa có quyền gì.
		LoginResponse firstLogin = loginWith(created.employee().employeeId(), created.temporaryPassword(), 200);
		assertThat(firstLogin.access().stores()).isEmpty();
		getWith(firstLogin.accessToken(), "/api/sales/drafts").andExpect(status().isForbidden());

		// Mã kế tiếp cùng tiền tố.
		postJson(manager, "/api/employees", new EmployeeRequest("Lý Thu Ngân", null, false, LocalDate.of(2000, 1, 1),
				"0909000112", "079300000112", null, STORE, true))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.employee.employeeId").value("NV02000" + year + "002"));

		// Chỉ thêm nhân viên ở cửa hàng mình được quản lý.
		postJson(manager, "/api/employees", newEmployee(OTHER_STORE)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		postJson(login(STAFF), "/api/employees", newEmployee(STORE)).andExpect(status().isForbidden());
		EmployeeRequest tooYoung = new EmployeeRequest("Nhỏ Tuổi", null, true, LocalDate.now(clock).minusYears(14),
				"0909000113", "079300000113", null, STORE, true);
		postJson(manager, "/api/employees", tooYoung).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.dateOfBirth").exists());
	}

	@Test
	void employeeListAndProfilesFollowViewPermission() throws Exception {
		String manager = login(MANAGER);
		String staff = login(STAFF);

		// Cửa hàng trưởng có "Xem toàn chuỗi": xem nhân viên mọi cửa hàng.
		getWith(manager, "/api/employees?size=50").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(6));
		getWith(manager, "/api/employees?storeId=" + OTHER_STORE).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1))
				.andExpect(jsonPath("$.content[0].roles[0]").value("Nhân viên bán hàng (ST002)"));
		getWith(manager, "/api/employees?active=false").andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].employeeId").value(INACTIVE));
		getWith(manager, "/api/employees?q={q}", "Kế").andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].employeeId").value(ACCOUNTANT));

		// Nhân viên bán hàng: không xem danh sách, nhưng xem được hồ sơ và quyền của chính mình.
		getWith(staff, "/api/employees").andExpect(status().isForbidden());
		getWith(staff, "/api/employees/" + STAFF).andExpect(status().isOk())
				.andExpect(jsonPath("$.citizenId").value("079203000002"));
		getWith(staff, "/api/employees/" + MANAGER).andExpect(status().isForbidden());
		getWith(staff, "/api/employees/" + STAFF + "/access").andExpect(status().isOk())
				.andExpect(jsonPath("$.assignments[0].roleId").value("SALES_STAFF"))
				.andExpect(jsonPath("$.effective.stores.ST001").isArray());
		getWith(staff, "/api/employees/" + MANAGER + "/access").andExpect(status().isForbidden());
		getWith(manager, "/api/employees/NV999").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("EMPLOYEE_NOT_FOUND"));
	}

	@Test
	void deactivatingOrResettingPasswordEndsTheOpenSession() throws Exception {
		String manager = login(MANAGER);
		String staff = login(STAFF);
		String accountant = login(ACCOUNTANT);

		// Đặt lại mật khẩu: mật khẩu cũ hết dùng, phiên đang mở bị đóng.
		PasswordResetDto reset = read(postJson(manager, "/api/employees/" + STAFF + "/reset-password", Map.of())
				.andExpect(status().isOk()).andReturn(), PasswordResetDto.class);
		getWith(staff, "/api/auth/me").andExpect(status().isUnauthorized());
		loginWith(STAFF, PASSWORD, 401);
		staff = loginWith(STAFF, reset.temporaryPassword(), 200).accessToken();

		// Không tự đặt lại mật khẩu của mình, không đụng tới người có quyền vượt mình (kế toán có hoàn tiền).
		postJson(manager, "/api/employees/" + MANAGER + "/reset-password", Map.of())
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SELF_ACCESS_CHANGE"));
		postJson(manager, "/api/employees/" + ACCOUNTANT + "/reset-password", Map.of())
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMPLOYEE_OUTRANKS"));
		EmployeeDetailDto accountantProfile = detail(manager, ACCOUNTANT);
		putJson(manager, "/api/employees/" + ACCOUNTANT, edit(accountantProfile, STORE, "0331118999", true))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMPLOYEE_OUTRANKS"));
		getWith(accountant, "/api/auth/me").andExpect(status().isOk());

		// Tự sửa hồ sơ được, nhưng không tự đổi cửa hàng hay tự cho mình thôi việc.
		EmployeeDetailDto self = detail(manager, MANAGER);
		putJson(manager, "/api/employees/" + MANAGER, edit(self, STORE, "0331118900", true))
				.andExpect(status().isOk()).andExpect(jsonPath("$.phoneNumber").value("0331118900"));
		putJson(manager, "/api/employees/" + MANAGER, edit(self, OTHER_STORE, self.phoneNumber(), true))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SELF_ACCESS_CHANGE"));
		putJson(manager, "/api/employees/" + MANAGER, edit(self, STORE, self.phoneNumber(), false))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SELF_ACCESS_CHANGE"));

		// Chuyển nhân viên sang cửa hàng mình không quản lý: không được.
		EmployeeDetailDto staffProfile = detail(manager, STAFF);
		putJson(manager, "/api/employees/" + STAFF, edit(staffProfile, OTHER_STORE, staffProfile.phoneNumber(), true))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		// Cho thôi việc: phiên bị đóng, không đăng nhập lại được; cho làm lại thì được.
		putJson(manager, "/api/employees/" + STAFF, edit(staffProfile, STORE, staffProfile.phoneNumber(), false))
				.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(false));
		getWith(staff, "/api/auth/me").andExpect(status().isUnauthorized());
		loginWith(STAFF, reset.temporaryPassword(), 403);
		putJson(manager, "/api/employees/" + STAFF, edit(staffProfile, STORE, staffProfile.phoneNumber(), true))
				.andExpect(status().isOk()).andExpect(jsonPath("$.active").value(true));
		loginWith(STAFF, reset.temporaryPassword(), 200);

		getWith(login(ADMIN), "/api/access-audit?employeeId=" + STAFF).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.content[0].action").value("EMPLOYEE_REACTIVATED"))
				.andExpect(jsonPath("$.content[1].action").value("EMPLOYEE_DEACTIVATED"))
				.andExpect(jsonPath("$.content[2].action").value("PASSWORD_RESET"))
				.andExpect(jsonPath("$.content[2].actorId").value(MANAGER));
	}

	// ------------------------------------------------------------------ Phân công, quyền lẻ

	@Test
	void accessChangesTakeEffectOnTheNextRequest() throws Exception {
		String manager = login(MANAGER);
		String staff = login(STAFF);
		getWith(staff, "/api/write-offs").andExpect(status().isForbidden());

		// Thêm vai trò Thủ kho tại cửa hàng: có ngay quyền xem phiếu xuất huỷ.
		EmployeeAccessDto updated = putAccess(manager, STAFF,
				access(List.of(assign("SALES_STAFF", STORE), assign("WAREHOUSE", STORE))));
		assertThat(updated.assignments()).extracting(a -> a.roleId()).containsExactlyInAnyOrder("SALES_STAFF",
				"WAREHOUSE");
		assertThat(updated.effective().canAt(Permission.WRITE_OFF_CREATE, STORE)).isTrue();
		getWith(staff, "/api/write-offs").andExpect(status().isOk());

		// Trừ quyền bán hàng: trừ thắng vai trò, có hiệu lực ngay.
		updated = putAccess(manager, STAFF, access(List.of(assign("SALES_STAFF", STORE), assign("WAREHOUSE", STORE)),
				new OverrideRequest(Permission.SALE_CREATE, STORE, false)));
		assertThat(updated.effective().can(Permission.SALE_CREATE)).isFalse();
		assertThat(updated.overrides()).singleElement().satisfies(o -> {
			assertThat(o.permission()).isEqualTo(Permission.SALE_CREATE);
			assertThat(o.grant()).isFalse();
			assertThat(o.storeName()).isEqualTo("OmegaBook Nguyễn Văn Bảo");
		});
		assertThat(session(staff).access().can(Permission.SALE_CREATE)).isFalse();
		getWith(staff, "/api/sales/drafts").andExpect(status().isForbidden());

		// Gỡ quyền lẻ và vai trò thêm: trở lại như cũ.
		putAccess(manager, STAFF, access(List.of(assign("SALES_STAFF", STORE))));
		getWith(staff, "/api/sales/drafts").andExpect(status().isOk());
		getWith(staff, "/api/write-offs").andExpect(status().isForbidden());

		getWith(login(ADMIN), "/api/access-audit?employeeId=" + STAFF + "&action=ACCESS_CHANGED")
				.andExpect(status().isOk()).andExpect(jsonPath("$.totalElements").value(3))
				.andExpect(jsonPath("$.content[0].detail").value(
						"− Vai trò Thủ kho tại cửa hàng ST001; − Trừ quyền " + Permission.SALE_CREATE.displayName()
								+ " tại cửa hàng ST001"));
	}

	@Test
	void accessCanOnlyBeGivenWhereAndWhatTheActorHolds() throws Exception {
		String admin = login(ADMIN);
		String manager = login(MANAGER);

		// Không tự sửa quyền của mình, không đụng tới người có quyền vượt mình.
		putJson(manager, "/api/employees/" + MANAGER + "/access", access(managerAssignments()))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("SELF_ACCESS_CHANGE"));
		putJson(manager, "/api/employees/" + ACCOUNTANT + "/access", access(List.of()))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMPLOYEE_OUTRANKS"));
		putJson(login(STAFF), "/api/employees/" + OTHER_STORE_STAFF + "/access", access(List.of()))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		// Phân công chỉ ở cửa hàng mình có quyền "Phân công".
		putJson(manager, "/api/employees/" + STAFF + "/access",
				access(List.of(assign("SALES_STAFF", STORE), assign("SALES_STAFF", OTHER_STORE))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.storeId").value(OTHER_STORE));
		// Vai trò Kế toán có quyền hoàn tiền mà cửa hàng trưởng không có.
		putJson(manager, "/api/employees/" + STAFF + "/access",
				access(List.of(assign("SALES_STAFF", STORE), assign("ACCOUNTANT", STORE))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"))
				.andExpect(jsonPath("$.permission").value("REFUND_PROCESS"));
		putJson(manager, "/api/employees/" + STAFF + "/access",
				access(List.of(assign("SALES_STAFF", STORE)), new OverrideRequest(Permission.REFUND_PROCESS, STORE, true)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['overrides[0]']").exists());
		putJson(manager, "/api/employees/" + STAFF + "/access",
				access(List.of(assign("SALES_STAFF", STORE), assign("SALES_STAFF", STORE))))
				.andExpect(status().isBadRequest());

		// Có "Phân công" ở mọi cửa hàng (quyền lẻ toàn chuỗi) vẫn chỉ giao được quyền mình có ở cửa hàng đó.
		putAccess(admin, MANAGER,
				access(managerAssignments(), new OverrideRequest(Permission.ACCESS_ASSIGN, null, true)));
		putJson(manager, "/api/employees/" + STAFF + "/access",
				access(List.of(assign("SALES_STAFF", STORE), assign("SALES_STAFF", OTHER_STORE))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"));
		putAccess(manager, STAFF, access(List.of(assign("SALES_STAFF", STORE), assign("CHAIN_VIEWER", OTHER_STORE))));

		// Chỉ Quản trị giao được vai trò Quản trị, và chỉ ở phạm vi toàn chuỗi.
		putJson(manager, "/api/employees/" + STAFF + "/access", access(List.of(assign("ADMIN", null))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("PERMISSION_NOT_HELD"));
		putJson(admin, "/api/employees/" + STAFF + "/access", access(List.of(assign("ADMIN", STORE))))
				.andExpect(status().isBadRequest());
		EmployeeAccessDto promoted = putAccess(admin, STAFF, access(List.of(assign("ADMIN", null))));
		assertThat(promoted.effective().admin()).isTrue();
		// Giờ nhân viên đó có quyền vượt cửa hàng trưởng.
		putJson(manager, "/api/employees/" + STAFF + "/access", access(List.of(assign("SALES_STAFF", STORE))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("EMPLOYEE_OUTRANKS"));
		putAccess(admin, STAFF, access(List.of(assign("SALES_STAFF", STORE))));
	}

	@Test
	void managerAssignedAtAnotherStoreApprovesThereButCountsOnlyAtHome() throws Exception {
		String admin = login(ADMIN);
		String manager = login(MANAGER);
		String otherStaff = login(OTHER_STORE_STAFF);

		// Nhân viên cửa hàng 2 được cộng quyền mở phiếu kiểm kê tại cửa hàng mình.
		postJson(otherStaff, "/api/stocktakes", new StocktakeRequest(null, List.of(PEN), null))
				.andExpect(status().isForbidden());
		putAccess(admin, OTHER_STORE_STAFF, access(List.of(assign("SALES_STAFF", OTHER_STORE)),
				new OverrideRequest(Permission.STOCKTAKE_OPEN, OTHER_STORE, true)));
		StocktakeDto opened = read(postJson(otherStaff, "/api/stocktakes",
				new StocktakeRequest(null, List.of(PEN), null)).andExpect(status().isCreated()).andReturn(),
				StocktakeDto.class);
		putJson(otherStaff, "/api/stocktakes/" + opened.stocktakeId() + "/counts",
				new CountRequest(List.of(new CountLine(PEN, 0, null)))).andExpect(status().isOk());

		// Cửa hàng trưởng ST001 chỉ xem được phiếu của ST002, chưa duyệt được.
		getWith(manager, "/api/stocktakes/" + opened.stocktakeId()).andExpect(status().isOk());
		postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		// Phân công thêm "Cửa hàng trưởng" tại ST002: duyệt được, nhưng việc đếm vẫn chỉ ở cửa hàng gốc.
		List<AssignmentRequest> twoStores = new ArrayList<>(managerAssignments());
		twoStores.add(assign("STORE_MANAGER", OTHER_STORE));
		putAccess(admin, MANAGER, access(twoStores));
		putJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/counts",
				new CountRequest(List.of(new CountLine(PEN, 0, null)))).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("OTHER_STORE"));
		postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isOk()).andExpect(jsonPath("$.status").value("BALANCED"));
	}

	// ------------------------------------------------------------------ Quản trị đầu tiên

	@Test
	void bootstrapAdminIsAssignedOnlyWhenNoActiveAdminExists() throws Exception {
		bootstrapAdmin.run(null);
		assertThat(adminCount()).isEqualTo(1); // đã có Quản trị: không làm gì

		jdbc.update("DELETE FROM RoleAssignment WHERE roleID = 'ADMIN'");
		bootstrapAdmin.run(null);
		bootstrapAdmin.run(null);

		assertThat(adminCount()).isEqualTo(1);
		assertThat(row("select employeeID, storeID from RoleAssignment where roleID = 'ADMIN'"))
				.containsEntry("employeeID", ADMIN).containsEntry("storeID", null);
		assertThat(row("select actorID, action, employeeID from AccessAudit"))
				.containsEntry("actorID", null).containsEntry("action", "BOOTSTRAP_ADMIN")
				.containsEntry("employeeID", ADMIN);
		assertThat(session(login(ADMIN)).access().admin()).isTrue();
	}

	private int adminCount() {
		return jdbc.queryForObject("select count(*) from RoleAssignment where roleID = 'ADMIN'", Integer.class);
	}
}
