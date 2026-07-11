package com.omegabook.server.common;

import java.util.List;
import java.util.function.Function;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

import com.omegabook.common.dto.common.PageResponse;

/** Kiểm tra tham số phân trang và đổi {@link Page} sang {@link PageResponse}. */
public final class Paging {

	public static final int DEFAULT_SIZE = 50;
	public static final int MAX_SIZE = 200;

	private Paging() {
	}

	public static Pageable of(int page, int size, Sort sort) {
		if (page < 0) {
			throw FieldErrors.invalid("page", "Số trang phải lớn hơn hoặc bằng 0");
		}
		if (size < 1 || size > MAX_SIZE) {
			throw FieldErrors.invalid("size", "Số phần tử mỗi trang phải từ 1 đến " + MAX_SIZE);
		}
		return PageRequest.of(page, size, sort);
	}

	public static <E, D> PageResponse<D> toResponse(Page<E> page, Function<List<E>, List<D>> mapper) {
		return new PageResponse<>(mapper.apply(page.getContent()), page.getNumber(), page.getSize(),
				page.getTotalElements(), page.getTotalPages());
	}
}
