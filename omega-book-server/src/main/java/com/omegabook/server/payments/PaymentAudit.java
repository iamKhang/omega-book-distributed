package com.omegabook.server.payments;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.common.enums.PaymentProvider;
import com.omegabook.server.domain.PaymentEvent;
import com.omegabook.server.payments.gateway.GatewayAudit;
import com.omegabook.server.repository.PaymentEventRepository;

/**
 * Nhật ký thanh toán qua cổng: mỗi lời gọi cổng, mỗi lần cổng gọi về (kể cả chữ kí sai), mỗi thao tác tay. Ghi trong
 * transaction riêng để không mất dòng nào khi thao tác chính rollback. Nội dung đã bỏ chữ kí, khoá (xem
 * {@link com.omegabook.server.payments.gateway.Sanitizer}).
 */
@Component
public class PaymentAudit {

	private static final Logger log = LoggerFactory.getLogger(PaymentAudit.class);

	private final PaymentEventRepository repository;
	private final TransactionTemplate requiresNew;
	private final Clock clock;

	public PaymentAudit(PaymentEventRepository repository, PlatformTransactionManager transactionManager, Clock clock) {
		this.repository = repository;
		this.requiresNew = new TransactionTemplate(transactionManager);
		this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
		this.clock = clock;
	}

	public void record(String attemptId, Long refundId, PaymentProvider provider, String kind, String outcome,
			Integer httpStatus, String resultCode, String message, String employeeId, String remoteAddress,
			String payload) {
		log.info("Thanh toán {} {} {} {}: {} (mã {}){}", provider, attemptId == null ? "-" : attemptId, kind, outcome,
				message == null ? "" : message, resultCode == null ? "-" : resultCode,
				httpStatus == null ? "" : " HTTP " + httpStatus);
		try {
			requiresNew.executeWithoutResult(status -> repository.save(new PaymentEvent(attemptId, refundId, provider,
					kind, outcome, httpStatus, resultCode, message, employeeId, remoteAddress, payload,
					LocalDateTime.now(clock))));
		} catch (RuntimeException e) {
			// Không để lỗi ghi nhật ký làm hỏng thao tác thanh toán.
			log.warn("Không ghi được nhật ký thanh toán {} {}: {}", attemptId, kind, e.toString());
		}
	}

	/** Nhật ký cho các lời gọi cổng của một lần thanh toán. */
	public GatewayAudit of(String attemptId, Long refundId, PaymentProvider provider, String employeeId) {
		return (kind, outcome, httpStatus, resultCode, message, payload) -> record(attemptId, refundId, provider, kind,
				outcome, httpStatus, resultCode, message, employeeId, null, payload);
	}
}
