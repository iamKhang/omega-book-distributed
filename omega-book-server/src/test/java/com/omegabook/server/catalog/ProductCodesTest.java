package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.omegabook.common.catalog.ProductCodes;

/** Quy tắc ISBN, mã vạch dùng chung cho form nhập tay và nhập Excel (lớp ở module common). */
class ProductCodesTest {

	@Test
	void isbn13IsKeptAndSeparatorsAreRemoved() {
		assertThat(ProductCodes.normalizeIsbn("978-0-306-40615-7")).isEqualTo("9780306406157");
		assertThat(ProductCodes.normalizeIsbn(" 978 0306 40615 7 ")).isEqualTo("9780306406157");
		assertThat(ProductCodes.normalizeIsbn("ISBN 978-0-306-40615-7")).isEqualTo("9780306406157");
		assertThat(ProductCodes.normalizeIsbn("ISBN-13: 9780306406157")).isEqualTo("9780306406157");
		// Chữ số toàn chiều (gõ bằng bộ gõ tiếng Nhật/Trung) và dấu gạch dài
		assertThat(ProductCodes.normalizeIsbn("９７８０３０６４０６１５７")).isEqualTo("9780306406157");
		assertThat(ProductCodes.normalizeIsbn("978–0–306–40615–7")).isEqualTo("9780306406157");
	}

	@Test
	void isbn10IsConvertedTo13() {
		assertThat(ProductCodes.normalizeIsbn("0-306-40615-2")).isEqualTo("9780306406157");
		assertThat(ProductCodes.isbn10To13("0306406152")).isEqualTo("9780306406157");
		// Số kiểm tra X (= 10), viết hoa hay thường đều nhận
		assertThat(ProductCodes.normalizeIsbn("0-8044-2957-X")).isEqualTo("9780804429573");
		assertThat(ProductCodes.normalizeIsbn("080442957x")).isEqualTo("9780804429573");
	}

	@Test
	void wrongCheckDigitsAreRejected() {
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("0-306-40615-3"))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("ISBN-10")
				.hasMessageContaining("sai số kiểm tra");
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("9780306406158"))
				.hasMessageContaining("sai số kiểm tra");
		assertThatThrownBy(() -> ProductCodes.normalizeBarcode("036000291453"))
				.hasMessageContaining("sai số kiểm tra");
	}

	@Test
	void isbnShapeErrorsExplainTheRule() {
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("97803064061")).hasMessageContaining("10 hoặc 13");
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("97803O6406157")).hasMessageContaining("chỉ gồm chữ số");
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("ISBN")).hasMessageContaining("Chưa nhập");
		// Mã vạch GS1 Việt Nam (893) gõ nhầm vào ô ISBN: gợi ý chuyển sang ô mã vạch
		assertThatThrownBy(() -> ProductCodes.normalizeIsbn("8935235226272")).hasMessageContaining("978 hoặc 979")
				.hasMessageContaining("mã vạch");
	}

	@Test
	void barcodesOfAllGtinLengthsAreAccepted() {
		assertThat(ProductCodes.normalizeBarcode("96385074")).isEqualTo("96385074"); // EAN-8
		assertThat(ProductCodes.normalizeBarcode("036000291452")).isEqualTo("036000291452"); // UPC-A
		assertThat(ProductCodes.normalizeBarcode("893-5235-226272")).isEqualTo("8935235226272"); // EAN-13
		assertThat(ProductCodes.normalizeBarcode("10012345678902")).isEqualTo("10012345678902"); // GTIN-14
		// Mã vạch sách chính là ISBN-13
		assertThat(ProductCodes.normalizeBarcode("9780306406157")).isEqualTo("9780306406157");
	}

	@Test
	void badBarcodesAreRejected() {
		assertThatThrownBy(() -> ProductCodes.normalizeBarcode("123456789")).hasMessageContaining("8, 12, 13 hoặc 14");
		assertThatThrownBy(() -> ProductCodes.normalizeBarcode("ABC12345")).hasMessageContaining("chỉ gồm chữ số");
	}

	@Test
	void blankMeansNoCode() {
		assertThat(ProductCodes.normalizeIsbn(null)).isNull();
		assertThat(ProductCodes.normalizeIsbn("  ")).isNull();
		assertThat(ProductCodes.normalizeBarcode("")).isNull();
	}

	@Test
	void lenientVariantsReturnNullInsteadOfThrowing() {
		assertThat(ProductCodes.isbnOrNull("0306406152")).isEqualTo("9780306406157");
		assertThat(ProductCodes.isbnOrNull("SP11020001")).isNull();
		assertThat(ProductCodes.barcodeOrNull("8935235226272")).isEqualTo("8935235226272");
		assertThat(ProductCodes.barcodeOrNull("8935235226273")).isNull();
		assertThat(ProductCodes.gtinCheckValid("9780306406157")).isTrue();
		assertThat(ProductCodes.gtinCheckValid("9780306406150")).isFalse();
	}
}
