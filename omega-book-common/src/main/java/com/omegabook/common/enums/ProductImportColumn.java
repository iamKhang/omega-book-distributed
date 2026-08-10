package com.omegabook.common.enums;

import java.util.Arrays;
import java.util.List;

/**
 * Cột của file mẫu nhập sản phẩm, theo đúng thứ tự trong mẫu. Server tìm cột theo tiêu đề (không theo vị trí), nên
 * người dùng chèn, đổi chỗ cột vẫn đọc được. {@link #key()} là khoá của lỗi, cảnh báo và giá trị ô trong kết quả kiểm
 * tra; lỗi không gắn với cột nào dùng khoá {@link #ROW_KEY}.
 */
public enum ProductImportColumn {
	// Sheet sách
	BOOK_ISBN(ProductKind.BOOK, "isbn", "ISBN", false,
			"ISBN-10 hoặc ISBN-13 (định dạng ô Text). Sách phải có ISBN hoặc mã vạch. ISBN-10 tự đổi sang ISBN-13."),
	BOOK_BARCODE(ProductKind.BOOK, "barcode", "Mã vạch", false,
			"Mã vạch in trên bìa (EAN/GTIN 8, 12, 13 hoặc 14 chữ số, định dạng ô Text) nếu khác ISBN."),
	BOOK_NAME(ProductKind.BOOK, "name", "Tên sách", true, "Tối đa 500 kí tự."),
	BOOK_AUTHOR(ProductKind.BOOK, "author", "Tác giả", true, null),
	BOOK_PUBLISHER(ProductKind.BOOK, "publisher", "Nhà xuất bản", true, null),
	BOOK_PUBLISH_YEAR(ProductKind.BOOK, "publishYear", "Năm xuất bản", true, "Từ 1900 tới năm hiện tại."),
	BOOK_PAGES(ProductKind.BOOK, "pageQuantity", "Số trang", true, "Số nguyên lớn hơn 0."),
	BOOK_COVER(ProductKind.BOOK, "cover", "Loại bìa", false, "Bìa mềm (mặc định) hoặc Bìa cứng."),
	BOOK_LANGUAGE(ProductKind.BOOK, "language", "Ngôn ngữ", true, "Chọn trong danh sách hoặc gõ tự do."),
	BOOK_TRANSLATOR(ProductKind.BOOK, "translator", "Dịch giả", false, null),
	BOOK_DESCRIPTION(ProductKind.BOOK, "description", "Tóm tắt", false, null),
	BOOK_ORIGIN(ProductKind.BOOK, "origin", "Nguồn gốc", true, "Trong nước hoặc Ngoài nước."),
	BOOK_CATEGORY(ProductKind.BOOK, "category", "Thể loại", true, "Chọn trong danh sách."),
	BOOK_PRICE(ProductKind.BOOK, "price", "Giá bìa", true, "Số nguyên đồng, lớn hơn 0 (đã gồm VAT)."),
	BOOK_VAT(ProductKind.BOOK, "vat", "VAT (%)", true, "0, 5, 8 hoặc 10."),
	BOOK_IMAGES(ProductKind.BOOK, "images", "Ảnh", false,
			"Dán ảnh nổi (JPEG, PNG, GIF) vào ô; nhiều ảnh thì ảnh bên trái nhất là ảnh chính, tối đa 10 ảnh."),

	// Sheet văn phòng phẩm
	STATIONERY_BARCODE(ProductKind.STATIONERY, "barcode", "Mã vạch", false,
			"EAN/GTIN 8, 12, 13 hoặc 14 chữ số (định dạng ô Text), có thể bỏ trống."),
	STATIONERY_NAME(ProductKind.STATIONERY, "name", "Tên sản phẩm", true, "Tối đa 500 kí tự."),
	STATIONERY_TYPE(ProductKind.STATIONERY, "type", "Loại", true, "Chọn trong danh sách."),
	STATIONERY_BRAND(ProductKind.STATIONERY, "brand", "Thương hiệu", true,
			"Chọn trong danh sách (mã - tên). Thương hiệu mới phải thêm ở màn hình Thương hiệu trước."),
	STATIONERY_COLOR(ProductKind.STATIONERY, "color", "Màu sắc", true, "Tối đa 255 kí tự."),
	STATIONERY_MATERIAL(ProductKind.STATIONERY, "material", "Chất liệu", true, null),
	STATIONERY_ORIGIN(ProductKind.STATIONERY, "origin", "Xuất xứ", true, null),
	STATIONERY_WEIGHT(ProductKind.STATIONERY, "weight", "Trọng lượng (g)", true, "Số lớn hơn 0, đơn vị gam."),
	STATIONERY_PRICE(ProductKind.STATIONERY, "price", "Giá bán", true, "Số nguyên đồng, lớn hơn 0 (đã gồm VAT)."),
	STATIONERY_VAT(ProductKind.STATIONERY, "vat", "VAT (%)", true, "0, 5, 8 hoặc 10."),
	STATIONERY_IMAGES(ProductKind.STATIONERY, "images", "Ảnh", false,
			"Dán ảnh nổi (JPEG, PNG, GIF) vào ô; nhiều ảnh thì ảnh bên trái nhất là ảnh chính, tối đa 10 ảnh.");

	/** Khoá của lỗi, cảnh báo chung cho cả dòng (không thuộc cột nào). */
	public static final String ROW_KEY = "row";

	private final ProductKind kind;
	private final String key;
	private final String header;
	private final boolean required;
	private final String note;

	ProductImportColumn(ProductKind kind, String key, String header, boolean required, String note) {
		this.kind = kind;
		this.key = key;
		this.header = header;
		this.required = required;
		this.note = note;
	}

	public ProductKind kind() {
		return kind;
	}

	/** Khoá ổn định (không dấu) của cột, duy nhất trong một sheet. */
	public String key() {
		return key;
	}

	/** Tiêu đề cột, không kèm dấu {@code *}. */
	public String header() {
		return header;
	}

	/** Tiêu đề như trong file mẫu: cột bắt buộc có thêm {@code *}. */
	public String templateHeader() {
		return required ? header + " *" : header;
	}

	public boolean required() {
		return required;
	}

	/** Ghi chú cách điền (ghi chú của ô tiêu đề trong file mẫu), có thể {@code null}. */
	public String note() {
		return note;
	}

	/** Các cột của một loại sản phẩm theo thứ tự trong file mẫu. */
	public static List<ProductImportColumn> of(ProductKind kind) {
		return Arrays.stream(values()).filter(column -> column.kind == kind).toList();
	}
}
