package com.omegabook.fx.screens.promotions.program;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.fx.ui.Tone;

/**
 * Câu chữ của chương trình khuyến mãi: mức giảm, đối tượng, thời gian, nơi áp dụng, và câu xem trước "chương trình
 * này làm gì" ("Giảm 10% tối đa 50.000 ₫ cho đơn từ 300.000 ₫ tại 3 cửa hàng"). Không phụ thuộc JavaFX.
 */
public final class PromotionText {

	/**
	 * Những gì cần để viết câu xem trước (từ biểu mẫu đang soạn hoặc từ chương trình đã lưu).
	 *
	 * @param discount    {@code null} khi chưa nhập hoặc nhập sai
	 * @param storeNames  tên cửa hàng đã chọn (bỏ qua khi {@code allStores})
	 * @param products    số sản phẩm (khuyến mãi sản phẩm)
	 */
	public record Draft(PromotionKind kind, DiscountType type, Double discount, Double maxDiscount,
			double minSubtotal, boolean membersOnly, CustomerRank minimumRank, boolean excludeDiscountedItems,
			boolean allowReturns, LocalDate start, LocalDate end, boolean allStores, List<String> storeNames,
			int products) {

		public Draft {
			storeNames = storeNames == null ? List.of() : List.copyOf(storeNames);
		}

		public static Draft of(PromotionDetailDto detail) {
			PromotionDto p = detail.promotion();
			return new Draft(p.kind(), p.discountType(), p.discount(), p.maxDiscount(), p.minSubtotal(),
					p.membersOnly(), p.minimumRank(), p.excludeDiscountedItems(), p.allowReturns(), p.startedDate(),
					p.endedDate(), detail.allStores(), detail.stores().stream().map(StoreDto::name).toList(),
					detail.products().size());
		}
	}

	private PromotionText() {
	}

	/** Số gọn: 10 thành "10", 12,5 giữ phần lẻ. */
	public static String number(double value) {
		return Formats.decimal(value, 2);
	}

	/** Mức giảm ngắn: "10%", "20.000 ₫", "Đồng giá 49.000 ₫". */
	public static String discount(PromotionDto promotion) {
		return discount(promotion.discountType(), promotion.discount());
	}

	public static String discount(DiscountType type, double value) {
		return switch (type) {
		case PERCENT -> number(value) + "%";
		case PRICE -> Formats.money(value);
		case FIXED_PRICE -> "Đồng giá " + Formats.money(value);
		};
	}

	/** Điều kiện ngắn trong danh sách: số sản phẩm, hoặc đơn tối thiểu và giảm tối đa. */
	public static String conditions(PromotionSummaryDto item) {
		PromotionDto p = item.promotion();
		if (p.kind() == PromotionKind.PRODUCT) {
			return Formats.number(item.productCount()) + " sản phẩm";
		}
		List<String> parts = new ArrayList<>();
		parts.add(p.minSubtotal() > 0 ? "Đơn từ " + Formats.money(p.minSubtotal()) : "Mọi đơn");
		if (p.maxDiscount() != null) {
			parts.add("tối đa " + Formats.money(p.maxDiscount()));
		}
		if (p.membersOnly()) {
			parts.add(audience(p.membersOnly(), p.minimumRank()).toLowerCase(Formats.VIETNAM));
		}
		return String.join(" · ", parts);
	}

	public static String audience(boolean membersOnly, CustomerRank rank) {
		if (!membersOnly) {
			return "Mọi khách";
		}
		return rank == null || rank == CustomerRank.NOTHING ? "Thành viên" : "Thành viên từ hạng " + rank.displayName();
	}

	public static String period(LocalDate start, LocalDate end) {
		return Formats.date(start) + " – " + Formats.date(end);
	}

	public static String where(boolean allStores, List<String> storeNames) {
		return allStores ? "Toàn chuỗi" : String.join(", ", storeNames);
	}

	public static Tone tone(PromotionStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case DRAFT -> Tone.NEUTRAL;
		case SCHEDULED -> Tone.INFO;
		case RUNNING -> Tone.SUCCESS;
		case ENDED -> Tone.WARNING;
		case STOPPED -> Tone.DANGER;
		};
	}

	/** Còn bao lâu: "Bắt đầu sau 3 ngày", "Kết thúc hôm nay", "Còn 5 ngày", "Đã kết thúc 2 ngày trước". */
	public static String timing(PromotionStatus status, LocalDate start, LocalDate end, LocalDate today) {
		if (status == PromotionStatus.STOPPED || start == null || end == null) {
			return status == PromotionStatus.STOPPED ? "Đã dừng" : "";
		}
		if (today.isBefore(start)) {
			long days = ChronoUnit.DAYS.between(today, start);
			return days == 1 ? "Bắt đầu ngày mai" : "Bắt đầu sau " + days + " ngày";
		}
		if (today.isAfter(end)) {
			long days = ChronoUnit.DAYS.between(end, today);
			return "Đã kết thúc " + days + " ngày trước";
		}
		long left = ChronoUnit.DAYS.between(today, end);
		return left == 0 ? "Kết thúc hôm nay" : "Còn " + (left + 1) + " ngày, tính cả hôm nay";
	}

	// ---------------------------------------------------------------- câu xem trước

	/** Câu chính: chương trình giảm gì, cho ai, ở đâu. */
	public static String headline(Draft d) {
		if (d.discount() == null || d.discount() <= 0) {
			return "Nhập mức giảm để xem trước chương trình";
		}
		StringBuilder text = new StringBuilder();
		if (d.kind() == PromotionKind.PRODUCT) {
			text.append(switch (d.type()) {
			case PERCENT -> "Giảm " + number(d.discount()) + "% giá bán";
			case PRICE -> "Giảm " + Formats.money(d.discount()) + " mỗi sản phẩm";
			case FIXED_PRICE -> "Đồng giá " + Formats.money(d.discount());
			});
			text.append(" cho ").append(d.products() == 0 ? "các sản phẩm được chọn"
					: Formats.number(d.products()) + " sản phẩm");
		} else {
			if (d.type() == DiscountType.PERCENT) {
				text.append("Giảm ").append(number(d.discount())).append('%');
				if (d.maxDiscount() != null) {
					text.append(" tối đa ").append(Formats.money(d.maxDiscount()));
				}
			} else {
				text.append("Giảm ").append(Formats.money(d.discount()));
			}
			text.append(d.minSubtotal() > 0 ? " cho đơn từ " + Formats.money(d.minSubtotal()) : " cho mọi đơn hàng");
		}
		text.append(stores(d.allStores(), d.storeNames()));
		return text.toString();
	}

	static String stores(boolean allStores, List<String> names) {
		if (allStores) {
			return " trên toàn chuỗi";
		}
		if (names.isEmpty()) {
			return " (chưa chọn cửa hàng)";
		}
		return names.size() == 1 ? " tại " + names.get(0) : " tại " + names.size() + " cửa hàng";
	}

	/** Các dòng phụ dưới câu chính: thời gian, đối tượng, đổi trả, hàng đang giảm giá. */
	public static List<String> details(Draft d) {
		List<String> lines = new ArrayList<>();
		if (d.start() != null && d.end() != null && !d.end().isBefore(d.start())) {
			long days = ChronoUnit.DAYS.between(d.start(), d.end()) + 1;
			lines.add("Từ " + Formats.date(d.start()) + " đến hết " + Formats.date(d.end()) + " (" + days + " ngày)");
		} else {
			lines.add("Chọn ngày bắt đầu và ngày kết thúc");
		}
		if (d.kind() == PromotionKind.PRODUCT) {
			if (d.type() == DiscountType.FIXED_PRICE) {
				lines.add("Sản phẩm có giá bán thấp hơn mức đồng giá giữ giá cũ");
			}
			lines.add(d.allowReturns() ? "Hàng mua theo chương trình được đổi trả như thường"
					: "Hàng mua theo chương trình không đổi trả, chỉ đổi hàng lỗi 1-1");
		} else {
			lines.add(d.membersOnly() ? "Dành cho " + audience(true, d.minimumRank()).toLowerCase(Formats.VIETNAM)
					: "Mọi khách, kể cả khách lẻ");
			lines.add(d.excludeDiscountedItems()
					? "Hàng đang giảm giá không tính vào đơn tối thiểu và không được giảm thêm"
					: "Hàng đang giảm giá vẫn được tính vào đơn và được giảm thêm");
		}
		return lines;
	}
}
