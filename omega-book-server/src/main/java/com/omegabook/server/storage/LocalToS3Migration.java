package com.omegabook.server.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.ClientRelease;
import com.omegabook.server.domain.ProductImage;
import com.omegabook.server.repository.ClientReleaseRepository;
import com.omegabook.server.repository.ProductImageRepository;

/**
 * Chép file đang nằm trong thư mục lưu trữ trên đĩa ({@code omega.storage.dir}) lên S3, cho máy chủ đã chạy với
 * {@code OMEGA_STORAGE_TYPE=local} nay chuyển sang {@code s3}. Bật bằng {@code OMEGA_STORAGE_MIGRATE_LOCAL=true}
 * ({@code omega.storage.migrate-local}); chạy một lần lúc khởi động.
 * <p>
 * Chỉ chép file mà CSDL đang trỏ tới: ảnh của từng dòng ProductImage, mọi file trong thư mục của từng bản phát hành
 * máy quầy (ClientRelease). Khoá đã có trên S3 thì bỏ qua, nên chạy lại bao nhiêu lần cũng được; file trên đĩa không
 * bị xoá. Lỗi ở một file không dừng máy chủ: xem số liệu trong log rồi chạy lại.
 */
@Component
public class LocalToS3Migration implements ApplicationRunner {

	private static final Logger log = LoggerFactory.getLogger(LocalToS3Migration.class);

	/**
	 * @param copied  đã chép lên S3
	 * @param present đã có sẵn trên S3 (bỏ qua)
	 * @param missing CSDL trỏ tới nhưng không có trên đĩa (và cũng không có trên S3)
	 * @param failed  chép lỗi
	 */
	public record Result(int copied, int present, int missing, int failed) {
	}

	private final OmegaProperties properties;
	private final ObjectStorage storage;
	private final ProductImageRepository images;
	private final ClientReleaseRepository releases;

	private int copied;
	private int present;
	private int missing;
	private int failed;

	public LocalToS3Migration(OmegaProperties properties, ObjectStorage storage, ProductImageRepository images,
			ClientReleaseRepository releases) {
		this.properties = properties;
		this.storage = storage;
		this.images = images;
		this.releases = releases;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (!properties.storage().migrateLocalOrDefault()) {
			return;
		}
		if (storage.type() != StorageType.S3) {
			log.warn("OMEGA_STORAGE_MIGRATE_LOCAL=true bị bỏ qua: chỉ có tác dụng khi OMEGA_STORAGE_TYPE=s3");
			return;
		}
		migrate();
	}

	/** Chép mọi file CSDL đang trỏ tới từ đĩa lên nơi lưu hiện tại nếu ở đó chưa có. */
	public synchronized Result migrate() {
		LocalObjectStorage local = new LocalObjectStorage(properties.storage().dir());
		copied = present = missing = failed = 0;
		log.info("Chép file từ {} lên {} (OMEGA_STORAGE_MIGRATE_LOCAL=true)...", local.describe(), storage.describe());

		List<ProductImage> rows = images.findAll();
		for (ProductImage image : rows) {
			try {
				copy(local, ObjectStorage.key(ObjectStorage.PRODUCTS, image.getProductId(), image.getFileName()),
						image.getContentType());
			} catch (IllegalArgumentException e) {
				failed++;
				log.warn("Bỏ qua ảnh {} của sản phẩm {}: {}", image.getImageId(), image.getProductId(), e.getMessage());
			}
		}
		Result afterImages = new Result(copied, present, missing, failed);
		log.info("Ảnh sản phẩm: {} dòng; đã chép {}, đã có sẵn trên S3 {}, không có trên đĩa {}, lỗi {}", rows.size(),
				copied, present, missing, failed);

		List<ClientRelease> bundles = releases.findAll();
		for (ClientRelease release : bundles) {
			copyRelease(local, release);
		}
		log.info("File bản phát hành máy quầy: {} bản; đã chép {}, đã có sẵn trên S3 {}, không có trên đĩa {}, lỗi {}",
				bundles.size(), copied - afterImages.copied(), present - afterImages.present(),
				missing - afterImages.missing(), failed - afterImages.failed());

		Result result = new Result(copied, present, missing, failed);
		if (failed > 0 || missing > 0) {
			log.warn("Chép file lên S3 CHƯA trọn vẹn: {}. Xem các dòng cảnh báo ở trên, sửa rồi khởi động lại (vẫn để "
					+ "OMEGA_STORAGE_MIGRATE_LOCAL=true).", result);
		} else {
			log.info("Chép file lên S3 xong: {}. Có thể bỏ OMEGA_STORAGE_MIGRATE_LOCAL.", result);
		}
		return result;
	}

	private void copyRelease(LocalObjectStorage local, ClientRelease release) {
		String prefix;
		Path directory;
		try {
			prefix = ObjectStorage.key(ObjectStorage.CLIENT_RELEASES, release.getPlatform(), release.getVersion());
			directory = local.path(prefix);
		} catch (IllegalArgumentException e) {
			failed++;
			log.warn("Bỏ qua bản phát hành {} {}: {}", release.getPlatform(), release.getVersion(), e.getMessage());
			return;
		}
		if (!Files.isDirectory(directory)) {
			// Không có trên đĩa: đếm là thiếu nếu trên S3 cũng chưa có bản kê
			if (storage.size(prefix + "/release.manifest").isPresent()) {
				present++;
			} else {
				missing++;
				log.warn("Không có thư mục {} của bản phát hành {} {}", directory, release.getPlatform(),
						release.getVersion());
			}
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			for (Path file : paths.filter(Files::isRegularFile).toList()) {
				StringBuilder key = new StringBuilder(prefix);
				for (Path segment : directory.relativize(file)) {
					key.append('/').append(segment);
				}
				try {
					copy(local, key.toString(), "application/octet-stream");
				} catch (IllegalArgumentException e) {
					failed++;
					log.warn("Bỏ qua file {}: {}", file, e.getMessage());
				}
			}
		} catch (IOException e) {
			failed++;
			log.warn("Không đọc được thư mục {}: {}", directory, e.toString());
		}
	}

	private void copy(LocalObjectStorage local, String key, String contentType) {
		try {
			if (storage.size(key).isPresent()) {
				present++;
				return;
			}
			Path file = local.path(key);
			if (!Files.isRegularFile(file)) {
				missing++;
				log.warn("Không có file {} trên đĩa (CSDL đang trỏ tới)", file);
				return;
			}
			storage.putFile(key, file, contentType);
			copied++;
		} catch (StorageException e) {
			failed++;
			log.warn("Không chép được {}: {}", key, e.getMessage());
		}
	}
}
