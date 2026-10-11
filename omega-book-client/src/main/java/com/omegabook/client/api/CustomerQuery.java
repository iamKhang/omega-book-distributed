package com.omegabook.client.api;

import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;

/**
 * Bộ lọc tìm khách hàng; trường {@code null} hoặc rỗng là không lọc.
 *
 * @param search mã hoặc số điện thoại bắt đầu bằng, hoặc tên chứa chuỗi này
 */
public record CustomerQuery(String search, Gender gender, CustomerRank rank, AgeGroup ageGroup) {

	public static final CustomerQuery ALL = new CustomerQuery(null, null, null, null);

	String appendTo(String path, int page, int size) {
		return new QueryString().add("search", search).add("gender", gender).add("rank", rank)
				.add("ageGroup", ageGroup).add("page", page).add("size", size).appendTo(path);
	}
}
