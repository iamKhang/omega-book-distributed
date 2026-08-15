package com.omegabook.server.catalog;

import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Brand;
import com.omegabook.server.domain.Product;
import com.omegabook.server.repository.BrandRepository;
import com.omegabook.server.repository.ProductRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;

/** Quản lý sản phẩm: tra cứu, thêm, sửa, ảnh. */
@Service
public class ProductService {

	/** Ảnh lớn nhất được tải lên (ảnh hiện có trong CSDL tối đa khoảng 0,5 MB). */
	static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;

	private final ProductRepository productRepository;
	private final BrandRepository brandRepository;
	private final ProductImageStore imageStore;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public ProductService(ProductRepository productRepository, BrandRepository brandRepository,
			ProductImageStore imageStore, CatalogMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock) {
		this.productRepository = productRepository;
		this.brandRepository = brandRepository;
		this.imageStore = imageStore;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<ProductDto> search(ProductFilter filter, int page, int size) {
		var pageable = Paging.of(page, size, Sort.by("productId"));
		return Paging.toResponse(productRepository.findAll(matching(filter), pageable), this::toDtos);
	}

	@Transactional(readOnly = true)
	public ProductDto get(String productId) {
		return toDtos(List.of(find(productId))).get(0);
	}

	public ProductDto create(ProductRequest request) {
		validate(request);
		return transactionRetry.execute(() -> {
			String prefix = request.kind() == ProductKind.BOOK
					? CatalogIds.bookPrefix(request.book().origin(), request.book().category())
					: CatalogIds.stationeryPrefix(request.stationery().type());
			String id = SequentialIds.next(prefix,
					productRepository.findMaxId(prefix, CatalogIds.length(prefix)));
			Product product = request.kind() == ProductKind.BOOK ? Product.newBook(id, bookFields(request.book()))
					: Product.newStationery(id, stationeryFields(request.stationery()));
			product.setCommon(request.name().trim(), request.costPrice(), request.vat(),
					ProductPricing.price(request.kind(), bookOrigin(request), request.costPrice(), request.vat()));
			product.setInitialInventory(request.inventory());
			entityManager.persist(product);
			entityManager.flush();
			return toDtos(List.of(product)).get(0);
		});
	}

	/**
	 * Sửa sản phẩm. Không đổi được loại (mã sản phẩm mã hóa loại). Giá bán chỉ tính lại khi giá nhập, VAT
	 * hoặc nguồn gốc sách thay đổi, để việc sửa tên/mô tả không làm đổi giá đang bán.
	 */
	public ProductDto update(String productId, ProductRequest request) {
		validate(request);
		if (request.expectedInventory() == null) {
			throw FieldErrors.invalid("expectedInventory", "Thiếu số lượng tồn lúc mở sản phẩm");
		}
		return transactionRetry.execute(() -> {
			Product product = find(productId);
			if (product.getKind() != request.kind()) {
				throw FieldErrors.invalid("kind", "Không thể đổi loại sản phẩm, hãy thêm sản phẩm mới");
			}
			BookOrigin origin = bookOrigin(request);
			boolean priceInputsChanged = Double.compare(product.getCostPrice(), request.costPrice()) != 0
					|| Double.compare(product.getVat(), request.vat()) != 0
					|| (request.kind() == ProductKind.BOOK && product.getBookOrigin() != origin);
			double price = priceInputsChanged
					? ProductPricing.price(request.kind(), origin, request.costPrice(), request.vat())
					: product.getPrice();
			product.setCommon(request.name().trim(), request.costPrice(), request.vat(), price);
			if (request.kind() == ProductKind.BOOK) {
				product.applyBook(bookFields(request.book()));
			} else {
				product.applyStationery(stationeryFields(request.stationery()));
			}
			entityManager.flush();
			if (!request.inventory().equals(request.expectedInventory())
					&& productRepository.setInventoryIfUnchanged(productId, request.expectedInventory(),
							request.inventory()) == 0) {
				throw new ApiException(ApiErrorCode.CONCURRENT_UPDATE,
						"Tồn kho của sản phẩm vừa thay đổi (có thể do bán hàng ở quầy khác). "
								+ "Vui lòng tải lại sản phẩm rồi sửa lại số lượng tồn.",
						Map.of("productId", productId));
			}
			entityManager.clear();
			return toDtos(List.of(find(productId))).get(0);
		});
	}

	@Transactional(readOnly = true)
	public ProductImage image(String productId) {
		find(productId);
		byte[] data = imageStore.find(productId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND));
		MediaType type = ImageFormats.detect(data);
		return new ProductImage(data, type == null ? MediaType.APPLICATION_OCTET_STREAM : type);
	}

	@Transactional
	public void saveImage(String productId, byte[] data) {
		if (data.length == 0 || data.length > MAX_IMAGE_BYTES || ImageFormats.detect(data) == null) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE);
		}
		if (!imageStore.save(productId, data)) {
			throw notFound(productId);
		}
	}

	public record ProductImage(byte[] data, MediaType mediaType) {
	}

	// ------------------------------------------------------------------------------------------------

	private Product find(String productId) {
		String id = productId.trim();
		return productRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	private static ApiException notFound(String productId) {
		return new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + productId,
				Map.of("productId", productId));
	}

	private List<ProductDto> toDtos(List<Product> products) {
		Set<String> brandIds = products.stream().map(Product::getBrandId).filter(id -> id != null)
				.collect(Collectors.toSet());
		Map<String, String> brandNames = brandRepository.findAllById(brandIds).stream()
				.collect(Collectors.toMap(Brand::getBrandId, Brand::getName));
		return products.stream().map(product -> mapper.toDto(product, brandNames.get(product.getBrandId())))
				.toList();
	}

	private void validate(ProductRequest request) {
		if (request.kind() == ProductKind.BOOK) {
			if (request.book() == null) {
				throw FieldErrors.invalid("book", "Thiếu thông tin sách");
			}
			if (request.stationery() != null) {
				throw FieldErrors.invalid("stationery", "Sách không có thông tin văn phòng phẩm");
			}
			if (request.book().publishYear() > Year.now(clock).getValue()) {
				throw FieldErrors.invalid("book.publishYear", "Năm xuất bản không được sau năm hiện tại");
			}
		} else {
			if (request.stationery() == null) {
				throw FieldErrors.invalid("stationery", "Thiếu thông tin văn phòng phẩm");
			}
			if (request.book() != null) {
				throw FieldErrors.invalid("book", "Văn phòng phẩm không có thông tin sách");
			}
			String brandId = request.stationery().brandId().trim();
			if (!brandRepository.existsById(brandId)) {
				throw FieldErrors.invalid("stationery.brandId", "Không tìm thấy thương hiệu có mã " + brandId);
			}
		}
	}

	private static BookOrigin bookOrigin(ProductRequest request) {
		return request.kind() == ProductKind.BOOK ? request.book().origin() : null;
	}

	private static Product.BookFields bookFields(BookDetails book) {
		return new Product.BookFields(book.author().trim(), book.publisher().trim(), book.publishYear(),
				blankToNull(book.description()), book.pageQuantity(), book.hardCover(), book.language().trim(),
				blankToNull(book.translator()), book.origin(), book.category());
	}

	private static Product.StationeryFields stationeryFields(StationeryDetails stationery) {
		return new Product.StationeryFields(stationery.color().trim(), stationery.weight(),
				stationery.material().trim(), stationery.origin().trim(), stationery.type(),
				stationery.brandId().trim());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static Specification<Product> matching(ProductFilter filter) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (hasText(filter.id())) {
				predicates.add(cb.like(cb.upper(root.get("productId")),
						Likes.prefix(filter.id().trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			if (hasText(filter.name())) {
				predicates.add(cb.like(cb.lower(root.get("name")),
						Likes.contains(filter.name().trim().toLowerCase(Locale.ROOT)), Likes.ESCAPE));
			}
			if (filter.kind() != null) {
				predicates.add(cb.equal(root.get("kind"), filter.kind()));
			}
			if (filter.bookCategory() != null) {
				predicates.add(cb.equal(root.get("bookCategory"), filter.bookCategory()));
			}
			if (filter.stationeryType() != null) {
				predicates.add(cb.equal(root.get("stationeryType"), filter.stationeryType()));
			}
			if (filter.outOfStock()) {
				predicates.add(cb.lessThanOrEqualTo(root.get("inventory"), 0));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
