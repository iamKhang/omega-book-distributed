package com.omegabook.server.access;

import java.util.List;
import java.util.Set;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;

/**
 * Các cửa hàng một người được xem trong một danh sách chứng từ.
 *
 * @param stores {@code null} = mọi cửa hàng
 */
public record StoreScope(Set<String> stores) {

	public static StoreScope all() {
		return new StoreScope(null);
	}

	public static StoreScope of(Set<String> stores) {
		return new StoreScope(Set.copyOf(stores));
	}

	public boolean isAll() {
		return stores == null;
	}

	/** Thêm điều kiện "cửa hàng thuộc phạm vi" (không thêm gì nếu xem được mọi cửa hàng). */
	public void restrict(List<Predicate> predicates, CriteriaBuilder cb, Expression<String> storeId) {
		if (stores != null) {
			predicates.add(storeId.in(stores));
		}
	}

	/** Như {@link #restrict(List, CriteriaBuilder, Expression)}, khớp khi một trong hai cửa hàng thuộc phạm vi. */
	public void restrictEither(List<Predicate> predicates, CriteriaBuilder cb, Expression<String> first,
			Expression<String> second) {
		if (stores != null) {
			predicates.add(cb.or(first.in(stores), second.in(stores)));
		}
	}
}
