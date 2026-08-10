package com.omegabook.common.dto.catalog;

/**
 * Một ảnh đã kiểm tra của dòng nhập (ảnh tạm trên server, chưa gắn vào sản phẩm). Ảnh thu nhỏ tải qua
 * {@code GET /api/product-imports/{id}/rows/{sheet}/{dòng}/images/{position}}.
 *
 * @param position vị trí từ trái sang phải trong ô Ảnh, 0 là ảnh chính
 * @param width    chiều rộng (pixel) sau khi thu nhỏ (ảnh có cạnh dài trên 1.600px được thu nhỏ)
 */
public record ProductImportImageDto(int position, String contentType, long sizeBytes, int width, int height) {
}
