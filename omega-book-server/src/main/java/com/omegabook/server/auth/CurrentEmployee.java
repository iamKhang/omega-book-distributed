package com.omegabook.server.auth;

import org.springframework.security.oauth2.jwt.Jwt;

import com.omegabook.common.enums.EmployeeRole;

/** Người dùng đang gọi API, lấy từ JWT đã được xác thực. */
public record CurrentEmployee(String employeeId, EmployeeRole role, String shiftId) {

	public static final String CLAIM_ROLE = "role";
	public static final String CLAIM_SHIFT = "shift";
	public static final String CLAIM_NAME = "name";

	public static CurrentEmployee from(Jwt jwt) {
		return new CurrentEmployee(jwt.getSubject(), EmployeeRole.valueOf(jwt.getClaimAsString(CLAIM_ROLE)),
				jwt.getClaimAsString(CLAIM_SHIFT));
	}

	public boolean isManager() {
		return role == EmployeeRole.STORE_MANAGER;
	}
}
