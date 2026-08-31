package com.omegabook.common.release;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

class ClientVersionTest {

	private static ClientVersion v(String text) {
		return ClientVersion.parse(text);
	}

	@Test
	void numbersCompareNumericallyAndMissingPartsAreZero() {
		assertTrue(v("2.10.0").isNewerThan(v("2.9.9")));
		assertTrue(v("10.0").isNewerThan(v("9.99.99")));
		assertTrue(v("2.1").sameAs(v("2.1.0")));
		assertEquals(v("2.1"), v("2.1.0.0"));
		assertEquals(v("2.1").hashCode(), v("2.1.0").hashCode());
		assertTrue(v("2.1.0.1").isNewerThan(v("2.1")));
	}

	@Test
	void preReleaseAndSnapshotComeBeforeTheRelease() {
		assertTrue(v("2.1.0").isNewerThan(v("2.1.0-rc1")));
		assertTrue(v("2.1.0").isNewerThan(v("2.1.0-SNAPSHOT")));
		assertTrue(v("2.1.0-rc2").isNewerThan(v("2.1.0-rc1")));
		assertTrue(v("2.1.0-rc.10").isNewerThan(v("2.1.0-rc.9")), "phần số so theo số");
		assertTrue(v("2.1.0-rc.1").isNewerThan(v("2.1.0-1")), "phần chữ đứng sau phần số");
		assertTrue(v("2.1.0-rc.1.1").isNewerThan(v("2.1.0-rc.1")));
		assertTrue(v("2.1.1-SNAPSHOT").isNewerThan(v("2.1.0")));
		assertTrue(v("2.1.0-SNAPSHOT").isPreRelease());
		List<ClientVersion> sorted = new ArrayList<>(List.of(v("2.1.0"), v("2.0.9"), v("2.1.0-rc1"), v("dev")));
		sorted.sort(null);
		assertEquals("[dev, 2.0.9, 2.1.0-rc1, 2.1.0]", sorted.toString());
	}

	@Test
	void devIsNeitherNewerNorOlder() {
		ClientVersion dev = v("DEV");
		assertTrue(dev.isDev());
		assertFalse(dev.isNewerThan(v("1.0")));
		assertFalse(dev.isOlderThan(v("1.0")));
		assertFalse(v("1.0").isNewerThan(dev));
		assertFalse(v("1.0").isOlderThan(dev));
		assertEquals("dev", ClientVersion.DEV.toString());
	}

	@Test
	void malformedVersionsAreRejected() {
		for (String bad : List.of("2", "v2.1", "2.1.", "2..1", "2.1.0-", "2.1.0-rc 1", "2.1.0.0.1", "２.１",
				"2.1.0;rm", "1.0-" + "x".repeat(40))) {
			assertThrows(IllegalArgumentException.class, () -> ClientVersion.parse(bad), bad);
			assertNull(ClientVersion.tryParse(bad), bad);
		}
		assertNull(ClientVersion.tryParse(null));
		assertNull(ClientVersion.tryParse(" "));
		assertEquals("2.1.0", ClientVersion.parse(" 2.1.0 ").toString());
	}
}
