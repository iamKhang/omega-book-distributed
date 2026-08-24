package com.omegabook.fx.screens.promotions.voucher;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.fx.screens.promotions.program.PromotionRules;

/**
 * Kiểm tra biểu mẫu đợt phát hành voucher trên máy (cùng lời nhắn với bản Swing) và dựng yêu cầu gửi server. Đợt nháp
 * sửa được mọi thứ (tiền tố bị khoá khi đợt đã có mã); đợt đã kích hoạt chỉ đổi tên, mô tả, ngày kết thúc, các trường
 * khác giữ đúng như server đang lưu. Lỗi theo tên trường của {@link VoucherBatchRequest}. Không phụ thuộc JavaFX.
 */
public final class VoucherRules {

	/** Phần ngẫu nhiên mẫu để hiện ví dụ mã theo tiền tố đang gõ. */
	static final String SAMPLE_BODY = "K7QM8XPA";

	/** Những gì người dùng đã nhập (chữ thô của các ô số). */
	public record Input(String name, String description, String prefix, DiscountType type, String discount,
			String maxDiscount, String minSubtotal, boolean membersOnly, CustomerRank minimumRank,
			boolean combineWithOrderPromotion, boolean excludeDiscountedItems, boolean customerBound, LocalDate start,
			LocalDate end, String validDays, boolean allStores, List<String> storeIds) {

		public Input {
			storeIds = storeIds == null ? List.of() : List.copyOf(storeIds);
		}
	}

	private VoucherRules() {
	}

	/** Sửa được (một phần hoặc toàn bộ): nháp, đang chạy, hết hạn. Đợt đã dừng không sửa được. */
	public static boolean editable(VoucherBatchStatus status) {
		return status == VoucherBatchStatus.DRAFT || status == VoucherBatchStatus.ACTIVE
				|| status == VoucherBatchStatus.ENDED;
	}

	/** Lí do tiền tố không dùng được, hoặc ví dụ mã sẽ sinh ra ("Ví dụ mã: TET26-K7QM-8XPA-R"). */
	public static String prefixHint(String prefix) {
		String problem = VoucherCodes.prefixProblem(prefix);
		if (problem != null) {
			return problem;
		}
		return "Ví dụ mã: " + example(prefix);
	}

	public static String example(String prefix) {
		String body = VoucherCodes.normalizePrefix(prefix) + SAMPLE_BODY;
		return VoucherCodes.format(body + VoucherCodes.checkChar(body));
	}

	public static Double discount(Input in) {
		return PromotionRules.discount(in.type(), in.discount());
	}

	public static Double maxDiscount(Input in) {
		return in.type() != DiscountType.PERCENT || blank(in.maxDiscount()) ? null
				: Formats.parseMoney(in.maxDiscount());
	}

	public static Double minSubtotal(Input in) {
		return blank(in.minSubtotal()) ? Double.valueOf(0) : Formats.parseMoney(in.minSubtotal());
	}

	/** Số ngày dùng; {@code null} khi trống; -1 khi sai. */
	public static Integer validDays(Input in) {
		if (blank(in.validDays())) {
			return null;
		}
		Integer days = Formats.parseInt(in.validDays());
		return days == null ? -1 : days;
	}

	/**
	 * Lỗi theo trường, rỗng nếu hợp lệ.
	 *
	 * @param editing đợt đang sửa ({@code null}: đợt mới)
	 */
	public static Map<String, String> validate(Input in, VoucherBatchDto editing, VoucherBatchStatus status,
			boolean prefixFrozen, LocalDate today) {
		Map<String, String> errors = new LinkedHashMap<>();
		String name = in.name() == null ? "" : in.name().trim();
		if (name.isEmpty()) {
			errors.put("name", "Vui lòng nhập tên đợt phát hành");
		} else if (name.length() > 200) {
			errors.put("name", "Tên đợt tối đa 200 kí tự");
		}
		if (in.description() != null && in.description().trim().length() > 500) {
			errors.put("description", "Mô tả tối đa 500 kí tự");
		}
		if (limited(editing, status)) {
			if (in.end() == null && editing.validDays() == null) {
				errors.put("endDate", "Đợt không có số ngày dùng nên phải có ngày kết thúc");
			} else if (in.end() != null && editing.startDate() != null && in.end().isBefore(editing.startDate())) {
				errors.put("endDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
			} else if (in.end() != null && !in.end().equals(editing.endDate()) && in.end().isBefore(today)) {
				errors.put("endDate", "Ngày kết thúc mới không được trước hôm nay");
			}
			return errors;
		}
		if (!prefixFrozen) {
			String prefixProblem = VoucherCodes.prefixProblem(in.prefix());
			if (prefixProblem != null) {
				errors.put("prefix", prefixProblem);
			}
		}
		Double discount = discount(in);
		if (discount == null || discount <= 0) {
			errors.put("discount", "Mức giảm phải là số lớn hơn 0");
		} else if (in.type() == DiscountType.PERCENT && discount > 100) {
			errors.put("discount", "Mức giảm theo % không được lớn hơn 100");
		}
		if (in.type() == DiscountType.PERCENT && !blank(in.maxDiscount())) {
			Double max = maxDiscount(in);
			if (max == null || max <= 0) {
				errors.put("maxDiscount", "Giảm tối đa phải là số tiền lớn hơn 0");
			}
		}
		Double min = minSubtotal(in);
		if (min == null || min < 0) {
			errors.put("minSubtotal", "Đơn tối thiểu phải là số tiền không âm");
		}
		Integer days = validDays(in);
		if (days != null && (days <= 0 || days > 3650)) {
			errors.put("validDays", "Số ngày dùng phải là số nguyên từ 1 đến 3650");
		}
		if (in.end() == null && days == null) {
			errors.put("endDate", "Hãy chọn ngày kết thúc của đợt hoặc nhập số ngày dùng của mã");
		} else if (in.start() != null && in.end() != null && in.end().isBefore(in.start())) {
			errors.put("endDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		} else if (in.end() != null && in.end().isBefore(today)) {
			errors.put("endDate", "Ngày kết thúc không được trước hôm nay");
		}
		if (!in.allStores() && in.storeIds().isEmpty()) {
			errors.put("storeIds", "Hãy chọn ít nhất một cửa hàng");
		}
		return errors;
	}

	/** Đợt đã kích hoạt: chỉ đổi tên, mô tả, ngày kết thúc. */
	public static boolean limited(VoucherBatchDto editing, VoucherBatchStatus status) {
		return editing != null && status != VoucherBatchStatus.DRAFT;
	}

	/**
	 * Yêu cầu gửi server (gọi sau khi {@link #validate} rỗng). Đợt đã kích hoạt giữ mọi trường như server đang lưu
	 * ({@code editing}, {@code editingStoreIds}), chỉ thay tên, mô tả, ngày kết thúc.
	 */
	public static VoucherBatchRequest request(Input in, VoucherBatchDto editing, VoucherBatchStatus status,
			boolean prefixFrozen, List<String> editingStoreIds) {
		String description = blank(in.description()) ? null : in.description().trim();
		String name = in.name().trim();
		if (limited(editing, status)) {
			VoucherBatchDto b = editing;
			return new VoucherBatchRequest(name, description, b.prefix(), b.discountType(), b.discount(),
					b.maxDiscount(), b.minSubtotal(), b.membersOnly(), b.minimumRank(), b.combineWithOrderPromotion(),
					b.excludeDiscountedItems(), b.customerBound(), b.startDate(), in.end(), b.validDays(),
					editingStoreIds);
		}
		String prefix = prefixFrozen && editing != null ? editing.prefix() : VoucherCodes.normalizePrefix(in.prefix());
		Double min = minSubtotal(in);
		return new VoucherBatchRequest(name, description, prefix == null || prefix.isEmpty() ? null : prefix,
				in.type(), discount(in), maxDiscount(in), min == null ? 0 : min, in.membersOnly(),
				in.membersOnly() ? in.minimumRank() : null, in.combineWithOrderPromotion(),
				in.excludeDiscountedItems(), in.customerBound(), in.start(), in.end(), validDays(in),
				in.allStores() ? List.of() : in.storeIds());
	}

	/** Đợt "như đang soạn" để viết câu xem trước bằng {@code VoucherText} (ô sai thì coi như trống). */
	public static VoucherBatchDto draft(Input in) {
		Double discount = discount(in);
		Double min = minSubtotal(in);
		Integer days = validDays(in);
		return new VoucherBatchDto(null, in.name(), VoucherCodes.normalizePrefix(in.prefix()), in.type(),
				discount == null ? 0 : discount, maxDiscount(in), min == null ? 0 : min, in.membersOnly(),
				in.minimumRank(), in.combineWithOrderPromotion(), in.excludeDiscountedItems(), in.customerBound(),
				in.start(), in.end(), days == null || days <= 0 ? null : days);
	}

	private static boolean blank(String text) {
		return text == null || text.isBlank();
	}
}
