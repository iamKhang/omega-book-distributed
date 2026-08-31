package com.omegabook.fx.testing;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;

import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.auth.EmployeeDto;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionScope;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/**
 * Máy chủ HTTP giả trên 127.0.0.1 cho test giao diện: đăng nhập (mật khẩu đúng là {@value #PASSWORD}), đăng xuất,
 * hỏi lại quyền, đổi mật khẩu; đường dẫn khác trả 404. Quyền trả về đổi được giữa chừng.
 */
public final class StubServer implements AutoCloseable {

	public static final String PASSWORD = "Matkhau1";
	public static final String STORE = "CH01";
	private static final JsonMapper JSON = JsonMapper.builder().build();

	private final HttpServer server;
	private final List<String> requests = new CopyOnWriteArrayList<>();
	private volatile AccessDto access = access();
	private volatile boolean alreadyLoggedIn;
	private volatile boolean sessionExpired;
	private volatile String requiredVersion;
	private volatile String latestVersion;
	private final List<String> clientHeaders = new CopyOnWriteArrayList<>();

	public StubServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.start();
	}

	/** Quyền toàn chuỗi (với quyền phạm vi chuỗi) hoặc tại cửa hàng gốc {@value #STORE}. */
	public static AccessDto access(Permission... permissions) {
		Set<Permission> chain = new java.util.HashSet<>();
		Set<Permission> store = new java.util.HashSet<>();
		for (Permission permission : permissions) {
			(permission.scope() == PermissionScope.CHAIN ? chain : store).add(permission);
		}
		return new AccessDto(false, STORE, chain, store.isEmpty() ? Map.of() : Map.of(STORE, store));
	}

	public URI uri() {
		return URI.create("http://127.0.0.1:" + server.getAddress().getPort());
	}

	/** Trỏ client vào máy chủ giả. */
	public StubServer install() {
		ClientContext.endSession();
		ClientContext.init(new ClientConfig(uri()));
		return this;
	}

	public void setAccess(AccessDto value) {
		access = value;
	}

	/** Lần đăng nhập không ép tiếp theo trả ALREADY_LOGGED_IN. */
	public void setAlreadyLoggedIn(boolean value) {
		alreadyLoggedIn = value;
	}

	/** Mọi yêu cầu có token trả 401 (phiên đã hết). */
	public void setSessionExpired(boolean value) {
		sessionExpired = value;
	}

	/** Đăng nhập trả CLIENT_UPDATE_REQUIRED (máy quầy cũ hơn {@code version}); {@code null}: bình thường. */
	public void setUpdateRequired(String version) {
		requiredVersion = version;
	}

	/** Bản mới nhất máy chủ báo cho máy quầy ({@code null}: chưa có bản nào). */
	public void setLatestVersion(String version) {
		latestVersion = version;
	}

	/** Header X-Omega-Client-App/Version/Platform của từng yêu cầu, dạng {@code app/version/platform}. */
	public List<String> clientHeaders() {
		return clientHeaders;
	}

	public List<String> requests() {
		return requests;
	}

	public boolean received(String methodAndPath) {
		return requests.stream().anyMatch(request -> request.startsWith(methodAndPath));
	}

	public static LoginResponse session(AccessDto access) {
		return new LoginResponse("token-1", null, "CA01",
				new EmployeeDto("NV0001", "Nguyễn Văn An", "Thu ngân", "0900000000", STORE, "Omega Quận 1"), access);
	}

	private void handle(HttpExchange exchange) throws IOException {
		String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
		String path = exchange.getRequestURI().getPath();
		requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + body);
		var headers = exchange.getRequestHeaders();
		clientHeaders.add(headers.getFirst("X-Omega-Client-App") + "/" + headers.getFirst("X-Omega-Client-Version")
				+ "/" + headers.getFirst("X-Omega-Client-Platform"));
		try {
			if (path.startsWith(ApiPaths.CLIENT_UPDATES + "/")) {
				String platform = path.substring(ApiPaths.CLIENT_UPDATES.length() + 1);
				write(exchange, 200, "{\"platform\":\"" + platform + "\",\"latestVersion\":"
						+ (latestVersion == null ? "null" : "\"" + latestVersion + "\"")
						+ ",\"notes\":\"Sửa lỗi in\",\"minimumVersion\":null}");
			} else if (path.equals(ApiPaths.AUTH_LOGIN)) {
				if (requiredVersion != null && body.contains(PASSWORD)) {
					write(exchange, 426, "{\"title\":\"Upgrade Required\",\"status\":426,\"code\":"
							+ "\"CLIENT_UPDATE_REQUIRED\",\"detail\":\"Máy quầy cần cập nhật lên " + requiredVersion
							+ " trở lên trước khi đăng nhập\",\"errors\":{\"requiredVersion\":\"" + requiredVersion
							+ "\",\"latestVersion\":\"" + requiredVersion + "\"}}");
				} else if (!body.contains(PASSWORD)) {
					problem(exchange, 401, "INVALID_CREDENTIALS", "Mã nhân viên hoặc mật khẩu không chính xác");
				} else if (alreadyLoggedIn && !body.contains("\"force\":true")) {
					problem(exchange, 409, "ALREADY_LOGGED_IN", "Tài khoản đang đăng nhập ở thiết bị khác");
				} else {
					write(exchange, 200, JSON.writeValueAsString(session(access)));
				}
			} else if (sessionExpired) {
				problem(exchange, 401, "UNAUTHENTICATED", "Phiên đăng nhập không hợp lệ hoặc đã hết hạn");
			} else if (path.equals(ApiPaths.AUTH_LOGOUT) || path.equals(ApiPaths.AUTH_CHANGE_PASSWORD)) {
				write(exchange, 204, "");
			} else if (path.equals(ApiPaths.AUTH_ME)) {
				LoginResponse session = session(access);
				write(exchange, 200, JSON.writeValueAsString(new SessionDto(session.shiftId(), session.employee(),
						access)));
			} else if (path.equals(ApiPaths.REGISTERS)) {
				write(exchange, 200, "[]");
			} else {
				problem(exchange, 404, "NOT_FOUND", "Không có " + path);
			}
		} catch (RuntimeException e) {
			problem(exchange, 500, "INTERNAL_ERROR", e.toString());
		}
	}

	private static void problem(HttpExchange exchange, int status, String code, String detail) throws IOException {
		write(exchange, status, "{\"title\":\"Lỗi\",\"status\":" + status + ",\"detail\":\"" + detail
				+ "\",\"code\":\"" + code + "\"}");
	}

	private static void write(HttpExchange exchange, int status, String body) throws IOException {
		byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
		exchange.getResponseHeaders().add("Content-Type",
				status >= 400 ? "application/problem+json" : "application/json");
		exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(bytes);
		}
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
