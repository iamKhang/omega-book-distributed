package com.omegabook.server.storage;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omegabook.server.config.OmegaProperties;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.core.checksums.RequestChecksumCalculation;
import software.amazon.awssdk.core.checksums.ResponseChecksumValidation;
import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.urlconnection.UrlConnectionHttpClient;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.BucketAlreadyExistsException;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.model.S3Object;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * Lưu file trong một bucket S3 / MinIO ({@code omega.storage.type=s3}). Bucket để <strong>riêng tư</strong>: server
 * đọc, ghi bằng khoá truy cập; trình duyệt chỉ tải được qua địa chỉ có chữ ký, hết hạn sau ít phút
 * ({@link #presignedGetUrl}).
 * <p>
 * Hai địa chỉ: {@code endpoint} là nơi server gọi S3 (có thể là địa chỉ nội bộ), {@code publicUrl} là địa chỉ trình
 * duyệt thấy; chữ ký của địa chỉ tạm tính theo {@code publicUrl} (chữ ký S3 gồm cả tên máy, nên không thể ký cho
 * địa chỉ nội bộ rồi đổi tên máy).
 * <p>
 * Dùng AWS SDK for Java v2 (Apache-2.0) với HTTP client của JDK. Tắt checksum tuỳ chọn (CRC32 mặc định của SDK mới) và
 * chunked signing để chạy được với cả MinIO cũ và các dịch vụ tương thích S3 khác. Khoá truy cập không bao giờ được
 * ghi log.
 */
public final class S3ObjectStorage implements ObjectStorage, AutoCloseable {

	private static final Logger log = LoggerFactory.getLogger(S3ObjectStorage.class);

	/**
	 * Nội dung của một khoá không bao giờ đổi (mã ảnh là UUID, file phát hành theo phiên bản), địa chỉ nào cũng có chữ
	 * ký riêng: trình duyệt được giữ bản đã tải, proxy dùng chung thì không.
	 */
	private static final String CACHE_CONTROL = "private, max-age=31536000, immutable";

	private final String bucket;
	private final URI endpoint;
	private final URI publicUrl;
	private final S3Client client;
	private final S3Presigner presigner;

	/**
	 * @throws IllegalStateException nếu thiếu hoặc sai cấu hình (thông báo nêu tên biến môi trường, không nêu giá trị
	 *                               khoá)
	 */
	public S3ObjectStorage(OmegaProperties.S3 settings) {
		List<String> missing = new ArrayList<>();
		if (isBlank(settings.endpoint())) {
			missing.add("OMEGA_S3_ENDPOINT");
		}
		if (isBlank(settings.accessKey())) {
			missing.add("OMEGA_S3_ACCESS_KEY");
		}
		if (isBlank(settings.secretKey())) {
			missing.add("OMEGA_S3_SECRET_KEY");
		}
		if (!missing.isEmpty()) {
			throw new IllegalStateException("OMEGA_STORAGE_TYPE=s3 nhưng chưa đặt " + String.join(", ", missing)
					+ " (omega.storage.s3.*). Đặt đủ địa chỉ S3 / MinIO và khoá truy cập, hoặc đặt "
					+ "OMEGA_STORAGE_TYPE=local để lưu file trên đĩa máy chủ.");
		}
		this.bucket = settings.bucketOrDefault();
		this.endpoint = httpUri("OMEGA_S3_ENDPOINT", settings.endpoint());
		this.publicUrl = isBlank(settings.publicUrl()) ? endpoint
				: httpUri("OMEGA_S3_PUBLIC_URL", settings.publicUrl());
		Region region = Region.of(settings.regionOrDefault());
		StaticCredentialsProvider credentials = StaticCredentialsProvider
				.create(AwsBasicCredentials.create(settings.accessKey().strip(), settings.secretKey().strip()));
		S3Configuration configuration = S3Configuration.builder()
				.pathStyleAccessEnabled(settings.pathStyleOrDefault()).chunkedEncodingEnabled(false).build();
		this.client = S3Client.builder().endpointOverride(endpoint).region(region).credentialsProvider(credentials)
				.serviceConfiguration(configuration)
				.requestChecksumCalculation(RequestChecksumCalculation.WHEN_REQUIRED)
				.responseChecksumValidation(ResponseChecksumValidation.WHEN_REQUIRED)
				.httpClientBuilder(UrlConnectionHttpClient.builder().connectionTimeout(Duration.ofSeconds(10))
						.socketTimeout(Duration.ofSeconds(60)))
				.build();
		this.presigner = S3Presigner.builder().endpointOverride(publicUrl).region(region)
				.credentialsProvider(credentials).serviceConfiguration(configuration).build();
	}

	/**
	 * Kiểm tra kết nối lúc khởi động và tạo bucket nếu chưa có ("đã có", "đã là của mình" thì thôi).
	 *
	 * @throws IllegalStateException nếu không gọi được S3 hoặc khoá truy cập bị từ chối
	 */
	public void ensureBucket() {
		try {
			try {
				client.headBucket(request -> request.bucket(bucket));
				log.info("Lưu file trên S3: {}", describe());
				return;
			} catch (NoSuchBucketException e) {
				// tạo ở dưới
			} catch (S3Exception e) {
				if (e.statusCode() != 404) {
					throw e;
				}
			}
			try {
				client.createBucket(request -> request.bucket(bucket));
				log.info("Đã tạo bucket {} (riêng tư). Lưu file trên S3: {}", bucket, describe());
			} catch (BucketAlreadyOwnedByYouException | BucketAlreadyExistsException e) {
				log.info("Lưu file trên S3: {}", describe());
			}
		} catch (SdkException e) {
			throw new IllegalStateException("Không dùng được nơi lưu file S3 (" + describe() + "): " + e.getMessage()
					+ ". Kiểm tra OMEGA_S3_ENDPOINT, OMEGA_S3_BUCKET, OMEGA_S3_ACCESS_KEY, OMEGA_S3_SECRET_KEY, "
					+ "OMEGA_S3_REGION, OMEGA_S3_PATH_STYLE và quyền của khoá truy cập.", e);
		}
	}

	@Override
	public StorageType type() {
		return StorageType.S3;
	}

	@Override
	public String describe() {
		return "bucket " + bucket + " tại " + endpoint
				+ (publicUrl.equals(endpoint) ? "" : " (địa chỉ cho trình duyệt: " + publicUrl + ")");
	}

	public String bucket() {
		return bucket;
	}

	@Override
	public void put(String key, byte[] data, String contentType) {
		put(key, RequestBody.fromBytes(data), contentType);
	}

	@Override
	public void putFile(String key, Path file, String contentType) {
		put(key, RequestBody.fromFile(file), contentType);
	}

	private void put(String key, RequestBody body, String contentType) {
		ObjectStorage.checkKey(key);
		try {
			client.putObject(PutObjectRequest.builder().bucket(bucket).key(key)
					.contentType(contentType == null ? "application/octet-stream" : contentType)
					.cacheControl(CACHE_CONTROL).build(), body);
		} catch (SdkException e) {
			throw failed("ghi", key, e);
		}
	}

	@Override
	public Optional<byte[]> read(String key) {
		ObjectStorage.checkKey(key);
		try {
			return Optional.of(client.getObjectAsBytes(request -> request.bucket(bucket).key(key)).asByteArray());
		} catch (NoSuchKeyException e) {
			return Optional.empty();
		} catch (SdkException e) {
			throw failed("đọc", key, e);
		}
	}

	@Override
	public OptionalLong size(String key) {
		ObjectStorage.checkKey(key);
		try {
			return OptionalLong.of(client.headObject(request -> request.bucket(bucket).key(key)).contentLength());
		} catch (NoSuchKeyException e) {
			return OptionalLong.empty();
		} catch (S3Exception e) {
			if (e.statusCode() == 404) {
				return OptionalLong.empty();
			}
			throw failed("đọc", key, e);
		} catch (SdkException e) {
			throw failed("đọc", key, e);
		}
	}

	@Override
	public InputStream open(String key) throws IOException {
		ObjectStorage.checkKey(key);
		try {
			return client.getObject(request -> request.bucket(bucket).key(key));
		} catch (NoSuchKeyException e) {
			throw new NoSuchFileException(key);
		} catch (SdkException e) {
			throw new IOException("Không đọc được file " + key + " trên S3: " + e.getMessage(), e);
		}
	}

	@Override
	public void delete(String key) {
		ObjectStorage.checkKey(key);
		try {
			client.deleteObject(request -> request.bucket(bucket).key(key));
		} catch (SdkException e) {
			log.warn("Không xoá được file {} trên S3 (file mồ côi, có thể xoá tay): {}", key, e.toString());
		}
	}

	@Override
	public void deleteTree(String prefix) {
		String folder = ObjectStorage.checkKey(prefix) + "/";
		try {
			for (S3Object object : client.listObjectsV2Paginator(request -> request.bucket(bucket).prefix(folder))
					.contents()) {
				client.deleteObject(request -> request.bucket(bucket).key(object.key()));
			}
		} catch (SdkException e) {
			log.warn("Không xoá hết được {} trên S3 (file mồ côi, có thể xoá tay): {}", folder, e.toString());
		}
	}

	/** Khoá hiện có dưới {@code prefix/} (để kiểm tra, dọn). */
	public List<String> keys(String prefix) {
		String folder = ObjectStorage.checkKey(prefix) + "/";
		try {
			return client.listObjectsV2Paginator(request -> request.bucket(bucket).prefix(folder)).contents().stream()
					.map(S3Object::key).toList();
		} catch (SdkException e) {
			throw failed("liệt kê", folder, e);
		}
	}

	@Override
	public Optional<URI> presignedGetUrl(String key, Duration ttl) {
		ObjectStorage.checkKey(key);
		try {
			return Optional.of(presigner.presignGetObject(
					presign -> presign.signatureDuration(ttl).getObjectRequest(get -> get.bucket(bucket).key(key)))
					.url().toURI());
		} catch (URISyntaxException e) {
			throw new IllegalStateException("Địa chỉ tạm của " + key + " không hợp lệ", e);
		}
	}

	@Override
	public void close() {
		presigner.close();
		client.close();
	}

	private StorageException failed(String action, String key, SdkException e) {
		return new StorageException("Không " + action + " được file " + key + " trên S3 (" + describe() + "): "
				+ e.getMessage(), e);
	}

	private static URI httpUri(String variable, String text) {
		try {
			URI uri = new URI(text.strip());
			if (uri.getHost() == null || !("http".equalsIgnoreCase(uri.getScheme())
					|| "https".equalsIgnoreCase(uri.getScheme())) || uri.getUserInfo() != null
					|| uri.getQuery() != null || uri.getFragment() != null) {
				throw new URISyntaxException(text, "phải có dạng http(s)://tên-máy[:cổng]");
			}
			return uri;
		} catch (URISyntaxException e) {
			throw new IllegalStateException(variable + " không phải địa chỉ hợp lệ (ví dụ https://s3.example.vn): "
					+ text.strip());
		}
	}

	private static boolean isBlank(String value) {
		return value == null || value.isBlank();
	}
}
