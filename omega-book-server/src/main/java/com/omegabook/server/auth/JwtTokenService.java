package com.omegabook.server.auth;

import java.time.Clock;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Employee;

@Service
public class JwtTokenService {

	private final JwtEncoder encoder;
	private final OmegaProperties.Jwt settings;
	private final Clock clock;

	public JwtTokenService(JwtEncoder encoder, OmegaProperties properties, Clock clock) {
		this.encoder = encoder;
		this.settings = properties.security().jwt();
		this.clock = clock;
	}

	public IssuedToken issue(Employee employee, String shiftId) {
		Instant now = clock.instant();
		Instant expiresAt = now.plus(settings.ttl());
		JwtClaimsSet claims = JwtClaimsSet.builder()
				.issuer(settings.issuer())
				.subject(employee.getEmployeeId())
				.issuedAt(now)
				.expiresAt(expiresAt)
				.claim(CurrentEmployee.CLAIM_ROLE, employee.getRole().name())
				.claim(CurrentEmployee.CLAIM_SHIFT, shiftId)
				.claim(CurrentEmployee.CLAIM_NAME, employee.getName() == null ? "" : employee.getName())
				.build();
		String token = encoder
				.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims))
				.getTokenValue();
		return new IssuedToken(token, expiresAt);
	}

	public record IssuedToken(String value, Instant expiresAt) {
	}
}
