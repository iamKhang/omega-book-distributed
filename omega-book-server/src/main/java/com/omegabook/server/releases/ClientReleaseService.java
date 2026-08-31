package com.omegabook.server.releases;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.release.ClientPlatformPolicyDto;
import com.omegabook.common.dto.release.ClientReleaseAuditDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.ClientReleaseDto;
import com.omegabook.common.dto.release.ClientReleaseFileDto;
import com.omegabook.common.dto.release.ClientReleaseOverviewDto;
import com.omegabook.common.dto.release.ClientUsageDto;
import com.omegabook.common.enums.ClientReleaseAuditAction;
import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseBundle;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.ClientRelease;
import com.omegabook.server.domain.ClientReleaseAudit;
import com.omegabook.server.domain.ClientUpdatePolicy;
import com.omegabook.server.repository.ClientReleaseAuditRepository;
import com.omegabook.server.repository.ClientReleaseRepository;
import com.omegabook.server.repository.ClientUpdatePolicyRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;

/**
 * Quản trị phiên bản máy quầy (quyền {@code CLIENT_RELEASE_MANAGE}): tải gói lên (kiểm tra bản kê, SHA-256 từng file,
 * chữ ký nếu máy chủ có khoá công khai), phát hành, thu hồi, xoá bản nháp, phiên bản tối thiểu theo nền tảng, số máy
 * đang đăng nhập theo phiên bản, nhật ký.
 * <p>
 * Mọi thay đổi của một nền tảng khoá dòng {@code ClientUpdatePolicy} của nền tảng đó trước, nên phát hành, thu hồi,
 * đổi phiên bản tối thiểu, tải lên cùng phiên bản không bao giờ chạy chen nhau.
 */
@Service
public class ClientReleaseService {

	private static final Logger log = LoggerFactory.getLogger(ClientReleaseService.class);

	private final ClientReleaseRepository releases;
	private final ClientUpdatePolicyRepository policies;
	private final ClientReleaseAuditRepository audits;
	private final EmployeeRepository employees;
	private final ShiftRepository shifts;
	private final ClientReleaseFiles files;
	private final ClientReleaseSigning signing;
	private final ClientUpdateService updates;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final long maxBundleBytes;
	private final java.time.Duration sessionTtl;

	public ClientReleaseService(ClientReleaseRepository releases, ClientUpdatePolicyRepository policies,
			ClientReleaseAuditRepository audits, EmployeeRepository employees, ShiftRepository shifts,
			ClientReleaseFiles files, ClientReleaseSigning signing, ClientUpdateService updates,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock, OmegaProperties properties) {
		this.releases = releases;
		this.policies = policies;
		this.audits = audits;
		this.employees = employees;
		this.shifts = shifts;
		this.files = files;
		this.signing = signing;
		this.updates = updates;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.maxBundleBytes = properties.clientUpdates().maxBundleSize().toBytes();
		this.sessionTtl = properties.security().jwt().ttl();
	}

	// ---------------------------------------------------------------- xem

	@Transactional(readOnly = true)
	public List<ClientReleaseDto> list(String platformId) {
		List<ClientRelease> rows = platformId == null || platformId.isBlank() ? releases.findAll()
				: releases.findByPlatform(ClientUpdateService.platform(platformId).id());
		Map<String, String> names = names(rows.stream()
				.flatMap(r -> java.util.stream.Stream.of(r.getUploadedBy(), r.getPublishedBy(), r.getWithdrawnBy()))
				.toList());
		return rows.stream().sorted(Comparator.comparing(ClientRelease::getPlatform)
				.thenComparing((ClientRelease r) -> ClientVersion.parse(r.getVersion()), Comparator.reverseOrder()))
				.map(r -> toDto(r, names)).toList();
	}

	@Transactional(readOnly = true)
	public ClientReleaseDetailDto get(long id) {
		return detail(find(id));
	}

	private ClientRelease find(long id) {
		return releases.findById(id).orElseThrow(ClientReleaseService::notFound);
	}

	private static ApiException notFound() {
		return new ApiException(ApiErrorCode.CLIENT_RELEASE_NOT_FOUND);
	}

	@Transactional(readOnly = true)
	public ClientReleaseOverviewDto overview() {
		Map<String, ClientUpdatePolicy> rows = new HashMap<>();
		policies.findAll().forEach(p -> rows.put(p.getPlatform(), p));
		Map<String, String> names = names(rows.values().stream().map(ClientUpdatePolicy::getUpdatedBy).toList());
		List<ClientPlatformPolicyDto> platforms = new ArrayList<>();
		for (ReleasePlatform platform : ReleasePlatform.values()) {
			ClientUpdatePolicy policy = rows.get(platform.id());
			String latest = updates.latestPublished(platform).map(ClientRelease::getVersion).orElse(null);
			platforms.add(new ClientPlatformPolicyDto(platform.id(), platform.displayName(),
					policy == null ? null : policy.getMinimumVersion(), latest,
					policy == null ? null : policy.getUpdatedAt(),
					policy == null ? null : names.get(policy.getUpdatedBy())));
		}
		return new ClientReleaseOverviewDto(signing.fingerprint(), updates.allowDevClients(), maxBundleBytes,
				platforms);
	}

	/** Số máy đang đăng nhập (phiên còn mở, chưa quá hạn token) theo ứng dụng, nền tảng, phiên bản. */
	@Transactional(readOnly = true)
	public List<ClientUsageDto> usage() {
		LocalDateTime since = LocalDateTime.now(clock).minus(sessionTtl);
		return shifts.countOpenByClient(since).stream()
				.map(row -> new ClientUsageDto((String) row[0], (String) row[1], (String) row[2],
						((Number) row[3]).longValue(), (LocalDateTime) row[4]))
				.sorted(Comparator.comparing(ClientUsageDto::openSessions).reversed()).toList();
	}

	@Transactional(readOnly = true)
	public PageResponse<ClientReleaseAuditDto> history(int page, int size) {
		var result = audits.findAll(Paging.of(page, size,
				Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "id"))));
		Map<String, String> names = names(result.getContent().stream().map(ClientReleaseAudit::getActorId).toList());
		return Paging.toResponse(result, rows -> rows.stream().map(a -> new ClientReleaseAuditDto(a.getId(),
				a.getCreatedAt(), a.getActorId(), names.get(a.getActorId()), a.getPlatform(), a.getVersion(),
				a.getAction(), a.getDetail())).toList());
	}

	// ---------------------------------------------------------------- tải lên

	/**
	 * Nhận gói phát hành (zip do lệnh {@code release-bundle} tạo), kiểm tra rồi lưu thành bản nháp. Gói sai thì không
	 * ghi gì.
	 */
	public ClientReleaseDetailDto upload(CurrentEmployee current, MultipartFile upload) {
		if (upload == null || upload.isEmpty()) {
			throw invalid("Chưa chọn file hoặc file rỗng");
		}
		if (upload.getSize() > maxBundleBytes) {
			throw tooLarge();
		}
		Path work;
		try {
			work = files.newIncoming();
		} catch (IOException e) {
			throw new UncheckedIOException("Không tạo được thư mục tạm cho gói phát hành", e);
		}
		try {
			Path zip = work.resolve("bundle.zip");
			copy(upload, zip);
			Path extracted = work.resolve("release");
			ReleaseBundle.Extracted bundle;
			try {
				bundle = ReleaseBundle.extract(zip, extracted, signing.publicKey(), maxBundleBytes);
			} catch (IllegalArgumentException e) {
				throw invalid(e.getMessage());
			}
			Files.deleteIfExists(zip);
			ReleaseManifest manifest = bundle.manifest();
			String signature = new String(bundle.signature(), StandardCharsets.US_ASCII).strip();
			if (signature.length() > 200) {
				throw invalid("Chữ ký không hợp lệ");
			}
			return transactionRetry.execute(() -> save(current, manifest, bundle, signature, extracted));
		} catch (IOException e) {
			throw new UncheckedIOException("Không đọc được gói phát hành đã tải lên", e);
		} finally {
			ClientReleaseFiles.deleteTree(work);
		}
	}

	private ClientReleaseDetailDto save(CurrentEmployee current, ReleaseManifest manifest,
			ReleaseBundle.Extracted bundle, String signature, Path extracted) {
		ReleasePlatform platform = manifest.platform();
		lockPlatform(platform);
		if (releases.findByPlatform(platform.id()).stream()
				.anyMatch(r -> ClientVersion.parse(r.getVersion()).sameAs(manifest.version()))) {
			throw new ApiException(ApiErrorCode.CLIENT_RELEASE_EXISTS, "Đã có phiên bản " + manifest.version()
					+ " cho " + platform.displayName() + ". Mỗi phiên bản chỉ tải lên một lần; hãy tăng số phiên bản",
					Map.of("version", manifest.version().toString(), "platform", platform.id()));
		}
		Path target = files.versionDir(platform, manifest.version());
		try {
			// Thư mục còn sót (máy chủ dừng giữa lúc tải lên, hoặc bản nháp đã xoá nhưng chưa dọn được): không có
			// dòng nào trỏ tới vì đang giữ khoá của nền tảng.
			ClientReleaseFiles.deleteTree(target);
			ClientReleaseFiles.move(extracted, target);
		} catch (IOException e) {
			throw new UncheckedIOException("Không lưu được file của bản phát hành", e);
		}
		TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
			@Override
			public void afterCompletion(int status) {
				if (status != STATUS_COMMITTED) {
					// Trả thư mục về chỗ cũ để lần chạy lại (TransactionRetry) dùng tiếp; không được thì xoá.
					try {
						ClientReleaseFiles.move(target, extracted);
					} catch (IOException e) {
						ClientReleaseFiles.deleteTree(target);
					}
				}
			}
		});
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDateTime builtAt = LocalDateTime.ofInstant(manifest.builtAt(), clock.getZone());
		ClientRelease release = new ClientRelease(platform.id(), manifest.version().toString(),
				manifest.notes().isEmpty() ? null : manifest.notes(), builtAt, manifest.files().size(),
				manifest.totalBytes(), bundle.manifestBytes(), signature, bundle.signatureState(), manifest.isRollback(),
				current.employeeId(), now);
		entityManager.persist(release);
		audit(current, platform, manifest.version().toString(), ClientReleaseAuditAction.UPLOADED,
				manifest.files().size() + " file, " + megabytes(manifest.totalBytes()) + ", chữ ký "
						+ (bundle.signatureState() == ReleaseBundle.SignatureState.VERIFIED
								? "đúng (" + signing.fingerprint() + ")" : "chưa kiểm tra")
						+ (manifest.isRollback() ? ", bản lùi cho " + manifest.rollbackFrom() : ""));
		entityManager.flush();
		log.info("Tải lên bản máy quầy {} {} ({} file)", platform.id(), manifest.version(), manifest.files().size());
		return detail(release);
	}

	private void copy(MultipartFile upload, Path target) throws IOException {
		try (InputStream in = upload.getInputStream(); OutputStream out = Files.newOutputStream(target)) {
			byte[] buffer = new byte[64 * 1024];
			long total = 0;
			int n;
			while ((n = in.read(buffer)) > 0) {
				total += n;
				if (total > maxBundleBytes) {
					throw tooLarge();
				}
				out.write(buffer, 0, n);
			}
		}
	}

	private ApiException tooLarge() {
		return new ApiException(ApiErrorCode.FILE_TOO_LARGE, "Gói phát hành vượt quá dung lượng cho phép (tối đa "
				+ maxBundleBytes / (1024 * 1024) + " MB)", Map.of("maxBytes", maxBundleBytes));
	}

	private static ApiException invalid(String message) {
		return new ApiException(ApiErrorCode.CLIENT_RELEASE_INVALID, message);
	}

	// ---------------------------------------------------------------- phát hành, thu hồi, xoá

	/**
	 * Phát hành bản nháp (hoặc phát hành lại bản đã thu hồi). Kiểm tra lại file trên đĩa (kích thước, SHA-256) và chữ
	 * ký (nếu có khoá) trước khi cho máy quầy thấy. Phiên bản phải mới hơn mọi bản đang phát hành của nền tảng, trừ bản
	 * lùi đã ký ({@code rollback-from}).
	 */
	public ClientReleaseDetailDto publish(CurrentEmployee current, long id) {
		return transactionRetry.execute(() -> {
			ClientRelease release = lockRelease(id);
			if (release.getStatus() == ClientReleaseStatus.PUBLISHED) {
				throw notEditable("Phiên bản " + release.getVersion() + " đã được phát hành rồi");
			}
			ReleasePlatform platform = ClientUpdateService.platform(release.getPlatform());
			ReleaseManifest manifest = ReleaseManifest.parse(release.getManifest());
			verifyStored(release, manifest, platform);
			ClientVersion version = manifest.version();
			Optional<ClientRelease> latest = updates.latestPublished(platform);
			if (latest.isPresent() && !version.isNewerThan(ClientVersion.parse(latest.get().getVersion()))
					&& !manifest.isRollback()) {
				throw notEditable("Phiên bản " + version + " không mới hơn bản đang phát hành "
						+ latest.get().getVersion() + ": máy quầy đã cài bản mới hơn sẽ không lùi về. Hãy phát hành "
						+ "phiên bản số lớn hơn, hoặc ký bản lùi có rollback-from");
			}
			release.publish(current.employeeId(), LocalDateTime.now(clock));
			audit(current, platform, release.getVersion(), ClientReleaseAuditAction.PUBLISHED,
					latest.map(l -> "Thay cho bản " + l.getVersion()).orElse("Bản đầu tiên của " + platform.displayName())
							+ (manifest.isRollback() ? " (bản lùi cho " + manifest.rollbackFrom() + ")" : ""));
			entityManager.flush();
			log.info("Phát hành bản máy quầy {} {}", platform.id(), version);
			return detail(release);
		});
	}

	public ClientReleaseDetailDto withdraw(CurrentEmployee current, long id, String reason) {
		return transactionRetry.execute(() -> {
			ClientRelease release = lockRelease(id);
			if (release.getStatus() != ClientReleaseStatus.PUBLISHED) {
				throw notEditable("Chỉ thu hồi được bản đang phát hành");
			}
			ReleasePlatform platform = ClientUpdateService.platform(release.getPlatform());
			ClientUpdatePolicy policy = policies.findById(platform.id()).orElse(null);
			if (policy != null && policy.getMinimumVersion() != null) {
				ClientVersion minimum = ClientVersion.parse(policy.getMinimumVersion());
				Optional<ClientVersion> remaining = releases
						.findByPlatformAndStatus(platform.id(), ClientReleaseStatus.PUBLISHED).stream()
						.filter(r -> !r.getId().equals(release.getId())).map(r -> ClientVersion.parse(r.getVersion()))
						.max(Comparator.naturalOrder());
				if (remaining.isEmpty() || remaining.get().isOlderThan(minimum)) {
					throw notEditable("Thu hồi bản này thì không còn bản nào đạt phiên bản tối thiểu " + minimum
							+ " cho " + platform.displayName() + ": máy quầy sẽ không đăng nhập được. Hãy hạ hoặc bỏ "
							+ "phiên bản tối thiểu trước");
				}
			}
			String text = reason == null ? "" : reason.strip();
			release.withdraw(current.employeeId(), LocalDateTime.now(clock), text);
			audit(current, platform, release.getVersion(), ClientReleaseAuditAction.WITHDRAWN, "Lí do: " + text);
			entityManager.flush();
			return detail(release);
		});
	}

	/** Xoá bản nháp (cả file). Bản đã phát hành một lần thì không xoá được (máy quầy có thể đã cài). */
	public void delete(CurrentEmployee current, long id) {
		transactionRetry.execute(() -> {
			ClientRelease release = lockRelease(id);
			if (release.getStatus() != ClientReleaseStatus.DRAFT || release.getPublishedAt() != null) {
				throw notEditable("Chỉ xoá được bản nháp chưa từng phát hành");
			}
			ReleasePlatform platform = ClientUpdateService.platform(release.getPlatform());
			Path dir = files.versionDir(platform, ClientVersion.parse(release.getVersion()));
			releases.delete(release);
			audit(current, platform, release.getVersion(), ClientReleaseAuditAction.DELETED, "Xoá bản nháp");
			entityManager.flush();
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCommit() {
					ClientReleaseFiles.deleteTree(dir);
				}
			});
			return null;
		});
	}

	/**
	 * Đặt phiên bản tối thiểu được đăng nhập của một nền tảng ({@code null} hoặc trống: bỏ giới hạn). Phải có bản đã phát
	 * hành đạt phiên bản đó, để máy cũ còn đường cập nhật.
	 */
	public ClientPlatformPolicyDto setMinimum(CurrentEmployee current, String platformId, String minimumText) {
		ReleasePlatform platform = ClientUpdateService.platform(platformId);
		return transactionRetry.execute(() -> {
			ClientUpdatePolicy policy = lockPlatform(platform);
			String value = minimumText == null || minimumText.isBlank() ? null : minimumText.strip();
			ClientVersion minimum = null;
			if (value != null) {
				minimum = ClientVersion.tryParse(value);
				if (minimum == null || minimum.isDev()) {
					throw FieldErrors.invalid("minimumVersion", "Phiên bản tối thiểu phải có dạng số.số[.số], ví dụ 2.1.0");
				}
				value = minimum.toString();
			}
			String latest = updates.latestPublished(platform).map(ClientRelease::getVersion).orElse(null);
			if (minimum != null && (latest == null || minimum.isNewerThan(ClientVersion.parse(latest)))) {
				throw FieldErrors.invalid("minimumVersion", latest == null
						? "Chưa có bản nào được phát hành cho " + platform.displayName()
								+ ": phát hành trước rồi mới đặt phiên bản tối thiểu"
						: "Phiên bản tối thiểu không được cao hơn bản mới nhất đã phát hành (" + latest + ")");
			}
			String old = policy.getMinimumVersion();
			if (!Objects.equals(old, value)) {
				policy.setMinimum(value, current.employeeId(), LocalDateTime.now(clock));
				audit(current, platform, value, ClientReleaseAuditAction.MINIMUM_CHANGED,
						(old == null ? "không giới hạn" : old) + " → " + (value == null ? "không giới hạn" : value));
			}
			entityManager.flush();
			Map<String, String> names = names(java.util.Arrays.asList(policy.getUpdatedBy()));
			return new ClientPlatformPolicyDto(platform.id(), platform.displayName(), policy.getMinimumVersion(), latest,
					policy.getUpdatedAt(), names.get(policy.getUpdatedBy()));
		});
	}

	// ---------------------------------------------------------------- phần chung

	private ClientUpdatePolicy lockPlatform(ReleasePlatform platform) {
		return policies.findForUpdate(platform.id()).orElseGet(() -> {
			ClientUpdatePolicy created = new ClientUpdatePolicy(platform.id());
			entityManager.persist(created);
			entityManager.flush();
			return created;
		});
	}

	/** Khoá nền tảng rồi khoá dòng của bản phát hành (cùng thứ tự ở mọi thao tác, tránh deadlock). */
	private ClientRelease lockRelease(long id) {
		ClientRelease unlocked = find(id);
		lockPlatform(ClientUpdateService.platform(unlocked.getPlatform()));
		entityManager.refresh(unlocked);
		return releases.findForUpdate(id).orElseThrow(ClientReleaseService::notFound);
	}

	/** File trên đĩa còn đúng như lúc tải lên, chữ ký đúng với khoá đang cấu hình (bắt buộc có khoá). */
	private void verifyStored(ClientRelease release, ReleaseManifest manifest, ReleasePlatform platform) {
		if (signing.publicKey() == null) {
			// Phát hành mà không kiểm tra chữ ký thì máy quầy có thể nhận thông báo cập nhật cho một gói chúng sẽ từ chối
			// (hoặc bị khoá đăng nhập vì phiên bản tối thiểu không cài được).
			throw invalid("Máy chủ chưa cấu hình khoá công khai phát hành (OMEGA_RELEASE_PUBLIC_KEY): chưa phát hành được"
					+ " bản nào. Đặt khoá công khai (file release-public-key.txt) rồi khởi động lại máy chủ.");
		}
		if (!ReleaseSignatures.verify(signing.publicKey(), release.getManifest(), release.getSignature())) {
			throw invalid("Chữ ký của bản " + release.getVersion() + " không đúng với khoá công khai đang cấu hình "
					+ signing.fingerprint());
		}
		Path dir = files.versionDir(platform, manifest.version());
		try {
			if (!java.util.Arrays.equals(Files.readAllBytes(dir.resolve(ReleaseProtocol.MANIFEST_FILE)),
					release.getManifest())) {
				throw invalid("Bản kê trên đĩa khác bản đã lưu: hãy xoá bản nháp và tải gói lên lại");
			}
			for (ReleaseManifest.ReleaseFile file : manifest.files()) {
				Path path = files.file(platform, manifest.version(), file.path());
				if (!Files.isRegularFile(path) || Files.size(path) != file.size()
						|| !ReleaseBundle.sha256(path).equals(file.sha256())) {
					throw invalid("File " + file.path() + " trên máy chủ bị thiếu hoặc đã thay đổi: hãy xoá bản nháp và "
							+ "tải gói lên lại");
				}
			}
		} catch (IOException e) {
			throw invalid("Không đọc được file của bản phát hành trên máy chủ: " + e.getMessage());
		}
	}

	private static ApiException notEditable(String message) {
		return new ApiException(ApiErrorCode.CLIENT_RELEASE_NOT_EDITABLE, message);
	}

	private void audit(CurrentEmployee current, ReleasePlatform platform, String version,
			ClientReleaseAuditAction action, String detail) {
		entityManager.persist(new ClientReleaseAudit(LocalDateTime.now(clock), current.employeeId(), platform.id(),
				version, action, detail));
	}

	private ClientReleaseDetailDto detail(ClientRelease release) {
		Map<String, String> names = names(
				java.util.Arrays.asList(release.getUploadedBy(), release.getPublishedBy(), release.getWithdrawnBy()));
		ReleaseManifest manifest = ReleaseManifest.parse(release.getManifest());
		return new ClientReleaseDetailDto(toDto(release, names), manifest.mainJar(),
				manifest.rollbackFrom().stream().map(ClientVersion::toString).toList(),
				manifest.files().stream().map(f -> new ClientReleaseFileDto(f.path(), f.size(), f.sha256())).toList(),
				release.getSignatureState() == ReleaseBundle.SignatureState.VERIFIED ? signing.fingerprint() : null);
	}

	private static ClientReleaseDto toDto(ClientRelease r, Map<String, String> names) {
		return new ClientReleaseDto(r.getId(), r.getVersion(), r.getPlatform(), r.getStatus(), r.getNotes(),
				r.getBuiltAt(), r.getFileCount(), r.getTotalBytes(), r.getSignatureState(), r.isRollback(),
				names.get(r.getUploadedBy()), r.getUploadedAt(), names.get(r.getPublishedBy()), r.getPublishedAt(),
				names.get(r.getWithdrawnBy()), r.getWithdrawnAt(), r.getWithdrawReason());
	}

	private Map<String, String> names(List<String> ids) {
		Map<String, String> names = new HashMap<>();
		employees.findAllById(ids.stream().filter(Objects::nonNull).collect(Collectors.toSet()))
				.forEach(e -> names.put(e.getEmployeeId(), e.getName()));
		return names;
	}

	static String megabytes(long bytes) {
		return String.format(java.util.Locale.ROOT, "%.1f MB", bytes / (1024.0 * 1024.0));
	}
}
