package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.catalog.ProductImageOrderRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.server.support.IntegrationTest;
import com.omegabook.server.support.TestImages;

import tools.jackson.core.type.TypeReference;

/** Ảnh sản phẩm (từ V10): file trên máy chủ, 1..n ảnh, ảnh đầu tiên là ảnh chính. */
class ProductImageIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001";
	private static final String BOOK = "SP11020001";

	@Autowired
	private ProductImageFiles files;

	private String token;

	@BeforeEach
	void setUp() throws Exception {
		token = login(STAFF); // nhân viên bán hàng có PRODUCT_EDIT (vai trò mẫu)
		// Thư mục lưu ảnh dùng chung cho cả Spring context, còn test-data.sql đã xoá mọi dòng ProductImage: xoá luôn
		// file của các test trước để kiểm tra được "không để lại file thừa".
		deleteChildren(files.root().resolve("products"));
	}

	private static void deleteChildren(Path directory) throws IOException {
		if (!Files.isDirectory(directory)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
				if (!path.equals(directory)) {
					Files.delete(path);
				}
			}
		}
	}

	// ------------------------------------------------------------------------------------------------ Trợ giúp

	private ResultActions postImage(String as, String productId, byte[] data) throws Exception {
		return mvc.perform(post("/api/products/{id}/images", productId).header("Authorization", "Bearer " + as)
				.contentType(MediaType.APPLICATION_OCTET_STREAM).content(data));
	}

	private ProductImageDto upload(String productId, byte[] data) throws Exception {
		return read(postImage(token, productId, data).andExpect(status().isCreated()).andReturn(),
				ProductImageDto.class);
	}

	private List<ProductImageDto> images(String productId) throws Exception {
		byte[] body = getWith(token, "/api/products/{id}/images", productId).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray();
		return json.readValue(body, new TypeReference<List<ProductImageDto>>() {
		});
	}

	private List<String> idsOf(List<ProductImageDto> images) {
		return images.stream().map(ProductImageDto::imageId).toList();
	}

	private ProductDto product(String productId) throws Exception {
		return read(getWith(token, "/api/products/" + productId).andExpect(status().isOk()).andReturn(),
				ProductDto.class);
	}

	private ResultActions reorder(String as, String productId, List<String> imageIds) throws Exception {
		return putJson(as, "/api/products/" + productId + "/images/order", new ProductImageOrderRequest(imageIds));
	}

	private Path fileOf(String productId, ProductImageDto image) {
		String extension = switch (image.contentType()) {
		case "image/jpeg" -> "jpg";
		case "image/png" -> "png";
		case "image/gif" -> "gif";
		default -> throw new IllegalArgumentException(image.contentType());
		};
		return files.root().resolve("products").resolve(productId).resolve(image.imageId() + "." + extension);
	}

	/** File trong thư mục ảnh của sản phẩm (kể cả file tạm nếu có). */
	private List<String> filesOf(String productId) throws IOException {
		Path directory = files.root().resolve("products").resolve(productId);
		if (!Files.isDirectory(directory)) {
			return List.of();
		}
		try (Stream<Path> paths = Files.list(directory)) {
			return paths.map(path -> path.getFileName().toString()).sorted().toList();
		}
	}

	/** Chỉ đếm file của các ảnh còn trong CSDL (thư mục test dùng chung cho cả context, có thể còn file cũ). */
	private int countRows(String productId) {
		return jdbc.queryForObject("select count(*) from ProductImage where productID = ?", Integer.class, productId);
	}

	// ------------------------------------------------------------------------------------------------ Test

	@Test
	void addsImagesAtTheEndUpToTheLimit() throws Exception {
		List<byte[]> uploaded = new ArrayList<>();
		List<ProductImageDto> added = new ArrayList<>();
		for (int i = 0; i < 10; i++) {
			byte[] data = switch (i % 3) {
			case 0 -> TestImages.jpeg(20 + i, 10 + i);
			case 1 -> TestImages.png(20 + i, 10 + i);
			default -> TestImages.gif(20 + i, 10 + i);
			};
			ProductImageDto image = upload(PEN, data);
			assertThat(image.position()).isEqualTo(i);
			assertThat(image.width()).isEqualTo(20 + i);
			assertThat(image.height()).isEqualTo(10 + i);
			assertThat(image.sizeBytes()).isEqualTo(data.length);
			uploaded.add(data);
			added.add(image);
		}
		assertThat(added.get(0).contentType()).isEqualTo("image/jpeg");
		assertThat(added.get(1).contentType()).isEqualTo("image/png");
		assertThat(added.get(2).contentType()).isEqualTo("image/gif");

		// Ảnh thứ 11 bị từ chối, không ghi gì
		postImage(token, PEN, TestImages.png(3, 3)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("TOO_MANY_IMAGES"))
				.andExpect(jsonPath("$.detail").value(containsString("10")));
		assertThat(countRows(PEN)).isEqualTo(10);

		List<ProductImageDto> listed = images(PEN);
		assertThat(listed).isEqualTo(added);
		for (int i = 0; i < added.size(); i++) {
			assertThat(Files.readAllBytes(fileOf(PEN, added.get(i)))).isEqualTo(uploaded.get(i));
		}
		assertThat(filesOf(PEN)).hasSize(10).noneMatch(name -> name.endsWith(".tmp"));

		Map<String, Object> row = row("select createdBy, createdAt, fileName from ProductImage where imageID = ?",
				added.get(0).imageId());
		assertThat(row.get("createdBy")).isEqualTo(STAFF);
		assertThat(row.get("createdAt")).isNotNull();
		assertThat(row.get("fileName")).isEqualTo(added.get(0).imageId() + ".jpg");

		// ProductDto: có ảnh, mã ảnh theo thứ tự, cả khi xem một sản phẩm lẫn danh sách
		ProductDto pen = product(PEN);
		assertThat(pen.hasImage()).isTrue();
		assertThat(pen.imageIds()).isEqualTo(idsOf(added));
		byte[] page = getWith(token, "/api/products?size=50").andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		List<ProductDto> products = json.readValue(page, new TypeReference<PageResponse<ProductDto>>() {
		}).content();
		assertThat(products).filteredOn(p -> p.productId().equals(PEN)).singleElement()
				.satisfies(p -> assertThat(p.imageIds()).isEqualTo(idsOf(added)));
		assertThat(products).filteredOn(p -> !p.productId().equals(PEN))
				.allSatisfy(p -> {
					assertThat(p.hasImage()).isFalse();
					assertThat(p.imageIds()).isEmpty();
				});
	}

	@Test
	void imagesOfSeveralProductsComeInTheirOwnOrder() throws Exception {
		ProductImageDto book1 = upload(BOOK, TestImages.png(4, 4));
		ProductImageDto pen1 = upload(PEN, TestImages.jpeg(4, 4));
		ProductImageDto book2 = upload(BOOK, TestImages.gif(4, 4));

		byte[] page = getWith(token, "/api/products?size=50").andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		List<ProductDto> products = json.readValue(page, new TypeReference<PageResponse<ProductDto>>() {
		}).content();
		assertThat(products).filteredOn(p -> p.productId().equals(BOOK)).singleElement()
				.satisfies(p -> assertThat(p.imageIds()).containsExactly(book1.imageId(), book2.imageId()));
		assertThat(products).filteredOn(p -> p.productId().equals(PEN)).singleElement()
				.satisfies(p -> assertThat(p.imageIds()).containsExactly(pen1.imageId()));
	}

	@Test
	void servesImageBytesWithCachingAndTheMainImageWithout() throws Exception {
		getWith(token, "/api/products/{id}/image", PEN).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		assertThat(images(PEN)).isEmpty();

		byte[] png = TestImages.png(6, 4);
		byte[] jpeg = TestImages.jpeg(8, 8);
		ProductImageDto first = upload(PEN, png);
		ProductImageDto second = upload(PEN, jpeg);

		getWith(token, "/api/products/{id}/images/{imageId}", PEN, second.imageId()).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_JPEG)).andExpect(content().bytes(jpeg))
				.andExpect(header().string("Cache-Control", containsString("max-age=31536000")))
				.andExpect(header().string("Cache-Control", containsString("public")))
				.andExpect(header().string("Cache-Control", containsString("immutable")));
		getWith(token, "/api/products/{id}/image", PEN).andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_PNG)).andExpect(content().bytes(png))
				.andExpect(header().string("Cache-Control", containsString("no-cache")));
		assertThat(first.position()).isZero();

		// Không tìm thấy: sản phẩm, ảnh, ảnh của sản phẩm khác
		getWith(token, "/api/products/{id}/images", "SP99999999").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		getWith(token, "/api/products/{id}/image", "SP99999999").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		getWith(token, "/api/products/{id}/images/{imageId}", PEN, "khong-co").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		getWith(token, "/api/products/{id}/images/{imageId}", BOOK, first.imageId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
	}

	@Test
	void fileMissingOnDiskIsReportedAsNotFound() throws Exception {
		ProductImageDto image = upload(PEN, TestImages.png(3, 3));
		Files.delete(fileOf(PEN, image));

		getWith(token, "/api/products/{id}/images/{imageId}", PEN, image.imageId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
	}

	@Test
	void rejectsInvalidImagesWithoutWritingAnything() throws Exception {
		postImage(token, PEN, "không phải ảnh".getBytes(StandardCharsets.UTF_8))
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
		// Chỉ có chữ ký JPEG, phần đầu không đọc được
		postImage(token, PEN, new byte[] { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F' })
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
		postImage(token, PEN, new byte[0]).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
		// Quá 5 MB
		byte[] tooLarge = Arrays.copyOf(TestImages.png(2, 2), 5 * 1024 * 1024 + 1);
		postImage(token, PEN, tooLarge).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INVALID_IMAGE"))
				.andExpect(jsonPath("$.detail").value(containsString("5 MB")));
		// Quá 40 megapixel (8000 x 6000), dù file rất nhỏ
		postImage(token, PEN, TestImages.pngHeader(8000, 6000)).andExpect(status().isUnprocessableContent())
				.andExpect(jsonPath("$.code").value("INVALID_IMAGE"))
				.andExpect(jsonPath("$.detail").value(containsString("megapixel")));
		postImage(token, "SP99999999", TestImages.png(2, 2)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));

		assertThat(countRows(PEN)).isZero();
		assertThat(filesOf(PEN)).noneMatch(name -> name.endsWith(".tmp"));
		assertThat(filesOf("SP99999999")).isEmpty();
		assertThat(product(PEN).hasImage()).isFalse();
	}

	@Test
	void deletingRepacksPositionsAndRemovesTheFile() throws Exception {
		ProductImageDto a = upload(PEN, TestImages.png(2, 2));
		ProductImageDto b = upload(PEN, TestImages.jpeg(3, 3));
		ProductImageDto c = upload(PEN, TestImages.gif(4, 4));

		deleteWith(token, "/api/products/" + PEN + "/images/" + a.imageId()).andExpect(status().isNoContent());

		List<ProductImageDto> rest = images(PEN);
		assertThat(idsOf(rest)).containsExactly(b.imageId(), c.imageId());
		assertThat(rest).extracting(ProductImageDto::position).containsExactly(0, 1);
		assertThat(fileOf(PEN, a)).doesNotExist();
		assertThat(fileOf(PEN, b)).exists();
		assertThat(fileOf(PEN, c)).exists();
		// Ảnh kế tiếp thành ảnh chính
		getWith(token, "/api/products/{id}/image", PEN).andExpect(content().contentType(MediaType.IMAGE_JPEG));
		assertThat(product(PEN).imageIds()).containsExactly(b.imageId(), c.imageId());

		deleteWith(token, "/api/products/" + PEN + "/images/" + c.imageId()).andExpect(status().isNoContent());
		assertThat(images(PEN)).singleElement().satisfies(image -> {
			assertThat(image.imageId()).isEqualTo(b.imageId());
			assertThat(image.position()).isZero();
		});

		deleteWith(token, "/api/products/" + PEN + "/images/" + a.imageId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		deleteWith(token, "/api/products/" + BOOK + "/images/" + b.imageId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));
		deleteWith(token, "/api/products/SP99999999/images/" + b.imageId()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		assertThat(fileOf(PEN, b)).exists();

		deleteWith(token, "/api/products/" + PEN + "/images/" + b.imageId()).andExpect(status().isNoContent());
		assertThat(product(PEN).hasImage()).isFalse();
		getWith(token, "/api/products/{id}/image", PEN).andExpect(status().isNotFound());
	}

	@Test
	void reorderingMakesTheFirstImageTheMainOne() throws Exception {
		ProductImageDto a = upload(PEN, TestImages.png(2, 2));
		ProductImageDto b = upload(PEN, TestImages.jpeg(3, 3));
		ProductImageDto c = upload(PEN, TestImages.gif(4, 4));

		byte[] body = reorder(token, PEN, List.of(c.imageId(), a.imageId(), b.imageId())).andExpect(status().isOk())
				.andReturn().getResponse().getContentAsByteArray();
		List<ProductImageDto> reordered = json.readValue(body, new TypeReference<List<ProductImageDto>>() {
		});
		assertThat(idsOf(reordered)).containsExactly(c.imageId(), a.imageId(), b.imageId());
		assertThat(reordered).extracting(ProductImageDto::position).containsExactly(0, 1, 2);
		assertThat(idsOf(images(PEN))).containsExactly(c.imageId(), a.imageId(), b.imageId());
		assertThat(product(PEN).imageIds()).containsExactly(c.imageId(), a.imageId(), b.imageId());
		getWith(token, "/api/products/{id}/image", PEN).andExpect(content().contentType(MediaType.IMAGE_GIF));

		// Danh sách không khớp đúng các ảnh hiện có: thiếu, trùng, lạ, thừa
		for (List<String> wrong : List.of(List.of(a.imageId(), b.imageId()),
				List.of(a.imageId(), a.imageId(), b.imageId()), List.of(a.imageId(), b.imageId(), "khong-co"),
				List.of(a.imageId(), b.imageId(), c.imageId(), "khong-co"), List.<String>of())) {
			reorder(token, PEN, wrong).andExpect(status().isConflict())
					.andExpect(jsonPath("$.code").value("IMAGE_LIST_CHANGED"));
		}
		reorder(token, PEN, null).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"));
		reorder(token, "SP99999999", List.of()).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		assertThat(idsOf(images(PEN))).containsExactly(c.imageId(), a.imageId(), b.imageId());
	}

	@Test
	void changingImagesNeedsProductEdit() throws Exception {
		ProductImageDto image = upload(PEN, TestImages.png(2, 2));
		String accountant = login(ACCOUNTANT); // không có PRODUCT_EDIT nhưng vẫn xem được ảnh

		getWith(accountant, "/api/products/{id}/images", PEN).andExpect(status().isOk());
		getWith(accountant, "/api/products/{id}/images/{imageId}", PEN, image.imageId()).andExpect(status().isOk());
		getWith(accountant, "/api/products/{id}/image", PEN).andExpect(status().isOk());

		postImage(accountant, PEN, TestImages.png(2, 2)).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		deleteWith(accountant, "/api/products/" + PEN + "/images/" + image.imageId())
				.andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
		reorder(accountant, PEN, List.of(image.imageId())).andExpect(status().isForbidden())
				.andExpect(jsonPath("$.code").value("ACCESS_DENIED"));

		// Chưa đăng nhập
		mvc.perform(get("/api/products/{id}/images/{imageId}", PEN, image.imageId()))
				.andExpect(status().isUnauthorized());
		mvc.perform(delete("/api/products/{id}/images/{imageId}", PEN, image.imageId()))
				.andExpect(status().isUnauthorized());

		assertThat(idsOf(images(PEN))).containsExactly(image.imageId());
		assertThat(fileOf(PEN, image)).exists();
	}

	@Test
	void typedProductIdIgnoresCase() throws Exception {
		// Như các API sản phẩm khác (PostgreSQL phân biệt hoa thường): mã gõ chữ thường, thừa khoảng trắng vẫn khớp.
		MvcResult created = postImage(token, "sp21010001", TestImages.png(2, 2)).andExpect(status().isCreated())
				.andReturn();
		ProductImageDto first = read(created, ProductImageDto.class);
		assertThat(created.getResponse().getHeader("Location"))
				.isEqualTo("/api/products/" + PEN + "/images/" + first.imageId());
		ProductImageDto second = upload(" sp21010001 ", TestImages.jpeg(3, 3));
		assertThat(fileOf(PEN, first)).exists();
		assertThat(fileOf(PEN, second)).exists();
		assertThat(jdbc.queryForList("select distinct productID from ProductImage", String.class)).containsExactly(PEN);

		assertThat(idsOf(images("sp21010001"))).containsExactly(first.imageId(), second.imageId());
		getWith(token, "/api/products/{id}/image", "sp21010001").andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_PNG));
		getWith(token, "/api/products/{id}/images/{imageId}", "sp21010001", second.imageId())
				.andExpect(status().isOk()).andExpect(content().contentType(MediaType.IMAGE_JPEG));
		reorder(token, "sp21010001", List.of(second.imageId(), first.imageId())).andExpect(status().isOk());
		deleteWith(token, "/api/products/sp21010001/images/" + first.imageId()).andExpect(status().isNoContent());
		assertThat(idsOf(images(PEN))).containsExactly(second.imageId());
		assertThat(fileOf(PEN, first)).doesNotExist();
	}

	@Test
	void concurrentUploadsNeverExceedTheLimit() throws Exception {
		for (int i = 0; i < 8; i++) {
			upload(PEN, TestImages.png(2 + i, 2));
		}
		int threads = 6;
		ExecutorService pool = Executors.newFixedThreadPool(threads);
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < threads; i++) {
				byte[] data = TestImages.jpeg(10 + i, 10);
				Callable<Integer> add = () -> {
					start.await();
					return postImage(token, PEN, data).andReturn().getResponse().getStatus();
				};
				results.add(pool.submit(add));
			}
			start.countDown();
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> result : results) {
				statuses.add(result.get());
			}
			assertThat(statuses).filteredOn(s -> s == 201).hasSize(2);
			assertThat(statuses).filteredOn(s -> s != 201).allMatch(s -> s == 409);
		} finally {
			pool.shutdownNow();
		}

		List<ProductImageDto> listed = images(PEN);
		assertThat(listed).hasSize(10);
		assertThat(listed).extracting(ProductImageDto::position).containsExactly(0, 1, 2, 3, 4, 5, 6, 7, 8, 9);
		assertThat(countRows(PEN)).isEqualTo(10);
		assertThat(filesOf(PEN)).hasSize(10).noneMatch(name -> name.endsWith(".tmp"));
	}

	@Test
	void concurrentDeletesAndUploadsKeepPositionsGapless() throws Exception {
		List<ProductImageDto> existing = new ArrayList<>();
		for (int i = 0; i < 6; i++) {
			existing.add(upload(PEN, TestImages.png(3 + i, 3)));
		}
		ExecutorService pool = Executors.newFixedThreadPool(6);
		CountDownLatch start = new CountDownLatch(1);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 3; i++) {
				String imageId = existing.get(i * 2).imageId();
				results.add(pool.submit(() -> {
					start.await();
					return deleteWith(token, "/api/products/" + PEN + "/images/" + imageId).andReturn().getResponse()
							.getStatus();
				}));
				byte[] data = TestImages.gif(5 + i, 5);
				results.add(pool.submit(() -> {
					start.await();
					return postImage(token, PEN, data).andReturn().getResponse().getStatus();
				}));
			}
			start.countDown();
			for (Future<Integer> result : results) {
				assertThat(result.get()).isIn(201, 204);
			}
		} finally {
			pool.shutdownNow();
		}

		List<ProductImageDto> listed = images(PEN);
		assertThat(listed).hasSize(6);
		assertThat(listed).extracting(ProductImageDto::position).containsExactly(0, 1, 2, 3, 4, 5);
		for (ProductImageDto image : listed) {
			assertThat(fileOf(PEN, image)).exists();
		}
		for (int i = 0; i < 3; i++) {
			assertThat(fileOf(PEN, existing.get(i * 2))).doesNotExist();
		}
	}
}
