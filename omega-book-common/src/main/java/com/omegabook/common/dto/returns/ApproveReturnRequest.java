package com.omegabook.common.dto.returns;

import com.omegabook.common.enums.PaymentMethod;

/**
 * @param paymentMethod cách khách trả phần chênh lệch; bắt buộc khi đơn có số tiền khách phải trả thêm
 */
public record ApproveReturnRequest(PaymentMethod paymentMethod) {
}
