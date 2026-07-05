package com.omegabook.server.catalog;

import static com.omegabook.common.enums.Permission.*;

import java.io.IOException;
import java.util.List;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.inventory.ProductStockDto;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Paging;
import com.omegabook.server.access.AnyEmployee;
import com.omegabook.server.access.RequiresPermission;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
public class ProductController {

	private final ProductService productService;

	public ProductController(ProductService productService) {
		this.productService = productService;
	}

	@AnyEmployee
	@GetMapping(ApiPaths.PRODUCTS)
	public PageResponse<ProductDto> search(@AuthenticationPrincipal Jwt jwt, @RequestParam(required = false) String id,
			@RequestParam(required = false) String name, @RequestParam(required = false) ProductKind kind,
			@RequestParam(required = false) BookCategory bookCategory,
			@RequestParam(required = false) StationeryType stationeryType,
			@RequestParam(defaultValue = "false") boolean outOfStock, @RequestParam(required = false) String publisher,
			@RequestParam(required = false) String brandId, @RequestParam(defaultValue = "0") int page,
			@RequestParam(defaultValue = "" + Paging.DEFAULT_SIZE) int size) {
		return productService.search(CurrentEmployee.from(jwt),
				new ProductFilter(id, name, kind, bookCategory, stationeryType, outOfStock, publisher, brandId), page,
				size);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.PRODUCTS + "/{productId}")
	public ProductDto product(@AuthenticationPrincipal Jwt jwt, @PathVariable String productId) {
		return productService.get(CurrentEmployee.from(jwt), productId);
	}

	/** Tồn của sản phẩm ở từng cửa hàng. */
	@AnyEmployee
	@GetMapping(ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.STOCK)
	public List<ProductStockDto> stock(@PathVariable String productId) {
		return productService.stock(productId);
	}

	@RequiresPermission(PRODUCT_EDIT)
	@PostMapping(ApiPaths.PRODUCTS)
	@ResponseStatus(HttpStatus.CREATED)
	public ProductDto create(@Valid @RequestBody ProductRequest request) {
		return productService.create(request);
	}

	@RequiresPermission(PRODUCT_EDIT)
	@PutMapping(ApiPaths.PRODUCTS + "/{productId}")
	public ProductDto update(@AuthenticationPrincipal Jwt jwt, @PathVariable String productId,
			@Valid @RequestBody ProductRequest request) {
		return productService.update(CurrentEmployee.from(jwt), productId, request);
	}

	@AnyEmployee
	@GetMapping(ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.IMAGE)
	public ResponseEntity<byte[]> image(@PathVariable String productId) {
		ProductService.ProductImage image = productService.image(productId);
		return ResponseEntity.ok().contentType(image.mediaType()).cacheControl(CacheControl.noCache())
				.body(image.data());
	}

	/**
	 * Ghi ảnh sản phẩm. Thân request là nội dung file ảnh (JPEG/PNG/GIF, tối đa 2 MB); định dạng được nhận diện
	 * theo nội dung, không theo Content-Type. Đọc giới hạn số byte để không giữ file quá lớn trong bộ nhớ.
	 */
	@RequiresPermission(PRODUCT_EDIT)
	@PutMapping(ApiPaths.PRODUCTS + "/{productId}" + ApiPaths.IMAGE)
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void saveImage(@PathVariable String productId, HttpServletRequest request) throws IOException {
		if (request.getContentLengthLong() > ProductService.MAX_IMAGE_BYTES) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE);
		}
		byte[] data = request.getInputStream().readNBytes(ProductService.MAX_IMAGE_BYTES + 1);
		productService.saveImage(productId, data);
	}
}
