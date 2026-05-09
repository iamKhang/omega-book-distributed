package com.omegabook.server.inventory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

import com.omegabook.common.enums.EmployeeRole;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.domain.Employee;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/** Tiện ích dùng chung cho các danh sách chứng từ kho. */
public final class DocumentAccess {

	private DocumentAccess() {
	}

	/**
	 * Cửa hàng dùng để lọc danh sách: nhân viên bán hàng luôn chỉ thấy cửa hàng mình; cửa hàng trưởng và kế toán
	 * thấy cửa hàng được chọn, hoặc mọi cửa hàng khi không chọn ({@code null}).
	 */
	public static String listStore(StoreContext storeContext, CurrentEmployee current, String requested) {
		if (current.role() == EmployeeRole.SALES_STAFF) {
			return storeContext.storeId(current);
		}
		return requested == null || requested.isBlank() ? null : requested.trim();
	}

	/** Lọc thời điểm trong khoảng ngày [from, to] (cả hai đầu, có thể bỏ trống). */
	public static void addDateRange(List<Predicate> predicates, CriteriaBuilder cb, Expression<LocalDateTime> path,
			LocalDate from, LocalDate to) {
		if (from != null && to != null && from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
		}
		if (from != null) {
			predicates.add(cb.greaterThanOrEqualTo(path, from.atStartOfDay()));
		}
		if (to != null) {
			predicates.add(cb.lessThan(path, to.plusDays(1).atStartOfDay()));
		}
	}

	public static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}

	public static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	/** Không cho một sản phẩm xuất hiện hai lần trên cùng chứng từ. */
	public static <T> void requireDistinct(List<T> lines, Function<T, String> key, String field) {
		Set<String> seen = new HashSet<>();
		List<String> duplicates = new ArrayList<>();
		for (T line : lines) {
			String k = key.apply(line);
			if (!seen.add(k)) {
				duplicates.add(k);
			}
		}
		if (!duplicates.isEmpty()) {
			throw FieldErrors.invalid(field, "Sản phẩm " + duplicates.get(0) + " bị nhập trùng, hãy gộp thành một dòng");
		}
	}
}
