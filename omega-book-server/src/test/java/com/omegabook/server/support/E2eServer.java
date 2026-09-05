package com.omegabook.server.support;

import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.boot.SpringApplication;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import com.omegabook.server.OmegaBookServerApplication;

/**
 * Máy chủ thật cho kiểm thử đầu cuối của bản web (Playwright, omega-book-web/e2e): PostgreSQL trong Testcontainers
 * (như integration test), dữ liệu mẫu {@code db/test-data.sql} (mật khẩu {@value IntegrationTest#PASSWORD}), cổng
 * {@code OMEGA_E2E_PORT} (mặc định 8080). Chạy bằng {@code omega-book-web/scripts/e2e-server.mjs}; cần Docker.
 * <p>
 * Cookie mã máy không bắt https (trình duyệt chạy http://localhost); mô tả OpenAPI bật để tiện xem.
 */
public final class E2eServer {

	private E2eServer() {
	}

	public static void main(String[] args) {
		String port = System.getenv().getOrDefault("OMEGA_E2E_PORT", "8080");
		List<String> arguments = new ArrayList<>(List.of("--server.port=" + port,
				"--spring.jpa.hibernate.ddl-auto=validate",
				"--omega.security.jwt.secret=e2e-test-secret-0123456789abcdef-0123456789",
				"--omega.security.bootstrap-admin=" + IntegrationTest.ADMIN, "--omega.sales.draft-cleanup.enabled=false",
				"--omega.product-import.cleanup-enabled=false", "--omega.devices.cookie-secure=false",
				"--springdoc.api-docs.enabled=true"));
		arguments.addAll(List.of(args));
		ConfigurableApplicationContext context = SpringApplication.from(OmegaBookServerApplication::main)
				.with(TestcontainersConfig.class).run(arguments.toArray(String[]::new)).getApplicationContext();
		new ResourceDatabasePopulator(new ClassPathResource("db/test-data.sql"))
				.execute(context.getBean(DataSource.class));
		System.out.println("OMEGA_E2E_READY http://localhost:" + port);
	}
}
