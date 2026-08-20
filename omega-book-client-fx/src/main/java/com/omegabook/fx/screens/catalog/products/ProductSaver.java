package com.omegabook.fx.screens.catalog.products;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.error.ApiErrorCode;

/**
 * Lưu sản phẩm rồi lưu ảnh (giống bản Swing): xoá ảnh bị bỏ, tải ảnh mới lên (server thêm vào cuối), sắp xếp lại nếu
 * thứ tự trên server khác thứ tự trên biểu mẫu. Xoá trước để thay được ảnh khi sản phẩm đã đủ 10 ảnh. Lỗi ở bước ảnh
 * không huỷ phần đã lưu: kết quả ghi bước bị lỗi và sản phẩm được đọc lại từ server. Không phụ thuộc giao diện.
 */
final class ProductSaver {

	/** Một ảnh theo thứ tự cần có: ảnh đã lưu có mã ảnh, ảnh mới có nội dung. */
	record Slot(String imageId, String fileName, byte[] data) {
	}

	/**
	 * @param imageIds   mã ảnh của từng ô theo thứ tự đã gửi ({@code null}: ảnh mới chưa tải lên được)
	 * @param failedStep bước lưu ảnh bị lỗi ("xoá ảnh", "tải ảnh a.jpg lên", "sắp xếp ảnh"), {@code null} nếu xong
	 */
	record Result(ProductDto product, String[] imageIds, String failedStep, Throwable error) {
		boolean complete() {
			return error == null;
		}
	}

	private ProductSaver() {
	}

	/**
	 * <b>Chạy trên luồng nền.</b> Lỗi khi thêm/sửa sản phẩm được ném ra (chưa lưu gì); lỗi ở bước ảnh nằm trong kết
	 * quả.
	 *
	 * @param productId {@code null} khi thêm mới
	 * @param savedIds  mã ảnh trên server lúc mở sản phẩm, theo thứ tự
	 * @param images    bộ ảnh cần có, theo thứ tự mới (ảnh đầu là ảnh chính)
	 */
	static Result save(OmegaBookApi api, String productId, ProductRequest request, List<String> savedIds,
			List<Slot> images) {
		ProductDto saved = productId == null ? api.createProduct(request) : api.updateProduct(productId, request);
		String id = saved.productId();
		String[] imageIds = images.stream().map(Slot::imageId).toArray(String[]::new);
		List<String> kept = Arrays.stream(imageIds).filter(Objects::nonNull).toList();
		List<String> deleted = savedIds.stream().filter(imageId -> !kept.contains(imageId)).toList();
		if (deleted.isEmpty() && kept.size() == images.size() && kept.equals(savedIds)) {
			return new Result(saved, imageIds, null, null);
		}
		String step = "xoá ảnh";
		try {
			for (String imageId : deleted) {
				try {
					api.deleteProductImage(id, imageId);
				} catch (ApiException e) {
					if (!e.is(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND)) {
						throw e; // Ảnh đã bị xoá ở nơi khác thì coi như đã xoá xong
					}
				}
			}
			// Thứ tự trên server sau khi xoá và tải lên: ảnh giữ lại theo thứ tự cũ, rồi ảnh mới theo thứ tự tải
			List<String> serverOrder = new ArrayList<>(savedIds);
			serverOrder.removeAll(deleted);
			for (int i = 0; i < imageIds.length; i++) {
				if (imageIds[i] == null) {
					step = "tải ảnh " + images.get(i).fileName() + " lên";
					imageIds[i] = api.addProductImage(id, images.get(i).data()).imageId();
					serverOrder.add(imageIds[i]);
				}
			}
			List<String> order = List.of(imageIds);
			if (!order.equals(serverOrder)) {
				step = "sắp xếp ảnh";
				api.reorderProductImages(id, order);
			}
		} catch (RuntimeException e) {
			return new Result(reload(api, id, saved), imageIds, step, e);
		}
		try {
			return new Result(api.product(id), imageIds, null, null);
		} catch (RuntimeException e) {
			return new Result(saved, imageIds, "tải lại sản phẩm", e);
		}
	}

	private static ProductDto reload(OmegaBookApi api, String productId, ProductDto fallback) {
		try {
			return api.product(productId);
		} catch (RuntimeException e) {
			return fallback;
		}
	}
}
