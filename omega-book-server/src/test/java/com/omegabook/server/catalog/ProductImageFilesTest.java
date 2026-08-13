package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

class ProductImageFilesTest {

	private static final String PRODUCT = "SP21010001";
	private static final byte[] DATA = "nội dung ảnh".getBytes(StandardCharsets.UTF_8);

	@TempDir
	Path root;

	private ProductImageFiles files;

	@BeforeEach
	void setUp() {
		files = new ProductImageFiles(root);
		files.verifyWritable();
	}

	@AfterEach
	void clearTransaction() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	/** Giả lập transaction: chạy {@code work} rồi kết thúc commit hoặc rollback như Spring. */
	private static void inTransaction(boolean commit, Runnable work) {
		TransactionSynchronizationManager.initSynchronization();
		try {
			work.run();
			List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager
					.getSynchronizations();
			if (commit) {
				synchronizations.forEach(TransactionSynchronization::afterCommit);
			}
			int status = commit ? TransactionSynchronization.STATUS_COMMITTED
					: TransactionSynchronization.STATUS_ROLLED_BACK;
			synchronizations.forEach(synchronization -> synchronization.afterCompletion(status));
		} finally {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	private static List<String> namesIn(Path directory) throws IOException {
		try (Stream<Path> paths = Files.list(directory)) {
			return paths.map(path -> path.getFileName().toString()).sorted().toList();
		}
	}

	@Test
	void startupCreatesTheProductsFolder() {
		assertThat(root.resolve("products")).isDirectory();
		assertThat(files.root()).isEqualTo(root.toAbsolutePath().normalize());
	}

	@Test
	void startupFailsClearlyWhenTheFolderCannotBeWritten() throws IOException {
		Path notADirectory = Files.writeString(root.resolve("la-file"), "x");
		ProductImageFiles broken = new ProductImageFiles(notADirectory);
		assertThatThrownBy(broken::verifyWritable).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("Không ghi được vào thư mục lưu trữ").hasMessageContaining("OMEGA_STORAGE_DIR");
	}

	@Test
	void layoutIsProductsFolderThenProductThenFile() {
		assertThat(files.pathOf(PRODUCT, "abc.jpg"))
				.isEqualTo(root.toAbsolutePath().normalize().resolve("products").resolve(PRODUCT).resolve("abc.jpg"));
	}

	@Test
	void namesThatLeaveTheirFolderAreRejected() {
		for (String productId : new String[] { "..", ".", "../SP1", "SP1/../SP2", "a/b", "/etc", "", " " }) {
			assertThatThrownBy(() -> files.pathOf(productId, "abc.jpg")).as(productId)
					.isInstanceOf(IllegalArgumentException.class);
		}
		for (String fileName : new String[] { "..", "../../x.jpg", "a/b.jpg", "/etc/passwd", "" }) {
			assertThatThrownBy(() -> files.pathOf(PRODUCT, fileName)).as(fileName)
					.isInstanceOf(IllegalArgumentException.class);
		}
		assertThatThrownBy(() -> files.pathOf(null, "abc.jpg")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void writingNeedsATransaction() {
		assertThatThrownBy(() -> files.writeNew(PRODUCT, "abc.jpg", DATA)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> files.deleteAfterCommit(PRODUCT, "abc.jpg"))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void committedFileStaysWithoutTemporaryFiles() throws IOException {
		inTransaction(true, () -> files.writeNew(PRODUCT, "abc.jpg", DATA));

		Path file = files.pathOf(PRODUCT, "abc.jpg");
		assertThat(Files.readAllBytes(file)).isEqualTo(DATA);
		assertThat(namesIn(file.getParent())).containsExactly("abc.jpg");
		assertThat(files.read(PRODUCT, "abc.jpg")).contains(DATA);
	}

	@Test
	void rolledBackWriteRemovesTheNewFile() throws IOException {
		inTransaction(false, () -> files.writeNew(PRODUCT, "abc.jpg", DATA));

		assertThat(files.pathOf(PRODUCT, "abc.jpg")).doesNotExist();
		assertThat(namesIn(files.productDirectory(PRODUCT))).isEmpty();
		assertThat(files.read(PRODUCT, "abc.jpg")).isEmpty();
	}

	@Test
	void deleteHappensOnlyAfterCommit() {
		inTransaction(true, () -> files.writeNew(PRODUCT, "abc.jpg", DATA));
		Path file = files.pathOf(PRODUCT, "abc.jpg");

		inTransaction(false, () -> files.deleteAfterCommit(PRODUCT, "abc.jpg"));
		assertThat(file).exists();

		inTransaction(true, () -> {
			files.deleteAfterCommit(PRODUCT, "abc.jpg");
			assertThat(file).as("chưa commit thì file còn nguyên").exists();
		});
		assertThat(file).doesNotExist();
	}

	@Test
	void atomicWriteReplacesExistingContent() throws IOException {
		Path file = files.pathOf(PRODUCT, "abc.png");
		ProductImageFiles.writeAtomically(file, "cũ".getBytes(StandardCharsets.UTF_8));
		ProductImageFiles.writeAtomically(file, DATA);

		assertThat(Files.readAllBytes(file)).isEqualTo(DATA);
		assertThat(namesIn(file.getParent())).containsExactly("abc.png");
	}

	@Test
	void formatsSizesForMessages() {
		assertThat(ProductImageService.formatSize(5 * 1024 * 1024)).isEqualTo("5 MB");
		assertThat(ProductImageService.formatSize(512 * 1024)).isEqualTo("512 KB");
		assertThat(ProductImageService.formatSize(1000)).isEqualTo("1000 byte");
	}
}
