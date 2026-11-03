package com.omegabook.server.admin;

import java.time.Duration;
import java.util.Collections;
import java.util.EnumMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.server.config.OmegaProperties;

/**
 * Giá trị đang áp dụng của các tham số Cài đặt hệ thống (bảng SystemSetting), đọc qua bộ nhớ đệm. Khoá chưa có trong
 * CSDL dùng giá trị mặc định trong application.yml.
 * <p>
 * Bộ nhớ đệm được bỏ ngay khi sửa và một lần nữa khi transaction sửa kết thúc. Một lần đọc chạy song song với lần sửa
 * (đọc được dữ liệu cũ, trước khi transaction sửa commit) không ghi đè bộ nhớ đệm đã bỏ: mỗi lần bỏ tăng số thế hệ, kết
 * quả đọc chỉ được giữ lại nếu số thế hệ chưa đổi.
 */
@Component
public class SystemSettings {

	private static final Logger LOGGER = LoggerFactory.getLogger(SystemSettings.class);
	private static final long MEGABYTE = 1024L * 1024;

	private final JdbcTemplate jdbc;
	private final Map<SystemSettingKey, Integer> defaults;
	private final AtomicLong generation = new AtomicLong();
	private volatile Map<SystemSettingKey, Integer> cache;

	public SystemSettings(JdbcTemplate jdbc, OmegaProperties properties) {
		this.jdbc = jdbc;
		this.defaults = Collections.unmodifiableMap(defaults(properties));
	}

	/** Giá trị mặc định (application.yml), đã đưa về trong khoảng cho phép. */
	static Map<SystemSettingKey, Integer> defaults(OmegaProperties p) {
		Map<SystemSettingKey, Integer> values = new EnumMap<>(SystemSettingKey.class);
		values.put(SystemSettingKey.RETURN_WINDOW_DAYS, p.returns().windowDays());
		values.put(SystemSettingKey.REFUND_DAYS, p.returns().refundDays());
		values.put(SystemSettingKey.MAX_DRAFTS_PER_EMPLOYEE, p.sales().maxDraftsPerEmployee());
		values.put(SystemSettingKey.DRAFT_MAX_AGE_HOURS, ceil(p.sales().draftCleanup().maxAge().toMinutes(), 60));
		values.put(SystemSettingKey.VOUCHER_MAX_FAILED_ATTEMPTS, p.vouchers().maxFailedAttempts());
		values.put(SystemSettingKey.VOUCHER_FAILED_WINDOW_MINUTES,
				ceil(p.vouchers().failedAttemptWindow().toSeconds(), 60));
		values.put(SystemSettingKey.MAX_IMAGES_PER_PRODUCT, p.catalog().maxImagesPerProduct());
		values.put(SystemSettingKey.MAX_IMAGE_MEGABYTES, ceil(p.catalog().maxImageBytes().toBytes(), MEGABYTE));
		values.put(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT, p.pettyCash().approvalLimit());
		for (SystemSettingKey key : SystemSettingKey.values()) {
			int value = values.get(key);
			int clamped = Math.max(key.min(), Math.min(key.max(), value));
			if (clamped != value) {
				LOGGER.warn("{} = {} nằm ngoài khoảng {}..{} của Cài đặt hệ thống, dùng {}", key.property(), value,
						key.min(), key.max(), clamped);
				values.put(key, clamped);
			}
		}
		return values;
	}

	private static int ceil(long value, long unit) {
		return (int) Math.min(Integer.MAX_VALUE, (value + unit - 1) / unit);
	}

	/**
	 * Lần khởi động đầu sau V13 (và khi có khoá mới): ghi giá trị mặc định đang đặt trong application.yml cho khoá chưa
	 * có trong CSDL. Khoá đã có thì giữ nguyên.
	 */
	@EventListener(ApplicationReadyEvent.class)
	public void seedMissing() {
		for (SystemSettingKey key : SystemSettingKey.values()) {
			jdbc.update("INSERT INTO SystemSetting (settingKey, value) VALUES (?, ?) ON CONFLICT (settingKey) DO NOTHING",
					key.name(), defaults.get(key));
		}
		invalidate();
	}

	public int defaultValue(SystemSettingKey key) {
		return defaults.get(key);
	}

	public int get(SystemSettingKey key) {
		Map<SystemSettingKey, Integer> values = cache;
		if (values == null) {
			values = load();
		}
		Integer value = values.get(key);
		return value != null && key.accepts(value) ? value : defaults.get(key);
	}

	private Map<SystemSettingKey, Integer> load() {
		long before = generation.get();
		Map<SystemSettingKey, Integer> values = new EnumMap<>(SystemSettingKey.class);
		jdbc.query("SELECT settingKey, value FROM SystemSetting", rs -> {
			try {
				values.put(SystemSettingKey.valueOf(rs.getString(1)), rs.getInt(2));
			} catch (IllegalArgumentException e) {
				// Khoá của bản khác (đã bỏ): bỏ qua
			}
		});
		Map<SystemSettingKey, Integer> loaded = Collections.unmodifiableMap(values);
		synchronized (this) {
			if (generation.get() == before) {
				cache = loaded;
			}
		}
		return loaded;
	}

	/** Bỏ bộ nhớ đệm ngay và một lần nữa khi transaction hiện tại kết thúc. */
	public void invalidate() {
		clear();
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					clear();
				}
			});
		}
	}

	private synchronized void clear() {
		generation.incrementAndGet();
		cache = null;
	}

	// ---------------------------------------------------------------- giá trị theo kiểu

	public int returnWindowDays() {
		return get(SystemSettingKey.RETURN_WINDOW_DAYS);
	}

	public int refundDays() {
		return get(SystemSettingKey.REFUND_DAYS);
	}

	public int maxDraftsPerEmployee() {
		return get(SystemSettingKey.MAX_DRAFTS_PER_EMPLOYEE);
	}

	public Duration draftMaxAge() {
		return Duration.ofHours(get(SystemSettingKey.DRAFT_MAX_AGE_HOURS));
	}

	public int voucherMaxFailedAttempts() {
		return get(SystemSettingKey.VOUCHER_MAX_FAILED_ATTEMPTS);
	}

	public Duration voucherFailedAttemptWindow() {
		return Duration.ofMinutes(get(SystemSettingKey.VOUCHER_FAILED_WINDOW_MINUTES));
	}

	public int maxImagesPerProduct() {
		return get(SystemSettingKey.MAX_IMAGES_PER_PRODUCT);
	}

	public long maxImageBytes() {
		return get(SystemSettingKey.MAX_IMAGE_MEGABYTES) * MEGABYTE;
	}

	/** Phiếu chi lớn hơn số này (đồng) cần quản lí duyệt tại quầy. */
	public long pettyCashApprovalLimit() {
		return get(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT);
	}
}
