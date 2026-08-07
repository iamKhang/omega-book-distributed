package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class IdPrefixesTest {

	@Test
	void upperBoundIncrementsTheLastCharacter() {
		assertThat(IdPrefixes.upperBound("HD15122026")).isEqualTo("HD15122027");
		assertThat(IdPrefixes.upperBound("HD15122029")).isEqualTo("HD1512202:");
		assertThat(IdPrefixes.upperBound("KH19921")).isEqualTo("KH19922");
		assertThat(IdPrefixes.upperBound("TH")).isEqualTo("TI");
		assertThat(IdPrefixes.upperBound("KM")).isEqualTo("KN");
	}

	@Test
	void everyIdWithThePrefixIsInsideTheByteRangeAndNoOtherIs() {
		String prefix = "HD15122026";
		String upper = IdPrefixes.upperBound(prefix);
		for (String id : new String[] { "HD15122026", "HD151220260000", "HD151220269999", "HD15122026ZZZZ" }) {
			assertThat(id.compareTo(prefix) >= 0 && id.compareTo(upper) < 0).as(id).isTrue();
		}
		for (String id : new String[] { "HD15122027", "HD151220270000", "HD15122025", "HD1512202", "HD15122126" }) {
			assertThat(id.compareTo(prefix) >= 0 && id.compareTo(upper) < 0).as(id).isFalse();
		}
	}

	@Test
	void rejectsEmptyOrNonAsciiPrefixes() {
		assertThatThrownBy(() -> IdPrefixes.upperBound("")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> IdPrefixes.upperBound(null)).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> IdPrefixes.upperBound("HĐ")).isInstanceOf(IllegalArgumentException.class);
	}
}
