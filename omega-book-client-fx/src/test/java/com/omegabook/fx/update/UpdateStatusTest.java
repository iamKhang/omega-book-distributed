package com.omegabook.fx.update;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.release.ClientUpdateInfoDto;

class UpdateStatusTest {

	private static ClientUpdateInfoDto info(String latest, String minimum) {
		return new ClientUpdateInfoDto("win", latest, LocalDateTime.of(2026, 12, 1, 9, 0), "Sửa lỗi", minimum);
	}

	@Test
	void newerVersionIsAvailableAndBelowMinimumIsRequired() {
		assertEquals(UpdateStatus.Kind.AVAILABLE, UpdateStatus.of("2.0.0", info("2.1.0", null)).kind());
		assertEquals(UpdateStatus.Kind.AVAILABLE, UpdateStatus.of("2.0.0", info("2.1.0", "2.0")).kind());
		assertEquals(UpdateStatus.Kind.REQUIRED, UpdateStatus.of("2.0.0", info("2.1.0", "2.1.0")).kind());
		assertEquals("2.1.0", UpdateStatus.of("2.0.0", info("2.1.0", null)).latest());
		// Bản phát hành chính thức mới hơn bản thử cùng số.
		assertEquals(UpdateStatus.Kind.AVAILABLE, UpdateStatus.of("2.1.0-rc1", info("2.1.0", null)).kind());
	}

	@Test
	void sameOlderDevOrUnknownIsNothing() {
		assertFalse(UpdateStatus.of("2.1.0", info("2.1.0", null)).available());
		assertFalse(UpdateStatus.of("2.1", info("2.1.0", null)).available());
		assertFalse(UpdateStatus.of("2.2.0", info("2.1.0", null)).available());
		assertFalse(UpdateStatus.of("dev", info("9.9.9", "9.9.9")).available());
		assertFalse(UpdateStatus.of("2.0.0", info(null, null)).available());
		assertFalse(UpdateStatus.of("2.0.0", null).available());
		assertFalse(UpdateStatus.of("rác", info("2.1.0", null)).available());
	}
}
