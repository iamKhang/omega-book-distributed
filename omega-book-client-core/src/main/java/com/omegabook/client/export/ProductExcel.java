package com.omegabook.client.export;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.omegabook.documents.ExcelTable;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/**
 * Các bảng Excel của màn hình quản lý sản phẩm.
 * <p>
 * Sửa so với bản cũ: dữ liệu không còn ghi đè dòng tên cột, tiêu đề file sách không còn là "Danh sách khách
 * hàng", cột thuế ghi đúng là VAT (bản cũ đặt tên "Chiết khấu").
 */
public final class ProductExcel {

	private ProductExcel() {
	}

	/** Mọi loại sản phẩm, mỗi dòng ghi loại và danh mục. */
	public static ExcelTable all(List<ProductDto> products) {
		List<List<Object>> rows = new ArrayList<>();
		for (ProductDto product : products) {
			rows.add(Arrays.asList(product.productId(), product.name(), product.costPrice(), product.vat(),
					product.price(), product.inventory(), product.kind().displayName(), category(product)));
		}
		return new ExcelTable("Danh sách sản phẩm", List.of("Mã sản phẩm", "Tên", "Giá vốn", "VAT (%)", "Giá bán",
				"Tồn toàn chuỗi", "Loại", "Danh mục"), rows);
	}

	/** @param category thể loại đã lọc, {@code null} = tất cả (chỉ dùng cho tiêu đề) */
	public static ExcelTable books(List<ProductDto> products, BookCategory category) {
		List<List<Object>> rows = new ArrayList<>();
		for (ProductDto product : products) {
			BookDetails book = product.book();
			if (product.kind() != ProductKind.BOOK || book == null) {
				continue;
			}
			rows.add(Arrays.asList(product.productId(), product.name(), product.costPrice(), product.vat(),
					product.price(), product.inventory(), book.category().displayName(), book.author(),
					book.publisher(), book.translator(), book.publishYear(), book.hardCover() ? "Bìa cứng" : "Bìa mềm",
					book.pageQuantity(), book.language(), book.origin().displayName(), book.description()));
		}
		return new ExcelTable("Danh sách sách" + (category == null ? "" : " - " + category.displayName()),
				List.of("Mã sản phẩm", "Tên", "Giá vốn", "VAT (%)", "Giá bán", "Tồn toàn chuỗi", "Thể loại", "Tác giả",
						"Nhà xuất bản", "Dịch giả", "Năm xuất bản", "Loại bìa", "Số trang", "Ngôn ngữ", "Nguồn gốc",
						"Tóm tắt"),
				rows);
	}

	/** @param type loại văn phòng phẩm đã lọc, {@code null} = tất cả (chỉ dùng cho tiêu đề) */
	public static ExcelTable stationery(List<ProductDto> products, StationeryType type) {
		List<List<Object>> rows = new ArrayList<>();
		int index = 1;
		for (ProductDto product : products) {
			StationeryDetails stationery = product.stationery();
			if (product.kind() != ProductKind.STATIONERY || stationery == null) {
				continue;
			}
			rows.add(Arrays.asList(index++, product.productId(), product.name(), product.costPrice(), product.vat(),
					product.price(), product.inventory(), stationery.type().displayName(), stationery.color(),
					stationery.origin(), stationery.weight(), stationery.material(), stationery.brandName()));
		}
		return new ExcelTable("Danh sách văn phòng phẩm" + (type == null ? "" : " - " + type.displayName()),
				List.of("STT", "Mã sản phẩm", "Tên", "Giá vốn", "VAT (%)", "Giá bán", "Tồn toàn chuỗi", "Loại",
						"Màu sắc", "Xuất xứ", "Trọng lượng (g)", "Chất liệu", "Thương hiệu"),
				rows);
	}

	/** Thể loại sách hoặc loại văn phòng phẩm của sản phẩm. */
	public static String category(ProductDto product) {
		if (product.book() != null) {
			return product.book().category().displayName();
		}
		if (product.stationery() != null) {
			return product.stationery().type().displayName();
		}
		return null;
	}
}
