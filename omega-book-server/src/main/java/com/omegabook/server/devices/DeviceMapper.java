package com.omegabook.server.devices;

import com.omegabook.common.dto.device.DeviceDto;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.RegisterDevice;

final class DeviceMapper {

	private DeviceMapper() {
	}

	static DeviceDto toDto(RegisterDevice device) {
		return new DeviceDto(device.getDeviceId(), device.getName(), device.getStore().getStoreId(),
				device.getStore().getName(), device.getRegister().getRegisterId(), device.getRegister().getName(),
				device.getRegister().isActive(), device.getCreatedAt(), id(device.getCreatedBy()),
				name(device.getCreatedBy()), device.getLastSeenAt(), id(device.getLastSeenBy()),
				name(device.getLastSeenBy()), device.getUserAgent(), device.getRevokedAt(), id(device.getRevokedBy()),
				name(device.getRevokedBy()), device.isUsable());
	}

	private static String id(Employee employee) {
		return employee == null ? null : employee.getEmployeeId();
	}

	private static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}
}
