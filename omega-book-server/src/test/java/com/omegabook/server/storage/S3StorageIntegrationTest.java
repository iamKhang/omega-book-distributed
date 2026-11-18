package com.omegabook.server.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.utility.DockerImageName;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.support.E2eReleaseBundles;
import com.omegabook.server.support.IntegrationTest;
import com.omegabook.server.support.TestImages;

import jakarta.servlet.http.Cookie;

/**
 * {@code omega.storage.type=s3} với MinIO thật (Testcontainers): ảnh sản phẩm và file bản phát hành nằm trong bucket
 * riêng tư, bản web được chuyển hướng tới địa chỉ có chữ ký, máy quầy (Bearer) nhận nội dung qua server, chép file cũ
 * từ đĩa lên S3.
 * <p>
 * Image {@code minio/minio} không còn trên Docker Hub; dùng bản build MinIO của Coolify ({@code coollabsio/minio},
 * cùng mã nguồn MinIO), đổi được bằng thuộc tính hệ thống {@code omega.test.minio-image}. Khoá truy cập sinh ngẫu nhiên
 * cho mỗi lần chạy. Server gọi MinIO qua {@code localhost}, còn địa chỉ cho trình duyệt là {@code 127.0.0.1}: địa chỉ
 * có chữ ký chỉ đúng khi được ký cho đúng tên máy công khai.
 */
class S3StorageIntegrationTest extends IntegrationTest {

	private static final String MINIO_IMAGE = System.getProperty("omega.test.minio-image",
			"coollabsio/minio:RELEASE.2025-10-15T17-29-55Z");
	private static final String ACCESS_KEY = "test" + UUID.randomUUID().toString().replace("-", "");
	private static final String SECRET_KEY = UUID.randomUUID().toString() + UUID.randomUUID();
	private static final String BUCKET = "omega-test-" + UUID.randomUUID().toString().substring(0, 8);

	private static final String PEN = "SP21010001";
	private static final String BOOK = "SP11020001";

	@Container
	static final GenericContainer<?> MINIO = new GenericContainer<>(DockerImageName.parse(MINIO_IMAGE))
			.withEnv("MINIO_ROOT_USER", ACCESS_KEY).withEnv("MINIO_ROOT_PASSWORD", SECRET_KEY)
			.withCommand("server", "/data").withExposedPorts(9000)
			.waitingFor(Wait.forHttp("/minio/health/live").forPort(9000));

	@DynamicPropertySource
	static void s3(DynamicPropertyRegistry registry) {
		registry.add("omega.storage.type", () -> "s3");
		registry.add("omega.storage.s3.endpoint", () -> "http://localhost:" + MINIO.getMappedPort(9000));
		registry.add("omega.storage.s3.public-url", S3StorageIntegrationTest::publicUrl);
		registry.add("omega.storage.s3.bucket", () -> BUCKET);
		registry.add("omega.storage.s3.access-key", () -> ACCESS_KEY);
		registry.add("omega.storage.s3.secret-key", () -> SECRET_KEY);
		registry.add("omega.client-updates.public-key", E2eReleaseBundles::publicKey);
	}

	private static String publicUrl() {
		return "http://127.0.0.1:" + MINIO.getMappedPort(9000);
	}

	@Autowired
	ObjectStorage storage;

	@Autowired
	OmegaProperties properties;

	@Autowired
	LocalToS3Migration migration;

	private final HttpClient http = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).build();

	private S3ObjectStorage s3;
	private String token;

	@BeforeEach
	void setUp() throws Exception {
		s3 = (S3ObjectStorage) storage;
		token = login(STAFF);
		// Bucket dùng chung cho cả Spring context, còn test-data.sql đã xoá mọi dòng ProductImage, ClientRelease
		storage.deleteTree(ObjectStorage.PRODUCTS);
		storage.deleteTree(ObjectStorage.CLIENT_RELEASES);
	}

	// ------------------------------------------------------------------------------------------------ Trợ giúp

	private ProductImageDto upload(String productId, byte[] data) throws Exception {
		return read(mvc.perform(post("/api/products/{id}/images", productId).header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).content(data)).andExpect(status().isCreated())
				.andReturn(), ProductImageDto.class);
	}

	/** Cookie phiên của bản web (đăng nhập như trang web: header bản web + token CSRF). */
	private Cookie webSession(String employeeId) throws Exception {
		MvcResult result = mvc.perform(withCsrf(post(ApiPaths.AUTH_LOGIN))
				.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)
				.header(ReleaseProtocol.HEADER_CLIENT_VERSION, "0.1.0").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, true))))
				.andExpect(status().isOk()).andReturn();
		Cookie cookie = result.getResponse().getCookie(ApiHeaders.SESSION_COOKIE);
		assertThat(cookie).isNotNull();
		return new Cookie(ApiHeaders.SESSION_COOKIE, cookie.getValue());
	}

	private HttpResponse<byte[]> fetch(String url) throws Exception {
		return http.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.ofByteArray());
	}

	private static String key(String productId, ProductImageDto image, String extension) {
		return "products/" + productId + "/" + image.imageId() + "." + extension;
	}

	private Path localProducts() {
		return properties.storage().dir().resolve("products");
	}

	// ------------------------------------------------------------------------------------------------ Bucket

	@Test
	void startupCreatesThePrivateBucket() throws Exception {
		assertThat(storage.type()).isEqualTo(StorageType.S3);
		assertThat(s3.bucket()).isEqualTo(BUCKET);
		assertThat(storage.describe()).contains(BUCKET).doesNotContain(ACCESS_KEY).doesNotContain(SECRET_KEY);

		ProductImageDto image = upload(PEN, TestImages.png(10, 10));

		// Bucket vừa tạo là riêng tư: không có chữ ký thì không đọc được, không liệt kê được
		assertThat(fetch(publicUrl() + "/" + BUCKET + "/" + key(PEN, image, "png")).statusCode()).isEqualTo(403);
		assertThat(fetch(publicUrl() + "/" + BUCKET + "/").statusCode()).isEqualTo(403);
	}

	// ------------------------------------------------------------------------------------------------ Ảnh sản phẩm

	@Test
	void uploadedImageIsStoredUnderTheProductKeyNotOnDisk() throws Exception {
		byte[] png = TestImages.png(40, 30);
		byte[] jpeg = TestImages.jpeg(20, 20);

		ProductImageDto first = upload(PEN, png);
		ProductImageDto second = upload(PEN, jpeg);

		assertThat(s3.keys("products")).containsExactlyInAnyOrder(key(PEN, first, "png"), key(PEN, second, "jpg"));
		assertThat(storage.read(key(PEN, first, "png"))).contains(png);
		assertThat(storage.size(key(PEN, second, "jpg"))).hasValue(jpeg.length);
		assertThat(localProducts().resolve(PEN)).doesNotExist();
		// CSDL chỉ giữ tên file, không giữ địa chỉ
		assertThat(row("select fileName from ProductImage where imageID = ?", first.imageId()))
				.containsEntry("filename", first.imageId() + ".png");
	}

	@Test
	void webSessionIsRedirectedToAShortLivedSignedLinkOnThePublicHost() throws Exception {
		byte[] png = TestImages.png(40, 30);
		ProductImageDto image = upload(PEN, png);
		Cookie session = webSession(STAFF);

		// Như <img src>: chỉ có cookie phiên, không có header nào của bản web
		MvcResult result = mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId())
				.cookie(session, new Cookie(ApiHeaders.CSRF_COOKIE, TEST_CSRF)))
				.andExpect(status().isFound()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=600, private"))
				.andExpect(content().bytes(new byte[0])).andReturn();
		String location = result.getResponse().getHeader(HttpHeaders.LOCATION);
		// Yêu cầu của thẻ ảnh không đụng tới cookie nào (cookie chống CSRF của trang giữ nguyên)
		assertThat(result.getResponse().getHeaders(HttpHeaders.SET_COOKIE)).isEmpty();

		assertThat(location).startsWith(publicUrl() + "/" + BUCKET + "/" + key(PEN, image, "png") + "?")
				.contains("X-Amz-Expires=900").contains("X-Amz-Signature=").doesNotContain(SECRET_KEY);
		HttpResponse<byte[]> fromS3 = fetch(location);
		assertThat(fromS3.statusCode()).isEqualTo(200);
		assertThat(fromS3.body()).isEqualTo(png);
		assertThat(fromS3.headers().firstValue("Content-Type")).contains("image/png");
		// Sửa chữ ký thì S3 từ chối
		assertThat(fetch(location.replaceAll("X-Amz-Signature=[0-9a-f]{8}", "X-Amz-Signature=00000000")).statusCode())
				.isEqualTo(403);
	}

	@Test
	void mainImageRedirectIsRememberedOnlyBriefly() throws Exception {
		byte[] jpeg = TestImages.jpeg(30, 30);
		ProductImageDto main = upload(PEN, jpeg);
		upload(PEN, TestImages.png(10, 10));
		Cookie session = webSession(STAFF);

		String location = mvc.perform(get("/api/products/{id}/image", PEN).cookie(session))
				.andExpect(status().isFound()).andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=60, private"))
				.andReturn().getResponse().getHeader(HttpHeaders.LOCATION);

		assertThat(location).startsWith(publicUrl() + "/" + BUCKET + "/" + key(PEN, main, "jpg") + "?");
		assertThat(fetch(location).body()).isEqualTo(jpeg);
		// Bản web gọi bằng HttpClient (có header bản web) cũng được chuyển hướng
		mvc.perform(get("/api/products/{id}/image", PEN).cookie(session)
				.header(ReleaseProtocol.HEADER_CLIENT_APP, ReleaseProtocol.APP_WEB)).andExpect(status().isFound());
	}

	@Test
	void bearerClientsGetTheBytesThroughTheServer() throws Exception {
		byte[] png = TestImages.png(40, 30);
		ProductImageDto image = upload(PEN, png);

		getWith(token, "/api/products/{id}/images/{imageId}", PEN, image.imageId()).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_PNG)).andExpect(content().bytes(png))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "max-age=31536000, public, immutable"));
		getWith(token, "/api/products/{id}/image", PEN).andExpect(status().isOk()).andExpect(content().bytes(png))
				.andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-cache"));
	}

	@Test
	void redirectStillChecksTheSessionAndTheImage() throws Exception {
		ProductImageDto image = upload(PEN, TestImages.png(10, 10));
		Cookie session = webSession(STAFF);

		// Không đăng nhập
		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId()))
				.andExpect(status().isUnauthorized());
		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId())
				.cookie(new Cookie(ApiHeaders.SESSION_COOKIE, "khong-phai-token"))).andExpect(status().isUnauthorized());
		// Cookie không kèm header bản web chỉ được nhận ở nội dung ảnh, không ở danh sách ảnh hay API khác
		mvc.perform(get("/api/products/{id}/images", PEN).cookie(session)).andExpect(status().isUnauthorized());
		mvc.perform(get("/api/products/{id}", PEN).cookie(session)).andExpect(status().isUnauthorized());
		// Ảnh, sản phẩm không có: lỗi như khi lưu trên đĩa, không chuyển hướng
		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, UUID.randomUUID().toString()).cookie(session))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		mvc.perform(get("/api/products/{id}/image", BOOK).cookie(session)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		mvc.perform(get("/api/products/{id}/image", "SP00000000").cookie(session)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
	}

	@Test
	void deletingAnImageRemovesTheObject() throws Exception {
		ProductImageDto first = upload(PEN, TestImages.png(10, 10));
		ProductImageDto second = upload(PEN, TestImages.jpeg(10, 10));
		// Người khác xem trên bản web (đăng nhập lại cùng nhân viên sẽ đóng phiên Bearer đang dùng để xoá)
		Cookie session = webSession(MANAGER);
		String location = mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, first.imageId()).cookie(session))
				.andReturn().getResponse().getHeader(HttpHeaders.LOCATION);
		assertThat(fetch(location).statusCode()).isEqualTo(200);

		mvc.perform(delete("/api/products/{id}/images/{imageId}", PEN, first.imageId())
				.header("Authorization", "Bearer " + token)).andExpect(status().isNoContent());

		assertThat(storage.size(key(PEN, first, "png"))).isEmpty();
		assertThat(s3.keys("products")).containsExactly(key(PEN, second, "jpg"));
		// Địa chỉ có chữ ký đã cấp không còn tải được
		assertThat(fetch(location).statusCode()).isEqualTo(404);
		getWith(token, "/api/products/{id}/images/{imageId}", PEN, first.imageId()).andExpect(status().isNotFound());
	}

	@Test
	void rejectedUploadLeavesNoObject() throws Exception {
		mvc.perform(post("/api/products/{id}/images", PEN).header("Authorization", "Bearer " + token)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).content("không phải ảnh".getBytes(StandardCharsets.UTF_8)))
				.andExpect(status().is4xxClientError()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));

		assertThat(s3.keys("products")).isEmpty();
	}

	// ------------------------------------------------------------------------------------------------ Chép file cũ

	@Test
	void migrationCopiesReferencedLocalFilesOnceAndKeepsThem() throws Exception {
		byte[] png = TestImages.png(12, 12);
		byte[] jpeg = TestImages.jpeg(14, 14);
		String pngId = UUID.randomUUID().toString();
		String jpegId = UUID.randomUUID().toString();
		String lostId = UUID.randomUUID().toString();
		// Máy chủ từng chạy OMEGA_STORAGE_TYPE=local: file nằm trên đĩa, CSDL trỏ tới
		Path folder = Files.createDirectories(localProducts().resolve(PEN));
		Files.write(folder.resolve(pngId + ".png"), png);
		Files.write(folder.resolve(jpegId + ".jpg"), jpeg);
		Files.write(folder.resolve("khong-ai-tro-toi.png"), png);
		String insert = "insert into ProductImage (imageID, productID, fileName, contentType, sizeBytes, width, height, "
				+ "position, createdAt, createdBy) values (?, ?, ?, ?, ?, ?, ?, ?, now(), ?)";
		jdbc.update(insert, pngId, PEN, pngId + ".png", "image/png", png.length, 12, 12, 0, STAFF);
		jdbc.update(insert, jpegId, PEN, jpegId + ".jpg", "image/jpeg", jpeg.length, 14, 14, 1, STAFF);
		jdbc.update(insert, lostId, BOOK, lostId + ".png", "image/png", png.length, 12, 12, 0, STAFF);
		// Một ảnh đã có sẵn trên S3 (nội dung khác): không bị ghi đè
		storage.put("products/" + PEN + "/" + jpegId + ".jpg", png, "image/jpeg");
		try {
			LocalToS3Migration.Result first = migration.migrate();

			assertThat(first).isEqualTo(new LocalToS3Migration.Result(1, 1, 1, 0));
			assertThat(s3.keys("products")).containsExactlyInAnyOrder("products/" + PEN + "/" + pngId + ".png",
					"products/" + PEN + "/" + jpegId + ".jpg");
			assertThat(storage.read("products/" + PEN + "/" + pngId + ".png")).contains(png);
			assertThat(storage.read("products/" + PEN + "/" + jpegId + ".jpg")).contains(png);
			assertThat(folder.resolve(pngId + ".png")).exists();
			// Ảnh vừa chép dùng được ngay
			getWith(token, "/api/products/{id}/image", PEN).andExpect(status().isOk()).andExpect(content().bytes(png));

			// Chạy lại: không chép gì thêm
			assertThat(migration.migrate()).isEqualTo(new LocalToS3Migration.Result(0, 2, 1, 0));
		} finally {
			try (var paths = Files.walk(folder)) {
				paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
			}
		}
	}

	// ------------------------------------------------------------------------------------------------ Bản phát hành

	@Test
	void releaseBundleLivesInTheBucketAndIsServedThroughTheServer() throws Exception {
		String admin = login(ADMIN);
		MvcResult uploaded = mvc.perform(multipart(ApiPaths.ADMIN_CLIENT_RELEASES)
				.file(new MockMultipartFile("file", "release.zip", "application/zip", E2eReleaseBundles.bundle("3.2.1", "win")))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isCreated()).andReturn();
		long id = read(uploaded, ClientReleaseDetailDto.class).release().releaseId();
		String prefix = "client-releases/win/3.2.1";

		assertThat(s3.keys(prefix)).containsExactlyInAnyOrder(prefix + "/release.manifest", prefix + "/release.sig",
				prefix + "/omega-book-client-fx.jar", prefix + "/lib/omega-book-common.jar");
		assertThat(properties.storage().dir().resolve("client-releases").resolve("win")).doesNotExist();

		// Phát hành: server đối chiếu lại từng file trên S3 với bản kê (dung lượng, SHA-256)
		mvc.perform(post(ApiPaths.ADMIN_CLIENT_RELEASES + "/" + id + ApiPaths.PUBLISH)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isOk())
				.andExpect(jsonPath("$.release.status").value("PUBLISHED"));

		// Launcher tải không cần đăng nhập, nội dung đi qua server (không chuyển hướng), có Range
		byte[] jar = "jar e2e 3.2.1".getBytes(StandardCharsets.UTF_8);
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/3.2.1/files/omega-book-client-fx.jar"))
				.andExpect(status().isOk()).andExpect(content().bytes(jar))
				.andExpect(header().longValue(HttpHeaders.CONTENT_LENGTH, jar.length));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/3.2.1/files/omega-book-client-fx.jar").header(HttpHeaders.RANGE,
				"bytes=4-")).andExpect(status().isPartialContent())
				.andExpect(content().bytes(java.util.Arrays.copyOfRange(jar, 4, jar.length)));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/3.2.1/files/lib/omega-book-common.jar"))
				.andExpect(status().isOk()).andExpect(content().bytes("thư viện chung e2e".getBytes(StandardCharsets.UTF_8)));
	}

	@Test
	void tamperedReleaseFileBlocksPublishingAndDeletingTheDraftRemovesItsObjects() throws Exception {
		String admin = login(ADMIN);
		MvcResult uploaded = mvc.perform(multipart(ApiPaths.ADMIN_CLIENT_RELEASES)
				.file(new MockMultipartFile("file", "release.zip", "application/zip", E2eReleaseBundles.bundle("3.3.0", "win")))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isCreated()).andReturn();
		long id = read(uploaded, ClientReleaseDetailDto.class).release().releaseId();
		String prefix = "client-releases/win/3.3.0";
		// Cùng dung lượng, khác nội dung
		storage.put(prefix + "/omega-book-client-fx.jar", "JAR E2E 3.3.0".getBytes(StandardCharsets.UTF_8), null);

		mvc.perform(post(ApiPaths.ADMIN_CLIENT_RELEASES + "/" + id + ApiPaths.PUBLISH)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().is4xxClientError());

		mvc.perform(delete(ApiPaths.ADMIN_CLIENT_RELEASES + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
				.andExpect(status().is2xxSuccessful());
		assertThat(s3.keys(prefix)).isEmpty();
	}

	@Test
	void migrationCopiesReleaseFoldersFromDisk() throws Exception {
		String admin = login(ADMIN);
		mvc.perform(multipart(ApiPaths.ADMIN_CLIENT_RELEASES)
				.file(new MockMultipartFile("file", "release.zip", "application/zip", E2eReleaseBundles.bundle("3.4.0", "win")))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + admin)).andExpect(status().isCreated());
		String prefix = "client-releases/win/3.4.0";
		List<String> keys = s3.keys(prefix);
		assertThat(keys).hasSize(4);
		// Dựng lại tình trạng "file còn trên đĩa, chưa có trên S3"
		Path root = properties.storage().dir();
		try {
			for (String key : keys) {
				Path file = root.resolve(key);
				Files.createDirectories(file.getParent());
				Files.write(file, storage.read(key).orElseThrow());
			}
			storage.deleteTree(prefix);
			assertThat(s3.keys(prefix)).isEmpty();

			assertThat(migration.migrate()).isEqualTo(new LocalToS3Migration.Result(4, 0, 0, 0));

			assertThat(s3.keys(prefix)).containsExactlyInAnyOrderElementsOf(keys);
			assertThat(storage.read(prefix + "/omega-book-client-fx.jar"))
					.contains("jar e2e 3.4.0".getBytes(StandardCharsets.UTF_8));
			assertThat(migration.migrate()).isEqualTo(new LocalToS3Migration.Result(0, 4, 0, 0));
		} finally {
			try (var paths = Files.walk(root.resolve("client-releases").resolve("win"))) {
				paths.sorted(java.util.Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
			}
		}
	}
}
