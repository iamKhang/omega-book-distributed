package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;

class ProductPricingTest {

	@Test
	void foreignBookUsesRate1_6() {
		// Hệ thống cũ tính 131.400 x 1.4 x 1.1 = 202.356 cho mọi sách, kể cả ngoại văn.
		assertThat(ProductPricing.price(ProductKind.BOOK, BookOrigin.FOREIGN, 131_400, 10)).isEqualTo(231_264);
	}

	@Test
	void localBookUsesRate1_4() {
		assertThat(ProductPricing.price(ProductKind.BOOK, BookOrigin.LOCAL, 131_400, 10)).isEqualTo(202_356);
	}

	@Test
	void stationeryRateDependsOnCostPrice() {
		assertThat(ProductPricing.price(ProductKind.STATIONERY, null, 19_999, 0)).isEqualTo(31_998); // x1.6
		assertThat(ProductPricing.price(ProductKind.STATIONERY, null, 20_000, 0)).isEqualTo(30_000); // x1.5
	}

	@Test
	void priceIsRoundedHalfUpToWholeDong() {
		// 24.690 x 1.5 x 1.08 = 39.997,8
		assertThat(ProductPricing.price(ProductKind.STATIONERY, null, 24_690, 8)).isEqualTo(39_998);
		// 12.345 x 1.6 x 1.08 = 21.332,16
		assertThat(ProductPricing.price(ProductKind.STATIONERY, null, 12_345, 8)).isEqualTo(21_332);
		// 20.001 x 1.5 = 30.001,5 (làm tròn lên)
		assertThat(ProductPricing.price(ProductKind.STATIONERY, null, 20_001, 0)).isEqualTo(30_002);
	}
}
