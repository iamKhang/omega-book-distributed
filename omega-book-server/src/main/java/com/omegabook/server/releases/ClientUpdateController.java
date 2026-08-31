package com.omegabook.server.releases;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.release.ClientUpdateInfoDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePaths;
import com.omegabook.server.access.PublicEndpoint;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.ClientRelease;

/**
 * Endpoint công khai cho trình cập nhật (launcher) và máy quầy: bản mới nhất, bản kê + chữ ký, file của bản đã phát
 * hành. Không cần đăng nhập: file đã được ký bằng khoá của người phát hành, launcher tự kiểm tra; chỉ bản đang phát
 * hành mới tải được, chỉ file có trong bản kê đã ký.
 */
@RestController
public class ClientUpdateController {

	private static final MediaType TEXT = new MediaType("text", "plain", java.nio.charset.StandardCharsets.UTF_8);

	private final ClientUpdateService updates;
	private final ClientReleaseFiles files;

	public ClientUpdateController(ClientUpdateService updates, ClientReleaseFiles files) {
		this.updates = updates;
		this.files = files;
	}

	@PublicEndpoint
	@GetMapping(ApiPaths.CLIENT_UPDATES + "/{platform}")
	public ResponseEntity<ClientUpdateInfoDto> info(@PathVariable String platform) {
		return ResponseEntity.ok().cacheControl(CacheControl.noCache()).body(updates.info(platform));
	}

	/** Phiên bản mới nhất dạng chữ (một dòng); 204 nếu nền tảng chưa có bản nào. */
	@PublicEndpoint
	@GetMapping(ApiPaths.CLIENT_UPDATES + "/{platform}" + ApiPaths.LATEST)
	public ResponseEntity<String> latest(@PathVariable String platform) {
		String version = updates.latestVersion(platform);
		if (version == null) {
			return ResponseEntity.noContent().cacheControl(CacheControl.noCache()).build();
		}
		return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(TEXT).body(version + "\n");
	}

	@PublicEndpoint
	@GetMapping(ApiPaths.CLIENT_UPDATES + "/{platform}/{version}/release.manifest")
	public ResponseEntity<byte[]> manifest(@PathVariable String platform, @PathVariable String version) {
		ClientRelease release = updates.published(platform, version);
		return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(TEXT).body(release.getManifest());
	}

	@PublicEndpoint
	@GetMapping(ApiPaths.CLIENT_UPDATES + "/{platform}/{version}/release.sig")
	public ResponseEntity<String> signature(@PathVariable String platform, @PathVariable String version) {
		ClientRelease release = updates.published(platform, version);
		return ResponseEntity.ok().cacheControl(CacheControl.noCache()).contentType(TEXT)
				.body(release.getSignature() + "\n");
	}

	/** File của bản đã phát hành (hỗ trợ Range để tải tiếp). Chỉ đường dẫn có trong bản kê đã ký. */
	@PublicEndpoint
	@GetMapping(ApiPaths.CLIENT_UPDATES + "/{platform}/{version}/files/{*path}")
	public ResponseEntity<Resource> file(@PathVariable String platform, @PathVariable String version,
			@PathVariable String path) {
		String relative = path.startsWith("/") ? path.substring(1) : path;
		ClientRelease release = updates.published(platform, version);
		ReleaseManifest.ReleaseFile entry = updates.publishedFile(release, relative);
		Path file;
		try {
			ReleasePaths.check(entry.path());
			file = files.file(ClientUpdateService.platform(release.getPlatform()),
					ClientVersion.parse(release.getVersion()), entry.path());
		} catch (IllegalArgumentException e) {
			throw new ApiException(ApiErrorCode.NOT_FOUND);
		}
		if (!Files.isRegularFile(file)) {
			throw new ApiException(ApiErrorCode.NOT_FOUND);
		}
		return ResponseEntity.ok().eTag("\"" + entry.sha256() + "\"")
				.cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
				.contentType(MediaType.APPLICATION_OCTET_STREAM).body(new FileSystemResource(file));
	}
}
