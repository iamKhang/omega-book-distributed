package com.omegabook.server.vouchers;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.VoucherBatch;

/**
 * Điều kiện của một đợt voucher (từ yêu cầu hoặc từ đợt đã lưu): kiểm tra, ghi vào đợt, các trường bị khoá khi đợt đã
 * kích hoạt, cảnh báo và câu chữ in lên phiếu.
 */
public record VoucherTerms(String prefix, DiscountType discountType, double discount, Double maxDiscount,
		double minSubtotal, boolean membersOnly, CustomerRank minimumRank, boolean combineWithOrderPromotion,
		boolean excludeDiscountedItems, boolean customerBound, LocalDate startDate, LocalDate endDate,
		Integer validDays) {

	/** Mức giảm (gộp với khuyến mãi khác) mà từ đó cảnh báo "giảm sâu". */
	static final double DEEP_DISCOUNT_PERCENT = 50;

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

	/** Điều kiện trong yêu cầu, đã chuẩn hoá tiền tố và bỏ các trường không dùng (hạng khi không chỉ thành viên...). */
	public static VoucherTerms of(VoucherBatchRequest request) {
		return new VoucherTerms(VoucherCodes.normalizePrefix(request.prefix()), request.discountType(),
				request.discount(), request.maxDiscount(), request.minSubtotal(),
				request.membersOnly(), request.membersOnly() ? request.minimumRank() : null,
				request.combineWithOrderPromotion(), request.excludeDiscountedItems(), request.customerBound(),
				request.startDate(), request.endDate(), request.validDays());
	}

	public static VoucherTerms of(VoucherBatch batch) {
		return new VoucherTerms(batch.getPrefix(), batch.getDiscountType(), batch.getDiscount(),
				batch.getMaxDiscount(), batch.getMinSubtotal(), batch.isMembersOnly(), batch.getMinimumRank(),
				batch.isCombineWithOrderPromotion(), batch.isExcludeDiscountedItems(), batch.isCustomerBound(),
				batch.getStartDate(), batch.getEndDate(), batch.getValidDays());
	}

	/** Kiểm tra khi tạo, sửa đợt nháp (lỗi trả về theo trường như Bean Validation). */
	void validate(LocalDate today) {
		String prefixProblem = VoucherCodes.prefixProblem(prefix);
		if (prefixProblem != null) {
			throw FieldErrors.invalid("prefix", prefixProblem);
		}
		if (discountType == DiscountType.FIXED_PRICE) {
			throw FieldErrors.invalid("discountType", "Voucher chỉ giảm theo số tiền hoặc theo %");
		}
		if (discountType == DiscountType.PERCENT && discount > 100) {
			throw FieldErrors.invalid("discount", "Mức giảm theo % không được lớn hơn 100");
		}
		if (maxDiscount != null && discountType != DiscountType.PERCENT) {
			throw FieldErrors.invalid("maxDiscount", "Giảm tối đa chỉ dùng khi giảm theo %");
		}
		if (endDate == null && validDays == null) {
			throw FieldErrors.invalid("endDate",
					"Vui lòng nhập ngày kết thúc của đợt hoặc số ngày dùng kể từ khi phát hành");
		}
		if (startDate != null && endDate != null && endDate.isBefore(startDate)) {
			throw FieldErrors.invalid("endDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		if (endDate != null && endDate.isBefore(today)) {
			throw FieldErrors.invalid("endDate", "Ngày kết thúc không được trước hôm nay");
		}
	}

	void applyTo(VoucherBatch batch, VoucherBatchRequest request) {
		batch.define(request.name().trim(), blankToNull(request.description()), prefix, discountType, discount,
				maxDiscount, minSubtotal, membersOnly, minimumRank, combineWithOrderPromotion, excludeDiscountedItems,
				customerBound, startDate, endDate, validDays);
	}

	/**
	 * Các trường bị khoá khi đợt đã kích hoạt mà yêu cầu lại khác với đợt (tên hiển thị). Sửa được: tên, mô tả, ngày
	 * kết thúc.
	 *
	 * @param storeIds cửa hàng trong yêu cầu, rỗng = toàn chuỗi
	 */
	List<String> lockedDifferences(VoucherBatch batch, Set<String> storeIds) {
		List<String> fields = new ArrayList<>();
		if (!prefix.equals(batch.getPrefix())) {
			fields.add("Tiền tố");
		}
		if (discountType != batch.getDiscountType() || discount != batch.getDiscount()
				|| !Objects.equals(maxDiscount, batch.getMaxDiscount())) {
			fields.add("Mức giảm");
		}
		if (minSubtotal != batch.getMinSubtotal()) {
			fields.add("Đơn tối thiểu");
		}
		if (membersOnly != batch.isMembersOnly() || membersOnly && minimumRank != batch.getMinimumRank()) {
			fields.add("Đối tượng khách");
		}
		if (combineWithOrderPromotion != batch.isCombineWithOrderPromotion()) {
			fields.add("Dùng cùng khuyến mãi hoá đơn");
		}
		if (excludeDiscountedItems != batch.isExcludeDiscountedItems()) {
			fields.add("Không áp dụng cho hàng đang giảm giá");
		}
		if (customerBound != batch.isCustomerBound()) {
			fields.add("Gắn mã với khách hàng");
		}
		if (!Objects.equals(startDate, batch.getStartDate())) {
			fields.add("Ngày bắt đầu");
		}
		if (!Objects.equals(validDays, batch.getValidDays())) {
			fields.add("Số ngày dùng");
		}
		Set<String> currentStores = batch.getStores().stream().map(Store::getStoreId).collect(Collectors.toSet());
		if (!storeIds.equals(currentStores)) {
			fields.add("Cửa hàng áp dụng");
		}
		return fields;
	}

	// ---------------------------------------------------------------- cảnh báo

	/**
	 * Cảnh báo (không chặn) khi voucher có thể làm hoá đơn được giảm quá 50%: giảm % trên 50, giảm tiền lớn hơn nửa
	 * đơn tối thiểu (hoặc không có đơn tối thiểu), dùng chung với khuyến mãi hoá đơn.
	 */
	List<VoucherWarningDto> warnings() {
		List<VoucherWarningDto> warnings = new ArrayList<>();
		if (discountType == DiscountType.PERCENT && discount > DEEP_DISCOUNT_PERCENT) {
			warnings.add(new VoucherWarningDto(VoucherWarningDto.DEEP_DISCOUNT,
					"Voucher giảm " + percent(discount) + ", quá 50% giá trị đơn"));
		}
		if (discountType == DiscountType.PRICE && discount > minSubtotal * DEEP_DISCOUNT_PERCENT / 100) {
			warnings.add(new VoucherWarningDto(VoucherWarningDto.DEEP_DISCOUNT, minSubtotal <= 0
					? "Voucher giảm " + money(discount) + " không có đơn tối thiểu: đơn nhỏ được giảm quá 50%"
					: "Voucher giảm " + money(discount) + ", quá nửa đơn tối thiểu " + money(minSubtotal)
							+ ": đơn vừa đạt mức tối thiểu được giảm quá 50%"));
		}
		if (combineWithOrderPromotion) {
			warnings.add(new VoucherWarningDto(VoucherWarningDto.DEEP_DISCOUNT,
					"Dùng cùng khuyến mãi hoá đơn: cộng với giảm giá sản phẩm và khuyến mãi hoá đơn, hoá đơn có thể "
							+ "được giảm quá 50%"));
		}
		return warnings;
	}

	// ---------------------------------------------------------------- câu chữ

	/** Mức giảm viết gọn: "Giảm 50.000đ", "Giảm 10%, tối đa 30.000đ". */
	String discountText() {
		if (discountType == DiscountType.PERCENT) {
			return "Giảm " + percent(discount) + (maxDiscount == null ? "" : ", tối đa " + money(maxDiscount));
		}
		return "Giảm " + money(discount);
	}

	/** Hạn dùng của mã theo điều kiện của đợt. */
	String validityText() {
		String days = validDays == null ? null : validDays + " ngày kể từ ngày phát hành";
		String range;
		if (startDate != null && endDate != null) {
			range = "từ " + DATE.format(startDate) + " đến " + DATE.format(endDate);
		} else if (endDate != null) {
			range = "đến " + DATE.format(endDate);
		} else {
			range = startDate == null ? null : "từ " + DATE.format(startDate);
		}
		if (days == null) {
			return "Hạn dùng: " + range;
		}
		return "Hạn dùng: " + days + (range == null ? "" : ", trong khoảng " + range);
	}

	/** Đối tượng khách. */
	String audienceText() {
		if (!membersOnly) {
			return customerBound ? "Dành cho thành viên được phát mã" : "Mọi khách hàng";
		}
		return minimumRank == null || minimumRank == CustomerRank.NOTHING ? "Chỉ dành cho thành viên"
				: "Chỉ dành cho thành viên từ hạng " + minimumRank.displayName();
	}

	/**
	 * Điều kiện dùng mã viết thành câu, để hiển thị và in lên phiếu (Luật Thương mại, Điều 97: tên, thời gian, địa
	 * bàn, giá trị, điều kiện). Dòng cuối luôn là câu "không quy đổi thành tiền mặt".
	 *
	 * @param storeNames cửa hàng áp dụng; rỗng = toàn chuỗi
	 */
	List<String> lines(List<String> storeNames) {
		List<String> lines = new ArrayList<>();
		lines.add(discountText());
		if (minSubtotal > 0) {
			lines.add("Áp dụng cho đơn từ " + money(minSubtotal)
					+ (excludeDiscountedItems ? " (không tính hàng đang giảm giá)" : ""));
		}
		if (excludeDiscountedItems) {
			lines.add("Không áp dụng cho hàng đang giảm giá");
		}
		lines.add(combineWithOrderPromotion ? "Dùng cùng khuyến mãi hoá đơn"
				: "Không dùng cùng khuyến mãi hoá đơn");
		lines.add(audienceText());
		if (customerBound) {
			lines.add("Mã gắn với một thành viên, chỉ người đó dùng được");
		}
		lines.add(validityText());
		lines.add("Áp dụng tại: " + (storeNames.isEmpty() ? "mọi cửa hàng trong chuỗi" : String.join(", ", storeNames)));
		lines.add("Mỗi hoá đơn dùng một mã, mỗi mã dùng một lần");
		lines.add("Không quy đổi thành tiền mặt, phần dư không hoàn lại");
		return lines;
	}

	/** Điều kiện viết gọn trên một dòng (báo giá): mức giảm, đơn tối thiểu, hạn của mã. */
	String summary(LocalDate validTo) {
		StringBuilder text = new StringBuilder(discountText());
		if (minSubtotal > 0) {
			text.append("; đơn từ ").append(money(minSubtotal));
		}
		if (excludeDiscountedItems) {
			text.append("; không áp dụng cho hàng đang giảm giá");
		}
		if (validTo != null) {
			text.append("; hạn dùng đến ").append(DATE.format(validTo));
		}
		return text.toString();
	}

	static String money(double amount) {
		return String.format(VIETNAMESE, "%,.0fđ", amount);
	}

	static String number(long value) {
		return String.format(VIETNAMESE, "%,d", value);
	}

	static String percent(double value) {
		return value == Math.rint(value) ? String.format(VIETNAMESE, "%.0f%%", value)
				: String.format(VIETNAMESE, "%.2f%%", value);
	}

	static String date(LocalDate date) {
		return date == null ? "" : DATE.format(date);
	}

	static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
