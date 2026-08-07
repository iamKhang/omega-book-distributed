package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.common.IdPrefixes;
import com.omegabook.server.domain.Product;

public interface ProductRepository extends JpaRepository<Product, String>, JpaSpecificationExecutor<Product> {

	List<Product> findByProductIdIn(Collection<String> productIds);

	/**
	 * Mã lớn nhất có tiền tố cho trước và đúng độ dài (bỏ qua mã sai định dạng từ dữ liệu cũ); xem {@link IdPrefixes}
	 * (chỉ mục text_pattern_ops ở V9).
	 */
	default String findMaxId(String prefix, int length) {
		return findMaxIdInRange(prefix, IdPrefixes.upperBound(prefix), length);
	}

	@Query(value = "select productID from Product where productID ~>=~ :prefix and productID ~<~ :upper "
			+ "and length(productID) = :length order by productID using ~>~ limit 1", nativeQuery = true)
	String findMaxIdInRange(String prefix, String upper, int length);
}
