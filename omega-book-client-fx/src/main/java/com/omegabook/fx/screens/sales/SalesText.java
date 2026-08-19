package com.omegabook.fx.screens.sales;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.sales.PromotionHint;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.dto.sales.VoucherApplied;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;

/**
 * Chữ hiển thị của màn hình Bán hàng (giỏ hàng, thông báo khuyến mãi, tồn kho, khách hàng): tách khỏi giao diện để
 * kiểm tra bằng unit test. Câu chữ giữ như bản Swing.
 */
final class SalesText {

	/** Còn ít hơn hoặc bằng số này sau đơn thì nhắc tồn kho. */
	static final int LOW_STOCK = 2;
	/** Lưới sản phẩm: tồn tại cửa hàng tới mức này thì nhãn cảnh báo. */
	static final int GRID_LOW_STOCK = 5;
	private static final Locale VI = Locale.forLanguageTag("vi-VN");

	/** Một dòng thông báo dưới giỏ hàng. */
	record Notice(Tone tone, String text) {
	}

	private SalesText() {
	}

	static String money(double amount) {
		return Formats.money(amount);
	}

	/** Tên khuyến mãi sản phẩm của dòng; hàng khuyến mãi không đổi trả thì ghi rõ để thu ngân báo khách. */
	static String promotionNote(QuoteLine line) {
		if (line.promotionName() == null) {
			return "";
		}
		return line.returnable() ? line.promotionName() : line.promotionName() + " - không đổi trả";
	}

	/** Giá một sản phẩm sau giảm (để hiện cạnh giá gốc gạch ngang). */
	static double unitNet(QuoteLine line) {
		return Math.max(0, line.unitPrice() - line.unitDiscount());
	}

	/**
	 * Nhắc tồn kho của một dòng: số còn trong kho cửa hàng sau khi bán đúng số lượng này. {@code null} khi còn nhiều.
	 */
	static String stockWarning(QuoteLine line) {
		int left = line.inventory() - line.quantity();
		if (left < 0) {
			return "Chỉ còn " + line.inventory() + " trong kho";
		}
		if (left == 0) {
			return "Hết hàng sau đơn này";
		}
		if (left <= LOW_STOCK) {
			return "Còn " + left + " sau đơn này";
		}
		return null;
	}

	/** Nhãn tồn kho trên ô sản phẩm của lưới. */
	static String stockBadge(ProductDto product) {
		int stock = product.storeInventory();
		return stock <= 0 ? "Hết hàng" : "Còn " + stock;
	}

	static Tone stockTone(ProductDto product) {
		int stock = product.storeInventory();
		if (stock <= 0) {
			return Tone.DANGER;
		}
		return stock <= GRID_LOW_STOCK ? Tone.WARNING : Tone.NEUTRAL;
	}

	/**
	 * Thông báo dưới giỏ hàng: khuyến mãi hoá đơn đang áp dụng, voucher, gợi ý bỏ mã, khuyến mãi khách gần đạt (mua
	 * thêm bao nhiêu) và số dòng hàng khuyến mãi không đổi trả.
	 */
	static List<Notice> notices(QuoteResponse quote) {
		List<Notice> notices = new ArrayList<>();
		if (quote == null) {
			return notices;
		}
		PromotionOption applied = quote.appliedPromotion();
		if (applied != null) {
			notices.add(new Notice(Tone.SUCCESS, "Đang áp dụng \"" + applied.promotion().name() + "\": giảm "
					+ money(applied.discountAmount())));
		}
		VoucherApplied voucher = quote.voucher();
		if (voucher != null) {
			notices.add(new Notice(Tone.SUCCESS, "Voucher " + voucher.code() + ": giảm "
					+ money(voucher.discountAmount()) + (voucher.combinable() ? "" : " (thay khuyến mãi hoá đơn)")));
		}
		String better = betterPromotionHint(quote);
		if (better != null) {
			notices.add(new Notice(Tone.WARNING, better));
		}
		if (quote.promotionHints() != null && !quote.promotionHints().isEmpty()) {
			PromotionHint hint = quote.promotionHints().get(0);
			notices.add(new Notice(Tone.INFO, "Mua thêm " + money(hint.missingAmount()) + " để được giảm "
					+ money(hint.discountAmount()) + " (" + hint.promotion().name() + ")"));
		}
		long locked = quote.lines().stream().filter(line -> !line.returnable()).count();
		if (locked > 0) {
			notices.add(new Notice(Tone.WARNING, locked + " sản phẩm khuyến mãi không đổi trả, hãy báo khách"));
		}
		return notices;
	}

	/** Gợi ý bỏ mã khi khuyến mãi hoá đơn tự động giảm nhiều hơn voucher (voucher không dùng chung được). */
	static String betterPromotionHint(QuoteResponse quote) {
		PromotionOption better = quote == null || quote.voucher() == null ? null : quote.betterPromotion();
		if (better == null) {
			return null;
		}
		return "Khuyến mãi \"" + better.promotion().name() + "\" giảm " + money(better.discountAmount())
				+ ", nhiều hơn voucher (" + money(quote.voucher().discountAmount()) + "): bỏ mã?";
	}

	/** Mức giảm, điều kiện của một khuyến mãi hoá đơn (như màn hình Khuyến mãi). */
	static String describe(PromotionDto promotion) {
		StringBuilder text = new StringBuilder(discountText(promotion));
		if (promotion.discountType() == DiscountType.PERCENT && promotion.maxDiscount() != null) {
			text.append(", tối đa ").append(money(promotion.maxDiscount()));
		}
		if (promotion.minSubtotal() > 0) {
			text.append(", đơn từ ").append(money(promotion.minSubtotal()));
		}
		if (promotion.membersOnly()) {
			text.append(", ").append(audienceText(promotion).toLowerCase(VI));
		}
		return text.toString();
	}

	static String discountText(PromotionDto promotion) {
		return switch (promotion.discountType()) {
		case PERCENT -> trimNumber(promotion.discount()) + "%";
		case PRICE -> money(promotion.discount());
		case FIXED_PRICE -> "Đồng giá " + money(promotion.discount());
		};
	}

	private static String audienceText(PromotionDto promotion) {
		if (!promotion.membersOnly()) {
			return "Mọi khách";
		}
		CustomerRank rank = promotion.minimumRank();
		return rank == null || rank == CustomerRank.NOTHING ? "Thành viên" : "Thành viên từ hạng " + rank.displayName();
	}

	private static String trimNumber(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value).replace('.', ',');
	}

	/** Tên trên chip khách hàng. */
	static String customerName(CustomerDto customer) {
		if (customer == null) {
			return "Chưa chọn khách";
		}
		return customer.defaultCustomer() ? "Khách lẻ" : customer.name();
	}

	/** Dòng phụ trên chip khách hàng: số điện thoại, hạng, điểm. */
	static String customerDetail(CustomerDto customer) {
		if (customer == null) {
			return "Nhập số điện thoại (F8) hoặc chọn khách lẻ (F6)";
		}
		if (customer.defaultCustomer()) {
			return "Tài khoản mặc định, không tích điểm";
		}
		String rank = customer.rank() == null ? "" : " · Hạng " + customer.rank().displayName();
		return (customer.phoneNumber() == null ? "" : customer.phoneNumber()) + rank + " · "
				+ Formats.number(customer.score()) + " điểm";
	}

	/** Chỉ giữ chữ số của số điện thoại gõ vào. */
	static String digits(String text) {
		return text == null ? "" : text.replaceAll("\\D", "");
	}

	/** Tiền thối khi khách đưa {@code given} cho đơn {@code due}; âm là còn thiếu. */
	static double change(double given, double due) {
		return Math.round(given - due);
	}

	/**
	 * Lỗi nhập tiền khách đưa, {@code null} nếu hợp lệ (cùng câu chữ với bản Swing).
	 *
	 * @param given số đã gõ, {@code null} nếu ô trống hoặc sai
	 */
	static String cashProblem(Double given, double due) {
		if (given == null) {
			return "Vui lòng nhập số tiền khách đã đưa!";
		}
		if (given + 1e-6 < due) {
			return "Tiền khách đưa ít hơn số tiền cần thanh toán!";
		}
		return null;
	}

	/** Mã voucher bị từ chối (không dùng được, hoặc đang bị khoá vì nhập sai nhiều lần). */
	static boolean isVoucherError(Throwable error) {
		return error instanceof ApiException api
				&& (api.is(ApiErrorCode.VOUCHER_NOT_APPLICABLE) || api.is(ApiErrorCode.VOUCHER_ENTRY_LOCKED));
	}

	/** Lí do server không nhận mã voucher (đã dùng ở đâu, còn thiếu bao nhiêu...). */
	static String voucherReason(Throwable error) {
		if (error instanceof ApiException api && api.error() != null && api.error().detail() != null) {
			return api.error().detail();
		}
		return Toasts.message(error);
	}

	/** Lỗi giỏ hàng: thiếu hàng, sai mã; {@code null} nếu không phải lỗi giỏ hàng (để báo chung). */
	static Notice cartProblem(Throwable error) {
		if (error instanceof ApiException api && api.error() != null && api.error().productId() != null) {
			String productId = api.error().productId();
			if (api.is(ApiErrorCode.PRODUCT_NOT_FOUND)) {
				return new Notice(Tone.INFO, "Không tìm thấy sản phẩm có mã " + productId);
			}
			if (api.is(ApiErrorCode.INSUFFICIENT_STOCK)) {
				Integer available = api.error().available();
				if (available != null && available <= 0) {
					return new Notice(Tone.INFO, "Sản phẩm " + productId + " hiện đã hết");
				}
				return new Notice(Tone.DANGER, "Số lượng sản phẩm không đủ! Sản phẩm " + productId + " chỉ còn "
						+ (available == null ? "?" : available));
			}
		}
		return null;
	}

	/** Câu hỏi khi huỷ đơn (sửa lỗi bản cũ: không hiện "hóa đơn null"). */
	static String cancelQuestion(String draftId) {
		return draftId == null ? "Bạn có muốn hủy hóa đơn hiện tại?"
				: "Bạn có muốn hủy hóa đơn lưu tạm " + draftId + "? Đơn lưu tạm sẽ bị xóa.";
	}
}
