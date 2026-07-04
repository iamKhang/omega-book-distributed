package com.omegabook.common.dto.promotion;

import java.time.LocalDate;
import java.util.List;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.PromotionKind;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Thêm hoặc sửa chương trình khuyến mãi. Chương trình đang diễn ra chỉ đổi được tên, mô tả, ngày kết thúc và "cho
 * đổi trả"; các trường còn lại phải giữ nguyên.
 *
 * @param storeIds   cửa hàng áp dụng; rỗng hoặc {@code null} = toàn chuỗi
 * @param productIds sản phẩm của khuyến mãi sản phẩm (bỏ qua với khuyến mãi hoá đơn)
 */
public record PromotionRequest(
		@NotBlank(message = "Vui lòng nhập tên chương trình") @Size(max = 200, message = "Tên chương trình tối đa 200 kí tự") String name,
		@Size(max = 500, message = "Mô tả tối đa 500 kí tự") String description,
		@NotNull(message = "Vui lòng chọn loại khuyến mãi") PromotionKind kind,
		@NotNull(message = "Vui lòng chọn cách giảm giá") DiscountType discountType,
		@Positive(message = "Mức giảm phải lớn hơn 0") double discount,
		@Positive(message = "Giảm tối đa phải lớn hơn 0") Double maxDiscount,
		@PositiveOrZero(message = "Giá trị đơn tối thiểu không được âm") double minSubtotal, boolean membersOnly,
		CustomerRank minimumRank, boolean excludeDiscountedItems, boolean allowReturns,
		@NotNull(message = "Vui lòng chọn ngày bắt đầu") LocalDate startedDate,
		@NotNull(message = "Vui lòng chọn ngày kết thúc") LocalDate endedDate, List<String> storeIds,
		List<String> productIds) {

	public PromotionRequest {
		storeIds = storeIds == null ? List.of() : List.copyOf(storeIds);
		productIds = productIds == null ? List.of() : List.copyOf(productIds);
	}
}
