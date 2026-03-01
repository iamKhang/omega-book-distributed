package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.Year;
import java.util.Arrays;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;

import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class ProductIntegrationTest extends IntegrationTest {

	private static final String PEN = "SP21010001";
	private static final byte[] JPEG = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 16, 'J', 'F', 'I', 'F' };

	@Autowired
	private Clock clock;

	private String token;

	@BeforeEach
	void setUp() throws Exception {
		token = login(STAFF); // nhân viên bán hàng được quản lý sản phẩm (như hệ thống cũ)
	}

	private static BookDetails book(BookOrigin origin, BookCategory category) {
		return new BookDetails("Haruki Murakami", "Nhã Nam", 2020, "Tóm tắt", 300, false, "Tiếng Việt", null, origin,
				category);
	}

	private static ProductRequest bookRequest(String name, double cost, BookDetails book) {
		return new ProductRequest(name, ProductKind.BOOK, cost, 10.0, 20, null, book, null);
	}

	private static StationeryDetails pen(String brandId) {
		return new StationeryDetails("Nhiều màu", 12.5, "Nhựa", "Việt Nam", StationeryType.PEN, brandId, null);
	}

	private ProductDto create(ProductRequest request) throws Exception {
		return read(postJson(token, "/api/products", request).andExpect(status().isCreated()).andReturn(),
				ProductDto.class);
	}

	private ProductDto get(String id) throws Exception {
		return read(getWith(token, "/api/products/" + id).andExpect(status().isOk()).andReturn(), ProductDto.class);
	}

	private PageResponse<ProductDto> search(String query, Object... uriVariables) throws Exception {
		byte[] body = getWith(token, "/api/products?" + query, uriVariables).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		return json.readValue(body, new TypeReference<PageResponse<ProductDto>>() {
		});
	}

	private static ProductRequest edit(ProductDto product, String name, double cost, int inventory,
			int expectedInventory) {
		return new ProductRequest(name, product.kind(), cost, product.vat(), inventory, expectedInventory,
				product.book(), product.stationery());
	}

	@Test
	void foreignBookGetsLegacyIdAndRate1_6() throws Exception {
		ProductDto first = create(bookRequest("Rừng Na Uy", 100_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));
		ProductDto second = create(bookRequest("Kafka bên bờ biển", 50_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));

		assertThat(first.productId()).isEqualTo("SP12010000");
		assertThat(second.productId()).isEqualTo("SP12010001");
		assertThat(first.price()).isEqualTo(176_000); // 100.000 x 1.6 x 1.1
		assertThat(first.inventory()).isEqualTo(20);
		assertThat(first.hasImage()).isFalse();
		assertThat(first.book().origin()).isEqualTo(BookOrigin.FOREIGN);

		// Giá trị lưu đúng như hệ thống cũ để các màn hình RMI chưa chuyển vẫn đọc được
		Map<String, Object> row = row("select productType, type, bookOrigin, bookCategory, translator, image "
				+ "from Product where productID = ?", first.productId());
		assertThat(row.get("productType")).isEqualTo("Book");
		assertThat(number(row, "type")).isEqualTo(0);
		assertThat(number(row, "bookOrigin")).isEqualTo(1);
		assertThat(number(row, "bookCategory")).isEqualTo(0);
		assertThat(row.get("translator")).isNull();
		assertThat(row.get("image")).isNull();
	}

	@Test
	void localBookUsesRate1_4() throws Exception {
		ProductDto created = create(bookRequest("Đắc nhân tâm", 100_000, book(BookOrigin.LOCAL, BookCategory.PSYCHOLOGY)));
		assertThat(created.productId()).isEqualTo("SP11030000");
		assertThat(created.price()).isEqualTo(154_000);
	}

	@Test
	void stationeryIsStoredWithLegacyDiscriminatorAndBrand() throws Exception {
		ProductDto created = create(new ProductRequest("Bút gel", ProductKind.STATIONERY, 15_000.0, 8.0, 50, null,
				null, pen("TH0002")));

		assertThat(created.productId()).isEqualTo("SP20010000");
		assertThat(created.price()).isEqualTo(25_920); // 15.000 x 1.6 x 1.08
		assertThat(created.stationery().brandName()).isEqualTo("Deli");
		Map<String, Object> row = row("select productType, type, stationeryType, brandID, color from Product "
				+ "where productID = ?", created.productId());
		assertThat(row.get("productType")).isEqualTo("Stationary");
		assertThat(number(row, "type")).isEqualTo(1);
		assertThat(number(row, "stationeryType")).isEqualTo(0);
		assertThat(row.get("brandID")).isEqualTo("TH0002");
		assertThat(row.get("color")).isEqualTo("Nhiều màu"); // cột đã chuyển sang nvarchar (V2)
	}

	@Test
	void sequenceReadsAllFourDigits() throws Exception {
		// Hệ thống cũ chỉ đọc 2 chữ số cuối: sau SP12010100 sẽ sinh lại SP12010001
		jdbc.update("insert into Product (productID, productType, type, name, costPrice, price, VAT, inventory) "
				+ "values ('SP12010100', 'Book', 0, N'Sách cũ', 1000, 1400, 0, 1)");
		ProductDto created = create(bookRequest("Sách mới", 10_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));
		assertThat(created.productId()).isEqualTo("SP12010101");
	}

	@Test
	void rejectsInvalidProducts() throws Exception {
		postJson(token, "/api/products", bookRequest("Thiếu chi tiết", 10_000, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors.book").value("Thiếu thông tin sách"));
		postJson(token, "/api/products", bookRequest("Giá 0", 0, book(BookOrigin.LOCAL, BookCategory.LITERATURE)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.costPrice").exists());
		postJson(token, "/api/products", bookRequest("Sách tương lai", 10_000,
				new BookDetails("A", "B", Year.now(clock).getValue() + 1, null, 10, false, "Việt", null, BookOrigin.LOCAL,
						BookCategory.LITERATURE)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['book.publishYear']").exists());
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, 1, null,
				null, pen("TH9999"))).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['stationery.brandId']").exists());
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, 1, null,
				null, new StationeryDetails(" ", 0.0, "Nhựa", "VN", StationeryType.PEN, "TH0001", null)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['stationery.color']").exists())
				.andExpect(jsonPath("$.errors['stationery.weight']").exists());
		assertThat(jdbc.queryForObject("select count(*) from Product", Integer.class)).isEqualTo(4);
	}

	@Test
	void editingNameKeepsPriceButEditingCostRecalculatesIt() throws Exception {
		ProductDto created = create(bookRequest("Sách ngoại", 100_000, book(BookOrigin.FOREIGN, BookCategory.ECONOMICS)));
		// Mô phỏng sách ngoại văn cũ bị tính giá 1.4
		jdbc.update("update Product set price = 154000 where productID = ?", created.productId());

		ProductDto renamed = read(putJson(token, "/api/products/" + created.productId(),
				edit(created, "Sách ngoại (bìa mới)", 100_000, 20, 20)).andExpect(status().isOk()).andReturn(),
				ProductDto.class);
		assertThat(renamed.name()).isEqualTo("Sách ngoại (bìa mới)");
		assertThat(renamed.price()).isEqualTo(154_000);

		ProductDto repriced = read(putJson(token, "/api/products/" + created.productId(),
				edit(created, "Sách ngoại (bìa mới)", 110_000, 20, 20)).andExpect(status().isOk()).andReturn(),
				ProductDto.class);
		assertThat(repriced.price()).isEqualTo(193_600); // 110.000 x 1.6 x 1.1
	}

	@Test
	void cannotChangeProductKind() throws Exception {
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/" + PEN, new ProductRequest(pen.name(), ProductKind.BOOK, 12_000.0, 8.0, 100, 100,
				book(BookOrigin.LOCAL, BookCategory.LITERATURE), null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.kind").exists());
	}

	@Test
	void editingOtherFieldsNeverOverwritesStockSoldMeanwhile() throws Exception {
		ProductDto pen = get(PEN); // tồn 100
		jdbc.update("update Product set inventory = 97 where productID = ?", PEN); // quầy khác vừa bán 3

		ProductDto updated = read(putJson(token, "/api/products/" + PEN, edit(pen, "Bút bi xanh", 12_000, 100, 100))
				.andExpect(status().isOk()).andReturn(), ProductDto.class);

		assertThat(updated.name()).isEqualTo("Bút bi xanh");
		assertThat(inventoryOf(PEN)).isEqualTo(97);
	}

	@Test
	void stockEditFailsWhenStockChangedMeanwhileAndNothingIsSaved() throws Exception {
		ProductDto pen = get(PEN);
		jdbc.update("update Product set inventory = 97 where productID = ?", PEN);

		putJson(token, "/api/products/" + PEN, edit(pen, "Tên mới", 12_000, 150, 100)).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("CONCURRENT_UPDATE"));
		assertThat(inventoryOf(PEN)).isEqualTo(97);
		assertThat(get(PEN).name()).isEqualTo("Bút bi");

		ProductDto reloaded = get(PEN);
		ProductDto saved = read(putJson(token, "/api/products/" + PEN, edit(reloaded, "Tên mới", 12_000, 150, 97))
				.andExpect(status().isOk()).andReturn(), ProductDto.class);
		assertThat(saved.inventory()).isEqualTo(150);
		assertThat(saved.name()).isEqualTo("Tên mới");
	}

	@Test
	void updateRequiresExpectedInventoryAndExistingProduct() throws Exception {
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/" + PEN, new ProductRequest(pen.name(), pen.kind(), 12_000.0, 8.0, 100, null,
				null, pen.stationery())).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.expectedInventory").exists());
		putJson(token, "/api/products/SP99999999", edit(pen, "X", 12_000, 1, 1)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
	}

	@Test
	void searchFiltersAndPages() throws Exception {
		jdbc.update("update Product set inventory = 0 where productID = 'SP11020003'");
		jdbc.update("update Product set name = N'Giảm 100% hôm nay' where productID = 'SP11020002'");

		assertThat(search("size=50").totalElements()).isEqualTo(4);
		assertThat(search("kind=STATIONERY").content()).extracting(ProductDto::productId).containsExactly(PEN);
		assertThat(search("stationeryType=PEN").content()).extracting(ProductDto::productId).containsExactly(PEN);
		assertThat(search("id=sp1102").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020001", "SP11020002", "SP11020003");
		assertThat(search("name={name}", "SÁCH CÓ").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020001");
		assertThat(search("name={name}", "100%").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020002");
		assertThat(search("outOfStock=true").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020003");

		PageResponse<ProductDto> page = search("page=1&size=3");
		assertThat(page.content()).extracting(ProductDto::productId).containsExactly(PEN);
		assertThat(page.totalPages()).isEqualTo(2);
		assertThat(page.hasNext()).isFalse();

		getWith(token, "/api/products?size=500").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.size").exists());
		getWith(token, "/api/products?kind=SACH").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	@Test
	void imageIsStoredSeparatelyAndValidated() throws Exception {
		getWith(token, "/api/products/" + PEN + "/image").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_IMAGE_NOT_FOUND"));

		putBytes(token, "/api/products/" + PEN + "/image", JPEG, MediaType.APPLICATION_OCTET_STREAM)
				.andExpect(status().isNoContent());
		getWith(token, "/api/products/" + PEN + "/image").andExpect(status().isOk())
				.andExpect(content().contentType(MediaType.IMAGE_JPEG)).andExpect(content().bytes(JPEG));
		assertThat(get(PEN).hasImage()).isTrue();
		assertThat(search("kind=STATIONERY").content().get(0).hasImage()).isTrue();

		putBytes(token, "/api/products/" + PEN + "/image", "không phải ảnh".getBytes(), MediaType.IMAGE_JPEG)
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
		byte[] tooLarge = Arrays.copyOf(JPEG, ProductService.MAX_IMAGE_BYTES + 1);
		putBytes(token, "/api/products/" + PEN + "/image", tooLarge, MediaType.IMAGE_JPEG)
				.andExpect(status().isUnprocessableContent()).andExpect(jsonPath("$.code").value("INVALID_IMAGE"));
		putBytes(token, "/api/products/SP99999999/image", JPEG, MediaType.IMAGE_JPEG).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		getWith(token, "/api/products/" + PEN + "/image").andExpect(content().bytes(JPEG)); // ảnh cũ còn nguyên
	}

	private static int number(Map<String, Object> row, String column) {
		return ((Number) row.get(column)).intValue();
	}
}
