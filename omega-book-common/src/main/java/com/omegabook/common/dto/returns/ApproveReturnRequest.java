package com.omegabook.common.dto.returns;

import com.omegabook.common.enums.PaymentMethod;

/**
 * @param paymentMethod cách khách trả phần chênh lệch; bắt buộc khi đơn có số tiền khách phải trả thêm
 * @param registerId    quầy thu tiền chênh lệch (máy đang xác nhận); {@code null}: quầy duy nhất đang mở ca ở cửa
 *                      hàng gốc của người xác nhận
 */
public record ApproveReturnRequest(PaymentMethod paymentMethod, String registerId) {

	public ApproveReturnRequest(PaymentMethod paymentMethod) {
		this(paymentMethod, null);
	}
}
