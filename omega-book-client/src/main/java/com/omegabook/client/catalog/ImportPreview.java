package com.omegabook.client.catalog;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;

/**
 * Cách hộp thoại "Nhập sản phẩm từ Excel" trình bày kết quả kiểm tra của server: trạng thái từng dòng, thông báo theo
 * cột, bộ lọc, câu tóm tắt. Không phụ thuộc Swing để kiểm thử được.
 */
public final class ImportPreview {

	/** Tên sheet trong file mẫu (khớp {@link ProductImportRowDto#sheet()}). */
	public static final String BOOK_SHEET = "Sach";
	public static final String STATIONERY_SHEET = "VanPhongPham";

	private ImportPreview() {
	}

	/** Trạng thái hiển thị của một dòng. */
	public enum RowStatus {
		OK("Hợp lệ"), WARNING("Cảnh báo"), ERROR("Lỗi"), SKIPPED("Bỏ qua"), CREATED("Đã thêm"), FAILED("Lỗi khi ghi");

		private final String label;

		RowStatus(String label) {
			this.label = label;
		}

		public String label() {
			return label;
		}

		/** Dòng nằm trong file lỗi. */
		public boolean isError() {
			return this == ERROR || this == FAILED;
		}
	}

	/** Bộ lọc của bảng xem trước. */
	public enum Filter {
		ALL("Tất cả"), VALID("Hợp lệ (sẽ nhập)"), ERRORS("Lỗi"), WARNINGS("Cảnh báo"), SKIPPED("Bỏ qua (đã có)");

		private final String label;

		Filter(String label) {
			this.label = label;
		}

		@Override
		public String toString() {
			return label;
		}

		public boolean accepts(ProductImportRowDto row) {
			RowStatus status = status(row);
			return switch (this) {
			case ALL -> true;
			case VALID -> status == RowStatus.OK || status == RowStatus.WARNING || status == RowStatus.CREATED;
			case ERRORS -> status.isError();
			case WARNINGS -> hasMessages(row.warnings());
			case SKIPPED -> status == RowStatus.SKIPPED;
			};
		}
	}

	public static RowStatus status(ProductImportRowDto row) {
		if (row.outcome() == null) {
			return RowStatus.ERROR;
		}
		return switch (row.outcome()) {
		case CREATE -> hasMessages(row.warnings()) ? RowStatus.WARNING : RowStatus.OK;
		case SKIP -> RowStatus.SKIPPED;
		case ERROR -> RowStatus.ERROR;
		case CREATED -> RowStatus.CREATED;
		case FAILED -> RowStatus.FAILED;
		};
	}

	/** Chữ ở cột trạng thái: dòng bỏ qua ghi rõ sản phẩm đã có, dòng đã thêm ghi mã mới. */
	public static String statusText(ProductImportRowDto row) {
		RowStatus status = status(row);
		if (status == RowStatus.SKIPPED && row.productId() != null) {
			return "Bỏ qua - Đã có " + row.productId();
		}
		if (status == RowStatus.CREATED && row.productId() != null) {
			return "Đã thêm " + row.productId();
		}
		return status.label();
	}

	/** ISBN hoặc mã vạch đã đọc của dòng (ô như người dùng gõ), rỗng nếu không có. */
	public static String code(ProductImportRowDto row) {
		Map<String, String> cells = row.cells() == null ? Map.of() : row.cells();
		String isbn = cells.get(ProductImportColumn.BOOK_ISBN.key());
		String barcode = cells.get(ProductImportColumn.STATIONERY_BARCODE.key());
		if (isbn != null && !isbn.isBlank()) {
			return barcode == null || barcode.isBlank() ? isbn : isbn + " / " + barcode;
		}
		return barcode == null ? "" : barcode;
	}

	/** Giá trị đã đọc của một cột (theo khoá cột), rỗng nếu trống. */
	public static String cell(ProductImportRowDto row, ProductImportColumn column) {
		String value = row.cells() == null ? null : row.cells().get(column.key());
		return value == null ? "" : value;
	}

	/** Lỗi rồi cảnh báo của dòng, mỗi thông báo một dòng dạng "Tên cột: nội dung". */
	public static List<String> messages(ProductImportRowDto row) {
		List<String> lines = new ArrayList<>();
		add(lines, row, row.errors(), "Lỗi");
		add(lines, row, row.warnings(), "Cảnh báo");
		return lines;
	}

	/** Thông báo gộp một dòng cho cột "Thông báo" của bảng. */
	public static String messageSummary(ProductImportRowDto row) {
		return String.join("; ", messages(row));
	}

	private static void add(List<String> lines, ProductImportRowDto row, Map<String, List<String>> messages,
			String kind) {
		if (messages == null) {
			return;
		}
		messages.forEach((key, values) -> {
			if (values != null) {
				for (String message : values) {
					lines.add(kind + " - " + columnName(row.kind(), key) + ": " + message);
				}
			}
		});
	}

	/** Tiêu đề cột theo khoá; lỗi chung của dòng là "Dòng". */
	public static String columnName(ProductKind kind, String key) {
		if (key == null || ProductImportColumn.ROW_KEY.equals(key)) {
			return "Dòng";
		}
		for (ProductImportColumn column : ProductImportColumn.values()) {
			if (column.key().equals(key) && (kind == null || column.kind() == kind)) {
				return column.header();
			}
		}
		return key;
	}

	public static String sheetTitle(String sheet) {
		if (BOOK_SHEET.equals(sheet)) {
			return "Sách";
		}
		if (STATIONERY_SHEET.equals(sheet)) {
			return "Văn phòng phẩm";
		}
		return sheet;
	}

	/** Các dòng của một sheet khớp bộ lọc, theo thứ tự dòng trong file. */
	public static List<ProductImportRowDto> rows(ProductImportDto result, String sheet, Filter filter) {
		if (result == null || result.rows() == null) {
			return List.of();
		}
		return result.rows().stream().filter(row -> sheet.equals(row.sheet()) && filter.accepts(row)).toList();
	}

	/** Câu tóm tắt dưới tên file. */
	public static String summary(ProductImportDto result) {
		StringBuilder text = new StringBuilder();
		text.append(result.totalRows()).append(" dòng có dữ liệu: ");
		if (result.status() == ProductImportStatus.COMMITTED) {
			text.append("đã thêm ").append(result.createdRows()).append(" sản phẩm");
			if (result.failedRows() > 0) {
				text.append(", ").append(result.failedRows()).append(" dòng lỗi khi ghi");
			}
			text.append(", ").append(result.errorRows()).append(" dòng lỗi, ").append(result.skippedRows())
					.append(" dòng bỏ qua");
		} else {
			text.append(result.validRows()).append(" hợp lệ (").append(result.warningRows()).append(" có cảnh báo), ")
					.append(result.errorRows()).append(" lỗi, ").append(result.skippedRows())
					.append(" bỏ qua vì đã có sản phẩm");
		}
		return text.toString();
	}

	/** Có dòng nào để tải file lỗi. */
	public static boolean hasErrors(ProductImportDto result) {
		return result != null && (result.errorRows() > 0 || result.failedRows() > 0);
	}

	/** Bấm "Nhập" được: lần nhập còn chờ ghi và có dòng hợp lệ. */
	public static boolean committable(ProductImportDto result) {
		return result != null && result.status() == ProductImportStatus.VALIDATED && result.validRows() > 0;
	}

	private static boolean hasMessages(Map<String, List<String>> messages) {
		return messages != null && messages.values().stream().anyMatch(list -> list != null && !list.isEmpty());
	}
}
