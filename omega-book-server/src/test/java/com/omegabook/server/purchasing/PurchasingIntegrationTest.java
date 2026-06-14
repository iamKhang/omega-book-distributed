package com.omegabook.server.purchasing;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.MinQuantityRequest;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.SupplierTransactionType;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class PurchasingIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001"; // giá bìa 100.000, giá vốn 65.000, tồn 10
	private static final String LOW_STOCK = "SP11020002"; // giá bìa 50.000, giá vốn 32.000, tồn 2
	private static final String PEN = "SP21010001"; // giá 20.000, giá vốn 12.000, tồn 100
	private static final String KIM_DONG = "NCC0001"; // chiết khấu mặc định 30%, nợ 30 ngày
	private static final String NHA_NAM = "NCC0002"; // không có chiết khấu mặc định, nợ 45 ngày

	@Autowired
	private Clock clock;

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	private static PurchaseOrderLineRequest line(String productId, int quantity) {
		return new PurchaseOrderLineRequest(productId, quantity, null, null);
	}

	private static PurchaseOrderLineRequest line(String productId, int quantity, double unitCost) {
		return new PurchaseOrderLineRequest(productId, quantity, unitCost, null);
	}

	private static ReceiptLineRequest accept(String productId, int accepted) {
		return new ReceiptLineRequest(productId, accepted, 0, null);
	}

	private PurchaseOrderDto draft(String supplierId, PurchaseOrderLineRequest... lines) throws Exception {
		return read(postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest(supplierId, null, List.of(lines)))
				.andExpect(status().isCreated()).andReturn(), PurchaseOrderDto.class);
	}

	private PurchaseOrderDto place(String purchaseOrderId) throws Exception {
		return read(postJson(manager, "/api/purchase-orders/" + purchaseOrderId + "/place", Map.of())
				.andExpect(status().isOk()).andReturn(), PurchaseOrderDto.class);
	}

	private PurchaseOrderDto order(String supplierId, PurchaseOrderLineRequest... lines) throws Exception {
		return place(draft(supplierId, lines).purchaseOrderId());
	}

	private GoodsReceiptDto receive(String purchaseOrderId, ReceiptLineRequest... lines) throws Exception {
		return read(postJson(staff, "/api/goods-receipts",
				new GoodsReceiptRequest(purchaseOrderId, null, null, List.of(lines))).andExpect(status().isCreated())
				.andReturn(), GoodsReceiptDto.class);
	}

	private PurchaseOrderDto get(String purchaseOrderId) throws Exception {
		return read(getWith(manager, "/api/purchase-orders/" + purchaseOrderId).andExpect(status().isOk()).andReturn(),
				PurchaseOrderDto.class);
	}

	private List<ReorderSuggestionDto> suggestions() throws Exception {
		return json.readValue(getWith(manager, "/api/purchase-orders/suggestions").andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray(), new TypeReference<List<ReorderSuggestionDto>>() {
				});
	}

	private double payable(String supplierId) {
		return jdbc.queryForObject("select coalesce(sum(amount), 0) from SupplierTransaction where supplierID = ?",
				Double.class, supplierId);
	}

	@Test
	void orderIsDraftedPlacedAndReceivedInSeveralDeliveries() throws Exception {
		// Sách không ghi giá: lấy chiết khấu mặc định 30% của Kim Đồng trên giá bìa.
		PurchaseOrderDto draft = draft(KIM_DONG, line(BOOK, 10), line(PEN, 50, 11_000));
		assertThat(draft.purchaseOrderId()).startsWith("DDH");
		assertThat(draft.status()).isEqualTo(PurchaseOrderStatus.DRAFT);
		assertThat(draft.storeId()).isEqualTo(STORE);
		assertThat(draft.lines()).extracting(PurchaseOrderLineDto::unitCost).containsExactly(70_000.0, 11_000.0);
		assertThat(draft.lines().get(0).discountPercent()).isEqualTo(30.0);
		assertThat(draft.total()).isEqualTo(1_250_000);

		String id = draft.purchaseOrderId();
		PurchaseOrderDto updated = read(putJson(manager, "/api/purchase-orders/" + id,
				new PurchaseOrderRequest(KIM_DONG, "Giao trước 20/12", List.of(line(BOOK, 10), line(PEN, 40, 11_000),
						new PurchaseOrderLineRequest(LOW_STOCK, 5, null, 35.0))))
				.andExpect(status().isOk()).andReturn(), PurchaseOrderDto.class);
		assertThat(updated.lines()).hasSize(3);
		assertThat(updated.total()).isEqualTo(700_000 + 440_000 + 162_500);
		assertThat(updated.note()).isEqualTo("Giao trước 20/12");

		// Đơn nháp chưa gửi nhà cung cấp thì chưa nhận hàng được.
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null, List.of(accept(BOOK, 1))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));

		PurchaseOrderDto placed = place(id);
		assertThat(placed.status()).isEqualTo(PurchaseOrderStatus.ORDERED);
		assertThat(placed.orderedAt()).isNotNull();
		putJson(manager, "/api/purchase-orders/" + id, new PurchaseOrderRequest(KIM_DONG, null, List.of(line(BOOK, 1))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));

		// Lần 1: sách về 7 cuốn, 1 cuốn rách bìa bị từ chối; bút về đủ.
		GoodsReceiptDto first = read(postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, "HĐ 0001234",
				null, List.of(new ReceiptLineRequest(BOOK, 6, 1, "Rách bìa"), accept(PEN, 40)))).andExpect(status().isCreated())
				.andReturn(), GoodsReceiptDto.class);
		assertThat(first.receiptId()).startsWith("PNK");
		assertThat(first.total()).isEqualTo(6 * 70_000 + 40 * 11_000);
		assertThat(first.rejectedQuantity()).isEqualTo(1);
		assertThat(get(id).status()).isEqualTo(PurchaseOrderStatus.RECEIVING);

		assertThat(stockOf(STORE, BOOK)).isEqualTo(16);
		assertThat(inventoryOf(BOOK)).isEqualTo(16);
		assertThat(costOf(BOOK)).isEqualTo(66_875); // (10 x 65.000 + 6 x 70.000) / 16
		assertThat(costOf(PEN)).isEqualTo(11_714.29); // (100 x 12.000 + 40 x 11.000) / 140
		assertThat(row("select movementType, quantity, balanceAfter, unitCost from StockMovement "
				+ "where referenceID = ? and productID = ?", first.receiptId(), BOOK))
				.containsEntry("movementType", MovementType.PURCHASE_RECEIPT.code()).containsEntry("quantity", 6)
				.containsEntry("balanceAfter", 16).containsEntry("unitCost", 70_000.0);
		Map<String, Object> debt = row("select transactionType, amount, dueDate from SupplierTransaction "
				+ "where referenceID = ?", first.receiptId());
		assertThat(debt).containsEntry("transactionType", SupplierTransactionType.PURCHASE.code())
				.containsEntry("amount", 860_000.0);
		assertThat(((java.sql.Date) debt.get("dueDate")).toLocalDate()).isEqualTo(LocalDate.now(clock).plusDays(30));

		// Không nhận vượt số còn lại, từ chối phải có lý do, sản phẩm phải thuộc đơn.
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null, List.of(accept(BOOK, 5))))
				.andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("RECEIPT_QUANTITY_EXCEEDED")).andExpect(jsonPath("$.remaining").value(4));
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null,
				List.of(new ReceiptLineRequest(BOOK, 1, 1, " ")))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['lines[0].note']").exists());
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null, List.of(accept("SP11020003", 1))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[0].productId']").exists());
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null, List.of(accept(BOOK, 0))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.lines").exists());

		// Lần 2: nhận nốt, đơn hoàn tất.
		receive(id, accept(BOOK, 4), accept(LOW_STOCK, 5));
		PurchaseOrderDto completed = get(id);
		assertThat(completed.status()).isEqualTo(PurchaseOrderStatus.COMPLETED);
		assertThat(completed.receipts()).hasSize(2);
		assertThat(completed.lines()).allMatch(l -> l.remainingQuantity() == 0);
		assertThat(completed.receivedValue()).isEqualTo(completed.total());
		assertThat(payable(KIM_DONG)).isEqualTo(completed.total());
		postJson(staff, "/api/goods-receipts", new GoodsReceiptRequest(id, null, null, List.of(accept(BOOK, 1))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));
	}

	@Test
	void onlyManagerOrdersAndOnlyOwnStoreReceives() throws Exception {
		postJson(staff, "/api/purchase-orders", new PurchaseOrderRequest(KIM_DONG, null, List.of(line(BOOK, 1))))
				.andExpect(status().isForbidden());
		PurchaseOrderDto order = order(KIM_DONG, line(BOOK, 2));

		String accountant = login(ACCOUNTANT);
		postJson(accountant, "/api/goods-receipts",
				new GoodsReceiptRequest(order.purchaseOrderId(), null, null, List.of(accept(BOOK, 1))))
				.andExpect(status().isForbidden());
		getWith(accountant, "/api/purchase-orders/" + order.purchaseOrderId()).andExpect(status().isOk());

		String otherStore = login(OTHER_STORE_STAFF);
		postJson(otherStore, "/api/goods-receipts",
				new GoodsReceiptRequest(order.purchaseOrderId(), null, null, List.of(accept(BOOK, 1))))
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("OTHER_STORE"));
		getWith(otherStore, "/api/purchase-orders/" + order.purchaseOrderId()).andExpect(status().isForbidden());
		// Nhân viên chỉ có quyền xem ở cửa hàng mình: lọc theo cửa hàng khác bị từ chối.
		getWith(otherStore, "/api/purchase-orders?storeId=" + STORE).andExpect(status().isForbidden());
		getWith(otherStore, "/api/purchase-orders").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(0));
		getWith(staff, "/api/purchase-orders?status=ORDERED").andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].purchaseOrderId").value(order.purchaseOrderId()));
		getWith(staff, "/api/purchase-orders/suggestions").andExpect(status().isForbidden());
	}

	@Test
	void cancelAndCloseFollowTheOrderStatus() throws Exception {
		PurchaseOrderDto draft = draft(KIM_DONG, line(BOOK, 2));
		postJson(manager, "/api/purchase-orders/" + draft.purchaseOrderId() + "/cancel", new ReasonRequest(" "))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.reason").exists());
		postJson(manager, "/api/purchase-orders/" + draft.purchaseOrderId() + "/cancel",
				new ReasonRequest("Đặt nhầm")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED")).andExpect(jsonPath("$.closeReason").value("Đặt nhầm"));
		postJson(manager, "/api/purchase-orders/" + draft.purchaseOrderId() + "/place", Map.of())
				.andExpect(status().isConflict());

		PurchaseOrderDto order = order(KIM_DONG, line(BOOK, 10), line(PEN, 10, 11_000));
		postJson(manager, "/api/purchase-orders/" + order.purchaseOrderId() + "/close", new ReasonRequest("Hết hàng"))
				.andExpect(status().isConflict()); // chưa nhận gì thì huỷ chứ không đóng
		receive(order.purchaseOrderId(), accept(BOOK, 4));
		postJson(manager, "/api/purchase-orders/" + order.purchaseOrderId() + "/cancel", new ReasonRequest("Thôi"))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));
		postJson(manager, "/api/purchase-orders/" + order.purchaseOrderId() + "/close",
				new ReasonRequest("Nhà cung cấp hết hàng")).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CLOSED"));
		// Phần chưa giao không còn tính là "đang đặt".
		getWith(manager, "/api/stock/levels?q=" + BOOK).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].onOrder").value(0)).andExpect(jsonPath("$.content[0].onHand").value(14));
		getWith(manager, "/api/purchase-orders/NOPE").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PURCHASE_ORDER_NOT_FOUND"));
	}

	@Test
	void unitCostComesFromDiscountPriceOrCurrentCost() throws Exception {
		jdbc.update("insert into Product (productID, productType, type, name, costPrice, price, VAT, inventory) "
				+ "values ('SP21010002', 'Stationary', 1, N'Thước kẻ mới', 0, 8000, 8, 0)");
		postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest(NHA_NAM, null, List.of(line("SP21010002", 5))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[0].unitCost']").exists());
		postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest(NHA_NAM, null,
				List.of(line(BOOK, 1), line(BOOK, 2)))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.lines").exists());
		postJson(manager, "/api/purchase-orders", new PurchaseOrderRequest("NCC9999", null, List.of(line(BOOK, 1))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.supplierId").exists());

		// Nhã Nam không có chiết khấu mặc định: sách lấy giá vốn hiện tại; chiết khấu ghi trên dòng được ưu tiên.
		PurchaseOrderDto draft = draft(NHA_NAM, line(BOOK, 1), new PurchaseOrderLineRequest(PEN, 10, 9_000.0, 25.0));
		assertThat(draft.lines()).extracting(PurchaseOrderLineDto::unitCost).containsExactly(65_000.0, 15_000.0);
	}

	@Test
	void suggestionsCoverProductsAtOrBelowMinimumNotYetOrdered() throws Exception {
		putJson(staff, "/api/stock/levels/" + LOW_STOCK + "/min-quantity", new MinQuantityRequest(5))
				.andExpect(status().isForbidden());
		putJson(manager, "/api/stock/levels/" + LOW_STOCK + "/min-quantity", new MinQuantityRequest(5))
				.andExpect(status().isOk()).andExpect(jsonPath("$.minQuantity").value(5))
				.andExpect(jsonPath("$.low").value(true));

		assertThat(suggestions()).singleElement().satisfies(s -> {
			assertThat(s.productId()).isEqualTo(LOW_STOCK);
			assertThat(s.onHand()).isEqualTo(2);
			assertThat(s.suggestedQuantity()).isEqualTo(8); // về mức 2 x tồn tối thiểu
		});
		PurchaseOrderDto draft = draft(KIM_DONG, line(LOW_STOCK, 8));
		assertThat(suggestions()).hasSize(1); // đơn nháp chưa tính là đang đặt
		place(draft.purchaseOrderId());
		assertThat(suggestions()).isEmpty();
	}

	@Test
	void supplierReturnTakesStockOutAndReducesWhatWeOwe() throws Exception {
		PurchaseOrderDto order = order(KIM_DONG, line(BOOK, 10));
		receive(order.purchaseOrderId(), accept(BOOK, 10));
		assertThat(payable(KIM_DONG)).isEqualTo(700_000);

		postJson(staff, "/api/supplier-returns", new SupplierReturnRequest(KIM_DONG, "Lỗi in",
				List.of(new StockLineRequest(BOOK, 1, null)))).andExpect(status().isForbidden());

		SupplierReturnDto returned = read(postJson(manager, "/api/supplier-returns", new SupplierReturnRequest(KIM_DONG,
				"Lỗi in trang 30", List.of(new StockLineRequest(BOOK, 2, null)))).andExpect(status().isCreated())
				.andReturn(), SupplierReturnDto.class);
		assertThat(returned.supplierReturnId()).startsWith("PTN");
		assertThat(returned.lines().get(0).unitCost()).isEqualTo(70_000); // giá nhập gần nhất từ nhà cung cấp này
		assertThat(returned.total()).isEqualTo(140_000);
		assertThat(stockOf(STORE, BOOK)).isEqualTo(18);
		assertThat(inventoryOf(BOOK)).isEqualTo(18);
		assertThat(payable(KIM_DONG)).isEqualTo(560_000);

		// Trả hàng lỗi khi kho lỗi đang trống.
		postJson(manager, "/api/supplier-returns", new SupplierReturnRequest(KIM_DONG, "Hàng lỗi",
				List.of(new StockLineRequest(BOOK, 1, StockBucket.DAMAGED)))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK")).andExpect(jsonPath("$.bucket").value("DAMAGED"));

		// Chưa từng nhập từ Nhã Nam: tính theo giá vốn; hàng lỗi không làm đổi tổng tồn bán được.
		jdbc.update("update StockLevel set damaged = 3 where storeID = ? and productID = ?", STORE, PEN);
		SupplierReturnDto damaged = read(postJson(manager, "/api/supplier-returns", new SupplierReturnRequest(NHA_NAM,
				"Bút không ra mực", List.of(new StockLineRequest(PEN, 3, StockBucket.DAMAGED))))
				.andExpect(status().isCreated()).andReturn(), SupplierReturnDto.class);
		assertThat(damaged.total()).isEqualTo(36_000);
		assertThat(damagedOf(STORE, PEN)).isZero();
		assertThat(inventoryOf(PEN)).isEqualTo(100);
		assertThat(payable(NHA_NAM)).isEqualTo(-36_000); // nhà cung cấp nợ lại cửa hàng

		PageResponse<SupplierReturnDto> list = json.readValue(getWith(manager, "/api/supplier-returns?supplierId=" + KIM_DONG)
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(),
				new TypeReference<PageResponse<SupplierReturnDto>>() {
				});
		assertThat(list.content()).extracting(SupplierReturnDto::supplierReturnId)
				.containsExactly(returned.supplierReturnId());
		getWith(login(ACCOUNTANT), "/api/supplier-returns/" + returned.supplierReturnId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.lines[0].productId").value(BOOK));
		// Vai trò Nhân viên bán hàng không xem phiếu trả nhà cung cấp (giống menu cũ).
		getWith(staff, "/api/supplier-returns/" + returned.supplierReturnId()).andExpect(status().isForbidden());
	}
}
