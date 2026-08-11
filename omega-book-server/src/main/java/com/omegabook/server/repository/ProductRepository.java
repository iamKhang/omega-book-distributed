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
	 * Sản phẩm có ISBN hoặc mã vạch nằm trong danh sách (so cả hai cột: một mã chỉ thuộc về một sản phẩm, dù là ISBN
	 * hay mã vạch).
	 */
	@Query("select p from Product p where p.isbn in :codes or p.barcode in :codes order by p.productId")
	List<Product> findByCodes(Collection<String> codes);

	/**
	 * Khoá so tên ({@code omega_name_key}: gấp bằng {@code omega_fold}, gộp khoảng trắng) của từng chuỗi.
	 *
	 * @param jsonArray mảng JSON các chuỗi, ví dụ {@code ["Mắt biếc","Nguyễn Nhật Ánh"]}
	 * @return mỗi phần tử là {@code [chuỗi, khoá]}
	 */
	@Query(value = "select v.value, omega_name_key(v.value) from jsonb_array_elements_text(cast(:jsonArray as jsonb)) v",
			nativeQuery = true)
	List<Object[]> nameKeys(String jsonArray);

	/**
	 * Sản phẩm có khoá tên ({@code omega_name_key(name)}) nằm trong danh sách, kèm khoá tên, tác giả, nhà xuất bản do
	 * CSDL tính.
	 *
	 * @return mỗi phần tử là {@code [productID, khoá tên, khoá tác giả, khoá nhà xuất bản]} (khoá {@code null} nếu cột
	 *         trống)
	 */
	@Query(value = "select productID, omega_name_key(name), omega_name_key(author), omega_name_key(publisher) "
			+ "from Product where omega_name_key(name) in (:nameKeys) order by productID", nativeQuery = true)
	List<Object[]> findNameKeys(Collection<String> nameKeys);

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
