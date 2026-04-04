package com.omegabook.common.dto.returns;

import java.util.List;

import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.ReturnType;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Lập một đơn đổi trả (tính thử dùng {@link ReturnQuoteRequest}).
 *
 * @param exchangeItems sản phẩm khách nhận thay thế; bắt buộc với {@link ReturnType#EXCHANGE}, phải rỗng
 *                      với {@link ReturnType#REFUND}
 * @param bankAccount   bắt buộc khi có tiền phải hoàn cho khách (kế toán chuyển khoản), bỏ qua nếu không
 */
public record ReturnRequest(@NotBlank(message = "Vui lòng nhập mã hóa đơn") String orderId,
		@NotNull(message = "Vui lòng chọn loại đơn (đổi/trả)") ReturnType type,
		@NotBlank(message = "Vui lòng nhập lí do đổi trả") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason,
		@NotEmpty(message = "Chưa chọn sản phẩm để đổi trả") List<@Valid ReturnLineRequest> lines,
		List<@Valid CartItem> exchangeItems, @Valid BankAccount bankAccount) {

	public ReturnRequest {
		exchangeItems = exchangeItems == null ? List.of() : exchangeItems;
	}

	public ReturnQuoteRequest toQuote() {
		return new ReturnQuoteRequest(orderId, type, lines, exchangeItems);
	}
}
