package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LikesTest {

	@Test
	void escapesSqlServerWildcards() {
		assertThat(Likes.contains("100%")).isEqualTo("%100\\%%");
		assertThat(Likes.prefix("a_b[c]")).isEqualTo("a\\_b\\[c]%");
		assertThat(Likes.prefix("C:\\")).isEqualTo("C:\\\\%");
	}
}
