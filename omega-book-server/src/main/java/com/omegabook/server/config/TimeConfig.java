package com.omegabook.server.config;

import java.time.Clock;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class TimeConfig {

	/** Đồng hồ theo múi giờ nghiệp vụ; test có thể thay bằng đồng hồ cố định. */
	@Bean
	Clock clock(OmegaProperties properties) {
		return Clock.system(properties.timeZone());
	}
}
