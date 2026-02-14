package com.omegabook.common.dto.common;

import java.util.List;

/**
 * Một trang kết quả.
 *
 * @param page          số trang, bắt đầu từ 0
 * @param size          số phần tử tối đa của một trang
 * @param totalElements tổng số phần tử khớp bộ lọc
 * @param totalPages    tổng số trang (0 nếu không có phần tử nào)
 */
public record PageResponse<T>(List<T> content, int page, int size, long totalElements, int totalPages) {

	public boolean hasNext() {
		return page + 1 < totalPages;
	}
}
