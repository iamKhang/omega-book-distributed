package com.omegabook.server.access;

import static com.omegabook.common.enums.Permission.ACCESS_ASSIGN;
import static com.omegabook.common.enums.Permission.BILL_VIEW;
import static com.omegabook.common.enums.Permission.PAYABLE_PAY;
import static com.omegabook.common.enums.Permission.REFUND_PROCESS;
import static com.omegabook.common.enums.Permission.SALE_CREATE;
import static com.omegabook.common.enums.Permission.STOCKTAKE_BALANCE;
import static com.omegabook.common.enums.Permission.STOCKTAKE_COUNT;
import static com.omegabook.common.enums.Permission.STOCK_VIEW;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.access.AccessCalculator.Adjustment;
import com.omegabook.server.access.AccessCalculator.RoleGrant;

class AccessCalculatorTest {

	private static final String HOME = "ST001";
	private static final String OTHER = "ST002";
	private static final String THIRD = "ST003";
	private static final List<String> STORES = List.of(HOME, OTHER, THIRD);

	private static RoleGrant role(String storeId, Permission... permissions) {
		return new RoleGrant(Set.of(permissions), storeId, false);
	}

	/** Quyền gắn cửa hàng tại một cửa hàng (không gồm quyền toàn chuỗi). */
	private static Set<Permission> at(AccessDto access, String storeId) {
		return access.stores().getOrDefault(storeId, Set.of());
	}

	private static AccessDto compute(List<RoleGrant> roles, Adjustment... adjustments) {
		return AccessCalculator.compute(HOME, STORES, roles, List.of(adjustments));
	}

	@Test
	void storeRoleAppliesOnlyAtItsStoreAndChainRoleEverywhere() {
		AccessDto access = compute(List.of(role(HOME, SALE_CREATE, STOCK_VIEW), role(null, STOCK_VIEW, BILL_VIEW)));

		assertThat(access.admin()).isFalse();
		assertThat(access.chain()).containsExactly(BILL_VIEW);
		assertThat(at(access, HOME)).containsExactlyInAnyOrder(SALE_CREATE, STOCK_VIEW);
		assertThat(access.permissionsAt(HOME)).containsExactlyInAnyOrder(SALE_CREATE, STOCK_VIEW, BILL_VIEW);
		assertThat(at(access, OTHER)).containsExactly(STOCK_VIEW);
		assertThat(access.storesWith(STOCK_VIEW)).containsExactlyInAnyOrder(HOME, OTHER, THIRD);
		assertThat(access.storesWith(SALE_CREATE)).containsExactly(HOME);
	}

	@Test
	void chainPermissionInAStoreRoleIsHeldChainWide() {
		// Quyền toàn chuỗi nằm trong vai trò phân công tại một cửa hàng vẫn có hiệu lực toàn chuỗi.
		AccessDto access = compute(List.of(role(OTHER, BILL_VIEW)));

		assertThat(access.can(BILL_VIEW)).isTrue();
		assertThat(at(access, OTHER)).isEmpty();
	}

	@Test
	void homeScopedPermissionCountsOnlyAtTheHomeStore() {
		AccessDto access = compute(List.of(role(null, STOCKTAKE_COUNT, STOCKTAKE_BALANCE)));

		assertThat(access.canAt(STOCKTAKE_COUNT, HOME)).isTrue();
		assertThat(access.canAt(STOCKTAKE_COUNT, OTHER)).isFalse(); // đếm chỉ ở cửa hàng gốc
		assertThat(access.canAt(STOCKTAKE_BALANCE, OTHER)).isTrue(); // duyệt cân bằng được ở cửa hàng khác
		assertThat(access.can(STOCKTAKE_COUNT)).isTrue();

		AccessDto elsewhere = compute(List.of(role(OTHER, STOCKTAKE_COUNT)));
		assertThat(elsewhere.can(STOCKTAKE_COUNT)).isFalse(); // có quyền nhưng không ở cửa hàng gốc
		assertThat(elsewhere.canAnywhere(STOCKTAKE_COUNT)).isFalse();
	}

	@Test
	void grantsAddAndDeniesWin() {
		AccessDto access = compute(List.of(role(null, STOCK_VIEW, BILL_VIEW, REFUND_PROCESS)),
				new Adjustment(SALE_CREATE, HOME, true), new Adjustment(STOCK_VIEW, OTHER, false),
				new Adjustment(REFUND_PROCESS, null, false), new Adjustment(PAYABLE_PAY, null, true),
				// Vừa cộng vừa trừ cùng một chỗ: trừ thắng.
				new Adjustment(STOCKTAKE_BALANCE, THIRD, true), new Adjustment(STOCKTAKE_BALANCE, null, false));

		assertThat(at(access, HOME)).containsExactlyInAnyOrder(STOCK_VIEW, SALE_CREATE);
		assertThat(at(access, OTHER)).isEmpty();
		assertThat(at(access, THIRD)).containsExactly(STOCK_VIEW);
		assertThat(access.chain()).containsExactlyInAnyOrder(BILL_VIEW, PAYABLE_PAY);
	}

	@Test
	void chainPermissionOverrideAtAStoreIsIgnored() {
		AccessDto access = compute(List.of(role(null, BILL_VIEW)), new Adjustment(BILL_VIEW, OTHER, false),
				new Adjustment(REFUND_PROCESS, OTHER, true));

		assertThat(access.chain()).containsExactly(BILL_VIEW);
		assertThat(at(access, OTHER)).isEmpty();
	}

	@Test
	void adminHasEverythingOnlyWhenAssignedChainWideAndIgnoresDenies() {
		AccessDto admin = compute(List.of(new RoleGrant(Set.of(), null, true)), new Adjustment(SALE_CREATE, HOME, false));

		assertThat(admin.admin()).isTrue();
		assertThat(admin.canAt(SALE_CREATE, HOME)).isTrue();
		assertThat(admin.canAt(SALE_CREATE, OTHER)).isFalse(); // bán hàng vẫn chỉ ở cửa hàng gốc
		assertThat(admin.canAt(STOCKTAKE_BALANCE, THIRD)).isTrue();
		assertThat(admin.can(PAYABLE_PAY)).isTrue();

		AccessDto notAdmin = compute(List.of(new RoleGrant(EnumSet.allOf(Permission.class), OTHER, true)));
		assertThat(notAdmin.admin()).isFalse();
		assertThat(at(notAdmin, OTHER)).isEmpty();
		assertThat(notAdmin.chain()).isEmpty();
	}

	@Test
	void coversRequiresEveryPermissionAtEveryStore() {
		AccessDto manager = compute(List.of(role(HOME, SALE_CREATE, STOCK_VIEW, ACCESS_ASSIGN), role(null, STOCK_VIEW)));
		AccessDto staff = compute(List.of(role(HOME, SALE_CREATE, STOCK_VIEW)));
		AccessDto otherStoreStaff = AccessCalculator.compute(OTHER, STORES, List.of(role(OTHER, SALE_CREATE)), List.of());
		AccessDto accountant = compute(List.of(role(null, REFUND_PROCESS)));
		AccessDto admin = compute(List.of(new RoleGrant(Set.of(), null, true)));

		assertThat(AccessCalculator.covers(manager, staff, STORES)).isTrue();
		assertThat(AccessCalculator.covers(staff, manager, STORES)).isFalse();
		assertThat(AccessCalculator.covers(manager, otherStoreStaff, STORES)).isFalse();
		assertThat(AccessCalculator.covers(manager, accountant, STORES)).isFalse();
		assertThat(AccessCalculator.covers(admin, accountant, STORES)).isTrue();
		assertThat(AccessCalculator.covers(manager, admin, STORES)).isFalse();
	}

	@Test
	void holdsChecksAStoreOrEveryStoreIgnoringHomeLimit() {
		AccessDto manager = compute(List.of(role(HOME, ACCESS_ASSIGN, STOCKTAKE_COUNT), role(null, STOCK_VIEW)));

		assertThat(AccessCalculator.holdsAt(manager, ACCESS_ASSIGN, HOME)).isTrue();
		assertThat(AccessCalculator.holdsAt(manager, ACCESS_ASSIGN, OTHER)).isFalse();
		assertThat(AccessCalculator.holdsEverywhere(manager, ACCESS_ASSIGN, STORES)).isFalse();
		assertThat(AccessCalculator.holdsEverywhere(manager, STOCK_VIEW, STORES)).isTrue();
		assertThat(AccessCalculator.holdsAt(manager, STOCKTAKE_COUNT, HOME)).isTrue();
	}
}
