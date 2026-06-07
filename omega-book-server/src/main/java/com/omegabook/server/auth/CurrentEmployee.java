package com.omegabook.server.auth;

import org.springframework.security.oauth2.jwt.Jwt;

/**
 * Người dùng đang gọi API, lấy từ JWT đã được xác thực. Quyền không nằm trong token mà đọc qua
 * {@link com.omegabook.server.access.AccessService} để thu hồi có hiệu lực ngay.
 */
public record CurrentEmployee(String employeeId, String shiftId) {

	public static final String CLAIM_SHIFT = "shift";
	public static final String CLAIM_NAME = "name";

	public static CurrentEmployee from(Jwt jwt) {
		return new CurrentEmployee(jwt.getSubject(), jwt.getClaimAsString(CLAIM_SHIFT));
	}
}
