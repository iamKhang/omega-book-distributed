package com.omegabook.server.catalog.imports;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;

/**
 * Tìm dòng tiêu đề và vị trí các cột theo tiêu đề (bỏ dấu {@code *}, không phân biệt hoa thường, dấu, khoảng trắng
 * thừa), không theo vị trí: người dùng chèn, đổi chỗ, thêm cột riêng vẫn đọc được. Cột lạ (kể cả cột "Lỗi" của file
 * lỗi) bị bỏ qua.
 */
final class ImportHeaders {

	/** Dòng tiêu đề nằm trong vài dòng đầu (người dùng có thể chèn một dòng tên bảng phía trên). */
	static final int MAX_HEADER_ROW = 10;

	/** Tên gọi khác người dùng hay dùng cho cùng một cột (đã bỏ dấu, chữ thường). */
	private static final Map<ProductImportColumn, List<String>> ALIASES = Map.ofEntries(
			Map.entry(ProductImportColumn.BOOK_ISBN, List.of("ma isbn", "isbn-13", "isbn 13")),
			Map.entry(ProductImportColumn.BOOK_BARCODE, List.of("barcode", "ma vach (ean)", "ean")),
			Map.entry(ProductImportColumn.BOOK_NAME, List.of("ten san pham", "ten")),
			Map.entry(ProductImportColumn.BOOK_PUBLISHER, List.of("nxb")),
			Map.entry(ProductImportColumn.BOOK_PUBLISH_YEAR, List.of("nam xb")),
			Map.entry(ProductImportColumn.BOOK_PRICE, List.of("gia ban", "gia")),
			Map.entry(ProductImportColumn.BOOK_VAT, List.of("vat", "thue vat (%)", "thue gtgt (%)")),
			Map.entry(ProductImportColumn.BOOK_IMAGES, List.of("anh bia", "hinh anh", "hinh")),
			Map.entry(ProductImportColumn.STATIONERY_BARCODE, List.of("barcode", "ean")),
			Map.entry(ProductImportColumn.STATIONERY_NAME, List.of("ten")),
			Map.entry(ProductImportColumn.STATIONERY_TYPE, List.of("loai van phong pham", "loai vpp")),
			Map.entry(ProductImportColumn.STATIONERY_COLOR, List.of("mau")),
			Map.entry(ProductImportColumn.STATIONERY_WEIGHT, List.of("trong luong")),
			Map.entry(ProductImportColumn.STATIONERY_PRICE, List.of("gia")),
			Map.entry(ProductImportColumn.STATIONERY_VAT, List.of("vat", "thue vat (%)", "thue gtgt (%)")),
			Map.entry(ProductImportColumn.STATIONERY_IMAGES, List.of("hinh anh", "hinh")));

	/** Vị trí dòng tiêu đề và các cột tìm được (chỉ số bắt đầu từ 0). */
	record Layout(int headerRow, Map<ProductImportColumn, Integer> columns) {

		Integer column(ProductImportColumn column) {
			return columns.get(column);
		}
	}

	private ImportHeaders() {
	}

	/**
	 * @return bố cục của sheet; dòng tiêu đề là dòng đầu tiên (trong {@value #MAX_HEADER_ROW} dòng đầu) có cột tên
	 *         sản phẩm
	 * @throws IllegalArgumentException với thông báo tiếng Việt nếu không thấy dòng tiêu đề, thiếu cột bắt buộc hoặc
	 *                                  một cột xuất hiện hai lần
	 */
	static Layout locate(Sheet sheet, ProductKind kind) {
		Map<String, ProductImportColumn> byKey = keys(kind);
		ProductImportColumn nameColumn = kind == ProductKind.BOOK ? ProductImportColumn.BOOK_NAME
				: ProductImportColumn.STATIONERY_NAME;
		int last = Math.min(sheet.getLastRowNum(), MAX_HEADER_ROW - 1);
		for (int r = sheet.getFirstRowNum(); r >= 0 && r <= last; r++) {
			Row row = sheet.getRow(r);
			if (row == null) {
				continue;
			}
			Map<ProductImportColumn, Integer> columns = new EnumMap<>(ProductImportColumn.class);
			List<String> duplicates = new ArrayList<>();
			for (Cell cell : row) {
				String text = CellValues.read(cell, false).text();
				ProductImportColumn column = text == null ? null : byKey.get(key(text));
				if (column == null) {
					continue;
				}
				if (columns.putIfAbsent(column, cell.getColumnIndex()) != null) {
					duplicates.add(column.header());
				}
			}
			if (!columns.containsKey(nameColumn)) {
				continue;
			}
			if (!duplicates.isEmpty()) {
				throw new IllegalArgumentException("Sheet " + sheet.getSheetName() + " có cột trùng tiêu đề: "
						+ String.join(", ", duplicates));
			}
			List<String> missing = ProductImportColumn.of(kind).stream()
					.filter(column -> column.required() && !columns.containsKey(column))
					.map(ProductImportColumn::templateHeader).toList();
			if (!missing.isEmpty()) {
				throw new IllegalArgumentException("Sheet " + sheet.getSheetName() + " thiếu cột bắt buộc: "
						+ String.join(", ", missing));
			}
			return new Layout(r, columns);
		}
		throw new IllegalArgumentException("Sheet " + sheet.getSheetName() + " không có dòng tiêu đề (cần cột \""
				+ nameColumn.templateHeader() + "\" trong " + MAX_HEADER_ROW + " dòng đầu)");
	}

	/** Khoá so tiêu đề: bỏ dấu {@code *}, dấu, gộp khoảng trắng, chữ thường. */
	static String key(String header) {
		return ImportValues.key(header.replace("*", " "));
	}

	private static Map<String, ProductImportColumn> keys(ProductKind kind) {
		Map<String, ProductImportColumn> keys = new HashMap<>();
		for (ProductImportColumn column : ProductImportColumn.of(kind)) {
			keys.put(key(column.header()), column);
			for (String alias : ALIASES.getOrDefault(column, List.of())) {
				keys.putIfAbsent(alias, column);
			}
		}
		return keys;
	}
}
