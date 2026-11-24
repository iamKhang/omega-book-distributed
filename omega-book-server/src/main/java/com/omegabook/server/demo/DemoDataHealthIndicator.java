package com.omegabook.server.demo;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * Trong lúc đang tạo dữ liệu mẫu, máy chủ báo chưa sẵn sàng ({@code /actuator/health} trả 503) để nền tảng triển khai
 * chưa chuyển người dùng sang bản đang dựng dở dữ liệu.
 */
@Component("demoData")
class DemoDataHealthIndicator implements HealthIndicator {

	private final DemoDataSeeder seeder;

	DemoDataHealthIndicator(DemoDataSeeder seeder) {
		this.seeder = seeder;
	}

	@Override
	public Health health() {
		return seeder.running() ? Health.outOfService().build() : Health.up().build();
	}
}
