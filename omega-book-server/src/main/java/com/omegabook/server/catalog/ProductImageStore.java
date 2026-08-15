package com.omegabook.server.catalog;

import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Đọc/ghi cột ảnh (varbinary(max)) của bảng Product bằng JDBC. Entity Product không ánh xạ cột này để danh
 * sách sản phẩm không phải tải ảnh.
 */
@Component
class ProductImageStore {

	private final JdbcTemplate jdbc;

	ProductImageStore(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	/** @return ảnh của sản phẩm, rỗng nếu sản phẩm không có ảnh hoặc không tồn tại */
	Optional<byte[]> find(String productId) {
		List<byte[]> rows = jdbc.query("select image from Product where productID = ?",
				(rs, rowNum) -> rs.getBytes(1), productId);
		return rows.isEmpty() ? Optional.empty() : Optional.ofNullable(rows.get(0));
	}

	/** @return {@code true} nếu sản phẩm tồn tại và đã được ghi ảnh */
	boolean save(String productId, byte[] image) {
		return jdbc.update("update Product set image = ? where productID = ?", image, productId) == 1;
	}
}
