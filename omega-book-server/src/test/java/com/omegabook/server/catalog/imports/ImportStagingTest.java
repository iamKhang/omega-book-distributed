package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Thư mục tạm của lần nhập: đường dẫn an toàn, đổi tên theo transaction. */
class ImportStagingTest {

	@TempDir
	Path root;

	@AfterEach
	void clearSynchronization() {
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.clearSynchronization();
		}
	}

	@ParameterizedTest
	@ValueSource(strings = { "..", ".", "../ngoai", "a/b", "/etc/passwd", "", " " })
	void namesCannotLeaveTheDirectory(String name) {
		Path parent = root.resolve("imports");
		assertThatThrownBy(() -> ImportStaging.resolveChild(parent, name, "Tên file"))
				.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void plainNamesResolveInsideTheDirectory() {
		Path parent = root.resolve("imports");
		assertThat(ImportStaging.resolveChild(parent, "NSP2612150001", "Mã")).isEqualTo(parent.resolve("NSP2612150001"));
		assertThat(ImportStaging.resolveChild(parent, "Sach-2-0.jpg", "Tên file").getParent()).isEqualTo(parent);
	}

	@Test
	void filesAreWrittenAtomicallyWithoutLeftovers() throws Exception {
		ImportStaging staging = new ImportStaging(root);
		Path upload = staging.newUploadDirectory();

		staging.write(upload, "Sach-2-0.png", new byte[] { 1, 2, 3 });
		staging.write(upload, "Sach-2-0.png", new byte[] { 4, 5 });

		try (Stream<Path> files = Files.list(upload)) {
			assertThat(files.map(path -> path.getFileName().toString()).toList()).containsExactly("Sach-2-0.png");
		}
		assertThat(Files.readAllBytes(upload.resolve("Sach-2-0.png"))).containsExactly(4, 5);
		assertThat(upload.getFileName().toString()).startsWith(ImportStaging.UPLOAD_PREFIX);
		assertThat(upload.getParent()).isEqualTo(root.toAbsolutePath().normalize().resolve("imports"));
	}

	@Test
	void moveIntoPlaceNeedsATransaction() {
		ImportStaging staging = new ImportStaging(root);
		Path upload = staging.newUploadDirectory();

		assertThatThrownBy(() -> staging.moveIntoPlace(upload, "NSP2612150001"))
				.isInstanceOf(IllegalStateException.class);
	}

	@Test
	void rolledBackMoveGivesTheUploadDirectoryBack() {
		ImportStaging staging = new ImportStaging(root);
		Path upload = staging.newUploadDirectory();
		staging.write(upload, "a.png", new byte[] { 1 });
		TransactionSynchronizationManager.initSynchronization();

		staging.moveIntoPlace(upload, "NSP2612150001");

		assertThat(staging.read("NSP2612150001", "a.png")).hasValueSatisfying(data -> assertThat(data).hasSize(1));
		assertThat(upload).doesNotExist();
		complete(TransactionSynchronization.STATUS_ROLLED_BACK);
		assertThat(upload.resolve("a.png")).exists();
		assertThat(staging.directoryOf("NSP2612150001")).doesNotExist();
	}

	@Test
	void staleFolderWithAReusedImportIdIsReplaced() throws Exception {
		ImportStaging staging = new ImportStaging(root);
		// Lần nhập cũ đã bị xoá khỏi CSDL nhưng thư mục còn: mã được cấp lại cho lần nhập mới
		Path stale = Files.createDirectories(staging.directoryOf("NSP151220260000"));
		Files.write(stale.resolve("cu.png"), new byte[] { 9 });
		Path upload = staging.newUploadDirectory();
		staging.write(upload, "moi.png", new byte[] { 1 });
		TransactionSynchronizationManager.initSynchronization();

		staging.moveIntoPlace(upload, "NSP151220260000");
		complete(TransactionSynchronization.STATUS_COMMITTED);

		assertThat(staging.read("NSP151220260000", "moi.png")).isPresent();
		assertThat(staging.read("NSP151220260000", "cu.png")).isEmpty();
	}

	@Test
	void committedMoveStaysAndDeleteRunsAfterCommit() {
		ImportStaging staging = new ImportStaging(root);
		Path upload = staging.newUploadDirectory();
		staging.write(upload, "a.png", new byte[] { 1 });
		TransactionSynchronizationManager.initSynchronization();
		staging.moveIntoPlace(upload, "NSP2612150002");
		complete(TransactionSynchronization.STATUS_COMMITTED);
		assertThat(staging.directoryOf("NSP2612150002")).isDirectory();

		TransactionSynchronizationManager.initSynchronization();
		staging.deleteAfterCommit("NSP2612150002");
		assertThat(staging.directoryOf("NSP2612150002")).isDirectory();
		List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
		TransactionSynchronizationManager.clearSynchronization();
		synchronizations.forEach(TransactionSynchronization::afterCommit);

		assertThat(staging.directoryOf("NSP2612150002")).doesNotExist();
		assertThat(staging.read("NSP2612150002", "a.png")).isEmpty();
		assertThat(staging.directories()).isEmpty();
	}

	private static void complete(int status) {
		List<TransactionSynchronization> synchronizations = TransactionSynchronizationManager.getSynchronizations();
		TransactionSynchronizationManager.clearSynchronization();
		synchronizations.forEach(synchronization -> synchronization.afterCompletion(status));
	}
}
