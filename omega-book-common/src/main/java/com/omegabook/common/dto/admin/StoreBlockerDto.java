package com.omegabook.common.dto.admin;

import java.util.List;

import com.omegabook.common.enums.StoreBlocker;

/**
 * Một loại việc còn dở ở cửa hàng.
 *
 * @param references mã chứng từ, ca hoặc ngày (dd/MM/yyyy) liên quan, tối đa 20
 */
public record StoreBlockerDto(StoreBlocker kind, int count, List<String> references) {
}
