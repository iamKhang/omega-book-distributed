package com.omegabook.server.catalog.imports;

import java.awt.Color;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductKind;

/**
 * File Excel nhập sản phẩm cho kiểm thử đầu cuối của bản web ({@code E2eServer}, cổng điều khiển
 * {@code GET /import-file}): dựng từ file mẫu thật, một sách hợp lệ có ảnh, một sách lỗi (thiếu tác giả, năm xuất bản
 * sai) và một văn phòng phẩm hợp lệ. Mỗi lần gọi dùng ISBN, mã vạch mới để chạy lại không bị "đã có".
 */
public final class E2eImportFiles {

	private static final AtomicInteger SEQUENCE = new AtomicInteger(700_000);

	private E2eImportFiles() {
	}

	/** Tên các dòng trong file (để test kiểm chữ hiển thị). */
	public static final String VALID_BOOK = "Sách nhập e2e";
	public static final String BROKEN_BOOK = "Sách lỗi e2e";
	public static final String VALID_STATIONERY = "Bút nhập e2e";

	public static byte[] sample() {
		int n = SEQUENCE.addAndGet(3);
		ImportTestFiles.Builder builder = ImportTestFiles.fromTemplate();
		builder.row(1, ImportTestFiles.book(ImportTestFiles.isbn(n), VALID_BOOK));
		builder.pictureInCell(ProductKind.BOOK, 1, ImportTestFiles.png(40, 60, Color.RED), 10, 60);
		Map<ProductImportColumn, Object> broken = ImportTestFiles.book(ImportTestFiles.isbn(n + 1), BROKEN_BOOK);
		broken.remove(ProductImportColumn.BOOK_AUTHOR);
		broken.put(ProductImportColumn.BOOK_PUBLISH_YEAR, 1800);
		builder.row(2, broken);
		builder.row(1, ImportTestFiles.stationery(ImportTestFiles.barcode(n + 2), VALID_STATIONERY));
		return builder.bytes();
	}
}
