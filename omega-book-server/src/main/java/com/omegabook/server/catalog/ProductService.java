package com.omegabook.server.catalog;

import java.time.Clock;
import java.time.Year;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.catalog.ProductCodes;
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
 * Quản lý sản phẩm: tra cứu, thêm, sửa. Từ giai đoạn 4 không sửa tồn kho ở đây (chỉ qua chứng từ kho) và
 * giá bán do người dùng nhập (sách: giá bìa); giá vốn do phiếu nhập tính. Ảnh: {@link ProductImageService}.
 */
@Service
public class ProductService {

	private final ProductRepository productRepository;
	private final BrandRepository brandRepository;
	private final StockLevelRepository stockLevelRepository;
	private final StoreRepository storeRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final ProductImageService imageService;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public ProductService(ProductRepository productRepository, BrandRepository brandRepository,
			StockLevelRepository stockLevelRepository, StoreRepository storeRepository, StockService stockService,
			StoreContext storeContext, ProductImageService imageService, CatalogMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock) {
		this.productRepository = productRepository;
		this.brandRepository = brandRepository;
		this.stockLevelRepository = stockLevelRepository;
		this.storeRepository = storeRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.imageService = imageService;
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
		return create(request, null);
	}

	/**
	 * Thêm sản phẩm: mã theo tiền tố, tồn 0 và giá vốn 0, dòng tồn ở mọi cửa hàng.
	 * <p>
	 * {@code afterCreate} (có thể {@code null}) chạy trong CÙNG transaction, ngay sau khi sản phẩm và dòng tồn đã
	 * được ghi; lỗi ở đó làm sản phẩm không được thêm. Nhập Excel dùng để gắn ảnh và ghi kết quả của dòng. Cả
	 * transaction có thể chạy lại (trùng mã do hai máy thêm cùng lúc), nên {@code afterCreate} phải chạy lại được.
	 * <p>
	 * Phải gọi ngoài mọi transaction (xem {@link TransactionRetry}).
	 */
	public ProductDto create(ProductRequest request, Consumer<Product> afterCreate) {
		Codes codes = validate(request);
		return transactionRetry.execute(() -> {
			requireUniqueCodes(codes, null);
			String prefix = request.kind() == ProductKind.BOOK
					? CatalogIds.bookPrefix(request.book().origin(), request.book().category())
					: CatalogIds.stationeryPrefix(request.stationery().type());
			String id = SequentialIds.next(prefix,
					productRepository.findMaxId(prefix, CatalogIds.length(prefix)));
			Product product = request.kind() == ProductKind.BOOK ? Product.newBook(id, bookFields(request.book()))
					: Product.newStationery(id, stationeryFields(request.stationery()));
			product.setCommon(request.name().trim(), request.vat(), request.price());
			product.setCodes(codes.isbn(), codes.barcode());
			product.initStock();
			entityManager.persist(product);
			entityManager.flush();
			stockService.initialize(product);
			entityManager.flush();
			if (afterCreate != null) {
				afterCreate.accept(product);
				entityManager.flush();
			}
			return toDtos(List.of(product), null).get(0);
		});
	}

	/** Sửa sản phẩm. Không đổi được loại (mã sản phẩm mã hóa loại), không sửa tồn kho và giá vốn. */
	public ProductDto update(CurrentEmployee current, String productId, ProductRequest request) {
		Codes codes = validate(request);
		String storeId = storeContext.storeId(current);
		return transactionRetry.execute(() -> {
			Product product = find(productId);
			if (product.getKind() != request.kind()) {
				throw FieldErrors.invalid("kind", "Không thể đổi loại sản phẩm, hãy thêm sản phẩm mới");
			}
			requireUniqueCodes(codes, product.getProductId());
			product.setCommon(request.name().trim(), request.vat(), request.price());
			product.setCodes(codes.isbn(), codes.barcode());
			if (request.kind() == ProductKind.BOOK) {
				product.applyBook(bookFields(request.book()));
			} else {
				product.applyStationery(stationeryFields(request.stationery()));
			}
			entityManager.flush();
			return toDtos(List.of(product), storeId).get(0);
		});
	}

	/**
	 * Tìm sản phẩm theo mã quét hoặc gõ ở quầy: mã sản phẩm (không phân biệt hoa thường), ISBN (10 hoặc 13 số, có
	 * hoặc không có dấu gạch) hoặc mã vạch.
	 */
	@Transactional(readOnly = true)
	public ProductDto lookup(CurrentEmployee current, String code) {
		String storeId = storeContext.storeId(current);
		String id = Texts.normalizeId(code);
		if (id == null || id.isEmpty()) {
			throw new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Chưa nhập mã sản phẩm, ISBN hoặc mã vạch");
		}
		Product product = productRepository.findById(id).orElse(null);
		if (product == null) {
			product = findByCode(code).orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND,
					"Không tìm thấy sản phẩm có mã, ISBN hoặc mã vạch " + code.trim(),
					Map.of("productId", code.trim())));
		}
		return toDtos(List.of(product), storeId).get(0);
	}

	/** Sản phẩm có ISBN hoặc mã vạch bằng mã đã cho (ISBN được ưu tiên). */
	private Optional<Product> findByCode(String code) {
		String isbn = ProductCodes.isbnOrNull(code);
		String barcode = ProductCodes.barcodeOrNull(code);
		List<String> codes = Stream.of(isbn, barcode).filter(Objects::nonNull).distinct().toList();
		if (codes.isEmpty()) {
			return Optional.empty();
		}
		List<Product> candidates = productRepository.findByCodes(codes);
		return candidates.stream().filter(p -> isbn != null && isbn.equals(p.getIsbn())).findFirst()
				.or(() -> candidates.stream().filter(p -> barcode != null && barcode.equals(p.getBarcode()))
						.findFirst())
				.or(() -> candidates.stream().findFirst());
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
		List<String> productIds = products.stream().map(Product::getProductId).toList();
		Map<String, Integer> storeStock = storeId == null || products.isEmpty() ? Map.of()
				: stockLevelRepository.findByStore(storeId, productIds).stream()
						.collect(Collectors.toMap(StockLevel::getProductId, StockLevel::getOnHand));
		// Mã ảnh của cả trang trong một câu truy vấn
		Map<String, List<String>> imageIds = imageService.imageIds(productIds);
		return products.stream().map(product -> mapper.toDto(product, brandNames.get(product.getBrandId()),
				storeStock.getOrDefault(product.getProductId(), 0),
				imageIds.getOrDefault(product.getProductId(), List.of()))).toList();
	}

	/** ISBN-13 và mã vạch đã chuẩn hoá ({@code null} = không có). */
	public record Codes(String isbn, String barcode) {
	}

	/**
	 * Kiểm tra các quy tắc nghiệp vụ ngoài Bean Validation (chạy trước transaction).
	 *
	 * @return ISBN, mã vạch đã chuẩn hoá
	 * @throws ApiException {@code VALIDATION_FAILED} kèm mọi trường sai
	 */
	private Codes validate(ProductRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		Codes codes = check(request, errors);
		if (!errors.isEmpty()) {
			throw FieldErrors.invalid(errors);
		}
		return codes;
	}

	/**
	 * Các quy tắc thêm, sửa sản phẩm ngoài Bean Validation: đúng phần sách/văn phòng phẩm theo loại, năm xuất bản
	 * không sau năm hiện tại (giờ nghiệp vụ), thương hiệu tồn tại, ISBN và mã vạch đúng định dạng, số kiểm tra. Nhập
	 * Excel dùng chung hàm này để cùng quy tắc với form nhập tay. Không kiểm tra trùng ISBN, mã vạch (việc đó làm trong
	 * transaction ghi).
	 *
	 * @param errors nhận lỗi theo trường ({@code book.publishYear}, {@code stationery.brandId}, {@code isbn}, ...)
	 * @return ISBN, mã vạch đã chuẩn hoá (mã sai thì là {@code null})
	 */
	public Codes check(ProductRequest request, Map<String, String> errors) {
		if (request.kind() == ProductKind.BOOK) {
			if (request.book() == null) {
				errors.put("book", "Thiếu thông tin sách");
			} else if (request.book().publishYear() != null
					&& request.book().publishYear() > Year.now(clock).getValue()) {
				errors.put("book.publishYear", "Năm xuất bản không được sau năm hiện tại");
			}
			if (request.stationery() != null) {
				errors.put("stationery", "Sách không có thông tin văn phòng phẩm");
			}
		} else if (request.kind() == ProductKind.STATIONERY) {
			if (request.stationery() == null) {
				errors.put("stationery", "Thiếu thông tin văn phòng phẩm");
			} else if (request.stationery().brandId() != null) {
				String brandId = Texts.normalizeId(request.stationery().brandId());
				if (!brandRepository.existsById(brandId)) {
					errors.put("stationery.brandId", "Không tìm thấy thương hiệu có mã " + brandId);
				}
			}
			if (request.book() != null) {
				errors.put("book", "Văn phòng phẩm không có thông tin sách");
			}
		}
		String isbn = null;
		String barcode = null;
		try {
			isbn = ProductCodes.normalizeIsbn(request.isbn());
		} catch (IllegalArgumentException e) {
			errors.put("isbn", e.getMessage());
		}
		try {
			barcode = ProductCodes.normalizeBarcode(request.barcode());
		} catch (IllegalArgumentException e) {
			errors.put("barcode", e.getMessage());
		}
		return new Codes(isbn, barcode);
	}

	/**
	 * ISBN, mã vạch không được trùng với sản phẩm khác (so cả hai cột: mã quét ở quầy phải chỉ ra đúng một sản phẩm).
	 * Kiểm tra trong transaction ghi; hai máy ghi cùng lúc thì index unique chặn một bên, {@link TransactionRetry}
	 * chạy lại và lần sau dừng ở đây với thông báo rõ ràng.
	 *
	 * @param productId sản phẩm đang sửa (được giữ mã của chính nó), {@code null} khi thêm mới
	 */
	private void requireUniqueCodes(Codes codes, String productId) {
		List<String> values = Stream.of(codes.isbn(), codes.barcode()).filter(Objects::nonNull).distinct().toList();
		if (values.isEmpty()) {
			return;
		}
		Map<String, String> errors = new LinkedHashMap<>();
		for (Product other : productRepository.findByCodes(values)) {
			if (other.getProductId().equals(productId)) {
				continue;
			}
			if (codes.isbn() != null && (codes.isbn().equals(other.getIsbn()) || codes.isbn().equals(other.getBarcode()))) {
				errors.putIfAbsent("isbn", "ISBN " + codes.isbn() + " đã dùng cho " + other.getProductId());
			}
			if (codes.barcode() != null
					&& (codes.barcode().equals(other.getBarcode()) || codes.barcode().equals(other.getIsbn()))) {
				errors.putIfAbsent("barcode", "Mã vạch " + codes.barcode() + " đã dùng cho " + other.getProductId());
			}
		}
		if (!errors.isEmpty()) {
			throw FieldErrors.invalid(errors);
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
				// Mã sản phẩm bắt đầu bằng chuỗi gõ vào, hoặc ISBN/mã vạch đúng bằng chuỗi đó
				List<Predicate> codes = new ArrayList<>();
				codes.add(cb.like(cb.upper(root.get("productId")),
						Likes.prefix(filter.id().trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
				String isbn = ProductCodes.isbnOrNull(filter.id());
				String barcode = ProductCodes.barcodeOrNull(filter.id());
				for (String code : Stream.of(isbn, barcode).filter(Objects::nonNull).distinct().toList()) {
					codes.add(cb.equal(root.get("isbn"), code));
					codes.add(cb.equal(root.get("barcode"), code));
				}
				predicates.add(cb.or(codes.toArray(Predicate[]::new)));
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
