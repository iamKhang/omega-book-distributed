package com.omegabook.server.payments;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.payments.gateway.PaymentGateway;

/** Các cổng đang có (mỗi {@link PaymentGateway} là một bean). */
@Component
public class PaymentGateways {

	private final Map<PaymentProvider, PaymentGateway> gateways = new EnumMap<>(PaymentProvider.class);

	public PaymentGateways(List<PaymentGateway> all) {
		for (PaymentGateway gateway : all) {
			if (gateways.put(gateway.provider(), gateway) != null) {
				throw new IllegalStateException("Hai cổng cùng " + gateway.provider());
			}
		}
	}

	/** Cổng của một nhà cung cấp (kể cả chưa cấu hình), {@code null} nếu chưa cài đặt. */
	public PaymentGateway get(PaymentProvider provider) {
		return gateways.get(provider);
	}

	/** Cổng đã cấu hình, không thì {@code PAYMENT_PROVIDER_DISABLED}. */
	public PaymentGateway requireEnabled(PaymentProvider provider) {
		PaymentGateway gateway = gateways.get(provider);
		if (gateway == null || !gateway.enabled()) {
			throw new ApiException(ApiErrorCode.PAYMENT_PROVIDER_DISABLED, provider.displayName()
					+ " chưa được cấu hình ở máy chủ", Map.of("provider", provider.name()));
		}
		return gateway;
	}
}
