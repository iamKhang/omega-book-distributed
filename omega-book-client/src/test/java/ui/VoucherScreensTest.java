package ui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.client.print.VoucherFixtures;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.voucher.VoucherCodes;

class VoucherScreensTest {

	@Test
	void prefixHintShowsSampleOrProblem() {
		String body = "TET26" + "K7QM8XPA";
		assertEquals("Ví dụ mã: " + VoucherCodes.format(body + VoucherCodes.checkChar(body)),
				VoucherBatchEditor.prefixHint("tet26"));
		assertTrue(VoucherBatchEditor.prefixHint("").startsWith("Ví dụ mã: "));
		assertEquals("Tiền tố tối đa 6 kí tự", VoucherBatchEditor.prefixHint("ABCDEFG"));
		assertEquals("Tiền tố chỉ gồm chữ số 2-9 và chữ cái trừ I, L, O", VoucherBatchEditor.prefixHint("OL1"));
		assertTrue(VoucherBatchEditor.prefixHint("SP2").contains("mã sản phẩm"));
	}

	@Test
	void stoppedBatchIsNotEditable() {
		assertTrue(VoucherBatchEditor.editable(VoucherBatchStatus.DRAFT));
		assertTrue(VoucherBatchEditor.editable(VoucherBatchStatus.ACTIVE));
		assertTrue(VoucherBatchEditor.editable(VoucherBatchStatus.ENDED));
		assertFalse(VoucherBatchEditor.editable(VoucherBatchStatus.STOPPED));
	}

	@Test
	void printsOnlyUsableCodesOfSelection() {
		VoucherCodeDto fresh = VoucherFixtures.code(1, "A", VoucherCodeStatus.NEW, false);
		VoucherCodeDto issued = VoucherFixtures.code(2, "B", VoucherCodeStatus.ISSUED, false);
		VoucherCodeDto used = VoucherFixtures.code(3, "C", VoucherCodeStatus.USED, false);
		VoucherCodeDto cancelled = VoucherFixtures.code(4, "D", VoucherCodeStatus.CANCELLED, false);
		List<VoucherCodeDto> all = List.of(fresh, issued, used, cancelled);

		assertEquals(List.of(fresh, issued), Voucher_GUI.printable(all, Set.of()));
		assertEquals(List.of(issued), Voucher_GUI.printable(all, Set.of(2L, 3L)));
	}

	@Test
	void describesStoresAndCounts() {
		assertEquals("Toàn chuỗi", Voucher_GUI.where(true, List.of("CH1")));
		assertEquals("Quận 1, Quận 3", Voucher_GUI.where(false, List.of("Quận 1", "Quận 3")));
		assertEquals("10 mã: 4 chưa phát hành, 3 đã phát hành, 1 đã dùng, 1 hết hạn, 1 đã huỷ",
				Voucher_GUI.countsText(new VoucherCodeCounts(10, 4, 3, 1, 1, 1)));
	}

	@Test
	void orderDetailShowsVoucher() {
		assertEquals("Không", OrderManagement_GUI.voucherText(null, 0));
		assertEquals("TET26-K7QM-8XPA-R (-30.000 ₫)",
				OrderManagement_GUI.voucherText("TET26-K7QM-8XPA-R", 30_000).replaceAll("[\\u00a0\\u202f]", " "));
	}
}
