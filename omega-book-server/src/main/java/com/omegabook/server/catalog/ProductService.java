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
import com.omegabook.common.dto.inventory.ProductStockDto;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Brand;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.StockLevel;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.BrandRepository;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Quản lý sản phẩm: tra cứu, thêm, sửa, ảnh. Từ giai đoạn 4 không sửa tồn kho ở đây (chỉ qua chứng từ kho) và
 * giá bán do người dùng nhập (sách: giá bìa); giá vốn do phiếu nhập tính.
 */
@Service
public class ProductService {

	/** Ảnh lớn nhất được tải lên (ảnh hiện có trong CSDL tối đa khoảng 0,5 MB). */
	static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;

	private final ProductRepository productRepository;
	private final BrandRepository brandRepository;
	private final StockLevelRepository stockLevelRepository;
	private final StoreRepository storeRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final ProductImageStore imageStore;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public ProductService(ProductRepository productRepository, BrandRepository brandRepository,
			StockLevelRepository stockLevelRepository, StoreRepository storeRepository, StockService stockService,
			StoreContext storeContext, ProductImageStore imageStore, CatalogMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock) {
		this.productRepository = productRepository;
		this.brandRepository = brandRepository;
		this.stockLevelRepository = stockLevelRepository;
		this.storeRepository = storeRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.imageStore = imageStore;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<ProductDto> search(CurrentEmployee current, ProductFilter filter, int page, int size) {
		String storeId = storeContext.storeId(current);
		var pageable = Paging.of(page, size, Sort.by("productId"));
		return Paging.toResponse(productRepository.findAll(matching(filter, storeId), pageable),
				products -> toDtos(products, storeId));
	}

	@Transactional(readOnly = true)
	public ProductDto get(CurrentEmployee current, String productId) {
		return toDtos(List.of(find(productId)), storeContext.storeId(current)).get(0);
	}

	@Transactional(readOnly = true)
	public List<ProductStockDto> stock(String productId) {
		Product product = find(productId);
		Map<String, StockLevel> levels = stockLevelRepository.findByProduct(product.getProductId()).stream()
				.collect(Collectors.toMap(StockLevel::getStoreId, level -> level));
		return storeRepository.findAll(Sort.by("storeId")).stream().map(store -> {
			StockLevel level = levels.get(store.getStoreId());
			return new ProductStockDto(store.getStoreId(), store.getName(), level == null ? 0 : level.getOnHand(),
					level == null ? 0 : level.getDamaged(), level == null ? 0 : level.getMinQuantity());
		}).toList();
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
			product.setCommon(request.name().trim(), request.vat(), request.price());
			product.initStock();
			entityManager.persist(product);
			entityManager.flush();
			stockService.initialize(product);
			entityManager.flush();
			return toDtos(List.of(product), null).get(0);
		});
	}

	/** Sửa sản phẩm. Không đổi được loại (mã sản phẩm mã hóa loại), không sửa tồn kho và giá vốn. */
	public ProductDto update(CurrentEmployee current, String productId, ProductRequest request) {
		validate(request);
		String storeId = storeContext.storeId(current);
		return transactionRetry.execute(() -> {
			Product product = find(productId);
			if (product.getKind() != request.kind()) {
				throw FieldErrors.invalid("kind", "Không thể đổi loại sản phẩm, hãy thêm sản phẩm mới");
			}
			product.setCommon(request.name().trim(), request.vat(), request.price());
			if (request.kind() == ProductKind.BOOK) {
				product.applyBook(bookFields(request.book()));
			} else {
				product.applyStationery(stationeryFields(request.stationery()));
			}
			entityManager.flush();
			return toDtos(List.of(product), storeId).get(0);
		});
	}

	@Transactional(readOnly = true)
	public ProductImage image(String productId) {
		Product product = find(productId);
		byte[] data = imageStore.find(product.getProductId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_IMAGE_NOT_FOUND));
		MediaType type = ImageFormats.detect(data);
		return new ProductImage(data, type == null ? MediaType.APPLICATION_OCTET_STREAM : type);
	}

	@Transactional
	public void saveImage(String productId, byte[] data) {
		if (data.length == 0 || data.length > MAX_IMAGE_BYTES || ImageFormats.detect(data) == null) {
			throw new ApiException(ApiErrorCode.INVALID_IMAGE);
		}
		String id = Texts.normalizeId(productId);
		if (!imageStore.save(id, data)) {
			throw notFound(id);
		}
	}

	public record ProductImage(byte[] data, MediaType mediaType) {
	}

	// ------------------------------------------------------------------------------------------------

	/** Mã sản phẩm gõ/quét được đưa về chữ hoa (mọi mã sản phẩm đều là chữ hoa). */
	private Product find(String productId) {
		String id = Texts.normalizeId(productId);
		return productRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	private static ApiException notFound(String productId) {
		return new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + productId,
				Map.of("productId", productId));
	}

	/** @param storeId cửa hàng để lấy tồn; {@code null} = không lấy (tồn cửa hàng = 0) */
	private List<ProductDto> toDtos(List<Product> products, String storeId) {
		Set<String> brandIds = products.stream().map(Product::getBrandId).filter(id -> id != null)
				.collect(Collectors.toSet());
		Map<String, String> brandNames = brandRepository.findAllById(brandIds).stream()
				.collect(Collectors.toMap(Brand::getBrandId, Brand::getName));
		Map<String, Integer> storeStock = storeId == null || products.isEmpty() ? Map.of()
				: stockLevelRepository
						.findByStore(storeId, products.stream().map(Product::getProductId).toList()).stream()
						.collect(Collectors.toMap(StockLevel::getProductId, StockLevel::getOnHand));
		return products.stream().map(product -> mapper.toDto(product, brandNames.get(product.getBrandId()),
				storeStock.getOrDefault(product.getProductId(), 0))).toList();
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
			String brandId = Texts.normalizeId(request.stationery().brandId());
			if (!brandRepository.existsById(brandId)) {
				throw FieldErrors.invalid("stationery.brandId", "Không tìm thấy thương hiệu có mã " + brandId);
			}
		}
	}

	private static Product.BookFields bookFields(BookDetails book) {
		return new Product.BookFields(book.author().trim(), book.publisher().trim(), book.publishYear(),
				blankToNull(book.description()), book.pageQuantity(), book.hardCover(), book.language().trim(),
				blankToNull(book.translator()), book.origin(), book.category());
	}

	private static Product.StationeryFields stationeryFields(StationeryDetails stationery) {
		return new Product.StationeryFields(stationery.color().trim(), stationery.weight(),
				stationery.material().trim(), stationery.origin().trim(), stationery.type(),
				Texts.normalizeId(stationery.brandId()));
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static Specification<Product> matching(ProductFilter filter, String storeId) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (hasText(filter.id())) {
				predicates.add(cb.like(cb.upper(root.get("productId")),
						Likes.prefix(filter.id().trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			if (hasText(filter.name())) {
				predicates.add(Likes.foldedContains(cb, root.get("name"), filter.name()));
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
			if (hasText(filter.publisher())) {
				predicates.add(Likes.foldedContains(cb, root.get("publisher"), filter.publisher()));
			}
			if (hasText(filter.brandId())) {
				predicates.add(cb.equal(root.get("brandId"), Texts.normalizeId(filter.brandId())));
			}
			if (filter.outOfStock()) {
				// Hết hàng tại cửa hàng của người xem.
				Subquery<Integer> inStock = query.subquery(Integer.class);
				Root<StockLevel> level = inStock.from(StockLevel.class);
				inStock.select(cb.literal(1)).where(cb.equal(level.get("key").get("storeId"), storeId),
						cb.equal(level.get("key").get("productId"), root.get("productId")),
						cb.greaterThan(level.get("onHand"), 0));
				predicates.add(cb.not(cb.exists(inStock)));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
