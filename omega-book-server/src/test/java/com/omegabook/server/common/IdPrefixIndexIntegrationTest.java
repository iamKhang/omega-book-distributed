package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.ResultSet;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.ConnectionCallback;

import com.omegabook.server.support.IntegrationTest;

/**
 * Tìm mã lớn nhất theo tiền tố (sinh mã kế tiếp) dùng chỉ mục text_pattern_ops của V9 và chỉ đọc một nhánh chỉ mục,
 * kể cả với kế hoạch chung (generic plan) của câu lệnh đã chuẩn bị, trên CSDL collation ICU vi-VN như khi chạy thật.
 * Với {@code LIKE 'tiền tố%' ORDER BY id DESC} PostgreSQL quét ngược cả khoá chính.
 */
class IdPrefixIndexIntegrationTest extends IntegrationTest {

	/** Kế hoạch CHUNG (tham số $1, $2 chưa biết giá trị) của câu tìm mã lớn nhất theo tiền tố. */
	private String plan(String table, String column) {
		String sql = "select " + column + " from " + table + " where " + column + " ~>=~ $1 and " + column
				+ " ~<~ $2 order by " + column + " using ~>~ limit 1";
		return jdbc.execute((ConnectionCallback<String>) c -> {
			boolean autoCommit = c.getAutoCommit();
			c.setAutoCommit(false);
			try (Statement st = c.createStatement()) {
				st.execute("set local plan_cache_mode = force_generic_plan");
				// Bảng test chỉ vài dòng: không cho chọn quét tuần tự rồi sắp xếp (bảng thật lớn hơn nhiều).
				st.execute("set local enable_seqscan = off");
				st.execute("prepare id_lookup(text, text) as " + sql);
				StringBuilder text = new StringBuilder();
				try (ResultSet rs = st.executeQuery("explain (costs off) execute id_lookup('XX01012026', '"
						+ IdPrefixes.upperBound("XX01012026") + "')")) {
					while (rs.next()) {
						text.append(rs.getString(1)).append('\n');
					}
				}
				st.execute("deallocate id_lookup");
				return text.toString();
			} finally {
				c.rollback();
				c.setAutoCommit(autoCommit);
			}
		});
	}

	@Test
	void everyIdGeneratorReadsOneBranchOfAPatternIndex() {
		Map<String, String> lookups = new LinkedHashMap<>();
		lookups.put("Bill", "orderID");
		lookups.put("ReturnOrder", "returnOrderID");
		lookups.put("Shift", "shiftID");
		lookups.put("Customer", "customerID");
		lookups.put("Product", "productID");
		for (DocumentIds.Type type : DocumentIds.Type.values()) {
			lookups.put(type.table(), type.column());
		}
		List<String> wrong = new ArrayList<>();
		lookups.forEach((table, column) -> {
			String plan = plan(table, column);
			String index = ("ix_" + table + "_" + column + "_pattern").toLowerCase();
			if (!plan.contains("Backward using " + index) || !plan.contains("Index Cond")) {
				wrong.add(table + "." + column + ":\n" + plan);
			}
		});
		assertThat(wrong).isEmpty();
	}
}
