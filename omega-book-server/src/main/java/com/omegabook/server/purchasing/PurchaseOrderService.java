package com.omegabook.server.purchasing;

import static com.omegabook.server.inventory.DocumentAccess.blankToNull;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.PurchaseOrderStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.PurchaseOrder;
import com.omegabook.server.domain.StockLevel;
import com.omegabook.server.domain.Supplier;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.GoodsReceiptRepository;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.PurchaseOrderRepository;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.repository.SupplierRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Đơn đặt hàng nhà cung cấp: lập nháp, chốt gửi nhà cung cấp, huỷ, đóng; gợi ý đặt hàng. */
@Service
public class PurchaseOrderService {

	/** Đơn còn chờ hàng về (tính "đang đặt"). */
	public static final Set<PurchaseOrderStatus> AWAITING = EnumSet.of(PurchaseOrderStatus.ORDERED,
			PurchaseOrderStatus.RECEIVING);

	private final PurchaseOrderRepository orderRepository;
	private final GoodsReceiptRepository receiptRepository;
	private final SupplierRepository supplierRepository;
	private final ProductRepository productRepository;
	private final StockLevelRepository stockLevelRepository;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final PurchasingMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public PurchaseOrderService(PurchaseOrderRepository orderRepository, GoodsReceiptRepository receiptRepository,
			SupplierRepository supplierRepository, ProductRepository productRepository,
			StockLevelRepository stockLevelRepository, StoreContext storeContext, DocumentIds documentIds,
			PurchasingMapper mapper, TransactionRetry transactionRetry, EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.orderRepository = orderRepository;
		this.receiptRepository = receiptRepository;
		this.supplierRepository = supplierRepository;
		this.productRepository = productRepository;
		this.stockLevelRepository = stockLevelRepository;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<PurchaseOrderDto> search(CurrentEmployee current, String query, PurchaseOrderStatus status,
			String supplierId, String storeId, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.PURCHASE_ORDER_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		Specification<PurchaseOrder> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("supplier", JoinType.LEFT);
				root.fetch("store", JoinType.LEFT);
				root.fetch("createdBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (supplierId != null && !supplierId.isBlank()) {
				predicates.add(cb.equal(root.get("supplier").get("supplierId"), Texts.normalizeId(supplierId)));
			}
			if (query != null && !query.isBlank()) {
				String text = query.trim();
				predicates.add(cb.or(
						cb.like(cb.upper(root.get("purchaseOrderId")),
								Likes.prefix(text.toUpperCase(Locale.ROOT)), Likes.ESCAPE),
						Likes.foldedContains(cb, root.get("supplier").get("name"), text)));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(orderRepository.findAll(spec, pageable),
				orders -> orders.stream().map(order -> mapper.toDto(order, false, List.of())).toList());
	}

	@Transactional(readOnly = true)
	public PurchaseOrderDto get(CurrentEmployee current, String purchaseOrderId) {
		PurchaseOrder order = find(purchaseOrderId);
		accessService.requireAt(current, Permission.PURCHASE_ORDER_VIEW, order.getStore().getStoreId());
		return mapper.toDto(order, true, receiptRepository.findByPurchaseOrder(order.getPurchaseOrderId()));
	}

	public PurchaseOrderDto create(CurrentEmployee current, PurchaseOrderRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			LocalDateTime now = LocalDateTime.now(clock);
			Supplier supplier = supplier(request.supplierId());
			PurchaseOrder order = PurchaseOrder.draft(documentIds.next(DocumentIds.Type.PURCHASE_ORDER, now),
					supplier, storeContext.lockActive(storeContext.storeOf(employee)), employee, now);
			order.updateDraft(supplier, blankToNull(request.note()), lines(supplier, request.lines()));
			entityManager.persist(order);
			entityManager.flush();
			return mapper.toDto(order, true, List.of());
		});
	}

	public PurchaseOrderDto update(CurrentEmployee current, String purchaseOrderId, PurchaseOrderRequest request) {
		return transactionRetry.execute(() -> {
			PurchaseOrder order = lockForChange(current, purchaseOrderId, EnumSet.of(PurchaseOrderStatus.DRAFT));
			Supplier supplier = supplier(request.supplierId());
			order.updateDraft(supplier, blankToNull(request.note()), lines(supplier, request.lines()));
			entityManager.flush();
			return mapper.toDto(order, true, List.of());
		});
	}

	/** Chốt đơn nháp, gửi nhà cung cấp. */
	public PurchaseOrderDto place(CurrentEmployee current, String purchaseOrderId) {
		return transactionRetry.execute(() -> {
			PurchaseOrder order = lockForChange(current, purchaseOrderId, EnumSet.of(PurchaseOrderStatus.DRAFT));
			order.place(LocalDateTime.now(clock));
			entityManager.flush();
			return mapper.toDto(order, true, List.of());
		});
	}

	/** Huỷ đơn nháp hoặc đơn đã đặt mà chưa nhận lần nào. */
	public PurchaseOrderDto cancel(CurrentEmployee current, String purchaseOrderId, String reason) {
		return transactionRetry.execute(() -> {
			PurchaseOrder order = lockForChange(current, purchaseOrderId,
					EnumSet.of(PurchaseOrderStatus.DRAFT, PurchaseOrderStatus.ORDERED));
			if (order.hasReceipts()) {
				throw statusError(order, "Đơn đã nhận hàng, chỉ có thể đóng đơn");
			}
			order.cancel(storeContext.employee(current), LocalDateTime.now(clock), reason.trim());
			entityManager.flush();
			return mapper.toDto(order, true, List.of());
		});
	}

	/** Đóng đơn đang nhận: nhà cung cấp không giao nốt phần còn lại. */
	public PurchaseOrderDto close(CurrentEmployee current, String purchaseOrderId, String reason) {
		return transactionRetry.execute(() -> {
			PurchaseOrder order = lockForChange(current, purchaseOrderId, EnumSet.of(PurchaseOrderStatus.RECEIVING));
			order.close(storeContext.employee(current), LocalDateTime.now(clock), reason.trim());
			entityManager.flush();
			return mapper.toDto(order, true, receiptRepository.findByPurchaseOrder(order.getPurchaseOrderId()));
		});
	}

	/** Sản phẩm có tồn bán được + đang đặt không vượt tồn tối thiểu tại cửa hàng của người gọi. */
	@Transactional(readOnly = true)
	public List<ReorderSuggestionDto> suggestions(CurrentEmployee current) {
		String storeId = storeContext.storeId(current);
		Map<String, Integer> onOrder = onOrder(storeId);
		Specification<StockLevel> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("product", JoinType.INNER);
			}
			return cb.and(cb.equal(root.get("key").get("storeId"), storeId),
					cb.greaterThan(root.get("minQuantity"), 0),
					cb.lessThanOrEqualTo(root.get("onHand"), root.get("minQuantity")));
		};
		return stockLevelRepository.findAll(spec).stream().map(level -> {
			int ordered = onOrder.getOrDefault(level.getProductId(), 0);
			int available = level.getOnHand() + ordered;
			if (available > level.getMinQuantity()) {
				return null;
			}
			Product product = level.getProduct();
			return new ReorderSuggestionDto(product.getProductId(), product.getName(), product.getKind(),
					product.getPrice(), product.getCostPrice(), level.getOnHand(), ordered, level.getMinQuantity(),
					suggestedQuantity(level.getMinQuantity(), available));
		}).filter(Objects::nonNull).sorted(Comparator.comparing(ReorderSuggestionDto::productId)).toList();
	}

	/** Số nên đặt để tồn về mức gấp đôi tồn tối thiểu. */
	static int suggestedQuantity(int minQuantity, int available) {
		return Math.max(minQuantity * 2 - available, 1);
	}

	/** Số đang đặt chưa về của từng sản phẩm tại cửa hàng. */
	public Map<String, Integer> onOrder(String storeId) {
		Map<String, Integer> result = new HashMap<>();
		for (Object[] row : orderRepository.onOrder(storeId, AWAITING)) {
			result.put((String) row[0], ((Number) row[1]).intValue());
		}
		return result;
	}

	/**
	 * Giá nhập từng dòng: theo chiết khấu % trên giá bìa nếu có; không thì đơn giá nhập vào; không có cả hai thì
	 * sách lấy chiết khấu mặc định của nhà cung cấp, văn phòng phẩm lấy giá vốn hiện tại.
	 */
	private List<PurchaseOrder.LineSpec> lines(Supplier supplier, List<PurchaseOrderLineRequest> requests) {
		DocumentAccess.requireDistinct(requests, line -> Texts.normalizeId(line.productId()), "lines");
		Map<String, Product> products = productRepository
				.findByProductIdIn(requests.stream().map(line -> Texts.normalizeId(line.productId())).toList()).stream()
				.collect(Collectors.toMap(Product::getProductId, Function.identity()));
		List<PurchaseOrder.LineSpec> lines = new ArrayList<>();
		for (int i = 0; i < requests.size(); i++) {
			PurchaseOrderLineRequest line = requests.get(i);
			String productId = Texts.normalizeId(line.productId());
			Product product = products.get(productId);
			if (product == null) {
				throw FieldErrors.invalid("lines[" + i + "].productId", "Không tìm thấy sản phẩm có mã " + productId);
			}
			Double discount = line.discountPercent();
			double unitCost;
			if (discount != null) {
				unitCost = discounted(product.getPrice(), discount);
			} else if (line.unitCost() != null) {
				unitCost = line.unitCost();
			} else if (product.getKind() == ProductKind.BOOK && supplier.getDefaultDiscount() > 0) {
				discount = supplier.getDefaultDiscount();
				unitCost = discounted(product.getPrice(), discount);
			} else if (product.getCostPrice() > 0) {
				unitCost = product.getCostPrice();
			} else {
				throw FieldErrors.invalid("lines[" + i + "].unitCost",
						"Chưa nhập giá nhập hoặc chiết khấu cho sản phẩm " + productId);
			}
			lines.add(new PurchaseOrder.LineSpec(product, line.quantity(), discount, unitCost));
		}
		return lines;
	}

	static double discounted(double price, double discountPercent) {
		return BigDecimal.valueOf(price).multiply(BigDecimal.valueOf(100 - discountPercent)).movePointLeft(2)
				.setScale(0, RoundingMode.HALF_UP).doubleValue();
	}

	private PurchaseOrder lockForChange(CurrentEmployee current, String purchaseOrderId,
			Set<PurchaseOrderStatus> allowed) {
		PurchaseOrder order = orderRepository.findForUpdate(normalize(purchaseOrderId))
				.orElseThrow(() -> notFound(purchaseOrderId));
		accessService.requireHome(current, Permission.PURCHASE_ORDER_MANAGE, order.getStore());
		if (!allowed.contains(order.getStatus())) {
			throw statusError(order, "Đơn " + order.getPurchaseOrderId() + " đang ở trạng thái \""
					+ order.getStatus().displayName() + "\", không thực hiện được thao tác này");
		}
		return order;
	}

	static ApiException statusError(PurchaseOrder order, String message) {
		return new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS, message,
				Map.of("purchaseOrderId", order.getPurchaseOrderId(), "status", order.getStatus().name()));
	}

	private Supplier supplier(String supplierId) {
		String id = Texts.normalizeId(supplierId);
		return supplierRepository.findById(id).orElseThrow(() -> FieldErrors.invalid("supplierId",
				"Không tìm thấy nhà cung cấp có mã " + id));
	}

	PurchaseOrder find(String purchaseOrderId) {
		return orderRepository.findById(normalize(purchaseOrderId)).orElseThrow(() -> notFound(purchaseOrderId));
	}

	static String normalize(String id) {
		return id.trim().toUpperCase(Locale.ROOT);
	}

	static ApiException notFound(String purchaseOrderId) {
		String id = normalize(purchaseOrderId);
		return new ApiException(ApiErrorCode.PURCHASE_ORDER_NOT_FOUND, "Không tìm thấy đơn đặt hàng " + id,
				Map.of("purchaseOrderId", id));
	}
}
