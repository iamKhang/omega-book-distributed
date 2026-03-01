package com.omegabook.server.common;

/**
 * Sinh mã dạng {@code <tiền tố><4 chữ số>} theo thứ tự tăng dần, ví dụ
 * HD141220260000, HD141220260001, ...
 * <p>
 * Hệ thống cũ chỉ đọc 2 chữ số cuối nên sau mã thứ 100 trong ngày sẽ sinh trùng;
 * ở đây đọc đủ 4 chữ số.
 */
public final class SequentialIds {

	public static final int SEQUENCE_DIGITS = 4;
	private static final int MAX_SEQUENCE = 9999;

	private SequentialIds() {
	}

	/**
	 * @param prefix tiền tố của mã (ví dụ "HD14122026")
	 * @param lastId mã lớn nhất hiện có với tiền tố đó, hoặc {@code null}
	 */
	public static String next(String prefix, String lastId) {
		int next = 0;
		if (lastId != null && lastId.length() >= prefix.length() + SEQUENCE_DIGITS) {
			String digits = lastId.substring(prefix.length(), prefix.length() + SEQUENCE_DIGITS);
			try {
				next = Integer.parseInt(digits) + 1;
			} catch (NumberFormatException e) {
				next = 0;
			}
		}
		if (next > MAX_SEQUENCE) {
			throw new IllegalStateException("Đã dùng hết mã trong ngày cho tiền tố " + prefix);
		}
		return prefix + String.format("%0" + SEQUENCE_DIGITS + "d", next);
	}
}
