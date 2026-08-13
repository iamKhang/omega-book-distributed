package db.migration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.server.support.TestImages;

/** Phần logic của V10 không cần CSDL; chạy thật trên PostgreSQL: {@link V10MigrationIntegrationTest}. */
class V10ProductImagesToFilesTest {

	@TempDir
	Path root;

	@Test
	void isVersionTenForFlyway() {
		V10__product_images_to_files migration = new V10__product_images_to_files();
		assertThat(migration.getVersion().getVersion()).isEqualTo("10");
		assertThat(migration.getDescription()).isEqualTo("product images to files");
		assertThat(migration.canExecuteInTransaction()).isTrue();
	}

	@Test
	void legacyImageIdIsDeterministicPerProduct() {
		String id = V10__product_images_to_files.legacyImageId("SP11020001");
		assertThat(id).hasSize(36)
				.isEqualTo(UUID.nameUUIDFromBytes("legacy-image:SP11020001".getBytes(StandardCharsets.UTF_8))
						.toString())
				.isEqualTo(V10__product_images_to_files.legacyImageId("SP11020001"))
				.isNotEqualTo(V10__product_images_to_files.legacyImageId("SP11020002"));
	}

	@Test
	void recognisesLegacyImagesAndReadsTheirSize() {
		var jpeg = V10__product_images_to_files.describe("SP1", TestImages.jpeg(40, 30));
		assertThat(jpeg.contentType()).isEqualTo("image/jpeg");
		assertThat(jpeg.fileName()).isEqualTo(V10__product_images_to_files.legacyImageId("SP1") + ".jpg");
		assertThat(jpeg.width()).isEqualTo(40);
		assertThat(jpeg.height()).isEqualTo(30);

		var png = V10__product_images_to_files.describe("SP2", TestImages.png(5, 6));
		assertThat(png.contentType()).isEqualTo("image/png");
		assertThat(png.extension()).isEqualTo("png");
		assertThat(png.width()).isEqualTo(5);

		var gif = V10__product_images_to_files.describe("SP3", TestImages.gif(8, 2));
		assertThat(gif.contentType()).isEqualTo("image/gif");
		assertThat(gif.extension()).isEqualTo("gif");
		assertThat(gif.height()).isEqualTo(2);
	}

	@Test
	void unknownContentIsKeptAsBinary() {
		var unknown = V10__product_images_to_files.describe("SP1", "rác".getBytes(StandardCharsets.UTF_8));
		assertThat(unknown.contentType()).isEqualTo("application/octet-stream");
		assertThat(unknown.extension()).isEqualTo("bin");
		assertThat(unknown.recognized()).isFalse();
		assertThat(unknown.width()).isNull();

		// Đúng chữ ký JPEG nhưng hỏng: vẫn là JPEG, không có kích thước
		var broken = V10__product_images_to_files.describe("SP1",
				new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F' });
		assertThat(broken.contentType()).isEqualTo("image/jpeg");
		assertThat(broken.width()).isNull();
		assertThat(broken.height()).isNull();
	}

	@Test
	void storageRootComesFromThePlaceholder() throws IOException {
		Path resolved = V10__product_images_to_files.storageRoot(Map.of("storageDir", root.toString()));
		assertThat(resolved).isEqualTo(root.toAbsolutePath().normalize());
		assertThat(root.resolve("products")).isDirectory();

		Map<String, String> lowerCase = new HashMap<>();
		lowerCase.put("storagedir", root.resolve("khac").toString());
		assertThat(V10__product_images_to_files.storageRoot(lowerCase)).isEqualTo(root.resolve("khac"));
	}

	@Test
	void missingPlaceholderFailsWithAClearMessage() {
		for (Map<String, String> placeholders : new Map[] { Map.of(), Map.of("storageDir", "  "), null }) {
			assertThatThrownBy(() -> V10__product_images_to_files.storageRoot(placeholders))
					.isInstanceOf(IllegalStateException.class).hasMessageContaining("storageDir")
					.hasMessageContaining("OMEGA_STORAGE_DIR");
		}
	}

	@Test
	void productIdsThatLeaveTheProductsFolderStopTheMigration() {
		assertThat(V10__product_images_to_files.imageFile(root, "SP1", "a.jpg"))
				.isEqualTo(root.resolve("products").resolve("SP1").resolve("a.jpg"));
		for (String productId : new String[] { "..", "../SP1", "a/b", "", "/etc" }) {
			assertThatThrownBy(() -> V10__product_images_to_files.imageFile(root, productId, "a.jpg")).as(productId)
					.isInstanceOf(IllegalStateException.class).hasMessageContaining("V10");
		}
	}

	@Test
	void rerunOverwritesTheSameFile() throws IOException {
		Path file = V10__product_images_to_files.imageFile(root, "SP1", "a.jpg");
		V10__product_images_to_files.writeAtomically(file, "lần 1".getBytes(StandardCharsets.UTF_8));
		V10__product_images_to_files.writeAtomically(file, "lần 2".getBytes(StandardCharsets.UTF_8));

		assertThat(Files.readString(file)).isEqualTo("lần 2");
		try (Stream<Path> paths = Files.list(file.getParent())) {
			assertThat(paths).containsExactly(file); // không còn file tạm
		}
	}
}
