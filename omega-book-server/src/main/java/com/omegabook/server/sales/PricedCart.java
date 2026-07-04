package com.omegabook.server.sales;

import java.util.List;

import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.Promotion;

/** Giỏ hàng đã được server tính tiền (dùng nội bộ cho báo giá, thanh toán, lưu tạm). */
record PricedCart(Customer customer, boolean defaultCustomer, List<Item> items, double subTotal,
		PricingCalculator.Choice<Promotion> appliedPromotion, double totalDue,
		List<PricingCalculator.Choice<Promotion>> availablePromotions, List<PricingCalculator.Hint<Promotion>> hints) {

	double orderDiscount() {
		return appliedPromotion == null ? 0 : appliedPromotion.amount();
	}

	/**
	 * @param available tồn bán được của cửa hàng lúc tính tiền
	 * @param promotion khuyến mãi sản phẩm áp dụng cho dòng, {@code null} nếu không có
	 */
	record Item(Product product, PricingCalculator.Line line, int available, Promotion promotion) {

		/** Hàng mua theo khuyến mãi sản phẩm không cho đổi trả thì không đổi trả được. */
		boolean returnable() {
			return promotion == null || promotion.isAllowReturns();
		}
	}
}
