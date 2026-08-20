package com.omegabook.fx.screens.catalog.products;

import static com.omegabook.fx.screens.catalog.CatalogStub.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.fx.screens.catalog.CatalogData;
import com.omegabook.fx.screens.catalog.CatalogStub;
import com.omegabook.fx.screens.catalog.ImageCheck;
import com.omegabook.fx.testing.Fx;

/** Quy tắc của màn hình Sản phẩm: tìm theo mã/tên, kiểm tra biểu mẫu, đọc ảnh, thứ tự gọi API khi lưu ảnh. */
class ProductRulesTest {

	@TempDir
	Path temp;

	@BeforeAll
	static void toolkit() {
		Fx.start();
	}

	@Test
	void searchTextBecomesCodeOrName() {
		assertTrue(ProductSearch.isCode("SP0001"));
		assertTrue(ProductSearch.isCode("sp12"));
		assertTrue(ProductSearch.isCode("978-0-306-40615-7"));
		assertTrue(ProductSearch.isCode("8935001800019"));
		assertFalse(ProductSearch.isCode("Sách 2024"));
		assertFalse(ProductSearch.isCode("1234"), "ít chữ số: tìm theo tên");
		ProductQuery byName = ProductSearch.query(" mắt biếc ", ProductKind.BOOK, BookCategory.LITERATURE, null, true);
		assertEquals("mắt biếc", byName.name());
		assertNull(byName.id());
		assertEquals(BookCategory.LITERATURE, byName.bookCategory());
		assertEquals(Boolean.TRUE, byName.outOfStock());
		ProductQuery byCode = ProductSearch.query("SP0007", ProductKind.BOOK, StationeryType.PEN, "TH01", false);
		assertEquals("SP0007", byCode.id());
		assertNull(byCode.stationeryType(), "danh mục không khớp loại thì bỏ");
		assertNull(byCode.outOfStock());
		assertEquals(9, ProductSearch.categories(ProductKind.BOOK, "Tất cả").size());
		assertEquals(1, ProductSearch.categories(null, "Tất cả").size());
		assertEquals("Văn học", ProductSearch.category(CatalogData.book("SP1", "A", List.of())));
	}

	@Test
	void formChecksUseTheSwingMessages() {
		assertEquals("Tên sản phẩm không được rỗng", ProductEditor.nameError(" "));
		assertEquals("Giá bán phải là số lớn hơn 0 (VD: 86000). Sách nhập đúng giá bìa",
				ProductEditor.priceError(0.0));
		assertNull(ProductEditor.priceError(86000.0));
		assertEquals("VAT phải là số từ 0 đến 100 (VD: 5, 10)", ProductEditor.vatError("120"));
		assertNull(ProductEditor.vatError("0"));
		assertEquals("Năm xuất bản phải là số từ 1900 đến 2026", ProductEditor.publishYearError("2030", 2026));
		assertEquals("Năm xuất bản phải là số từ 1900 đến 2026", ProductEditor.publishYearError("1899", 2026));
		assertNull(ProductEditor.publishYearError("2026", 2026));
		assertEquals("Số trang sách phải là số nguyên lớn hơn 0", ProductEditor.pagesError("0"));
		assertEquals("Trọng lượng phải là số lớn hơn 0 (VD: 5, 10.5)", ProductEditor.weightError("abc"));
		assertNull(ProductEditor.weightError("10,5"));
		assertEquals("Màu sắc văn phòng phẩm không được rỗng và tối đa 255 kí tự",
				ProductEditor.colorError("x".repeat(256)));
		assertNull(ProductEditor.isbnError(""), "bỏ trống được");
		assertNull(ProductEditor.isbnError("0-306-40615-2"));
		assertEquals("ISBN phải có 10 hoặc 13 chữ số (đang có 3)", ProductEditor.isbnError("123"));
		assertTrue(ProductEditor.isbnError("8935001800019").contains("hãy nhập vào ô mã vạch"));
		assertNull(ProductEditor.barcodeError("8935001800019"));
		assertTrue(ProductEditor.barcodeError("8935001800018") != null, "sai số kiểm tra");
		assertEquals("DanhSachSach.xlsx", ProductExport.fileName(ProductKind.BOOK));
		assertEquals("DanhSachVanPhongPham.xlsx", ProductExport.fileName(ProductKind.STATIONERY));
		assertEquals("DanhSachSanPham.xlsx", ProductExport.fileName(null));
	}

	@Test
	void readsChosenFilesAndRejectsBadOnes() throws Exception {
		Path good = CatalogData.pngFile(temp, "a.png", 800, 600);
		Path text = Files.writeString(temp.resolve("b.png"), "không phải ảnh");
		Path big = temp.resolve("c.jpg");
		try (java.io.RandomAccessFile raf = new java.io.RandomAccessFile(big.toFile(), "rw")) {
			raf.setLength(ImageCheck.MAX_BYTES + 1);
		}
		ProductGallery.ReadResult result = ProductGallery.read(List.of(text, big, good, good), 1);
		assertEquals(1, result.accepted().size());
		assertTrue(result.accepted().get(0).loaded(), "đã giải mã sẵn ở luồng nền");
		assertEquals(List.of("b.png: không phải ảnh JPEG, PNG hoặc GIF", "c.jpg: lớn hơn 5 MB"), result.rejected());
		assertEquals(1, result.skipped(), "quá số ảnh còn trống");
		assertArrayEquals(Files.readAllBytes(good), result.accepted().get(0).data());
	}

	@Test
	void savesImagesInTheSwingOrderAndReportsTheFailedStep() throws Exception {
		try (CatalogStub stub = new CatalogStub().install()) {
			AtomicInteger uploads = new AtomicInteger();
			stub.on("PUT", "/api/products/SP0001", (r, p) -> json(CatalogData.book("SP0001", "A", List.of("i1", "i2"))));
			stub.on("GET", "/api/products/SP0001", (r, p) -> json(CatalogData.book("SP0001", "A", List.of("i2", "n1"))));
			stub.on("DELETE", "/api/products/SP0001/images/i1", (r, p) -> CatalogStub.problem(404,
					"PRODUCT_IMAGE_NOT_FOUND", "Ảnh đã bị xoá"));
			stub.on("POST", "/api/products/SP0001/images", (r, p) -> json(new ProductImageDto(
					"n" + uploads.incrementAndGet(), 1, "image/png", r.body().length, 1, 1)));
			stub.on("PUT", "/api/products/SP0001/images/order", (r, p) -> json(List.of()));
			ProductRequest request = new ProductRequest("A", ProductKind.BOOK, 1.0, 0.0, null, null, null, null);

			// Xoá i1 (đã bị xoá ở nơi khác: bỏ qua), giữ i2, thêm ảnh mới ở cuối: đúng thứ tự server, không sắp xếp
			ProductSaver.Result kept = ProductSaver.save(ClientContext.api(), "SP0001", request, List.of("i1", "i2"),
					List.of(new ProductSaver.Slot("i2", null, null), new ProductSaver.Slot(null, "m.png", new byte[] { 1 })));
			assertTrue(kept.complete());
			assertArrayEquals(new String[] { "i2", "n1" }, kept.imageIds());
			assertTrue(stub.requests("PUT", "/api/products/SP0001/images/order").isEmpty());

			// Ảnh mới đặt lên đầu: phải sắp xếp lại
			ProductSaver.Result moved = ProductSaver.save(ClientContext.api(), "SP0001", request, List.of("i2"),
					List.of(new ProductSaver.Slot(null, "m.png", new byte[] { 1 }), new ProductSaver.Slot("i2", null, null)));
			assertTrue(moved.complete());
			assertTrue(stub.requests("PUT", "/api/products/SP0001/images/order").get(0).text().contains("[\"n2\",\"i2\"]"));

			// Không đổi ảnh: chỉ một lần PUT sản phẩm, không gọi API ảnh
			int before = stub.requests().size();
			ProductSaver.save(ClientContext.api(), "SP0001", request, List.of("i2"),
					List.of(new ProductSaver.Slot("i2", null, null)));
			assertEquals(List.of("PUT /api/products/SP0001"), stub.requests().subList(before, stub.requests().size())
					.stream().map(r -> r.method() + " " + r.path()).toList());

			// Tải ảnh lỗi: sản phẩm đã lưu, kết quả ghi bước lỗi
			stub.on("POST", "/api/products/SP0001/images", (r, p) -> CatalogStub.problem(400, "TOO_MANY_IMAGES",
					"Mỗi sản phẩm có tối đa 10 ảnh"));
			ProductSaver.Result failed = ProductSaver.save(ClientContext.api(), "SP0001", request, List.of(),
					List.of(new ProductSaver.Slot(null, "x.png", new byte[] { 1 })));
			assertFalse(failed.complete());
			assertEquals("tải ảnh x.png lên", failed.failedStep());
			assertEquals("SP0001", failed.product().productId());
		}
	}
}
