package com.omegabook.server.sales;

import java.util.List;

import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.vouchers.VoucherCalculator;
import com.omegabook.server.vouchers.VoucherCheck;

/**
 * Giỏ hàng đã được server tính tiền (dùng nội bộ cho báo giá, thanh toán, lưu tạm).
 *
 * @param totalDue          {@code subTotal − orderDiscount − voucherDiscount}
 * @param voucher           mã voucher đã xét và dùng được, {@code null} nếu không nhập mã
 * @param voucherEvaluation tiền giảm của voucher và phần của từng dòng (cùng thứ tự với {@code items}), {@code null}
 *                          nếu không có voucher
 * @param betterPromotion   voucher không dùng chung được mà khuyến mãi hoá đơn tốt nhất giảm nhiều hơn: gợi ý bỏ mã
 */
record PricedCart(Customer customer, boolean defaultCustomer, List<Item> items, double subTotal,
		PricingCalculator.Choice<Promotion> appliedPromotion, double totalDue,
		List<PricingCalculator.Choice<Promotion>> availablePromotions, List<PricingCalculator.Hint<Promotion>> hints,
		VoucherCheck voucher, VoucherCalculator.Evaluation voucherEvaluation,
		PricingCalculator.Choice<Promotion> betterPromotion) {

	PricedCart(Customer customer, boolean defaultCustomer, List<Item> items, double subTotal,
			PricingCalculator.Choice<Promotion> appliedPromotion, double totalDue,
			List<PricingCalculator.Choice<Promotion>> availablePromotions,
			List<PricingCalculator.Hint<Promotion>> hints) {
		this(customer, defaultCustomer, items, subTotal, appliedPromotion, totalDue, availablePromotions, hints, null,
				null, null);
	}

	double orderDiscount() {
		return appliedPromotion == null ? 0 : appliedPromotion.amount();
	}

	/** Tiền voucher giảm (đồng chẵn), 0 nếu không có voucher. */
	double voucherDiscount() {
		return voucherEvaluation == null ? 0 : voucherEvaluation.discount();
	}

	/** Phần tiền voucher của dòng thứ {@code index} (đồng chẵn). */
	double voucherShare(int index) {
		return voucherEvaluation == null ? 0 : voucherEvaluation.shares().get(index);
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
