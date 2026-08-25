package com.omegabook.fx.screens.staff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.PermissionOverrideDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiError;
import com.omegabook.common.error.ApiErrorCode;

/** Tính quyền thực tế phía client, bản nháp phân quyền, quy tắc hồ sơ và lời giải thích lỗi chốt chặn. */
class AccessModelTest {

	private static final List<String> STORES = List.of("CH01", "CH02");
	private static final RoleDto ADMIN = new RoleDto("VT01", "Quản trị hệ thống", null, true, Set.of(), 1);
	private static final RoleDto CASHIER = new RoleDto("VT02", "Thu ngân", null, false,
			EnumSet.of(Permission.SALE_CREATE, Permission.BILL_VIEW, Permission.CASH_VIEW), 3);
	private static final RoleDto MANAGER = new RoleDto("VT03", "Quản lý cửa hàng", null, false,
			EnumSet.of(Permission.CASH_MANAGE, Permission.EMPLOYEE_VIEW), 1);

	@Test
	void computeMatchesServerRules() {
		AccessDto access = AccessMath.compute("CH01", STORES,
				List.of(new AccessMath.RoleGrant(CASHIER.permissions(), "CH01", false),
						new AccessMath.RoleGrant(MANAGER.permissions(), null, false)),
				List.of(new AccessMath.Adjustment(Permission.CASH_MANAGE, "CH02", false),
						new AccessMath.Adjustment(Permission.STOCK_VIEW, "CH02", true),
						new AccessMath.Adjustment(Permission.ROLE_MANAGE, null, true)));
		assertFalse(access.admin());
		assertTrue(access.chain().containsAll(Set.of(Permission.BILL_VIEW, Permission.ROLE_MANAGE)));
		assertTrue(access.canAt(Permission.SALE_CREATE, "CH01"));
		assertFalse(access.canAt(Permission.SALE_CREATE, "CH02"));
		assertTrue(access.canAt(Permission.CASH_MANAGE, "CH01"));
		// Trừ thắng Cộng của vai trò toàn chuỗi
		assertFalse(access.canAt(Permission.CASH_MANAGE, "CH02"));
		assertTrue(access.canAt(Permission.STOCK_VIEW, "CH02"));
		assertFalse(access.canAt(Permission.STOCK_VIEW, "CH01"));

		assertTrue(AccessMath.holdsEverywhere(access, Permission.EMPLOYEE_VIEW, STORES));
		assertFalse(AccessMath.holdsEverywhere(access, Permission.CASH_MANAGE, STORES));
		assertTrue(AccessMath.holdsEverywhere(access, Permission.ROLE_MANAGE, STORES));
		assertFalse(AccessMath.holdsEverywhere(access, Permission.EMPLOYEE_VIEW, List.of()));

		AccessDto admin = AccessMath.compute("CH01", STORES,
				List.of(new AccessMath.RoleGrant(Set.of(), null, true)), List.of());
		assertTrue(admin.admin());
		assertTrue(AccessMath.holdsEverywhere(admin, Permission.CASH_MANAGE, STORES));
		assertTrue(admin.canAt(Permission.CASH_MANAGE, "CH02"));
	}

	private static AccessDraft draft() {
		EmployeeAccessDto access = new EmployeeAccessDto("NV0002", "Trần Thị Bình", "CH01",
				List.of(new RoleAssignmentDto("VT02", "Thu ngân", "CH01", "Omega Quận 1")),
				List.of(new PermissionOverrideDto(Permission.STOCK_VIEW, "CH01", "Omega Quận 1", true)),
				AccessDto.none());
		return new AccessDraft(access, List.of(ADMIN, CASHIER, MANAGER),
				List.of(new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi"), new StoreDto("CH02", "Omega Thủ Đức", "2")));
	}

	@Test
	void draftValidatesAndBuildsRequestAndPreview() {
		AccessDraft draft = draft();
		assertFalse(draft.isDirty());
		assertEquals("Toàn chuỗi", draft.scope(null));
		assertEquals("Omega Thủ Đức", draft.scope("CH02"));
		assertEquals("Vui lòng chọn vai trò", draft.addAssignment(null, null));
		assertEquals("Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi", draft.addAssignment(ADMIN, "CH01"));
		assertEquals("Nhân viên đã có vai trò này ở phạm vi đó", draft.addAssignment(CASHIER, "CH01"));
		assertNull(draft.addAssignment(CASHIER, "CH02"));
		assertEquals("Vui lòng chọn quyền", draft.addAdjustment(null, null, true));
		assertTrue(draft.addAdjustment(Permission.ROLE_MANAGE, "CH01", true).contains("chỉ đặt ở phạm vi toàn chuỗi"));
		assertEquals("Đã có quyền lẻ này ở phạm vi đó; gỡ trước khi thêm lại",
				draft.addAdjustment(Permission.STOCK_VIEW, "CH01", false));
		assertNull(draft.addAdjustment(Permission.CASH_VIEW, "CH02", false));
		assertTrue(draft.isDirty());

		AccessDto preview = draft.preview();
		assertTrue(preview.canAt(Permission.SALE_CREATE, "CH01"));
		assertTrue(preview.canAt(Permission.CASH_VIEW, "CH01"));
		assertFalse(preview.canAt(Permission.CASH_VIEW, "CH02"));
		assertTrue(preview.canAt(Permission.STOCK_VIEW, "CH01"));

		var request = draft.request();
		assertEquals(2, request.assignments().size());
		assertEquals("CH02", request.assignments().get(1).storeId());
		assertEquals(2, request.overrides().size());
		assertFalse(request.overrides().get(1).grant());

		draft.removeAssignment(draft.assignments().get(1));
		draft.removeAdjustment(draft.adjustments().get(1));
		assertEquals(1, draft.request().assignments().size());
		assertNull(draft.addAssignment(ADMIN, null));
		assertTrue(draft.preview().admin());
	}

	@Test
	void employeeRules() {
		LocalDate today = LocalDate.of(2026, 12, 15);
		assertEquals("Họ tên không được để trống", EmployeeRules.name("  "));
		assertNull(EmployeeRules.name("Lê Văn Cường"));
		assertEquals("Vui lòng chọn ngày sinh", EmployeeRules.dateOfBirth(null, today));
		assertEquals("Nhân viên phải đủ 15 tuổi", EmployeeRules.dateOfBirth(LocalDate.of(2011, 12, 16), today));
		assertNull(EmployeeRules.dateOfBirth(LocalDate.of(2011, 12, 15), today));
		assertNull(EmployeeRules.phone("0901 234 567"));
		assertEquals("Số điện thoại gồm 10 chữ số, bắt đầu bằng 0", EmployeeRules.phone("901234567"));
		assertEquals("Số CCCD gồm 12 chữ số", EmployeeRules.citizenId("12345"));
		assertNull(EmployeeRules.citizenId("079 200 012 345"));
		assertEquals("0901234567", EmployeeRules.digits(" 0901 234 567 "));
		assertNull(EmployeeRules.blankToNull("  "));
	}

	@Test
	void guardErrorsGetAHint() {
		for (ApiErrorCode code : List.of(ApiErrorCode.SELF_ACCESS_CHANGE, ApiErrorCode.EMPLOYEE_OUTRANKS,
				ApiErrorCode.PERMISSION_NOT_HELD, ApiErrorCode.LAST_ADMIN, ApiErrorCode.ADMIN_ROLE_LOCKED,
				ApiErrorCode.ROLE_IN_USE, ApiErrorCode.ROLE_NAME_TAKEN)) {
			assertTrue(AccessErrors.hint(code) != null, code.name());
		}
		assertNull(AccessErrors.hint(ApiErrorCode.DAY_ALREADY_CLOSED));
		assertNull(AccessErrors.hint(null));
		AccessErrors.Explained explained = AccessErrors.explain(
				new ApiException(409, new ApiError("Lỗi", 409, "Phải còn ít nhất một Quản trị hệ thống", "LAST_ADMIN",
						Map.of(), null, null), "Phải còn ít nhất một Quản trị hệ thống", null));
		assertEquals(ApiErrorCode.LAST_ADMIN, explained.code());
		assertTrue(explained.text().startsWith("Phải còn ít nhất một Quản trị hệ thống\n"), explained.text());
	}
}
