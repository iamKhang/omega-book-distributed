package com.omegabook.fx.screens.promotions.program;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;

/**
 * Kiểm tra biểu mẫu chương trình khuyến mãi trên máy (cùng lời nhắn với bản Swing) và dựng yêu cầu gửi server. Lỗi
 * theo tên trường của {@link PromotionRequest} để hiện dưới đúng ô. Không phụ thuộc JavaFX.
 */
public final class PromotionRules {

	/** Những gì người dùng đã nhập (chữ thô của các ô số). */
	public record Input(PromotionKind kind, String name, String description, DiscountType type, String discount,
			String maxDiscount, String minSubtotal, boolean membersOnly, CustomerRank minimumRank,
			boolean excludeDiscountedItems, boolean allowReturns, LocalDate start, LocalDate end, boolean allStores,
			List<String> storeIds, List<String> productIds) {

		public Input {
			storeIds = storeIds == null ? List.of() : List.copyOf(storeIds);
			productIds = productIds == null ? List.of() : List.copyOf(productIds);
		}
	}

	private PromotionRules() {
	}

	/** Sửa được (một phần hoặc toàn bộ): nháp, sắp diễn ra, đang diễn ra. */
	public static boolean editable(PromotionStatus status) {
		return status == PromotionStatus.DRAFT || status == PromotionStatus.SCHEDULED
				|| status == PromotionStatus.RUNNING;
	}

	/** Phần trăm, chấp nhận dấu phẩy hoặc chấm thập phân ("12,5" hoặc "12.5") và dấu %. */
	public static Double percent(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		try {
			double value = Double.parseDouble(text.trim().replace("%", "").replace(" ", "").replace(',', '.'));
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Mức giảm theo cách giảm: phần trăm hoặc số tiền; {@code null} nếu trống hoặc sai. */
	public static Double discount(DiscountType type, String text) {
		return type == DiscountType.PERCENT ? percent(text) : Formats.parseMoney(text);
	}

	/** Giảm tối đa: chỉ khuyến mãi hoá đơn giảm %; trống là không giới hạn. */
	public static Double maxDiscount(Input in) {
		if (in.kind() != PromotionKind.ORDER || in.type() != DiscountType.PERCENT || blank(in.maxDiscount())) {
			return null;
		}
		return Formats.parseMoney(in.maxDiscount());
	}

	/** Đơn tối thiểu: trống là 0; {@code null} nếu sai. */
	public static Double minSubtotal(Input in) {
		if (in.kind() != PromotionKind.ORDER || blank(in.minSubtotal())) {
			return 0.0;
		}
		return Formats.parseMoney(in.minSubtotal());
	}

	/** Lỗi theo trường (thứ tự như trên biểu mẫu), rỗng nếu hợp lệ. */
	public static Map<String, String> validate(Input in) {
		Map<String, String> errors = new LinkedHashMap<>();
		String name = in.name() == null ? "" : in.name().trim();
		if (name.isEmpty()) {
			errors.put("name", "Vui lòng nhập tên chương trình");
		} else if (name.length() > 200) {
			errors.put("name", "Tên chương trình tối đa 200 kí tự");
		}
		if (in.description() != null && in.description().trim().length() > 500) {
			errors.put("description", "Mô tả tối đa 500 kí tự");
		}
		Double discount = discount(in.type(), in.discount());
		if (discount == null || discount <= 0) {
			errors.put("discount", "Mức giảm phải là số lớn hơn 0");
		} else if (in.type() == DiscountType.PERCENT && discount > 100) {
			errors.put("discount", "Mức giảm theo % không được lớn hơn 100");
		}
		if (in.kind() == PromotionKind.ORDER) {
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
		}
		if (in.start() == null) {
			errors.put("startedDate", "Vui lòng chọn ngày bắt đầu");
		}
		if (in.end() == null) {
			errors.put("endedDate", "Vui lòng chọn ngày kết thúc");
		} else if (in.start() != null && in.end().isBefore(in.start())) {
			errors.put("endedDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		if (!in.allStores() && in.storeIds().isEmpty()) {
			errors.put("storeIds", "Hãy chọn ít nhất một cửa hàng");
		}
		if (in.kind() == PromotionKind.PRODUCT && in.productIds().isEmpty()) {
			errors.put("productIds", "Hãy thêm sản phẩm cho chương trình");
		}
		return errors;
	}

	/** Yêu cầu gửi server (gọi sau khi {@link #validate} rỗng). */
	public static PromotionRequest request(Input in) {
		boolean order = in.kind() == PromotionKind.ORDER;
		boolean members = order && in.membersOnly();
		String description = in.description() == null || in.description().isBlank() ? null : in.description().trim();
		return new PromotionRequest(in.name().trim(), description, in.kind(), in.type(),
				discount(in.type(), in.discount()), maxDiscount(in), order ? minSubtotal(in) : 0, members,
				members ? in.minimumRank() : null, order && in.excludeDiscountedItems(),
				!order && in.allowReturns(), in.start(), in.end(), in.allStores() ? List.of() : in.storeIds(),
				order ? List.of() : in.productIds());
	}

	/** Câu xem trước của những gì đang nhập (ô sai thì bỏ qua phần đó). */
	public static PromotionText.Draft draft(Input in, List<String> storeNames) {
		Double min = minSubtotal(in);
		return new PromotionText.Draft(in.kind(), in.type(), discount(in.type(), in.discount()), maxDiscount(in),
				min == null ? 0 : min, in.kind() == PromotionKind.ORDER && in.membersOnly(), in.minimumRank(),
				in.excludeDiscountedItems(), in.allowReturns(), in.start(), in.end(), in.allStores(), storeNames,
				in.productIds().size());
	}

	private static boolean blank(String text) {
		return text == null || text.isBlank();
	}
}
