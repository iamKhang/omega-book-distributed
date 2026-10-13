package com.omegabook.server.releases;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.MinimumVersionRequest;
import com.omegabook.common.dto.release.WithdrawReleaseRequest;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseManifest;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.common.release.ReleaseSignatures;
import com.omegabook.server.support.IntegrationTest;

/**
 * Phát hành bản máy quầy: tải gói lên (bản kê, SHA-256, chữ ký), phát hành, thu hồi, phiên bản tối thiểu, endpoint công
 * khai cho launcher, đăng nhập bị chặn khi máy cũ hơn bản tối thiểu. Máy chủ được cấu hình khoá công khai (sinh mới cho
 * mỗi lần chạy test, không có khoá bí mật nào nằm trong mã nguồn).
 */
class ClientReleaseIntegrationTest extends IntegrationTest {

	private static final KeyPair KEYS = ReleaseSignatures.generate();
	private static final KeyPair OTHER_KEYS = ReleaseSignatures.generate();

	@DynamicPropertySource
	static void releaseKey(DynamicPropertyRegistry registry) {
		registry.add("omega.client-updates.public-key", () -> ReleaseSignatures.publicKeyText(KEYS.getPublic()));
	}

	@Autowired
	ClientReleaseFiles files;

	// ---------------------------------------------------------------- gói phát hành giả

	private static Map<String, byte[]> payload(String version) {
		Map<String, byte[]> files = new LinkedHashMap<>();
		files.put("omega-book-client-fx.jar", ("jar " + version).getBytes(StandardCharsets.UTF_8));
		files.put("lib/common.jar", "thư viện chung".getBytes(StandardCharsets.UTF_8));
		return files;
	}

	private static ReleaseManifest manifest(String version, ReleasePlatform platform, Map<String, byte[]> files,
			List<ClientVersion> rollbackFrom) {
		List<ReleaseManifest.ReleaseFile> entries = new ArrayList<>();
		files.forEach((path, bytes) -> entries
				.add(new ReleaseManifest.ReleaseFile(path, bytes.length, ReleaseSignatures.sha256(bytes))));
		entries.sort(java.util.Comparator.comparing(ReleaseManifest.ReleaseFile::path));
		return new ReleaseManifest(ClientVersion.parse(version), platform, Instant.parse("2026-12-01T03:00:00Z"),
				"omega-book-client-fx.jar", 1, rollbackFrom, "Sửa lỗi in hoá đơn\nNhanh hơn", entries);
	}

	private static byte[] zip(byte[] manifest, byte[] signature, Map<String, byte[]> files) throws Exception {
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		try (ZipOutputStream out = new ZipOutputStream(bytes)) {
			out.putNextEntry(new ZipEntry(ReleaseProtocol.MANIFEST_FILE));
			out.write(manifest);
			out.putNextEntry(new ZipEntry(ReleaseProtocol.SIGNATURE_FILE));
			out.write(signature);
			for (var file : files.entrySet()) {
				out.putNextEntry(new ZipEntry("files/" + file.getKey()));
				out.write(file.getValue());
			}
		}
		return bytes.toByteArray();
	}

	private static byte[] bundle(String version, ReleasePlatform platform) throws Exception {
		Map<String, byte[]> files = payload(version);
		byte[] manifest = manifest(version, platform, files, List.of()).toBytes();
		return zip(manifest, ReleaseSignatures.signText(KEYS.getPrivate(), manifest).getBytes(StandardCharsets.US_ASCII),
				files);
	}

	private ResultActions upload(String token, byte[] zip) throws Exception {
		return mvc.perform(multipart(ApiPaths.ADMIN_CLIENT_RELEASES)
				.file(new MockMultipartFile("file", "release.zip", "application/zip", zip))
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private long uploaded(String token, String version, ReleasePlatform platform) throws Exception {
		MvcResult result = upload(token, bundle(version, platform)).andExpect(status().isCreated()).andReturn();
		return read(result, ClientReleaseDetailDto.class).release().releaseId();
	}

	private ResultActions publish(String token, long id) throws Exception {
		return mvc.perform(post(ApiPaths.ADMIN_CLIENT_RELEASES + "/" + id + ApiPaths.PUBLISH)
				.header(HttpHeaders.AUTHORIZATION, "Bearer " + token));
	}

	private long published(String token, String version) throws Exception {
		long id = uploaded(token, version, ReleasePlatform.WIN);
		publish(token, id).andExpect(status().isOk());
		return id;
	}

	private ResultActions loginAs(String employeeId, String app, String version, String platform) throws Exception {
		var request = post(ApiPaths.AUTH_LOGIN).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, true)));
		if (app != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_APP, app);
		}
		if (ReleaseProtocol.APP_WEB.equals(app)) {
			withCsrf(request);
		}
		if (version != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_VERSION, version);
		}
		if (platform != null) {
			request.header(ReleaseProtocol.HEADER_CLIENT_PLATFORM, platform);
		}
		return mvc.perform(request);
	}

	// ---------------------------------------------------------------- tải lên, phát hành, tải về

	@Test
	void uploadPublishAndDownloadWithoutLogin() throws Exception {
		String admin = login(ADMIN);
		MvcResult result = upload(admin, bundle("2.1.0", ReleasePlatform.WIN)).andExpect(status().isCreated())
				.andExpect(jsonPath("$.release.status").value("DRAFT"))
				.andExpect(jsonPath("$.release.signature").value("VERIFIED"))
				.andExpect(jsonPath("$.release.fileCount").value(2))
				.andExpect(jsonPath("$.release.notes").value("Sửa lỗi in hoá đơn\nNhanh hơn"))
				.andExpect(jsonPath("$.files.length()").value(2))
				.andExpect(jsonPath("$.publicKeyFingerprint").value(ReleaseSignatures.fingerprint(KEYS.getPublic())))
				.andReturn();
		long id = read(result, ClientReleaseDetailDto.class).release().releaseId();

		// Bản nháp chưa ai tải được.
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/latest")).andExpect(status().isNoContent());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/release.manifest"))
				.andExpect(jsonPath("$.code").value("CLIENT_RELEASE_NOT_FOUND"));

		publish(admin, id).andExpect(status().isOk()).andExpect(jsonPath("$.release.status").value("PUBLISHED"));

		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/latest")).andExpect(status().isOk())
				.andExpect(content().string("2.1.0\n"));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win")).andExpect(status().isOk())
				.andExpect(jsonPath("$.latestVersion").value("2.1.0"));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/mac/latest")).andExpect(status().isNoContent());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/beos/latest")).andExpect(status().isNotFound());

		byte[] manifest = mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/release.manifest"))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		String signature = mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/release.sig"))
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
		assertThat(ReleaseSignatures.verify(KEYS.getPublic(), manifest, signature)).isTrue();
		assertThat(ReleaseManifest.parse(manifest).version()).isEqualTo(ClientVersion.parse("2.1.0"));

		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/files/lib/common.jar")).andExpect(status().isOk())
				.andExpect(header().string(HttpHeaders.ETAG,
						"\"" + ReleaseSignatures.sha256("thư viện chung".getBytes(StandardCharsets.UTF_8)) + "\""))
				.andExpect(content().bytes("thư viện chung".getBytes(StandardCharsets.UTF_8)));
		// Tải tiếp từ giữa file (Range).
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/files/omega-book-client-fx.jar")
				.header(HttpHeaders.RANGE, "bytes=4-")).andExpect(status().isPartialContent())
				.andExpect(content().string("2.1.0"));
		// Chỉ file có trong bản kê đã ký; không thoát ra ngoài thư mục phiên bản.
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/files/release.manifest")).andExpect(status().isNotFound());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/files/lib/../omega-book-client-fx.jar"))
				.andExpect(status().is4xxClientError());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/2.1.0/files/%2e%2e/%2e%2e/2.1.0/release.sig"))
				.andExpect(status().is4xxClientError());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/..%2F..%2F/files/x")).andExpect(status().is4xxClientError());

		Path stored = files.root().resolve("win").resolve("2.1.0");
		assertThat(stored.resolve("lib/common.jar")).exists();
		assertThat(stored.resolve(ReleaseProtocol.MANIFEST_FILE)).hasBinaryContent(manifest);
		assertThat(files.root().resolve(".incoming")).isEmptyDirectory();

		mvc.perform(get(ApiPaths.CLIENT_RELEASE_HISTORY).header(HttpHeaders.AUTHORIZATION, "Bearer " + admin))
				.andExpect(jsonPath("$.content[0].action").value("PUBLISHED"))
				.andExpect(jsonPath("$.content[1].action").value("UPLOADED"));
	}

	@Test
	void adminEndpointsNeedPermissionPublicOnesDoNot() throws Exception {
		String staff = login(STAFF);
		String manager = login(MANAGER);
		for (String token : List.of(staff, manager)) {
			getWith(token, ApiPaths.ADMIN_CLIENT_RELEASES).andExpect(status().isForbidden());
			getWith(token, ApiPaths.CLIENT_RELEASE_POLICY).andExpect(status().isForbidden());
			getWith(token, ApiPaths.CLIENT_RELEASE_USAGE).andExpect(status().isForbidden());
			upload(token, bundle("1.0.0", ReleasePlatform.WIN)).andExpect(status().isForbidden());
			putJson(token, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest("1.0.0"))
					.andExpect(status().isForbidden());
		}
		mvc.perform(get(ApiPaths.ADMIN_CLIENT_RELEASES)).andExpect(status().isUnauthorized());
		mvc.perform(get(ApiPaths.CLIENT_RELEASE_POLICY)).andExpect(status().isUnauthorized());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/linux")).andExpect(status().isOk());

		// Cấp riêng quyền (toàn chuỗi) cho quản lý thì được.
		jdbc.update("insert into PermissionOverride (employeeID, permission, storeID, isGrant) "
				+ "values (?, 'CLIENT_RELEASE_MANAGE', null, true)", MANAGER);
		accessService.invalidate();
		getWith(login(MANAGER), ApiPaths.ADMIN_CLIENT_RELEASES).andExpect(status().isOk());
	}

	@Test
	void rejectsBadBundles() throws Exception {
		String admin = login(ADMIN);
		Map<String, byte[]> files = payload("3.0.0");
		byte[] manifest = manifest("3.0.0", ReleasePlatform.LINUX, files, List.of()).toBytes();
		byte[] good = ReleaseSignatures.signText(KEYS.getPrivate(), manifest).getBytes(StandardCharsets.US_ASCII);

		// File bị sửa sau khi ký: SHA-256 không khớp.
		Map<String, byte[]> tampered = new LinkedHashMap<>(files);
		tampered.put("lib/common.jar", "thư viện chunG".getBytes(StandardCharsets.UTF_8));
		upload(admin, zip(manifest, good, tampered)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CLIENT_RELEASE_INVALID"));
		// Ký bằng khoá khác, chữ ký hỏng.
		upload(admin, zip(manifest, ReleaseSignatures.signText(OTHER_KEYS.getPrivate(), manifest)
				.getBytes(StandardCharsets.US_ASCII), files)).andExpect(status().isUnprocessableContent());
		upload(admin, zip(manifest, "AAAA\n".getBytes(StandardCharsets.US_ASCII), files))
				.andExpect(status().isUnprocessableContent());
		// File lạ ngoài bản kê, đường dẫn thoát ra ngoài.
		Map<String, byte[]> extra = new LinkedHashMap<>(files);
		extra.put("../../evil.jar", new byte[] { 1 });
		upload(admin, zip(manifest, good, extra)).andExpect(status().isUnprocessableContent());
		// Không phải zip, file rỗng.
		upload(admin, "không phải zip".getBytes(StandardCharsets.UTF_8)).andExpect(status().isUnprocessableContent());
		upload(admin, new byte[0]).andExpect(status().isUnprocessableContent());

		assertThat(jdbc.queryForObject("select count(*) from ClientRelease", Integer.class)).isZero();
		assertThat(this.files.root().resolve("linux").resolve("3.0.0")).doesNotExist();
		assertThat(this.files.root().resolve(".incoming")).isEmptyDirectory();

		// Gói đúng thì nhận; tải lại cùng phiên bản (kể cả viết khác: 3.0) bị từ chối.
		upload(admin, zip(manifest, good, files)).andExpect(status().isCreated());
		upload(admin, zip(manifest, good, files)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CLIENT_RELEASE_EXISTS"));
		Map<String, byte[]> same = payload("3.0");
		byte[] other = manifest("3.0", ReleasePlatform.LINUX, same, List.of()).toBytes();
		upload(admin, zip(other, ReleaseSignatures.signText(KEYS.getPrivate(), other).getBytes(StandardCharsets.US_ASCII),
				same)).andExpect(status().isConflict());
	}

	@Test
	void publishOrderWithdrawAndDelete() throws Exception {
		String admin = login(ADMIN);
		long v1 = published(admin, "1.0.0");
		long v2 = published(admin, "1.1.0");
		// Bản cũ hơn bản đang phát hành không phát hành được (máy đã cài bản mới không lùi về).
		long old = uploaded(admin, "1.0.5", ReleasePlatform.WIN);
		publish(admin, old).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CLIENT_RELEASE_NOT_EDITABLE"));
		publish(admin, v2).andExpect(status().isConflict());
		// Bản nháp xoá được (cả file); bản đã phát hành thì không.
		deleteWith(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "/" + old).andExpect(status().isNoContent());
		assertThat(files.root().resolve("win/1.0.5")).doesNotExist();
		deleteWith(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "/" + v1).andExpect(status().isConflict());

		postJson(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "/" + v2 + ApiPaths.WITHDRAW, new WithdrawReleaseRequest(" "))
				.andExpect(status().isBadRequest());
		postJson(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "/" + v2 + ApiPaths.WITHDRAW,
				new WithdrawReleaseRequest("Lỗi in")).andExpect(status().isOk())
				.andExpect(jsonPath("$.release.status").value("WITHDRAWN"));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/latest")).andExpect(content().string("1.0.0\n"));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/1.1.0/files/lib/common.jar")).andExpect(status().isNotFound());
		// Phát hành lại bản đã thu hồi.
		publish(admin, v2).andExpect(status().isOk());
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/win/latest")).andExpect(content().string("1.1.0\n"));

		// Bản lùi đã ký (rollback-from: 1.1.0) phát hành được dù số nhỏ hơn.
		Map<String, byte[]> payload = payload("1.0.6");
		byte[] manifest = manifest("1.0.6", ReleasePlatform.WIN, payload, List.of(ClientVersion.parse("1.1.0")))
				.toBytes();
		MvcResult result = upload(admin, zip(manifest,
				ReleaseSignatures.signText(KEYS.getPrivate(), manifest).getBytes(StandardCharsets.US_ASCII), payload))
				.andExpect(status().isCreated()).andExpect(jsonPath("$.release.rollback").value(true)).andReturn();
		long rollback = read(result, ClientReleaseDetailDto.class).release().releaseId();
		publish(admin, rollback).andExpect(status().isOk());

		getWith(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "?platform=win").andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(3));
	}

	@Test
	void publishChecksStoredFilesAgain() throws Exception {
		String admin = login(ADMIN);
		long id = uploaded(admin, "4.0.0", ReleasePlatform.MAC_AARCH64);
		Files.writeString(files.root().resolve("mac-aarch64/4.0.0/lib/common.jar"), "sửa trên đĩa");
		publish(admin, id).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("CLIENT_RELEASE_INVALID"));
		mvc.perform(get(ApiPaths.CLIENT_UPDATES + "/mac-aarch64/latest")).andExpect(status().isNoContent());
	}

	@Test
	void concurrentPublishOfSameDraftSucceedsOnce() throws Exception {
		String admin = login(ADMIN);
		long id = uploaded(admin, "5.0.0", ReleasePlatform.WIN);
		ExecutorService pool = Executors.newFixedThreadPool(4);
		try {
			List<Callable<Integer>> tasks = new ArrayList<>();
			for (int i = 0; i < 4; i++) {
				tasks.add(() -> publish(admin, id).andReturn().getResponse().getStatus());
			}
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> future : pool.invokeAll(tasks)) {
				statuses.add(future.get());
			}
			assertThat(statuses).containsOnlyOnce(200).containsOnly(200, 409);
		} finally {
			pool.shutdownNow();
		}
		assertThat(jdbc.queryForObject("select count(*) from ClientReleaseAudit where action = 'PUBLISHED'",
				Integer.class)).isEqualTo(1);
	}

	// ---------------------------------------------------------------- phiên bản tối thiểu, đăng nhập

	@Test
	void minimumVersionBlocksOldClientsAtLogin() throws Exception {
		String admin = login(ADMIN);
		putJson(admin, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest("1.0.0"))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.minimumVersion").exists());
		published(admin, "1.0.0");
		long v2 = published(admin, "1.2.0");
		putJson(admin, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest("1.3"))
				.andExpect(status().isBadRequest());
		putJson(admin, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest("abc"))
				.andExpect(status().isBadRequest());
		putJson(admin, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest("1.2"))
				.andExpect(status().isOk()).andExpect(jsonPath("$.minimumVersion").value("1.2"))
				.andExpect(jsonPath("$.latestVersion").value("1.2.0"));

		loginAs(STAFF, "fx", "1.0.0", "win").andExpect(status().is(426))
				.andExpect(jsonPath("$.code").value("CLIENT_UPDATE_REQUIRED"))
				.andExpect(jsonPath("$.errors.requiredVersion").value("1.2"))
				.andExpect(jsonPath("$.errors.latestVersion").value("1.2.0"));
		// Bản dev chỉ được khi máy chủ bật allow-dev-clients; máy không gửi header cũng bị chặn.
		loginAs(STAFF, "fx", "dev", "win").andExpect(status().is(426));
		loginAs(STAFF, null, null, null).andExpect(status().is(426));
		// Sai mật khẩu vẫn báo sai mật khẩu (không lộ chính sách cho người lạ).
		mvc.perform(post(ApiPaths.AUTH_LOGIN).contentType(MediaType.APPLICATION_JSON)
				.header(ReleaseProtocol.HEADER_CLIENT_APP, "fx").header(ReleaseProtocol.HEADER_CLIENT_VERSION, "1.0.0")
				.header(ReleaseProtocol.HEADER_CLIENT_PLATFORM, "win")
				.content(json.writeValueAsString(new LoginRequest(STAFF, "sai-mat-khau", true))))
				.andExpect(status().isUnauthorized());
		// Nền tảng khác chưa đặt tối thiểu; Swing không bị kiểm tra.
		loginAs(STAFF, "fx", "1.0.0", "mac").andExpect(status().isOk());
		loginAs(STAFF, "swing", null, null).andExpect(status().isOk());
		// Bản web không cài trên máy, luôn là bản nginx đang phục vụ: không bị chặn theo phiên bản tối thiểu.
		loginAs(STAFF, "web", "0.1.0", null).andExpect(status().isOk());
		assertThat(row("select clientApp, clientVersion from Shift where accountID = ? and endedAt is null", STAFF))
				.containsEntry("clientapp", "web").containsEntry("clientversion", "0.1.0");
		loginAs(STAFF, "fx", "1.2.0", "win").andExpect(status().isOk());

		Map<String, Object> shift = row("select clientApp, clientVersion, clientPlatform from Shift "
				+ "where accountID = ? and endedAt is null", STAFF);
		assertThat(shift).containsEntry("clientapp", "fx").containsEntry("clientversion", "1.2.0")
				.containsEntry("clientplatform", "win");
		getWith(admin, ApiPaths.CLIENT_RELEASE_USAGE).andExpect(status().isOk())
				.andExpect(jsonPath("$[?(@.version == '1.2.0' && @.platform == 'win')].openSessions").value(1));
		getWith(admin, ApiPaths.LOGIN_SESSIONS + "?employeeId=" + STAFF).andExpect(status().isOk())
				.andExpect(jsonPath("$.content[0].clientVersion").value("1.2.0"));

		// Không thu hồi được bản duy nhất đạt tối thiểu.
		postJson(admin, ApiPaths.ADMIN_CLIENT_RELEASES + "/" + v2 + ApiPaths.WITHDRAW,
				new WithdrawReleaseRequest("Lỗi")).andExpect(status().isConflict());
		// Bỏ giới hạn thì máy cũ đăng nhập lại được.
		putJson(admin, ApiPaths.CLIENT_RELEASE_MINIMUM + "/win", new MinimumVersionRequest(null))
				.andExpect(status().isOk()).andExpect(jsonPath("$.minimumVersion").doesNotExist());
		loginAs(STAFF, "fx", "1.0.0", "win").andExpect(status().isOk());
		getWith(admin, ApiPaths.CLIENT_RELEASE_POLICY).andExpect(status().isOk())
				.andExpect(jsonPath("$.allowDevClients").value(false))
				.andExpect(jsonPath("$.publicKeyFingerprint").value(ReleaseSignatures.fingerprint(KEYS.getPublic())))
				.andExpect(jsonPath("$.platforms.length()").value(ReleasePlatform.values().length));
	}
}
