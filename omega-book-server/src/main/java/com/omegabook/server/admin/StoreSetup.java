package com.omegabook.server.admin;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Khi khởi động: cửa hàng chưa có quầy nào (thêm thẳng bằng SQL, ví dụ cửa hàng đầu tiên lúc cài mới) được tạo sẵn
 * "Quầy 1" ({@code <mã>-Q1}), như khi thêm cửa hàng trên màn hình. Cài đặt quỹ đã có giá trị mặc định của cột.
 */
@Component
public class StoreSetup {

	private static final Logger LOGGER = LoggerFactory.getLogger(StoreSetup.class);

	private final JdbcTemplate jdbc;

	public StoreSetup(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void createMissingRegisters() {
		int created = jdbc.update("""
				INSERT INTO Register (registerID, storeID, name)
				SELECT s.storeID || '-Q1', s.storeID, 'Quầy 1' FROM Store s
				WHERE NOT EXISTS (SELECT 1 FROM Register r WHERE r.storeID = s.storeID)
				ON CONFLICT DO NOTHING""");
		if (created > 0) {
			LOGGER.info("Đã tạo \"Quầy 1\" cho {} cửa hàng chưa có quầy nào", created);
		}
	}
}
