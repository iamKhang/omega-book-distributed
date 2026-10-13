package com.omegabook.server.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Testcontainers;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.admin.SystemSettings;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nền cho integration test: Spring context đầy đủ + PostgreSQL trong Docker.
 * Bỏ qua (không báo lỗi) khi máy không có Docker.
 * <p>
 * {@code ddl-auto=validate}: Hibernate đối chiếu entity với schema do Flyway tạo,
 * nên sai lệch ánh xạ sẽ làm test thất bại ngay.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Testcontainers(disabledWithoutDocker = true)
@Sql(scripts = "/db/test-data.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_METHOD)
@TestPropertySource(properties = { "spring.jpa.hibernate.ddl-auto=validate",
		"omega.security.jwt.secret=integration-test-secret-0123456789abcdef",
		"omega.sales.draft-cleanup.enabled=false", "omega.product-import.cleanup-enabled=false",
		// Mô tả OpenAPI bật cho mọi test (cùng một Spring context); mặc định tắt trên máy chủ thật.
		"springdoc.api-docs.enabled=true",
		"omega.security.bootstrap-admin=" + IntegrationTest.ADMIN })
public abstract class IntegrationTest {

	public static final String PASSWORD = "OmegaTest2026";
	public static final String MANAGER = "NV120032023002";
	public static final String STAFF = "NV020032023001";
	public static final String OTHER_STORE_STAFF = "NV020032023002";
	public static final String INACTIVE = "NV120002018001";
	public static final String ACCOUNTANT = "NV220032023003";
	/** Quản trị hệ thống (toàn chuỗi), cửa hàng gốc ST001. */
	public static final String ADMIN = "NV119902020001";

	public static final String STORE = "ST001";
	public static final String OTHER_STORE = "ST002";

	public static final String DEFAULT_CUSTOMER = "KH000000000";
	public static final String SILVER_CUSTOMER = "KH199200001";

	/**
	 * Mỗi Spring context test có thư mục lưu ảnh sản phẩm riêng (thư mục tạm, xoá khi JVM kết thúc). Flyway V10
	 * cũng nhận thư mục này qua placeholder storageDir.
	 */
	@DynamicPropertySource
	static void storageDirectory(DynamicPropertyRegistry registry) throws IOException {
		Path directory = Files.createTempDirectory("omega-storage-test-");
		Runtime.getRuntime().addShutdownHook(new Thread(() -> deleteRecursively(directory)));
		registry.add("omega.storage.dir", directory::toString);
	}

	private static void deleteRecursively(Path directory) {
		try (Stream<Path> paths = Files.walk(directory)) {
			paths.sorted(Comparator.reverseOrder()).forEach(path -> path.toFile().delete());
		} catch (IOException e) {
			// Thư mục tạm: bỏ qua
		}
	}

	@Autowired
	protected MockMvc mvc;

	@Autowired
	protected JsonMapper json;

	@Autowired
	protected JdbcTemplate jdbc;

	@Autowired
	protected AccessService accessService;

	@Autowired
	protected SystemSettings systemSettings;

	/** Dữ liệu được nạp lại trước mỗi test nên quyền, cài đặt hệ thống trong bộ nhớ đệm phải bỏ. */
	@BeforeEach
	void resetAccessCache() {
		accessService.invalidate();
		systemSettings.invalidate();
	}

	protected String login(String employeeId) throws Exception {
		MvcResult result = mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(new LoginRequest(employeeId, PASSWORD, true)))).andReturn();
		if (result.getResponse().getStatus() != 200) {
			throw new IllegalStateException("Đăng nhập thất bại: " + result.getResponse().getContentAsString());
		}
		return read(result, LoginResponse.class).accessToken();
	}

	protected ResultActions postJson(String token, String path, Object body) throws Exception {
		return mvc.perform(withToken(post(path), token).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(body)));
	}

	protected ResultActions putJson(String token, String path, Object body) throws Exception {
		return mvc.perform(withToken(put(path), token).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(body)));
	}

	protected ResultActions putBytes(String token, String path, byte[] body, MediaType contentType) throws Exception {
		return mvc.perform(withToken(put(path), token).contentType(contentType).content(body));
	}

	/** @param uriVariables giá trị cho các biến {@code {...}} trong path; MockMvc tự mã hóa, đừng mã hóa trước */
	protected ResultActions getWith(String token, String path, Object... uriVariables) throws Exception {
		return mvc.perform(withToken(get(path, uriVariables), token));
	}

	protected ResultActions deleteWith(String token, String path) throws Exception {
		return mvc.perform(withToken(delete(path), token));
	}

	protected <T> T read(MvcResult result, Class<T> type) throws Exception {
		return json.readValue(result.getResponse().getContentAsByteArray(), type);
	}

	protected Map<String, Object> row(String sql, Object... args) {
		return jdbc.queryForMap(sql, args);
	}

	protected int inventoryOf(String productId) {
		return jdbc.queryForObject("select inventory from Product where productID = ?", Integer.class, productId);
	}

	/** Hàng bán được của một sản phẩm tại cửa hàng. */
	protected int stockOf(String storeId, String productId) {
		return jdbc.queryForObject("select onHand from StockLevel where storeID = ? and productID = ?", Integer.class,
				storeId, productId);
	}

	protected int damagedOf(String storeId, String productId) {
		return jdbc.queryForObject("select damaged from StockLevel where storeID = ? and productID = ?", Integer.class,
				storeId, productId);
	}

	/** Đặt tồn bán được tại cửa hàng (giả lập quầy khác vừa bán), giữ tổng tồn của sản phẩm khớp. */
	protected void setStock(String storeId, String productId, int onHand) {
		jdbc.update("update StockLevel set onHand = ? where storeID = ? and productID = ?", onHand, storeId, productId);
		jdbc.update("update Product set inventory = (select sum(onHand) from StockLevel where productID = ?) "
				+ "where productID = ?", productId, productId);
	}

	protected double costOf(String productId) {
		return jdbc.queryForObject("select costPrice from Product where productID = ?", Double.class, productId);
	}

	protected int scoreOf(String customerId) {
		return jdbc.queryForObject("select score from Customer where customerID = ?", Integer.class, customerId);
	}

	/** Giá trị token CSRF mà các test bản web gửi (trình duyệt nhận từ máy chủ, ở đây tự chọn). */
	public static final String TEST_CSRF = "test-csrf-0123456789";

	/** Như trình duyệt của bản web: cookie {@code XSRF-TOKEN} và header {@code X-XSRF-TOKEN} cùng giá trị. */
	public static MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder builder) {
		return builder.cookie(new Cookie(ApiHeaders.CSRF_COOKIE, TEST_CSRF)).header(ApiHeaders.CSRF_HEADER, TEST_CSRF);
	}

	private static MockHttpServletRequestBuilder withToken(MockHttpServletRequestBuilder builder, String token) {
		return token == null ? builder : builder.header("Authorization", "Bearer " + token);
	}
}
