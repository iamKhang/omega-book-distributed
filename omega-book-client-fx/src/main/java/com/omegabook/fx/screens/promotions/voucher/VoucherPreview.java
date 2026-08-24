package com.omegabook.fx.screens.promotions.voucher;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.print.VoucherText;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.fx.ui.Tone;

/** Câu chữ và màu của đợt voucher, mã voucher (dựa trên {@link VoucherText} dùng chung với phiếu in). */
public final class VoucherPreview {

	private VoucherPreview() {
	}

	/** Câu chính: "Giảm 10% (tối đa 30.000 ₫) cho đơn từ 200.000 ₫ tại 3 cửa hàng". */
	public static String headline(VoucherBatchDto batch, boolean allStores, List<String> storeNames) {
		if (batch.discount() <= 0) {
			return "Nhập mức giảm để xem trước đợt voucher";
		}
		StringBuilder text = new StringBuilder("Mỗi mã ").append(lowerFirst(VoucherText.headline(batch)));
		text.append(batch.minSubtotal() > 0 ? " cho đơn từ " + Formats.money(batch.minSubtotal()) : " cho mọi đơn");
		if (allStores) {
			text.append(" trên toàn chuỗi");
		} else if (storeNames.isEmpty()) {
			text.append(" (chưa chọn cửa hàng)");
		} else {
			text.append(storeNames.size() == 1 ? " tại " + storeNames.get(0) : " tại " + storeNames.size() + " cửa hàng");
		}
		return text.toString();
	}

	/** Các dòng phụ: đối tượng, hạn dùng, cách dùng cùng khuyến mãi. */
	public static List<String> details(VoucherBatchDto batch) {
		List<String> lines = new ArrayList<>();
		lines.add(VoucherText.audience(batch));
		String validity = VoucherText.validity(batch);
		lines.add(validity.isEmpty() ? "Chọn ngày kết thúc hoặc số ngày dùng của mã" : "Hạn dùng: " + validity);
		lines.addAll(VoucherText.flags(batch));
		return lines;
	}

	private static String lowerFirst(String text) {
		return text.isEmpty() ? text : Character.toLowerCase(text.charAt(0)) + text.substring(1);
	}

	public static Tone tone(VoucherBatchStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case DRAFT -> Tone.NEUTRAL;
		case ACTIVE -> Tone.SUCCESS;
		case ENDED -> Tone.WARNING;
		case STOPPED -> Tone.DANGER;
		};
	}

	public static Tone tone(VoucherCodeStatus status) {
		if (status == null) {
			return Tone.NEUTRAL;
		}
		return switch (status) {
		case NEW -> Tone.NEUTRAL;
		case ISSUED -> Tone.INFO;
		case USED -> Tone.SUCCESS;
		case EXPIRED -> Tone.WARNING;
		case CANCELLED -> Tone.DANGER;
		};
	}

	public static Tone tone(VoucherAction action) {
		if (action == null) {
			return Tone.NEUTRAL;
		}
		return switch (action) {
		case BATCH_CREATED, BATCH_UPDATED, EXPORTED -> Tone.NEUTRAL;
		case GENERATED, IMPORTED -> Tone.ACCENT;
		case ISSUED, RESTORED -> Tone.INFO;
		case BATCH_ACTIVATED, USED -> Tone.SUCCESS;
		case BATCH_STOPPED, CANCELLED -> Tone.DANGER;
		};
	}

	/** "500 mã · 300 chưa phát hành · 30 đã dùng" (bảng danh sách đợt). */
	public static String progress(VoucherCodeCounts counts) {
		VoucherCodeCounts c = counts == null ? VoucherCodeCounts.EMPTY : counts;
		if (c.total() == 0) {
			return "Chưa có mã";
		}
		StringBuilder text = new StringBuilder(Formats.number(c.total()) + " mã");
		text.append(" · ").append(Formats.number(c.unissued())).append(" chưa phát hành");
		text.append(" · ").append(Formats.number(c.used())).append(" đã dùng");
		if (c.cancelled() > 0) {
			text.append(" · ").append(Formats.number(c.cancelled())).append(" đã huỷ");
		}
		return text.toString();
	}

	/** Số mã đầy đủ như bản Swing: "500 mã: 300 chưa phát hành, 120 đã phát hành, ...". */
	public static String counts(VoucherCodeCounts counts) {
		VoucherCodeCounts c = counts == null ? VoucherCodeCounts.EMPTY : counts;
		return c.total() + " mã: " + c.unissued() + " chưa phát hành, " + c.issued() + " đã phát hành, " + c.used()
				+ " đã dùng, " + c.expired() + " hết hạn, " + c.cancelled() + " đã huỷ";
	}
}
