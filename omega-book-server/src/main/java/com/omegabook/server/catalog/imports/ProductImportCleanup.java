package com.omegabook.server.catalog.imports;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import com.omegabook.server.config.OmegaProperties;

/**
 * Dọn theo giờ (như dọn đơn lưu tạm): lần tải lên quá 24 giờ chưa ghi thành hết hạn và bị xoá ảnh tạm, lần ghi bị
 * gián đoạn được đánh dấu, thư mục tạm không còn dùng bị xoá. Xem {@link ProductImportService#cleanup()}.
 */
@Component
class ProductImportCleanup {

	private static final Logger log = LoggerFactory.getLogger(ProductImportCleanup.class);

	private final ProductImportService importService;
	private final boolean enabled;

	ProductImportCleanup(ProductImportService importService, OmegaProperties properties) {
		this.importService = importService;
		this.enabled = properties.productImport().cleanupEnabled();
	}

	@Scheduled(cron = "${omega.product-import.cleanup-cron:0 0 * * * *}")
	void run() {
		if (!enabled) {
			return;
		}
		try {
			importService.cleanup();
		} catch (RuntimeException e) {
			// Lần sau chạy lại; không để lỗi dọn dẹp làm dừng lịch
			log.warn("Dọn lần nhập sản phẩm thất bại: {}", e.toString(), e);
		}
	}
}
