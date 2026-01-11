package com.omegabook.server.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class SequentialIdsTest {

	@Test
	void startsAtZeroAndIncrementsAllFourDigits() {
		assertThat(SequentialIds.next("HD14122026", null)).isEqualTo("HD141220260000");
		assertThat(SequentialIds.next("HD14122026", "HD141220260009")).isEqualTo("HD141220260010");
		assertThat(SequentialIds.next("HD14122026", "HD141220260099")).isEqualTo("HD141220260100");
		assertThat(SequentialIds.next("HD14122026", "HD141220261234")).isEqualTo("HD141220261235");
	}

	@Test
	void failsWhenSequenceIsExhausted() {
		assertThatThrownBy(() -> SequentialIds.next("HD14122026", "HD141220269999"))
				.isInstanceOf(IllegalStateException.class);
	}
}
