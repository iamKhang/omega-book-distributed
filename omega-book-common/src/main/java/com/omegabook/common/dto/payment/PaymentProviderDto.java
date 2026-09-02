package com.omegabook.common.dto.payment;

import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.PaymentProvider;

/**
 * Một cổng thanh toán và trạng thái cấu hình ở server (không bao giờ kèm khoá bí mật).
 *
 * @param enabled         server đã có đủ thông tin kết nối (biến môi trường); {@code false} thì máy quầy ẩn cổng này
 * @param sandbox         đang nối môi trường thử của cổng (tiền không thật)
 * @param refundSupported cổng có API hoàn tiền (MoMo có; PayOS không: hoàn bằng chuyển khoản tay)
 * @param expirySeconds   thời hạn của mã QR
 */
public record PaymentProviderDto(PaymentProvider provider, PaymentMethod method, String displayName, boolean enabled,
		boolean sandbox, boolean refundSupported, int expirySeconds) {
}
