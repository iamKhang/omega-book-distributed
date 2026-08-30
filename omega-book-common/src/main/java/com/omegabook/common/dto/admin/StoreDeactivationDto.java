package com.omegabook.common.dto.admin;

import java.util.List;

/**
 * Xem trước khi ngừng hoạt động một cửa hàng.
 *
 * @param blockers               việc còn dở; rỗng thì ngừng hoạt động được
 * @param activeEmployees        nhân viên đang làm việc có cửa hàng gốc này
 * @param employeesLosingLogin   trong số đó, người không có phân công nào khác (toàn chuỗi hoặc ở cửa hàng khác đang
 *                               hoạt động): sẽ không đăng nhập được nữa
 * @param activeRegisters        quầy đang dùng (không mở ca được nữa)
 */
public record StoreDeactivationDto(String storeId, String storeName, List<StoreBlockerDto> blockers,
		long activeEmployees, long employeesLosingLogin, int activeRegisters) {

	public boolean allowed() {
		return blockers.isEmpty();
	}
}
