package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Year;
import java.util.Locale;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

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

	private static ProductRequest bookRequest(String name, double price, BookDetails book) {
		return new ProductRequest(name, ProductKind.BOOK, price, 10.0, book, null, null, null);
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
		return searchAs(token, query, uriVariables);
	}

	private PageResponse<ProductDto> searchAs(String as, String query, Object... uriVariables) throws Exception {
		byte[] body = getWith(as, "/api/products?" + query, uriVariables).andExpect(status().isOk()).andReturn()
				.getResponse().getContentAsByteArray();
		return json.readValue(body, new TypeReference<PageResponse<ProductDto>>() {
		});
	}

	private static ProductRequest edit(ProductDto product, String name, double price) {
		return new ProductRequest(name, product.kind(), price, product.vat(), product.book(), product.stationery(),
				product.isbn(), product.barcode());
	}

	@Test
	void newBookKeepsLegacyIdAndCoverPriceAndStartsWithoutStock() throws Exception {
		ProductDto first = create(bookRequest("Rừng Na Uy", 176_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));
		ProductDto second = create(bookRequest("Kafka bên bờ biển", 98_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));

		assertThat(first.productId()).isEqualTo("SP12010000");
		assertThat(second.productId()).isEqualTo("SP12010001");
		assertThat(first.price()).isEqualTo(176_000); // giá bìa nhập thẳng, không còn nhân hệ số
		assertThat(first.inventory()).isZero(); // hàng chỉ vào kho qua phiếu nhập
		assertThat(first.costPrice()).isZero();
		assertThat(first.hasImage()).isFalse();
		assertThat(first.imageIds()).isEmpty();
		assertThat(first.book().origin()).isEqualTo(BookOrigin.FOREIGN);
		assertThat(jdbc.queryForObject("select count(*) from StockLevel where productID = ? and onHand = 0",
				Integer.class, first.productId())).isEqualTo(2); // có dòng tồn ở mọi cửa hàng

		// Giá trị lưu đúng như hệ thống cũ để các màn hình RMI chưa chuyển vẫn đọc được
		Map<String, Object> row = row("select productType, type, bookOrigin, bookCategory, translator "
				+ "from Product where productID = ?", first.productId());
		assertThat(row.get("productType")).isEqualTo("Book");
		assertThat(number(row, "type")).isEqualTo(0);
		assertThat(number(row, "bookOrigin")).isEqualTo(1);
		assertThat(number(row, "bookCategory")).isEqualTo(0);
		assertThat(row.get("translator")).isNull();
	}

	@Test
	void localBookGetsLocalPrefix() throws Exception {
		ProductDto created = create(bookRequest("Đắc nhân tâm", 86_000, book(BookOrigin.LOCAL, BookCategory.PSYCHOLOGY)));
		assertThat(created.productId()).isEqualTo("SP11030000");
		assertThat(created.price()).isEqualTo(86_000);
	}

	@Test
	void stationeryIsStoredWithLegacyDiscriminatorAndBrand() throws Exception {
		ProductDto created = create(new ProductRequest("Bút gel", ProductKind.STATIONERY, 25_000.0, 8.0, null,
				pen("TH0002"), null, null));

		assertThat(created.productId()).isEqualTo("SP20010000");
		assertThat(created.price()).isEqualTo(25_000);
		assertThat(created.stationery().brandName()).isEqualTo("Deli");
		Map<String, Object> row = row("select productType, type, stationeryType, brandID, color from Product "
				+ "where productID = ?", created.productId());
		assertThat(row.get("productType")).isEqualTo("Stationary");
		assertThat(number(row, "type")).isEqualTo(1);
		assertThat(number(row, "stationeryType")).isEqualTo(0);
		assertThat(row.get("brandID")).isEqualTo("TH0002");
		assertThat(row.get("color")).isEqualTo("Nhiều màu"); // tiếng Việt có dấu được lưu nguyên vẹn
	}

	@Test
	void sequenceReadsAllFourDigits() throws Exception {
		// Hệ thống cũ chỉ đọc 2 chữ số cuối: sau SP12010100 sẽ sinh lại SP12010001
		jdbc.update("insert into Product (productID, productType, type, name, costPrice, price, VAT, inventory) "
				+ "values ('SP12010100', 'Book', 0, 'Sách cũ', 1000, 1400, 0, 1)");
		ProductDto created = create(bookRequest("Sách mới", 10_000, book(BookOrigin.FOREIGN, BookCategory.LITERATURE)));
		assertThat(created.productId()).isEqualTo("SP12010101");
	}

	@Test
	void rejectsInvalidProducts() throws Exception {
		postJson(token, "/api/products", bookRequest("Thiếu chi tiết", 10_000, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors.book").value("Thiếu thông tin sách"));
		postJson(token, "/api/products", bookRequest("Giá 0", 0, book(BookOrigin.LOCAL, BookCategory.LITERATURE)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.price").exists());
		postJson(token, "/api/products", bookRequest("Sách tương lai", 10_000,
				new BookDetails("A", "B", Year.now(clock).getValue() + 1, null, 10, false, "Việt", null, BookOrigin.LOCAL,
						BookCategory.LITERATURE)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['book.publishYear']").exists());
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, null,
				pen("TH9999"), null, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors['stationery.brandId']").exists());
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, null,
				new StationeryDetails(" ", 0.0, "Nhựa", "VN", StationeryType.PEN, "TH0001", null), null, null))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors['stationery.color']").exists())
				.andExpect(jsonPath("$.errors['stationery.weight']").exists());
		assertThat(jdbc.queryForObject("select count(*) from Product", Integer.class)).isEqualTo(4);
	}

	@Test
	void editingChangesPriceButNeverStockOrCost() throws Exception {
		ProductDto pen = get(PEN); // tồn 100, giá vốn 12.000
		setStock(STORE, PEN, 97); // quầy khác vừa bán 3

		ProductDto updated = read(putJson(token, "/api/products/" + PEN, edit(pen, "Bút bi xanh", 22_000))
				.andExpect(status().isOk()).andReturn(), ProductDto.class);

		assertThat(updated.name()).isEqualTo("Bút bi xanh");
		assertThat(updated.price()).isEqualTo(22_000);
		assertThat(updated.inventory()).isEqualTo(97);
		assertThat(updated.storeInventory()).isEqualTo(97);
		assertThat(costOf(PEN)).isEqualTo(12_000);
		assertThat(stockOf(STORE, PEN)).isEqualTo(97);
	}

	@Test
	void cannotChangeProductKind() throws Exception {
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/" + PEN, new ProductRequest(pen.name(), ProductKind.BOOK, 20_000.0, 8.0,
				book(BookOrigin.LOCAL, BookCategory.LITERATURE), null, null, null)).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.kind").exists());
	}

	@Test
	void updateRequiresExistingProduct() throws Exception {
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/SP99999999", edit(pen, "X", 12_000)).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
	}

	@Test
	void stockIsShownPerStore() throws Exception {
		jdbc.update("update StockLevel set onHand = 5, damaged = 2, minQuantity = 10 where storeID = ? and productID = ?",
				OTHER_STORE, PEN);
		jdbc.update("update Product set inventory = 105 where productID = ?", PEN);

		getWith(token, "/api/products/" + PEN + "/stock").andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(2)).andExpect(jsonPath("$[0].storeId").value(STORE))
				.andExpect(jsonPath("$[0].onHand").value(100)).andExpect(jsonPath("$[1].storeId").value(OTHER_STORE))
				.andExpect(jsonPath("$[1].onHand").value(5)).andExpect(jsonPath("$[1].damaged").value(2))
				.andExpect(jsonPath("$[1].minQuantity").value(10));
		// Tổng tồn toàn chuỗi và tồn tại cửa hàng của người xem
		assertThat(get(PEN).storeInventory()).isEqualTo(100);
		ProductDto seenByOtherStore = read(getWith(login(OTHER_STORE_STAFF), "/api/products/" + PEN)
				.andExpect(status().isOk()).andReturn(), ProductDto.class);
		assertThat(seenByOtherStore.inventory()).isEqualTo(105);
		assertThat(seenByOtherStore.storeInventory()).isEqualTo(5);
	}

	@Test
	void searchFiltersAndPages() throws Exception {
		setStock(STORE, "SP11020003", 0);
		jdbc.update("update Product set name = 'Giảm 100% hôm nay' where productID = 'SP11020002'");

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
		// Hết hàng tính theo cửa hàng của người xem: ST002 chưa có hàng nào
		assertThat(searchAs(login(OTHER_STORE_STAFF), "outOfStock=true").totalElements()).isEqualTo(4);

		PageResponse<ProductDto> page = search("page=1&size=3");
		assertThat(page.content()).extracting(ProductDto::productId).containsExactly(PEN);
		assertThat(page.totalPages()).isEqualTo(2);
		assertThat(page.hasNext()).isFalse();

		getWith(token, "/api/products?size=500").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.size").exists());
		getWith(token, "/api/products?kind=SACH").andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("MALFORMED_REQUEST"));
	}

	// ----------------------------------------------------------------------------- PostgreSQL: tìm kiếm, mã gõ tay

	@Test
	void nameAndPublisherSearchIgnoresCaseAndVietnameseAccents() throws Exception {
		jdbc.update("update Product set publisher = 'Nhà xuất bản Trẻ' where productID = 'SP11020001'");
		jdbc.update("update Product set publisher = 'NXB Kim Đồng' where productID = 'SP11020002'");

		// "sach" thấy "Sách": không phân biệt hoa thường, gõ có dấu hay không dấu đều được.
		assertThat(search("name={name}", "sach").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020001", "SP11020002", "SP11020003");
		assertThat(search("name={name}", "SACH SAP HET").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020002");
		assertThat(search("name={name}", "khuyen mai").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020001", "SP11020003");
		assertThat(search("name={name}", "Khuyến Mãi Đã").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020003");
		// Bộ gõ tổ hợp (NFD): dấu là kí tự riêng đi sau chữ cái.
		assertThat(search("name={name}", Normalizer.normalize("BÚT BI", Normalizer.Form.NFD)).content())
				.extracting(ProductDto::productId).containsExactly(PEN);
		assertThat(search("publisher={p}", "kim dong").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020002");
		assertThat(search("publisher={p}", "NHA XUAT BAN").content()).extracting(ProductDto::productId)
				.containsExactly("SP11020001");
		// Kí tự đại diện của LIKE được tìm nguyên văn; "[" không còn đặc biệt như trên SQL Server.
		assertThat(search("name={name}", "_").totalElements()).isZero();
		assertThat(search("name={name}", "[").totalElements()).isZero();
		assertThat(search("name={name}", "\\").totalElements()).isZero();
	}

	@Test
	void typedProductIdIgnoresCase() throws Exception {
		// SQL Server cũ so sánh mã không phân biệt hoa thường; PostgreSQL thì có, nên server đưa mã về chữ hoa.
		assertThat(get(PEN.toLowerCase(Locale.ROOT)).productId()).isEqualTo(PEN);
		getWith(token, "/api/products/{id}/stock", "sp21010001").andExpect(status().isOk())
				.andExpect(jsonPath("$[0].storeId").value(STORE));
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/{id}".replace("{id}", "sp21010001"), edit(pen, "Bút bi (sửa)", pen.price()))
				.andExpect(status().isOk()).andExpect(jsonPath("$.productId").value(PEN));
	}

	// ------------------------------------------------------------------------------------------------ ISBN, mã vạch

	private static ProductRequest withCodes(ProductRequest request, String isbn, String barcode) {
		return new ProductRequest(request.name(), request.kind(), request.price(), request.vat(), request.book(),
				request.stationery(), isbn, barcode);
	}

	@Test
	void isbnIsValidatedNormalisedAndStoredAsIsbn13() throws Exception {
		ProductDto created = create(withCodes(bookRequest("The Little Prince", 250_000,
				book(BookOrigin.FOREIGN, BookCategory.LITERATURE)), "0-306-40615-2", "  "));

		assertThat(created.isbn()).isEqualTo("9780306406157");
		assertThat(created.barcode()).isNull();
		assertThat(jdbc.queryForObject("select isbn from Product where productID = ?", String.class,
				created.productId())).isEqualTo("9780306406157");

		ProductRequest bad = withCodes(bookRequest("Sai mã", 10_000, book(BookOrigin.LOCAL, BookCategory.LITERATURE)),
				"9780306406158", "12345");
		postJson(token, "/api/products", bad).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
				.andExpect(jsonPath("$.errors.isbn").value("ISBN 9780306406158 sai số kiểm tra"))
				.andExpect(jsonPath("$.errors.barcode").value("Mã vạch phải có 8, 12, 13 hoặc 14 chữ số (đang có 5)"));
		// Form nhập tay không bắt buộc ISBN, mã vạch (sản phẩm cũ không có): chỉ nhập Excel mới bắt buộc với sách
		assertThat(create(bookRequest("Không mã", 10_000, book(BookOrigin.LOCAL, BookCategory.LITERATURE))).isbn())
				.isNull();
	}

	@Test
	void codesMustBeUniqueAcrossBothColumns() throws Exception {
		ProductDto first = create(withCodes(bookRequest("Bản gốc", 100_000,
				book(BookOrigin.FOREIGN, BookCategory.LITERATURE)), "9780306406157", "8935235226272"));

		// ISBN của sách khác trùng ISBN; mã vạch trùng ISBN (cùng mã quét ở quầy) cũng không được
		postJson(token, "/api/products", withCodes(bookRequest("Bản sao", 90_000,
				book(BookOrigin.FOREIGN, BookCategory.LITERATURE)), "0306406152", null))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.isbn").value("ISBN 9780306406157 đã dùng cho " + first.productId()));
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, null,
				pen("TH0001"), null, "9780306406157")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.barcode").value("Mã vạch 9780306406157 đã dùng cho " + first.productId()));
		postJson(token, "/api/products", new ProductRequest("Bút", ProductKind.STATIONERY, 10_000.0, 8.0, null,
				pen("TH0001"), null, "8935235226272")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.barcode").exists());

		// Sửa sản phẩm giữ mã của chính nó; sửa sản phẩm khác sang mã đó thì bị chặn; bỏ trống là xoá mã
		putJson(token, "/api/products/" + first.productId(), edit(first, "Bản gốc (sửa)", 100_000))
				.andExpect(status().isOk()).andExpect(jsonPath("$.isbn").value("9780306406157"));
		ProductDto pen = get(PEN);
		putJson(token, "/api/products/" + PEN, new ProductRequest(pen.name(), pen.kind(), pen.price(), pen.vat(), null,
				pen.stationery(), null, "8935235226272")).andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.errors.barcode").value("Mã vạch 8935235226272 đã dùng cho " + first.productId()));
		putJson(token, "/api/products/" + first.productId(), withCodes(edit(first, first.name(), 100_000), null, null))
				.andExpect(status().isOk()).andExpect(jsonPath("$.isbn").doesNotExist());
		assertThat(row("select isbn, barcode from Product where productID = ?", first.productId()))
				.containsEntry("isbn", null).containsEntry("barcode", null);
	}

	@Test
	void searchAndLookupFindProductsByIsbnOrBarcode() throws Exception {
		ProductDto book = create(withCodes(bookRequest("Sách có mã", 100_000,
				book(BookOrigin.FOREIGN, BookCategory.LITERATURE)), "9780306406157", null));
		ProductDto gel = create(new ProductRequest("Bút gel", ProductKind.STATIONERY, 25_000.0, 8.0, null,
				pen("TH0002"), null, "8935235226272"));

		assertThat(search("id={id}", "9780306406157").content()).extracting(ProductDto::productId)
				.containsExactly(book.productId());
		assertThat(search("id={id}", "0-306-40615-2").content()).extracting(ProductDto::productId)
				.containsExactly(book.productId());
		assertThat(search("id={id}", "8935235226272").content()).extracting(ProductDto::productId)
				.containsExactly(gel.productId());

		// Quét ở quầy: mã sản phẩm, ISBN (10 hoặc 13 số) hoặc mã vạch
		getWith(token, "/api/products/lookup?code={code}", "978-0-306-40615-7").andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value(book.productId()));
		getWith(token, "/api/products/lookup?code={code}", "0306406152").andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value(book.productId()));
		getWith(token, "/api/products/lookup?code={code}", "8935235226272").andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value(gel.productId()));
		getWith(token, "/api/products/lookup?code={code}", PEN.toLowerCase(Locale.ROOT)).andExpect(status().isOk())
				.andExpect(jsonPath("$.productId").value(PEN));
		getWith(token, "/api/products/lookup?code={code}", "9786041234567").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("PRODUCT_NOT_FOUND"));
		getWith(token, "/api/products/lookup?code={code}", " ").andExpect(status().isNotFound());
	}

	private static int number(Map<String, Object> row, String column) {
		return ((Number) row.get(column)).intValue();
	}
}
