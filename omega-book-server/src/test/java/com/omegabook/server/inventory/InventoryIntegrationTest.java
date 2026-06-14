package com.omegabook.server.inventory;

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

import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.MinQuantityRequest;
import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.ReceiveTransferRequest;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.dto.inventory.TransferDto;
import com.omegabook.common.dto.inventory.TransferRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.dto.purchasing.ReasonRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class InventoryIntegrationTest extends IntegrationTest {

	private static final String BOOK = "SP11020001"; // tồn 10, giá vốn 65.000
	private static final String LOW_STOCK = "SP11020002"; // tồn 2
	private static final String PEN = "SP21010001"; // tồn 100, giá vốn 12.000

	@Autowired
	private Clock clock;

	private String manager;
	private String staff;

	@BeforeEach
	void setUp() throws Exception {
		manager = login(MANAGER);
		staff = login(STAFF);
	}

	private static StockLineRequest sellable(String productId, int quantity) {
		return new StockLineRequest(productId, quantity, null);
	}

	private TransferDto ship(StockLineRequest... lines) throws Exception {
		return read(postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, "Bổ sung hàng", List.of(lines)))
				.andExpect(status().isCreated()).andReturn(), TransferDto.class);
	}

	private StocktakeDto open(StocktakeRequest request) throws Exception {
		return read(postJson(manager, "/api/stocktakes", request).andExpect(status().isCreated()).andReturn(),
				StocktakeDto.class);
	}

	private StocktakeDto count(String stocktakeId, CountLine... lines) throws Exception {
		return read(putJson(staff, "/api/stocktakes/" + stocktakeId + "/counts", new CountRequest(List.of(lines)))
				.andExpect(status().isOk()).andReturn(), StocktakeDto.class);
	}

	private int movementCount(String referenceId, MovementType type) {
		return jdbc.queryForObject("select count(*) from StockMovement where referenceID = ? and movementType = ?",
				Integer.class, referenceId, type.code());
	}

	@Test
	void transferShipsNowAndDestinationConfirmsWhatArrived() throws Exception {
		TransferDto shipped = ship(sellable(PEN, 10), sellable(BOOK, 3));
		assertThat(shipped.transferId()).startsWith("PCK");
		assertThat(shipped.status()).isEqualTo(TransferStatus.IN_TRANSIT);
		assertThat(shipped.totalQuantity()).isEqualTo(13);
		assertThat(stockOf(STORE, PEN)).isEqualTo(90);
		assertThat(inventoryOf(PEN)).isEqualTo(90); // hàng đang chuyển chưa bán được ở đâu
		assertThat(movementCount(shipped.transferId(), MovementType.TRANSFER_OUT)).isEqualTo(2);

		String destination = login(OTHER_STORE_STAFF);
		ReceiveTransferRequest shortWithoutNote = new ReceiveTransferRequest(null,
				List.of(new ReceiveLineRequest(PEN, 8, null)));
		postJson(staff, "/api/transfers/" + shipped.transferId() + "/receive", shortWithoutNote)
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("OTHER_STORE"));
		postJson(destination, "/api/transfers/" + shipped.transferId() + "/receive", shortWithoutNote)
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['lines[0].note']").exists());
		postJson(destination, "/api/transfers/" + shipped.transferId() + "/receive", new ReceiveTransferRequest(null,
				List.of(new ReceiveLineRequest(PEN, 11, null)))).andExpect(status().isBadRequest());

		// Sách không khai báo: coi như nhận đủ.
		TransferDto received = read(postJson(destination, "/api/transfers/" + shipped.transferId() + "/receive",
				new ReceiveTransferRequest("Thùng bị ướt", List.of(new ReceiveLineRequest(PEN, 8, "Vỡ 2 hộp"))))
				.andExpect(status().isOk()).andReturn(), TransferDto.class);
		assertThat(received.status()).isEqualTo(TransferStatus.RECEIVED);
		assertThat(received.shortage()).isEqualTo(2);
		assertThat(received.closedByName()).isEqualTo("Nguyễn Văn Khác");
		assertThat(stockOf(OTHER_STORE, PEN)).isEqualTo(8);
		assertThat(stockOf(OTHER_STORE, BOOK)).isEqualTo(3);
		assertThat(inventoryOf(PEN)).isEqualTo(98);

		postJson(destination, "/api/transfers/" + shipped.transferId() + "/receive",
				new ReceiveTransferRequest(null, List.of(new ReceiveLineRequest(PEN, 8, "x")))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));
		postJson(manager, "/api/transfers/" + shipped.transferId() + "/cancel", new ReasonRequest("Nhầm"))
				.andExpect(status().isConflict());
		// Cả hai cửa hàng đều thấy phiếu.
		getWith(destination, "/api/transfers").andExpect(jsonPath("$.totalElements").value(1));
		getWith(destination, "/api/transfers/" + shipped.transferId()).andExpect(status().isOk());
	}

	@Test
	void cancellingATransferInTransitBringsStockBack() throws Exception {
		TransferDto shipped = ship(sellable(PEN, 10));
		postJson(login(OTHER_STORE_STAFF), "/api/transfers/" + shipped.transferId() + "/cancel",
				new ReasonRequest("Không cần nữa")).andExpect(status().isForbidden());

		TransferDto cancelled = read(postJson(manager, "/api/transfers/" + shipped.transferId() + "/cancel",
				new ReasonRequest("Cửa hàng nhận đã tự nhập")).andExpect(status().isOk()).andReturn(), TransferDto.class);
		assertThat(cancelled.status()).isEqualTo(TransferStatus.CANCELLED);
		assertThat(stockOf(STORE, PEN)).isEqualTo(100);
		assertThat(inventoryOf(PEN)).isEqualTo(100);
		assertThat(movementCount(shipped.transferId(), MovementType.TRANSFER_CANCEL)).isEqualTo(1);
	}

	@Test
	void transferValidation() throws Exception {
		postJson(staff, "/api/transfers", new TransferRequest(OTHER_STORE, null, List.of(sellable(PEN, 1))))
				.andExpect(status().isForbidden());
		postJson(manager, "/api/transfers", new TransferRequest(STORE, null, List.of(sellable(PEN, 1))))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.toStoreId").exists());
		postJson(manager, "/api/transfers", new TransferRequest("ST999", null, List.of(sellable(PEN, 1))))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("STORE_NOT_FOUND"));
		postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, null,
				List.of(new StockLineRequest(PEN, 1, StockBucket.DAMAGED)))).andExpect(status().isBadRequest());
		postJson(manager, "/api/transfers", new TransferRequest(OTHER_STORE, null, List.of(sellable(PEN, 101))))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"))
				.andExpect(jsonPath("$.available").value(100));
		assertThat(stockOf(STORE, PEN)).isEqualTo(100);
	}

	@Test
	void stocktakeAppliesOnlyTheDifferenceFoundWhenCounting() throws Exception {
		StocktakeDto opened = open(new StocktakeRequest(null, List.of(PEN, BOOK), "Kiểm kê quầy 1"));
		assertThat(opened.stocktakeId()).startsWith("PKK");
		assertThat(opened.status()).isEqualTo(StocktakeStatus.OPEN);
		assertThat(opened.lineCount()).isEqualTo(2);
		postJson(manager, "/api/stocktakes", new StocktakeRequest(ProductKind.BOOK, null, null))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("INVALID_DOCUMENT_STATUS"));

		StocktakeDto counted = count(opened.stocktakeId(), new CountLine(PEN, 95, null), new CountLine(BOOK, 10, null));
		assertThat(counted.countedCount()).isEqualTo(2);
		assertThat(counted.shortageQuantity()).isEqualTo(5);
		assertThat(counted.shortageValue()).isEqualTo(60_000);
		putJson(staff, "/api/stocktakes/" + opened.stocktakeId() + "/counts",
				new CountRequest(List.of(new CountLine(LOW_STOCK, 1, null)))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['lines[0].productId']").exists());

		postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.lines").exists()); // lệch chưa ghi lý do
		count(opened.stocktakeId(), new CountLine(PEN, 95, "Thất lạc"));
		setStock(STORE, PEN, 99); // bán 1 cây sau khi đếm
		postJson(staff, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isForbidden());

		StocktakeDto balanced = read(postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isOk()).andReturn(), StocktakeDto.class);
		assertThat(balanced.status()).isEqualTo(StocktakeStatus.BALANCED);
		assertThat(stockOf(STORE, PEN)).isEqualTo(94); // 99 hiện tại - 5 thiếu, không ghi đè thành 95
		assertThat(inventoryOf(PEN)).isEqualTo(94);
		assertThat(stockOf(STORE, BOOK)).isEqualTo(10);
		assertThat(row("select quantity, note from StockMovement where referenceID = ?", opened.stocktakeId()))
				.containsEntry("quantity", -5).containsEntry("note", "Thất lạc");
		putJson(staff, "/api/stocktakes/" + opened.stocktakeId() + "/counts",
				new CountRequest(List.of(new CountLine(PEN, 1, "x")))).andExpect(status().isConflict());
	}

	@Test
	void stocktakeNeverDrivesStockNegativeAndCanBeCancelled() throws Exception {
		StocktakeDto byKind = open(new StocktakeRequest(ProductKind.STATIONERY, null, null));
		assertThat(byKind.lineCount()).isEqualTo(1);
		assertThat(byKind.scope()).isEqualTo("Văn phòng phẩm");
		postJson(manager, "/api/stocktakes/" + byKind.stocktakeId() + "/cancel", Map.of()).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));

		StocktakeDto opened = open(new StocktakeRequest(null, List.of(LOW_STOCK), null));
		postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of())
				.andExpect(status().isBadRequest()); // chưa đếm gì
		count(opened.stocktakeId(), new CountLine(LOW_STOCK, 0, "Không tìm thấy trên kệ")); // sổ sách 2
		setStock(STORE, LOW_STOCK, 1); // trong lúc đó bán 1
		postJson(manager, "/api/stocktakes/" + opened.stocktakeId() + "/balance", Map.of()).andExpect(status().isOk());
		assertThat(stockOf(STORE, LOW_STOCK)).isZero();
	}

	@Test
	void writeOffTakesFromTheChosenBucketAtCost() throws Exception {
		jdbc.update("update StockLevel set damaged = 3 where storeID = ? and productID = ?", STORE, BOOK);
		postJson(staff, "/api/write-offs", new WriteOffRequest("Ngập nước", List.of(sellable(PEN, 1))))
				.andExpect(status().isForbidden());

		WriteOffDto writeOff = read(postJson(manager, "/api/write-offs", new WriteOffRequest("Ngập nước kho sau",
				List.of(new StockLineRequest(BOOK, 3, StockBucket.DAMAGED), sellable(PEN, 1))))
				.andExpect(status().isCreated()).andReturn(), WriteOffDto.class);
		assertThat(writeOff.writeOffId()).startsWith("PXH");
		assertThat(writeOff.total()).isEqualTo(3 * 65_000 + 12_000);
		assertThat(damagedOf(STORE, BOOK)).isZero();
		assertThat(inventoryOf(BOOK)).isEqualTo(10); // hàng lỗi không nằm trong tồn bán được
		assertThat(stockOf(STORE, PEN)).isEqualTo(99);
		assertThat(inventoryOf(PEN)).isEqualTo(99);

		postJson(manager, "/api/write-offs", new WriteOffRequest("Lại hỏng",
				List.of(new StockLineRequest(BOOK, 1, StockBucket.DAMAGED)))).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("INSUFFICIENT_STOCK"));
		getWith(manager, "/api/write-offs/" + writeOff.writeOffId()).andExpect(status().isOk())
				.andExpect(jsonPath("$.lines.length()").value(2));
		// Vai trò Nhân viên bán hàng không có quyền xem phiếu xuất huỷ (giống menu cũ).
		getWith(staff, "/api/write-offs/" + writeOff.writeOffId()).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
	}

	@Test
	void stockLevelsMovementsAndSummary() throws Exception {
		getWith(staff, "/api/stores").andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));

		// Nhân viên chỉ có quyền xem kho ở cửa hàng mình: chọn cửa hàng khác bị từ chối, không chọn thì là cửa hàng mình.
		getWith(staff, "/api/stock/levels?storeId=" + OTHER_STORE).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		getWith(staff, "/api/stock/levels").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(4)).andExpect(jsonPath("$.content[0].storeId").value(STORE));
		getWith(manager, "/api/stock/levels?storeId=" + OTHER_STORE + "&q=" + PEN).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].storeId").value(OTHER_STORE))
				.andExpect(jsonPath("$.content[0].onHand").value(0));
		putJson(manager, "/api/stock/levels/" + LOW_STOCK + "/min-quantity", new MinQuantityRequest(3))
				.andExpect(status().isOk());
		getWith(staff, "/api/stock/levels?lowOnly=true").andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(1)).andExpect(jsonPath("$.content[0].productId").value(LOW_STOCK));
		getWith(staff, "/api/stock/levels?kind=STATIONERY").andExpect(jsonPath("$.content[0].productId").value(PEN));

		WriteOffDto writeOff = read(postJson(manager, "/api/write-offs",
				new WriteOffRequest("Hỏng", List.of(sellable(PEN, 4)))).andReturn(), WriteOffDto.class);
		getWith(staff, "/api/stock/movements?productId=" + PEN).andExpect(status().isOk())
				.andExpect(jsonPath("$.totalElements").value(2)) // tồn đầu kỳ + xuất huỷ, mới nhất trước
				.andExpect(jsonPath("$.content[0].type").value("WRITE_OFF"))
				.andExpect(jsonPath("$.content[0].quantity").value(-4))
				.andExpect(jsonPath("$.content[0].balanceAfter").value(96))
				.andExpect(jsonPath("$.content[0].referenceId").value(writeOff.writeOffId()))
				.andExpect(jsonPath("$.content[1].type").value("OPENING"));
		getWith(login(OTHER_STORE_STAFF), "/api/stock/movements").andExpect(jsonPath("$.totalElements").value(0));

		LocalDate today = LocalDate.now(clock);
		List<StockSummaryDto> summary = json.readValue(getWith(manager, "/api/stock/summary?from={from}&to={to}",
				today, today).andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray(),
				new TypeReference<List<StockSummaryDto>>() {
				});
		assertThat(summary).filteredOn(s -> s.productId().equals(PEN)).singleElement().satisfies(s -> {
			assertThat(s.opening()).isEqualTo(100);
			assertThat(s.issued()).isEqualTo(4);
			assertThat(s.closing()).isEqualTo(96);
			assertThat(s.closingValue()).isEqualTo(96 * 12_000);
		});
		getWith(manager, "/api/stock/summary").andExpect(status().isBadRequest());
	}
}
