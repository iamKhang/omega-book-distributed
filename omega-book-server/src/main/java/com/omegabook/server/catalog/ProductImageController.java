package com.omegabook.server.catalog;

import static com.omegabook.common.enums.Permission.PRODUCT_EDIT;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.UriUtils;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.catalog.ProductImageDto;
import com.omegabook.common.dto.catalog.ProductImageOrderRequest;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.Texts;
import com.omegabook.server.config.OmegaProperties;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;


/** Ảnh sản phẩm: mỗi sản phẩm 1..n ảnh, ảnh đầu tiên (vị trí 0) là ảnh chính. */
@RestController
public class ProductImageController {

	private static final String PRODUCT = ApiPaths.PRODUCTS + "/{productId}";

	/** Ảnh chính có thể đổi: trình duyệt nhớ lời chuyển hướng tối đa chừng này. */
	private static final Duration MAIN_REDIRECT_MAX_AGE = Duration.ofSeconds(60);

	private final ProductImageService imageService;
	private final Duration presignExpiry;
	private final Duration redirectMaxAge;

	public ProductImageController(ProductImageService imageService, OmegaProperties properties) {
		this.imageService = imageService;
		OmegaProperties.S3 s3 = properties.storage().s3();
		this.presignExpiry = s3.presignExpiry();
		// Trình duyệt không được dùng lại lời chuyển hướng khi địa chỉ có chữ ký đã hết hạn
		this.redirectMaxAge = s3.redirectMaxAge().compareTo(s3.presignExpiry()) < 0 ? s3.redirectMaxAge()
				: s3.presignExpiry().dividedBy(2);
	}

	/** Danh sách ảnh theo thứ tự hiển thị (không kèm nội dung). */
	@AnyEmployee
	@GetMapping(PRODUCT + ApiPaths.IMAGES)
	public List<ProductImageDto> images(@PathVariable String productId) {
		return imageService.list(productId);
	}

	/**
	 * Nội dung một ảnh. Nội dung của một mã ảnh không bao giờ đổi nên cho phép cache lâu dài.
	 * <p>
	 * Ảnh lưu trên S3 ({@code omega.storage.type=s3}) và yêu cầu không có header {@code Authorization} (bản web, đăng
	 * nhập bằng cookie): trả {@code 302} tới địa chỉ có chữ ký trên S3, trình duyệt tải thẳng từ đó. Yêu cầu có
	 * {@code Authorization: Bearer} (JavaFX, Swing: HTTP client không theo chuyển hướng) luôn nhận nội dung.
	 */
	@AnyEmployee
	@GetMapping(PRODUCT + ApiPaths.IMAGES + "/{imageId}")
	public ResponseEntity<byte[]> image(@PathVariable String productId, @PathVariable String imageId,
			HttpServletRequest request) {
		if (redirects(request)) {
			Optional<URI> link = imageService.link(productId, imageId, presignExpiry);
			if (link.isPresent()) {
				return redirect(link.get(), redirectMaxAge);
			}
		}
		ProductImageService.ImageContent image = imageService.content(productId, imageId);
		return ResponseEntity.ok().contentType(image.mediaType())
				.cacheControl(CacheControl.maxAge(365, TimeUnit.DAYS).cachePublic().immutable()).body(image.data());
	}

	/**
	 * Nội dung ảnh chính. Ảnh chính có thể đổi bất cứ lúc nào nên không cho cache. Với S3 và bản web: {@code 302} như
	 * {@link #image}, trình duyệt chỉ nhớ lời chuyển hướng trong thời gian ngắn.
	 */
	@AnyEmployee
	@GetMapping(PRODUCT + ApiPaths.IMAGE)
	public ResponseEntity<byte[]> mainImage(@PathVariable String productId, HttpServletRequest request) {
		if (redirects(request)) {
			Optional<URI> link = imageService.mainImageLink(productId, presignExpiry);
			if (link.isPresent()) {
				return redirect(link.get(),
						redirectMaxAge.compareTo(MAIN_REDIRECT_MAX_AGE) < 0 ? redirectMaxAge : MAIN_REDIRECT_MAX_AGE);
			}
		}
		ProductImageService.ImageContent image = imageService.mainImage(productId);
		return ResponseEntity.ok().contentType(image.mediaType()).cacheControl(CacheControl.noCache())
				.body(image.data());
	}

	private boolean redirects(HttpServletRequest request) {
		return imageService.linksAvailable() && request.getHeader(HttpHeaders.AUTHORIZATION) == null;
	}

	/** {@code Cache-Control: private}: lời chuyển hướng chứa địa chỉ có chữ ký, chỉ trình duyệt này được giữ. */
	private static ResponseEntity<byte[]> redirect(URI location, Duration maxAge) {
		return ResponseEntity.status(HttpStatus.FOUND).location(location)
				.cacheControl(CacheControl.maxAge(maxAge).cachePrivate()).build();
	}

	/**
	 * Thêm ảnh vào cuối danh sách. Thân request là nội dung file ảnh (JPEG/PNG/GIF); định dạng được nhận diện theo
	 * nội dung, không theo Content-Type. Chỉ đọc tối đa giới hạn + 1 byte để không giữ file quá lớn trong bộ nhớ.
	 */
	@RequiresPermission(PRODUCT_EDIT)
	@PostMapping(PRODUCT + ApiPaths.IMAGES)
	@Operation(summary = "Thêm ảnh (thân request là nội dung file ảnh)", requestBody = @io.swagger.v3.oas.annotations.parameters.RequestBody(
			required = true, content = @Content(mediaType = "application/octet-stream",
					schema = @Schema(type = "string", format = "binary"))))
	public ResponseEntity<ProductImageDto> add(@AuthenticationPrincipal Jwt jwt, @PathVariable String productId,
			HttpServletRequest request) throws IOException {
		int max = imageService.maxImageBytes();
		if (request.getContentLengthLong() > max) {
			throw imageService.tooLarge();
		}
		byte[] data = request.getInputStream().readNBytes(max + 1);
		if (data.length > max) {
			throw imageService.tooLarge();
		}
		ProductImageDto image = imageService.add(CurrentEmployee.from(jwt), productId, data);
		String id = Texts.normalizeId(productId);
		URI location = URI.create(ApiPaths.PRODUCTS + "/" + UriUtils.encodePathSegment(id, "UTF-8") + ApiPaths.IMAGES
				+ "/" + image.imageId());
		return ResponseEntity.created(location).body(image);
	}

	/** Xoá ảnh; các ảnh sau dồn lên, xoá ảnh chính thì ảnh kế tiếp thành ảnh chính. */
	@RequiresPermission(PRODUCT_EDIT)
	@DeleteMapping(PRODUCT + ApiPaths.IMAGES + "/{imageId}")
	public ResponseEntity<Void> delete(@PathVariable String productId, @PathVariable String imageId) {
		imageService.delete(productId, imageId);
		return ResponseEntity.noContent().build();
	}

	/** Sắp xếp lại: gửi đúng tất cả mã ảnh của sản phẩm theo thứ tự mới, ảnh đầu tiên thành ảnh chính. */
	@RequiresPermission(PRODUCT_EDIT)
	@PutMapping(PRODUCT + ApiPaths.IMAGES_ORDER)
	public List<ProductImageDto> reorder(@PathVariable String productId,
			@Valid @RequestBody ProductImageOrderRequest request) {
		return imageService.reorder(productId, request.imageIds());
	}
}
