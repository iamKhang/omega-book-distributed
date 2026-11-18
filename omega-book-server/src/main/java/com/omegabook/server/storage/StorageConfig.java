package com.omegabook.server.storage;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.omegabook.server.config.OmegaProperties;

/** Chọn nơi lưu file theo {@code omega.storage.type} ({@code OMEGA_STORAGE_TYPE}). */
@Configuration(proxyBeanMethods = false)
public class StorageConfig {

	/**
	 * {@code s3}: thiếu địa chỉ / khoá, không gọi được S3 hay không tạo được bucket thì dừng khởi động với thông báo
	 * rõ ràng, thay vì chạy rồi mới lỗi ở lần tải ảnh đầu tiên.
	 */
	@Bean
	ObjectStorage objectStorage(OmegaProperties properties) {
		OmegaProperties.Storage storage = properties.storage();
		if (StorageType.parse(storage.type()) == StorageType.S3) {
			S3ObjectStorage s3 = new S3ObjectStorage(storage.s3());
			try {
				s3.ensureBucket();
			} catch (RuntimeException e) {
				s3.close();
				throw e;
			}
			return s3;
		}
		return new LocalObjectStorage(storage.dir());
	}
}
