package com.omegabook.fx.screens.reports;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.client.menu.Feature;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.shell.Screens;
import com.omegabook.fx.testing.StubServer;

/** Sáu màn hình thống kê đã đăng ký vào khung chính; mở được khi có quyền xem thống kê ở ít nhất một cửa hàng. */
class ReportScreensTest {

	private static final List<Feature> REPORTS = List.of(Feature.SALES_REPORT, Feature.PRODUCT_REPORT,
			Feature.PROMOTION_REPORT, Feature.VOUCHER_REPORT, Feature.CUSTOMER_REPORT, Feature.EMPLOYEE_REPORT);

	@Test
	void reportsAreRegisteredAndNeedReportView() {
		for (Feature feature : REPORTS) {
			assertTrue(Screens.isBuilt(feature), feature + " đã có màn hình JavaFX");
			assertTrue(feature.allowedFor(StubServer.access(Permission.REPORT_VIEW)), feature.name());
			assertFalse(feature.allowedFor(StubServer.access(Permission.REPORT_PROFIT_VIEW)),
					"Chỉ quyền xem lợi nhuận thì không mở được " + feature);
			assertFalse(feature.allowedFor(StubServer.access(Permission.SALE_CREATE)), feature.name());
		}
	}
}
