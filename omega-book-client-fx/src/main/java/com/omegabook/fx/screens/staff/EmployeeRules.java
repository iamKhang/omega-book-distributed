package com.omegabook.fx.screens.staff;

import java.time.LocalDate;
import java.util.regex.Pattern;

/**
 * Kiểm tra hồ sơ nhân viên trên máy, cùng lời nhắn với bản Swing và server ({@code EmployeeRequest}). Mỗi hàm trả về
 * lời nhắn lỗi, hoặc {@code null} nếu hợp lệ.
 */
public final class EmployeeRules {

	/** Tuổi tối thiểu của nhân viên. */
	public static final int MIN_AGE = 15;
	private static final Pattern PHONE = Pattern.compile("^0\\d{9}$");
	private static final Pattern CITIZEN_ID = Pattern.compile("^\\d{12}$");

	private EmployeeRules() {
	}

	public static String name(String value) {
		String text = value == null ? "" : value.trim();
		if (text.isEmpty()) {
			return "Họ tên không được để trống";
		}
		return text.length() > 100 ? "Họ tên tối đa 100 kí tự" : null;
	}

	public static String title(String value) {
		return value != null && value.trim().length() > 100 ? "Chức danh tối đa 100 kí tự" : null;
	}

	/** Ngày sinh bắt buộc, nhân viên phải đủ {@value #MIN_AGE} tuổi tính tới {@code today}. */
	public static String dateOfBirth(LocalDate value, LocalDate today) {
		if (value == null) {
			return "Vui lòng chọn ngày sinh";
		}
		if (value.isAfter(today.minusYears(MIN_AGE))) {
			return "Nhân viên phải đủ 15 tuổi";
		}
		return null;
	}

	/** Số điện thoại 10 chữ số bắt đầu bằng 0 (bỏ khoảng trắng). */
	public static String phone(String value) {
		return PHONE.matcher(digits(value)).matches() ? null : "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0";
	}

	public static String citizenId(String value) {
		return CITIZEN_ID.matcher(digits(value)).matches() ? null : "Số CCCD gồm 12 chữ số";
	}

	public static String address(String value) {
		return value != null && value.trim().length() > 255 ? "Địa chỉ tối đa 255 kí tự" : null;
	}

	/** Bỏ khoảng trắng (người dùng hay gõ "0901 234 567"). */
	public static String digits(String value) {
		return value == null ? "" : value.replaceAll("\\s+", "");
	}

	/** Chuỗi rỗng thành {@code null}. */
	public static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}
}
