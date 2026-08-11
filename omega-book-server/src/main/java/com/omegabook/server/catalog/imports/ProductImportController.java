package com.omegabook.server.catalog.imports;

import static com.omegabook.common.enums.Permission.PRODUCT_IMPORT;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.ProductImportDto;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;

/**
 * Nhập sản phẩm từ Excel (giai đoạn 9). Tải mẫu, tải file lên, ghi, huỷ cần quyền {@code PRODUCT_IMPORT}; xem lại
 * kết quả, ảnh thu nhỏ, file lỗi: người đã tải file lên hoặc người có quyền đó (service kiểm tra).
 */
@RestController
public class ProductImportController {

	/** Kiểu MIME của file .xlsx. */
	static final MediaType XLSX = MediaType
			.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
	static final String TEMPLATE_FILE_NAME = "mau-nhap-san-pham.xlsx";

	private static final String BY_ID = ApiPaths.PRODUCT_IMPORTS + "/{importId}";

	private final ProductImportService importService;

	public ProductImportController(ProductImportService importService) {
		this.importService = importService;
	}

	/** File mẫu .xlsx (danh sách chọn theo danh mục hiện có, nên tải lại khi có thương hiệu mới). */
	@RequiresPermission(PRODUCT_IMPORT)
	@GetMapping(ApiPaths.PRODUCT_IMPORT_TEMPLATE)
	public ResponseEntity<byte[]> template() {
		return xlsx(TEMPLATE_FILE_NAME, importService.template());
	}

	/** Tải file lên (multipart, phần {@code file}): đọc, kiểm tra, lưu kết quả; chưa thêm sản phẩm nào. */
	@RequiresPermission(PRODUCT_IMPORT)
	@PostMapping(path = ApiPaths.PRODUCT_IMPORTS, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public ProductImportDto upload(@AuthenticationPrincipal Jwt jwt, @RequestParam("file") MultipartFile file) {
		return importService.upload(CurrentEmployee.from(jwt), file);
	}

	@AnyEmployee
	@GetMapping(BY_ID)
	public ProductImportDto get(@AuthenticationPrincipal Jwt jwt, @PathVariable String importId) {
		return importService.get(CurrentEmployee.from(jwt), importId);
	}

	/**
	 * Ảnh hợp lệ thứ {@code position} (0 là ảnh chính) của một dòng.
	 *
	 * @param size cạnh dài tối đa (pixel) của ảnh trả về, mặc định {@value ProductImportService#THUMBNAIL_SIZE};
	 *             0 = ảnh đã kiểm tra nguyên bản
	 */
	@AnyEmployee
	@GetMapping(BY_ID + ApiPaths.ROWS + "/{sheet}/{rowNumber}" + ApiPaths.IMPORT_IMAGES + "/{position}")
	public ResponseEntity<byte[]> image(@AuthenticationPrincipal Jwt jwt, @PathVariable String importId,
			@PathVariable String sheet, @PathVariable int rowNumber, @PathVariable int position,
			@RequestParam(required = false) Integer size) {
		ProductImportService.ImportImage image = importService.image(CurrentEmployee.from(jwt), importId, sheet,
				rowNumber, position, size);
		// Ảnh tạm của một lần nhập không đổi nội dung
		return ResponseEntity.ok().contentType(image.mediaType())
				.cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePrivate()).body(image.data());
	}

	/** Ghi các dòng hợp lệ (mỗi dòng một transaction); trả kết quả cuối cùng của từng dòng. */
	@RequiresPermission(PRODUCT_IMPORT)
	@PostMapping(BY_ID + ApiPaths.COMMIT)
	public ProductImportDto commit(@AuthenticationPrincipal Jwt jwt, @PathVariable String importId) {
		return importService.commit(CurrentEmployee.from(jwt), importId);
	}

	/** File lỗi: các dòng lỗi (lúc kiểm tra và lúc ghi) kèm ảnh và cột "Lỗi", sửa xong tải lên lại được. */
	@AnyEmployee
	@GetMapping(BY_ID + ApiPaths.ERRORS_XLSX)
	public ResponseEntity<byte[]> errors(@AuthenticationPrincipal Jwt jwt, @PathVariable String importId) {
		ProductImportService.ErrorFile file = importService.errors(CurrentEmployee.from(jwt), importId);
		return xlsx(file.fileName(), file.data());
	}

	/** Huỷ lần tải lên chưa ghi (xoá ảnh tạm). */
	@RequiresPermission(PRODUCT_IMPORT)
	@DeleteMapping(BY_ID)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void cancel(@AuthenticationPrincipal Jwt jwt, @PathVariable String importId) {
		importService.cancel(CurrentEmployee.from(jwt), importId);
	}

	private static ResponseEntity<byte[]> xlsx(String fileName, byte[] data) {
		return ResponseEntity.ok().contentType(XLSX)
				.header(HttpHeaders.CONTENT_DISPOSITION,
						ContentDisposition.attachment().filename(fileName, StandardCharsets.UTF_8).build().toString())
				.cacheControl(CacheControl.noStore()).body(data);
	}
}
