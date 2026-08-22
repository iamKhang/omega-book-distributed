package com.omegabook.fx.screens.purchasing;

import static com.omegabook.fx.screens.inventory.InventoryStub.json;
import static com.omegabook.fx.screens.inventory.InventoryStub.page;
import static com.omegabook.fx.screens.inventory.InventoryStub.problem;
import static com.omegabook.fx.screens.inventory.StockUi.waitLoaded;
import static com.omegabook.fx.screens.inventory.StockUi.waitToast;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.inventory.StockLineDto;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.dto.payables.SupplierPaymentRequest;
import com.omegabook.common.dto.payables.SupplierTransactionDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.fx.screens.inventory.InventoryStub;
import com.omegabook.fx.screens.inventory.StockData;
import com.omegabook.fx.screens.inventory.StockUi;
import com.omegabook.fx.testing.Fx;
import com.omegabook.fx.testing.TestStage;
import com.omegabook.fx.ui.KpiTile;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.view.LineEditor;

import javafx.scene.control.TableView;

/** Nhập hàng với máy chủ giả: vòng đời đơn đặt hàng, nhận hàng nhiều đợt, huỷ/đóng, trả hàng NCC, thanh toán. */
class PurchasingViewTest {

	private final StockUi ui = new StockUi();
	private final Map<String, PurchaseOrderDto> orders = new ConcurrentHashMap<>();
	private InventoryStub stub;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@BeforeEach
	void server() throws Exception {
		stub = new InventoryStub();
		stub.on("GET", "/api/suppliers", (r, p) -> json(List.of(StockData.supplier())));
		stub.on("GET", "/api/stores", (r, p) -> json(StockData.stores()));
		stub.on("GET", "/api/products/lookup", (r, p) -> "SP01".equalsIgnoreCase(r.param("code"))
				? json(StockData.book("SP01", "Mắt biếc", 100000, 60000))
				: problem(404, "NOT_FOUND", "Không tìm thấy sản phẩm " + r.param("code")));
		stub.on("GET", "/api/purchase-orders", (r, p) -> {
			List<PurchaseOrderDto> list = orders.values().stream()
					.filter(o -> r.param("status") == null || o.status().name().equals(r.param("status")))
					.sorted((a, b) -> b.purchaseOrderId().compareTo(a.purchaseOrderId())).toList();
			return json(page(list, r));
		});
		stub.on("GET", "/api/purchase-orders/([^/]+)", (r, p) -> json(orders.get(p.group(1))));
	}

	@AfterEach
	void stop() {
		stub.close();
		StockUi.closeOwnedWindows();
	}

	private static PurchaseOrderDto withStatus(PurchaseOrderDto o, PurchaseOrderStatus status,
			List<PurchaseOrderLineDto> lines, List<GoodsReceiptDto> receipts) {
		double received = lines.stream().mapToDouble(l -> l.unitCost() * l.receivedQuantity()).sum();
		return new PurchaseOrderDto(o.purchaseOrderId(), status, o.supplierId(), o.supplierName(), o.storeId(),
				o.storeName(), o.createdAt(), o.createdByName(), LocalDateTime.now(), received > 0 ? LocalDateTime.now()
						: null, null, null, o.note(), o.total(), received, lines, receipts);
	}

	@Test
	void orderIsCreatedPlacedAndReceivedInTwoDeliveries() {
		stub.install(Permission.PURCHASE_ORDER_VIEW, Permission.PURCHASE_ORDER_MANAGE, Permission.GOODS_RECEIPT_VIEW,
				Permission.GOODS_RECEIPT_CREATE);
		List<PurchaseOrderRequest> created = new ArrayList<>();
		List<GoodsReceiptRequest> receipts = new ArrayList<>();
		stub.on("POST", "/api/purchase-orders", (r, p) -> {
			PurchaseOrderRequest request = InventoryStub.JSON.readValue(r.body(), PurchaseOrderRequest.class);
			created.add(request);
			int quantity = request.lines().get(0).quantity();
			PurchaseOrderDto order = StockData.order("DH01", PurchaseOrderStatus.DRAFT, StockData.HOME,
					List.of(StockData.line("SP01", quantity, 0, 70000)), List.of());
			orders.put("DH01", order);
			return json(order);
		});
		stub.on("POST", "/api/purchase-orders/DH01/place", (r, p) -> {
			PurchaseOrderDto o = orders.get("DH01");
			orders.put("DH01", withStatus(o, PurchaseOrderStatus.ORDERED, o.lines(), List.of()));
			return json(orders.get("DH01"));
		});
		AtomicInteger receiptNo = new AtomicInteger();
		stub.on("POST", "/api/goods-receipts", (r, p) -> {
			GoodsReceiptRequest request = InventoryStub.JSON.readValue(r.body(), GoodsReceiptRequest.class);
			receipts.add(request);
			PurchaseOrderDto o = orders.get(request.purchaseOrderId());
			PurchaseOrderLineDto line = o.lines().get(0);
			int received = line.receivedQuantity() + request.lines().get(0).acceptedQuantity();
			PurchaseOrderLineDto updated = StockData.line("SP01", line.quantity(), received, line.unitCost());
			GoodsReceiptDto receipt = StockData.receipt("PN0" + receiptNo.incrementAndGet(), o.purchaseOrderId(),
					request.lines().get(0).acceptedQuantity() * line.unitCost());
			List<GoodsReceiptDto> all = new ArrayList<>(o.receipts());
			all.add(receipt);
			orders.put(o.purchaseOrderId(), withStatus(o, received >= line.quantity() ? PurchaseOrderStatus.COMPLETED
					: PurchaseOrderStatus.RECEIVING, List.of(updated), all));
			return json(receipt);
		});
		try (TestStage window = TestStage.show(PurchaseOrdersView::new)) {
			ui.robot().targetWindow(window.stage());
			PurchaseOrdersView view = window.content();
			Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get());

			// Lập đơn nháp: sách theo chiết khấu 30% của nhà cung cấp
			ui.click("#action-lap-don");
			ui.waitFor("#po-supplier");
			ui.choose("#po-supplier", StockData.supplier());
			ui.enter("#line-product", "SP01");
			TableView<LineEditor.Row> lines = ui.table("#line-table");
			Fx.waitUntil("thêm dòng", () -> lines.getItems().size() == 1);
			Fx.run(() -> lines.getItems().get(0).quantity(10));
			Fx.waitUntil("tổng tiền", () -> Formats.money(700000).equals(ui.text("#po-total")));
			ui.click("#form-ok");
			waitToast("Đã lưu nháp đơn DH01");
			assertEquals(30.0, created.get(0).lines().get(0).discountPercent());
			assertEquals(10, created.get(0).lines().get(0).quantity());

			// Đặt hàng
			ui.open(view, o -> o.purchaseOrderId().equals("DH01"));
			ui.click("#action-dat-hang");
			ui.dialogButton("Đặt hàng");
			waitToast("Đã đặt hàng DH01");
			Fx.waitUntil("đã đặt", () -> "Đã đặt".equals(ui.text("#doc-status")));

			// Nhận đợt 1: thử nhận quá số đặt (bị chặn trên máy), rồi nhận 4
			ui.click("#action-nhan-hang");
			TableView<ReceiptLines.Line> receive = ui.table("#receive-table");
			Fx.run(() -> receive.getItems().get(0).accepted.set(11));
			ui.click("#form-ok");
			Fx.waitUntil("báo nhận quá", () -> String.valueOf(ui.text("#form-error")).contains("SP01 chỉ còn 10 cái chưa giao"));
			assertTrue(stub.requests("POST", "/api/goods-receipts").isEmpty());
			Fx.run(() -> receive.getItems().get(0).accepted.set(4));
			Fx.waitUntil("tổng nhận", () -> "4 cái".equals(ui.text("#receive-quantity")));
			ui.type("#receive-document", "HD-778");
			ui.click("#form-ok");
			waitToast("Đã lập phiếu nhập kho PN01");
			assertEquals(4, receipts.get(0).lines().get(0).acceptedQuantity());
			assertEquals("HD-778", receipts.get(0).supplierDocument());
			Fx.waitUntil("đang nhận", () -> "Đang nhận".equals(ui.text("#doc-status")));
			assertTrue(ui.present("#action-dong-don"));
			assertFalse(ui.present("#action-huy-don"));

			// Nhận đợt 2: mặc định số còn lại (6) → hoàn tất
			ui.click("#action-nhan-hang");
			TableView<ReceiptLines.Line> second = ui.table("#receive-table");
			assertEquals(6, Fx.call(() -> second.getItems().get(0).accepted.get()));
			ui.click("#form-ok");
			waitToast("Đã lập phiếu nhập kho PN02");
			assertEquals(6, receipts.get(1).lines().get(0).acceptedQuantity());
			Fx.waitUntil("hoàn tất", () -> "Hoàn tất".equals(ui.text("#doc-status")));
			Fx.waitUntil("hết nút nhận", () -> !ui.present("#action-nhan-hang"));
			TableView<GoodsReceiptDto> received = ui.table("#po-receipts");
			assertEquals(2, Fx.call(() -> received.getItems().size()));
		}
	}

	@Test
	void cancelAndCloseFollowStatusAndStore() {
		stub.install(Permission.PURCHASE_ORDER_VIEW, Permission.PURCHASE_ORDER_MANAGE);
		orders.put("DH02", StockData.order("DH02", PurchaseOrderStatus.ORDERED, StockData.HOME,
				List.of(StockData.line("SP01", 5, 0, 70000)), List.of()));
		orders.put("DH03", StockData.order("DH03", PurchaseOrderStatus.RECEIVING, StockData.HOME,
				List.of(StockData.line("SP01", 5, 2, 70000)), List.of(StockData.receipt("PN09", "DH03", 140000))));
		orders.put("DH04", StockData.order("DH04", PurchaseOrderStatus.ORDERED, StockData.OTHER,
				List.of(StockData.line("SP01", 5, 0, 70000)), List.of()));
		List<String> reasons = new ArrayList<>();
		stub.on("POST", "/api/purchase-orders/DH02/cancel", (r, p) -> {
			reasons.add(r.text());
			orders.put("DH02", withStatus(orders.get("DH02"), PurchaseOrderStatus.CANCELLED, orders.get("DH02")
					.lines(), List.of()));
			return json(orders.get("DH02"));
		});
		stub.on("POST", "/api/purchase-orders/DH03/close", (r, p) -> {
			reasons.add(r.text());
			orders.put("DH03", withStatus(orders.get("DH03"), PurchaseOrderStatus.CLOSED, orders.get("DH03").lines(),
					orders.get("DH03").receipts()));
			return json(orders.get("DH03"));
		});
		try (TestStage window = TestStage.show(PurchaseOrdersView::new)) {
			ui.robot().targetWindow(window.stage());
			PurchaseOrdersView view = window.content();
			waitLoaded(view);

			// Đơn của cửa hàng khác: thấy nút nhưng bị khoá
			ui.open(view, o -> o.purchaseOrderId().equals("DH04"));
			Fx.waitUntil("chi tiết DH04", () -> "DH04".equals(ui.text("#doc-id")));
			assertTrue(Fx.call(() -> ui.find("#action-huy-don").isDisabled()));

			// Đơn đang nhận: không huỷ được, chỉ đóng
			ui.open(view, o -> o.purchaseOrderId().equals("DH03"));
			Fx.waitUntil("chi tiết DH03", () -> "DH03".equals(ui.text("#doc-id")));
			assertFalse(ui.present("#action-huy-don"));
			ui.click("#action-dong-don");
			Fx.waitUntil("hỏi lí do đóng", () -> ui.dialogText("Còn 3 sản phẩm chưa giao sẽ không nhận nữa"));
			Fx.run(() -> ((javafx.scene.control.TextArea) ui.robot().lookup(".dialog-pane .text-area").query())
					.setText("NCC ngừng phát hành"));
			ui.dialogButton("Xác nhận");
			waitToast("Đã đóng đơn DH03");
			assertTrue(reasons.get(0).contains("NCC ngừng phát hành"));
			Fx.waitUntil("đã đóng", () -> "Đã đóng".equals(ui.text("#doc-status")));

			// Đơn đã đặt, chưa nhận: huỷ được
			ui.open(view, o -> o.purchaseOrderId().equals("DH02"));
			Fx.waitUntil("chi tiết DH02", () -> "DH02".equals(ui.text("#doc-id")));
			ui.click("#action-huy-don");
			Fx.waitUntil("hỏi lí do huỷ", () -> ui.dialogText("Lí do huỷ đơn"));
			Fx.run(() -> ((javafx.scene.control.TextArea) ui.robot().lookup(".dialog-pane .text-area").query())
					.setText("Đặt nhầm"));
			ui.dialogButton("Xác nhận");
			waitToast("Đã huỷ đơn DH02");
			Fx.waitUntil("đã huỷ", () -> "Đã huỷ".equals(ui.text("#doc-status")));
			assertFalse(ui.present("#action-huy-don"));
		}
	}

	@Test
	void supplierReturnValidatesThenConfirmsAndSendsBucket() {
		stub.install(Permission.SUPPLIER_RETURN_VIEW, Permission.SUPPLIER_RETURN_CREATE);
		List<SupplierReturnDto> returns = new ArrayList<>();
		List<SupplierReturnRequest> requests = new ArrayList<>();
		stub.on("GET", "/api/supplier-returns", (r, p) -> json(page(returns, r)));
		stub.on("GET", "/api/supplier-returns/TR01", (r, p) -> json(returns.get(0)));
		stub.on("POST", "/api/supplier-returns", (r, p) -> {
			SupplierReturnRequest request = InventoryStub.JSON.readValue(r.body(), SupplierReturnRequest.class);
			requests.add(request);
			SupplierReturnDto created = new SupplierReturnDto("TR01", "NCC01", "NXB Trẻ", StockData.HOME,
					"Omega Quận 1", LocalDateTime.now(), "Nguyễn Văn An", request.reason(), 120000,
					List.of(new StockLineDto("SP01", "Mắt biếc", StockBucket.DAMAGED, 2, 60000, 120000)));
			returns.add(created);
			return json(created);
		});
		try (TestStage window = TestStage.show(SupplierReturnsView::new)) {
			ui.robot().targetWindow(window.stage());
			SupplierReturnsView view = window.content();
			Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get());
			ui.click("#action-lap-phieu-tra-hang");
			ui.waitFor("#return-supplier");
			Fx.run(() -> ((javafx.scene.control.ComboBox<?>) ui.find("#return-supplier")).setValue(null));
			ui.click("#form-ok");
			Fx.waitUntil("chưa chọn NCC", () -> "Chưa chọn nhà cung cấp".equals(ui.text("#form-error")));
			ui.choose("#return-supplier", "NCC01");
			ui.click("#form-ok");
			Fx.waitUntil("chưa có lí do", () -> "Vui lòng nhập lí do trả hàng".equals(ui.text("#form-error")));
			ui.type("#return-reason", "Sách in lỗi");
			ui.click("#form-ok");
			Fx.waitUntil("chưa có dòng", () -> "Chưa có sản phẩm nào".equals(ui.text("#form-error")));
			ui.enter("#line-product", "SP01");
			ui.enter("#line-product", "SP01");
			TableView<LineEditor.Row> lines = ui.table("#line-table");
			Fx.waitUntil("cộng dồn", () -> lines.getItems().size() == 1 && lines.getItems().get(0).quantity() == 2);
			Fx.run(() -> lines.getItems().get(0).bucket(StockBucket.DAMAGED));
			ui.click("#form-ok");
			Fx.waitUntil("hỏi lại", () -> ui.dialogText("trừ vào công nợ nhà cung cấp"));
			assertTrue(stub.requests("POST", "/api/supplier-returns").isEmpty());
			ui.dialogButton("Trả hàng");
			waitToast("Đã lập phiếu trả hàng TR01, trừ công nợ " + Formats.money(120000));
			assertEquals("NCC01", requests.get(0).supplierId());
			assertEquals(StockBucket.DAMAGED, requests.get(0).lines().get(0).bucket());
			assertEquals(2, requests.get(0).lines().get(0).quantity());
		}
	}

	@Test
	void paymentDefaultsToOverdueAndRejectsOverpay() {
		stub.install(Permission.PAYABLE_VIEW, Permission.PAYABLE_PAY);
		SupplierBalanceDto[] balance = { new SupplierBalanceDto("NCC01", "NXB Trẻ", 45, 5_000_000, 2_000_000,
				LocalDate.of(2026, 11, 30)) };
		List<SupplierPaymentRequest> payments = new ArrayList<>();
		AtomicInteger attempts = new AtomicInteger();
		stub.on("GET", "/api/payables", (r, p) -> json(List.of(balance[0])));
		stub.on("GET", "/api/payables/NCC01", (r, p) -> json(balance[0]));
		stub.on("GET", "/api/payables/NCC01/transactions", (r, p) -> json(page(List.of(new SupplierTransactionDto(1,
				LocalDateTime.of(2026, 10, 16, 9, 0), SupplierTransactionType.PURCHASE, "PN01", 5_000_000, 5_000_000,
				LocalDate.of(2026, 11, 30), null, null, "Nguyễn Văn An", null)), r)));
		stub.on("POST", "/api/payables/NCC01/payments", (r, p) -> {
			SupplierPaymentRequest request = InventoryStub.JSON.readValue(r.body(), SupplierPaymentRequest.class);
			payments.add(request);
			if (attempts.incrementAndGet() == 1) {
				return problem(409, "PAYMENT_EXCEEDS_BALANCE", "Số tiền vượt quá công nợ còn lại");
			}
			balance[0] = new SupplierBalanceDto("NCC01", "NXB Trẻ", 45, 5_000_000 - request.amount(), 0, null);
			return json(new SupplierTransactionDto(2, LocalDateTime.now(), SupplierTransactionType.PAYMENT, null,
					-request.amount(), balance[0].balance(), null, request.method(), request.reference(),
					"Nguyễn Văn An", null));
		});
		try (TestStage window = TestStage.show(PayablesView::new)) {
			ui.robot().targetWindow(window.stage());
			PayablesView view = window.content();
			waitLoaded(view);
			Fx.waitUntil("tổng phải trả", () -> ui.find("#payables-total") != null
					&& Formats.money(5_000_000).equals(((KpiTile) ui.find("#payables-total")).value()));
			ui.open(view, b -> b.supplierId().equals("NCC01"));
			ui.click("#action-thanh-toan");
			ui.waitFor("#payment-amount");
			MoneyField amount = (MoneyField) ui.find("#payment-amount");
			assertEquals(2_000_000, Fx.call(amount::getValue), 0.001);
			assertTrue(ui.dialogText("cũ nhất trước"));

			// Vượt công nợ: chặn ngay trên máy
			Fx.run(() -> amount.setValue(6_000_000.0));
			ui.choose("#payment-method", SupplierPaymentMethod.CASH);
			ui.click("#form-ok");
			Fx.waitUntil("báo vượt công nợ", () -> ui.dialogText("Số tiền vượt quá công nợ còn lại "
					+ Formats.money(5_000_000)));
			assertTrue(payments.isEmpty());

			// Server vẫn từ chối (công nợ vừa đổi): lỗi hiện dưới ô số tiền, hộp thoại còn mở
			ui.click("#payment-all");
			Fx.waitUntil("trả hết", () -> amount.getValue() == 5_000_000);
			ui.click("#form-ok");
			Fx.waitUntil("lỗi từ server", () -> amount.getStyleClass().contains("ob-invalid"));
			assertEquals(1, payments.size());

			ui.click("#form-ok");
			waitToast("Đã ghi nhận thanh toán " + Formats.money(5_000_000) + " cho NXB Trẻ");
			assertEquals(SupplierPaymentMethod.CASH, payments.get(1).method());
		}
	}

	@Test
	void buttonsFollowPermissions() {
		stub.install(Permission.PURCHASE_ORDER_VIEW, Permission.GOODS_RECEIPT_VIEW, Permission.PAYABLE_VIEW);
		orders.put("DH05", StockData.order("DH05", PurchaseOrderStatus.DRAFT, StockData.HOME,
				List.of(StockData.line("SP01", 5, 0, 70000)), List.of()));
		stub.on("GET", "/api/goods-receipts", (r, p) -> json(page(List.of(), r)));
		SupplierBalanceDto owing = new SupplierBalanceDto("NCC01", "NXB Trẻ", 45, 1_000_000, 0, null);
		stub.on("GET", "/api/payables", (r, p) -> json(List.of(owing)));
		stub.on("GET", "/api/payables/NCC01", (r, p) -> json(owing));
		stub.on("GET", "/api/payables/NCC01/transactions", (r, p) -> json(page(List.of(), r)));
		try (TestStage window = TestStage.show(PurchaseOrdersView::new)) {
			ui.robot().targetWindow(window.stage());
			PurchaseOrdersView view = window.content();
			waitLoaded(view);
			assertFalse(ui.present("#action-lap-don"));
			ui.open(view, o -> o.purchaseOrderId().equals("DH05"));
			Fx.waitUntil("chi tiết", () -> "DH05".equals(ui.text("#doc-id")));
			assertFalse(ui.present("#action-dat-hang"));
			assertFalse(ui.present("#action-huy-don"));
			assertFalse(ui.present("#action-sua-nhap"));
		}
		try (TestStage window = TestStage.show(GoodsReceiptsView::new)) {
			ui.robot().targetWindow(window.stage());
			GoodsReceiptsView view = window.content();
			Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get());
			assertFalse(ui.present("#action-nhan-hang-theo-don"));
		}
		try (TestStage window = TestStage.show(PayablesView::new)) {
			ui.robot().targetWindow(window.stage());
			PayablesView view = window.content();
			waitLoaded(view);
			ui.open(view, b -> b.supplierId().equals("NCC01"));
			Fx.waitUntil("chi tiết", () -> ui.present("#payable-balance"));
			assertFalse(ui.present("#action-thanh-toan"));
		}
		// Nhân viên nhận hàng, cửa hàng không có đơn chờ giao
		stub.install(Permission.GOODS_RECEIPT_VIEW, Permission.GOODS_RECEIPT_CREATE, Permission.PURCHASE_ORDER_VIEW);
		orders.clear();
		try (TestStage window = TestStage.show(GoodsReceiptsView::new)) {
			ui.robot().targetWindow(window.stage());
			GoodsReceiptsView view = window.content();
			Fx.waitUntil("tải danh sách", () -> !view.loadingProperty().get());
			ui.click("#action-nhan-hang-theo-don");
			waitToast("Cửa hàng không có đơn đặt hàng nào đang chờ giao");
		}
	}
}
