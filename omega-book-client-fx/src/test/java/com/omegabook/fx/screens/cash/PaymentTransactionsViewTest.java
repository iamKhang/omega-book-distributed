package com.omegabook.fx.screens.cash;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.page;
import static com.omegabook.fx.screens.inventory.StockUi.waitLoaded;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.payment.GatewayRefundDto;
import com.omegabook.common.dto.payment.PaymentEventDto;
import com.omegabook.common.dto.payment.PaymentTransactionDetailDto;
import com.omegabook.common.dto.payment.PaymentTransactionDto;
import com.omegabook.common.enums.GatewayRefundStatus;
import com.omegabook.common.enums.PaymentAttemptStatus;
import com.omegabook.common.enums.PaymentIssue;
import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.StubServer;
import com.omegabook.fx.testing.TestStage;

import javafx.scene.control.TableRow;

/** Đối soát thanh toán PayOS / MoMo với máy chủ giả: lọc, tô dòng lệch, đánh dấu đã xử lí, hoàn qua MoMo, quyền. */
class PaymentTransactionsViewTest {

	private static final LocalDateTime AT = LocalDateTime.of(2026, 12, 22, 10, 0);
	private final StockUi ui = new StockUi();
	private InventoryStub stub;
	private final Map<String, PaymentTransactionDetailDto> rows = new ConcurrentHashMap<>();

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	static PaymentTransactionDto tx(String id, PaymentProvider provider, PaymentAttemptStatus status, double amount,
			Double paid, String orderId, PaymentIssue issue, String resolvedNote, double refunded) {
		return new PaymentTransactionDto(id, provider, status, amount, paid, "OB" + id, paid == null ? null : "FT" + id,
				"CH01", "Omega Quận 1", "Q01", "NV0001", "Nguyễn Văn An", AT, AT.plusMinutes(10),
				paid == null ? null : AT.plusMinutes(2), orderId, null, issue,
				issue == null ? null : "Khách trả " + (paid == null ? 0 : paid.longValue()),
				resolvedNote == null ? null : AT.plusHours(1), resolvedNote == null ? null : "Trần Quản Lí",
				resolvedNote, null, null, "NGUYEN VAN KHACH", refunded, provider == PaymentProvider.MOMO);
	}

	private static PaymentTransactionDetailDto detail(PaymentTransactionDto t, List<GatewayRefundDto> refunds) {
		return new PaymentTransactionDetailDto(t, List.of(new PaymentEventDto(1L, AT, "CREATE", "OK", 200, "00",
				"Tạo mã", "Nguyễn Văn An", null), new PaymentEventDto(2L, AT.plusMinutes(2), "WEBHOOK", "PAID", 200,
						"00", "Cổng báo đã nhận tiền", null, null)),
				refunds);
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stub.on("GET", "/api/stores", (r, p) -> json(List.of(new StoreDto("CH01", "Omega Quận 1", "1 Lê Lợi"))));
		rows.put("TT01", detail(tx("TT01", PaymentProvider.PAYOS, PaymentAttemptStatus.PAID, 40000, 40000.0,
				"HD0001", null, null, 0), List.of()));
		rows.put("TT02", detail(tx("TT02", PaymentProvider.PAYOS, PaymentAttemptStatus.PAID, 40000, 30000.0, null,
				PaymentIssue.AMOUNT_MISMATCH, null, 0), List.of()));
		rows.put("TT03", detail(tx("TT03", PaymentProvider.MOMO, PaymentAttemptStatus.PAID, 20000, 20000.0, null,
				PaymentIssue.LATE_PAYMENT, null, 0), List.of()));
		stub.on("GET", "/api/payment-transactions", (r, p) -> json(page(rows.values().stream()
				.map(PaymentTransactionDetailDto::transaction)
				.filter(t -> !"true".equals(r.param("issuesOnly")) || t.needsAttention())
				.filter(t -> r.param("provider") == null || t.provider().name().equals(r.param("provider")))
				.sorted((a, b) -> a.attemptId().compareTo(b.attemptId())).toList(), r)));
		stub.on("GET", "/api/payment-transactions/(TT\\d+)", (r, p) -> json(rows.get(p.group(1))));
	}

	@AfterEach
	void stop() {
		stub.close();
		StockUi.closeOwnedWindows();
	}

	@Test
	void featureNeedsReconcilePermission() {
		assertFalse(Feature.PAYMENT_TRANSACTIONS.allowedFor(StubServer.access(Permission.SALE_CREATE,
				Permission.CASH_VIEW)));
		assertTrue(Feature.PAYMENT_TRANSACTIONS.allowedFor(StubServer.access(Permission.PAYMENT_RECONCILE)));
		assertTrue(Feature.sidebarOrder().contains(Feature.PAYMENT_TRANSACTIONS));
	}

	@Test
	void mismatchesHighlightedResolveAndRefund() {
		stub.install(Permission.PAYMENT_RECONCILE);
		stub.on("POST", "/api/payment-transactions/TT02/resolve", (r, p) -> {
			PaymentTransactionDto t = rows.get("TT02").transaction();
			rows.put("TT02", detail(tx("TT02", t.provider(), t.status(), t.amount(), t.paidAmount(), null, t.issue(),
					"Đã trả lại khách", 0), List.of()));
			return json(rows.get("TT02"));
		});
		stub.on("POST", "/api/payment-transactions/TT03/gateway-refund", (r, p) -> {
			PaymentTransactionDto t = rows.get("TT03").transaction();
			rows.put("TT03", detail(tx("TT03", t.provider(), t.status(), t.amount(), t.paidAmount(), null, t.issue(),
					"Hoàn qua cổng", 20000), List.of(new GatewayRefundDto(1L, "TT03", null, PaymentProvider.MOMO,
							20000, GatewayRefundStatus.SUCCEEDED, "R1", "Thành công", AT, AT, "Trần Quản Lí"))));
			return json(rows.get("TT03"));
		});
		try (TestStage window = TestStage.show(PaymentTransactionsView::new)) {
			ui.robot().targetWindow(window.stage());
			PaymentTransactionsView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("đủ dòng", () -> view.table().getItems().size() == 3);
			Fx.waitUntil("cột vấn đề", () -> StockUi.hasText(view.table(), "Sai số tiền")
					&& StockUi.hasText(view.table(), "Tiền tới sau khi mã đã huỷ hoặc hết hạn"));
			Fx.waitUntil("tô dòng lệch", () -> view.table().lookupAll(".table-row-cell").stream()
					.filter(n -> n instanceof TableRow<?> row && row.getItem() != null
							&& n.getPseudoClassStates().stream().anyMatch(c -> c.getPseudoClassName().equals("attention")))
					.count() == 2);

			ui.chip("filter-van-de", "Cần xử lí");
			Fx.waitUntil("chỉ dòng lệch", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);
			assertTrue(stub.requests("GET", "/api/payment-transactions").stream()
					.anyMatch(r -> "true".equals(r.param("issuesOnly"))));
			ui.chip("filter-cong", "MoMo");
			Fx.waitUntil("chỉ MoMo", () -> !view.loadingProperty().get() && view.table().getItems().size() == 1);
			assertTrue(stub.requests("GET", "/api/payment-transactions").stream()
					.anyMatch(r -> "MOMO".equals(r.param("provider"))));
			ui.chip("filter-cong", "Tất cả");
			Fx.waitUntil("lại hai dòng", () -> !view.loadingProperty().get() && view.table().getItems().size() == 2);

			// Sai số tiền: không có nút hoàn qua MoMo (PayOS), đánh dấu đã xử lí cần ghi chú
			ui.open(view, t -> t.attemptId().equals("TT02"));
			Fx.waitUntil("chi tiết TT02", () -> "Giao dịch TT02".equals(ui.text("#doc-id")));
			Fx.waitUntil("nhật kí", () -> StockUi.hasText(ui.table("#payment-events"), "Cổng báo đã nhận tiền"));
			assertTrue(Fx.call(() -> StockUi.hasText((javafx.scene.Parent) ui.find("#payment-issue"), "Sai số tiền")));
			assertFalse(ui.present("#action-hoan-qua-momo"));
			ui.click("#action-danh-dau-da-xu-li");
			ui.waitFor("#payment-note");
			ui.click("#form-ok");
			Fx.waitUntil("ghi chú bắt buộc", () -> ui.dialogText("Vui lòng nhập ghi chú"));
			ui.type("#payment-note", "Đã trả lại khách");
			ui.click("#form-ok");
			waitToast("Đã đánh dấu đã xử lí giao dịch TT02");
			assertTrue(stub.requests("POST", "/api/payment-transactions/TT02/resolve").get(0).text()
					.contains("Đã trả lại khách"));
			Fx.waitUntil("hết vấn đề", () -> ui.find("#action-danh-dau-da-xu-li").isDisabled());

			// MoMo tới muộn: hoàn qua MoMo
			ui.open(view, t -> t.attemptId().equals("TT03"));
			Fx.waitUntil("chi tiết TT03", () -> "Giao dịch TT03".equals(ui.text("#doc-id")));
			ui.click("#action-hoan-qua-momo");
			ui.waitFor("#payment-note");
			ui.type("#payment-note", "Khách trả sau khi huỷ");
			ui.click("#form-ok");
			waitToast("Đã gửi lệnh hoàn cho giao dịch TT03");
			Fx.waitUntil("bảng hoàn tiền", () -> ui.present("#payment-refunds"));
			assertEquals(1, stub.requests("POST", "/api/payment-transactions/TT03/gateway-refund").size());
		}
	}
}
