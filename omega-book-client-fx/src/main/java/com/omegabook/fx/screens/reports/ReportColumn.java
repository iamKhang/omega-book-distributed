package com.omegabook.fx.screens.reports;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import com.omegabook.client.export.ReportExcel;
import com.omegabook.client.format.Formats;
import com.omegabook.client.report.ReportFormat;

/**
 * Một cột của bảng thống kê (khai báo, không dính giao diện): cách lấy giá trị từ một dòng, kiểu số liệu (định dạng,
 * canh lề, sắp xếp đúng, ô số khi xuất Excel), cột giá vốn/lợi nhuận (ẩn hẳn khi người xem không có quyền) hay cột kỳ
 * so sánh (ẩn khi không so sánh), chữ thay cho ô trống.
 *
 * @param value    lấy giá trị từ một dòng ({@code null}: ô trống)
 * @param profit   cột giá vốn, lợi nhuận: chỉ hiện khi người xem có quyền
 * @param compare  cột của kỳ so sánh: chỉ hiện khi có so sánh
 * @param nullText chữ thay cho ô trống (ví dụ "Chưa bán"), {@code null} để trống
 */
public record ReportColumn<T>(String name, Kind kind, Function<? super T, ?> value, double width, boolean profit,
		boolean compare, String nullText) {

	/** Kiểu số liệu của cột. Tiền, phần trăm là {@link Double}; phần trăm đã nhân 100. */
	public enum Kind {
		TEXT(ReportExcel.Format.TEXT),
		INTEGER(ReportExcel.Format.INTEGER),
		MONEY(ReportExcel.Format.MONEY),
		PERCENT(ReportExcel.Format.PERCENT),
		DECIMAL(ReportExcel.Format.DECIMAL),
		DATE(ReportExcel.Format.DATE),
		DATE_TIME(ReportExcel.Format.DATE_TIME);

		private final ReportExcel.Format format;

		Kind(ReportExcel.Format format) {
			this.format = format;
		}

		public ReportExcel.Format format() {
			return format;
		}

		public boolean numeric() {
			return this == INTEGER || this == MONEY || this == PERCENT || this == DECIMAL;
		}
	}

	private static <T> ReportColumn<T> of(String name, Kind kind, Function<? super T, ?> value, double width) {
		return new ReportColumn<>(name, kind, value, width, false, false, null);
	}

	public static <T> ReportColumn<T> text(String name, Function<? super T, ?> value, double width) {
		return of(name, Kind.TEXT, value, width);
	}

	public static <T> ReportColumn<T> integer(String name, Function<? super T, ?> value) {
		return of(name, Kind.INTEGER, value, 100);
	}

	public static <T> ReportColumn<T> money(String name, Function<? super T, ?> value) {
		return of(name, Kind.MONEY, value, 140);
	}

	public static <T> ReportColumn<T> percent(String name, Function<? super T, ?> value) {
		return of(name, Kind.PERCENT, value, 110);
	}

	public static <T> ReportColumn<T> decimal(String name, Function<? super T, ?> value) {
		return of(name, Kind.DECIMAL, value, 100);
	}

	public static <T> ReportColumn<T> dateTime(String name, Function<? super T, ?> value) {
		return of(name, Kind.DATE_TIME, value, 140);
	}

	/** Cột giá vốn, lợi nhuận. */
	public ReportColumn<T> profitOnly() {
		return new ReportColumn<>(name, kind, value, width, true, compare, nullText);
	}

	/** Cột của kỳ so sánh. */
	public ReportColumn<T> compareOnly() {
		return new ReportColumn<>(name, kind, value, width, profit, true, nullText);
	}

	public ReportColumn<T> withWidth(double newWidth) {
		return new ReportColumn<>(name, kind, value, newWidth, profit, compare, nullText);
	}

	public ReportColumn<T> whenEmpty(String text) {
		return new ReportColumn<>(name, kind, value, width, profit, compare, text);
	}

	/** Cột có hiện với quyền và chế độ so sánh đang có không. */
	public boolean visible(boolean profitVisible, boolean compareVisible) {
		return (profitVisible || !profit) && (compareVisible || !compare);
	}

	/** Giá trị đã chuẩn hoá theo kiểu cột (số nguyên, số thực, chữ tiếng Việt của enum), {@code null} nếu trống. */
	public Object read(T row) {
		Object raw = value.apply(row);
		if (raw == null) {
			return null;
		}
		return switch (kind) {
		case INTEGER -> raw instanceof Number number ? Integer.valueOf(number.intValue()) : raw;
		case MONEY, PERCENT, DECIMAL -> raw instanceof Number number ? Double.valueOf(number.doubleValue()) : raw;
		case TEXT -> raw instanceof String ? raw : Formats.label(raw);
		default -> raw;
		};
	}

	/** Chữ hiển thị của một ô (ô trống thì {@link #nullText}). */
	public String display(Object value) {
		if (value == null) {
			return nullText == null ? "" : nullText;
		}
		return format(kind, value);
	}

	/** Chữ hiển thị của một giá trị theo kiểu cột. */
	public static String format(Kind kind, Object value) {
		if (value == null) {
			return "";
		}
		return switch (kind) {
		case INTEGER -> value instanceof Number number ? ReportFormat.number(number.longValue()) : value.toString();
		case MONEY -> value instanceof Number number ? ReportFormat.money(number.doubleValue()) : value.toString();
		case PERCENT -> value instanceof Number number ? ReportFormat.percent(number.doubleValue()) : value.toString();
		case DECIMAL -> value instanceof Number number ? ReportFormat.decimal(number.doubleValue(), 2)
				: value.toString();
		case DATE -> value instanceof LocalDate date ? Formats.date(date) : value.toString();
		case DATE_TIME -> value instanceof LocalDateTime dateTime ? Formats.dateTime(dateTime) : value.toString();
		case TEXT -> value.toString();
		};
	}

	/** Sắp xếp theo giá trị gốc (số theo số, ngày theo ngày, chữ không phân biệt hoa thường); ô trống đứng đầu. */
	@SuppressWarnings({ "unchecked", "rawtypes" })
	public static final Comparator<Object> VALUE_ORDER = Comparator.nullsFirst((a, b) -> {
		if (a instanceof String x && b instanceof String y) {
			return String.CASE_INSENSITIVE_ORDER.compare(x, y);
		}
		if (a instanceof Comparable x && a.getClass() == b.getClass()) {
			return x.compareTo(b);
		}
		return a.toString().compareTo(b.toString());
	});

	/**
	 * Bảng Excel: các cột đang hiện, các dòng theo thứ tự đang hiện, dòng tổng ở cuối (in đậm). Ô trống ghi
	 * {@link #nullText} nếu có.
	 */
	public static <T> ReportExcel.Table excel(String caption, List<ReportColumn<T>> columns, List<T> rows, T total) {
		List<ReportExcel.Column> excelColumns = columns.stream()
				.map(column -> new ReportExcel.Column(column.name(), column.kind().format())).toList();
		List<List<Object>> data = new ArrayList<>();
		for (T row : rows) {
			data.add(values(columns, row));
		}
		if (total != null) {
			data.add(values(columns, total));
		}
		return new ReportExcel.Table(caption, excelColumns, data, total != null);
	}

	private static <T> List<Object> values(List<ReportColumn<T>> columns, T row) {
		List<Object> values = new ArrayList<>(columns.size());
		for (ReportColumn<T> column : columns) {
			Object value = column.read(row);
			values.add(value == null ? column.nullText() : value);
		}
		return values;
	}
}
