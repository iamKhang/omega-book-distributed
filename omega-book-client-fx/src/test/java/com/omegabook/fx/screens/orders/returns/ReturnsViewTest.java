package com.omegabook.fx.screens.orders.returns;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static com.omegabook.fx.screens.catalog.CatalogStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrdersData;
import com.omegabook.fx.screens.orders.OrdersFx;
import com.omegabook.fx.screens.orders.OrdersFx.FakePicker;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.ToggleButton;

/** Quản lí đơn đổi trả với máy chủ giả: xác nhận, từ chối, người khác vừa xử lí, đơn cũ, quyền. */
class ReturnsViewTest {

	private final FxRobot robot = new FxRobot();
	private final Map<String, ReturnOrderDto> orders = new ConcurrentHashMap<>();
	private CatalogStub stub;
	private FakePicker picker;
	@TempDir
	Path temp;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		put(OrdersData.returnOrder("DT0003", ReturnType.EXCHANGE, ReturnStatus.PENDING, 0, 40_000, false));
		put(OrdersData.returnOrder("DT0002", ReturnType.REFUND, ReturnStatus.PENDING, 160_000, 0, false));
		put(OrdersData.returnOrder("DT0001", ReturnType.REFUND, ReturnStatus.PENDING, 90_000, 0, true));
		stub = new CatalogStub();
		stub.on("GET", "/api/returns", (r, p) -> json(CatalogData.page(list(),
				order -> r.param("status") == null || order.status().name().equals(r.param("status")), r.query())));
		stub.on("GET", "/api/returns/([^/]+)", (r, p) -> json(orders.get(p.group(1))));
		picker = new FakePicker(temp.resolve("x.xlsx"));
		OrderFiles.use(picker);
	}

	private void put(ReturnOrderDto order) {
		orders.put(order.returnOrderId(), order);
	}

	private List<ReturnOrderSummaryDto> list() {
		return orders.values().stream().sorted((a, b) -> b.returnOrderId().compareTo(a.returnOrderId()))
				.map(OrdersData::summary).toList();
	}

	private ReturnOrderDto decided(String id, ReturnStatus status) {
		ReturnOrderDto old = orders.get(id);
		ReturnOrderDto order = OrdersData.returnOrder(id, old.type(), status, old.refund(), old.amountDue(),
				old.legacy());
		put(order);
		return order;
	}

	@AfterEach
	void stop() {
		OrderFiles.use(null);
		stub.close();
		OrdersFx.closeDialogs();
	}

	private ReturnsView show(TestStage window, int row) {
		robot.targetWindow(window.stage());
		ReturnsView view = window.content();
		OrdersFx.waitLoaded(view);
		OrdersFx.open(view, row);
		Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("return-status").isPresent()
				&& OrdersFx.findNode("return-lines").isPresent());
		return view;
	}

	@Test
	void approvesExchangeCollectingDifferenceByAtm() {
		stub.install(Permission.RETURN_VIEW, Permission.RETURN_APPROVE);
		stub.on("POST", "/api/returns/(DT\\d+)/approve", (r, p) -> json(decided(p.group(1), ReturnStatus.APPROVED)));
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			show(window, 0); // DT0003: đổi sang hàng đắt hơn
			assertTrue(OrdersFx.text("return-headline").contains("40.000"));
			assertTrue(OrdersFx.exists("return-exchange"));
			OrdersFx.fire("action-xac-nhan");
			Fx.waitUntil("hộp thoại", () -> OrdersFx.findNode("approve-atm").isPresent());
			assertTrue(OrdersFx.hasText("Thu thêm 40.000 ₫ (Tiền mặt)"));
			Fx.run(() -> ((ToggleButton) OrdersFx.findNode("approve-atm").get()).fire());
			Fx.waitUntil("đổi cách trả", () -> OrdersFx.hasText("Thu thêm 40.000 ₫ (ATM)"));
			OrdersFx.fire("approve-ok");
			OrdersFx.waitToast("Đã xác nhận đơn DT0003");
			String body = stub.requests("POST", "/api/returns/DT0003/approve").get(0).text();
			assertTrue(body.contains("\"paymentMethod\":\"ATM\""), body);
			Fx.waitUntil("trạng thái mới", () -> "Đã xác nhận".equals(OrdersFx.text("return-status")));
			Fx.waitUntil("nút tắt", () -> OrdersFx.findNode("action-xac-nhan").map(n -> n.isDisabled()).orElse(false)
					&& OrdersFx.findNode("action-tu-choi").map(n -> n.isDisabled()).orElse(false));
		}
	}

	@Test
	void concurrentApprovalShowsErrorAndRefreshesStatus() {
		stub.install(Permission.RETURN_VIEW, Permission.RETURN_APPROVE);
		stub.on("POST", "/api/returns/(DT\\d+)/approve", (r, p) -> {
			decided(p.group(1), ReturnStatus.APPROVED); // quản lí khác vừa xác nhận
			return problem(409, "RETURN_ORDER_NOT_PENDING", "Đơn đổi trả đã được xử lí trước đó");
		});
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			show(window, 1); // DT0002: trả hàng, không có tiền thu thêm
			assertFalse(OrdersFx.exists("approve-cash"));
			OrdersFx.fire("action-xac-nhan");
			Fx.waitUntil("hộp thoại", () -> OrdersFx.findNode("approve-ok").isPresent());
			assertTrue(OrdersFx.hasText("cho kế toán hoàn tiền"));
			assertFalse(OrdersFx.exists("approve-cash"));
			OrdersFx.fire("approve-ok");
			OrdersFx.waitToast("Đơn đổi trả đã được xử lí trước đó");
			Fx.waitUntil("hiện trạng thái mới nhất", () -> "Đã xác nhận".equals(OrdersFx.text("return-status")));
			Fx.waitUntil("nút tắt", () -> OrdersFx.findNode("action-xac-nhan").map(n -> n.isDisabled()).orElse(false));
			assertEquals(1, stub.requests("POST", "/api/returns/.*").size());
		}
	}

	@Test
	void concurrentDecisionRefreshesDetailEvenWhenFilteredOut() {
		stub.install(Permission.RETURN_VIEW, Permission.RETURN_APPROVE);
		stub.on("POST", "/api/returns/(DT\\d+)/reject", (r, p) -> {
			decided(p.group(1), ReturnStatus.APPROVED);
			return problem(409, "RETURN_ORDER_NOT_PENDING", "Đơn đổi trả đã được xử lí trước đó");
		});
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			robot.targetWindow(window.stage());
			ReturnsView view = window.content();
			OrdersFx.waitLoaded(view);
			OrdersFx.choose(view.statusFilter(), "Đang chờ");
			Fx.waitUntil("lọc đang chờ", () -> stub.requests("GET", "/api/returns").stream()
					.anyMatch(r -> "PENDING".equals(r.param("status"))) && !view.loadingProperty().get());
			OrdersFx.open(view, 1);
			Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("return-lines").isPresent());
			OrdersFx.fire("action-tu-choi");
			OrdersFx.fireDialogButton("Từ chối đơn");
			OrdersFx.waitToast("Đơn đổi trả đã được xử lí trước đó");
			Fx.waitUntil("danh sách bỏ đơn đã xử lí", () -> !view.loadingProperty().get()
					&& view.table().getItems().size() == 2);
			Fx.waitUntil("chi tiết mới nhất", () -> "Đã xác nhận".equals(OrdersFx.text("return-status")));
		}
	}

	@Test
	void rejectsAfterConfirmationAndLegacyCanOnlyBeRejected() {
		stub.install(Permission.RETURN_VIEW, Permission.RETURN_APPROVE);
		stub.on("POST", "/api/returns/(DT\\d+)/reject", (r, p) -> json(decided(p.group(1), ReturnStatus.REJECTED)));
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			show(window, 2); // DT0001: đơn hệ thống cũ
			assertTrue(OrdersFx.hasText("Đơn hệ thống cũ thiếu thông tin"));
			Fx.waitUntil("chỉ từ chối được", () -> OrdersFx.findNode("action-xac-nhan").map(n -> n.isDisabled())
					.orElse(false) && OrdersFx.findNode("action-tu-choi").map(n -> !n.isDisabled()).orElse(false));
			OrdersFx.fire("action-tu-choi");
			OrdersFx.fireDialogButton("Quay lại");
			Fx.sleep(200);
			assertTrue(stub.requests("POST", "/api/returns/.*").isEmpty());
			OrdersFx.fire("action-tu-choi");
			OrdersFx.fireDialogButton("Từ chối đơn");
			OrdersFx.waitToast("Đã từ chối đơn DT0001");
			Fx.waitUntil("đã từ chối", () -> "Đã từ chối".equals(OrdersFx.text("return-status")));
		}
	}

	@Test
	void cashSessionErrorExplainsWhereToOpenShift() {
		stub.install(Permission.RETURN_VIEW, Permission.RETURN_APPROVE);
		stub.on("POST", "/api/returns/(DT\\d+)/approve",
				(r, p) -> problem(409, "CASH_SESSION_REQUIRED", "Quầy chưa mở ca"));
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			show(window, 0);
			OrdersFx.fire("action-xac-nhan");
			OrdersFx.fire("approve-ok");
			OrdersFx.waitToast("Quầy chưa mở ca" + ReturnsView.CASH_HINT);
			Fx.waitUntil("vẫn chờ", () -> "Đang chờ".equals(OrdersFx.text("return-status"))
					&& OrdersFx.findNode("action-xac-nhan").map(n -> !n.isDisabled()).orElse(false));
		}
	}

	@Test
	void accountantOnlyViewsAndPrints() {
		stub.install(Permission.RETURN_VIEW);
		try (TestStage window = TestStage.show(ReturnsView::new)) {
			ReturnsView view = show(window, 1);
			assertFalse(OrdersFx.exists("action-xac-nhan"));
			assertFalse(OrdersFx.exists("action-tu-choi"));
			assertTrue(OrdersFx.hasText("TRAN THI BINH - 0123456789 - Vietcombank"));
			OrdersFx.fire("action-in-phieu");
			OrdersFx.waitToast("Đã lưu phiếu tại");
			assertEquals("DT0002.pdf", picker.opened.get(0).getFileName().toString());
			Fx.run(() -> view.searchField().setText("0901234567"));
			Fx.waitUntil("tìm", () -> stub.requests("GET", "/api/returns").stream()
					.anyMatch(r -> "0901234567".equals(r.param("q"))));
		}
	}
}
