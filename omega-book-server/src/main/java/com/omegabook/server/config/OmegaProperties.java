package com.omegabook.server.config;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Cấu hình nghiệp vụ, đọc từ nhóm {@code omega.*} trong application.yml. */
@ConfigurationProperties("omega")
public record OmegaProperties(@DefaultValue("Asia/Ho_Chi_Minh") ZoneId timeZone, @DefaultValue Security security,
		@DefaultValue Sales sales, @DefaultValue Returns returns) {

	/**
	 * @param bootstrapAdmin mã nhân viên được gán Quản trị hệ thống khi chưa có ai giữ vai trò này (lần đầu chạy
	 *                       sau V5). Có Quản trị rồi thì không còn tác dụng.
	 */
	public record Security(@DefaultValue Jwt jwt, String bootstrapAdmin) {
	}

	/**
	 * @param secret khóa HMAC ký token (>= 32 byte). Bỏ trống thì sinh ngẫu nhiên lúc khởi động.
	 */
	public record Jwt(String secret, @DefaultValue("omega-book-server") String issuer,
			@DefaultValue("12h") Duration ttl) {
	}

	public record Sales(@DefaultValue("KH000000000") String defaultCustomerId,
			@DefaultValue("5") int maxDraftsPerEmployee, @DefaultValue DraftCleanup draftCleanup) {
	}

	/**
	 * @param windowDays số ngày (tính từ ngày mua) khách còn được đổi trả
	 * @param refundDays số ngày kế toán phải chuyển khoản hoàn tiền, tính từ lúc đơn được xác nhận
	 */
	public record Returns(@DefaultValue("7") int windowDays, @DefaultValue("7") int refundDays) {
	}

	public record DraftCleanup(@DefaultValue("true") boolean enabled, @DefaultValue("24h") Duration maxAge,
			@DefaultValue("0 0 * * * *") String cron) {
	}
}
