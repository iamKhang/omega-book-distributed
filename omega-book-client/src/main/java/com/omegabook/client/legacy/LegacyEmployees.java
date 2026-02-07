package com.omegabook.client.legacy;

import java.rmi.Naming;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.omegabook.common.dto.auth.EmployeeDto;

import bus.EmployeeManagement_BUS;
import entity.Employee;
import entity.Store;
import utilities.RMIService;

/**
 * Cầu nối tạm thời cho các màn hình chưa chuyển sang REST: chúng vẫn đọc
 * {@code main.Application.employee} (entity cũ, gửi qua RMI).
 */
public final class LegacyEmployees {

	private static final Logger LOGGER = Logger.getLogger(LegacyEmployees.class.getName());

	private LegacyEmployees() {
	}

	/**
	 * Nạp entity {@link Employee} đầy đủ từ RMI server cũ. Nếu RMI server không
	 * chạy, dựng một bản tối thiểu từ thông tin REST để phần đã chuyển (Bán hàng)
	 * vẫn hoạt động; các màn hình cũ khi đó sẽ báo lỗi kết nối như trước.
	 */
	public static Employee load(EmployeeDto employee) {
		try {
			EmployeeManagement_BUS bus = (EmployeeManagement_BUS) Naming.lookup(RMIService.employeeBus);
			Employee legacy = bus.getEmployee(employee.employeeId());
			if (legacy != null) {
				return legacy;
			}
		} catch (Exception e) {
			LOGGER.log(Level.WARNING,
					"Không lấy được thông tin nhân viên từ RMI server cũ (" + RMIService.employeeBus + ")", e);
		}
		return fromDto(employee);
	}

	static Employee fromDto(EmployeeDto dto) {
		Employee employee = new Employee();
		employee.setEmployeeID(dto.employeeId());
		employee.setRole(dto.roleName() != null ? dto.roleName() : dto.role().displayName());
		employee.setStatus(true);
		try {
			employee.setName(dto.name());
		} catch (IllegalArgumentException e) {
			LOGGER.log(Level.FINE, "Tên nhân viên không hợp lệ theo quy tắc cũ", e);
		}
		try {
			if (dto.phoneNumber() != null) {
				employee.setPhoneNumber(dto.phoneNumber());
			}
		} catch (IllegalArgumentException e) {
			LOGGER.log(Level.FINE, "Số điện thoại không hợp lệ theo quy tắc cũ", e);
		}
		if (dto.storeId() != null) {
			try {
				Store store = new Store();
				store.setStoreID(dto.storeId());
				if (dto.storeName() != null) {
					store.setName(dto.storeName());
				}
				employee.setStore(store);
			} catch (Exception e) {
				LOGGER.log(Level.FINE, "Không dựng được cửa hàng theo quy tắc cũ", e);
			}
		}
		return employee;
	}
}
