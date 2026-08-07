package com.omegabook.server.inventory;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLevelDto;
import com.omegabook.common.dto.inventory.StockMovementDto;
import com.omegabook.common.dto.inventory.StockSummaryDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.StockLevel;
import com.omegabook.server.domain.StockMovement;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.PurchaseOrderRepository;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.repository.StockMovementRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Tra cứu tồn kho theo cửa hàng, thẻ kho, báo cáo nhập - xuất - tồn; đặt tồn tối thiểu. */
@Service
public class StockQueryService {

	private static final EnumSet<PurchaseOrderStatus> AWAITING = EnumSet.of(PurchaseOrderStatus.ORDERED,
			PurchaseOrderStatus.RECEIVING);

	private final StockLevelRepository stockLevelRepository;
	private final StockMovementRepository movementRepository;
	private final ProductRepository productRepository;
	private final PurchaseOrderRepository orderRepository;
	private final StoreRepository storeRepository;
	private final StoreContext storeContext;
	private final StockService stockService;
	private final InventoryMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final AccessService accessService;

	public StockQueryService(StockLevelRepository stockLevelRepository, StockMovementRepository movementRepository,
			ProductRepository productRepository, PurchaseOrderRepository orderRepository,
			StoreRepository storeRepository, StoreContext storeContext, StockService stockService, InventoryMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager, AccessService accessService) {
		this.accessService = accessService;
		this.stockLevelRepository = stockLevelRepository;
		this.movementRepository = movementRepository;
		this.productRepository = productRepository;
		this.orderRepository = orderRepository;
		this.storeRepository = storeRepository;
		this.storeContext = storeContext;
		this.stockService = stockService;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
	}

	@Transactional(readOnly = true)
	public List<StoreDto> stores() {
		return storeRepository.findAll(Sort.by("storeId")).stream().map(mapper::toDto).toList();
	}

	/** Tồn từng sản phẩm tại một cửa hàng (mặc định cửa hàng của người gọi). */
	@Transactional(readOnly = true)
	public PageResponse<StockLevelDto> levels(CurrentEmployee current, String storeId, String query,
			ProductKind kind, boolean lowOnly, int page, int size) {
		String store = accessService.viewStore(current, Permission.STOCK_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by("key.productId"));
		Specification<StockLevel> spec = (root, q, cb) -> {
			Join<StockLevel, Product> productPath = Long.class != q.getResultType()
					? (Join<StockLevel, Product>) root.<StockLevel, Product>fetch("product", JoinType.INNER)
					: root.join("product", JoinType.INNER);
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get("key").get("storeId"), store));
			if (kind != null) {
				predicates.add(cb.equal(productPath.get("kind"), kind));
			}
			if (query != null && !query.isBlank()) {
				String text = query.trim();
				// Cả hai vế OR đều trên bảng Product (mã lấy từ Product, không từ StockLevel, cùng giá trị theo phép
				// nối): PostgreSQL mới gộp được hai chỉ mục V9 (IX_Product_productID_trgm, IX_Product_name_trgm) bằng
				// BitmapOr. OR qua hai bảng thì chỉ lọc từng dòng sau phép nối.
				predicates.add(cb.or(
						cb.like(cb.upper(productPath.get("productId")),
								Likes.prefix(text.toUpperCase(Locale.ROOT)), Likes.ESCAPE),
						Likes.foldedContains(cb, productPath.get("name"), text)));
			}
			if (lowOnly) {
				predicates.add(cb.greaterThan(root.get("minQuantity"), 0));
				predicates.add(cb.lessThanOrEqualTo(root.get("onHand"), root.get("minQuantity")));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		Map<String, Integer> onOrder = onOrder(store);
		return Paging.toResponse(stockLevelRepository.findAll(spec, pageable),
				levels -> levels.stream().map(level -> toDto(level, onOrder)).toList());
	}

	/** Đặt tồn tối thiểu của một sản phẩm tại cửa hàng của người gọi. */
	public StockLevelDto setMinQuantity(CurrentEmployee current, String productId, int minQuantity) {
		return transactionRetry.execute(() -> {
			String store = accessService.requireHome(current, Permission.STOCK_LEVEL_EDIT);
			String id = Texts.normalizeId(productId);
			productRepository.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.PRODUCT_NOT_FOUND, "Không tìm thấy sản phẩm có mã " + id,
					Map.of("productId", id)));
			StockLevel level = stockService.lockLevel(store, id);
			level.setMinQuantity(minQuantity);
			entityManager.flush();
			entityManager.refresh(level);
			return toDto(level, onOrder(store));
		});
	}

	/** Thẻ kho: các lần nhập/xuất, mới nhất trước. Không chọn cửa hàng thì cửa hàng trưởng, kế toán xem mọi nơi. */
	@Transactional(readOnly = true)
	public PageResponse<StockMovementDto> movements(CurrentEmployee current, String storeId, String productId,
			MovementType type, StockBucket bucket, String referenceId, LocalDate from, LocalDate to, int page,
			int size) {
		StoreScope scope = accessService.listScope(current, Permission.STOCK_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
		Specification<StockMovement> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("product", JoinType.INNER);
				root.fetch("employee", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("storeId"));
			if (productId != null && !productId.isBlank()) {
				predicates.add(cb.equal(root.get("product").get("productId"), Texts.normalizeId(productId)));
			}
			if (type != null) {
				predicates.add(cb.equal(root.get("type"), type));
			}
			if (bucket != null) {
				predicates.add(cb.equal(root.get("bucket"), bucket));
			}
			if (referenceId != null && !referenceId.isBlank()) {
				predicates.add(cb.equal(root.get("referenceId"), referenceId.trim().toUpperCase(Locale.ROOT)));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(movementRepository.findAll(spec, pageable),
				movements -> movements.stream().map(mapper::toDto).toList());
	}

	/** Báo cáo nhập - xuất - tồn của một cửa hàng trong khoảng ngày; giá trị tồn cuối tính theo giá vốn hiện tại. */
	@Transactional(readOnly = true)
	public List<StockSummaryDto> summary(CurrentEmployee current, String storeId, StockBucket bucket, LocalDate from,
			LocalDate to) {
		if (from == null || to == null) {
			throw FieldErrors.invalid(from == null ? "from" : "to", "Cần chọn khoảng ngày báo cáo");
		}
		if (from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
		}
		String store = accessService.viewStore(current, Permission.STOCK_VIEW, storeId);
		List<Object[]> rows = movementRepository.summarize(store, bucket == null ? StockBucket.SELLABLE : bucket,
				from.atStartOfDay(), to.plusDays(1).atStartOfDay());
		Map<String, Product> products = productRepository
				.findByProductIdIn(rows.stream().map(row -> (String) row[0]).toList()).stream()
				.collect(Collectors.toMap(Product::getProductId, Function.identity()));
		List<StockSummaryDto> result = new ArrayList<>();
		for (Object[] row : rows) {
			Product product = products.get((String) row[0]);
			int opening = ((Number) row[1]).intValue();
			int received = ((Number) row[2]).intValue();
			int issued = ((Number) row[3]).intValue();
			if (opening == 0 && received == 0 && issued == 0) {
				continue;
			}
			int closing = opening + received - issued;
			result.add(new StockSummaryDto(product.getProductId(), product.getName(), opening, received, issued,
					closing, product.getCostPrice(), closing * product.getCostPrice()));
		}
		return result;
	}

	private Map<String, Integer> onOrder(String storeId) {
		Map<String, Integer> result = new HashMap<>();
		for (Object[] row : orderRepository.onOrder(storeId, AWAITING)) {
			result.put((String) row[0], ((Number) row[1]).intValue());
		}
		return result;
	}

	private static StockLevelDto toDto(StockLevel level, Map<String, Integer> onOrder) {
		Product product = level.getProduct();
		boolean low = level.getMinQuantity() > 0 && level.getOnHand() <= level.getMinQuantity();
		return new StockLevelDto(level.getStoreId(), product.getProductId(), product.getName(), product.getKind(),
				product.getPrice(), product.getCostPrice(), level.getOnHand(), level.getDamaged(),
				level.getMinQuantity(), onOrder.getOrDefault(level.getProductId(), 0), low);
	}
}
