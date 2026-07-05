package com.omegabook.server.promotions;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.domain.ProductPromotionDetail;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Store;

/**
 * Điều kiện, mức giảm của một chương trình lấy từ yêu cầu, đã bỏ các trường không dùng cho loại khuyến mãi đó:
 * khuyến mãi sản phẩm không có đơn tối thiểu, giảm tối đa, đối tượng khách; khuyến mãi hoá đơn không có "cho đổi
 * trả" (đổi trả chỉ xét theo khuyến mãi sản phẩm).
 */
record Terms(PromotionKind kind, DiscountType discountType, double discount, Double maxDiscount, double minSubtotal,
		boolean membersOnly, CustomerRank minimumRank, boolean excludeDiscountedItems, boolean allowReturns,
		LocalDate startedDate, LocalDate endedDate) {

	static Terms of(PromotionRequest request) {
		boolean order = request.kind() == PromotionKind.ORDER;
		boolean membersOnly = order && request.membersOnly();
		return new Terms(request.kind(), request.discountType(), request.discount(),
				order ? request.maxDiscount() : null, order ? request.minSubtotal() : 0, membersOnly,
				membersOnly ? request.minimumRank() : null, order && request.excludeDiscountedItems(),
				!order && request.allowReturns(), request.startedDate(), request.endedDate());
	}

	void validate(LocalDate today) {
		if (discountType == DiscountType.PERCENT && discount > 100) {
			throw FieldErrors.invalid("discount", "Mức giảm theo % không được lớn hơn 100");
		}
		if (discountType == DiscountType.FIXED_PRICE && kind == PromotionKind.ORDER) {
			throw FieldErrors.invalid("discountType", "Đồng giá chỉ dùng cho khuyến mãi sản phẩm");
		}
		if (maxDiscount != null && discountType != DiscountType.PERCENT) {
			throw FieldErrors.invalid("maxDiscount", "Giảm tối đa chỉ dùng cho khuyến mãi hoá đơn giảm theo %");
		}
		if (endedDate.isBefore(startedDate)) {
			throw FieldErrors.invalid("endedDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		if (endedDate.isBefore(today)) {
			throw FieldErrors.invalid("endedDate", "Ngày kết thúc không được trước hôm nay");
		}
	}

	void applyTo(Promotion promotion, PromotionRequest request) {
		String description = request.description() == null || request.description().isBlank() ? null
				: request.description().trim();
		promotion.define(request.name().trim(), description, discountType, discount, maxDiscount, minSubtotal,
				membersOnly, minimumRank, excludeDiscountedItems, allowReturns, startedDate, endedDate);
	}

	/**
	 * Các trường bị khoá khi chương trình đang diễn ra mà yêu cầu lại khác với chương trình (tên hiển thị).
	 *
	 * @param storeIds   cửa hàng trong yêu cầu, rỗng = toàn chuỗi
	 * @param productIds sản phẩm trong yêu cầu
	 */
	List<String> lockedDifferences(Promotion promotion, Set<String> storeIds, Set<String> productIds) {
		List<String> fields = new ArrayList<>();
		if (!Objects.equals(startedDate, promotion.getStartedDate())) {
			fields.add("Ngày bắt đầu");
		}
		if (discountType != promotion.getDiscountType() || discount != promotion.getDiscount()
				|| !Objects.equals(maxDiscount, promotion.getMaxDiscount())) {
			fields.add("Mức giảm");
		}
		if (minSubtotal != promotion.getMinSubtotal()) {
			fields.add("Đơn tối thiểu");
		}
		if (membersOnly != promotion.isMembersOnly()
				|| membersOnly && minimumRank != promotion.getMinimumRank()) {
			fields.add("Đối tượng khách");
		}
		if (excludeDiscountedItems != promotion.isExcludeDiscountedItems()) {
			fields.add("Không áp dụng cho hàng đang giảm giá");
		}
		Set<String> currentStores = promotion.getStores().stream().map(Store::getStoreId)
				.collect(Collectors.toSet());
		if (!storeIds.equals(currentStores)) {
			fields.add("Cửa hàng áp dụng");
		}
		if (kind == PromotionKind.PRODUCT) {
			Set<String> currentProducts = promotion.getDetails().stream().map(ProductPromotionDetail::getProductId)
					.collect(Collectors.toSet());
			if (!productIds.equals(currentProducts)) {
				fields.add("Sản phẩm");
			}
		}
		return fields;
	}
}
