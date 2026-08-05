package com.omegabook.server.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;
import org.testcontainers.utility.DockerImageName;

/**
 * PostgreSQL thật (cùng phiên bản với môi trường chạy) cho integration test. CSDL test dùng cùng collation mà README
 * khuyên dùng cho CSDL thật (ICU tiếng Việt, UTF8), để thứ tự sắp xếp chữ trong test giống khi chạy thật.
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfig {

	@Bean
	@ServiceConnection
	PostgreSQLContainer postgres() {
		return new PostgreSQLContainer(DockerImageName.parse("postgres:18")).withEnv("POSTGRES_INITDB_ARGS",
				"--encoding=UTF8 --locale-provider=icu --icu-locale=vi-VN");
	}
}
