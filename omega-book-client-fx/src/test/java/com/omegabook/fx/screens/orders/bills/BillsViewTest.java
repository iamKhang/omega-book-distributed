package com.omegabook.fx.screens.orders.bills;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrdersData;
import com.omegabook.fx.screens.orders.OrdersFx;
import com.omegabook.fx.screens.orders.OrdersFx.FakePicker;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

/** Quản lí đơn bán với máy chủ giả: lọc, chia trang, chi tiết, in lại, xuất Excel, quyền. */
class BillsViewTest {

	private final FxRobot robot = new FxRobot();
	private final List<BillSummaryDto> bills = OrdersData.bills(60);
	private CatalogStub stub;
	@TempDir
	Path temp;
	private FakePicker picker;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new CatalogStub();
		stub.on("GET", "/api/bills", (r, p) -> json(CatalogData.page(bills, bill -> matches(bill, r.query()),
				r.query())));
		stub.on("GET", "/api/bills/([^/]+)", (r, p) -> json(OrdersData.bill(p.group(1))));
		picker = new FakePicker(temp.resolve("hoa-don.xlsx"));
		OrderFiles.use(picker);
	}

	private static boolean matches(BillSummaryDto bill, Map<String, String> query) {
		String orderId = query.get("orderId");
		String minTotal = query.get("minTotal");
		return (orderId == null || bill.orderId().startsWith(orderId))
				&& (minTotal == null || bill.totalDue() >= Double.parseDouble(minTotal));
	}

	@AfterEach
	void stop() {
		OrderFiles.use(null);
		stub.close();
		OrdersFx.closeDialogs();
	}

	@Test
	void searchesFiltersAndPages() {
		stub.install(Permission.BILL_VIEW);
		try (TestStage window = TestStage.show(BillsView::new)) {
			robot.targetWindow(window.stage());
			BillsView view = window.content();
			OrdersFx.waitLoaded(view);
			assertEquals(50, Fx.call(() -> view.table().getItems().size()));
			assertTrue(Fx.call(() -> view.pageInfo().getText()).contains("trên 60"));
			OrdersFx.fire("list-next");
			Fx.waitUntil("trang 2", () -> !view.loadingProperty().get() && view.table().getItems().size() == 10);
			assertTrue(stub.requests("GET", "/api/bills").stream().anyMatch(r -> "1".equals(r.param("page"))));

			OrdersFx.choose(view.priceFilter(), "Từ 100.000đ đến dưới 500.000đ");
			Fx.waitUntil("lọc theo tiền", () -> stub.requests("GET", "/api/bills").stream()
					.anyMatch(r -> r.param("minTotal") != null && Double.parseDouble(r.param("minTotal")) == 100_000
							&& Double.parseDouble(r.param("maxTotal")) == 500_000
							&& "0".equals(r.param("page"))));
			Fx.run(() -> view.customerFilter().field().setText("0901234567"));
			Fx.waitUntil("lọc theo khách", () -> stub.requests("GET", "/api/bills").stream()
					.anyMatch(r -> "0901234567".equals(r.param("customer"))));
			Fx.run(() -> view.searchField().setText("HD001"));
			Fx.waitUntil("tìm theo mã", () -> !view.loadingProperty().get() && view.table().getItems().size() == 10);
			assertTrue(stub.requests("GET", "/api/bills").stream().anyMatch(r -> "HD001".equals(r.param("orderId"))
					&& "0901234567".equals(r.param("customer"))));
		}
	}

	@Test
	void detailShowsBillAndReprintsPdf() throws Exception {
		stub.install(Permission.BILL_VIEW);
		try (TestStage window = TestStage.show(BillsView::new)) {
			robot.targetWindow(window.stage());
			BillsView view = window.content();
			OrdersFx.waitLoaded(view);
			OrdersFx.open(view, 0);
			Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("bill-lines").isPresent());
			assertTrue(OrdersFx.text("bill-total").contains("182.000"));
			assertTrue(OrdersFx.hasText("VC-ABCD-EFGH (-"));
			assertTrue(OrdersFx.hasText("Giảm 20% bút - không đổi trả"));
			assertTrue(OrdersFx.hasText("+1.820"));
			// không có quyền lập đơn đổi trả: không có nút
			assertFalse(OrdersFx.exists("action-tao-doi-tra"));
			OrdersFx.fire("action-in-lai-hoa-don");
			OrdersFx.waitToast("Đã lưu hóa đơn tại");
			assertEquals(1, picker.opened.size());
			Path pdf = picker.opened.get(0);
			assertTrue(pdf.getFileName().toString().equals("HD0001.pdf"));
			assertTrue(Files.size(pdf) > 0);
		}
	}

	@Test
	void exportsAllMatchingBillsAndOffersReturn() throws Exception {
		stub.install(Permission.BILL_VIEW, Permission.RETURN_CREATE);
		try (TestStage window = TestStage.show(BillsView::new)) {
			robot.targetWindow(window.stage());
			BillsView view = window.content();
			OrdersFx.waitLoaded(view);
			OrdersFx.fire("action-xuat-excel");
			OrdersFx.waitToast("Đã xuất 60 hóa đơn ra hoa-don.xlsx");
			assertTrue(Files.size(temp.resolve("hoa-don.xlsx")) > 0);
			assertTrue(stub.requests("GET", "/api/bills").stream().anyMatch(r -> "200".equals(r.param("size"))));

			Fx.run(() -> view.searchField().setText("HDX"));
			Fx.waitUntil("không có kết quả", () -> !view.loadingProperty().get() && view.table().getItems().isEmpty());
			OrdersFx.fire("action-xuat-excel");
			OrdersFx.waitToast("Không có hóa đơn nào khớp điều kiện lọc");

			Fx.run(() -> view.searchField().setText(""));
			OrdersFx.waitLoaded(view);
			OrdersFx.open(view, 0);
			Fx.waitUntil("nút tạo đổi trả", () -> OrdersFx.findNode("action-tao-doi-tra").isPresent()
					&& OrdersFx.findNode("bill-lines").isPresent());
			OrdersFx.fire("action-tao-doi-tra");
			// không nằm trong cửa sổ chính: chỉ báo mở từ thanh bên
			OrdersFx.waitToast("Mở \"");
		}
	}
}
