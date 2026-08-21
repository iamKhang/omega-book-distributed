package com.omegabook.fx.screens.orders.refunds;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static com.omegabook.fx.screens.catalog.CatalogStub.problem;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.testfx.api.FxRobot;

import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.screens.orders.OrderFiles;
import com.omegabook.fx.screens.orders.OrdersData;
import com.omegabook.fx.screens.orders.OrdersFx;
import com.omegabook.fx.screens.orders.OrdersFx.FakePicker;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.TextInputControl;

/** Hoàn tiền với máy chủ giả: quá hạn, ghi nhận chuyển khoản, người khác đã hoàn, xuất Excel, quyền. */
class RefundsViewTest {

	private final FxRobot robot = new FxRobot();
	private final List<RefundDto> refunds = new CopyOnWriteArrayList<>();
	private CatalogStub stub;
	@TempDir
	Path temp;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		refunds.add(OrdersData.refund("DT0001", true, RefundStatus.PENDING));
		refunds.add(OrdersData.refund("DT0002", false, RefundStatus.PENDING));
		refunds.add(OrdersData.refund("DT0003", false, RefundStatus.PENDING));
		refunds.add(OrdersData.refund("DT0009", false, RefundStatus.REFUNDED));
		stub = new CatalogStub();
		stub.on("GET", "/api/refunds", (r, p) -> json(CatalogData.page(refunds,
				refund -> refund.status().name().equals(r.param("status")), r.query())));
		OrderFiles.use(new FakePicker(temp.resolve("hoan-tien.xlsx")));
	}

	@AfterEach
	void stop() {
		OrderFiles.use(null);
		stub.close();
		OrdersFx.closeDialogs();
	}

	@Test
	void showsOverdueAndRecordsTransfer() {
		stub.install(Permission.REFUND_PROCESS);
		stub.on("POST", "/api/refunds/(DT\\d+)/complete", (r, p) -> {
			RefundDto done = replace(p.group(1), RefundStatus.REFUNDED);
			return json(done);
		});
		try (TestStage window = TestStage.show(RefundsView::new)) {
			robot.targetWindow(window.stage());
			RefundsView view = window.content();
			OrdersFx.waitLoaded(view);
			assertEquals(3, Fx.call(() -> view.table().getItems().size()));
			assertEquals("PENDING", stub.requests("GET", "/api/refunds").get(0).param("status"));
			Fx.waitUntil("tóm tắt", () -> "3 khoản chờ hoàn, 1 khoản quá hạn trong trang"
					.equals(OrdersFx.text("refund-summary")));
			Fx.waitUntil("tô quá hạn", () -> OrdersFx.hasText("· Quá hạn"));

			OrdersFx.open(view, 0);
			Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("refund-account-number").isPresent());
			assertTrue(OrdersFx.hasText("(đã quá hạn)"));
			assertTrue(OrdersFx.exists("refund-account-number-copy"));

			OrdersFx.fire("action-da-chuyen-khoan");
			OrdersFx.fire("form-ok");
			Fx.waitUntil("báo thiếu mã", () -> OrdersFx.hasText("Vui lòng nhập mã giao dịch chuyển khoản"));
			assertTrue(stub.requests("POST", "/api/refunds/.*").isEmpty());
			Fx.run(() -> ((TextInputControl) OrdersFx.findNode("refund-reference").get()).setText(" FT26121 "));
			OrdersFx.fire("form-ok");
			OrdersFx.waitToast("Đã ghi nhận hoàn tiền cho đơn DT0001");
			assertTrue(stub.requests("POST", "/api/refunds/DT0001/complete").get(0).text().contains("FT26121\""));
			Fx.waitUntil("đã hoàn", () -> "Đã hoàn tiền".equals(OrdersFx.text("refund-status")));
			Fx.waitUntil("danh sách bỏ khoản đã hoàn", () -> !view.loadingProperty().get()
					&& view.table().getItems().size() == 2);
			Fx.waitUntil("nút tắt", () -> OrdersFx.findNode("action-da-chuyen-khoan").map(n -> n.isDisabled())
					.orElse(false));
		}
	}

	@Test
	void someoneElseAlreadyRefundedReloadsList() {
		stub.install(Permission.REFUND_PROCESS);
		AtomicBoolean called = new AtomicBoolean();
		stub.on("POST", "/api/refunds/(DT\\d+)/complete", (r, p) -> {
			called.set(true);
			replace(p.group(1), RefundStatus.REFUNDED);
			return problem(409, "REFUND_NOT_PENDING", "Khoản hoàn tiền đã được xử lí trước đó");
		});
		try (TestStage window = TestStage.show(RefundsView::new)) {
			robot.targetWindow(window.stage());
			RefundsView view = window.content();
			OrdersFx.waitLoaded(view);
			OrdersFx.open(view, 1);
			Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("refund-account-number").isPresent());
			OrdersFx.fire("action-da-chuyen-khoan");
			Fx.waitUntil("biểu mẫu", () -> OrdersFx.findNode("refund-reference").isPresent());
			Fx.run(() -> ((TextInputControl) OrdersFx.findNode("refund-reference").get()).setText("FT1"));
			OrdersFx.fire("form-ok");
			Fx.waitUntil("báo lỗi", () -> OrdersFx.hasText("Khoản hoàn tiền đã được xử lí trước đó"));
			assertTrue(called.get());
			Fx.waitUntil("tải lại danh sách", () -> !view.loadingProperty().get()
					&& view.table().getItems().size() == 2);
			// chi tiết đang mở đã cũ: đóng lại
			Fx.waitUntil("đóng chi tiết cũ", () -> OrdersFx.findNode("refund-account-number").isEmpty());
			OrdersFx.fireDialogButton("Đóng");
		}
	}

	@Test
	void accountantlessUserCannotRecordAndExportsAllPages() throws Exception {
		stub.install();
		for (int i = 10; i < 260; i++) {
			refunds.add(OrdersData.refund("DT" + i, false, RefundStatus.REFUNDED));
		}
		try (TestStage window = TestStage.show(RefundsView::new)) {
			robot.targetWindow(window.stage());
			RefundsView view = window.content();
			OrdersFx.waitLoaded(view);
			OrdersFx.choose(view.statusFilter(), "Đã hoàn tiền");
			Fx.waitUntil("đã hoàn", () -> !view.loadingProperty().get() && view.table().getItems().size() == 50
					&& view.table().getItems().get(0).status() == RefundStatus.REFUNDED);
			Fx.waitUntil("tóm tắt", () -> "251 khoản đã hoàn".equals(OrdersFx.text("refund-summary")));
			OrdersFx.open(view, 0);
			Fx.waitUntil("chi tiết", () -> OrdersFx.findNode("refund-status").isPresent());
			assertFalse(OrdersFx.exists("action-da-chuyen-khoan"));
			assertTrue(OrdersFx.hasText("FT2612"));
			OrdersFx.fire("action-sao-chep-so-tai-khoan");
			OrdersFx.waitToast("Đã sao chép số tài khoản 0123456789");
			OrdersFx.fire("action-xuat-excel");
			OrdersFx.waitToast("Đã xuất 251 khoản ra hoan-tien.xlsx");
			assertTrue(Files.size(temp.resolve("hoan-tien.xlsx")) > 0);
			assertTrue(stub.requests("GET", "/api/refunds").stream()
					.anyMatch(r -> "REFUNDED".equals(r.param("status")) && "1".equals(r.param("page"))
							&& "200".equals(r.param("size"))));
		}
	}

	private RefundDto replace(String id, RefundStatus status) {
		List<RefundDto> copy = new ArrayList<>(refunds);
		for (int i = 0; i < copy.size(); i++) {
			RefundDto old = copy.get(i);
			if (old.returnOrderId().equals(id)) {
				RefundDto done = new RefundDto(old.returnOrderId(), old.orderId(), old.customerName(),
						old.customerPhone(), old.amount(), old.bankAccount(), old.approvedAt(), old.dueAt(), false,
						status, OrdersData.NOW, "Phạm Kế Toán", "FT26121");
				refunds.set(i, done);
				return done;
			}
		}
		throw new IllegalArgumentException(id);
	}
}
