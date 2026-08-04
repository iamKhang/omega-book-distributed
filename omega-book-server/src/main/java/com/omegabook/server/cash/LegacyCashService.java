package com.omegabook.server.cash;

import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.LegacyAccountingDto;
import com.omegabook.common.dto.cash.LegacyCashCountDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;

/**
 * Phiếu kiểm tiền ({@code KTI…}) và phiếu kết toán ({@code KTO…}) của hệ thống cũ: chỉ xem, in lại. Bảng cũ không có
 * cửa hàng nên ai có quyền xem quỹ ở một cửa hàng bất kỳ đều xem được. Thành tiền từng mệnh giá tính lại từ mệnh giá ×
 * số tờ (hệ thống cũ không lưu nên in lại ra 0đ).
 */
@Service
@Transactional(readOnly = true)
public class LegacyCashService {

	private static final String SHEET_COLUMNS = """
			s.cashCountSheetID, s.createdDate, s.endedDate, s.total, s.difference,
			(SELECT e.name FROM CashCountSheetDetail d JOIN Employee e ON e.employeeID = d.employeeID
			 WHERE d.cashCountSheetID = s.cashCountSheetID AND d.isChecker = true
			 ORDER BY d.employeeID LIMIT 1) AS counterName,
			(SELECT e.name FROM CashCountSheetDetail d JOIN Employee e ON e.employeeID = d.employeeID
			 WHERE d.cashCountSheetID = s.cashCountSheetID AND d.isChecker = false
			 ORDER BY d.employeeID LIMIT 1) AS witnessName
			""";

	private final EntityManager entityManager;

	public LegacyCashService(EntityManager entityManager) {
		this.entityManager = entityManager;
	}

	public PageResponse<LegacyCashCountDto> cashCounts(LocalDate from, LocalDate to, int page, int size) {
		Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
		Map<String, Object> params = new HashMap<>();
		String where = dateFilter("s.createdDate", from, to, params);
		long total = count("SELECT COUNT(*) FROM CashCountSheet s" + where, params);
		List<Object[]> rows = rows("SELECT " + SHEET_COLUMNS + " FROM CashCountSheet s" + where
				+ " ORDER BY s.createdDate DESC, s.cashCountSheetID DESC LIMIT " + size + " OFFSET " + (long) page * size,
				params);
		List<LegacyCashCountDto> content = rows.stream().map(row -> toSheet(row, List.of())).toList();
		return page(content, page, size, total);
	}

	public LegacyCashCountDto cashCount(String sheetId) {
		String id = normalize(sheetId);
		LegacyCashCountDto sheet = findSheet(id);
		if (sheet == null) {
			throw notFound("phiếu kiểm tiền", id);
		}
		return sheet;
	}

	public PageResponse<LegacyAccountingDto> accountingVouchers(LocalDate from, LocalDate to, int page, int size) {
		Paging.of(page, size, org.springframework.data.domain.Sort.unsorted());
		Map<String, Object> params = new HashMap<>();
		String where = dateFilter("v.createdDate", from, to, params);
		long total = count("SELECT COUNT(*) FROM AcountingVoucher v" + where, params);
		List<Object[]> rows = rows(voucherSelect() + where + " ORDER BY v.createdDate DESC, v.accountingVoucherID DESC"
				+ " LIMIT " + size + " OFFSET " + (long) page * size, params);
		List<LegacyAccountingDto> content = rows.stream().map(row -> toVoucher(row, null)).toList();
		return page(content, page, size, total);
	}

	public LegacyAccountingDto accountingVoucher(String voucherId) {
		String id = normalize(voucherId);
		Map<String, Object> params = new HashMap<>();
		params.put("id", id);
		List<Object[]> rows = rows(voucherSelect() + " WHERE v.accountingVoucherID = :id", params);
		if (rows.isEmpty()) {
			throw notFound("phiếu kết toán", id);
		}
		Object[] row = rows.get(0);
		String sheetId = (String) row[8];
		return toVoucher(row, sheetId == null ? null : findSheet(sheetId));
	}

	private static String voucherSelect() {
		return """
				SELECT v.accountingVoucherID, v.createdDate, v.endedDate, v.sale, v.payViaATM, v.withDraw,
				       v.difference, (SELECT COUNT(*) FROM Bill b WHERE b.accountingVoucherID = v.accountingVoucherID),
				       v.cashCountSheetID
				FROM AcountingVoucher v""";
	}

	private LegacyCashCountDto findSheet(String sheetId) {
		Map<String, Object> params = new HashMap<>();
		params.put("id", sheetId);
		List<Object[]> rows = rows("SELECT " + SHEET_COLUMNS + " FROM CashCountSheet s WHERE s.cashCountSheetID = :id",
				params);
		if (rows.isEmpty()) {
			return null;
		}
		List<Object[]> counts = rows("""
				SELECT c.value, c.quantity FROM CashCount c
				WHERE c.cashCountSheetID = :id ORDER BY c.value DESC
				""", params);
		List<CashCountLine> lines = counts.stream()
				.map(c -> new CashCountLine((int) Math.round(number(c[0])), ((Number) c[1]).intValue())).toList();
		return toSheet(rows.get(0), lines);
	}

	private static LegacyCashCountDto toSheet(Object[] row, List<CashCountLine> counts) {
		return new LegacyCashCountDto((String) row[0], time(row[1]), time(row[2]), number(row[3]), number(row[4]),
				(String) row[5], (String) row[6], counts);
	}

	private static LegacyAccountingDto toVoucher(Object[] row, LegacyCashCountDto sheet) {
		return new LegacyAccountingDto((String) row[0], time(row[1]), time(row[2]), number(row[3]), number(row[4]),
				number(row[5]), number(row[6]), ((Number) row[7]).intValue(), sheet);
	}

	private static String dateFilter(String column, LocalDate from, LocalDate to, Map<String, Object> params) {
		if (from != null && to != null && from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
		}
		List<String> conditions = new ArrayList<>();
		if (from != null) {
			conditions.add(column + " >= :from");
			params.put("from", from.atStartOfDay());
		}
		if (to != null) {
			conditions.add(column + " < :to");
			params.put("to", to.plusDays(1).atStartOfDay());
		}
		return conditions.isEmpty() ? "" : " WHERE " + String.join(" AND ", conditions);
	}

	private long count(String sql, Map<String, Object> params) {
		Query query = entityManager.createNativeQuery(sql);
		params.forEach(query::setParameter);
		return ((Number) query.getSingleResult()).longValue();
	}

	@SuppressWarnings("unchecked")
	private List<Object[]> rows(String sql, Map<String, Object> params) {
		Query query = entityManager.createNativeQuery(sql);
		params.forEach(query::setParameter);
		return query.getResultList();
	}

	private static <T> PageResponse<T> page(List<T> content, int page, int size, long total) {
		return new PageResponse<>(content, page, size, total, (int) ((total + size - 1) / size));
	}

	private static LocalDateTime time(Object value) {
		if (value == null) {
			return null;
		}
		if (value instanceof LocalDateTime time) {
			return time;
		}
		if (value instanceof Timestamp timestamp) {
			return timestamp.toLocalDateTime();
		}
		if (value instanceof OffsetDateTime time) {
			return time.toLocalDateTime();
		}
		throw new IllegalStateException("Kiểu thời gian không hỗ trợ: " + value.getClass());
	}

	private static double number(Object value) {
		return value == null ? 0 : ((Number) value).doubleValue();
	}

	private static String normalize(String id) {
		return id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
	}

	private static ApiException notFound(String kind, String id) {
		return new ApiException(ApiErrorCode.LEGACY_CASH_DOCUMENT_NOT_FOUND, "Không tìm thấy " + kind + " " + id,
				Map.of("id", id));
	}
}
