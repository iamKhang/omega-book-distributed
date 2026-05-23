package com.omegabook.server.purchasing;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PurchaseOrderRulesTest {

	@Test
	void discountedCostIsRoundedToWholeDong() {
		assertThat(PurchaseOrderService.discounted(100_000, 30)).isEqualTo(70_000);
		assertThat(PurchaseOrderService.discounted(33_333, 33.3)).isEqualTo(22_233);
		assertThat(PurchaseOrderService.discounted(50_000, 0)).isEqualTo(50_000);
		assertThat(PurchaseOrderService.discounted(50_000, 100)).isZero();
	}

	@Test
	void suggestionRefillsToTwiceTheMinimum() {
		assertThat(PurchaseOrderService.suggestedQuantity(5, 2)).isEqualTo(8);
		assertThat(PurchaseOrderService.suggestedQuantity(5, 0)).isEqualTo(10);
		assertThat(PurchaseOrderService.suggestedQuantity(3, 6)).isEqualTo(1);
	}
}
