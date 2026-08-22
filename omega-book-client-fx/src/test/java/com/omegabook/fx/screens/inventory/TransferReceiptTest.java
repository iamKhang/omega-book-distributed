package com.omegabook.fx.screens.inventory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.inventory.ReceiveLineRequest;
import com.omegabook.common.dto.inventory.TransferLineDto;
import com.omegabook.common.enums.TransferStatus;

/** Nhận hàng chuyển kho: mặc định đủ, thiếu cần ghi chú, không nhận quá số chuyển. */
class TransferReceiptTest {

	private static TransferReceipt receipt() {
		return new TransferReceipt(StockData.transfer("CK01", TransferStatus.IN_TRANSIT, StockData.OTHER,
				StockData.HOME, List.of(new TransferLineDto("SP01", "Sách 1", 5, null, null),
						new TransferLineDto("SP02", "Sách 2", 2, null, null))));
	}

	@Test
	void defaultsToSentQuantity() {
		TransferReceipt receipt = receipt();
		assertNull(receipt.validate());
		assertEquals(7, receipt.sent());
		assertEquals(7, receipt.received());
		assertEquals(0, receipt.shortage());
		assertEquals(List.of(new ReceiveLineRequest("SP01", 5, null), new ReceiveLineRequest("SP02", 2, null)),
				receipt.request(" ").lines());
	}

	@Test
	void shortageNeedsNote() {
		TransferReceipt receipt = receipt();
		receipt.lines().get(0).received.set(3);
		assertEquals(2, receipt.shortage());
		TransferReceipt.Problem problem = receipt.validate();
		assertEquals(0, problem.index());
		assertEquals("SP01 nhận thiếu 2, cần ghi chú lí do", problem.message());
		receipt.lines().get(0).note.set("Rách bao bì, thất lạc");
		assertNull(receipt.validate());
		assertEquals("Rách bao bì, thất lạc", receipt.request("Đã kiểm").lines().get(0).note());
		assertEquals("Đã kiểm", receipt.request("Đã kiểm").note());
	}

	@Test
	void rejectsOutOfRange() {
		TransferReceipt receipt = receipt();
		receipt.lines().get(1).received.set(3);
		assertEquals("Số thực nhận của SP02 phải từ 0 đến 2", receipt.validate().message());
		receipt.lines().get(1).received.set(-1);
		assertEquals("Số thực nhận của SP02 phải từ 0 đến 2", receipt.validate().message());
		receipt.lines().get(1).received.set(null);
		assertEquals(1, receipt.validate().index());
	}
}
