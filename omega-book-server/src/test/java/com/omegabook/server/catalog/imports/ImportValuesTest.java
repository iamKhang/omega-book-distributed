package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;

class ImportValuesTest {

	@ParameterizedTest
	@CsvSource(delimiter = '|', value = { "120000|120000", "120.000|120000", "120,000|120000", "120.000đ|120000",
			"120.000 đ|120000", "120 000 VNĐ|120000", "120000vnd|120000", "1.250.000 ₫|1250000", "45000 đồng|45000",
			"1 250 000|1250000", "007000|7000" })
	void textPricesAcceptThousandSeparatorsAndCurrency(String text, long expected) {
		assertThat(ImportValues.price(text, false)).isEqualTo(expected);
	}

	@Test
	void numericCellPriceMustBeWholeDong() {
		assertThat(ImportValues.price("120000", true)).isEqualTo(120000);
		assertThat(ImportValues.price("120000.0", true)).isEqualTo(120000);
		assertThatThrownBy(() -> ImportValues.price("12.5", true)).hasMessageContaining("số nguyên đồng");
	}

	@ParameterizedTest
	@ValueSource(strings = { "12.5", "12.50", "1.20.000", "12,5", "1.000,5", "abc", "120k", "-5000", "đ" })
	void ambiguousOrNonNumericTextPricesAreRejected(String text) {
		assertThatThrownBy(() -> ImportValues.price(text, false)).isInstanceOf(IllegalArgumentException.class)
				.hasMessageContaining("Giá phải là số nguyên đồng");
	}

	@Test
	void priceMustBePositiveAndNotHuge() {
		assertThatThrownBy(() -> ImportValues.price("0", false)).hasMessageContaining("lớn hơn 0");
		assertThatThrownBy(() -> ImportValues.price("1234567890123", false)).hasMessageContaining("quá lớn");
	}

	@ParameterizedTest
	@CsvSource({ "0,0", "5,5", "8,8", "10,10", "10%,10", "5.0,5", "'8,0',8", "10 %,10" })
	void vatAcceptsAllowedRates(String text, int expected) {
		assertThat(ImportValues.vat(text)).isEqualTo(expected);
	}

	@ParameterizedTest
	@ValueSource(strings = { "7", "10.5", "100", "abc", "-5" })
	void vatRejectsOtherValues(String text) {
		assertThatThrownBy(() -> ImportValues.vat(text)).hasMessageContaining("0, 5, 8 hoặc 10");
	}

	@Test
	void integersAndDecimals() {
		assertThat(ImportValues.integer("300")).isEqualTo(300);
		assertThat(ImportValues.integer("300.0")).isEqualTo(300);
		assertThatThrownBy(() -> ImportValues.integer("300.5")).hasMessageContaining("số nguyên");
		assertThatThrownBy(() -> ImportValues.integer("ba trăm")).hasMessageContaining("số nguyên");
		assertThat(ImportValues.positiveDecimal("12,5")).isEqualTo(12.5);
		assertThat(ImportValues.positiveDecimal("12.5")).isEqualTo(12.5);
		assertThat(ImportValues.positiveDecimal("15 g")).isEqualTo(15);
		assertThat(ImportValues.positiveDecimal("250Gram")).isEqualTo(250);
		assertThatThrownBy(() -> ImportValues.positiveDecimal("0")).hasMessageContaining("lớn hơn 0");
		assertThatThrownBy(() -> ImportValues.positiveDecimal("nặng")).hasMessageContaining("Phải là số");
	}

	@Test
	void weightTextFollowsTheVietnameseGroupingLikePrices() {
		// Dấu chấm theo sau đúng ba chữ số là phân cách hàng nghìn (giống cột giá, file mẫu hướng dẫn 120.000)
		assertThat(ImportValues.positiveDecimal("1.200")).isEqualTo(1200);
		assertThat(ImportValues.positiveDecimal("1.200 g")).isEqualTo(1200);
		assertThat(ImportValues.positiveDecimal("12.500,5")).isEqualTo(12500.5);
		assertThat(ImportValues.positiveDecimal("1,2")).isEqualTo(1.2);
		assertThat(ImportValues.positiveDecimal("0.500")).isEqualTo(0.5);
		assertThat(ImportValues.positiveDecimal("2.25")).isEqualTo(2.25);
		// Ô số: dấu chấm là dấu thập phân
		assertThat(ImportValues.positiveDecimal("1.2", true)).isEqualTo(1.2);
		assertThat(ImportValues.positiveDecimal("1.200", true)).isEqualTo(1.2);
		// Cách viết không rõ nghĩa: báo lỗi thay vì đoán
		assertThatThrownBy(() -> ImportValues.positiveDecimal("1,200.5")).hasMessageContaining("Phải là số");
		assertThatThrownBy(() -> ImportValues.positiveDecimal("1.2.3")).hasMessageContaining("Phải là số");
		assertThatThrownBy(() -> ImportValues.positiveDecimal("1,2,3")).hasMessageContaining("Phải là số");
	}

	@Test
	void choicesMatchDisplayNamesWithoutAccentsOrCase() {
		assertThat(ImportValues.choice("Văn học", BookCategory.values(), BookCategory::displayName))
				.isEqualTo(BookCategory.LITERATURE);
		assertThat(ImportValues.choice("  van HOC ", BookCategory.values(), BookCategory::displayName))
				.isEqualTo(BookCategory.LITERATURE);
		assertThat(ImportValues.choice("tâm lý - kỹ năng sống", BookCategory.values(), BookCategory::displayName))
				.isEqualTo(BookCategory.PSYCHOLOGY);
		assertThat(ImportValues.choice("FOREIGN", BookOrigin.values(), BookOrigin::displayName))
				.isEqualTo(BookOrigin.FOREIGN);
		assertThatThrownBy(() -> ImportValues.choice("Truyện tranh", BookCategory.values(), BookCategory::displayName))
				.hasMessageContaining("Văn học");
	}

	@Test
	void coverDefaultsToSoftCover() {
		assertThat(ImportValues.hardCover(null)).isFalse();
		assertThat(ImportValues.hardCover("Bìa mềm")).isFalse();
		assertThat(ImportValues.hardCover("BIA CUNG")).isTrue();
		assertThat(ImportValues.hardCover("cứng")).isTrue();
		assertThatThrownBy(() -> ImportValues.hardCover("Bìa da")).isInstanceOf(IllegalArgumentException.class);
	}
}
