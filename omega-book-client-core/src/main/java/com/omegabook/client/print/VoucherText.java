package com.omegabook.client.print;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;

import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;

/** Cách viết điều kiện của đợt voucher và hạn của mã, dùng chung cho màn hình và phiếu in. */
public final class VoucherText {

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private VoucherText() {
	}

	/** Mức giảm: "50.000 ₫" hoặc "10%, tối đa 30.000 ₫". */
	public static String discount(VoucherBatchDto batch) {
		if (batch.discountType() == DiscountType.PERCENT) {
			String text = number(batch.discount()) + "%";
			return batch.maxDiscount() == null ? text : text + ", tối đa " + Money.vnd(batch.maxDiscount());
		}
		return Money.vnd(batch.discount());
	}

	/** Dòng chính trên phiếu: "Giảm 50.000 ₫" hoặc "Giảm 10% (tối đa 30.000 ₫)". */
	public static String headline(VoucherBatchDto batch) {
		if (batch.discountType() == DiscountType.PERCENT) {
			return "Giảm " + number(batch.discount()) + "%"
					+ (batch.maxDiscount() == null ? "" : " (tối đa " + Money.vnd(batch.maxDiscount()) + ")");
		}
		return "Giảm " + Money.vnd(batch.discount());
	}

	/** Đối tượng: "Mọi khách", "Thành viên", "Thành viên từ hạng Vàng"; kèm "mã gắn tên" nếu đợt gắn khách. */
	public static String audience(VoucherBatchDto batch) {
		String text;
		if (!batch.membersOnly()) {
			text = "Mọi khách";
		} else {
			CustomerRank rank = batch.minimumRank();
			text = rank == null || rank == CustomerRank.NOTHING ? "Thành viên"
					: "Thành viên từ hạng " + rank.displayName();
		}
		return batch.customerBound() ? text + ", mã gắn tên khách" : text;
	}

	/** Hạn của đợt: khoảng ngày và/hoặc số ngày từ khi phát hành. */
	public static String validity(VoucherBatchDto batch) {
		StringBuilder text = new StringBuilder();
		if (batch.startDate() != null || batch.endDate() != null) {
			text.append(batch.startDate() == null ? "Từ khi phát hành" : "Từ " + format(batch.startDate()));
			text.append(batch.endDate() == null ? "" : " đến " + format(batch.endDate()));
		}
		if (batch.validDays() != null) {
			if (!text.isEmpty()) {
				text.append("; ");
			}
			text.append(batch.validDays()).append(" ngày kể từ ngày phát hành");
		}
		return text.toString();
	}

	/** Hạn dùng của một mã đã phát hành: "15/12/2026 - 31/12/2026", rỗng nếu mã chưa phát hành. */
	public static String codeValidity(VoucherCodeDto code) {
		if (code.validFrom() == null && code.validTo() == null) {
			return "";
		}
		return format(code.validFrom()) + " - " + format(code.validTo());
	}

	/** Các cờ của đợt viết thành câu ngắn (để trống nếu không bật cờ nào). */
	public static List<String> flags(VoucherBatchDto batch) {
		return List.of(batch.combineWithOrderPromotion() ? "Dùng cùng khuyến mãi hoá đơn"
				: "Không dùng cùng khuyến mãi hoá đơn (thay khuyến mãi hoá đơn)",
				batch.excludeDiscountedItems() ? "Không giảm cho hàng đang giảm giá" : "Giảm cả hàng đang giảm giá");
	}

	public static String format(LocalDate date) {
		return date == null ? "" : DATE.format(date);
	}

	static String number(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
	}
}
