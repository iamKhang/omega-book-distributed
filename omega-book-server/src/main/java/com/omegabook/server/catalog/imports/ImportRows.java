package com.omegabook.server.catalog.imports;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.server.domain.ProductImportRow;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nội dung các cột jsonb của {@link ProductImportRow}: dữ liệu đã chuẩn hoá, lỗi, cảnh báo, danh sách ảnh tạm.
 */
final class ImportRows {

	private static final TypeReference<Map<String, List<String>>> MESSAGES = new TypeReference<>() {
	};
	private static final TypeReference<List<StoredPicture>> PICTURES = new TypeReference<>() {
	};

	/**
	 * Cột {@code data}.
	 *
	 * @param cells   giá trị các ô như đã đọc (để hiện lại và ghi vào file lỗi)
	 * @param request yêu cầu thêm sản phẩm dựng từ dòng (chỉ dùng được khi dòng hợp lệ)
	 */
	record RowData(Map<String, String> cells, ProductRequest request) {

		RowData {
			cells = cells == null ? Map.of() : cells;
		}
	}

	/**
	 * Một ảnh của dòng (cột {@code images}), theo thứ tự trái sang phải.
	 *
	 * @param order           thứ tự trong mọi ảnh của dòng (kể cả ảnh lỗi), bắt đầu từ 0
	 * @param file            file ảnh đã kiểm tra trong thư mục của lần nhập; {@code null} nếu ảnh lỗi
	 * @param source          file ảnh gốc của ảnh lỗi (để ghi lại vào file lỗi), {@code null} nếu không giữ
	 * @param sourceExtension đuôi ảnh gốc theo Excel (emf, png...), để chèn lại vào file lỗi
	 * @param error           lỗi của ảnh, {@code null} nếu ảnh dùng được
	 */
	record StoredPicture(int order, String file, String contentType, long sizeBytes, int width, int height,
			String source, String sourceExtension, String error) {

		boolean valid() {
			return file != null && error == null;
		}
	}

	private final JsonMapper json;

	ImportRows(JsonMapper json) {
		this.json = json;
	}

	String write(Object value) {
		return value == null ? null : json.writeValueAsString(value);
	}

	/** Lỗi, cảnh báo: rỗng thì lưu {@code null}. */
	String writeMessages(Map<String, List<String>> messages) {
		return messages == null || messages.isEmpty() ? null : write(messages);
	}

	RowData data(ProductImportRow row) {
		return json.readValue(row.getData(), RowData.class);
	}

	Map<String, List<String>> messages(String value) {
		if (value == null || value.isBlank()) {
			return new LinkedHashMap<>();
		}
		return new LinkedHashMap<>(json.readValue(value, MESSAGES));
	}

	List<StoredPicture> pictures(ProductImportRow row) {
		String value = row.getImages();
		if (value == null || value.isBlank()) {
			return new ArrayList<>();
		}
		return new ArrayList<>(json.readValue(value, PICTURES));
	}

	/** Ảnh dùng được, theo thứ tự (ảnh đầu là ảnh chính). */
	List<StoredPicture> validPictures(ProductImportRow row) {
		return pictures(row).stream().filter(StoredPicture::valid).toList();
	}

	/** Thêm một thông báo vào danh sách theo khoá (không thêm trùng). */
	static void add(Map<String, List<String>> messages, String key, String message) {
		List<String> list = messages.computeIfAbsent(key, k -> new ArrayList<>());
		if (!list.contains(message)) {
			list.add(message);
		}
	}
}
