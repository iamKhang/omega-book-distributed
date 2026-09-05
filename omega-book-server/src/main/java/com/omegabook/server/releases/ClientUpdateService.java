package com.omegabook.server.releases;

import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.release.ClientUpdateInfoDto;
import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.ClientRelease;
import com.omegabook.server.domain.ClientUpdatePolicy;
import com.omegabook.server.repository.ClientReleaseRepository;
import com.omegabook.server.repository.ClientUpdatePolicyRepository;

/**
 * Phần công khai của việc phát bản máy quầy: bản mới nhất đã phát hành của một nền tảng, file để tải, và kiểm tra
 * phiên bản tối thiểu khi đăng nhập.
 * <p>
 * Quy tắc đăng nhập (docs/phan-quyen.md mục 15):
 * <ul>
 * <li>Bản JavaFX ({@code X-Omega-Client-App: fx}): nền tảng chưa đặt phiên bản tối thiểu thì luôn được; có thì phiên
 * bản phải lớn hơn hoặc bằng. Bản {@code dev} được khi {@code omega.client-updates.allow-dev-clients=true}.</li>
 * <li>Bản Swing ({@code swing}): không xét (không phát qua máy chủ, giữ tới khi bỏ hẳn bản Swing).</li>
 * <li>Máy không gửi thông tin (bản JavaFX trước khi có trình cập nhật, công cụ khác): bị từ chối khi đã đặt phiên bản
 * tối thiểu cho bất kì nền tảng nào, để máy chép jar cũ biết phải cài bộ cài mới.</li>
 * </ul>
 */
@Service
public class ClientUpdateService {

	private final ClientReleaseRepository releases;
	private final ClientUpdatePolicyRepository policies;
	private final boolean allowDevClients;

	public ClientUpdateService(ClientReleaseRepository releases, ClientUpdatePolicyRepository policies,
			OmegaProperties properties) {
		this.releases = releases;
		this.policies = policies;
		this.allowDevClients = properties.clientUpdates().allowDevClients();
	}

	public boolean allowDevClients() {
		return allowDevClients;
	}

	static ReleasePlatform platform(String id) {
		return ReleasePlatform.fromId(id).orElseThrow(() -> new ApiException(ApiErrorCode.NOT_FOUND,
				"Không có nền tảng \"" + id + "\" (win, mac, mac-aarch64, linux, linux-aarch64)"));
	}

	/** Bản đã phát hành có phiên bản lớn nhất của nền tảng. */
	Optional<ClientRelease> latestPublished(ReleasePlatform platform) {
		return releases.findByPlatformAndStatus(platform.id(), ClientReleaseStatus.PUBLISHED).stream()
				.max(Comparator.comparing(r -> ClientVersion.parse(r.getVersion())));
	}

	@Transactional(readOnly = true)
	public ClientUpdateInfoDto info(String platformId) {
		ReleasePlatform platform = platform(platformId);
		ClientRelease latest = latestPublished(platform).orElse(null);
		String minimum = policies.findById(platform.id()).map(ClientUpdatePolicy::getMinimumVersion).orElse(null);
		return new ClientUpdateInfoDto(platform.id(), latest == null ? null : latest.getVersion(),
				latest == null ? null : latest.getPublishedAt(), latest == null ? null : latest.getNotes(), minimum);
	}

	/** Số phiên bản mới nhất, {@code null} nếu chưa có bản nào. */
	@Transactional(readOnly = true)
	public String latestVersion(String platformId) {
		return latestPublished(platform(platformId)).map(ClientRelease::getVersion).orElse(null);
	}

	/** Bản đã phát hành đúng phiên bản (chữ như lúc tải lên), không thì 404. */
	@Transactional(readOnly = true)
	public ClientRelease published(String platformId, String version) {
		ReleasePlatform platform = platform(platformId);
		return releases.findByPlatformAndVersion(platform.id(), version == null ? "" : version)
				.filter(r -> r.getStatus() == ClientReleaseStatus.PUBLISHED)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CLIENT_RELEASE_NOT_FOUND,
						"Không có bản phát hành " + version + " cho " + platform.displayName()));
	}

	/** File của bản đã phát hành, chỉ khi đường dẫn có đúng trong bản kê đã ký. */
	public ReleaseManifest.ReleaseFile publishedFile(ClientRelease release, String path) {
		ReleaseManifest manifest = ReleaseManifest.parse(release.getManifest());
		ReleaseManifest.ReleaseFile file = manifest.file(path);
		if (file == null) {
			throw new ApiException(ApiErrorCode.NOT_FOUND, "Bản phát hành không có file này");
		}
		return file;
	}

	// ---------------------------------------------------------------- đăng nhập

	/**
	 * Từ chối đăng nhập ({@code CLIENT_UPDATE_REQUIRED}) khi máy quầy cũ hơn phiên bản tối thiểu. Gọi sau khi đã xác
	 * thực mật khẩu.
	 */
	public void checkLogin(ClientIdentity client) {
		// Swing: bản cũ không tự cập nhật. Web: luôn là bản do chính máy chủ (nginx) phục vụ, nạp lại trang là mới.
		if (client.isSwing() || client.isWeb()) {
			return;
		}
		if (!client.isFx()) {
			List<ClientUpdatePolicy> limited = policies.findAll().stream()
					.filter(p -> p.getMinimumVersion() != null).toList();
			if (!limited.isEmpty()) {
				String required = limited.stream().map(ClientUpdatePolicy::getMinimumVersion)
						.max(Comparator.comparing(ClientVersion::parse)).orElse(null);
				throw required(required, null, "Ứng dụng máy quầy này quá cũ, không tự cập nhật được. Hãy cài bộ cài "
						+ "Omega Book mới (phiên bản " + required + " trở lên) rồi đăng nhập lại");
			}
			return;
		}
		if (client.platform() == null) {
			return;
		}
		String minimumText = policies.findById(client.platform().id()).map(ClientUpdatePolicy::getMinimumVersion)
				.orElse(null);
		if (minimumText == null) {
			return;
		}
		ClientVersion minimum = ClientVersion.parse(minimumText);
		ClientVersion version = client.parsedVersion();
		String latest = latestPublished(client.platform()).map(ClientRelease::getVersion).orElse(null);
		if (version != null && version.isDev()) {
			if (!allowDevClients) {
				throw required(minimumText, latest, "Máy chủ không cho bản phát triển (dev) đăng nhập khi đã đặt phiên "
						+ "bản tối thiểu " + minimumText + ". Hãy dùng bản đã phát hành, hoặc bật "
						+ "omega.client-updates.allow-dev-clients trên máy chủ thử nghiệm");
			}
			return;
		}
		if (version == null || version.isOlderThan(minimum)) {
			throw required(minimumText, latest, "Phiên bản máy quầy " + (version == null ? "không rõ" : version)
					+ " đã cũ: cần phiên bản " + minimumText + " trở lên. Hãy cập nhật rồi đăng nhập lại");
		}
	}

	private static ApiException required(String required, String latest, String message) {
		Map<String, String> errors = new LinkedHashMap<>();
		errors.put("requiredVersion", required);
		if (latest != null) {
			errors.put("latestVersion", latest);
		}
		return new ApiException(ApiErrorCode.CLIENT_UPDATE_REQUIRED, message, Map.of("errors", errors));
	}
}
