package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Product;

public interface ProductRepository extends JpaRepository<Product, String> {

	List<Product> findByProductIdIn(Collection<String> productIds);

	/**
	 * Trừ tồn kho có điều kiện trong MỘT câu lệnh UPDATE: chỉ trừ khi còn đủ hàng.
	 *
	 * @return 1 nếu trừ thành công, 0 nếu không đủ hàng (hoặc sản phẩm không tồn tại)
	 */
	@Modifying(flushAutomatically = true)
	@Query("update Product p set p.inventory = p.inventory - :quantity "
			+ "where p.productId = :productId and p.inventory >= :quantity")
	int decreaseInventory(String productId, int quantity);
}
