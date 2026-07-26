package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.Product;

public interface ProductRepository extends JpaRepository<Product, String>, JpaSpecificationExecutor<Product> {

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

	/**
	 * Đặt tồn kho khi người dùng sửa tay, chỉ khi tồn kho vẫn bằng giá trị họ đã thấy.
	 *
	 * @return 1 nếu ghi được, 0 nếu tồn kho đã bị thay đổi (ví dụ vừa bán ở quầy khác)
	 */
	@Modifying(flushAutomatically = true, clearAutomatically = true)
	@Query("update Product p set p.inventory = :inventory "
			+ "where p.productId = :productId and p.inventory = :expectedInventory")
	int setInventoryIfUnchanged(String productId, int expectedInventory, int inventory);

	/** Mã lớn nhất có tiền tố cho trước và đúng độ dài (bỏ qua mã sai định dạng từ dữ liệu cũ). */
	@Query("select max(p.productId) from Product p where p.productId like concat(:prefix, '%') "
			+ "and length(p.productId) = :length")
	String findMaxId(String prefix, int length);
}
