package com.omegabook.fx.screens.inventory;

import java.util.List;

import com.omegabook.common.dto.common.PageResponse;

/** Chia trang một danh sách server trả về đủ (công nợ nhà cung cấp) để dùng chung khung danh sách phân trang. */
public final class LocalPages {

	private LocalPages() {
	}

	/** Trang {@code page} (từ 0) cỡ {@code size}; trang vượt quá thì trả về trang cuối. */
	public static <T> PageResponse<T> of(List<T> all, int page, int size) {
		int total = all.size();
		int pages = total == 0 ? 0 : (total + size - 1) / size;
		int current = pages == 0 ? 0 : Math.min(Math.max(0, page), pages - 1);
		int from = Math.min(total, current * size);
		int to = Math.min(total, from + size);
		return new PageResponse<>(List.copyOf(all.subList(from, to)), current, size, total, pages);
	}
}
