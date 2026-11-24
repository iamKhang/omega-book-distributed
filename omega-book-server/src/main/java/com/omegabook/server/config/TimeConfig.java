package com.omegabook.server.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class TimeConfig {

	/** Đồng hồ theo múi giờ nghiệp vụ; test có thể thay bằng đồng hồ cố định. */
	@Bean
	AdjustableClock clock(OmegaProperties properties) {
		return new AdjustableClock(properties.timeZone());
	}
}
