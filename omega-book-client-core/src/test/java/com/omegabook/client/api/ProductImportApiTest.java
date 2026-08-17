package com.omegabook.client.api;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

class ProductImportApiTest {

	private static final String IMPORT_JSON = """
			{"importId":"NSP151220260001","fileName":"sach thang 12.xlsx","employeeId":"NV1","employeeName":"An",
			 "status":"VALIDATED","uploadedAt":"2026-12-15T09:00:00","expiresAt":"2026-12-16T09:00:00",
			 "totalRows":3,"validRows":1,"skippedRows":1,"errorRows":1,"warningRows":0,"createdRows":0,"failedRows":0,
			 "rows":[
			  {"sheet":"Sach","rowNumber":2,"kind":"BOOK","outcome":"CREATE","name":"Mắt biếc",
			   "cells":{"isbn":"9786041234567","price":"120000"},"errors":{},"warnings":{},
			   "images":[{"position":0,"contentType":"image/png","sizeBytes":120,"width":40,"height":60}]},
			  {"sheet":"Sach","rowNumber":3,"kind":"BOOK","outcome":"SKIP","name":"Đã có","productId":"SP11020001",
			   "cells":{},"errors":{},"warnings":{},"images":[]},
			  {"sheet":"VanPhongPham","rowNumber":2,"kind":"STATIONERY","outcome":"ERROR","name":"Bút",
			   "cells":{},"errors":{"brand":["Không tìm thấy thương hiệu \\"TH9999\\""]},"warnings":{},"images":[]}
			 ]}
			""";

	private HttpServer server;
	private OmegaBookApi api;
	private final List<String> requests = new CopyOnWriteArrayList<>();

	@TempDir
	Path temp;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
		ApiClient client = new ApiClient(URI.create("http://127.0.0.1:" + server.getAddress().getPort()));
		client.setAccessToken("token-1");
		api = new OmegaBookApi(client);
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

	private void record(HttpExchange exchange) {
		requests.add(exchange.getRequestMethod() + " " + exchange.getRequestURI());
	}

	@Test
	void uploadSendsTheFileAsMultipartWithToken() throws IOException {
		AtomicReference<String> contentType = new AtomicReference<>();
		AtomicReference<String> authorization = new AtomicReference<>();
		AtomicReference<byte[]> body = new AtomicReference<>();
		server.createContext("/api/product-imports", exchange -> {
			record(exchange);
			contentType.set(exchange.getRequestHeaders().getFirst("Content-Type"));
			authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
			body.set(exchange.getRequestBody().readAllBytes());
			write(exchange, 201, "application/json", IMPORT_JSON.getBytes(StandardCharsets.UTF_8));
		});
		byte[] content = new byte[70_000];
		for (int i = 0; i < content.length; i++) {
			content[i] = (byte) i;
		}
		Path file = Files.write(temp.resolve("sach \"thang\" 12.xlsx"), content);

		ProductImportDto result = api.uploadProductImport(file);

		assertEquals(List.of("POST /api/product-imports"), requests);
		assertEquals("Bearer token-1", authorization.get());
		assertTrue(contentType.get().startsWith("multipart/form-data; boundary="));
		String boundary = contentType.get().substring("multipart/form-data; boundary=".length());
		String head = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"sach _thang_ 12.xlsx\""
				+ "\r\nContent-Type: " + OmegaBookApi.XLSX + "\r\n\r\n";
		String tail = "\r\n--" + boundary + "--\r\n";
		byte[] sent = body.get();
		assertEquals(head.length() + content.length + tail.length(), sent.length);
		assertEquals(head, new String(sent, 0, head.length(), StandardCharsets.UTF_8));
		assertArrayEquals(content, java.util.Arrays.copyOfRange(sent, head.length(), head.length() + content.length));
		assertEquals(tail, new String(sent, sent.length - tail.length(), tail.length(), StandardCharsets.UTF_8));

		assertEquals("NSP151220260001", result.importId());
		assertEquals(ProductImportStatus.VALIDATED, result.status());
		ProductImportRowDto skipped = result.rows().get(1);
		assertEquals(ProductImportOutcome.SKIP, skipped.outcome());
		assertEquals("SP11020001", skipped.productId());
		assertEquals(List.of("Không tìm thấy thương hiệu \"TH9999\""), result.rows().get(2).errors().get("brand"));
	}

	@Test
	void fileOverTheLimitIsRefusedBeforeSending() throws IOException {
		server.createContext("/api/product-imports", exchange -> {
			record(exchange);
			write(exchange, 201, "application/json", IMPORT_JSON.getBytes(StandardCharsets.UTF_8));
		});
		Path file = temp.resolve("lon.xlsx");
		try (RandomAccessFile big = new RandomAccessFile(file.toFile(), "rw")) {
			big.setLength(OmegaBookApi.MAX_IMPORT_FILE_BYTES + 1); // file thưa, không tốn đĩa
		}

		IllegalArgumentException error = assertThrows(IllegalArgumentException.class,
				() -> api.uploadProductImport(file));

		assertTrue(error.getMessage().contains("nặng 50,1 MB, tối đa 50 MB"), error.getMessage());
		assertEquals(List.of(), requests);
	}

	@Test
	void serverSizeAndFileErrorsKeepTheirCodes() throws IOException {
		server.createContext("/api/product-imports", exchange -> {
			exchange.getRequestBody().readAllBytes();
			write(exchange, 413, "application/problem+json", """
					{"status":413,"code":"FILE_TOO_LARGE","detail":"File vượt quá 50 MB","maxBytes":52428800}
					""".getBytes(StandardCharsets.UTF_8));
		});
		Path file = Files.write(temp.resolve("a.xlsx"), new byte[] { 1, 2, 3 });

		ApiException error = assertThrows(ApiException.class, () -> api.uploadProductImport(file));

		assertEquals(413, error.status());
		assertTrue(error.is(ApiErrorCode.FILE_TOO_LARGE));
		assertEquals("File vượt quá 50 MB", error.getMessage());
	}

	@Test
	void commitAndCancelUseTheImportPath() {
		server.createContext("/api/product-imports/NSP151220260001", exchange -> {
			record(exchange);
			if (exchange.getRequestMethod().equals("DELETE")) {
				write(exchange, 204, "application/json", new byte[0]);
				return;
			}
			write(exchange, 409, "application/problem+json",
					"{\"status\":409,\"code\":\"IMPORT_ALREADY_COMMITTED\",\"detail\":\"Đã ghi rồi\"}"
							.getBytes(StandardCharsets.UTF_8));
		});

		ApiException error = assertThrows(ApiException.class, () -> api.commitProductImport("NSP151220260001"));
		api.cancelProductImport("NSP151220260001");

		assertTrue(error.is(ApiErrorCode.IMPORT_ALREADY_COMMITTED));
		assertEquals(List.of("POST /api/product-imports/NSP151220260001/commit",
				"DELETE /api/product-imports/NSP151220260001"), requests);
	}

	@Test
	void templateErrorsAndThumbnailsAreDownloadedAsBytes() {
		byte[] xlsx = { 'P', 'K', 3, 4, 9 };
		byte[] png = { (byte) 0x89, 'P', 'N', 'G' };
		server.createContext("/api/product-imports/template", exchange -> {
			record(exchange);
			write(exchange, 200, OmegaBookApi.XLSX, xlsx);
		});
		server.createContext("/api/product-imports/NSP1/errors.xlsx", exchange -> {
			record(exchange);
			write(exchange, 200, OmegaBookApi.XLSX, xlsx);
		});
		server.createContext("/api/product-imports/NSP1/rows", exchange -> {
			record(exchange);
			write(exchange, 200, "image/png", png);
		});

		assertArrayEquals(xlsx, api.productImportTemplate());
		assertArrayEquals(xlsx, api.productImportErrors("NSP1"));
		assertArrayEquals(png, api.productImportImage("NSP1", "VanPhongPham", 7, 2, 240));

		assertEquals(List.of("GET /api/product-imports/template", "GET /api/product-imports/NSP1/errors.xlsx",
				"GET /api/product-imports/NSP1/rows/VanPhongPham/7/images/2?size=240"), requests);
	}

	@Test
	void lookupSendsTheScannedCodeEncoded() {
		server.createContext("/api/products/lookup", exchange -> {
			requests.add(exchange.getRequestURI().getRawQuery());
			write(exchange, 200, "application/json", """
					{"productId":"SP11010001","name":"Mắt biếc","kind":"BOOK","price":120000,"vat":5,"inventory":3,
					 "storeInventory":2,"costPrice":0,"hasImage":false,"isbn":"9786041234567","barcode":null}
					""".getBytes(StandardCharsets.UTF_8));
		});

		ProductDto product = api.productByCode("978-604-1-23456-7");

		assertEquals(List.of("code=978-604-1-23456-7"), requests);
		assertEquals("SP11010001", product.productId());
		assertEquals("9786041234567", product.isbn());
	}

	@Test
	void multipartHeaderValuesCannotBreakTheHeader() {
		assertEquals("a_b_c_d", ApiClient.headerValue("a\"b\\c\nd"));
		assertEquals("Sách tháng 12.xlsx", ApiClient.headerValue("Sách tháng 12.xlsx"));
		assertFalse(ApiClient.headerValue(null).contains("null"));
	}
}
