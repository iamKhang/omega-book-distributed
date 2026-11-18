package com.omegabook.server.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import com.omegabook.server.config.OmegaProperties;

/** Chọn nơi lưu file theo cấu hình; thiếu cấu hình S3 thì dừng khởi động với thông báo rõ ràng. Không cần Docker. */
class StorageConfigTest {

	/** Khoá giả chỉ dùng trong test này (không phải khoá của hệ thống nào). */
	private static final String FAKE_ACCESS_KEY = "test-access-key-not-real";
	private static final String FAKE_SECRET_KEY = "test-secret-key-not-real";

	@Configuration(proxyBeanMethods = false)
	@EnableConfigurationProperties(OmegaProperties.class)
	static class Properties {
	}

	@TempDir
	Path directory;

	private ApplicationContextRunner runner() {
		return new ApplicationContextRunner().withUserConfiguration(Properties.class, StorageConfig.class)
				.withPropertyValues("omega.storage.dir=" + directory);
	}

	@Test
	void defaultIsTheLocalFolder() {
		runner().run(context -> {
			assertThat(context).hasNotFailed();
			ObjectStorage storage = context.getBean(ObjectStorage.class);
			assertThat(storage).isInstanceOf(LocalObjectStorage.class);
			assertThat(storage.type()).isEqualTo(StorageType.LOCAL);
			assertThat(storage.presignedGetUrl("products/SP1/a.jpg", Duration.ofMinutes(5))).isEmpty();
		});
	}

	@Test
	void emptyOrExplicitLocalTypeIsLocal() {
		for (String type : new String[] { "", "local", "LOCAL", " Local " }) {
			runner().withPropertyValues("omega.storage.type=" + type).run(
					context -> assertThat(context.getBean(ObjectStorage.class)).isInstanceOf(LocalObjectStorage.class));
		}
	}

	@Test
	void unknownTypeStopsStartup() {
		runner().withPropertyValues("omega.storage.type=azure").run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("OMEGA_STORAGE_TYPE").hasMessageContaining("local hoặc s3")
					.hasMessageContaining("azure");
		});
	}

	@Test
	void s3WithoutEndpointAndKeysStopsStartupNamingEveryMissingVariable() {
		runner().withPropertyValues("omega.storage.type=s3").run(context -> {
			assertThat(context).hasFailed();
			assertThat(context.getStartupFailure()).rootCause().isInstanceOf(IllegalStateException.class)
					.hasMessageContaining("OMEGA_STORAGE_TYPE=s3").hasMessageContaining("OMEGA_S3_ENDPOINT")
					.hasMessageContaining("OMEGA_S3_ACCESS_KEY").hasMessageContaining("OMEGA_S3_SECRET_KEY");
		});
	}

	@Test
	void s3WithoutSecretKeyNamesOnlyThatVariableAndNeverPrintsKeys() {
		runner().withPropertyValues("omega.storage.type=S3", "omega.storage.s3.endpoint=https://s3.example.vn",
				"omega.storage.s3.access-key=" + FAKE_ACCESS_KEY, "omega.storage.s3.secret-key= ").run(context -> {
					assertThat(context).hasFailed();
					assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("OMEGA_S3_SECRET_KEY")
							.hasMessageNotContaining("OMEGA_S3_ENDPOINT,").hasMessageNotContaining(FAKE_ACCESS_KEY);
				});
	}

	@Test
	void badEndpointStopsStartup() {
		runner().withPropertyValues("omega.storage.type=s3", "omega.storage.s3.endpoint=s3.example.vn",
				"omega.storage.s3.access-key=" + FAKE_ACCESS_KEY, "omega.storage.s3.secret-key=" + FAKE_SECRET_KEY)
				.run(context -> {
					assertThat(context).hasFailed();
					assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("OMEGA_S3_ENDPOINT")
							.hasMessageContaining("https://s3.example.vn").hasMessageNotContaining(FAKE_SECRET_KEY);
				});
	}

	@Test
	void unreachableS3StopsStartupWithoutPrintingKeys() {
		// Cổng 9 (discard) trên máy này không có ai nghe: kết nối bị từ chối ngay
		runner().withPropertyValues("omega.storage.type=s3", "omega.storage.s3.endpoint=http://127.0.0.1:9",
				"omega.storage.s3.access-key=" + FAKE_ACCESS_KEY, "omega.storage.s3.secret-key=" + FAKE_SECRET_KEY)
				.run(context -> {
					assertThat(context).hasFailed();
					Throwable failure = context.getStartupFailure();
					assertThat(failure).hasStackTraceContaining("Không dùng được nơi lưu file S3")
							.hasStackTraceContaining("bucket omega-book tại http://127.0.0.1:9")
							.hasStackTraceContaining("OMEGA_S3_ACCESS_KEY");
					for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
						assertThat(String.valueOf(cause.getMessage())).doesNotContain(FAKE_ACCESS_KEY)
								.doesNotContain(FAKE_SECRET_KEY);
					}
				});
	}

	@Test
	void s3SettingsNeverPrintTheirKeys() {
		OmegaProperties.S3 settings = new OmegaProperties.S3("https://s3.example.vn", "", null, FAKE_ACCESS_KEY,
				FAKE_SECRET_KEY, null, "", Duration.ofMinutes(15), Duration.ofMinutes(10));

		assertThat(settings.toString()).doesNotContain(FAKE_ACCESS_KEY).doesNotContain(FAKE_SECRET_KEY)
				.contains("configured=true");
		assertThat(settings.regionOrDefault()).isEqualTo("us-east-1");
		assertThat(settings.bucketOrDefault()).isEqualTo("omega-book");
		assertThat(settings.pathStyleOrDefault()).isTrue();
	}

	@Test
	void presignedLinksAreSignedForThePublicAddress() {
		OmegaProperties.S3 settings = new OmegaProperties.S3("http://minio:9000", "us-east-1", "omega-book",
				FAKE_ACCESS_KEY, FAKE_SECRET_KEY, true, "https://s3.example.vn", Duration.ofMinutes(15),
				Duration.ofMinutes(10));
		try (S3ObjectStorage storage = new S3ObjectStorage(settings)) {
			String link = storage.presignedGetUrl("products/SP21010001/abc.jpg", Duration.ofMinutes(15)).orElseThrow()
					.toString();

			assertThat(link).startsWith("https://s3.example.vn/omega-book/products/SP21010001/abc.jpg?")
					.contains("X-Amz-Expires=900").contains("X-Amz-Signature=")
					.contains("X-Amz-SignedHeaders=host").doesNotContain(FAKE_SECRET_KEY).doesNotContain("minio:9000");
			assertThat(storage.describe()).doesNotContain(FAKE_ACCESS_KEY).doesNotContain(FAKE_SECRET_KEY);
		}
	}

	@Test
	void keysCannotLeaveTheirPrefix() {
		assertThat(ObjectStorage.key("products", "SP21010001", "abc.jpg")).isEqualTo("products/SP21010001/abc.jpg");
		for (String bad : new String[] { "..", ".", "", " ", "a/b", "a\\b", "a\nb" }) {
			assertThatThrownBy(() -> ObjectStorage.key("products", bad, "abc.jpg")).as(bad)
					.isInstanceOf(IllegalArgumentException.class);
		}
		assertThatThrownBy(() -> ObjectStorage.checkKey("products/../x")).isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> ObjectStorage.checkKey("/products/x")).isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void localStorageKeepsTheFolderLayout() throws Exception {
		LocalObjectStorage storage = new LocalObjectStorage(directory);
		byte[] data = "nội dung".getBytes(StandardCharsets.UTF_8);

		storage.put("products/SP1/a.jpg", data, "image/jpeg");

		assertThat(Files.readAllBytes(directory.resolve("products").resolve("SP1").resolve("a.jpg"))).isEqualTo(data);
		assertThat(storage.read("products/SP1/a.jpg")).contains(data);
		assertThat(storage.size("products/SP1/a.jpg")).hasValue(data.length);
		assertThat(storage.size("products/SP1/khong-co.jpg")).isEmpty();
		try (var in = storage.open("products/SP1/a.jpg")) {
			assertThat(in.readAllBytes()).isEqualTo(data);
		}
		storage.delete("products/SP1/a.jpg");
		assertThat(storage.read("products/SP1/a.jpg")).isEmpty();
		storage.put("client-releases/win/1.0.0/lib/x.jar", data, null);
		storage.deleteTree("client-releases/win/1.0.0");
		assertThat(directory.resolve("client-releases").resolve("win").resolve("1.0.0")).doesNotExist();
	}
}
