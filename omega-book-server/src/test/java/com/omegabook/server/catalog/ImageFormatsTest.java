package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.omegabook.server.support.TestImages;

class ImageFormatsTest {

	@Test
	void detectsFormatByContentNotByName() {
		assertThat(ImageFormats.detect(TestImages.jpeg(4, 3))).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(ImageFormats.detect(TestImages.png(4, 3))).isEqualTo(MediaType.IMAGE_PNG);
		assertThat(ImageFormats.detect(TestImages.gif(4, 3))).isEqualTo(MediaType.IMAGE_GIF);
		assertThat(ImageFormats.detect("không phải ảnh".getBytes(StandardCharsets.UTF_8))).isNull();
		// WEBP: Swing không hiển thị được nên không nhận
		assertThat(ImageFormats.detect("RIFF\0\0\0\0WEBPVP8 ".getBytes(StandardCharsets.US_ASCII))).isNull();
		assertThat(ImageFormats.detect(null)).isNull();
		assertThat(ImageFormats.detect(new byte[] { (byte) 0xFF, (byte) 0xD8 })).isNull();
	}

	@Test
	void extensionFollowsDetectedType() {
		assertThat(ImageFormats.extension(MediaType.IMAGE_JPEG)).isEqualTo("jpg");
		assertThat(ImageFormats.extension(MediaType.IMAGE_PNG)).isEqualTo("png");
		assertThat(ImageFormats.extension(MediaType.IMAGE_GIF)).isEqualTo("gif");
		assertThatThrownBy(() -> ImageFormats.extension(MediaType.APPLICATION_OCTET_STREAM))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void readsDimensionsFromTheHeader() {
		assertThat(ImageFormats.dimensions(TestImages.jpeg(30, 20))).contains(new ImageFormats.Dimensions(30, 20));
		assertThat(ImageFormats.dimensions(TestImages.png(7, 9))).contains(new ImageFormats.Dimensions(7, 9));
		assertThat(ImageFormats.dimensions(TestImages.gif(12, 5))).contains(new ImageFormats.Dimensions(12, 5));
		// Chỉ có phần đầu, không có dữ liệu điểm ảnh: vẫn đọc được kích thước mà không giải mã ảnh
		ImageFormats.Dimensions huge = ImageFormats.dimensions(TestImages.pngHeader(8000, 6000)).orElseThrow();
		assertThat(huge.pixels()).isEqualTo(48_000_000L);
	}

	@Test
	void unreadableHeaderGivesNoDimensions() {
		byte[] jpegSignatureOnly = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F' };
		assertThat(ImageFormats.dimensions(jpegSignatureOnly)).isEmpty();
		assertThat(ImageFormats.dimensions("GIF89a".getBytes(StandardCharsets.US_ASCII))).isEmpty();
		assertThat(ImageFormats.dimensions("không phải ảnh".getBytes(StandardCharsets.UTF_8))).isEmpty();
		assertThat(ImageFormats.dimensions(new byte[0])).isEmpty();
		assertThat(ImageFormats.dimensions(null)).isEmpty();
	}
}
