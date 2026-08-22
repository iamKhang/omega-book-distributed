package com.omegabook.fx.screens.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StocktakeStatus;
import com.omegabook.common.enums.TransferStatus;
import com.omegabook.fx.ui.Tone;

/** Quy tắc nhỏ của màn hình Kho: trạng thái tồn, tồn tối thiểu, khoảng ngày báo cáo, các bước trạng thái, màu. */
class StockRulesTest {

	private static StockLevelDto level(int onHand, int min, boolean low) {
		return new StockLevelDto(StockData.HOME, "SP01", "Sách 1", ProductKind.BOOK, 100000, 60000, onHand, 0, min, 0,
				low);
	}

	@Test
	void stockStateFollowsMinimum() {
		assertEquals("Cần nhập", StockLevelsView.state(level(1, 5, true)));
		assertEquals("Đủ hàng", StockLevelsView.state(level(9, 5, false)));
		assertEquals("Không theo dõi", StockLevelsView.state(level(9, 0, false)));
	}

	@Test
	void minQuantityMustBeWholeNumberInRange() {
		assertNull(StockLevelsView.minError("0"));
		assertNull(StockLevelsView.minError(" 25 "));
		assertEquals("Tồn tối thiểu phải là số nguyên", StockLevelsView.minError("2,5"));
		assertEquals("Tồn tối thiểu từ 0 đến 100.000", StockLevelsView.minError("-1"));
		assertEquals("Tồn tối thiểu từ 0 đến 100.000", StockLevelsView.minError("100001"));
	}

	@Test
	void summaryRangeNeedsBothDatesInOrder() {
		LocalDate today = LocalDate.of(2026, 12, 15);
		assertEquals("Chọn khoảng ngày báo cáo", StockCardView.Summary.rangeError(null, today));
		assertEquals("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc",
				StockCardView.Summary.rangeError(today, today.minusDays(1)));
		assertNull(StockCardView.Summary.rangeError(today, today));
	}

	@Test
	void signedNumbers() {
		assertEquals("+3", StockParts.signed(3));
		assertEquals("−2", StockParts.signed(-2));
		assertEquals("0", StockParts.signed(0));
		assertEquals("", StockParts.blankZero(0));
	}

	private static List<String> labels(List<StatusTimeline.Step> steps) {
		return steps.stream().map(step -> step.label() + ":" + step.state()).toList();
	}

	@Test
	void purchaseOrderTimeline() {
		var lines = List.of(StockData.line("SP01", 10, 4, 50000));
		assertEquals(List.of("Nháp:ACTIVE", "Đã đặt:PENDING", "Nhận một phần:PENDING", "Hoàn tất:PENDING"),
				labels(StatusTimeline.purchaseOrder(StockData.order("DH01", PurchaseOrderStatus.DRAFT, StockData.HOME,
						lines, List.of()))));
		assertEquals(List.of("Nháp:DONE", "Đã đặt:DONE", "Nhận một phần:ACTIVE", "Hoàn tất:PENDING"),
				labels(StatusTimeline.purchaseOrder(StockData.order("DH01", PurchaseOrderStatus.RECEIVING,
						StockData.HOME, lines, List.of()))));
		assertEquals(List.of("Nháp:DONE", "Đã đặt:DONE", "Đã huỷ:STOPPED"),
				labels(StatusTimeline.purchaseOrder(StockData.order("DH01", PurchaseOrderStatus.CANCELLED,
						StockData.HOME, lines, List.of()))));
		assertEquals(List.of("Nháp:DONE", "Đã đặt:DONE", "Nhận một phần:DONE", "Đã đóng:CLOSED"),
				labels(StatusTimeline.purchaseOrder(StockData.order("DH01", PurchaseOrderStatus.CLOSED,
						StockData.HOME, lines, List.of()))));
	}

	@Test
	void transferAndStocktakeTimelines() {
		var lines = List.of(new TransferLineDto("SP01", "Sách 1", 5, null, null));
		assertEquals(List.of("Xuất kho:DONE", "Đang chuyển:ACTIVE", "Đã nhận:PENDING"), labels(StatusTimeline
				.transfer(StockData.transfer("CK01", TransferStatus.IN_TRANSIT, StockData.HOME, StockData.OTHER, lines))));
		assertEquals(List.of("Xuất kho:DONE", "Đã huỷ:STOPPED"), labels(StatusTimeline
				.transfer(StockData.transfer("CK01", TransferStatus.CANCELLED, StockData.HOME, StockData.OTHER, lines))));
		assertEquals(List.of("Mở phiếu:DONE", "Đếm xong:DONE", "Đã cân bằng:DONE"), labels(StatusTimeline.stocktake(
				StockData.stocktake("KK01", StocktakeStatus.BALANCED, StockData.HOME, List.of()))));
	}

	@Test
	void movementTones() {
		assertEquals(Tone.SUCCESS, Tones.movement(MovementType.PURCHASE_RECEIPT));
		assertEquals(Tone.DANGER, Tones.movement(MovementType.SALE));
		assertEquals(Tone.INFO, Tones.movement(MovementType.STOCKTAKE));
		assertEquals(Tone.WARNING, Tones.transfer(TransferStatus.IN_TRANSIT));
	}
}
