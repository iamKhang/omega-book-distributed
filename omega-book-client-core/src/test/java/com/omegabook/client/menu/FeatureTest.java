package com.omegabook.client.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;

class FeatureTest {

	private static AccessDto access(Set<Permission> chain, Map<String, Set<Permission>> stores) {
		return new AccessDto(false, "ST001", chain, stores);
	}

	@Test
	void keepsTheSwingMenuPositions() {
		assertEquals(Feature.SALES, Feature.at(0, 0).orElseThrow());
		assertEquals(Feature.VOUCHERS, Feature.at(5, 2).orElseThrow());
		assertEquals(Feature.REGISTERS, Feature.at(10, 4).orElseThrow());
		assertEquals(Feature.BRANDS, Feature.at(11, 2).orElseThrow());
		assertTrue(Feature.at(12, 0).isEmpty(), "Đăng xuất không phải chức năng");
		assertEquals(List.of(Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT), Feature.VOUCHERS.anyOf());
		for (int i = 1; i <= 6; i++) {
			assertEquals(List.of(Permission.REPORT_VIEW), Feature.at(9, i).orElseThrow().anyOf());
		}
	}

	@Test
	void sidebarListsEveryFeatureOnceGroupedByArea() {
		assertEquals(EnumSet.allOf(Feature.class), EnumSet.copyOf(Feature.sidebarOrder()));
		assertEquals(Feature.values().length, Feature.sidebarOrder().size());
		int total = 0;
		for (Area area : Area.values()) {
			List<Feature> features = Feature.of(area);
			assertFalse(features.isEmpty(), area.name());
			features.forEach(feature -> assertEquals(area, feature.area()));
			total += features.size();
		}
		assertEquals(Feature.values().length, total);
		assertEquals("Thống kê · Khách hàng", Feature.CUSTOMER_REPORT.fullTitle());
	}

	@Test
	void anyOfThePermissionsAnywhereOpensTheFeature() {
		AccessDto cashier = access(Set.of(), Map.of("ST001", Set.of(Permission.SALE_CREATE)));
		assertTrue(Feature.SALES.allowedFor(cashier));
		assertTrue(Feature.PRODUCTS.allowedFor(cashier), "Danh mục sản phẩm ai cũng xem được");
		assertFalse(Feature.SALES_REPORT.allowedFor(cashier));
		assertFalse(Feature.VOUCHERS.allowedFor(cashier));

		AccessDto voucherClerk = access(Set.of(), Map.of("ST002", Set.of(Permission.VOUCHER_EXPORT)));
		assertTrue(Feature.VOUCHERS.allowedFor(voucherClerk), "Quyền ở cửa hàng khác cũng mở được màn hình");
		assertFalse(Feature.SALES.allowedFor(voucherClerk), "Bán hàng chỉ tính ở cửa hàng gốc");

		AccessDto accountant = access(Set.of(Permission.BILL_VIEW), Map.of());
		assertEquals(Feature.BILLS, Feature.firstAllowed(feature -> feature.allowedFor(accountant)));
		assertEquals(Feature.SALES, Feature.firstAllowed(feature -> feature.allowedFor(cashier)));
		assertEquals(Feature.PRODUCTS, Feature.firstAllowed(feature -> false));
		assertFalse(Feature.SALES.allowedFor(AccessDto.none()));
	}

	@Test
	void systemAdministrationNeedsItsOwnPermissionsAndIsNotOnTheSwingMenu() {
		AccessDto settingsOnly = access(Set.of(Permission.SYSTEM_SETTINGS), Map.of());
		assertTrue(Feature.SYSTEM_SETTINGS.allowedFor(settingsOnly));
		assertTrue(Feature.COMPANY_INFO.allowedFor(settingsOnly));
		assertFalse(Feature.STORES.allowedFor(settingsOnly));
		assertTrue(Feature.STORES.allowedFor(access(Set.of(Permission.STORE_MANAGE), Map.of())));
		assertFalse(Feature.CLIENT_RELEASES.allowedFor(settingsOnly));
		assertTrue(Feature.CLIENT_RELEASES.allowedFor(access(Set.of(Permission.CLIENT_RELEASE_MANAGE), Map.of())));
		assertEquals(List.of(Feature.STORES, Feature.SYSTEM_SETTINGS, Feature.COMPANY_INFO, Feature.CLIENT_RELEASES),
				Feature.of(Area.SYSTEM));
		for (Feature feature : Feature.of(Area.SYSTEM)) {
			assertFalse(feature.inSwingMenu(), feature.name());
		}
		assertEquals(Feature.PRODUCTS, Feature.firstAllowed(feature -> feature.area() == Area.SYSTEM),
				"Client Swing không mở màn hình mà nó không có");
	}
}
