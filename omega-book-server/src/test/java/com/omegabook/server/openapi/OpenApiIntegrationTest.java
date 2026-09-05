package com.omegabook.server.openapi;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.Test;

import com.omegabook.server.support.IntegrationTest;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.SerializationFeature;

/**
 * Mô tả OpenAPI sinh được, đủ để sinh client TypeScript cho web; ghi bản chụp vào
 * {@code omega-book-web/openapi/openapi.json} (web sinh client từ bản này, không cần máy chủ đang chạy). Bản chụp khác
 * bản đã commit nghĩa là API đổi: chạy {@code npm run api:generate} trong omega-book-web rồi commit cả hai.
 */
class OpenApiIntegrationTest extends IntegrationTest {

	static final Path SNAPSHOT = Path.of("..", "omega-book-web", "openapi", "openapi.json");

	@Test
	void specDescribesTheApiForTheWebClientAndIsSaved() throws Exception {
		byte[] body = mvc.perform(get("/v3/api-docs")).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		JsonNode spec = json.readTree(body);
		save(spec);

		assertThat(spec.path("openapi").asString()).startsWith("3.");
		JsonNode paths = spec.path("paths");
		for (String path : List.of("/api/auth/login", "/api/auth/me", "/api/auth/logout", "/api/devices",
				"/api/devices/current", "/api/devices/{deviceId}/revoke", "/api/cash-sessions",
				"/api/bills/{orderId}/pdf", "/api/returns/{returnOrderId}/pdf", "/api/cash-sessions/{sessionId}/pdf",
				"/api/day-closes/{dayCloseId}/pdf", "/api/products/{productId}/barcode-labels",
				"/api/voucher-batches/{batchId}/codes/sheet", "/api/voucher-batches/{batchId}/codes/export/xlsx",
				"/api/exports/table", "/api/exports/report", "/api/products/{productId}/images")) {
			assertThat(paths.has(path)).as("có đường dẫn %s", path).isTrue();
		}
		assertThat(paths.propertyNames()).allMatch(path -> path.startsWith("/api/"));

		// operationId: tên controller + tên hàm, không trùng, không có hậu tố _1, _2
		List<String> ids = new ArrayList<>();
		paths.forEach(item -> item.forEach(operation -> {
			if (operation.has("operationId")) {
				ids.add(operation.path("operationId").asString());
			}
		}));
		assertThat(ids).hasSizeGreaterThan(150).doesNotHaveDuplicates().noneMatch(id -> id.matches(".*_\\d+$"));
		assertThat(ids).contains("authLogin", "deviceRegister", "documentBillPdf", "cashSessionOpen");

		// Đăng nhập không cần Bearer, endpoint khác cần
		JsonNode login = paths.path("/api/auth/login").path("post");
		assertThat(login.path("security").isArray() && login.path("security").isEmpty()).isTrue();
		assertThat(spec.path("security").get(0).has("bearer")).isTrue();
		assertThat(spec.path("components").path("securitySchemes").path("bearer").path("scheme").asString())
				.isEqualTo("bearer");

		// Enum thành schema riêng; record có thành phần nguyên thuỷ bắt buộc; lỗi là ApiProblem
		JsonNode schemas = spec.path("components").path("schemas");
		assertThat(enumValues(schemas.path("Permission"))).contains("SALE_CREATE", "DEVICE_MANAGE");
		assertThat(schemas.path("Permission").path("x-omega-permissions").path("SALE_CREATE").path("scope").asString())
				.isEqualTo("HOME");
		assertThat(schemas.path("Permission").path("x-omega-permissions").path("DEVICE_MANAGE").path("scope")
				.asString()).isEqualTo("STORE");
		assertThat(enumValues(schemas.path("ApiErrorCode"))).contains("DEVICE_NOT_REGISTERED", "CLIENT_UPDATE_REQUIRED");
		assertThat(enumValues(schemas.path("PaymentMethod"))).contains("CASH", "PAYOS", "MOMO");
		assertThat(schemas.path("AccessDto").path("properties").path("chain").path("items").path("$ref").asString())
				.isEqualTo("#/components/schemas/Permission");
		assertThat(strings(schemas.path("AccessDto").path("required"))).contains("admin");
		assertThat(strings(schemas.path("LoginRequest").path("required"))).contains("employeeId", "password");
		assertThat(strings(schemas.path("DeviceDto").path("required"))).contains("deviceId", "active");
		assertThat(schemas.path("ApiProblem").path("properties").path("code").path("$ref").asString())
				.isEqualTo("#/components/schemas/ApiErrorCode");
		assertThat(login.path("responses").path("4XX").path("content").path("application/problem+json").path("schema")
				.path("$ref").asString()).isEqualTo("#/components/schemas/ApiProblem");

		// File: PDF, Excel là nhị phân; tải ảnh lên là multipart
		assertThat(paths.path("/api/bills/{orderId}/pdf").path("get").path("responses").path("200").path("content")
				.path("application/pdf").path("schema").path("format").asString()).isEqualTo("binary");
		assertThat(paths.path("/api/exports/table").path("post").path("responses").path("200").path("content")
				.has("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet")).isTrue();
		assertThat(paths.path("/api/product-imports").path("post").path("requestBody").path("content")
				.has("multipart/form-data")).isTrue();
		assertThat(paths.path("/api/products/{productId}/images").path("post").path("requestBody").path("content")
				.has("application/octet-stream")).isTrue();
		assertThat(paths.path("/api/product-imports/template").path("get").path("responses").path("200")
				.path("content").path("application/octet-stream").path("schema").path("format").asString())
				.isEqualTo("binary");

		// Tham số @AuthenticationPrincipal, HttpServletRequest không lọt vào mô tả
		assertThat(paths.path("/api/cash-sessions").path("post").path("parameters").isMissingNode()
				|| paths.path("/api/cash-sessions").path("post").path("parameters").isEmpty()).isTrue();

	}

	@Test
	void swaggerUiIsOffUnlessEnabled() throws Exception {
		mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isNotFound());
	}

	private void save(JsonNode spec) throws Exception {
		Path directory = SNAPSHOT.getParent();
		if (!Files.isDirectory(directory.getParent())) {
			return; // chạy test ngoài repo đầy đủ (không có omega-book-web)
		}
		Files.createDirectories(directory);
		String text = json.writer().with(SerializationFeature.INDENT_OUTPUT).writeValueAsString(spec) + "\n";
		Files.writeString(SNAPSHOT, text.replace("\r\n", "\n"), StandardCharsets.UTF_8);
	}

	private static Set<String> enumValues(JsonNode schema) {
		return new HashSet<>(strings(schema.path("enum")));
	}

	private static List<String> strings(JsonNode array) {
		List<String> values = new ArrayList<>();
		array.forEach(node -> values.add(node.asString()));
		return values;
	}
}
