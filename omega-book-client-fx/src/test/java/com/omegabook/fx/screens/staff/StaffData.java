package com.omegabook.fx.screens.staff;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.dto.staff.LoginSessionDto;
import com.omegabook.common.dto.staff.PermissionOverrideDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SessionEndReason;

/** Dữ liệu mẫu cho test Nhân viên, Vai trò, Phiên đăng nhập (NV0001 là người đang đăng nhập). */
final class StaffData {

	static final List<StoreDto> STORES = List.of(new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi"),
			new StoreDto("CH02", "Omega Thủ Đức", "2 Võ Văn Ngân"));
	static final RoleDto ADMIN = new RoleDto("VT01", "Quản trị hệ thống", "Mọi quyền", true, Set.of(), 1);
	static final RoleDto CASHIER = new RoleDto("VT02", "Thu ngân", "Bán hàng tại quầy", false,
			EnumSet.of(Permission.SALE_CREATE, Permission.CASH_VIEW), 3);
	static final RoleDto EMPTY = new RoleDto("VT03", "Kế toán", null, false, EnumSet.noneOf(Permission.class), 0);

	private StaffData() {
	}

	static EmployeeSummaryDto summary(String id, String name, boolean active, String... roles) {
		return new EmployeeSummaryDto(id, name, "Thu ngân", "0901234567", "CH01", "Omega Quận 1", active,
				List.of(roles));
	}

	static List<EmployeeSummaryDto> employees() {
		return List.of(summary("NV0001", "Nguyễn Văn An", true, "Quản lý"),
				summary("NV0002", "Trần Thị Bình", true, "Thu ngân"), summary("NV0003", "Lê Văn Cường", false));
	}

	static EmployeeDetailDto detail(String id, String name, boolean active) {
		return new EmployeeDetailDto(id, name, "Thu ngân", false, LocalDate.of(2000, 5, 20), "0901234567",
				"079200012345", "12 Nguyễn Huệ", "CH01", "Omega Quận 1", active);
	}

	static EmployeeAccessDto access(String id, String name) {
		AccessDto effective = new AccessDto(false, "CH01", Set.of(),
				Map.of("CH01", EnumSet.of(Permission.SALE_CREATE, Permission.CASH_VIEW, Permission.STOCK_VIEW)));
		return new EmployeeAccessDto(id, name, "CH01",
				List.of(new RoleAssignmentDto("VT02", "Thu ngân", "CH01", "Omega Quận 1")),
				List.of(new PermissionOverrideDto(Permission.STOCK_VIEW, "CH01", "Omega Quận 1", true)), effective);
	}

	static List<AccessAuditDto> audit() {
		LocalDateTime t = LocalDateTime.of(2026, 12, 10, 9, 0);
		return List.of(
				new AccessAuditDto(2, t.plusHours(1), "NV0001", "Nguyễn Văn An", AccessAuditAction.ACCESS_CHANGED,
						"NV0002", "Trần Thị Bình", null, null, "Thêm vai trò Thu ngân tại Omega Quận 1"),
				new AccessAuditDto(1, t, null, null, AccessAuditAction.BOOTSTRAP_ADMIN, "NV0001", "Nguyễn Văn An",
						"VT01", "Quản trị hệ thống", "Gán Quản trị lần đầu"));
	}

	static List<LoginSessionDto> sessions() {
		LocalDateTime t = LocalDateTime.of(2026, 12, 14, 8, 0);
		return List.of(
				new LoginSessionDto("PH03", "NV0001", "Nguyễn Văn An", "CH01", "Omega Quận 1", t.plusHours(2), null,
						"10.0.0.1", null, null, true),
				new LoginSessionDto("PH02", "NV0002", "Trần Thị Bình", "CH01", "Omega Quận 1", t.plusHours(1), null,
						"10.0.0.2", null, null, false),
				new LoginSessionDto("PH01", "NV0003", "Lê Văn Cường", "CH01", "Omega Quận 1", t, t.plusHours(1),
						"10.0.0.3", SessionEndReason.ENDED_BY_MANAGER, "Nguyễn Văn An", false));
	}
}
