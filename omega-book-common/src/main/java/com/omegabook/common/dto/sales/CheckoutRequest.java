package com.omegabook.common.dto.sales;

import java.util.List;

import com.omegabook.common.enums.PaymentMethod;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * Yêu cầu thanh toán. Server tính lại toàn bộ số tiền, không tin số liệu từ client.
 *
 * @param promotionId khuyến mãi hóa đơn muốn áp dụng; {@code null} để server tự chọn khuyến mãi tốt nhất
 * @param moneyGiven  tiền khách đưa (bắt buộc khi thanh toán tiền mặt; bỏ qua khi ATM)
 * @param draftId     mã đơn lưu tạm đang được xử lí (nếu có) - đơn tạm sẽ được xóa khi thanh toán thành công
 * @param registerId  quầy của máy bán hàng (hoá đơn vào ca đang mở của quầy); {@code null}: quầy duy nhất đang mở ca
 *                    ở cửa hàng
 * @param voucherCode mã voucher đang hiển thị trên màn hình (đúng mã đã báo giá); {@code null} = không dùng voucher
 */
public record CheckoutRequest(@NotBlank(message = "Chưa chọn khách hàng") String customerId, @NotNull(message = "Thiếu danh sách sản phẩm") List<@Valid CartItem> items, String promotionId,
		@NotNull(message = "Chưa chọn phương thức thanh toán") PaymentMethod paymentMethod, @PositiveOrZero(message = "Tiền khách đưa không được âm") Double moneyGiven, String draftId,
		String registerId, @Size(max = 60, message = "Mã voucher quá dài") String voucherCode) {

	public CheckoutRequest(String customerId, List<CartItem> items, String promotionId, PaymentMethod paymentMethod,
			Double moneyGiven, String draftId) {
		this(customerId, items, promotionId, paymentMethod, moneyGiven, draftId, null, null);
	}

	public CheckoutRequest(String customerId, List<CartItem> items, String promotionId, PaymentMethod paymentMethod,
			Double moneyGiven, String draftId, String registerId) {
		this(customerId, items, promotionId, paymentMethod, moneyGiven, draftId, registerId, null);
	}
}
