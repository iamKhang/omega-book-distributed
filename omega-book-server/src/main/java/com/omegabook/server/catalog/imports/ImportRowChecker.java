package com.omegabook.server.catalog.imports;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.omegabook.common.catalog.ProductCodes;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.catalog.ProductService;
import com.omegabook.server.catalog.imports.CellValues.CellRead;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.RawRow;
import com.omegabook.server.common.Texts;
import com.omegabook.server.domain.Brand;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;

/**
 * Kiểm tra một dòng của file nhập và dựng yêu cầu thêm sản phẩm. Dùng <b>đúng các quy tắc của form nhập tay</b>: Bean
 * Validation của {@link ProductRequest} và {@link ProductService#check}, cộng thêm các quy tắc riêng của file (giá là
 * số nguyên đồng, VAT 0/5/8/10, năm xuất bản 1900 tới năm nay, chọn theo tên hiển thị, sách phải có ISBN hoặc mã vạch).
 * Lỗi gắn theo khoá cột ({@link ProductImportColumn#key()}), lỗi chung của dòng có khoá
 * {@link ProductImportColumn#ROW_KEY}.
 */
final class ImportRowChecker {

	/** Tên sản phẩm tối đa (khớp {@code @Size} của {@link ProductRequest#name()}). */
	static final int MAX_NAME_LENGTH = 500;

	/** Kết quả kiểm tra một dòng. */
	record Checked(RawRow row, Map<String, String> cells, Map<String, List<String>> errors, ProductRequest request) {

		String isbn() {
			return request == null ? null : request.isbn();
		}

		String barcode() {
			return request == null ? null : request.barcode();
		}
	}

	private final ProductService productService;
	private final Validator validator;
	private final Brands brands;
	private final int currentYear;

	/**
	 * @param nameKey khoá so tên do CSDL tính ({@code omega_name_key}) cho tên thương hiệu và chữ trong ô thương hiệu
	 *                ({@code null} nếu không có)
	 */
	ImportRowChecker(ProductService productService, Validator validator, List<Brand> brands,
			Function<String, String> nameKey, int currentYear) {
		this.productService = productService;
		this.validator = validator;
		this.brands = new Brands(brands, nameKey);
		this.currentYear = currentYear;
	}

	Checked check(RawRow row) {
		Fields fields = new Fields(row);
		ProductRequest request = row.kind() == ProductKind.BOOK ? book(fields) : stationery(fields);
		if (request != null) {
			// Cùng quy tắc với form nhập tay; lỗi đã có ở ô đó (thông báo của file rõ hơn) thì không thêm
			for (ConstraintViolation<ProductRequest> violation : validator.validate(request)) {
				fields.ruleError(violation.getPropertyPath().toString(), violation.getMessage());
			}
			Map<String, String> ruleErrors = new LinkedHashMap<>();
			productService.check(request, ruleErrors);
			ruleErrors.forEach(fields::ruleError);
		}
		return new Checked(row, fields.cells, fields.errors, request);
	}

	// ------------------------------------------------------------------------------------------------ sách

	private ProductRequest book(Fields f) {
		String isbn = f.code(ProductImportColumn.BOOK_ISBN, ProductCodes::normalizeIsbn);
		String barcode = f.code(ProductImportColumn.BOOK_BARCODE, ProductCodes::normalizeBarcode);
		if (f.blank(ProductImportColumn.BOOK_ISBN) && f.blank(ProductImportColumn.BOOK_BARCODE)) {
			f.error(ProductImportColumn.BOOK_ISBN.key(), "Sách phải có ISBN hoặc mã vạch");
		}
		String name = f.name(ProductImportColumn.BOOK_NAME);
		String author = f.required(ProductImportColumn.BOOK_AUTHOR);
		String publisher = f.required(ProductImportColumn.BOOK_PUBLISHER);
		Integer year = f.parse(ProductImportColumn.BOOK_PUBLISH_YEAR, true, (text, numeric) -> {
			int value = ImportValues.integer(text);
			if (value < 1900 || value > currentYear) {
				throw new IllegalArgumentException("Năm xuất bản phải từ 1900 tới " + currentYear);
			}
			return value;
		});
		Integer pages = f.parse(ProductImportColumn.BOOK_PAGES, true, (text, numeric) -> {
			int value = ImportValues.integer(text);
			if (value < 1) {
				throw new IllegalArgumentException("Số trang phải là số nguyên lớn hơn 0");
			}
			return value;
		});
		Boolean hardCover = f.parse(ProductImportColumn.BOOK_COVER, false,
				(text, numeric) -> ImportValues.hardCover(text));
		String language = f.required(ProductImportColumn.BOOK_LANGUAGE);
		String translator = f.optional(ProductImportColumn.BOOK_TRANSLATOR);
		String description = f.optional(ProductImportColumn.BOOK_DESCRIPTION);
		BookOrigin origin = f.parse(ProductImportColumn.BOOK_ORIGIN, true,
				(text, numeric) -> ImportValues.choice(text, BookOrigin.values(), BookOrigin::displayName));
		BookCategory category = f.parse(ProductImportColumn.BOOK_CATEGORY, true,
				(text, numeric) -> ImportValues.choice(text, BookCategory.values(), BookCategory::displayName));
		Long price = f.parse(ProductImportColumn.BOOK_PRICE, true, ImportValues::price);
		Integer vat = f.parse(ProductImportColumn.BOOK_VAT, true, (text, numeric) -> ImportValues.vat(text));
		BookDetails details = new BookDetails(author, publisher, year, description, pages,
				hardCover != null && hardCover, language, translator, origin, category);
		return new ProductRequest(name, ProductKind.BOOK, price == null ? null : price.doubleValue(),
				vat == null ? null : vat.doubleValue(), details, null, isbn, barcode);
	}

	// ------------------------------------------------------------------------------------------------ VPP

	private ProductRequest stationery(Fields f) {
		String barcode = f.code(ProductImportColumn.STATIONERY_BARCODE, ProductCodes::normalizeBarcode);
		String name = f.name(ProductImportColumn.STATIONERY_NAME);
		StationeryType type = f.parse(ProductImportColumn.STATIONERY_TYPE, true,
				(text, numeric) -> ImportValues.choice(text, StationeryType.values(), StationeryType::displayName));
		String brandId = f.parse(ProductImportColumn.STATIONERY_BRAND, true, (text, numeric) -> brands.resolve(text));
		String color = f.required(ProductImportColumn.STATIONERY_COLOR);
		if (color != null && color.length() > 255) {
			f.error(ProductImportColumn.STATIONERY_COLOR.key(), "Màu sắc tối đa 255 kí tự");
		}
		String material = f.required(ProductImportColumn.STATIONERY_MATERIAL);
		String origin = f.required(ProductImportColumn.STATIONERY_ORIGIN);
		Double weight = f.parse(ProductImportColumn.STATIONERY_WEIGHT, true,
				ImportValues::positiveDecimal);
		Long price = f.parse(ProductImportColumn.STATIONERY_PRICE, true, ImportValues::price);
		Integer vat = f.parse(ProductImportColumn.STATIONERY_VAT, true, (text, numeric) -> ImportValues.vat(text));
		StationeryDetails details = new StationeryDetails(color, weight, material, origin, type, brandId, null);
		return new ProductRequest(name, ProductKind.STATIONERY, price == null ? null : price.doubleValue(),
				vat == null ? null : vat.doubleValue(), null, details, null, barcode);
	}

	// ------------------------------------------------------------------------------------------------

	@FunctionalInterface
	private interface Parser<T> {
		T parse(String text, boolean numericCell);
	}

	/** Giá trị và lỗi của các ô trong một dòng. */
	private static final class Fields {

		private final RawRow row;
		private final Map<String, String> cells = new LinkedHashMap<>();
		private final Map<String, List<String>> errors = new LinkedHashMap<>();

		Fields(RawRow row) {
			this.row = row;
			row.errors().forEach((key, messages) -> messages.forEach(message -> error(key, message)));
			for (ProductImportColumn column : ProductImportColumn.of(row.kind())) {
				CellRead cell = row.cells().get(column);
				if (cell != null && cell.text() != null) {
					cells.put(column.key(), cell.text());
				}
			}
		}

		boolean blank(ProductImportColumn column) {
			CellRead cell = row.cells().get(column);
			return cell == null || cell.blank();
		}

		/** Ô đã có lỗi lúc đọc (công thức lỗi, ảnh trong ô...): không kiểm tra thêm. */
		private boolean unreadable(ProductImportColumn column) {
			CellRead cell = row.cells().get(column);
			return cell != null && cell.error() != null;
		}

		String text(ProductImportColumn column) {
			CellRead cell = row.cells().get(column);
			return cell == null ? null : cell.text();
		}

		String required(ProductImportColumn column) {
			String text = text(column);
			if (text == null && !unreadable(column)) {
				error(column.key(), "Chưa nhập " + column.header());
			}
			return text;
		}

		String optional(ProductImportColumn column) {
			return text(column);
		}

		String name(ProductImportColumn column) {
			String text = required(column);
			if (text != null && text.length() > MAX_NAME_LENGTH) {
				error(column.key(), "Tên tối đa " + MAX_NAME_LENGTH + " kí tự (đang có " + text.length() + ")");
			}
			return text;
		}

		<T> T parse(ProductImportColumn column, boolean required, Parser<T> parser) {
			String text = text(column);
			if (text == null) {
				if (required && !unreadable(column)) {
					error(column.key(), "Chưa nhập " + column.header());
				}
				return null;
			}
			CellRead cell = row.cells().get(column);
			try {
				return parser.parse(text, cell.numeric());
			} catch (IllegalArgumentException e) {
				error(column.key(), e.getMessage());
				return null;
			}
		}

		/** ISBN, mã vạch: chuẩn hoá bằng {@link ProductCodes} (giống form nhập tay); trống thì {@code null}. */
		String code(ProductImportColumn column, Function<String, String> normalizer) {
			String text = text(column);
			if (text == null) {
				return null;
			}
			try {
				String code = normalizer.apply(text);
				if (code != null && code.length() == 12 && row.cells().get(column).numeric()) {
					// EAN-13 bắt đầu bằng 0 ở ô kiểu số còn 12 chữ số, vẫn đúng số kiểm tra (UPC-A) nên không tự phát
					// hiện được; lưu như vậy thì không khớp mã 13 chữ số khi quét và khi kiểm tra trùng
					error(column.key(), "Mã vạch " + code + " ở ô kiểu số chỉ có 12 chữ số, có thể đã mất số 0 ở đầu: "
							+ "hãy định dạng ô là Text rồi gõ lại đủ chữ số (mã UPC-A 12 chữ số cũng gõ lại trong ô Text)");
					return null;
				}
				return code;
			} catch (IllegalArgumentException e) {
				String hint = row.cells().get(column).numeric() && text.length() < 13
						? " (ô kiểu số có thể đã mất số 0 ở đầu: hãy định dạng ô là Text rồi gõ lại)" : "";
				error(column.key(), e.getMessage() + hint);
				return null;
			}
		}

		void error(String key, String message) {
			List<String> messages = errors.computeIfAbsent(key, k -> new ArrayList<>());
			if (!messages.contains(message)) {
				messages.add(message);
			}
		}

		/**
		 * Lỗi theo trường của {@link ProductRequest} (Bean Validation, {@link ProductService#check}) đổi sang khoá
		 * cột. Ô đã có lỗi thì bỏ qua (thông báo của file đã nói rõ).
		 */
		void ruleError(String field, String message) {
			String key = columnKey(row.kind(), field);
			if (!errors.containsKey(key)) {
				error(key, message);
			}
		}
	}

	/** Trường của {@link ProductRequest} ({@code book.publishYear}, {@code stationery.brandId}...) sang khoá cột. */
	static String columnKey(ProductKind kind, String field) {
		String name = field;
		int dot = name.indexOf('.');
		if (dot >= 0) {
			name = name.substring(dot + 1);
		}
		name = switch (name) {
		case "hardCover" -> "cover";
		case "brandId" -> "brand";
		default -> name;
		};
		String key = name;
		boolean known = ProductImportColumn.of(kind).stream().anyMatch(column -> column.key().equals(key));
		return known ? key : ProductImportColumn.ROW_KEY;
	}

	/**
	 * Thương hiệu: "TH0001 - Hải Tiến" (giá trị trong danh sách chọn), mã "TH0001", hoặc đúng tên (không phân biệt
	 * hoa thường, dấu, so bằng {@code omega_name_key} của CSDL như ô tìm kiếm) nếu chỉ một thương hiệu mang tên đó.
	 */
	static final class Brands {

		private static final Pattern WITH_NAME = Pattern.compile("^\\s*([A-Za-z]{2}\\d+)\\s*[-–—:]\\s*.*$");

		private final Map<String, Brand> byId = new LinkedHashMap<>();
		private final Map<String, List<Brand>> byName = new LinkedHashMap<>();
		private final Function<String, String> nameKey;

		Brands(List<Brand> brands, Function<String, String> nameKey) {
			this.nameKey = nameKey;
			for (Brand brand : brands) {
				byId.put(brand.getBrandId(), brand);
				String key = brand.getName() == null ? null : nameKey.apply(brand.getName());
				if (key != null) {
					byName.computeIfAbsent(key, k -> new ArrayList<>()).add(brand);
				}
			}
		}

		String resolve(String text) {
			Matcher matcher = WITH_NAME.matcher(text);
			String id = Texts.normalizeId(matcher.matches() ? matcher.group(1) : text);
			if (byId.containsKey(id)) {
				return id;
			}
			if (matcher.matches()) {
				throw new IllegalArgumentException("Không tìm thấy thương hiệu mã " + id
						+ "; hãy chọn trong danh sách của file mẫu mới");
			}
			String key = nameKey.apply(text);
			List<Brand> named = key == null ? List.of() : byName.getOrDefault(key, List.of());
			if (named.size() == 1) {
				return named.get(0).getBrandId();
			}
			if (named.size() > 1) {
				throw new IllegalArgumentException("Có " + named.size() + " thương hiệu tên \"" + text
						+ "\"; hãy chọn theo mã trong danh sách (ví dụ " + named.get(0).getBrandId() + " - "
						+ named.get(0).getName() + ")");
			}
			throw new IllegalArgumentException("Không tìm thấy thương hiệu \"" + text
					+ "\"; thương hiệu mới phải thêm ở màn hình Thương hiệu trước");
		}
	}
}
