package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.awt.Color;
import java.util.Arrays;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import com.omegabook.server.catalog.ImageFormats;

/** Ảnh lấy từ file Excel theo quy tắc ảnh sản phẩm, thu nhỏ ảnh lớn. */
class ImportPicturesTest {

	private static final long MAX_BYTES = 5L * 1024 * 1024;
	private final ImportPictures pictures = new ImportPictures(MAX_BYTES, 1600, 0.85f);

	@Test
	void smallPicturesAreKeptAsTheyAre() {
		byte[] png = ImportTestFiles.png(300, 400, Color.ORANGE);
		byte[] jpeg = ImportTestFiles.jpeg(1600, 900, Color.CYAN);
		byte[] gif = ImportTestFiles.gif(20, 20, Color.PINK);

		ImportPictures.Checked checkedPng = pictures.check(png, "png");
		ImportPictures.Checked checkedJpeg = pictures.check(jpeg, "jpeg");

		assertThat(checkedPng.data()).isSameAs(png);
		assertThat(checkedPng.type()).isEqualTo(MediaType.IMAGE_PNG);
		assertThat(checkedPng.width()).isEqualTo(300);
		assertThat(checkedPng.height()).isEqualTo(400);
		assertThat(checkedPng.resized()).isFalse();
		// Cạnh dài đúng bằng 1.600 px: giữ nguyên
		assertThat(checkedJpeg.data()).isSameAs(jpeg);
		assertThat(pictures.check(gif, "gif").type()).isEqualTo(MediaType.IMAGE_GIF);
	}

	@Test
	void largePicturesAreDownscaledToTheLongEdgeAsJpeg() {
		byte[] wide = ImportTestFiles.png(4000, 2000, Color.GREEN);
		byte[] tall = ImportTestFiles.jpeg(1000, 3200, Color.MAGENTA);

		ImportPictures.Checked checkedWide = pictures.check(wide, "png");
		ImportPictures.Checked checkedTall = pictures.check(tall, "jpeg");

		assertThat(checkedWide.resized()).isTrue();
		assertThat(checkedWide.type()).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(checkedWide.width()).isEqualTo(1600);
		assertThat(checkedWide.height()).isEqualTo(800);
		assertThat(ImageFormats.detect(checkedWide.data())).isEqualTo(MediaType.IMAGE_JPEG);
		assertThat(ImageFormats.dimensions(checkedWide.data())).hasValue(new ImageFormats.Dimensions(1600, 800));
		assertThat(checkedTall.width()).isEqualTo(500);
		assertThat(checkedTall.height()).isEqualTo(1600);
		assertThat(ImageFormats.dimensions(checkedTall.data())).hasValue(new ImageFormats.Dimensions(500, 1600));
	}

	@Test
	void otherFormatsAreRejectedNamingTheFormat() {
		assertThatThrownBy(() -> pictures.check(ImportTestFiles.bmp(10, 10), "bmp"))
				.isInstanceOf(IllegalArgumentException.class).hasMessage("Chỉ nhận ảnh JPEG, PNG hoặc GIF (đang là BMP)");
		assertThatThrownBy(() -> pictures.check(new byte[] { 1, 0, 0, 0, 'E', 'M', 'F' }, "emf"))
				.hasMessageContaining("đang là EMF");
	}

	@Test
	void heavyHugeOrBrokenPicturesAreRejected() {
		byte[] heavy = Arrays.copyOf(ImportTestFiles.png(10, 10, Color.RED), (int) MAX_BYTES + 1);
		assertThatThrownBy(() -> pictures.check(heavy, "png")).hasMessageContaining("tối đa 5 MB");

		// 8.000 x 6.000 = 48 megapixel: từ chối chỉ nhờ đọc phần đầu file, không giải mã
		assertThatThrownBy(() -> pictures.check(ImportTestFiles.pngHeaderOnly(8000, 6000), "png"))
				.hasMessageContaining("8000 x 6000").hasMessageContaining("tối đa 40 megapixel");

		byte[] broken = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0 };
		assertThatThrownBy(() -> pictures.check(broken, "png")).hasMessageContaining("Không đọc được ảnh");
		assertThatThrownBy(() -> pictures.check(new byte[0], "png")).hasMessageContaining("rỗng");
	}

	@Test
	void pictureWhoseBodyCannotBeDecodedIsReportedWhenItMustBeShrunk() {
		// Phần đầu khai 3000 x 2000 (đọc được kích thước) nhưng không có dữ liệu ảnh: thu nhỏ thất bại thành lỗi dòng
		assertThatThrownBy(() -> pictures.check(ImportTestFiles.pngHeaderOnly(3000, 2000), "png"))
				.isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Không thu nhỏ được ảnh");
	}

	@Test
	void decodingSubsamplesSoTheDecodedImageIsAtMostTwiceTheTarget() {
		assertThat(ImportPictures.subsampling(1600, 1600)).isEqualTo(1);
		assertThat(ImportPictures.subsampling(3200, 1600)).isEqualTo(1);
		assertThat(ImportPictures.subsampling(3201, 1600)).isEqualTo(2);
		// Trước đây 6300 / 3200 = 1: giải mã cả 40 megapixel
		assertThat(ImportPictures.subsampling(6300, 1600)).isEqualTo(2);
		assertThat(ImportPictures.subsampling(9600, 1600)).isEqualTo(3);
		for (int edge = 1601; edge < 20_000; edge += 97) {
			int k = ImportPictures.subsampling(edge, 1600);
			int decoded = (edge + k - 1) / k;
			assertThat(decoded).isGreaterThanOrEqualTo(1600).isLessThanOrEqualTo(3200);
		}
	}

	@Test
	void thumbnailsShrinkOnlyLargerPictures() {
		byte[] small = ImportTestFiles.png(100, 50, Color.BLUE);
		byte[] large = ImportTestFiles.png(800, 400, Color.BLUE);

		assertThat(ImportPictures.thumbnail(small, 160, 0.85f)).isSameAs(small);
		assertThat(ImageFormats.dimensions(ImportPictures.thumbnail(large, 160, 0.85f)))
				.hasValue(new ImageFormats.Dimensions(160, 80));
	}

	@Test
	void sizesAreWrittenTheVietnameseWay() {
		assertThat(ImportPictures.megabytes(5L * 1024 * 1024)).isEqualTo("5 MB");
		assertThat(ImportPictures.megabytes(5_500_000)).isEqualTo("5,2 MB");
		assertThat(ImportPictures.megabytes(52_000_000)).isEqualTo("50 MB");
	}
}
