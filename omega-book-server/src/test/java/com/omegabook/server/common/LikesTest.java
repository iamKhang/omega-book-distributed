package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class LikesTest {

	@Test
	void escapesPostgresWildcards() {
		assertThat(Likes.contains("100%")).isEqualTo("%100\\%%");
		assertThat(Likes.prefix("a_b")).isEqualTo("a\\_b%");
		assertThat(Likes.prefix("C:\\")).isEqualTo("C:\\\\%");
	}

	@Test
	void bracketIsNotSpecialAnyMore() {
		// SQL Server coi [..] là tập kí tự; PostgreSQL thì không, nên giữ nguyên.
		assertThat(Likes.prefix("a[c]")).isEqualTo("a[c]%");
	}

	@Test
	void escapesCharactersThatUnaccentFoldsToWildcards() {
		// unaccent đổi "％" (toàn chiều rộng) thành "%", "＿" thành "_", "＼" thành "\".
		assertThat(Likes.contains("50\uFF05")).isEqualTo("%50\\\uFF05%");
		assertThat(Likes.prefix("a\uFF3Fb\uFF3C")).isEqualTo("a\\\uFF3Fb\\\uFF3C%");
	}

	@Test
	void normalizesSearchTextToNfc() {
		String decomposed = "Sa\u0301ch"; // "Sách" gõ bằng bộ gõ tổ hợp
		assertThat(Likes.contains(decomposed)).isEqualTo("%S\u00E1ch%");
	}
}
