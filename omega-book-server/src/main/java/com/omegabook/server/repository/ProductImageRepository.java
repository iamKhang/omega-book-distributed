package com.omegabook.server.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import com.omegabook.server.domain.ProductImage;

public interface ProductImageRepository extends JpaRepository<ProductImage, String> {

	/** Ảnh của sản phẩm theo thứ tự hiển thị (ảnh chính đứng đầu). */
	List<ProductImage> findByProductIdOrderByPositionAscImageIdAsc(String productId);

	Optional<ProductImage> findByProductIdAndImageId(String productId, String imageId);

	/** Ảnh chính (vị trí nhỏ nhất, bình thường là 0). */
	Optional<ProductImage> findFirstByProductIdOrderByPositionAscImageIdAsc(String productId);

	long countByProductId(String productId);

	/**
	 * Mã ảnh của nhiều sản phẩm trong một câu truy vấn (cho cả trang danh sách, tránh N+1).
	 *
	 * @return mỗi phần tử là {@code [productId, imageId]}, theo sản phẩm rồi theo thứ tự hiển thị
	 */
	@Query("select i.productId, i.imageId from ProductImage i where i.productId in :productIds "
			+ "order by i.productId, i.position, i.imageId")
	List<Object[]> findImageIds(Collection<String> productIds);
}
