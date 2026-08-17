package com.omegabook.client.report;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

import com.omegabook.client.print.Money;

/**
 * Định dạng số liệu thống kê. Tiền là số đồng chưa làm tròn: chỉ làm tròn tới đồng khi hiển thị, mọi tổng cộng tính từ
 * số chưa làm tròn.
 */
public final class ReportFormat {

	private static final Locale VIETNAM = Locale.of("vi", "VN");
	private static final String MINUS = "−";
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private ReportFormat() {
	}

	/** Ví dụ {@code 1.250.000 ₫}. */
	public static String money(double amount) {
		return Money.vnd(amount);
	}

	/** {@code null} (không có quyền xem, chưa có số liệu) thành chuỗi rỗng, không phải 0. */
	public static String money(Double amount) {
		return amount == null ? "" : money(amount.doubleValue());
	}

	/** Số nguyên có dấu chấm ngăn cách hàng nghìn, ví dụ {@code 1.234}. */
	public static String number(long value) {
		return NumberFormat.getIntegerInstance(VIETNAM).format(value);
	}

	/** Số thập phân tối đa {@code digits} chữ số sau dấu phẩy, ví dụ {@code 2,5}. */
	public static String decimal(double value, int digits) {
		NumberFormat format = NumberFormat.getNumberInstance(VIETNAM);
		format.setMaximumFractionDigits(digits);
		format.setMinimumFractionDigits(0);
		return format.format(value);
	}

	/** Ví dụ {@code 12,5%}; {@code null} thành chuỗi rỗng. */
	public static String percent(Double value) {
		return value == null ? "" : decimal(value, 1) + "%";
	}

	/** Tỉ lệ phần trăm {@code part / whole}, {@code null} khi {@code whole = 0}. */
	public static Double share(double part, double whole) {
		return whole == 0 ? null : part * 100 / whole;
	}

	/** % thay đổi so với kỳ trước; {@code null} khi kỳ trước bằng 0 (không tính được). */
	public static Double change(double current, double previous) {
		return previous == 0 ? null : (current - previous) * 100 / Math.abs(previous);
	}

	/** Ví dụ {@code ▲ 12,5%}, {@code ▼ 3%}, {@code 0%}; {@code null} thành chuỗi rỗng. */
	public static String changeText(Double change) {
		if (change == null) {
			return "";
		}
		double rounded = Math.round(change * 10) / 10.0;
		if (rounded == 0) {
			return "0%";
		}
		return (rounded > 0 ? "▲ " : "▼ ") + decimal(Math.abs(rounded), 1) + "%";
	}

	/** Tiền rút gọn cho trục biểu đồ: {@code 1,2 tỷ}, {@code 350 tr}, {@code 12 N}. */
	public static String compactMoney(double amount) {
		double abs = Math.abs(amount);
		String sign = amount < 0 ? MINUS : "";
		if (abs >= 1_000_000_000) {
			return sign + decimal(abs / 1_000_000_000, 2) + " tỷ";
		}
		if (abs >= 1_000_000) {
			return sign + decimal(abs / 1_000_000, 1) + " tr";
		}
		if (abs >= 1_000) {
			return sign + decimal(abs / 1_000, 1) + " N";
		}
		return sign + decimal(abs, 0);
	}

	/** {@code 01/12/2026 – 14/12/2026}, hoặc một ngày nếu hai đầu trùng nhau. */
	public static String range(LocalDate from, LocalDate to) {
		if (from == null || to == null) {
			return "";
		}
		return from.equals(to) ? DATE.format(from) : DATE.format(from) + " – " + DATE.format(to);
	}

	/** Khác 0 khi làm tròn tới đồng (bỏ qua sai số dấu phẩy động). */
	public static boolean nonZero(Double amount) {
		return amount != null && Math.round(amount) != 0;
	}
}
