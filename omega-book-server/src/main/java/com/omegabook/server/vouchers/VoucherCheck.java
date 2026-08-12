package com.omegabook.server.vouchers;

import java.util.LinkedHashMap;
import java.util.Map;

import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherCode;

/**
 * Kết quả xét một mã voucher cho một hoá đơn ({@link VoucherValidator#check}): mã dùng được ({@link #applicable()},
 * kèm mã và đợt) hoặc lí do không dùng được ({@link #reason()}) với thông báo tiếng Việt ({@link #detail()}).
 *
 * @param input          chuỗi thu ngân nhập (chưa chuẩn hoá)
 * @param normalizedCode mã đã chuẩn hoá
 * @param code           mã tìm thấy, {@code null} khi không có (hoặc sai định dạng)
 * @param reason         {@code null} khi mã dùng được
 * @param detail         thông báo khi không dùng được (đưa vào {@code detail} của lỗi)
 */
public record VoucherCheck(String input, String normalizedCode, VoucherCode code, VoucherRejectReason reason,
		String detail) {

	static VoucherCheck accepted(String input, VoucherCode code) {
		return new VoucherCheck(input, code.getCode(), code, null, null);
	}

	static VoucherCheck rejected(String input, String normalizedCode, VoucherCode code, VoucherRejectReason reason,
			String detail) {
		return new VoucherCheck(input, normalizedCode, code, reason, detail);
	}

	public boolean applicable() {
		return reason == null;
	}

	/** Đợt của mã, {@code null} khi không tìm thấy mã. */
	public VoucherBatch batch() {
		return code == null ? null : code.getBatch();
	}

	/** Mã dạng hiển thị (mã tìm thấy, hoặc chuỗi nhập đã chuẩn hoá). */
	public String displayCode() {
		return code != null ? code.formatted() : VoucherCodes.format(normalizedCode);
	}

	/** Cùng mã, không dùng được vì lí do của giỏ hàng (đơn tối thiểu, không có hàng được giảm). */
	public VoucherCheck reject(VoucherRejectReason reason, String detail) {
		return new VoucherCheck(input, normalizedCode, code, reason, detail);
	}

	/**
	 * Lỗi {@code VOUCHER_NOT_APPLICABLE} (HTTP 422): {@code detail} là thông báo, {@code errors.reason} là tên hằng
	 * {@link VoucherRejectReason}, {@code errors.code} là mã dạng hiển thị.
	 *
	 * @throws IllegalStateException khi mã dùng được
	 */
	public ApiException toException() {
		if (applicable()) {
			throw new IllegalStateException("Mã voucher dùng được, không có lỗi");
		}
		Map<String, String> errors = new LinkedHashMap<>();
		errors.put("reason", reason.name());
		String display = displayCode();
		if (display != null && !display.isEmpty()) {
			errors.put("code", display);
		}
		return new ApiException(ApiErrorCode.VOUCHER_NOT_APPLICABLE, detail, Map.of("errors", errors));
	}

	/** Ném lỗi {@code VOUCHER_NOT_APPLICABLE} nếu mã không dùng được; trả về chính kết quả nếu dùng được. */
	public VoucherCheck orThrow() {
		if (!applicable()) {
			throw toException();
		}
		return this;
	}
}
