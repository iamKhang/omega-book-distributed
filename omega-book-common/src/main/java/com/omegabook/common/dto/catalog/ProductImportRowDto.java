package com.omegabook.common.dto.catalog;

import java.util.List;
import java.util.Map;

import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductKind;

/**
 * Một dòng dữ liệu của file nhập.
 *
 * @param sheet     tên sheet trong file mẫu ({@code Sach} hoặc {@code VanPhongPham})
 * @param rowNumber số dòng như Excel hiển thị (dòng tiêu đề là 1)
 * @param cells     giá trị các ô đã đọc (đã bỏ khoảng trắng thừa), theo khoá cột
 *                  ({@link com.omegabook.common.enums.ProductImportColumn#key()})
 * @param errors    lỗi theo khoá cột; lỗi chung của dòng có khoá
 *                  {@value com.omegabook.common.enums.ProductImportColumn#ROW_KEY}
 * @param warnings  cảnh báo (dòng vẫn được nhập), cùng cách đặt khoá như {@code errors}
 * @param productId sản phẩm đã có (dòng bị bỏ qua) hoặc sản phẩm vừa thêm (sau khi ghi)
 * @param images    ảnh hợp lệ theo thứ tự, ảnh đầu là ảnh chính
 */
public record ProductImportRowDto(String sheet, int rowNumber, ProductKind kind, ProductImportOutcome outcome,
		String name, Map<String, String> cells, Map<String, List<String>> errors, Map<String, List<String>> warnings,
		String productId, List<ProductImportImageDto> images) {
}
