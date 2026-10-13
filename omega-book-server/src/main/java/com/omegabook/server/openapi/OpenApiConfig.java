package com.omegabook.server.openapi;

import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.core.io.Resource;
import org.springframework.util.StringUtils;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.enums.Permission;
import com.omegabook.server.access.PublicEndpoint;

import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.core.jackson.ModelResolver;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;

/**
 * Mô tả OpenAPI của API ({@code /v3/api-docs}, bật bằng {@code springdoc.api-docs.enabled}) để sinh client TypeScript
 * cho bản web. Quy ước để kiểu sinh ra dùng được ngay:
 * <ul>
 * <li>enum thành schema riêng (một kiểu TypeScript dùng chung, không lặp ở từng trường);</li>
 * <li>{@code operationId} = tên controller (bỏ "Controller") + tên hàm, ví dụ {@code authLogin}, không bao giờ trùng
 * kiểu {@code get_3};</li>
 * <li>thành phần kiểu nguyên thuỷ của record (luôn có giá trị) là bắt buộc;</li>
 * <li>mọi thao tác có lỗi 4XX, 5XX dạng {@link ApiProblem}; endpoint {@link PublicEndpoint} không cần Bearer.</li>
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
public class OpenApiConfig {

	static final String BEARER = "bearer";
	static final String WEB_SESSION = "webSession";
	static final String PROBLEM = "ApiProblem";
	static final String PROBLEM_JSON = "application/problem+json";

	static {
		ModelResolver.enumsAsRef = true;
	}

	@Bean
	OpenAPI omegaOpenApi() {
		return new OpenAPI()
				.info(new Info().title("Omega Book API")
						.description("API REST của máy chủ Omega Book (JavaFX, Swing, web dùng chung). "
								+ "Đăng nhập: POST /api/auth/login, rồi gửi Authorization: Bearer <accessToken>. "
								+ "Danh sách quyền: docs/phan-quyen.md.")
						.version("2"))
				// Cùng nguồn: web gọi /api của chính địa chỉ đang mở (nginx chuyển về máy chủ).
				.servers(List.of(new Server().url("/").description("Cùng địa chỉ với trang web")))
				.components(new Components()
						.addSecuritySchemes(BEARER,
								new SecurityScheme().type(SecurityScheme.Type.HTTP).scheme("bearer").bearerFormat("JWT"))
						.addSecuritySchemes(WEB_SESSION, new SecurityScheme().type(SecurityScheme.Type.APIKEY)
								.in(SecurityScheme.In.COOKIE).name(ApiHeaders.SESSION_COOKIE)
								.description("Bản web: JWT trong cookie HttpOnly, chỉ nhận khi có header "
										+ "X-Omega-Client-App: web và không có Authorization; yêu cầu đổi dữ liệu "
										+ "kèm X-XSRF-TOKEN")))
				// Một trong hai: Bearer hoặc cookie của bản web.
				.addSecurityItem(new SecurityRequirement().addList(BEARER))
				.addSecurityItem(new SecurityRequirement().addList(WEB_SESSION));
	}

	@Bean
	OperationCustomizer omegaOperations() {
		return (operation, handler) -> {
			String controller = handler.getBeanType().getSimpleName().replaceFirst("Controller$", "");
			operation.setOperationId(StringUtils.uncapitalize(controller)
					+ StringUtils.capitalize(handler.getMethod().getName()));
			if (AnnotatedElementUtils.hasAnnotation(handler.getMethod(), PublicEndpoint.class)
					|| AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), PublicEndpoint.class)) {
				operation.setSecurity(List.of());
			}
			ApiResponses responses = operation.getResponses() == null ? new ApiResponses() : operation.getResponses();
			binaryResponses(responses, handler.getMethod().getGenericReturnType());
			responses.addApiResponse("4XX", problem("Yêu cầu không hợp lệ, chưa đăng nhập, không có quyền, "
					+ "không tìm thấy hoặc xung đột (xem code)"));
			responses.addApiResponse("5XX", problem("Lỗi máy chủ hoặc cổng thanh toán"));
			operation.setResponses(responses);
			return operation;
		};
	}

	/**
	 * Endpoint trả {@code byte[]}, {@code Resource} (ảnh, file Excel, gói cập nhật) mà không khai báo kiểu nội dung:
	 * springdoc ghi thành JSON chuỗi base64, sai. Đổi thành file nhị phân để client tải về dạng Blob.
	 */
	static void binaryResponses(ApiResponses responses, Type returnType) {
		if (!isBinary(returnType)) {
			return;
		}
		responses.forEach((status, response) -> {
			if (!status.startsWith("2") || response.getContent() == null) {
				return;
			}
			MediaType json = response.getContent().get("application/json");
			MediaType any = response.getContent().get("*/*");
			if (json != null || any != null) {
				response.getContent().remove("application/json");
				response.getContent().remove("*/*");
				response.getContent().addMediaType("application/octet-stream",
						new MediaType().schema(new Schema<>().type("string").format("binary")));
			}
		});
	}

	private static boolean isBinary(Type type) {
		if (type instanceof ParameterizedType parameterized
				&& parameterized.getRawType() == org.springframework.http.ResponseEntity.class) {
			type = parameterized.getActualTypeArguments()[0];
		}
		return type == byte[].class || (type instanceof Class<?> c && Resource.class.isAssignableFrom(c));
	}

	/**
	 * Phạm vi, nhóm, tên hiển thị của từng quyền ({@code x-omega-permissions}): web cần phạm vi để hiểu
	 * {@code AccessDto} giống {@code AccessDto.can/canAt/canAnywhere} của Java.
	 */
	static void describePermissions(Schema<?> permission) {
		if (permission == null) {
			return;
		}
		Map<String, Object> details = new LinkedHashMap<>();
		for (Permission p : Permission.values()) {
			details.put(p.name(), Map.of("scope", p.scope().name(), "group", p.group().name(), "displayName",
					p.displayName()));
		}
		permission.addExtension("x-omega-permissions", details);
	}

	private static ApiResponse problem(String description) {
		return new ApiResponse().description(description).content(new Content().addMediaType(PROBLEM_JSON,
				new MediaType().schema(new Schema<>().$ref("#/components/schemas/" + PROBLEM))));
	}

	/**
	 * Thêm schema {@link ApiProblem}; đánh dấu bắt buộc các thành phần kiểu nguyên thuỷ của record (Jackson luôn ghi
	 * chúng, client không cần kiểm tra {@code undefined}).
	 */
	@Bean
	OpenApiCustomizer omegaSchemas() {
		return openApi -> {
			Map<String, Schema> problem = ModelConverters.getInstance()
					.readAll(new AnnotatedType(ApiProblem.class));
			problem.forEach(openApi.getComponents()::addSchemas);
			// Schema của các DTO record: thành phần nguyên thuỷ (boolean, int, long, double) là bắt buộc
			Map<String, Schema> schemas = openApi.getComponents().getSchemas();
			if (schemas == null) {
				return;
			}
			describePermissions(schemas.get("Permission"));
			for (Class<?> type : RecordTypes.scan()) {
				Schema<?> schema = schemas.get(type.getSimpleName());
				if (schema == null || schema.getProperties() == null) {
					continue;
				}
				List<String> required = new ArrayList<>(schema.getRequired() == null ? List.of() : schema.getRequired());
				for (RecordComponent component : type.getRecordComponents()) {
					if (component.getType().isPrimitive() && schema.getProperties().containsKey(component.getName())
							&& !required.contains(component.getName())) {
						required.add(component.getName());
					}
				}
				if (!required.isEmpty()) {
					schema.setRequired(required);
				}
			}
		};
	}
}
