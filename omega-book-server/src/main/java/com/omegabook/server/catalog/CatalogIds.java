package com.omegabook.server.catalog;

import java.time.LocalDate;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.common.SequentialIds;

/**
 * Tiền tố mã danh mục, giữ đúng định dạng của hệ thống cũ (phần số thứ tự 4 chữ số do
 * {@link SequentialIds} sinh):
 * <ul>
 * <li>Sách: {@code SP1} + nguồn gốc (1 trong nước, 2 ngoại văn) + thể loại 2 chữ số, ví dụ SP1102xxxx</li>
 * <li>Văn phòng phẩm: {@code SP20} + loại 2 chữ số, ví dụ SP2005xxxx</li>
 * <li>Khách hàng: {@code KH} + năm sinh + giới tính (1 nam, 0 nữ), ví dụ KH19821xxxx</li>
 * <li>Thương hiệu: {@code TH}xxxx; nhà cung cấp: {@code NCC}xxxx</li>
 * </ul>
 */
public final class CatalogIds {

	public static final String BRAND_PREFIX = "TH";
	public static final String SUPPLIER_PREFIX = "NCC";

	private CatalogIds() {
	}

	public static String bookPrefix(BookOrigin origin, BookCategory category) {
		return "SP1" + (origin.ordinal() + 1) + twoDigits(category.ordinal() + 1);
	}

	public static String stationeryPrefix(StationeryType type) {
		return "SP20" + twoDigits(type.ordinal() + 1);
	}

	public static String customerPrefix(LocalDate dateOfBirth, Gender gender) {
		return "KH" + String.format("%04d", dateOfBirth.getYear()) + (gender.isMale() ? "1" : "0");
	}

	/** Độ dài đầy đủ của mã có tiền tố này. */
	public static int length(String prefix) {
		return prefix.length() + SequentialIds.SEQUENCE_DIGITS;
	}

	private static String twoDigits(int value) {
		return String.format("%02d", value);
	}
}
