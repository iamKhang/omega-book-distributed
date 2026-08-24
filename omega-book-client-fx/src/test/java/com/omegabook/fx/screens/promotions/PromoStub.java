package com.omegabook.fx.screens.promotions;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.omegabook.client.config.ClientConfig;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.testing.StubServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.json.JsonMapper;

/**
 * Máy chủ HTTP giả cho test Khuyến mãi và Voucher (chép từ máy chủ giả của Kho): mỗi test tự khai báo đường dẫn cần trả lời ({@link #on}); đường
 * dẫn chưa khai báo trả 404. Ghi lại mọi yêu cầu ("GET /api/products?name=a" kèm thân) để kiểm tra API đã gọi.
 */
public final class PromoStub implements AutoCloseable {

	public static final JsonMapper JSON = JsonMapper.builder().build();

	/** Một yêu cầu đã nhận. */
	public record Request(String method, String path, Map<String, String> query, byte[] body) {
		public String text() {
			return new String(body, StandardCharsets.UTF_8);
		}

		public String param(String name) {
			return query.get(name);
		}
	}

	/** Câu trả lời. */
	public record Response(int status, String contentType, byte[] body) {
	}

	@FunctionalInterface
	public interface Handler {
		Response handle(Request request, Matcher path) throws Exception;
	}

	private record Route(String method, Pattern path, Handler handler) {
	}

	private final HttpServer server;
	private final List<Route> routes = new CopyOnWriteArrayList<>();
	private final List<Request> requests = new CopyOnWriteArrayList<>();

	public PromoStub() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.createContext("/", this::handle);
		server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(r -> {
			Thread thread = new Thread(r, "promo-stub");
			thread.setDaemon(true);
			return thread;
		}));
		server.start();
	}

	/** Trỏ client vào máy chủ giả và đăng nhập sẵn với các quyền đã cho. */
	public PromoStub install(Permission... permissions) {
		return install(StubServer.access(permissions));
	}

	/** Đăng nhập với quyền đã cho sẵn (ví dụ quản lý được phân công thêm ở cửa hàng khác). */
	public PromoStub install(AccessDto access) {
		ClientContext.endSession();
		ClientContext.init(new ClientConfig(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
		ClientContext.startSession(StubServer.session(access));
		return this;
	}

	/** Trang của danh sách theo tham số {@code page}, {@code size} của yêu cầu. */
	public static <T> PageResponse<T> page(List<T> all, Request request) {
		int page = Integer.parseInt(request.query().getOrDefault("page", "0"));
		int size = Integer.parseInt(request.query().getOrDefault("size", "50"));
		int total = all.size();
		int pages = total == 0 ? 0 : (total + size - 1) / size;
		int current = pages == 0 ? 0 : Math.min(Math.max(0, page), pages - 1);
		int from = Math.min(total, current * size);
		int to = Math.min(total, from + size);
		return new PageResponse<>(List.copyOf(all.subList(from, to)), current, size, total, pages);
	}

	/** Khai báo câu trả lời cho {@code method} và đường dẫn khớp biểu thức {@code pathRegex} (không gồm query). */
	public PromoStub on(String method, String pathRegex, Handler handler) {
		routes.add(0, new Route(method, Pattern.compile(pathRegex), handler));
		return this;
	}

	public List<Request> requests() {
		return List.copyOf(requests);
	}

	public List<Request> requests(String method, String pathRegex) {
		Pattern pattern = Pattern.compile(pathRegex);
		return requests.stream().filter(r -> r.method().equals(method) && pattern.matcher(r.path()).matches())
				.toList();
	}

	public static Response json(Object value) {
		try {
			return new Response(200, "application/json", JSON.writeValueAsBytes(value));
		} catch (RuntimeException e) {
			throw e;
		}
	}

	public static Response bytes(byte[] data, String contentType) {
		return new Response(200, contentType, data);
	}

	public static Response noContent() {
		return new Response(204, "application/json", new byte[0]);
	}

	public static Response problem(int status, String code, String detail) {
		return problem(status, code, detail, null);
	}

	public static Response problem(int status, String code, String detail, Map<String, String> errors) {
		Map<String, Object> body = new LinkedHashMap<>();
		body.put("title", "Lỗi");
		body.put("status", status);
		body.put("detail", detail);
		body.put("code", code);
		if (errors != null) {
			body.put("errors", errors);
		}
		return new Response(status, "application/problem+json", JSON.writeValueAsBytes(body));
	}

	private void handle(HttpExchange exchange) throws IOException {
		byte[] body = exchange.getRequestBody().readAllBytes();
		String path = exchange.getRequestURI().getRawPath();
		Request request = new Request(exchange.getRequestMethod(), decode(path),
				query(exchange.getRequestURI().getRawQuery()), body);
		requests.add(request);
		Response response = null;
		try {
			for (Route route : routes) {
				Matcher matcher = route.path().matcher(request.path());
				if (route.method().equals(request.method()) && matcher.matches()) {
					response = route.handler().handle(request, matcher);
					break;
				}
			}
			if (response == null) {
				response = problem(404, "NOT_FOUND", "Không có " + request.method() + " " + request.path());
			}
		} catch (Exception e) {
			response = problem(500, "INTERNAL_ERROR", e.toString());
		}
		exchange.getResponseHeaders().add("Content-Type", response.contentType());
		exchange.sendResponseHeaders(response.status(), response.body().length == 0 ? -1 : response.body().length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(response.body());
		}
	}

	private static String decode(String value) {
		return URLDecoder.decode(value, StandardCharsets.UTF_8);
	}

	private static Map<String, String> query(String raw) {
		Map<String, String> result = new LinkedHashMap<>();
		if (raw == null || raw.isEmpty()) {
			return result;
		}
		for (String part : raw.split("&")) {
			int equals = part.indexOf('=');
			if (equals < 0) {
				result.put(decode(part), "");
			} else {
				result.put(decode(part.substring(0, equals)), decode(part.substring(equals + 1)));
			}
		}
		return result;
	}

	@Override
	public void close() {
		server.stop(0);
		ClientContext.endSession();
	}
}
