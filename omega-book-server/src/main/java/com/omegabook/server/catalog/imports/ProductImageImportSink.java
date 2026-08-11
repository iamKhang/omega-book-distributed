package com.omegabook.server.catalog.imports;

import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.server.catalog.ProductImageService;
import com.omegabook.server.catalog.ProductImageService.SourceImage;

/**
 * Gắn ảnh tạm của dòng nhập vào sản phẩm vừa thêm qua dịch vụ ảnh sản phẩm ({@link ProductImageService#addCopies}):
 * sao chép từng file vào {@code {omega.storage.dir}/products/{mã}/} (file tạm, đổi tên nguyên tử), thêm dòng
 * ProductImage theo thứ tự của file Excel (ảnh bên trái nhất là ảnh chính), transaction rollback thì file đã ghi bị
 * xoá. Ảnh tạm giữ nguyên (dòng khác dùng chung, file lỗi cần lại).
 */
@Component
class ProductImageImportSink implements ImportedImageSink {

	private final ProductImageService imageService;

	ProductImageImportSink(ProductImageService imageService) {
		this.imageService = imageService;
	}

	@Override
	public void attach(String productId, List<StagedImage> imagesInOrder, String employeeId) {
		for (int i = 0; i < imagesInOrder.size(); i++) {
			if (imagesInOrder.get(i).position() != i) {
				throw new IllegalStateException("Ảnh thứ " + i + " của " + productId + " có vị trí "
						+ imagesInOrder.get(i).position());
			}
		}
		imageService.addCopies(productId, imagesInOrder.stream()
				.map(image -> new SourceImage(image.path(), image.contentType(), image.width(), image.height()))
				.toList(), employeeId);
	}
}
