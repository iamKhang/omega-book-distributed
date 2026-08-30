package com.omegabook.server.catalog.imports;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.Year;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.common.dto.catalog.ProductImportImageDto;
import com.omegabook.common.dto.catalog.ProductImportRowDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductImportColumn;
import com.omegabook.common.enums.ProductImportOutcome;
import com.omegabook.common.enums.ProductImportStatus;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.catalog.ImageFormats;
import com.omegabook.server.catalog.ProductService;
import com.omegabook.server.catalog.imports.CellValues.CellRead;
import com.omegabook.server.catalog.imports.ImportRows.RowData;
import com.omegabook.server.catalog.imports.ImportRows.StoredPicture;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.Picture;
import com.omegabook.server.catalog.imports.ImportWorkbookReader.RawRow;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.GlobalExceptionHandler;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Brand;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductImport;
import com.omegabook.server.domain.ProductImportRow;
import com.omegabook.server.repository.BrandRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ProductImportRepository;
import com.omegabook.server.repository.ProductImportRowRepository;
import com.omegabook.server.repository.ProductRepository;

import jakarta.persistence.EntityManager;
import jakarta.validation.Validator;
import tools.jackson.databind.json.JsonMapper;

/**
 * Nhập sản phẩm từ Excel: tải file lên để kiểm tra (chưa ghi sản phẩm nào), xem lại kết quả, ghi các dòng hợp lệ (mỗi
 * dòng một transaction), tải file lỗi, huỷ, dọn lần nhập quá hạn. Chỉ thêm mới: dòng trùng ISBN hoặc mã vạch với sản
 * phẩm đã có được bỏ qua.
 * <p>
 * Các hàm ghi phải gọi ngoài mọi transaction (dùng {@link TransactionRetry}, mỗi dòng một transaction riêng).
 */
@Service
public class ProductImportService {

	private static final Logger log = LoggerFactory.getLogger(ProductImportService.class);

	/** Cạnh dài mặc định của ảnh thu nhỏ cho lưới xem trước. */
	public static final int THUMBNAIL_SIZE = 160;
	private static final int MAX_THUMBNAIL_SIZE = 1600;
	private static final float THUMBNAIL_QUALITY = 0.85f;
	/** Lần nhập đã ghi mà sau chừng này vẫn còn dòng chờ thêm: máy chủ đã dừng giữa lúc ghi. */
	static final Duration INTERRUPTED_COMMIT_AFTER = Duration.ofHours(1);
	/** Thư mục không ứng với lần nhập nào (tải lên dở) được xoá sau chừng này. */
	static final Duration ORPHAN_DIRECTORY_AFTER = Duration.ofHours(1);
	static final String INTERRUPTED_MESSAGE = "Máy chủ dừng giữa lúc ghi nên dòng này chưa được thêm; hãy nhập lại";
	private static final Pattern SAFE_EXTENSION = Pattern.compile("[a-z0-9]{1,5}");
	private static final Pattern UNSAFE_FILE_NAME = Pattern.compile("[\\p{Cntrl}]");
	private static final int MAX_FILE_NAME = 255;

	/** Kết quả dọn dẹp (để ghi log và kiểm thử). */
	public record CleanupResult(int expired, int interrupted, int directoriesDeleted) {
	}

	/** Ảnh thu nhỏ hoặc ảnh tạm của một dòng. */
	public record ImportImage(byte[] data, MediaType mediaType) {
	}

	/** File lỗi. */
	public record ErrorFile(String fileName, byte[] data) {
	}

	private final ProductImportRepository importRepository;
	private final ProductImportRowRepository rowRepository;
	private final ProductRepository productRepository;
	private final BrandRepository brandRepository;
	private final EmployeeRepository employeeRepository;
	private final ProductService productService;
	private final AccessService accessService;
	private final ImportStaging staging;
	private final ImportedImageSink imageSink;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final TransactionTemplate transactionTemplate;
	private final EntityManager entityManager;
	private final Validator validator;
	private final ImportRows json;
	private final OmegaProperties.ProductImport settings;
	private final SystemSettings systemSettings;
	private final Clock clock;

	public ProductImportService(ProductImportRepository importRepository, ProductImportRowRepository rowRepository,
			ProductRepository productRepository, BrandRepository brandRepository,
			EmployeeRepository employeeRepository, ProductService productService, AccessService accessService,
			ImportStaging staging, ImportedImageSink imageSink, DocumentIds documentIds,
			TransactionRetry transactionRetry, PlatformTransactionManager transactionManager,
			EntityManager entityManager, Validator validator, JsonMapper jsonMapper, OmegaProperties properties,
			SystemSettings systemSettings, Clock clock) {
		this.importRepository = importRepository;
		this.rowRepository = rowRepository;
		this.productRepository = productRepository;
		this.brandRepository = brandRepository;
		this.employeeRepository = employeeRepository;
		this.productService = productService;
		this.accessService = accessService;
		this.staging = staging;
		this.imageSink = imageSink;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
		this.entityManager = entityManager;
		this.validator = validator;
		this.json = new ImportRows(jsonMapper);
		this.settings = properties.productImport();
		this.systemSettings = systemSettings;
		this.clock = clock;
	}

	/** Giới hạn ảnh đọc từ Cài đặt hệ thống mỗi lần dùng (đổi trên màn hình có hiệu lực ngay). */
	private long maxImageBytes() {
		return systemSettings.maxImageBytes();
	}

	private int maxImagesPerProduct() {
		return systemSettings.maxImagesPerProduct();
	}

	private ImportPictures pictures() {
		return new ImportPictures(maxImageBytes(), settings.maxImageEdge(), settings.jpegQuality());
	}

	// ------------------------------------------------------------------------------------------------ file mẫu

	/** File mẫu với danh sách thương hiệu hiện có. */
	public byte[] template() {
		return ImportTemplates.template(brands());
	}

	// ------------------------------------------------------------------------------------------------ tải lên

	/**
	 * Đọc, kiểm tra file và lưu kết quả (chưa thêm sản phẩm nào). Ảnh hợp lệ được lưu vào thư mục tạm của lần nhập.
	 */
	public ProductImportDto upload(CurrentEmployee current, MultipartFile file) {
		long started = System.nanoTime();
		if (file == null || file.isEmpty()) {
			throw ImportWorkbookReader.invalid("Chưa chọn file hoặc file rỗng");
		}
		long maxBytes = settings.maxFileSize().toBytes();
		if (file.getSize() > maxBytes) {
			throw new ApiException(ApiErrorCode.FILE_TOO_LARGE, uploadLimit(maxBytes),
					Map.of("maxBytes", maxBytes));
		}
		String fileName = fileName(file.getOriginalFilename());
		Path uploadDirectory = staging.newUploadDirectory();
		try {
			Path source = uploadDirectory.resolve(".source.xlsx");
			String sha256 = copy(file, source, maxBytes);
			List<RawRow> raw;
			try {
				raw = ImportWorkbookReader.read(source, settings.maxRows(), maxImageBytes(), maxImagesPerProduct());
			} finally {
				Files.deleteIfExists(source);
			}
			long read = System.nanoTime();
			List<Row> rows = check(raw);
			stage(uploadDirectory, rows);
			long checked = System.nanoTime();
			ProductImportDto result = save(current, fileName, sha256, uploadDirectory, rows);
			log.info("Nhập sản phẩm {}: {} dòng ({} hợp lệ, {} bỏ qua, {} lỗi), đọc {} ms, kiểm tra {} ms, lưu {} ms",
					result.importId(), result.totalRows(), result.validRows(), result.skippedRows(),
					result.errorRows(), millis(started, read), millis(read, checked), millis(checked, System.nanoTime()));
			return result;
		} catch (IOException e) {
			throw new ApiException(ApiErrorCode.IMPORT_FILE_INVALID, "Không đọc được file đã tải lên");
		} finally {
			// Còn thư mục tạm nghĩa là chưa lưu được (lỗi): xoá. Lưu được thì thư mục đã đổi tên theo mã lần nhập.
			ImportStaging.deleteTree(uploadDirectory);
		}
	}

	private static long millis(long from, long to) {
		return (to - from) / 1_000_000;
	}

	static String uploadLimit(long maxBytes) {
		return GlobalExceptionHandler.uploadLimitMessage(maxBytes);
	}

	/** Tên file chỉ để hiển thị: bỏ đường dẫn, kí tự điều khiển, cắt độ dài. */
	static String fileName(String original) {
		String name = original == null ? "" : original;
		int slash = Math.max(name.lastIndexOf('/'), name.lastIndexOf('\\'));
		name = Texts.nfc(UNSAFE_FILE_NAME.matcher(name.substring(slash + 1)).replaceAll("")).strip();
		if (name.isEmpty()) {
			name = "san-pham.xlsx";
		}
		return name.length() > MAX_FILE_NAME ? name.substring(name.length() - MAX_FILE_NAME) : name;
	}

	/** Chép file tải lên ra đĩa (POI đọc file nhẹ hơn đọc stream) và tính SHA-256. */
	private static String copy(MultipartFile file, Path target, long maxBytes) throws IOException {
		MessageDigest digest;
		try {
			digest = MessageDigest.getInstance("SHA-256");
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
		long total = 0;
		try (InputStream in = new DigestInputStream(file.getInputStream(), digest);
				OutputStream out = Files.newOutputStream(target)) {
			byte[] buffer = new byte[64 * 1024];
			int n;
			while ((n = in.read(buffer)) > 0) {
				total += n;
				if (total > maxBytes) {
					throw new ApiException(ApiErrorCode.FILE_TOO_LARGE, uploadLimit(maxBytes),
							Map.of("maxBytes", maxBytes));
				}
				out.write(buffer, 0, n);
			}
		}
		return HexFormat.of().formatHex(digest.digest());
	}

	/** Một dòng đang kiểm tra. */
	private static final class Row {

		final RawRow raw;
		final ImportRowChecker.Checked checked;
		final Map<String, List<String>> errors;
		final Map<String, List<String>> warnings = new LinkedHashMap<>();
		final List<StoredPicture> pictures = new ArrayList<>();
		/** Ảnh đã kiểm tra, cùng thứ tự với {@link RawRow#pictures()}; {@code null} nếu ảnh lỗi. */
		final List<ImportPictures.Checked> checkedPictures = new ArrayList<>();
		ProductImportOutcome outcome;
		String productId;

		Row(RawRow raw, ImportRowChecker.Checked checked) {
			this.raw = raw;
			this.checked = checked;
			this.errors = new LinkedHashMap<>(checked.errors());
		}

		String label() {
			return "dòng " + raw.rowNumber() + " sheet " + raw.sheet();
		}
	}

	private List<Row> check(List<RawRow> raw) {
		List<Brand> brands = brands();
		ImportRowChecker checker = new ImportRowChecker(productService, validator, brands, brandKeys(raw, brands),
				Year.now(clock).getValue());
		List<Row> rows = new ArrayList<>(raw.size());
		for (RawRow row : raw) {
			rows.add(new Row(row, checker.check(row)));
		}
		matchExisting(rows);
		Map<String, Object> checkedParts = new HashMap<>();
		for (Row row : rows) {
			if (row.outcome != ProductImportOutcome.SKIP) {
				checkPictures(row, checkedParts);
			}
		}
		markDuplicates(rows);
		warnSimilar(rows);
		for (Row row : rows) {
			if (row.outcome == null) {
				row.outcome = row.errors.isEmpty() ? ProductImportOutcome.CREATE : ProductImportOutcome.ERROR;
			}
		}
		return rows;
	}

	/** Trùng ISBN hoặc mã vạch với sản phẩm đã có: bỏ qua (chức năng nhập chỉ thêm mới). */
	private void matchExisting(List<Row> rows) {
		List<String> codes = rows.stream().flatMap(row -> Stream.of(row.checked.isbn(), row.checked.barcode()))
				.filter(Objects::nonNull).distinct().toList();
		if (codes.isEmpty()) {
			return;
		}
		Map<String, Product> byCode = new HashMap<>();
		for (Product product : productRepository.findByCodes(codes)) {
			Stream.of(product.getIsbn(), product.getBarcode()).filter(Objects::nonNull)
					.forEach(code -> byCode.putIfAbsent(code, product));
		}
		for (Row row : rows) {
			String isbn = row.checked.isbn();
			String barcode = row.checked.barcode();
			Product match = isbn == null ? null : byCode.get(isbn);
			String reason = match == null ? null : "trùng ISBN " + isbn;
			if (match == null && barcode != null && byCode.containsKey(barcode)) {
				match = byCode.get(barcode);
				reason = "trùng mã vạch " + barcode;
			}
			if (match != null) {
				row.outcome = ProductImportOutcome.SKIP;
				row.productId = match.getProductId();
				ImportRows.add(row.warnings, ProductImportColumn.ROW_KEY,
						"Đã có " + match.getProductId() + " (" + reason + "), dòng này được bỏ qua");
			}
		}
	}

	/**
	 * Kiểm tra ảnh của dòng theo quy tắc ảnh sản phẩm; ảnh lỗi làm dòng lỗi. Dòng quá số ảnh cho phép báo lỗi ngay, không
	 * giải mã ảnh nào. Mỗi phần ảnh trong file chỉ kiểm tra (giải mã, thu nhỏ) một lần dù dán ở nhiều chỗ.
	 *
	 * @param checkedParts kết quả theo tên phần ảnh: {@link ImportPictures.Checked} hoặc thông báo lỗi
	 */
	private void checkPictures(Row row, Map<String, Object> checkedParts) {
		List<Picture> list = row.raw.pictures();
		String imagesKey = ImportWorkbookReader.imageColumn(row.raw.kind()).key();
		int maxImages = maxImagesPerProduct();
		boolean tooMany = list.size() > maxImages;
		if (tooMany) {
			ImportRows.add(row.errors, imagesKey, "Có " + list.size() + " ảnh, tối đa " + maxImages
					+ " ảnh mỗi sản phẩm; hãy xoá bớt ảnh");
		}
		for (int i = 0; i < list.size(); i++) {
			Picture picture = list.get(i);
			String prefix = list.size() > 1 ? "Ảnh thứ " + (i + 1) + " (từ trái sang): " : "";
			String error = picture.error();
			ImportPictures.Checked checked = null;
			if (error == null && !tooMany) {
				Object result = picture.part() == null ? null : checkedParts.get(picture.part());
				if (result == null) {
					result = checkPicture(row, picture);
					if (picture.part() != null) {
						checkedParts.put(picture.part(), result);
					}
				}
				if (result instanceof ImportPictures.Checked ok) {
					checked = ok;
				} else {
					error = (String) result;
				}
			}
			if (error != null) {
				ImportRows.add(row.errors, imagesKey, prefix + error);
			}
			row.checkedPictures.add(error == null ? checked : null);
		}
	}

	/** @return {@link ImportPictures.Checked} hoặc thông báo lỗi */
	private Object checkPicture(Row row, Picture picture) {
		try {
			return pictures().check(picture.data(), picture.extension());
		} catch (IllegalArgumentException e) {
			return e.getMessage();
		} catch (RuntimeException e) {
			log.info("Không xử lý được ảnh ở {}: {}", row.label(), e.toString());
			return "Không đọc được ảnh (file ảnh hỏng hoặc không đúng định dạng)";
		}
	}

	/** Hai dòng trong file trùng ISBN hoặc mã vạch (so chéo cả hai cột): lỗi ở mọi dòng liên quan. */
	private static void markDuplicates(List<Row> rows) {
		Map<String, List<Row>> byCode = new LinkedHashMap<>();
		for (Row row : rows) {
			if (row.outcome == ProductImportOutcome.SKIP) {
				continue;
			}
			Stream.of(row.checked.isbn(), row.checked.barcode()).filter(Objects::nonNull).distinct()
					.forEach(code -> byCode.computeIfAbsent(code, k -> new ArrayList<>()).add(row));
		}
		for (Map.Entry<String, List<Row>> entry : byCode.entrySet()) {
			List<Row> same = entry.getValue();
			if (same.size() < 2) {
				continue;
			}
			String code = entry.getKey();
			for (Row row : same) {
				String others = same.stream().filter(other -> other != row)
						.map(other -> other.raw.sheet().equals(row.raw.sheet()) ? "dòng " + other.raw.rowNumber()
								: other.label())
						.collect(Collectors.joining(", "));
				boolean isbn = code.equals(row.checked.isbn());
				String key = isbn ? ProductImportColumn.BOOK_ISBN.key() : ProductImportColumn.BOOK_BARCODE.key();
				ImportRows.add(row.errors, key,
						(isbn ? "ISBN " : "Mã vạch ") + code + " trùng với " + others + " trong file");
			}
		}
	}

	/**
	 * Cùng tên, tác giả, nhà xuất bản (VPP: cùng tên và thương hiệu) với sản phẩm đã có: chỉ cảnh báo. So bằng khoá
	 * {@code omega_name_key} do CSDL tính cho cả hai bên (gấp bằng omega_fold, gộp khoảng trắng), để giá trị trong
	 * file và trong CSDL gấp cùng một cách.
	 */
	private void warnSimilar(List<Row> rows) {
		List<Row> candidates = rows.stream()
				.filter(row -> row.outcome != ProductImportOutcome.SKIP && row.checked.request() != null
						&& row.checked.request().name() != null)
				.toList();
		if (candidates.isEmpty()) {
			return;
		}
		Set<String> texts = new LinkedHashSet<>();
		for (Row row : candidates) {
			var request = row.checked.request();
			texts.add(request.name());
			if (request.book() != null) {
				Stream.of(request.book().author(), request.book().publisher()).filter(Objects::nonNull)
						.forEach(texts::add);
			}
		}
		Map<String, String> keys = new HashMap<>();
		for (Object[] pair : productRepository.nameKeys(json.write(texts))) {
			if (pair[1] != null) {
				keys.put((String) pair[0], (String) pair[1]);
			}
		}
		List<String> nameKeys = candidates.stream().map(row -> keys.get(row.checked.request().name()))
				.filter(Objects::nonNull).distinct().toList();
		if (nameKeys.isEmpty()) {
			return;
		}
		Map<String, String[]> productKeys = new LinkedHashMap<>();
		Map<String, List<String>> byName = new HashMap<>();
		for (Object[] found : productRepository.findNameKeys(nameKeys)) {
			String productId = (String) found[0];
			productKeys.put(productId, new String[] { (String) found[2], (String) found[3] });
			byName.computeIfAbsent((String) found[1], k -> new ArrayList<>()).add(productId);
		}
		if (byName.isEmpty()) {
			return;
		}
		Map<String, Product> products = new HashMap<>();
		productRepository.findByProductIdIn(productKeys.keySet())
				.forEach(product -> products.put(product.getProductId(), product));
		for (Row row : candidates) {
			var request = row.checked.request();
			for (String productId : byName.getOrDefault(keys.get(request.name()), List.of())) {
				Product product = products.get(productId);
				if (product == null || product.getKind() != request.kind()) {
					continue;
				}
				boolean same;
				String what;
				if (request.kind() == ProductKind.BOOK) {
					String[] other = productKeys.get(productId);
					same = request.book() != null && sameKey(keys, request.book().author(), other[0])
							&& sameKey(keys, request.book().publisher(), other[1]);
					what = "cùng tên, tác giả và nhà xuất bản";
				} else {
					same = request.stationery() != null
							&& Objects.equals(Texts.normalizeId(request.stationery().brandId()), product.getBrandId());
					what = "cùng tên và thương hiệu";
				}
				if (same) {
					ImportRows.add(row.warnings, ProductImportColumn.ROW_KEY,
							"Có thể trùng " + product.getProductId() + " (" + what + "); dòng vẫn được thêm");
				}
			}
		}
	}

	/** Giá trị của dòng và khoá của sản phẩm đã có cùng khoá; trống (hoặc chỉ khoảng trắng) bằng trống. */
	private static boolean sameKey(Map<String, String> keys, String text, String productKey) {
		String key = text == null ? null : keys.get(text);
		return Objects.equals(key == null || key.isEmpty() ? null : key,
				productKey == null || productKey.isEmpty() ? null : productKey);
	}

	/**
	 * Ghi ảnh hợp lệ (dòng thêm mới và dòng lỗi) và ảnh gốc của ảnh lỗi (để chèn lại vào file lỗi). Một phần ảnh dán ở
	 * nhiều chỗ chỉ ghi một file (bên nhận ảnh sao chép file, không chuyển đi: xem {@link StagedImage}).
	 */
	private void stage(Path directory, List<Row> rows) {
		Map<String, String> stagedParts = new HashMap<>();
		Map<String, String> sourceParts = new HashMap<>();
		for (Row row : rows) {
			if (row.outcome == ProductImportOutcome.SKIP) {
				continue;
			}
			List<Picture> list = row.raw.pictures();
			for (int i = 0; i < list.size(); i++) {
				Picture picture = list.get(i);
				ImportPictures.Checked checked = row.checkedPictures.get(i);
				String base = row.raw.sheet() + "-" + row.raw.rowNumber() + "-" + i;
				if (checked != null) {
					String file = picture.part() == null ? null : stagedParts.get(picture.part());
					if (file == null) {
						file = base + "." + ImageFormats.extension(checked.type());
						staging.write(directory, file, checked.data());
						if (picture.part() != null) {
							stagedParts.put(picture.part(), file);
						}
					}
					row.pictures.add(new StoredPicture(i, file, checked.type().toString(), checked.data().length,
							checked.width(), checked.height(), null, null, null));
					continue;
				}
				String extension = picture.extension() == null ? null
						: picture.extension().toLowerCase(Locale.ROOT);
				String source = null;
				if (picture.data() != null && extension != null && SAFE_EXTENSION.matcher(extension).matches()
						&& ImportTemplates.pictureType(null, extension) >= 0) {
					source = picture.part() == null ? null : sourceParts.get(picture.part());
					if (source == null) {
						source = base + "-goc." + extension;
						staging.write(directory, source, picture.data());
						if (picture.part() != null) {
							sourceParts.put(picture.part(), source);
						}
					}
				}
				Optional<ImageFormats.Dimensions> dimensions = picture.data() == null ? Optional.empty()
						: safeDimensions(picture.data());
				row.pictures.add(new StoredPicture(i, null, null, picture.size(),
						dimensions.map(ImageFormats.Dimensions::width).orElse(0),
						dimensions.map(ImageFormats.Dimensions::height).orElse(0), source, extension, "error"));
			}
		}
	}

	private static Optional<ImageFormats.Dimensions> safeDimensions(byte[] data) {
		try {
			return ImageFormats.dimensions(data);
		} catch (RuntimeException e) {
			return Optional.empty();
		}
	}

	private ProductImportDto save(CurrentEmployee current, String fileName, String sha256, Path uploadDirectory,
			List<Row> rows) {
		int valid = count(rows, ProductImportOutcome.CREATE);
		int skipped = count(rows, ProductImportOutcome.SKIP);
		int errors = count(rows, ProductImportOutcome.ERROR);
		int warnings = (int) rows.stream()
				.filter(row -> row.outcome == ProductImportOutcome.CREATE && !row.warnings.isEmpty()).count();
		List<String> data = rows.stream()
				.map(row -> json.write(new RowData(row.checked.cells(), row.checked.request()))).toList();
		String importId = transactionRetry.execute(() -> {
			LocalDateTime now = LocalDateTime.now(clock);
			String id = documentIds.next(DocumentIds.Type.PRODUCT_IMPORT, now);
			ProductImport productImport = new ProductImport(id, current.employeeId(), fileName, sha256, now);
			productImport.setValidationCounts(rows.size(), valid, errors, skipped, warnings);
			entityManager.persist(productImport);
			for (int i = 0; i < rows.size(); i++) {
				Row row = rows.get(i);
				ProductImportRow entity = new ProductImportRow(id, row.raw.sheet(), row.raw.rowNumber(),
						row.raw.kind(), data.get(i), row.outcome);
				entity.setErrors(json.writeMessages(row.errors));
				entity.setWarnings(json.writeMessages(row.warnings));
				entity.setProductId(row.productId);
				entity.setImages(row.pictures.isEmpty() ? null : json.write(row.pictures));
				entityManager.persist(entity);
			}
			entityManager.flush();
			staging.moveIntoPlace(uploadDirectory, id);
			return id;
		});
		return transactionTemplate.execute(status -> {
			ProductImport productImport = importRepository.findById(importId).orElseThrow();
			return toDto(productImport, rowRepository.findByImport(importId));
		});
	}

	private static int count(List<Row> rows, ProductImportOutcome outcome) {
		return (int) rows.stream().filter(row -> row.outcome == outcome).count();
	}

	// ------------------------------------------------------------------------------------------------ xem lại

	public ProductImportDto get(CurrentEmployee current, String importId) {
		return transactionTemplate.execute(status -> {
			ProductImport productImport = findVisible(current, importId);
			return toDto(productImport, rowRepository.findByImport(productImport.getImportId()));
		});
	}

	/**
	 * Ảnh hợp lệ thứ {@code index} (0 là ảnh chính) của một dòng, thu nhỏ về cạnh dài {@code size} px (0: ảnh tạm
	 * nguyên bản).
	 */
	public ImportImage image(CurrentEmployee current, String importId, String sheet, int rowNumber, int index,
			Integer size) {
		ProductKind kind = sheet == null ? null : ImportWorkbookReader.kindOf(sheet);
		StoredPicture picture = transactionTemplate.execute(status -> {
			ProductImport productImport = findVisible(current, importId);
			if (kind == null) {
				throw imageNotFound();
			}
			ProductImportRow row = rowRepository
					.findRow(productImport.getImportId(), ImportWorkbookReader.sheetName(kind), rowNumber)
					.orElseThrow(() -> imageNotFound());
			List<StoredPicture> valid = json.validPictures(row);
			if (index < 0 || index >= valid.size()) {
				throw imageNotFound();
			}
			return valid.get(index);
		});
		byte[] data = staging.read(Texts.normalizeId(importId), picture.file()).orElseThrow(
				() -> new ApiException(ApiErrorCode.IMPORT_NOT_FOUND, "Ảnh tạm của lần nhập đã được dọn"));
		int limit = size == null ? THUMBNAIL_SIZE : size;
		if (limit <= 0 || Math.max(picture.width(), picture.height()) <= limit) {
			return new ImportImage(data, MediaType.parseMediaType(picture.contentType()));
		}
		return new ImportImage(ImportPictures.thumbnail(data, Math.min(limit, MAX_THUMBNAIL_SIZE), THUMBNAIL_QUALITY),
				MediaType.IMAGE_JPEG);
	}

	private static ApiException imageNotFound() {
		return new ApiException(ApiErrorCode.IMPORT_NOT_FOUND, "Không tìm thấy ảnh của dòng này");
	}

	// ------------------------------------------------------------------------------------------------ file lỗi

	/** File lỗi: dòng lỗi lúc kiểm tra và lỗi lúc ghi, ảnh gốc, cột "Lỗi". */
	public ErrorFile errors(CurrentEmployee current, String importId) {
		Map<ProductKind, List<ImportTemplates.ErrorRow>> rows = new EnumMap<>(ProductKind.class);
		String id = transactionTemplate.execute(status -> {
			ProductImport productImport = findVisible(current, importId);
			for (ProductImportRow row : rowRepository.findByImport(productImport.getImportId())) {
				if (!row.getOutcome().isError()) {
					continue;
				}
				RowData data = json.data(row);
				Map<String, List<String>> errors = json.messages(row.getErrors());
				List<ImportTemplates.PictureData> list = new ArrayList<>();
				for (StoredPicture picture : json.pictures(row)) {
					String file = picture.file() != null ? picture.file() : picture.source();
					int type = ImportTemplates.pictureType(picture.contentType(), picture.sourceExtension());
					if (file == null || type < 0) {
						continue;
					}
					staging.read(productImport.getImportId(), file).ifPresent(bytes -> list
							.add(new ImportTemplates.PictureData(bytes, type, picture.width(), picture.height())));
				}
				rows.computeIfAbsent(row.getKind(), k -> new ArrayList<>()).add(new ImportTemplates.ErrorRow(
						row.getRowNumber(), data.cells(), errorText(row.getKind(), row.getRowNumber(), errors), list));
			}
			return productImport.getImportId();
		});
		return new ErrorFile(id + "-loi.xlsx", ImportTemplates.errors(brands(), rows));
	}

	/** Nội dung cột "Lỗi": "Dòng 7 file gốc: Giá bìa: ...; Ảnh: ...". */
	static String errorText(ProductKind kind, int rowNumber, Map<String, List<String>> errors) {
		Map<String, String> headers = new HashMap<>();
		for (ProductImportColumn column : ProductImportColumn.of(kind)) {
			headers.put(column.key(), column.header());
		}
		List<String> parts = new ArrayList<>();
		errors.forEach((key, messages) -> {
			String header = headers.get(key);
			for (String message : messages) {
				parts.add(header == null ? message : header + ": " + message);
			}
		});
		return "Dòng " + rowNumber + " file gốc: " + String.join("; ", parts);
	}

	// ------------------------------------------------------------------------------------------------ ghi

	/**
	 * Thêm các dòng hợp lệ, mỗi dòng một transaction (sản phẩm, tồn 0 ở mọi cửa hàng, ảnh). Dòng lỗi lúc ghi (ví dụ
	 * ISBN vừa bị sản phẩm khác dùng) chuyển sang {@code FAILED}, các dòng khác vẫn được thêm. Chỉ người tải lên mới
	 * ghi được, một lần, trong thời hạn.
	 */
	public ProductImportDto commit(CurrentEmployee current, String importId) {
		long started = System.nanoTime();
		String id = Texts.normalizeId(importId);
		ProductImport found = transactionTemplate.execute(status -> findVisible(current, id));
		requireOwner(current, found, "ghi");
		ProductImportStatus refused = transactionTemplate.execute(status -> {
			LocalDateTime now = LocalDateTime.now(clock);
			if (importRepository.claimForCommit(id, now, now.minus(settings.ttl())) == 1) {
				return null;
			}
			ProductImport productImport = importRepository.findById(id).orElseThrow(() -> notFound(id));
			if (productImport.getStatus() == ProductImportStatus.VALIDATED) {
				importRepository.changeStatus(id, ProductImportStatus.VALIDATED, ProductImportStatus.EXPIRED);
				staging.deleteAfterCommit(id);
				return ProductImportStatus.EXPIRED;
			}
			return productImport.getStatus();
		});
		if (refused != null) {
			throw notCommittable(id, refused);
		}
		List<ProductImportRow> rows = transactionTemplate
				.execute(status -> rowRepository.findByImportAndOutcome(id, ProductImportOutcome.CREATE));
		int created = 0;
		int failed = 0;
		for (ProductImportRow row : rows) {
			if (commitRow(current, row)) {
				created++;
			} else {
				failed++;
			}
		}
		ProductImportDto result = transactionTemplate.execute(status -> {
			ProductImport productImport = importRepository.findById(id).orElseThrow(() -> notFound(id));
			productImport.setCommitCounts((int) rowRepository.countByOutcome(id, ProductImportOutcome.CREATED),
					(int) rowRepository.countByOutcome(id, ProductImportOutcome.FAILED));
			return toDto(productImport, rowRepository.findByImport(id));
		});
		log.info("Ghi lần nhập {}: thêm {} sản phẩm, {} dòng lỗi khi ghi, {} ms", id, created, failed,
				millis(started, System.nanoTime()));
		return result;
	}

	/** @return {@code true} nếu đã thêm sản phẩm */
	private boolean commitRow(CurrentEmployee current, ProductImportRow row) {
		ProductImportRow.Key key = new ProductImportRow.Key(row.getImportId(), row.getSheet(), row.getRowNumber());
		try {
			RowData data = json.data(row);
			List<StagedImage> images = new ArrayList<>();
			for (StoredPicture picture : json.validPictures(row)) {
				images.add(new StagedImage(staging.pathOf(row.getImportId(), picture.file()), picture.contentType(),
						picture.sizeBytes(), picture.width(), picture.height(), images.size()));
			}
			productService.create(data.request(), product -> {
				imageSink.attach(product.getProductId(), images, current.employeeId());
				ProductImportRow managed = rowRepository.findById(key).orElseThrow();
				managed.setOutcome(ProductImportOutcome.CREATED);
				managed.setProductId(product.getProductId());
			});
			return true;
		} catch (ApiException e) {
			Map<String, List<String>> errors = new LinkedHashMap<>();
			Map<String, String> fields = FieldErrors.of(e);
			if (fields.isEmpty()) {
				ImportRows.add(errors, ProductImportColumn.ROW_KEY, e.getMessage());
			} else {
				fields.forEach((field, message) -> ImportRows.add(errors,
						ImportRowChecker.columnKey(row.getKind(), field), message));
			}
			markFailed(key, errors);
			return false;
		} catch (RuntimeException e) {
			log.warn("Lỗi khi thêm sản phẩm từ dòng {} sheet {} của lần nhập {}", row.getRowNumber(), row.getSheet(),
					row.getImportId(), e);
			markFailed(key, Map.of(ProductImportColumn.ROW_KEY,
					List.of("Lỗi máy chủ khi thêm sản phẩm của dòng này; các dòng khác không bị ảnh hưởng")));
			return false;
		}
	}

	private void markFailed(ProductImportRow.Key key, Map<String, List<String>> errors) {
		transactionTemplate.executeWithoutResult(status -> {
			ProductImportRow row = rowRepository.findById(key).orElseThrow();
			row.setOutcome(ProductImportOutcome.FAILED);
			row.setErrors(json.writeMessages(errors));
		});
	}

	private static ApiException notCommittable(String importId, ProductImportStatus status) {
		if (status == ProductImportStatus.COMMITTED) {
			return new ApiException(ApiErrorCode.IMPORT_ALREADY_COMMITTED, "Lần nhập " + importId
					+ " đã được ghi rồi (hoặc đang được ghi từ máy khác); hãy xem lại kết quả", Map.of("status",
							status.name()));
		}
		String message = switch (status) {
		case EXPIRED -> "Lần nhập " + importId + " đã quá hạn (kết quả kiểm tra chỉ giữ 24 giờ); hãy tải file lên lại";
		case CANCELLED -> "Lần nhập " + importId + " đã bị huỷ; hãy tải file lên lại";
		default -> "Lần nhập " + importId + " chưa ghi được";
		};
		return new ApiException(ApiErrorCode.IMPORT_NOT_COMMITTABLE, message, Map.of("status", status.name()));
	}

	// ------------------------------------------------------------------------------------------------ huỷ

	/** Huỷ lần nhập chưa ghi và xoá ảnh tạm. Huỷ lại lần đã huỷ, đã hết hạn không báo lỗi. */
	public void cancel(CurrentEmployee current, String importId) {
		String id = Texts.normalizeId(importId);
		ProductImport found = transactionTemplate.execute(status -> findVisible(current, id));
		requireOwner(current, found, "huỷ");
		ProductImportStatus refused = transactionTemplate.execute(status -> {
			if (importRepository.changeStatus(id, ProductImportStatus.VALIDATED, ProductImportStatus.CANCELLED) == 1) {
				staging.deleteAfterCommit(id);
				return null;
			}
			ProductImportStatus now = importRepository.findById(id).orElseThrow(() -> notFound(id)).getStatus();
			return now == ProductImportStatus.COMMITTED ? now : null;
		});
		if (refused != null) {
			throw new ApiException(ApiErrorCode.IMPORT_NOT_COMMITTABLE,
					"Lần nhập " + id + " đã được ghi nên không huỷ được", Map.of("status", refused.name()));
		}
	}

	// ------------------------------------------------------------------------------------------------ dọn dẹp

	/**
	 * Dọn theo giờ: lần nhập quá hạn chưa ghi thành hết hạn, dòng còn chờ của lần ghi bị gián đoạn thành lỗi, xoá
	 * thư mục ảnh tạm không còn dùng (hết hạn, đã huỷ, đã ghi quá {@code keep-files}, tải lên dở).
	 */
	public CleanupResult cleanup() {
		LocalDateTime now = LocalDateTime.now(clock);
		int expired = 0;
		for (ProductImport productImport : importRepository.findByStatusAndUploadedAtBefore(
				ProductImportStatus.VALIDATED, now.minus(settings.ttl()))) {
			Integer changed = transactionTemplate.execute(status -> importRepository
					.changeStatus(productImport.getImportId(), ProductImportStatus.VALIDATED,
							ProductImportStatus.EXPIRED));
			expired += changed == null ? 0 : changed;
		}
		int interrupted = 0;
		for (ProductImport productImport : importRepository.findInterruptedCommits(now.minus(INTERRUPTED_COMMIT_AFTER))) {
			String id = productImport.getImportId();
			transactionTemplate.executeWithoutResult(status -> {
				for (ProductImportRow row : rowRepository.findByImportAndOutcome(id, ProductImportOutcome.CREATE)) {
					row.setOutcome(ProductImportOutcome.FAILED);
					row.setErrors(json.writeMessages(Map.of(ProductImportColumn.ROW_KEY, List.of(INTERRUPTED_MESSAGE))));
				}
				entityManager.flush();
				ProductImport managed = importRepository.findById(id).orElseThrow();
				managed.setCommitCounts((int) rowRepository.countByOutcome(id, ProductImportOutcome.CREATED),
						(int) rowRepository.countByOutcome(id, ProductImportOutcome.FAILED));
			});
			interrupted++;
		}
		int deleted = 0;
		for (Path directory : staging.directories()) {
			if (removable(directory, now)) {
				ImportStaging.deleteTree(directory);
				deleted++;
			}
		}
		if (expired + interrupted + deleted > 0) {
			log.info("Dọn nhập sản phẩm: {} lần hết hạn, {} lần ghi dở, xoá {} thư mục tạm", expired, interrupted,
					deleted);
		}
		return new CleanupResult(expired, interrupted, deleted);
	}

	private boolean removable(Path directory, LocalDateTime now) {
		String name = directory.getFileName().toString();
		java.time.Instant modified = ImportStaging.lastModified(directory).toInstant();
		java.time.Instant instant = clock.instant();
		if (name.startsWith(ImportStaging.UPLOAD_PREFIX) || name.startsWith(".")) {
			return modified.isBefore(instant.minus(settings.ttl()));
		}
		Optional<ProductImport> found = importRepository.findById(name);
		if (found.isEmpty()) {
			return modified.isBefore(instant.minus(ORPHAN_DIRECTORY_AFTER));
		}
		ProductImport productImport = found.get();
		return switch (productImport.getStatus()) {
		case VALIDATED -> false;
		case EXPIRED, CANCELLED -> true;
		case COMMITTED -> productImport.getCommittedAt() != null
				&& productImport.getCommittedAt().isBefore(now.minus(settings.keepFiles()));
		};
	}

	// ------------------------------------------------------------------------------------------------ chung

	private List<Brand> brands() {
		return brandRepository.findAll(Sort.by("brandId"));
	}

	/**
	 * Khoá so tên ({@code omega_name_key} của CSDL, một câu truy vấn) cho tên các thương hiệu và chữ trong ô thương
	 * hiệu của file, để chọn thương hiệu theo tên gấp chữ giống ô tìm kiếm.
	 */
	private Function<String, String> brandKeys(List<RawRow> raw, List<Brand> brands) {
		Set<String> texts = new LinkedHashSet<>();
		brands.stream().map(Brand::getName).filter(Objects::nonNull).forEach(texts::add);
		for (RawRow row : raw) {
			CellRead cell = row.cells().get(ProductImportColumn.STATIONERY_BRAND);
			if (cell != null && cell.text() != null) {
				texts.add(cell.text());
			}
		}
		if (texts.isEmpty()) {
			return text -> null;
		}
		Map<String, String> keys = new HashMap<>();
		for (Object[] pair : productRepository.nameKeys(json.write(texts))) {
			if (pair[1] != null) {
				keys.put((String) pair[0], (String) pair[1]);
			}
		}
		return keys::get;
	}

	/** Người tải lên, hoặc người có quyền nhập sản phẩm, được xem lần nhập. */
	private ProductImport findVisible(CurrentEmployee current, String importId) {
		String id = Texts.normalizeId(importId);
		ProductImport productImport = importRepository.findById(id).orElseThrow(() -> notFound(id));
		if (!productImport.getEmployeeId().equals(current.employeeId())) {
			accessService.require(current, Permission.PRODUCT_IMPORT);
		}
		return productImport;
	}

	private static void requireOwner(CurrentEmployee current, ProductImport productImport, String action) {
		if (!productImport.getEmployeeId().equals(current.employeeId())) {
			throw new ApiException(ApiErrorCode.ACCESS_DENIED, "Chỉ người đã tải file lên (" + productImport
					.getEmployeeId() + ") mới " + action + " được lần nhập " + productImport.getImportId());
		}
	}

	private static ApiException notFound(String importId) {
		return new ApiException(ApiErrorCode.IMPORT_NOT_FOUND, "Không tìm thấy lần nhập " + importId,
				Map.of("importId", importId == null ? "" : importId));
	}

	private ProductImportDto toDto(ProductImport productImport, List<ProductImportRow> rows) {
		String employeeName = employeeRepository.findById(productImport.getEmployeeId()).map(Employee::getName)
				.orElse(null);
		String sameFile = importRepository
				.findFirstBySha256AndStatusAndImportIdNotOrderByCommittedAtDesc(productImport.getSha256(),
						ProductImportStatus.COMMITTED, productImport.getImportId())
				.map(ProductImport::getImportId).orElse(null);
		List<ProductImportRowDto> rowDtos = new ArrayList<>(rows.size());
		for (ProductImportRow row : rows) {
			RowData data = json.data(row);
			List<StoredPicture> valid = json.validPictures(row);
			List<ProductImportImageDto> images = new ArrayList<>(valid.size());
			for (int i = 0; i < valid.size(); i++) {
				StoredPicture picture = valid.get(i);
				images.add(new ProductImportImageDto(i, picture.contentType(), picture.sizeBytes(), picture.width(),
						picture.height()));
			}
			rowDtos.add(new ProductImportRowDto(row.getSheet(), row.getRowNumber(), row.getKind(), row.getOutcome(),
					data.cells().get(ProductImportColumn.BOOK_NAME.key()), data.cells(),
					json.messages(row.getErrors()), json.messages(row.getWarnings()), row.getProductId(), images));
		}
		return new ProductImportDto(productImport.getImportId(), productImport.getFileName(),
				productImport.getEmployeeId(), employeeName, productImport.getStatus(), productImport.getUploadedAt(),
				productImport.getCommittedAt(), productImport.getUploadedAt().plus(settings.ttl()),
				productImport.getTotalRows(), productImport.getValidRows(), productImport.getSkippedRows(),
				productImport.getErrorRows(), productImport.getWarningRows(), productImport.getCreatedRows(),
				productImport.getFailedRows(), sameFile, rowDtos);
	}
}
