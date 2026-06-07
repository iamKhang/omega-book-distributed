package com.omegabook.server.auth;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.omegabook.common.enums.CustomerRank;

class PasswordEncodingTest {

	private static final String LEGACY_HASH = "24b0fce8b9e1409e947a49db8ffcdbda"; // MD5("OmegaTest2026")

	private final PasswordEncoder encoder = new SecurityConfig().passwordEncoder();

	@Test
	void legacyMd5HashesStillMatchAndAreFlaggedForUpgrade() {
		assertThat(encoder.matches("OmegaTest2026", LEGACY_HASH)).isTrue();
		assertThat(encoder.matches("OmegaTest2026", LEGACY_HASH.toUpperCase())).isTrue();
		assertThat(encoder.matches("khang2003", LEGACY_HASH)).isFalse();
		assertThat(encoder.upgradeEncoding(LEGACY_HASH)).isTrue();
	}

	@Test
	void newPasswordsUseBcrypt() {
		String encoded = encoder.encode("MatKhauMoi1");
		assertThat(encoded).startsWith("{bcrypt}");
		assertThat(encoder.matches("MatKhauMoi1", encoded)).isTrue();
		assertThat(encoder.upgradeEncoding(encoded)).isFalse();
	}

	@Test
	void customerRankThresholdsMatchLegacySystem() {
		assertThat(CustomerRank.fromScore(999)).isEqualTo(CustomerRank.NOTHING);
		assertThat(CustomerRank.fromScore(1_000)).isEqualTo(CustomerRank.SILVER);
		assertThat(CustomerRank.fromScore(9_999)).isEqualTo(CustomerRank.SILVER);
		assertThat(CustomerRank.fromScore(10_000)).isEqualTo(CustomerRank.GOLD);
		assertThat(CustomerRank.fromScore(30_000)).isEqualTo(CustomerRank.DIAMOND);
		assertThat(CustomerRank.SILVER.satisfies(CustomerRank.NOTHING)).isTrue();
		assertThat(CustomerRank.SILVER.satisfies(CustomerRank.GOLD)).isFalse();
	}
}
