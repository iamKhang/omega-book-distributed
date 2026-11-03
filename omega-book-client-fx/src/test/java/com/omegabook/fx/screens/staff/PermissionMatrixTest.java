package com.omegabook.fx.screens.staff;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionGroup;

/** Ma trận quyền của màn hình Vai trò và quyền: nhóm, tìm không dấu, khoá ô, chọn cả nhóm, thay đổi chưa lưu. */
class PermissionMatrixTest {

	private static final Set<Permission> HELD = EnumSet.of(Permission.STOCK_VIEW, Permission.TRANSFER_VIEW,
			Permission.STOCKTAKE_VIEW, Permission.CASH_VIEW);

	private static RoleDto role(String id, boolean admin, Permission... permissions) {
		return new RoleDto(id, "Vai trò " + id, null, admin,
				permissions.length == 0 ? Set.of() : EnumSet.of(permissions[0], permissions), 0);
	}

	private static PermissionMatrix matrix(boolean canManage) {
		PermissionMatrix matrix = new PermissionMatrix(canManage, HELD::contains);
		matrix.setRoles(List.of(role("VT01", true), role("VT02", false, Permission.WRITE_OFF_VIEW),
				role("VT03", false)));
		return matrix;
	}

	@Test
	void groupsCoverEveryPermissionOnceInGroupOrder() {
		List<PermissionMatrix.Group> groups = PermissionMatrix.groups();
		assertEquals(PermissionGroup.values().length, groups.size());
		assertEquals(Permission.values().length, groups.stream().mapToInt(g -> g.permissions().size()).sum());
		groups.forEach(g -> g.permissions().forEach(p -> assertEquals(g.group(), p.group())));
	}

	@Test
	void searchIgnoresAccentsCaseAndMatchesGroupOrCode() {
		// "kiem ke" khớp "Mở phiếu kiểm kê" ... trong nhóm Kho
		List<PermissionMatrix.Group> stocktake = PermissionMatrix.groups("KIEM KE");
		assertEquals(1, stocktake.size());
		assertTrue(stocktake.get(0).permissions().contains(Permission.STOCKTAKE_OPEN));
		assertFalse(stocktake.get(0).permissions().contains(Permission.TRANSFER_VIEW));
		// Tên nhóm: cả nhóm
		List<PermissionMatrix.Group> cash = PermissionMatrix.groups("quỹ tiền");
		assertEquals(List.of(Permission.CASH_VIEW, Permission.CASH_MANAGE, Permission.PAYMENT_RECONCILE,
				Permission.PETTY_CASH_VIEW, Permission.PETTY_CASH_CREATE, Permission.PETTY_CASH_APPROVE),
				cash.get(0).permissions());
		// Mã quyền
		assertEquals(List.of(Permission.ROLE_MANAGE), PermissionMatrix.groups("role_manage").get(0).permissions());
		assertTrue(PermissionMatrix.groups("không có quyền này").isEmpty());
		assertEquals("dat lai mat khau", PermissionMatrix.fold("Đặt lại MẬT KHẨU"));
	}

	@Test
	void locksExplainWhyACellCannotChange() {
		PermissionMatrix matrix = matrix(true);
		assertEquals(PermissionMatrix.Lock.ADMIN, matrix.lock("VT01", Permission.STOCK_VIEW));
		assertEquals(PermissionMatrix.Lock.NONE, matrix.lock("VT03", Permission.STOCK_VIEW));
		// Chưa có ở mọi cửa hàng: không thêm được...
		assertEquals(PermissionMatrix.Lock.NOT_HELD, matrix.lock("VT03", Permission.CASH_MANAGE));
		assertFalse(matrix.set("VT03", Permission.CASH_MANAGE, true));
		assertFalse(matrix.isDirty());
		// ...nhưng quyền vai trò đã có thì vẫn bỏ được (server chỉ kiểm tra quyền thêm mới)
		assertEquals(PermissionMatrix.Lock.NONE, matrix.lock("VT02", Permission.WRITE_OFF_VIEW));
		assertTrue(matrix.set("VT02", Permission.WRITE_OFF_VIEW, false));
		assertEquals(PermissionMatrix.Lock.NONE, matrix.lock("VT02", Permission.WRITE_OFF_VIEW));
		assertTrue(matrix.set("VT02", Permission.WRITE_OFF_VIEW, true));
		assertFalse(matrix.isDirty("VT02"));
		// Không có "Quản lý vai trò": chỉ xem
		PermissionMatrix readOnly = matrix(false);
		assertEquals(PermissionMatrix.Lock.READ_ONLY, readOnly.lock("VT03", Permission.STOCK_VIEW));
		assertEquals(PermissionMatrix.Lock.ADMIN, readOnly.lock("VT01", Permission.STOCK_VIEW));
		assertEquals(PermissionMatrix.Lock.READ_ONLY, readOnly.lock("VT99", Permission.STOCK_VIEW));
	}

	@Test
	void selectAllSkipsLockedCellsAndTracksDirtyRoles() {
		PermissionMatrix matrix = matrix(true);
		List<Permission> inventory = PermissionMatrix.groups().stream()
				.filter(g -> g.group() == PermissionGroup.INVENTORY).findFirst().orElseThrow().permissions();
		assertEquals(PermissionMatrix.GroupState.NONE, matrix.state("VT03", inventory));
		int changed = matrix.setAll("VT03", inventory, true);
		assertEquals(3, changed);
		assertEquals(PermissionMatrix.GroupState.SOME, matrix.state("VT03", inventory));
		assertEquals(inventory.size() - 3, matrix.notHeld("VT03", inventory));
		assertEquals(EnumSet.of(Permission.STOCK_VIEW, Permission.TRANSFER_VIEW, Permission.STOCKTAKE_VIEW),
				matrix.added("VT03"));
		assertTrue(matrix.changed("VT03", Permission.STOCK_VIEW));
		assertTrue(matrix.isDirty("VT03"));
		assertEquals(List.of("VT03"), matrix.dirtyRoles().stream().map(RoleDto::roleId).toList());

		assertTrue(matrix.set("VT02", Permission.WRITE_OFF_VIEW, false));
		assertEquals(EnumSet.of(Permission.WRITE_OFF_VIEW), matrix.removed("VT02"));
		assertEquals(2, matrix.dirtyRoles().size());

		// Bỏ cả nhóm, lưu một vai trò giữ thay đổi của vai trò kia, bỏ hết
		assertEquals(3, matrix.setAll("VT03", inventory, false));
		assertFalse(matrix.isDirty("VT03"));
		matrix.setAll("VT03", inventory, true);
		matrix.saved(new RoleDto("VT02", "Vai trò VT02", null, false, Set.of(), 0));
		assertFalse(matrix.isDirty("VT02"));
		assertTrue(matrix.isDirty("VT03"));
		matrix.discardAll();
		assertFalse(matrix.isDirty());
		assertTrue(matrix.permissionsOf("VT03").isEmpty());
		matrix.remove("VT03");
		assertEquals(List.of("VT01", "VT02"), matrix.roles().stream().map(RoleDto::roleId).toList());
	}

	@Test
	void adminRoleCannotBeChangedEvenWithManage() {
		PermissionMatrix matrix = matrix(true);
		assertEquals(0, matrix.setAll("VT01", List.of(Permission.values()), true));
		assertFalse(matrix.set("VT01", Permission.STOCK_VIEW, true));
		assertFalse(matrix.isDirty());
	}
}
