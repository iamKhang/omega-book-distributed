package com.omegabook.server.catalog;

import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;

/**
 * Bộ lọc danh sách khách hàng. Trường {@code null}/rỗng nghĩa là không lọc theo trường đó.
 *
 * @param search mã khách hàng hoặc số điện thoại bắt đầu bằng chuỗi này, hoặc tên chứa chuỗi này
 */
record CustomerFilter(String search, Gender gender, CustomerRank rank, AgeGroup ageGroup) {
}
