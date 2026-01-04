package com.omegabook.server.config;

import java.time.Duration;
import java.time.ZoneId;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/** Cấu hình nghiệp vụ, đọc từ nhóm {@code omega.*} trong application.yml. */
@ConfigurationProperties("omega")
public record OmegaProperties(@DefaultValue("Asia/Ho_Chi_Minh") ZoneId timeZone, @DefaultValue Security security,
		@DefaultValue Sales sales) {

	public record Security(@DefaultValue Jwt jwt) {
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

	public record DraftCleanup(@DefaultValue("true") boolean enabled, @DefaultValue("24h") Duration maxAge,
			@DefaultValue("0 0 * * * *") String cron) {
	}
}
