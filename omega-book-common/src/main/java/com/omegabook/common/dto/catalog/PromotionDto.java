package com.omegabook.common.dto.catalog;

import java.time.LocalDate;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;

/**
 * Chương trình khuyến mãi như màn hình bán hàng, hoá đơn cần (không kèm danh sách sản phẩm, cửa hàng).
 *
 * @param discount               phần trăm ({@code PERCENT}), số tiền ({@code PRICE}) hoặc giá đồng giá
 *                               ({@code FIXED_PRICE})
 * @param maxDiscount            giảm tối đa của khuyến mãi hoá đơn kiểu %, {@code null} = không giới hạn
 * @param minSubtotal            giá trị đơn tối thiểu của khuyến mãi hoá đơn
 * @param membersOnly            khuyến mãi hoá đơn chỉ dành cho thành viên (khách lẻ không được)
 * @param minimumRank            hạng thành viên tối thiểu khi {@code membersOnly}
 * @param excludeDiscountedItems khuyến mãi hoá đơn không tính hàng đang hưởng khuyến mãi sản phẩm
 * @param allowReturns           hàng mua theo khuyến mãi sản phẩm này được đổi trả
 */
public record PromotionDto(String promotionId, String name, PromotionKind kind, DiscountType discountType,
		double discount, Double maxDiscount, double minSubtotal, boolean membersOnly, CustomerRank minimumRank,
		boolean excludeDiscountedItems, boolean allowReturns, LocalDate startedDate, LocalDate endedDate) {
}
