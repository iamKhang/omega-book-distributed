package com.omegabook.client.format;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Locale;

import com.omegabook.client.print.Money;

/**
 * Định dạng hiển thị theo kiểu Việt Nam, dùng chung cho mọi màn hình: tiền {@code 1.234.000 ₫}, số {@code 1.234},
 * ngày {@code dd/MM/yyyy}. Đọc lại được những gì người dùng hay gõ ("1.200.000", "1,200,000", "1200000đ").
 * An toàn đa luồng.
 */
public final class Formats {

	public static final Locale VIETNAM = Locale.of("vi", "VN");
	public static final String DATE_PATTERN = "dd/MM/yyyy";
	public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern(DATE_PATTERN);
	public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
	private static final DateTimeFormatter STRICT_DATE = DateTimeFormatter.ofPattern("d/M/uuuu")
			.withResolverStyle(ResolverStyle.STRICT);

	private Formats() {
	}

	/** {@code 1.234.000 ₫} (khoảng trắng trước ₫ là khoảng trắng không ngắt dòng). */
	public static String money(double amount) {
		return Money.vnd(amount);
	}

	/** {@code null} thành chuỗi rỗng (không có quyền xem, chưa có số liệu), không phải 0. */
	public static String money(Double amount) {
		return amount == null ? "" : money(amount.doubleValue());
	}

	/** {@code 1.234.000} (không có ký hiệu tiền, cho ô nhập). */
	public static String plainMoney(double amount) {
		return NumberFormat.getIntegerInstance(VIETNAM).format(Math.round(amount));
	}

	/** {@code 1.234}. */
	public static String number(long value) {
		return NumberFormat.getIntegerInstance(VIETNAM).format(value);
	}

	/** Tối đa {@code digits} chữ số thập phân, dấu phẩy: {@code 2,5}. */
	public static String decimal(double value, int digits) {
		NumberFormat format = NumberFormat.getNumberInstance(VIETNAM);
		format.setMaximumFractionDigits(digits);
		format.setMinimumFractionDigits(0);
		return format.format(value);
	}

	/** {@code 12,5%}; {@code null} thành chuỗi rỗng. */
	public static String percent(Double value) {
		return value == null ? "" : decimal(value, 1) + "%";
	}

	public static String date(LocalDate value) {
		return value == null ? "" : DATE.format(value);
	}

	public static String dateTime(LocalDateTime value) {
		return value == null ? "" : DATE_TIME.format(value);
	}

	/** Ngày dạng {@code d/M/yyyy} (chấp nhận thiếu số 0), {@code null} nếu rỗng hoặc sai. */
	public static LocalDate parseDate(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		try {
			return LocalDate.parse(text.trim(), STRICT_DATE);
		} catch (DateTimeParseException e) {
			return null;
		}
	}

	/**
	 * Số tiền người dùng gõ: bỏ dấu chấm, dấu phẩy, khoảng trắng, {@code đ}, {@code ₫}. Tiền Việt không có phần lẻ nên
	 * dấu chấm và dấu phẩy đều là dấu ngăn hàng nghìn. {@code null} nếu không hợp lệ.
	 */
	public static Double parseMoney(String text) {
		if (text == null) {
			return null;
		}
		String digits = text.trim().replace(" ", "").replace(" ", "").replace(".", "").replace(",", "")
				.replace("đ", "").replace("₫", "").replace("VND", "").replace("vnd", "");
		if (digits.isEmpty()) {
			return null;
		}
		try {
			double value = Double.parseDouble(digits);
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Số nguyên (bỏ dấu ngăn hàng nghìn), {@code null} nếu không hợp lệ. */
	public static Integer parseInt(String text) {
		if (text == null) {
			return null;
		}
		String digits = text.trim().replace(" ", "").replace(" ", "").replace(".", "").replace(",", "");
		try {
			return digits.isEmpty() ? null : Integer.valueOf(digits);
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static String text(String value) {
		return value == null ? "" : value;
	}

	/** Tên tiếng Việt của enum có {@code displayName()} (mọi enum trong omega-book-common), còn lại toString. */
	public static String label(Object value) {
		if (value == null) {
			return "";
		}
		if (value instanceof Enum<?>) {
			try {
				Object name = value.getClass().getMethod("displayName").invoke(value);
				if (name != null) {
					return name.toString();
				}
			} catch (ReflectiveOperationException e) {
				// enum không có displayName: dùng tên hằng
			}
		}
		return value.toString();
	}
}
