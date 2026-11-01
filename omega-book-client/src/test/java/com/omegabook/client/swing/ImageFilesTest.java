package com.omegabook.client.swing;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class ImageFilesTest {

	@Test
	void recognisesJpegPngAndGifByContent() {
		assertTrue(ImageFiles.isSupported(new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0 }));
		assertTrue(ImageFiles.isSupported(new byte[] { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0 }));
		assertTrue(ImageFiles.isSupported("GIF89a...".getBytes(StandardCharsets.US_ASCII)));
		assertTrue(ImageFiles.isSupported("GIF87a...".getBytes(StandardCharsets.US_ASCII)));
	}

	@Test
	void rejectsOtherContent() {
		assertFalse(ImageFiles.isSupported(null));
		assertFalse(ImageFiles.isSupported(new byte[0]));
		assertFalse(ImageFiles.isSupported("<svg></svg>".getBytes(StandardCharsets.UTF_8)));
		assertFalse(ImageFiles.isSupported(new byte[] { (byte) 0xFF, (byte) 0xD8 }));
	}
}
