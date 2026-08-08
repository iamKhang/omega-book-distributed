package com.omegabook.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.ConfigurationPropertiesScan;
import org.springframework.scheduling.annotation.EnableScheduling;

import com.omegabook.server.dbtool.DbTool;

@SpringBootApplication
@ConfigurationPropertiesScan
@EnableScheduling
public class OmegaBookServerApplication {

	public static void main(String[] args) {
		// "db-transfer", "db-load-sample": lệnh dữ liệu chạy một lần, không khởi động Spring.
		if (DbTool.handles(args)) {
			System.exit(DbTool.main(args));
		}
		SpringApplication.run(OmegaBookServerApplication.class, args);
	}
}
