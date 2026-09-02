package com.omegabook.server.payments;

import java.time.Clock;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Limit;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.repository.GatewayRefundRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;

/**
 * Tác vụ nền (mỗi {@code omega.payments.reconcile-interval}): hỏi cổng các mã còn chờ (kể cả khi không máy quầy nào
 * đang chờ), mã đã huỷ / hết hạn trong {@code late-window} (bắt tiền tới muộn khi cổng không gọi về được), khoản xác
 * nhận tay chưa có xác nhận của cổng, lệnh hoàn chưa rõ kết quả; làm tiếp việc tạo hoá đơn bị dừng giữa chừng.
 */
@Component
public class PaymentReconciler {

	private static final Logger log = LoggerFactory.getLogger(PaymentReconciler.class);
	private static final int BATCH = 50;
	private static final java.time.Duration RECENT = java.time.Duration.ofMinutes(30);

	private final PaymentAttemptRepository attempts;
	private final GatewayRefundRepository refunds;
	private final PaymentAttemptService attemptService;
	private final PaymentFinalizer finalizer;
	private final GatewayRefundService refundService;
	private final OmegaProperties.Payments settings;
	private final Clock clock;

	public PaymentReconciler(PaymentAttemptRepository attempts, GatewayRefundRepository refunds,
			PaymentAttemptService attemptService, PaymentFinalizer finalizer, GatewayRefundService refundService,
			OmegaProperties properties, Clock clock) {
		this.attempts = attempts;
		this.refunds = refunds;
		this.attemptService = attemptService;
		this.finalizer = finalizer;
		this.refundService = refundService;
		this.settings = properties.payments();
		this.clock = clock;
	}

	@Scheduled(fixedDelayString = "${omega.payments.reconcile-interval:60s}", initialDelayString = "30s")
	public void scheduled() {
		if (settings.reconcileEnabled()) {
			run();
		}
	}

	/** Một lượt đối soát (test gọi trực tiếp). */
	public void run() {
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDateTime checkedBefore = now.minus(settings.pollInterval());
		for (String id : attempts.findPaidWithoutBill(Limit.of(BATCH))) {
			safely(id, () -> finalizer.createBill(id));
		}
		for (String id : attempts.findPendingToCheck(checkedBefore, Limit.of(BATCH))) {
			safely(id, () -> attempts.findById(id).ifPresent(a -> attemptService.refresh(a, true)));
		}
		// Mã đã đóng, mã xác nhận tay: hỏi thưa hơn. Đóng trong 30 phút: mỗi chu kì; tới late-window: mỗi 30 phút.
		LocalDateTime slowBefore = now.minus(settings.reconcileInterval()).plusSeconds(1);
		for (String id : attempts.findRecentlyClosedToCheck(now.minus(RECENT), slowBefore, Limit.of(BATCH))) {
			safely(id, () -> attempts.findById(id).ifPresent(a -> attemptService.refresh(a, true)));
		}
		for (String id : attempts.findRecentlyClosedToCheck(now.minus(settings.lateWindow()), now.minus(RECENT),
				Limit.of(BATCH))) {
			safely(id, () -> attempts.findById(id).ifPresent(a -> attemptService.refresh(a, true)));
		}
		for (String id : attempts.findManualUnconfirmed(now.minus(settings.lateWindow()), slowBefore,
				Limit.of(BATCH))) {
			safely(id, () -> attempts.findById(id).ifPresent(a -> attemptService.refresh(a, true)));
		}
		for (Long id : refunds.findPendingToCheck(slowBefore, Limit.of(BATCH))) {
			safely("hoàn " + id, () -> refundService.checkPending(id));
		}
	}

	private static void safely(String id, Runnable action) {
		try {
			action.run();
		} catch (RuntimeException e) {
			log.warn("Đối soát {} lỗi: {}", id, e.toString());
		}
	}
}
