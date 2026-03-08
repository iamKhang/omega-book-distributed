package com.omegabook.server.auth;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2ErrorCodes;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;

import com.omegabook.server.repository.ShiftRepository;

/**
 * Token chỉ hợp lệ khi ca làm việc (phiên đăng nhập) của nó còn mở. Nhờ vậy
 * đăng xuất, hoặc đăng nhập "đá" phiên cũ, sẽ vô hiệu hóa token ngay lập tức.
 */
class OpenShiftTokenValidator implements OAuth2TokenValidator<Jwt> {

	private static final OAuth2Error SHIFT_CLOSED = new OAuth2Error(OAuth2ErrorCodes.INVALID_TOKEN,
			"Phiên đăng nhập đã kết thúc", null);

	private final ShiftRepository shiftRepository;

	OpenShiftTokenValidator(ShiftRepository shiftRepository) {
		this.shiftRepository = shiftRepository;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt token) {
		String shiftId = token.getClaimAsString(CurrentEmployee.CLAIM_SHIFT);
		if (shiftId == null || token.getSubject() == null
				|| !shiftRepository.existsByShiftIdAndAccountIdAndEndedAtIsNull(shiftId, token.getSubject())) {
			return OAuth2TokenValidatorResult.failure(SHIFT_CLOSED);
		}
		return OAuth2TokenValidatorResult.success();
	}
}
