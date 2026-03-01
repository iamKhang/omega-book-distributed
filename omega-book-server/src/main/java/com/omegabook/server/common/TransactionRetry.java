package com.omegabook.server.common;

import java.util.function.Supplier;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.common.error.ApiErrorCode;

/**
 * Chạy một thao tác trong transaction riêng và thử lại khi gặp trùng khóa hoặc
 * bị SQL Server chọn làm nạn nhân deadlock.
 * <p>
 * Mã hóa đơn/ca làm việc được sinh bằng cách đọc mã lớn nhất rồi cộng 1; khi hai
 * máy thao tác cùng lúc, một bên sẽ bị trùng khóa chính. Transaction đó được
 * rollback toàn bộ (kể cả trừ tồn kho) rồi chạy lại với mã mới.
 */
@Component
public class TransactionRetry {

	private static final Logger log = LoggerFactory.getLogger(TransactionRetry.class);
	private static final int MAX_ATTEMPTS = 5;

	private final TransactionTemplate transactionTemplate;

	public TransactionRetry(PlatformTransactionManager transactionManager) {
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	public <T> T execute(Supplier<T> action) {
		for (int attempt = 1;; attempt++) {
			try {
				return transactionTemplate.execute(status -> action.get());
			} catch (RuntimeException ex) {
				// Lỗi có thể là DataIntegrityViolationException (qua repository) hoặc
				// ConstraintViolationException của Hibernate (khi flush trực tiếp).
				if (!RetryableErrors.isRetryable(ex)) {
					throw ex;
				}
				if (attempt >= MAX_ATTEMPTS) {
					throw new ApiException(ApiErrorCode.CONCURRENT_UPDATE);
				}
				log.info("Xung đột khi lưu (lần {}): {} - thử lại", attempt,
						RetryableErrors.isDeadlock(ex) ? "deadlock" : "trùng mã");
			}
		}
	}
}
