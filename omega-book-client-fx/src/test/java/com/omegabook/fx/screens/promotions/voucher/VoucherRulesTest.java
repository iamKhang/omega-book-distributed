package com.omegabook.fx.screens.promotions.voucher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.voucher.VoucherCodes;

/** Kiểm tra biểu mẫu đợt voucher, câu xem trước, kiểm tra số mã, khoảng mã, mã để in, chuỗi tra mã. */
class VoucherRulesTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 15);

	private static VoucherRules.Input input(String prefix, String discount, String end, String days) {
		return new VoucherRules.Input("Tết 2026", null, prefix, DiscountType.PERCENT, discount, "30.000", "200.000",
				true, CustomerRank.GOLD, true, false, false, TODAY, end == null ? null : LocalDate.parse(end), days,
				false, List.of("CH01"));
	}

	static VoucherBatchDto batch(Integer validDays, LocalDate end) {
		return new VoucherBatchDto("DV01", "Tết", "TET26", DiscountType.PRICE, 50000, null, 0, false, null, false,
				false, false, TODAY.minusDays(10), end, validDays);
	}

	@Test
	void validNewBatchBuildsRequest() {
		VoucherRules.Input in = input(" tet26 ", "10", "2026-12-31", "30");
		assertTrue(VoucherRules.validate(in, null, null, false, TODAY).isEmpty());
		VoucherBatchRequest r = VoucherRules.request(in, null, null, false, List.of());
		assertEquals("TET26", r.prefix());
		assertEquals(10.0, r.discount());
		assertEquals(30000.0, r.maxDiscount());
		assertEquals(200000.0, r.minSubtotal());
		assertEquals(CustomerRank.GOLD, r.minimumRank());
		assertEquals(30, r.validDays());
		assertEquals(List.of("CH01"), r.storeIds());
		VoucherBatchRequest empty = VoucherRules.request(input("", "10", "2026-12-31", ""), null, null, false,
				List.of());
		assertNull(empty.prefix(), "tiền tố trống gửi null");
		assertNull(empty.validDays());
	}

	@Test
	void fieldErrorsUseServerNames() {
		Map<String, String> errors = VoucherRules.validate(new VoucherRules.Input(" ", null, "SP1", DiscountType.PERCENT,
				"150", "0", "-1", false, null, false, false, false, TODAY, null, "0", false, List.of()), null, null,
				false, TODAY);
		assertEquals("Vui lòng nhập tên đợt phát hành", errors.get("name"));
		assertEquals(VoucherCodes.prefixProblem("SP1"), errors.get("prefix"));
		assertEquals("Mức giảm theo % không được lớn hơn 100", errors.get("discount"));
		assertEquals("Giảm tối đa phải là số tiền lớn hơn 0", errors.get("maxDiscount"));
		assertEquals("Đơn tối thiểu phải là số tiền không âm", errors.get("minSubtotal"));
		assertEquals("Số ngày dùng phải là số nguyên từ 1 đến 3650", errors.get("validDays"));
		assertEquals("Hãy chọn ít nhất một cửa hàng", errors.get("storeIds"));

		assertEquals("Hãy chọn ngày kết thúc của đợt hoặc nhập số ngày dùng của mã",
				VoucherRules.validate(input("", "10", null, ""), null, null, false, TODAY).get("endDate"));
		assertEquals("Ngày kết thúc phải từ ngày bắt đầu trở đi",
				VoucherRules.validate(input("", "10", "2026-12-14", ""), null, null, false, TODAY).get("endDate"));
		VoucherRules.Input past = new VoucherRules.Input("A", null, "", DiscountType.PRICE, "1", "", "", false, null,
				false, false, false, TODAY.minusDays(5), TODAY.minusDays(1), "", true, List.of());
		assertEquals("Ngày kết thúc không được trước hôm nay",
				VoucherRules.validate(past, null, null, false, TODAY).get("endDate"));
		assertTrue(VoucherRules.validate(input("", "10", null, "30"), null, null, false, TODAY).isEmpty(),
				"chỉ cần số ngày dùng");
		assertFalse(VoucherRules.validate(input("I0", "10", null, "30"), null, null, true, TODAY)
				.containsKey("prefix"), "tiền tố đã khoá không kiểm tra lại");
	}

	@Test
	void activatedBatchOnlyChangesNameDescriptionEnd() {
		VoucherBatchDto old = batch(null, TODAY.minusDays(1));
		VoucherRules.Input in = new VoucherRules.Input("Tết mới", "Mô tả", "XYZ", DiscountType.PERCENT, "99", "", "",
				true, CustomerRank.DIAMOND, true, true, true, TODAY, TODAY.minusDays(1), "", false, List.of());
		assertTrue(VoucherRules.validate(in, old, VoucherBatchStatus.ACTIVE, true, TODAY).isEmpty(),
				"giữ nguyên ngày kết thúc cũ (dù đã qua) thì vẫn lưu được");
		VoucherBatchRequest r = VoucherRules.request(in, old, VoucherBatchStatus.ACTIVE, true, List.of("CH01"));
		assertEquals("Tết mới", r.name());
		assertEquals("TET26", r.prefix());
		assertEquals(DiscountType.PRICE, r.discountType());
		assertEquals(50000.0, r.discount());
		assertFalse(r.membersOnly());
		assertEquals(List.of("CH01"), r.storeIds());

		VoucherRules.Input noEnd = new VoucherRules.Input("A", null, "", DiscountType.PRICE, "1", "", "", false, null,
				false, false, false, TODAY, null, "", true, List.of());
		assertEquals("Đợt không có số ngày dùng nên phải có ngày kết thúc",
				VoucherRules.validate(noEnd, old, VoucherBatchStatus.ACTIVE, true, TODAY).get("endDate"));
		VoucherRules.Input past = new VoucherRules.Input("A", null, "", DiscountType.PRICE, "1", "", "", false, null,
				false, false, false, TODAY, TODAY.minusDays(2), "", true, List.of());
		assertEquals("Ngày kết thúc mới không được trước hôm nay",
				VoucherRules.validate(past, old, VoucherBatchStatus.ACTIVE, true, TODAY).get("endDate"));
		assertTrue(VoucherRules.editable(VoucherBatchStatus.ENDED));
		assertFalse(VoucherRules.editable(VoucherBatchStatus.STOPPED));
	}

	@Test
	void prefixHintShowsExampleCode() {
		String hint = VoucherRules.prefixHint("tet26");
		assertTrue(hint.startsWith("Ví dụ mã: TET2"), hint);
		String code = VoucherRules.example("TET26");
		assertTrue(VoucherCodes.isWellFormed(VoucherCodes.normalize(code)), code);
		assertEquals(VoucherCodes.prefixProblem("OOO"), VoucherRules.prefixHint("OOO"));
	}

	@Test
	void previewSentence() {
		VoucherBatchDto draft = VoucherRules.draft(input("TET26", "10", "2026-12-31", "30"));
		assertEquals("Mỗi mã giảm 10% (tối đa " + Formats.money(30000) + ") cho đơn từ " + Formats.money(200000)
				+ " tại 2 cửa hàng", VoucherPreview.headline(draft, false, List.of("A", "B")));
		assertEquals("Mỗi mã giảm " + Formats.money(50000) + " cho mọi đơn trên toàn chuỗi",
				VoucherPreview.headline(batch(null, TODAY), true, List.of()));
		assertEquals("Nhập mức giảm để xem trước đợt voucher",
				VoucherPreview.headline(VoucherRules.draft(input("", "", null, "")), true, List.of()));
		List<String> lines = VoucherPreview.details(draft);
		assertTrue(lines.get(0).startsWith("Thành viên từ hạng"), lines.toString());
		assertTrue(lines.get(1).startsWith("Hạn dùng: Từ 15/12/2026 đến 31/12/2026; 30 ngày"), lines.toString());
		assertEquals("Chọn ngày kết thúc hoặc số ngày dùng của mã",
				VoucherPreview.details(VoucherRules.draft(new VoucherRules.Input("A", null, "", DiscountType.PRICE,
						"1", "", "", false, null, false, false, false, null, null, "", true, List.of()))).get(1));
	}

	@Test
	void countsText() {
		VoucherCodeCounts counts = new VoucherCodeCounts(500, 300, 150, 30, 15, 5);
		assertEquals("500 mã · 300 chưa phát hành · 30 đã dùng · 5 đã huỷ", VoucherPreview.progress(counts));
		assertEquals("Chưa có mã", VoucherPreview.progress(VoucherCodeCounts.EMPTY));
		assertEquals("500 mã: 300 chưa phát hành, 150 đã phát hành, 30 đã dùng, 15 hết hạn, 5 đã huỷ",
				VoucherPreview.counts(counts));
	}

	@Test
	void quantityRangeAndLookupInput() {
		assertNull(CodeDialogs.quantityProblem("1.000"));
		assertEquals("Số mã phải là số nguyên", CodeDialogs.quantityProblem("nhiều"));
		assertEquals("Mỗi lần sinh từ 1 đến 10.000 mã", CodeDialogs.quantityProblem("10001"));
		assertEquals("Mỗi lần sinh từ 1 đến 10.000 mã", CodeDialogs.quantityProblem("0"));
		assertEquals("Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)",
				CodeDialogs.rangeProblem("TET26-****", "TET26-AAAA"));
		assertNull(CodeDialogs.rangeProblem("A", "B"));
		assertEquals("Nhập mã voucher cần tra", LookupDialog.inputProblem(" "));
		assertEquals(VoucherCodes.checkInput("SP0001").message(), LookupDialog.inputProblem("SP0001"));
		assertNull(LookupDialog.inputProblem(VoucherRules.example("TET26")));
	}

	@Test
	void printableCodes() {
		List<VoucherCodeDto> all = List.of(code(1, VoucherCodeStatus.NEW), code(2, VoucherCodeStatus.ISSUED),
				code(3, VoucherCodeStatus.USED), code(4, VoucherCodeStatus.CANCELLED));
		assertEquals(List.of(1L, 2L), BatchPanel.printable(all, Set.of()).stream().map(VoucherCodeDto::codeId).toList());
		assertEquals(List.of(2L),
				BatchPanel.printable(all, Set.of(2L, 3L)).stream().map(VoucherCodeDto::codeId).toList());
	}

	static VoucherCodeDto code(long id, VoucherCodeStatus status) {
		return new VoucherCodeDto(id, "TET26-AAAA-" + id, false, VoucherCodeSource.GENERATED, status, null, null, null,
				null, LocalDateTime.of(2026, 12, 1, 8, 0), null, null, null, null, null, null, null, null, null);
	}
}
