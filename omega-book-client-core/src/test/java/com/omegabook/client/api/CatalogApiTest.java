package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class CatalogApiTest {

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> queries = new CopyOnWriteArrayList<>();

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		api = new OmegaBookApi(new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort())));
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
	}

	private static void write(HttpExchange exchange, int status, String contentType, byte[] body) throws IOException {
		exchange.getResponseHeaders().add("Content-Type", contentType);
		exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
		try (OutputStream out = exchange.getResponseBody()) {
			out.write(body);
		}
	}

	private static String pageJson(String content, int page, int totalElements, int totalPages) {
		return "{\"content\":[" + content + "],\"page\":" + page + ",\"size\":200,\"totalElements\":" + totalElements
				+ ",\"totalPages\":" + totalPages + "}";
	}

	@Test
	void productSearchSendsOnlyFilledFiltersEncoded() {
		server.createContext("/api/products", exchange -> {
			queries.add(exchange.getRequestURI().getRawQuery());
			write(exchange, 200, "application/json", pageJson("""
					{"productId":"SP11010001","name":"Giảm 100%","kind":"BOOK","price":154000,"vat":10,
					 "inventory":3,"storeInventory":2,"costPrice":100000,"hasImage":true,
					 "book":{"author":"A","publisher":"B","publishYear":2020,"pageQuantity":100,"hardCover":false,
					         "language":"Tiếng Việt","origin":"LOCAL","category":"LITERATURE"}}
					""", 0, 1, 1).getBytes(StandardCharsets.UTF_8));
		});

		PageResponse<ProductDto> page = api.searchProducts(
				new ProductQuery(" ", "Giảm 100%", ProductKind.BOOK, BookCategory.LITERATURE, null, true), 0, 50);

		String query = queries.get(0);
		assertEquals("name=Gi%E1%BA%A3m%20100%25&kind=BOOK&bookCategory=LITERATURE&outOfStock=true&page=0&size=50",
				query);
		assertEquals("Giảm 100%", URLDecoder.decode(query.split("&")[0].substring(5), StandardCharsets.UTF_8));
		assertEquals(1, page.totalElements());
		ProductDto product = page.content().get(0);
		assertEquals(BookCategory.LITERATURE, product.book().category());
		assertEquals(true, product.hasImage());
		// Phản hồi không có "imageIds" (server bản cũ) vẫn đọc được, danh sách ảnh rỗng thay vì null
		assertEquals(List.of(), product.imageIds());
		assertNull(product.stationery());
	}

	@Test
	void allCustomersFollowsPagesUntilTheLast() {
		server.createContext("/api/customers", exchange -> {
			String query = exchange.getRequestURI().getRawQuery();
			queries.add(query);
			int page = Integer.parseInt(query.replaceAll(".*page=(\\d+).*", "$1"));
			String customer = "{\"customerId\":\"KH" + page + "\",\"name\":\"Khách " + page
					+ "\",\"phoneNumber\":\"090000000" + page + "\",\"score\":0,\"rank\":\"NOTHING\","
					+ "\"defaultCustomer\":false,\"gender\":\"FEMALE\",\"dateOfBirth\":\"1990-01-0" + (page + 1)
					+ "\",\"address\":\"HCM\"}";
			write(exchange, 200, "application/json", pageJson(customer, page, 3, 3).getBytes(StandardCharsets.UTF_8));
		});

		List<CustomerDto> customers = api.allCustomers(new CustomerQuery("khách", null, CustomerRank.NOTHING, null));

		assertEquals(List.of("KH0", "KH1", "KH2"), customers.stream().map(CustomerDto::customerId).toList());
		assertEquals("search=kh%C3%A1ch&rank=NOTHING&page=0&size=200", queries.get(0));
		assertEquals(3, queries.size());
	}

	@Test
	void productImageIsNullWhenProductHasNone() {
		server.createContext("/api/products/SP1/image", exchange -> write(exchange, 404, "application/problem+json",
				"{\"status\":404,\"code\":\"PRODUCT_IMAGE_NOT_FOUND\",\"detail\":\"Không có ảnh\"}"
						.getBytes(StandardCharsets.UTF_8)));
		server.createContext("/api/products/SP2/image",
				exchange -> write(exchange, 200, "image/png", new byte[] { (byte) 0x89, 'P', 'N', 'G' }));

		assertNull(api.productImage("SP1"));
		assertArrayEquals(new byte[] { (byte) 0x89, 'P', 'N', 'G' }, api.productImage("SP2"));
	}

	@Test
	void addProductImageSendsRawBytes() {
		AtomicReference<String> request = new AtomicReference<>();
		AtomicReference<byte[]> body = new AtomicReference<>();
		server.createContext("/api/products/SP1/images", exchange -> {
			request.set(exchange.getRequestMethod() + " " + exchange.getRequestURI().getRawPath() + " "
					+ exchange.getRequestHeaders().getFirst("Content-Type"));
			body.set(exchange.getRequestBody().readAllBytes());
			write(exchange, 201, "application/json", """
					{"imageId":"3f1c2a90-0000-4000-8000-000000000001","position":2,"contentType":"image/jpeg",
					 "sizeBytes":6,"width":40,"height":30}
					""".getBytes(StandardCharsets.UTF_8));
		});

		byte[] jpeg = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 1, 2, 3 };
		ProductImageDto image = api.addProductImage("SP1", jpeg);

		assertEquals("POST /api/products/SP1/images application/octet-stream", request.get());
		assertArrayEquals(jpeg, body.get());
		assertEquals(new ProductImageDto("3f1c2a90-0000-4000-8000-000000000001", 2, "image/jpeg", 6, 40, 30), image);
	}

	@Test
	void imageListDeleteAndReorderUseTheImagePaths() {
		List<String> requests = new CopyOnWriteArrayList<>();
		server.createContext("/api/products/SP1/images", exchange -> {
			String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
			requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI().getRawPath()
					+ (body.isEmpty() ? "" : " " + body.replaceAll("\\s", "")));
			switch (exchange.getRequestMethod()) {
			case "DELETE" -> write(exchange, 204, "application/json", new byte[0]);
			case "GET" -> {
				if (exchange.getRequestURI().getRawPath().endsWith("/images")) {
					write(exchange, 200, "application/json", """
							[{"imageId":"a","position":0,"contentType":"image/png","sizeBytes":10,"width":1,"height":2},
							 {"imageId":"b","position":1,"contentType":"application/octet-stream","sizeBytes":3}]
							""".getBytes(StandardCharsets.UTF_8));
				} else {
					write(exchange, 200, "image/png", new byte[] { (byte) 0x89, 'P', 'N', 'G' });
				}
			}
			default -> write(exchange, 200, "application/json", """
					[{"imageId":"b","position":0,"contentType":"image/png","sizeBytes":10,"width":1,"height":2},
					 {"imageId":"a","position":1,"contentType":"image/png","sizeBytes":10,"width":1,"height":2}]
					""".getBytes(StandardCharsets.UTF_8));
			}
		});

		List<ProductImageDto> images = api.productImages("SP1");
		assertArrayEquals(new byte[] { (byte) 0x89, 'P', 'N', 'G' }, api.productImage("SP1", "a"));
		api.deleteProductImage("SP1", "a");
		List<ProductImageDto> reordered = api.reorderProductImages("SP1", List.of("b", "a"));

		assertEquals(List.of("a", "b"), images.stream().map(ProductImageDto::imageId).toList());
		assertNull(images.get(1).width());
		assertEquals(List.of("b", "a"), reordered.stream().map(ProductImageDto::imageId).toList());
		assertEquals(List.of("GET /api/products/SP1/images", "GET /api/products/SP1/images/a",
				"DELETE /api/products/SP1/images/a", "PUT /api/products/SP1/images/order {\"imageIds\":[\"b\",\"a\"]}"),
				requests);
	}

	@Test
	void validationErrorShowsTheFieldMessage() {
		server.createContext("/api/customers", exchange -> write(exchange, 400, "application/problem+json", """
				{"status":400,"code":"VALIDATION_FAILED","detail":"Dữ liệu gửi lên không hợp lệ",
				 "errors":{"phoneNumber":"Số điện thoại không hợp lệ"}}
				""".getBytes(StandardCharsets.UTF_8)));

		ApiException error = assertThrows(ApiException.class, () -> api.createCustomer(null));
		assertEquals(ApiErrorCode.VALIDATION_FAILED, error.code());
		assertEquals("Số điện thoại không hợp lệ", error.getMessage());
	}
}
