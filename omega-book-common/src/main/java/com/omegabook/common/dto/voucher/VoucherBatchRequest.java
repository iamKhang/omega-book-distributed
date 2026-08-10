package com.omegabook.common.dto.voucher;

import java.time.LocalDate;
import java.util.List;

import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Thêm hoặc sửa đợt phát hành voucher. Đợt nháp sửa được mọi thứ (trừ tiền tố khi đợt đã có mã); đợt đã kích hoạt
 * chỉ đổi được tên, mô tả và ngày kết thúc (không trước hôm nay), các trường khác phải giữ nguyên.
 *
 * @param prefix                    tiền tố của mã sinh tự động, 0..6 kí tự trong bảng 31 kí tự, không bắt đầu bằng SP
 *                                  + chữ số; {@code null} = không có tiền tố
 * @param discountType              {@code PERCENT} hoặc {@code PRICE} ({@code FIXED_PRICE} không dùng cho voucher)
 * @param discount                  phần trăm (tối đa 100) hoặc số tiền giảm
 * @param maxDiscount               giảm tối đa, chỉ với giảm %; {@code null} = không giới hạn
 * @param minSubtotal               giá trị tối thiểu của phần hàng được giảm
 * @param membersOnly               chỉ khách thành viên (khách lẻ không dùng được)
 * @param minimumRank               hạng thành viên tối thiểu khi {@code membersOnly}
 * @param combineWithOrderPromotion dùng cùng khuyến mãi hoá đơn (voucher tính sau, trên phần còn lại); tắt: voucher
 *                                  thay khuyến mãi hoá đơn
 * @param excludeDiscountedItems    không giảm cho hàng đang hưởng khuyến mãi sản phẩm
 * @param customerBound             mỗi mã phải gắn với một thành viên khi phát hành, chỉ người đó dùng được
 * @param startDate                 ngày bắt đầu của đợt; {@code null} = dùng được ngay khi phát hành
 * @param endDate                   ngày kết thúc của đợt (tính cả ngày đó); {@code null} khi chỉ dùng {@code validDays}
 * @param validDays                 mã dùng được N ngày kể từ ngày phát hành (tính cả ngày phát hành); {@code null} =
 *                                  theo ngày kết thúc của đợt. Hạn của mỗi mã là phần giao của hai cách
 * @param storeIds                  cửa hàng áp dụng; rỗng hoặc {@code null} = toàn chuỗi
 */
public record VoucherBatchRequest(
		@NotBlank(message = "Vui lòng nhập tên đợt phát hành") @Size(max = 200, message = "Tên đợt tối đa 200 kí tự") String name,
		@Size(max = 500, message = "Mô tả tối đa 500 kí tự") String description,
		@Size(max = 20, message = "Tiền tố tối đa 6 kí tự") String prefix,
		@NotNull(message = "Vui lòng chọn cách giảm giá") DiscountType discountType,
		@Positive(message = "Mức giảm phải lớn hơn 0") double discount,
		@Positive(message = "Giảm tối đa phải lớn hơn 0") Double maxDiscount,
		@PositiveOrZero(message = "Giá trị đơn tối thiểu không được âm") double minSubtotal, boolean membersOnly,
		CustomerRank minimumRank, boolean combineWithOrderPromotion, boolean excludeDiscountedItems,
		boolean customerBound, LocalDate startDate, LocalDate endDate,
		@Positive(message = "Số ngày dùng phải lớn hơn 0") @Max(value = 3650, message = "Số ngày dùng tối đa 3650") Integer validDays,
		List<String> storeIds) {

	public VoucherBatchRequest {
		storeIds = storeIds == null ? List.of() : List.copyOf(storeIds);
	}
}
