package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Product;

public interface ProductRepository extends JpaRepository<Product, String>, JpaSpecificationExecutor<Product> {

	List<Product> findByProductIdIn(Collection<String> productIds);

	/** Mã lớn nhất có tiền tố cho trước và đúng độ dài (bỏ qua mã sai định dạng từ dữ liệu cũ). */
	@Query("select max(p.productId) from Product p where p.productId like concat(:prefix, '%') "
			+ "and length(p.productId) = :length")
	String findMaxId(String prefix, int length);
}
