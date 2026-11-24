package com.omegabook.server.config;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * Đồng hồ của máy chủ. Bình thường là đồng hồ hệ thống theo múi giờ cấu hình. Riêng một luồng có thể tạm đặt "giờ giả
 * lập" cho chính nó ({@link #setForCurrentThread}): bộ sinh dữ liệu mẫu dùng để gọi các dịch vụ nghiệp vụ thật với
 * ngày giờ trong quá khứ. Luồng khác (yêu cầu HTTP, tác vụ định kỳ) không bị ảnh hưởng, vẫn thấy giờ thật.
 */
public final class AdjustableClock extends Clock {

	private final Clock system;
	private final ThreadLocal<Instant> override = new ThreadLocal<>();

	public AdjustableClock(ZoneId zone) {
		this.system = Clock.system(zone);
	}

	/** Đặt giờ giả lập cho luồng hiện tại (ngày giờ theo múi giờ của đồng hồ). */
	public void setForCurrentThread(LocalDateTime time) {
		override.set(time.atZone(system.getZone()).toInstant());
	}

	/** Bỏ giờ giả lập của luồng hiện tại: trở về giờ thật. */
	public void clearForCurrentThread() {
		override.remove();
	}

	/** Giờ thật, kể cả khi luồng hiện tại đang giả lập. */
	public LocalDateTime realNow() {
		return LocalDateTime.now(system);
	}

	@Override
	public ZoneId getZone() {
		return system.getZone();
	}

	@Override
	public Clock withZone(ZoneId zone) {
		return zone.equals(getZone()) ? this : Clock.fixed(instant(), zone);
	}

	@Override
	public Instant instant() {
		Instant simulated = override.get();
		return simulated != null ? simulated : system.instant();
	}
}
