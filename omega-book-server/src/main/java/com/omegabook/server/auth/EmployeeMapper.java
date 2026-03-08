package com.omegabook.server.auth;

import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;

public final class EmployeeMapper {

	private EmployeeMapper() {
	}

	public static EmployeeDto toDto(Employee employee) {
		Store store = employee.getStore();
		return new EmployeeDto(employee.getEmployeeId(), employee.getName(), employee.getRole(),
				employee.getRoleName(), employee.getPhoneNumber(), store == null ? null : store.getStoreId(),
				store == null ? null : store.getName());
	}
}
