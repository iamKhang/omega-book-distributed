package com.omegabook.common.dto.returns;

import java.util.List;

import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.ReturnType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;

/** Tính thử tiền hoàn/tiền khách bù khi nhân viên đang chọn hàng đổi trả (chưa cần lí do, tài khoản). */
public record ReturnQuoteRequest(@NotBlank(message = "Vui lòng nhập mã hóa đơn") String orderId,
		@NotNull(message = "Vui lòng chọn loại đơn (đổi/trả)") ReturnType type,
		@NotEmpty(message = "Chưa chọn sản phẩm để đổi trả") List<@Valid ReturnLineRequest> lines,
		List<@Valid CartItem> exchangeItems) {

	public ReturnQuoteRequest {
		exchangeItems = exchangeItems == null ? List.of() : exchangeItems;
	}
}
