package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.StationeryType;

class CatalogIdsTest {

	@Test
	void productPrefixesMatchLegacyFormat() {
		// Dữ liệu cũ: SP11020001 (sách trong nước, Kinh tế), SP12020001 (ngoại văn), SP20050007 (giấy)
		assertThat(CatalogIds.bookPrefix(BookOrigin.LOCAL, BookCategory.ECONOMICS)).isEqualTo("SP1102");
		assertThat(CatalogIds.bookPrefix(BookOrigin.FOREIGN, BookCategory.LANGUAGE_LEARNING)).isEqualTo("SP1208");
		assertThat(CatalogIds.stationeryPrefix(StationeryType.PAPER_PRODUCTS)).isEqualTo("SP2005");
		assertThat(CatalogIds.length("SP1102")).isEqualTo(10);
	}

	@Test
	void customerPrefixUsesBirthYearAndGender() {
		assertThat(CatalogIds.customerPrefix(LocalDate.of(1982, 5, 1), Gender.MALE)).isEqualTo("KH19821");
		assertThat(CatalogIds.customerPrefix(LocalDate.of(2018, 1, 1), Gender.FEMALE)).isEqualTo("KH20180");
		assertThat(CatalogIds.length("KH19821")).isEqualTo(11);
	}
}
