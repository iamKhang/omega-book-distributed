package com.omegabook.server.catalog.imports;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.io.ByteArrayInputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Stream;

import org.apache.poi.xssf.usermodel.XSSFPicture;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.catalog.imports.ImportTestFiles.Builder;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.RawRow;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.support.IntegrationTest;

/**
 * Nhập sản phẩm từ Excel qua API: file mẫu, tải lên và kiểm tra, xem ảnh, ghi, file lỗi, quyền, hết hạn, ghi đồng thời,
 * huỷ, dọn dẹp. File dựng trong bộ nhớ từ file mẫu thật; ảnh tạm nằm trong thư mục lưu trữ tạm của test.
 */
class ProductImportIntegrationTest extends IntegrationTest {

	private static final Logger log = LoggerFactory.getLogger(ProductImportIntegrationTest.class);
	private static final MediaType XLSX = ProductImportController.XLSX;

	/** Sản phẩm sẵn có trong test-data.sql. */
	private static final String EXISTING_BOOK = "SP11020001";
	private static final String SIMILAR_BOOK = "SP11020002";
	private static final String EXISTING_ISBN = ImportTestFiles.isbn(900);

	private static final byte[] RED = ImportTestFiles.png(40, 60, Color.RED);
	private static final byte[] BLUE = ImportTestFiles.png(50, 60, Color.BLUE);
	private static final byte[] GIF = ImportTestFiles.gif(30, 30, Color.ORANGE);

	@Autowired
	private ProductImportService importService;

	@Autowired
	private OmegaProperties properties;

	@TempDir
	Path temp;

	private String token;

	@BeforeEach
	void setUp() throws Exception {
		// Dòng ProductImage đã bị test-data.sql xoá, file của test trước là file mồ côi: xoá để đếm được file trên đĩa
		deleteContents(productsDirectory());
		jdbc.update("update Product set isbn = ? where productID = ?", EXISTING_ISBN, EXISTING_BOOK);
		jdbc.update("update Product set author = 'Tô Hoài', publisher = 'NXB Kim Đồng' where productID = ?",
				SIMILAR_BOOK);
		token = login(MANAGER); // cửa hàng trưởng có quyền nhập sản phẩm (V11)
	}

	// ------------------------------------------------------------------------------------------------ trợ giúp

	private ResultActions uploadAs(String as, byte[] file) throws Exception {
		return mvc.perform(multipart(ApiPaths.PRODUCT_IMPORTS)
				.file(new MockMultipartFile("file", "sach-thang-12.xlsx", XLSX.toString(), file))
				.header("Authorization", "Bearer " + as));
	}

	private ProductImportDto upload(byte[] file) throws Exception {
		return read(uploadAs(token, file).andExpect(status().isCreated()).andReturn(), ProductImportDto.class);
	}

	private ResultActions commitAs(String as, String importId) throws Exception {
		return mvc.perform(post(ApiPaths.PRODUCT_IMPORTS + "/{id}" + ApiPaths.COMMIT, importId)
				.header("Authorization", "Bearer " + as));
	}

	private ProductImportDto commit(String importId) throws Exception {
		return read(commitAs(token, importId).andExpect(status().isOk()).andReturn(), ProductImportDto.class);
	}

	private static ProductImportRowDto row(ProductImportDto result, String sheet, int rowNumber) {
		return result.rows().stream().filter(row -> row.sheet().equals(sheet) && row.rowNumber() == rowNumber)
				.findFirst().orElseThrow(() -> new AssertionError("Không có dòng " + rowNumber + " sheet " + sheet));
	}

	private Path stagingOf(String importId) {
		return properties.storage().dir().toAbsolutePath().normalize().resolve(ImportStaging.IMPORTS_DIR)
				.resolve(importId);
	}

	/** Thư mục ảnh sản phẩm ({@code {storage}/products}). */
	private Path productsDirectory() {
		return properties.storage().dir().toAbsolutePath().normalize().resolve("products");
	}

	private static void deleteContents(Path directory) throws java.io.IOException {
		if (!Files.isDirectory(directory)) {
			return;
		}
		try (Stream<Path> paths = Files.walk(directory)) {
			for (Path path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) {
				if (!path.equals(directory)) {
					Files.delete(path);
				}
			}
		}
	}

	/** Ảnh đã gắn vào sản phẩm (ProductImage), theo vị trí; kèm SHA-256 của file trên đĩa. */
	private record StoredImage(int position, String contentType, int width, String createdBy, String sha256) {
	}

	private List<StoredImage> imagesOf(String productId) {
		return jdbc.query("select position, contentType, width, createdBy, fileName from ProductImage "
				+ "where productID = ? order by position", (rs, i) -> {
					Path file = productsDirectory().resolve(productId).resolve(rs.getString("fileName"));
					assertThat(file).isRegularFile();
					try {
						return new StoredImage(rs.getInt("position"), rs.getString("contentType"), rs.getInt("width"),
								rs.getString("createdBy"), sha256(Files.readAllBytes(file)));
					} catch (java.io.IOException e) {
						throw new java.io.UncheckedIOException(e);
					}
				}, productId);
	}

	/** Mọi file trong thư mục ảnh sản phẩm (đường dẫn tương đối "SPxxx/tên"), không có file tạm. */
	private List<String> filesOnDisk() throws java.io.IOException {
		Path root = productsDirectory();
		if (!Files.isDirectory(root)) {
			return List.of();
		}
		try (Stream<Path> paths = Files.walk(root)) {
			return paths.filter(Files::isRegularFile).map(path -> root.relativize(path).toString().replace('\\', '/'))
					.sorted().toList();
		}
	}

	/** File mà các dòng ProductImage trỏ tới (cùng dạng với {@link #filesOnDisk}). */
	private List<String> filesInDatabase() {
		return jdbc.queryForList("select productID || '/' || fileName from ProductImage", String.class).stream()
				.sorted().toList();
	}

	private static String sha256(byte[] data) {
		try {
			return java.util.HexFormat.of()
					.formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(data));
		} catch (java.security.NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	private int productCount() {
		return jdbc.queryForObject("select count(*) from Product", Integer.class);
	}

	/** File có đủ loại dòng: hợp lệ, bỏ qua, trùng trong file, lỗi, cảnh báo, ở cả hai sheet. */
	private static byte[] mixedFile() {
		Builder builder = ImportTestFiles.fromTemplate();
		// Dòng 2: sách hợp lệ, hai ảnh (ảnh đỏ bên trái là ảnh chính, dán sau ảnh xanh)
		builder.row(1, ImportTestFiles.book(ImportTestFiles.isbn(1), "Mắt biếc"));
		builder.pictureInCell(ProductKind.BOOK, 1, BLUE, 90, 150);
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		// Dòng 3: sách chỉ có mã vạch, ảnh lớn được thu nhỏ
		Map<ProductImportColumn, Object> barcodeOnly = ImportTestFiles.book(null, "Cho tôi xin một vé đi tuổi thơ");
		barcodeOnly.put(ProductImportColumn.BOOK_BARCODE, ImportTestFiles.barcode(5));
		barcodeOnly.put(ProductImportColumn.BOOK_PRICE, "95.000đ");
		builder.row(2, barcodeOnly);
		builder.pictureInCell(ProductKind.BOOK, 2, ImportTestFiles.png(2400, 1200, Color.GREEN), 10, 120);
		// Dòng 4: trùng ISBN với sản phẩm đã có: bỏ qua
		builder.row(3, ImportTestFiles.book(EXISTING_ISBN, "Sách đã có"));
		// Dòng 5, 6: trùng ISBN với nhau trong file
		builder.row(4, ImportTestFiles.book(ImportTestFiles.isbn(2), "Bản in thứ nhất"));
		builder.row(5, ImportTestFiles.book(ImportTestFiles.isbn(2), "Bản in thứ hai"));
		// Dòng 7: nhiều lỗi, ảnh BMP
		Map<ProductImportColumn, Object> bad = ImportTestFiles.book("9786040000001", "Sách lỗi");
		bad.remove(ProductImportColumn.BOOK_AUTHOR);
		bad.put(ProductImportColumn.BOOK_PRICE, "12.5");
		bad.put(ProductImportColumn.BOOK_VAT, 7);
		bad.put(ProductImportColumn.BOOK_PUBLISH_YEAR, 1800);
		bad.put(ProductImportColumn.BOOK_CATEGORY, "Truyện tranh");
		builder.row(6, bad);
		builder.pictureInCell(ProductKind.BOOK, 6, ImportTestFiles.bmp(20, 20), 10, 60);
		// Dòng 8: giống sách đã có (tên, tác giả, NXB, khác hoa thường): chỉ cảnh báo
		Map<ProductImportColumn, Object> similar = ImportTestFiles.book(ImportTestFiles.isbn(4), "sách SẮP hết hàng");
		similar.put(ProductImportColumn.BOOK_AUTHOR, "TÔ HOÀI");
		similar.put(ProductImportColumn.BOOK_PUBLISHER, "nxb kim đồng");
		builder.row(7, similar);

		// Văn phòng phẩm dòng 2: hợp lệ, ảnh GIF; dòng 3: không mã vạch, thương hiệu theo tên; dòng 4: lỗi
		Map<ProductImportColumn, Object> gel = ImportTestFiles.stationery(ImportTestFiles.barcode(10), "Bút gel");
		gel.put(ProductImportColumn.STATIONERY_BRAND, "TH0002 - Deli");
		builder.row(1, gel);
		builder.pictureInCell(ProductKind.STATIONERY, 1, GIF, 10, 60);
		Map<ProductImportColumn, Object> notebook = ImportTestFiles.stationery(null, "Vở 200 trang");
		notebook.put(ProductImportColumn.STATIONERY_TYPE, "Sản phẩm về giấy");
		notebook.put(ProductImportColumn.STATIONERY_BRAND, "thiên long");
		builder.row(2, notebook);
		Map<ProductImportColumn, Object> broken = ImportTestFiles.stationery(null, "Thước kẻ");
		broken.put(ProductImportColumn.STATIONERY_BRAND, "TH9999 - Không có");
		broken.put(ProductImportColumn.STATIONERY_WEIGHT, "nặng");
		builder.row(3, broken);
		return builder.bytes();
	}

	// ------------------------------------------------------------------------------------------------ file mẫu

	@Test
	void templateDownloadHasCurrentBrandsAndDropDowns() throws Exception {
		MvcResult result = getWith(token, ApiPaths.PRODUCT_IMPORT_TEMPLATE).andExpect(status().isOk())
				.andExpect(header().string("Content-Type", XLSX.toString()))
				.andExpect(header().string("Content-Disposition",
						org.hamcrest.Matchers.containsString("mau-nhap-san-pham.xlsx")))
				.andReturn();

		try (XSSFWorkbook workbook = new XSSFWorkbook(
				new ByteArrayInputStream(result.getResponse().getContentAsByteArray()))) {
			assertThat(ImportWorkbookReader.templateVersion(workbook)).isEqualTo(ImportWorkbookReader.TEMPLATE_VERSION);
			assertThat(workbook.getName(ImportTemplates.LIST_BRAND).getRefersToFormula()).isEqualTo("DanhMuc!$F$2:$F$3");
			XSSFSheet lists = workbook.getSheet("DanhMuc");
			assertThat(lists.getRow(1).getCell(5).getStringCellValue()).isEqualTo("TH0001 - Thiên Long");
			assertThat(lists.getRow(2).getCell(5).getStringCellValue()).isEqualTo("TH0002 - Deli");
			assertThat(workbook.getSheet("Sach").getDataValidations()).hasSize(5);
			assertThat(workbook.getSheet("VanPhongPham").getDataValidations()).hasSize(3);
		}
	}

	// ------------------------------------------------------------------------------------------------ tải lên

	@Test
	void uploadChecksEveryRowWithoutAddingProducts() throws Exception {
		int before = productCount();

		ProductImportDto result = upload(mixedFile());

		assertThat(result.importId()).matches("NSP\\d{12}"); // NSP + ngày (ddMMyyyy) + 4 số
		assertThat(result.status()).isEqualTo(ProductImportStatus.VALIDATED);
		assertThat(result.fileName()).isEqualTo("sach-thang-12.xlsx");
		assertThat(result.employeeId()).isEqualTo(MANAGER);
		assertThat(result.employeeName()).isEqualTo("Lê Hoàng Khang");
		assertThat(result.expiresAt()).isEqualTo(result.uploadedAt().plusHours(24));
		assertThat(result.totalRows()).isEqualTo(10);
		assertThat(result.validRows()).isEqualTo(5);
		assertThat(result.skippedRows()).isEqualTo(1);
		assertThat(result.errorRows()).isEqualTo(4);
		assertThat(result.warningRows()).isEqualTo(1);
		assertThat(result.rows()).extracting(ProductImportRowDto::sheet).containsExactly("Sach", "Sach", "Sach", "Sach",
				"Sach", "Sach", "Sach", "VanPhongPham", "VanPhongPham", "VanPhongPham");
		assertThat(productCount()).isEqualTo(before); // chưa thêm sản phẩm nào

		ProductImportRowDto valid = row(result, "Sach", 2);
		assertThat(valid.outcome()).isEqualTo(ProductImportOutcome.CREATE);
		assertThat(valid.kind()).isEqualTo(ProductKind.BOOK);
		assertThat(valid.name()).isEqualTo("Mắt biếc");
		assertThat(valid.cells()).containsEntry("isbn", ImportTestFiles.isbn(1)).containsEntry("price", "120000");
		assertThat(valid.errors()).isEmpty();
		// Ảnh theo thứ tự trái sang phải: ảnh đỏ (40 px) là ảnh chính
		assertThat(valid.images()).extracting(image -> image.position(), image -> image.width()).containsExactly(
				org.assertj.core.groups.Tuple.tuple(0, 40), org.assertj.core.groups.Tuple.tuple(1, 50));
		assertThat(valid.images()).allSatisfy(image -> assertThat(image.contentType()).isEqualTo("image/png"));

		ProductImportRowDto resized = row(result, "Sach", 3);
		assertThat(resized.outcome()).isEqualTo(ProductImportOutcome.CREATE);
		assertThat(resized.images()).singleElement().satisfies(image -> {
			assertThat(image.contentType()).isEqualTo("image/jpeg");
			assertThat(image.width()).isEqualTo(1600);
			assertThat(image.height()).isEqualTo(800);
		});

		ProductImportRowDto skipped = row(result, "Sach", 4);
		assertThat(skipped.outcome()).isEqualTo(ProductImportOutcome.SKIP);
		assertThat(skipped.productId()).isEqualTo(EXISTING_BOOK);
		assertThat(skipped.warnings().get("row")).singleElement().asString()
				.isEqualTo("Đã có " + EXISTING_BOOK + " (trùng ISBN " + EXISTING_ISBN + "), dòng này được bỏ qua");

		assertThat(row(result, "Sach", 5).errors().get("isbn")).singleElement().asString()
				.isEqualTo("ISBN " + ImportTestFiles.isbn(2) + " trùng với dòng 6 trong file");
		assertThat(row(result, "Sach", 6).errors().get("isbn")).singleElement().asString().contains("dòng 5");

		ProductImportRowDto bad = row(result, "Sach", 7);
		assertThat(bad.outcome()).isEqualTo(ProductImportOutcome.ERROR);
		assertThat(bad.errors()).containsOnlyKeys("isbn", "author", "publishYear", "category", "price", "vat",
				"images");
		assertThat(bad.errors().get("isbn")).singleElement().asString().contains("sai số kiểm tra");
		assertThat(bad.errors().get("author")).containsExactly("Chưa nhập Tác giả");
		assertThat(bad.errors().get("publishYear")).singleElement().asString().contains("từ 1900");
		assertThat(bad.errors().get("price")).singleElement().asString().contains("số nguyên đồng");
		assertThat(bad.errors().get("images")).containsExactly("Chỉ nhận ảnh JPEG, PNG hoặc GIF (đang là DIB)");
		assertThat(bad.images()).isEmpty();

		ProductImportRowDto similar = row(result, "Sach", 8);
		assertThat(similar.outcome()).isEqualTo(ProductImportOutcome.CREATE);
		assertThat(similar.warnings().get("row")).singleElement().asString().contains("Có thể trùng " + SIMILAR_BOOK);

		ProductImportRowDto gel = row(result, "VanPhongPham", 2);
		assertThat(gel.outcome()).isEqualTo(ProductImportOutcome.CREATE);
		assertThat(gel.kind()).isEqualTo(ProductKind.STATIONERY);
		assertThat(gel.images()).singleElement().satisfies(image -> assertThat(image.contentType()).isEqualTo("image/gif"));
		assertThat(row(result, "VanPhongPham", 3).outcome()).isEqualTo(ProductImportOutcome.CREATE);
		ProductImportRowDto broken = row(result, "VanPhongPham", 4);
		assertThat(broken.errors()).containsOnlyKeys("brand", "weight");
		assertThat(broken.errors().get("brand")).singleElement().asString().contains("TH9999");

		// Ảnh đã kiểm tra nằm trong thư mục tạm của lần nhập
		try (Stream<Path> files = Files.list(stagingOf(result.importId()))) {
			assertThat(files.map(path -> path.getFileName().toString()).toList()).contains("Sach-2-0.png",
					"Sach-2-1.png", "Sach-3-0.jpg", "VanPhongPham-2-0.gif", "Sach-7-0-goc.dib");
		}
	}

	@Test
	void thumbnailsAreServedFromTheStagingFolder() throws Exception {
		ProductImportDto result = upload(mixedFile());
		String images = ApiPaths.PRODUCT_IMPORTS + "/{id}" + ApiPaths.ROWS + "/{sheet}/{row}" + ApiPaths.IMPORT_IMAGES
				+ "/{position}";

		// Ảnh nhỏ hơn cỡ thu nhỏ: trả nguyên ảnh
		byte[] main = getWith(token, images, result.importId(), "Sach", 2, 0).andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "image/png")).andReturn().getResponse()
				.getContentAsByteArray();
		assertThat(main).isEqualTo(RED);
		// Ảnh lớn: thu nhỏ về 160 px (mặc định), hoặc cỡ yêu cầu
		byte[] thumbnail = getWith(token, images + "?size=200", result.importId(), "sach", 3, 0)
				.andExpect(status().isOk()).andExpect(header().string("Content-Type", "image/jpeg")).andReturn()
				.getResponse().getContentAsByteArray();
		assertThat(com.omegabook.server.catalog.ImageFormats.dimensions(thumbnail))
				.hasValue(new com.omegabook.server.catalog.ImageFormats.Dimensions(200, 100));
		getWith(token, images, result.importId(), "VanPhongPham", 2, 0).andExpect(status().isOk())
				.andExpect(header().string("Content-Type", "image/gif"));

		getWith(token, images, result.importId(), "Sach", 2, 2).andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMPORT_NOT_FOUND"));
		getWith(token, images, result.importId(), "Sach", 7, 0).andExpect(status().isNotFound());
		getWith(token, images, result.importId(), "KhongCo", 2, 0).andExpect(status().isNotFound());
	}

	// ------------------------------------------------------------------------------------------------ ghi

	@Test
	void commitAddsValidRowsWithStockAtEveryStoreAndImagesInOrder() throws Exception {
		ProductImportDto uploaded = upload(mixedFile());
		int before = productCount();

		ProductImportDto result = commit(uploaded.importId());

		assertThat(result.status()).isEqualTo(ProductImportStatus.COMMITTED);
		assertThat(result.committedAt()).isNotNull();
		assertThat(result.createdRows()).isEqualTo(5);
		assertThat(result.failedRows()).isZero();
		assertThat(productCount()).isEqualTo(before + 5);
		assertThat(result.rows()).filteredOn(row -> row.outcome() == ProductImportOutcome.CREATED).hasSize(5)
				.allSatisfy(row -> assertThat(row.productId()).isNotNull());
		// Dòng lỗi, dòng bỏ qua giữ nguyên
		assertThat(row(result, "Sach", 4).outcome()).isEqualTo(ProductImportOutcome.SKIP);
		assertThat(row(result, "Sach", 7).outcome()).isEqualTo(ProductImportOutcome.ERROR);

		ProductImportRowDto book = row(result, "Sach", 2);
		// Sách trong nước, văn học: tiền tố như thêm tay
		assertThat(book.productId()).matches("SP1101\\d{4}");
		Map<String, Object> stored = row("select name, isbn, barcode, price, VAT, author, inventory, costPrice "
				+ "from Product where productID = ?", book.productId());
		assertThat(stored.get("name")).isEqualTo("Mắt biếc");
		assertThat(stored.get("isbn")).isEqualTo(ImportTestFiles.isbn(1));
		assertThat(stored.get("barcode")).isNull();
		assertThat(((Number) stored.get("price")).doubleValue()).isEqualTo(120000);
		assertThat(((Number) stored.get("VAT")).doubleValue()).isEqualTo(5);
		assertThat(stored.get("author")).isEqualTo("Nguyễn Nhật Ánh");
		assertThat(((Number) stored.get("inventory")).intValue()).isZero();
		assertThat(jdbc.queryForObject("select count(*) from StockLevel where productID = ? and onHand = 0",
				Integer.class, book.productId())).isEqualTo(2);
		assertThat(jdbc.queryForObject("select barcode from Product where productID = ?", String.class,
				row(result, "Sach", 3).productId())).isEqualTo(ImportTestFiles.barcode(5));
		assertThat(row(result, "VanPhongPham", 2).productId()).matches("SP2001\\d{4}");
		assertThat(jdbc.queryForObject("select brandID from Product where productID = ?", String.class,
				row(result, "VanPhongPham", 3).productId())).isEqualTo("TH0001");
		assertThat(jdbc.queryForObject("select price from Product where productID = ?", Double.class,
				row(result, "VanPhongPham", 2).productId())).isEqualTo(5000);

		// Ảnh gắn theo đúng thứ tự (ảnh chính trước), do người tải lên, file nằm trong thư mục của sản phẩm
		assertThat(imagesOf(book.productId())).extracting(StoredImage::position, StoredImage::contentType,
				StoredImage::createdBy, StoredImage::sha256).containsExactly(
						org.assertj.core.groups.Tuple.tuple(0, "image/png", MANAGER, sha256(RED)),
						org.assertj.core.groups.Tuple.tuple(1, "image/png", MANAGER, sha256(BLUE)));
		assertThat(imagesOf(row(result, "Sach", 3).productId())).singleElement().satisfies(image -> {
			assertThat(image.width()).isEqualTo(1600);
			assertThat(image.contentType()).isEqualTo("image/jpeg");
		});
		assertThat(imagesOf(row(result, "VanPhongPham", 2).productId())).singleElement()
				.satisfies(image -> assertThat(image.sha256()).isEqualTo(sha256(GIF)));
		assertThat(imagesOf(row(result, "VanPhongPham", 3).productId())).isEmpty();
		// Sản phẩm trả về có mã ảnh, ảnh chính tải được như ảnh thêm tay
		ProductDto created = read(getWith(token, ApiPaths.PRODUCTS + "/{id}", book.productId())
				.andExpect(status().isOk()).andReturn(), ProductDto.class);
		assertThat(created.imageIds()).hasSize(2);
		assertThat(getWith(token, ApiPaths.PRODUCTS + "/{id}" + ApiPaths.IMAGE, book.productId())
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray()).isEqualTo(RED);
		// Không có file thừa (file tạm, file của dòng không được thêm); ảnh tạm của lần nhập vẫn còn (sao chép)
		assertThat(filesOnDisk()).isEqualTo(filesInDatabase()).hasSize(result.rows().stream()
				.filter(row -> row.outcome() == ProductImportOutcome.CREATED).mapToInt(row -> row.images().size()).sum());
		assertThat(stagingOf(result.importId()).resolve("Sach-2-0.png")).isRegularFile();

		// Xem lại sau khi ghi: kết quả giống hệt
		ProductImportDto again = read(getWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + uploaded.importId())
				.andExpect(status().isOk()).andReturn(), ProductImportDto.class);
		assertThat(again.createdRows()).isEqualTo(5);
		assertThat(row(again, "Sach", 2).productId()).isEqualTo(book.productId());
	}

	@Test
	void secondCommitIsRefusedAndSameFileIsRecognised() throws Exception {
		byte[] file = mixedFile();
		ProductImportDto first = upload(file);
		commit(first.importId());

		commitAs(token, first.importId()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_ALREADY_COMMITTED"));
		deleteWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + first.importId()).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NOT_COMMITTABLE"));

		// Tải lại đúng file đó: báo đã ghi ở lần trước, các dòng đã thêm giờ thành bỏ qua
		ProductImportDto second = upload(file);
		assertThat(second.sameFileImportId()).isEqualTo(first.importId());
		assertThat(second.skippedRows()).isEqualTo(5);
		// Dòng không có mã nào không so được: vẫn thêm mới, kèm cảnh báo trùng tên và thương hiệu
		assertThat(second.validRows()).isEqualTo(1);
		ProductImportRowDto noCode = row(second, "VanPhongPham", 3);
		assertThat(noCode.outcome()).isEqualTo(ProductImportOutcome.CREATE);
		assertThat(noCode.warnings().get("row")).singleElement().asString().contains("cùng tên và thương hiệu");

		// Ghi lần thứ hai: vẫn chỉ ra lần đã ghi trước đó (không phải chính nó)
		ProductImportDto committed = commit(second.importId());
		assertThat(committed.sameFileImportId()).isEqualTo(first.importId());
		ProductImportDto viewed = read(getWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + second.importId())
				.andExpect(status().isOk()).andReturn(), ProductImportDto.class);
		assertThat(viewed.sameFileImportId()).isEqualTo(first.importId());
		assertThat(first.sameFileImportId()).isNull();
	}

	@Test
	void sharedPicturesAreCheckedAndStagedOnceAndRowsWithTooManyPicturesAreNotDecoded() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		builder.row(1, ImportTestFiles.book(ImportTestFiles.isbn(11), "Sách một"));
		builder.row(2, ImportTestFiles.book(ImportTestFiles.isbn(12), "Sách hai"));
		builder.row(3, ImportTestFiles.book(ImportTestFiles.isbn(13), "Sách ba"));
		// Một ảnh lớn (phải thu nhỏ) dán ở dòng 2, dòng 3 và 11 lần ở dòng 4
		byte[] large = ImportTestFiles.png(2400, 1200, Color.GREEN);
		XSSFSheet sheet = builder.sheet(ProductKind.BOOK);
		org.apache.poi.xssf.usermodel.XSSFDrawing drawing = sheet.createDrawingPatriarch();
		int index = builder.workbook.addPicture(large, org.apache.poi.ss.usermodel.Workbook.PICTURE_TYPE_PNG);
		int column = Builder.column(ProductImportColumn.BOOK_IMAGES);
		for (int[] placement : new int[][] { { 1, 0 }, { 2, 0 }, { 3, 0 }, { 3, 1 }, { 3, 2 }, { 3, 3 }, { 3, 4 },
				{ 3, 5 }, { 3, 6 }, { 3, 7 }, { 3, 8 }, { 3, 9 }, { 3, 10 } }) {
			int x = 5 + placement[1] * 12;
			drawing.createPicture(new org.apache.poi.xssf.usermodel.XSSFClientAnchor(
					x * org.apache.poi.util.Units.EMU_PER_PIXEL, (int) (10 * org.apache.poi.util.Units.EMU_PER_POINT),
					(x + 10) * org.apache.poi.util.Units.EMU_PER_PIXEL,
					(int) (70 * org.apache.poi.util.Units.EMU_PER_POINT), column, placement[0], column, placement[0]),
					index);
		}

		ProductImportDto result = upload(builder.bytes());

		assertThat(row(result, "Sach", 2).images()).singleElement()
				.satisfies(image -> assertThat(image.width()).isEqualTo(1600));
		assertThat(row(result, "Sach", 3).images()).singleElement()
				.satisfies(image -> assertThat(image.width()).isEqualTo(1600));
		ProductImportRowDto tooMany = row(result, "Sach", 4);
		assertThat(tooMany.outcome()).isEqualTo(ProductImportOutcome.ERROR);
		assertThat(tooMany.errors().get("images"))
				.containsExactly("Có 11 ảnh, tối đa 10 ảnh mỗi sản phẩm; hãy xoá bớt ảnh");
		assertThat(tooMany.images()).isEmpty();
		// Một file ảnh đã thu nhỏ cho cả hai dòng, một file ảnh gốc cho dòng lỗi (để dựng file lỗi)
		try (Stream<Path> files = Files.list(stagingOf(result.importId()))) {
			assertThat(files.map(path -> path.getFileName().toString()).sorted().toList())
					.containsExactly("Sach-2-0.jpg", "Sach-4-0-goc.png");
		}

		ProductImportDto committed = commit(result.importId());
		// Hai sản phẩm dùng chung một ảnh tạm: mỗi sản phẩm có bản sao riêng
		List<String> shas = new ArrayList<>();
		for (int rowNumber : new int[] { 2, 3 }) {
			assertThat(imagesOf(row(committed, "Sach", rowNumber).productId())).singleElement().satisfies(image -> {
				assertThat(image.width()).isEqualTo(1600);
				shas.add(image.sha256());
			});
		}
		assertThat(shas.get(0)).isEqualTo(shas.get(1));
		assertThat(filesOnDisk()).hasSize(2).isEqualTo(filesInDatabase());
		assertThat(stagingOf(result.importId()).resolve("Sach-2-0.jpg")).isRegularFile();
	}

	@Test
	void similarNamesAreComparedWithTheDatabaseFoldOnBothSides() throws Exception {
		// Tên cũ có hai khoảng trắng; tên nước ngoài có chữ mà chỉ unaccent đổi (ø -> o)
		jdbc.update("update Product set name = 'Sách  sắp   hết hàng' where productID = ?", SIMILAR_BOOK);
		Builder builder = ImportTestFiles.fromTemplate();
		Map<ProductImportColumn, Object> spaced = ImportTestFiles.book(ImportTestFiles.isbn(21), "sách sắp hết hàng");
		spaced.put(ProductImportColumn.BOOK_AUTHOR, "Tô  Hoài");
		spaced.put(ProductImportColumn.BOOK_PUBLISHER, "NXB Kim Đồng");
		builder.row(1, spaced);
		Map<ProductImportColumn, Object> nordic = ImportTestFiles.book(ImportTestFiles.isbn(22), "Sorensen");
		nordic.put(ProductImportColumn.BOOK_AUTHOR, "Tô Hoài");
		nordic.put(ProductImportColumn.BOOK_PUBLISHER, "NXB Kim Đồng");
		builder.row(2, nordic);
		Map<ProductImportColumn, Object> otherAuthor = ImportTestFiles.book(ImportTestFiles.isbn(23),
				"Sách sắp hết hàng");
		otherAuthor.put(ProductImportColumn.BOOK_AUTHOR, "Tác giả khác");
		otherAuthor.put(ProductImportColumn.BOOK_PUBLISHER, "NXB Kim Đồng");
		builder.row(3, otherAuthor);

		byte[] file = builder.bytes();
		ProductImportDto first = upload(file);

		assertThat(row(first, "Sach", 2).warnings().get("row")).singleElement().asString()
				.contains("Có thể trùng " + SIMILAR_BOOK);
		assertThat(row(first, "Sach", 3).warnings()).isEmpty();
		assertThat(row(first, "Sach", 4).warnings()).isEmpty();

		jdbc.update("update Product set name = 'Sørensen' where productID = ?", SIMILAR_BOOK);
		ProductImportDto second = upload(file);
		assertThat(row(second, "Sach", 2).warnings()).isEmpty();
		assertThat(row(second, "Sach", 3).warnings().get("row")).singleElement().asString()
				.contains("Có thể trùng " + SIMILAR_BOOK);
	}

	@Test
	void twelveDigitBarcodeFromANumericCellIsAnErrorBecauseALeadingZeroMayBeLost() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		String ean = ImportTestFiles.withCheckDigit("012345678901");
		Map<ProductImportColumn, Object> pen = ImportTestFiles.stationery(null, "Bút chì");
		pen.put(ProductImportColumn.STATIONERY_BARCODE, Long.parseLong(ean)); // ô số: mất số 0 ở đầu
		pen.put(ProductImportColumn.STATIONERY_WEIGHT, "1.200");
		builder.row(1, pen);
		Map<ProductImportColumn, Object> text = ImportTestFiles.stationery(ean, "Bút chì ô Text");
		text.put(ProductImportColumn.STATIONERY_WEIGHT, "1.200");
		builder.row(2, text);

		ProductImportDto result = upload(builder.bytes());

		assertThat(row(result, "VanPhongPham", 2).errors().get("barcode")).singleElement().asString()
				.contains("có thể đã mất số 0 ở đầu");
		assertThat(row(result, "VanPhongPham", 3).outcome()).isEqualTo(ProductImportOutcome.CREATE);
		String productId = row(commit(result.importId()), "VanPhongPham", 3).productId();
		assertThat(jdbc.queryForObject("select barcode from Product where productID = ?", String.class, productId))
				.isEqualTo(ean);
		assertThat(jdbc.queryForObject("select weight from Product where productID = ?", Double.class, productId))
				.isEqualTo(1200);
	}

	@Test
	void errorWorkbookHasOnlyBadRowsWithTheirPicturesAndAnErrorColumn() throws Exception {
		ProductImportDto result = upload(mixedFile());

		MvcResult response = getWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + result.importId() + ApiPaths.ERRORS_XLSX)
				.andExpect(status().isOk()).andExpect(header().string("Content-Type", XLSX.toString()))
				.andExpect(header().string("Content-Disposition",
						org.hamcrest.Matchers.containsString(result.importId() + "-loi.xlsx")))
				.andReturn();
		byte[] file = response.getResponse().getContentAsByteArray();

		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(file))) {
			XSSFSheet books = workbook.getSheet("Sach");
			int errorColumn = ProductImportColumn.of(ProductKind.BOOK).size();
			assertThat(books.getRow(0).getCell(errorColumn).getStringCellValue()).isEqualTo("Lỗi");
			assertThat(books.getLastRowNum()).isEqualTo(3); // dòng 5, 6, 7 của file gốc
			assertThat(books.getRow(1).getCell(errorColumn).getStringCellValue())
					.isEqualTo("Dòng 5 file gốc: ISBN: ISBN " + ImportTestFiles.isbn(2) + " trùng với dòng 6 trong file");
			assertThat(books.getRow(3).getCell(errorColumn).getStringCellValue()).startsWith("Dòng 7 file gốc: ")
					.contains("Tác giả: Chưa nhập Tác giả").contains("Ảnh: Chỉ nhận ảnh JPEG");
			assertThat(books.getDrawingPatriarch().getShapes()).filteredOn(XSSFPicture.class::isInstance).hasSize(1);
			XSSFSheet stationery = workbook.getSheet("VanPhongPham");
			assertThat(stationery.getLastRowNum()).isEqualTo(1);
			assertThat(stationery.getRow(1).getCell(Builder.column(ProductImportColumn.STATIONERY_NAME))
					.getStringCellValue()).isEqualTo("Thước kẻ");
		}
		// Sửa file lỗi rồi tải lên lại được: cùng mẫu, ảnh gốc nằm lại trong ô Ảnh
		List<RawRow> reread = ImportWorkbookReader.read(ImportTestFiles.write(temp, file), 1000, 5L * 1024 * 1024);
		assertThat(reread).extracting(RawRow::rowNumber).containsExactly(2, 3, 4, 2);
		assertThat(reread.get(2).pictures()).singleElement().satisfies(picture -> {
			assertThat(picture.error()).isNull();
			assertThat(picture.extension()).isEqualTo("dib");
		});
	}

	@Test
	void imageFailureAfterTheFirstCopyRollsBackTheRowAndDeletesTheCopiedFiles() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		builder.row(1, ImportTestFiles.book(ImportTestFiles.isbn(21), "Sách mất ảnh thứ hai"));
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		builder.pictureInCell(ProductKind.BOOK, 1, BLUE, 90, 150);
		builder.row(2, ImportTestFiles.book(ImportTestFiles.isbn(22), "Sách đủ ảnh"));
		builder.pictureInCell(ProductKind.BOOK, 2, GIF, 10, 60);
		ProductImportDto uploaded = upload(builder.bytes());
		assertThat(uploaded.validRows()).isEqualTo(2);
		// Ảnh tạm thứ hai của dòng 2 mất (ví dụ bị xoá tay) sau khi ảnh thứ nhất đã được chép
		Files.delete(stagingOf(uploaded.importId()).resolve("Sach-2-1.png"));
		int before = productCount();

		ProductImportDto result = commit(uploaded.importId());

		ProductImportRowDto failed = row(result, "Sach", 2);
		assertThat(failed.outcome()).isEqualTo(ProductImportOutcome.FAILED);
		assertThat(failed.errors().get("row")).singleElement().asString().contains("không còn trên máy chủ");
		ProductImportRowDto ok = row(result, "Sach", 3);
		assertThat(ok.outcome()).isEqualTo(ProductImportOutcome.CREATED);
		assertThat(productCount()).isEqualTo(before + 1);
		// Bản sao ảnh đỏ của dòng lỗi bị xoá khi transaction rollback; chỉ còn ảnh của dòng thêm được
		assertThat(imagesOf(ok.productId())).singleElement()
				.satisfies(image -> assertThat(image.sha256()).isEqualTo(sha256(GIF)));
		assertThat(filesOnDisk()).hasSize(1).isEqualTo(filesInDatabase());
	}

	@Test
	void rowTakenByAnotherProductBeforeCommitFailsAloneAndGoesToTheErrorFile() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		builder.row(1, ImportTestFiles.book(ImportTestFiles.isbn(11), "Sách bị giành ISBN"));
		builder.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		builder.row(2, ImportTestFiles.book(ImportTestFiles.isbn(12), "Sách thêm được"));
		ProductImportDto uploaded = upload(builder.bytes());
		assertThat(uploaded.validRows()).isEqualTo(2);
		// Trong lúc chờ ghi, nhân viên khác thêm tay một sách cùng ISBN
		ProductDto taken = read(postJson(login(STAFF), ApiPaths.PRODUCTS, new ProductRequest("Sách thêm tay",
				ProductKind.BOOK, 50000.0, 5.0, new com.omegabook.common.dto.catalog.BookDetails("A", "B", 2020, null,
						100, false, "Tiếng Việt", null, com.omegabook.common.enums.BookOrigin.LOCAL,
						com.omegabook.common.enums.BookCategory.LITERATURE),
				null, ImportTestFiles.isbn(11), null)).andExpect(status().isCreated()).andReturn(), ProductDto.class);

		ProductImportDto result = commit(uploaded.importId());

		assertThat(result.status()).isEqualTo(ProductImportStatus.COMMITTED);
		assertThat(result.createdRows()).isEqualTo(1);
		assertThat(result.failedRows()).isEqualTo(1);
		ProductImportRowDto failed = row(result, "Sach", 2);
		assertThat(failed.outcome()).isEqualTo(ProductImportOutcome.FAILED);
		assertThat(failed.productId()).isNull();
		assertThat(failed.errors().get("isbn")).containsExactly(
				"ISBN " + ImportTestFiles.isbn(11) + " đã dùng cho " + taken.productId());
		assertThat(row(result, "Sach", 3).outcome()).isEqualTo(ProductImportOutcome.CREATED);
		// Sản phẩm lỗi không được thêm, ảnh không được gắn
		assertThat(jdbc.queryForObject("select count(*) from ProductImage", Integer.class)).isZero();
		assertThat(filesOnDisk()).isEmpty();
		assertThat(jdbc.queryForObject("select count(*) from Product where isbn = ?", Integer.class,
				ImportTestFiles.isbn(11))).isEqualTo(1);

		byte[] errors = getWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + uploaded.importId() + ApiPaths.ERRORS_XLSX)
				.andExpect(status().isOk()).andReturn().getResponse().getContentAsByteArray();
		try (XSSFWorkbook workbook = new XSSFWorkbook(new ByteArrayInputStream(errors))) {
			XSSFSheet books = workbook.getSheet("Sach");
			assertThat(books.getLastRowNum()).isEqualTo(1);
			assertThat(books.getRow(1).getCell(ProductImportColumn.of(ProductKind.BOOK).size()).getStringCellValue())
					.contains("đã dùng cho " + taken.productId());
			assertThat(books.getDrawingPatriarch().getShapes()).filteredOn(XSSFPicture.class::isInstance).hasSize(1);
		}
	}

	@Test
	void concurrentCommitsOfOneImportAddEachProductOnce() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		for (int i = 1; i <= 5; i++) {
			builder.row(i, ImportTestFiles.book(ImportTestFiles.isbn(20 + i), "Sách đồng thời " + i));
		}
		String importId = upload(builder.bytes()).importId();
		int before = productCount();
		CurrentEmployee manager = new CurrentEmployee(MANAGER, null);
		CountDownLatch start = new CountDownLatch(1);
		Callable<Object> commit = () -> {
			start.await();
			try {
				return importService.commit(manager, importId);
			} catch (ApiException e) {
				return e;
			}
		};
		ExecutorService executor = Executors.newFixedThreadPool(2);
		List<Object> outcomes = new ArrayList<>();
		try {
			Future<Object> first = executor.submit(commit);
			Future<Object> second = executor.submit(commit);
			start.countDown();
			outcomes.add(first.get());
			outcomes.add(second.get());
		} finally {
			executor.shutdownNow();
		}

		assertThat(outcomes).filteredOn(ProductImportDto.class::isInstance).singleElement()
				.satisfies(o -> assertThat(((ProductImportDto) o).createdRows()).isEqualTo(5));
		assertThat(outcomes).filteredOn(ApiException.class::isInstance).singleElement()
				.satisfies(o -> assertThat(((ApiException) o).getCode()).isEqualTo(ApiErrorCode.IMPORT_ALREADY_COMMITTED));
		assertThat(productCount()).isEqualTo(before + 5);
	}

	// ------------------------------------------------------------------------------------------------ quyền

	@Test
	void importNeedsPermissionAndOnlyTheUploaderCommits() throws Exception {
		String staff = login(STAFF);
		String admin = login(ADMIN);
		byte[] file = mixedFile();

		getWith(staff, ApiPaths.PRODUCT_IMPORT_TEMPLATE).andExpect(status().isForbidden());
		uploadAs(staff, file).andExpect(status().isForbidden());
		String importId = upload(file).importId();

		// Người không có quyền không xem được lần nhập của người khác; quản trị xem được
		getWith(staff, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isForbidden());
		getWith(staff, ApiPaths.PRODUCT_IMPORTS + "/" + importId + ApiPaths.ERRORS_XLSX)
				.andExpect(status().isForbidden());
		getWith(admin, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isOk());
		commitAs(staff, importId).andExpect(status().isForbidden());
		// Có quyền nhưng không phải người tải lên: không ghi, không huỷ hộ
		commitAs(admin, importId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"))
				.andExpect(jsonPath("$.detail").value(org.hamcrest.Matchers.containsString("Chỉ người đã tải file lên")));
		deleteWith(admin, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isForbidden());
		getWith(token, ApiPaths.PRODUCT_IMPORTS + "/NSP0000000000").andExpect(status().isNotFound())
				.andExpect(jsonPath("$.code").value("IMPORT_NOT_FOUND"));

		// Quản trị tự tải lên thì tự ghi được
		ProductImportDto own = read(uploadAs(admin, file).andExpect(status().isCreated()).andReturn(),
				ProductImportDto.class);
		commitAs(admin, own.importId()).andExpect(status().isOk());
	}

	@Test
	void invalidFilesAreRejectedAsAWhole() throws Exception {
		uploadAs(token, "không phải excel".getBytes()).andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.code").value("IMPORT_FILE_INVALID"));
		uploadAs(token, new byte[0]).andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.code").value("IMPORT_FILE_INVALID"));
		Builder noPrice = ImportTestFiles.fromTemplate().row(1, ImportTestFiles.book(ImportTestFiles.isbn(1), "A"));
		XSSFSheet books = noPrice.sheet(ProductKind.BOOK);
		books.getRow(0).removeCell(books.getRow(0).getCell(Builder.column(ProductImportColumn.BOOK_PRICE)));
		uploadAs(token, noPrice.bytes()).andExpect(status().isUnprocessableEntity())
				.andExpect(jsonPath("$.detail").value("Sheet Sach thiếu cột bắt buộc: Giá bìa *"))
				.andExpect(jsonPath("$.problems[0]").value("Sheet Sach thiếu cột bắt buộc: Giá bìa *"));
		// Không để lại thư mục tạm nào của lần tải lên lỗi
		try (Stream<Path> directories = Files.list(stagingOf("x").getParent())) {
			assertThat(directories.map(path -> path.getFileName().toString()))
					.noneMatch(name -> name.startsWith(ImportStaging.UPLOAD_PREFIX));
		}
	}

	// ------------------------------------------------------------------------------------------------ hạn, huỷ, dọn

	@Test
	void expiredImportCannotBeCommitted() throws Exception {
		String importId = upload(mixedFile()).importId();
		jdbc.update("update ProductImport set uploadedAt = uploadedAt - interval '25 hours' where importID = ?",
				importId);

		commitAs(token, importId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NOT_COMMITTABLE"))
				.andExpect(jsonPath("$.status").value("EXPIRED"));

		assertThat(jdbc.queryForObject("select status from ProductImport where importID = ?", String.class, importId))
				.isEqualTo("EXPIRED");
		assertThat(stagingOf(importId)).doesNotExist();
		assertThat(filesOnDisk()).isEmpty();
	}

	@Test
	void cancelRemovesStagedPicturesAndBlocksCommit() throws Exception {
		String importId = upload(mixedFile()).importId();
		assertThat(stagingOf(importId)).isDirectory();

		deleteWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isNoContent());

		assertThat(stagingOf(importId)).doesNotExist();
		commitAs(token, importId).andExpect(status().isConflict())
				.andExpect(jsonPath("$.code").value("IMPORT_NOT_COMMITTABLE"))
				.andExpect(jsonPath("$.status").value("CANCELLED"));
		deleteWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isNoContent());
		getWith(token, ApiPaths.PRODUCT_IMPORTS + "/" + importId).andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("CANCELLED"));
	}

	@Test
	void cleanupExpiresOldImportsFailsInterruptedCommitsAndRemovesStaleFolders() throws Exception {
		Builder small = ImportTestFiles.fromTemplate().row(1, ImportTestFiles.book(ImportTestFiles.isbn(31), "A"));
		small.pictureInCell(ProductKind.BOOK, 1, RED, 10, 60);
		byte[] file = small.bytes();
		String expired = upload(file).importId();
		String committed = upload(file).importId();
		commit(committed);
		String interrupted = upload(ImportTestFiles.fromTemplate()
				.row(1, ImportTestFiles.book(ImportTestFiles.isbn(32), "B")).bytes()).importId();
		String fresh = upload(ImportTestFiles.fromTemplate()
				.row(1, ImportTestFiles.book(ImportTestFiles.isbn(33), "C")).bytes()).importId();
		jdbc.update("update ProductImport set uploadedAt = uploadedAt - interval '25 hours' where importID = ?",
				expired);
		jdbc.update("update ProductImport set committedAt = committedAt - interval '25 hours' where importID = ?",
				committed);
		// Máy chủ dừng giữa lúc ghi: đã nhận ghi 2 giờ trước, dòng vẫn chờ thêm
		jdbc.update("update ProductImport set status = 'COMMITTED', committedAt = uploadedAt - interval '2 hours' "
				+ "where importID = ?", interrupted);
		Path imports = stagingOf(fresh).getParent();
		FileTime old = FileTime.from(Instant.now().minus(25, ChronoUnit.HOURS));
		Path abandonedUpload = Files.createDirectory(imports.resolve(ImportStaging.UPLOAD_PREFIX + "bo-do"));
		Files.setLastModifiedTime(abandonedUpload, old);
		Path unknown = Files.createDirectory(imports.resolve("NSP9912310001"));
		Files.setLastModifiedTime(unknown, old);

		ProductImportService.CleanupResult cleanup = importService.cleanup();

		assertThat(cleanup.expired()).isEqualTo(1);
		assertThat(cleanup.interrupted()).isEqualTo(1);
		assertThat(cleanup.directoriesDeleted()).isEqualTo(4);
		assertThat(stagingOf(expired)).doesNotExist();
		assertThat(stagingOf(committed)).doesNotExist();
		assertThat(abandonedUpload).doesNotExist();
		assertThat(unknown).doesNotExist();
		assertThat(stagingOf(fresh)).isDirectory();
		assertThat(stagingOf(interrupted)).isDirectory();
		assertThat(jdbc.queryForObject("select status from ProductImport where importID = ?", String.class, expired))
				.isEqualTo("EXPIRED");
		assertThat(row("select outcome, errors from ProductImportRow where importID = ?", interrupted))
				.containsEntry("outcome", "FAILED").satisfies(r -> assertThat(String.valueOf(r.get("errors")))
						.contains(ProductImportService.INTERRUPTED_MESSAGE));
		assertThat(row("select failedRows, createdRows from ProductImport where importID = ?", interrupted))
				.containsEntry("failedRows", 1).containsEntry("createdRows", 0);
		// Chạy lại không còn gì để làm
		assertThat(importService.cleanup()).isEqualTo(new ProductImportService.CleanupResult(0, 0, 0));
		assertThatThrownBy(() -> importService.commit(new CurrentEmployee(MANAGER, null), expired))
				.isInstanceOf(ApiException.class).hasMessageContaining("quá hạn");
	}

	// ------------------------------------------------------------------------------------------------ hiệu năng

	@Test
	void thousandRowsWithPicturesAreCheckedAndCommittedInReasonableTime() throws Exception {
		Builder builder = ImportTestFiles.fromTemplate();
		for (int i = 1; i <= 1000; i++) {
			builder.row(i, ImportTestFiles.book(ImportTestFiles.isbn(1000 + i), "Sách số " + i));
			builder.pictureInCell(ProductKind.BOOK, i, ImportTestFiles.png(60, 80, new Color(i * 7919 % 0xFFFFFF)), 10,
					70);
		}
		long started = System.nanoTime();
		byte[] file = builder.bytes();
		long built = System.nanoTime();

		ProductImportDto uploaded = upload(file);
		long checked = System.nanoTime();
		ProductImportDto committed = commit(uploaded.importId());
		long done = System.nanoTime();

		log.info("Hiệu năng nhập 1.000 dòng có ảnh: file {} KB dựng {} ms, tải lên + kiểm tra {} ms, ghi {} ms",
				file.length / 1024, (built - started) / 1_000_000, (checked - built) / 1_000_000,
				(done - checked) / 1_000_000);
		assertThat(uploaded.validRows()).isEqualTo(1000);
		assertThat(uploaded.rows()).allSatisfy(row -> assertThat(row.images()).hasSize(1));
		assertThat(committed.createdRows()).isEqualTo(1000);
		assertThat(jdbc.queryForObject("select count(*) from ProductImage", Integer.class)).isEqualTo(1000);
		assertThat(filesOnDisk()).hasSize(1000);
		// Client chờ tối đa 5 phút mỗi yêu cầu
		assertThat((checked - built) / 1_000_000_000).isLessThan(120);
		assertThat((done - checked) / 1_000_000_000).isLessThan(120);
	}
}
