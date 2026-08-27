package com.omegabook.client.report;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Phần tính của Thống kê hàng hoá, không phụ thuộc giao diện (chép từ {@code ProductReport_GUI} của bản Swing để bản
 * JavaFX dùng chung): lọc dòng sản phẩm trên máy, gộp nhóm (thể loại, nhà xuất bản, loại văn phòng phẩm, thương hiệu),
 * sắp nhóm theo chỉ số, dòng tổng và câu tổng.
 */
public final class ProductGroups {

	private ProductGroups() {
	}

	/** Cách gộp nhóm. Thể loại, nhà xuất bản chỉ có ở sách; loại, thương hiệu chỉ có ở văn phòng phẩm. */
	public enum Grouping {
		BOOK_CATEGORY("Thể loại sách", ProductKind.BOOK), PUBLISHER("Nhà xuất bản", ProductKind.BOOK),
		STATIONERY_TYPE("Loại văn phòng phẩm", ProductKind.STATIONERY),
		BRAND("Thương hiệu", ProductKind.STATIONERY);

		private final String displayName;
		private final ProductKind kind;

		Grouping(String displayName, ProductKind kind) {
			this.displayName = displayName;
			this.kind = kind;
		}

		public String displayName() {
			return displayName;
		}

		/** Loại sản phẩm của cách gộp này. */
		public ProductKind kind() {
			return kind;
		}

		/** Khoá gộp nhóm và tên hiển thị của một dòng. */
		String[] key(ProductSalesRow row) {
			return switch (this) {
			case BOOK_CATEGORY -> enumKey(row.bookCategory());
			case STATIONERY_TYPE -> enumKey(row.stationeryType());
			case PUBLISHER -> textKey(row.publisher());
			case BRAND -> textKey(row.brandName());
			};
		}

		private static String[] enumKey(Enum<?> value) {
			return value == null ? new String[] { "", ReportText.UNKNOWN }
					: new String[] { value.name(), Formats.label(value) };
		}

		private static String[] textKey(String value) {
			String display = tidy(value);
			return display.isEmpty() ? new String[] { "", ReportText.UNKNOWN }
					: new String[] { normalize(value), display };
		}
	}

	/** Chỉ số dùng để vẽ, sắp xếp các nhóm. */
	public enum Measure {
		NET_REVENUE("Doanh thu thuần", GroupRow::netRevenue, true),
		NET_QUANTITY("Số lượng thực bán", row -> row.netQuantity(), false),
		GROSS_PROFIT("Lợi nhuận gộp", row -> row.grossProfit() == null ? 0 : row.grossProfit(), true);

		private final String displayName;
		private final ToDoubleFunction<GroupRow> value;
		private final boolean money;

		Measure(String displayName, ToDoubleFunction<GroupRow> value, boolean money) {
			this.displayName = displayName;
			this.value = value;
			this.money = money;
		}

		public String displayName() {
			return displayName;
		}

		public double value(GroupRow row) {
			return value.applyAsDouble(row);
		}

		public boolean money() {
			return money;
		}

		public String format(double amount) {
			return money ? ReportFormat.money(amount) : ReportFormat.number(Math.round(amount));
		}

		/** Các chỉ số được chọn: lợi nhuận gộp chỉ khi người xem có quyền. */
		public static List<Measure> available(boolean profit) {
			List<Measure> result = new ArrayList<>();
			for (Measure measure : values()) {
				if (profit || measure != GROSS_PROFIT) {
					result.add(measure);
				}
			}
			return result;
		}
	}

	/** Số liệu một nhóm (hoặc dòng tổng). Các trường giá vốn, lợi nhuận {@code null} khi không có quyền. */
	public record GroupRow(String label, int products, int soldQuantity, int returnedQuantity, double netSalesAmount,
			double netRevenue, Double costedRevenue, Double cost, Double grossProfit, Double share) {

		public int netQuantity() {
			return soldQuantity - returnedQuantity;
		}

		public Double grossMargin() {
			return grossProfit == null || costedRevenue == null || costedRevenue == 0 ? null
					: grossProfit * 100 / costedRevenue;
		}
	}

	/**
	 * Bộ lọc trên máy. Ô bỏ trống ({@code null}, chuỗi rỗng) là không lọc. Nhà xuất bản, thương hiệu so theo khoá đã
	 * chuẩn hoá ({@link #normalize}).
	 */
	public record Filter(String search, ProductKind kind, BookCategory category, StationeryType stationeryType,
			String publisher, String brand) {

		public static final Filter NONE = new Filter(null, null, null, null, null, null);

		public boolean matches(ProductSalesRow row) {
			String text = search == null ? "" : search.trim().toLowerCase(Locale.ROOT);
			return (text.isEmpty() || contains(row.productId(), text) || contains(row.name(), text))
					&& (kind == null || row.kind() == kind) && (category == null || row.bookCategory() == category)
					&& (stationeryType == null || row.stationeryType() == stationeryType)
					&& (publisher == null
							|| row.kind() == ProductKind.BOOK && publisher.equals(normalize(row.publisher())))
					&& (brand == null
							|| row.kind() == ProductKind.STATIONERY && brand.equals(normalize(row.brandName())));
		}

		/** Có lọc gì không. */
		public boolean active() {
			return search != null && !search.isBlank() || kind != null || category != null || stationeryType != null
					|| publisher != null || brand != null;
		}

		public Filter withSearch(String value) {
			return new Filter(value, kind, category, stationeryType, publisher, brand);
		}

		private static boolean contains(String value, String search) {
			return value != null && value.toLowerCase(Locale.ROOT).contains(search);
		}
	}

	public static List<ProductSalesRow> filter(List<ProductSalesRow> rows, Filter filter) {
		return rows.stream().filter(filter::matches).toList();
	}

	/**
	 * Gộp các dòng theo nhóm, chỉ lấy sản phẩm thuộc loại của cách gộp, sắp giảm dần theo chỉ số (cùng giá trị thì
	 * theo tên).
	 */
	public static List<GroupRow> group(List<ProductSalesRow> rows, Grouping grouping, Measure measure,
			boolean profit) {
		List<ProductSalesRow> members = members(rows, grouping);
		double totalRevenue = members.stream().mapToDouble(ProductSalesRow::netRevenue).sum();
		Map<String, List<ProductSalesRow>> byKey = new LinkedHashMap<>();
		Map<String, String> names = new LinkedHashMap<>();
		for (ProductSalesRow row : members) {
			String[] key = grouping.key(row);
			byKey.computeIfAbsent(key[0], k -> new ArrayList<>()).add(row);
			names.putIfAbsent(key[0], key[1]);
		}
		List<GroupRow> groups = new ArrayList<>();
		byKey.forEach((key, list) -> groups.add(sum(names.get(key), list, totalRevenue, profit)));
		groups.sort(Comparator.comparingDouble((GroupRow row) -> measure.value(row)).reversed()
				.thenComparing(GroupRow::label, String.CASE_INSENSITIVE_ORDER));
		return groups;
	}

	/** Dòng tổng của các sản phẩm thuộc loại của cách gộp; {@code null} nếu không có sản phẩm nào. */
	public static GroupRow total(List<ProductSalesRow> rows, Grouping grouping, boolean profit) {
		List<ProductSalesRow> members = members(rows, grouping);
		double totalRevenue = members.stream().mapToDouble(ProductSalesRow::netRevenue).sum();
		return members.isEmpty() ? null : sum("Tổng", members, totalRevenue, profit);
	}

	private static List<ProductSalesRow> members(List<ProductSalesRow> rows, Grouping grouping) {
		return rows.stream().filter(row -> row.kind() == grouping.kind()).toList();
	}

	private static GroupRow sum(String label, List<ProductSalesRow> rows, double totalRevenue, boolean profit) {
		int sold = 0;
		int returned = 0;
		double netSales = 0;
		double revenue = 0;
		double costed = 0;
		double cost = 0;
		double grossProfit = 0;
		for (ProductSalesRow row : rows) {
			sold += row.soldQuantity();
			returned += row.returnedQuantity();
			netSales += row.netSalesAmount();
			revenue += row.netRevenue();
			costed += value(row, ProductSalesRow::costedRevenue);
			cost += value(row, ProductSalesRow::cost);
			grossProfit += value(row, ProductSalesRow::grossProfit);
		}
		long products = rows.stream().map(ProductSalesRow::productId).filter(Objects::nonNull).distinct().count();
		return new GroupRow(label, (int) products, sold, returned, netSales, revenue, profit ? costed : null,
				profit ? cost : null, profit ? grossProfit : null, ReportFormat.share(revenue, totalRevenue));
	}

	private static double value(ProductSalesRow row, Function<ProductSalesRow, Double> field) {
		Double value = field.apply(row);
		return value == null ? 0 : value;
	}

	/**
	 * Lựa chọn nhà xuất bản (sách) hoặc thương hiệu (văn phòng phẩm) của số liệu: khoá chuẩn hoá → tên hiển thị (lần
	 * gặp đầu tiên), sắp theo tên không phân biệt hoa thường.
	 */
	public static Map<String, String> makers(List<ProductSalesRow> rows, ProductKind kind) {
		Map<String, String> unique = new LinkedHashMap<>();
		for (ProductSalesRow row : rows) {
			if (row.kind() != kind) {
				continue;
			}
			String name = kind == ProductKind.BOOK ? row.publisher() : row.brandName();
			String display = tidy(name);
			if (!display.isEmpty()) {
				unique.putIfAbsent(normalize(name), display);
			}
		}
		Map<String, String> sorted = new LinkedHashMap<>();
		unique.entrySet().stream().sorted(Map.Entry.comparingByValue(String.CASE_INSENSITIVE_ORDER))
				.forEach(entry -> sorted.put(entry.getKey(), entry.getValue()));
		return sorted;
	}

	/** Bỏ khoảng trắng thừa: "  NXB   Trẻ " thành "NXB Trẻ". */
	public static String tidy(String value) {
		return value == null ? "" : value.trim().replaceAll("\\s+", " ");
	}

	/** Khoá so sánh tên nhà xuất bản, thương hiệu (chữ tự do): bỏ khoảng trắng thừa, không phân biệt hoa thường. */
	public static String normalize(String value) {
		return tidy(value).toLowerCase(Locale.ROOT);
	}

	/** Nhóm của sản phẩm: thể loại sách hoặc loại văn phòng phẩm. */
	public static String groupName(ProductSalesRow row) {
		Enum<?> group = row.kind() == ProductKind.STATIONERY ? row.stationeryType() : row.bookCategory();
		return group == null ? "" : Formats.label(group);
	}

	/** Nhà xuất bản (sách) hoặc thương hiệu (văn phòng phẩm). */
	public static String makerName(ProductSalesRow row) {
		return tidy(row.kind() == ProductKind.STATIONERY ? row.brandName() : row.publisher());
	}

	/** Câu tổng dưới bảng sản phẩm, ví dụ "12 sản phẩm (lọc từ 40) · SL thực bán: 30 · Doanh thu thuần: ...". */
	public static String totalsText(List<ProductSalesRow> rows, int all, boolean profit) {
		long net = 0;
		double revenue = 0;
		double costed = 0;
		double grossProfit = 0;
		for (ProductSalesRow row : rows) {
			net += row.netQuantity();
			revenue += row.netRevenue();
			costed += row.costedRevenue() == null ? 0 : row.costedRevenue();
			grossProfit += row.grossProfit() == null ? 0 : row.grossProfit();
		}
		StringBuilder text = new StringBuilder();
		text.append(ReportFormat.number(rows.size())).append(" sản phẩm");
		if (rows.size() != all) {
			text.append(" (lọc từ ").append(ReportFormat.number(all)).append(")");
		}
		text.append("  ·  SL thực bán: ").append(ReportFormat.number(net));
		text.append("  ·  Doanh thu thuần: ").append(ReportFormat.money(revenue));
		if (profit) {
			text.append("  ·  Lợi nhuận gộp: ").append(ReportFormat.money(grossProfit));
			Double margin = ReportFormat.share(grossProfit, costed);
			if (margin != null) {
				text.append(" (").append(ReportFormat.percent(margin)).append(")");
			}
		}
		return text.toString();
	}

	/** Ghi chú dưới biểu đồ nhóm (như bản Swing). */
	public static String groupNote(Grouping grouping, Measure measure) {
		return "Chỉ tính " + grouping.kind().displayName().toLowerCase(Locale.ROOT)
				+ (grouping == Grouping.PUBLISHER
						? "; tên nhà xuất bản gộp không phân biệt hoa thường, khoảng trắng"
						: "")
				+ (measure == Measure.GROSS_PROFIT ? "; lợi nhuận gộp chỉ tính phần doanh thu đã có giá vốn" : "")
				+ ".";
	}
}
