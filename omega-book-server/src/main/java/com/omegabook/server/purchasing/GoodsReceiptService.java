package com.omegabook.server.purchasing;

import static com.omegabook.server.inventory.DocumentAccess.blankToNull;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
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
import com.omegabook.common.dto.purchasing.GoodsReceiptDto;
import com.omegabook.common.dto.purchasing.GoodsReceiptRequest;
import com.omegabook.common.dto.purchasing.ReceiptLineRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;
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
import com.omegabook.server.domain.GoodsReceipt;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.PurchaseOrder;
import com.omegabook.server.domain.PurchaseOrderDetail;
import com.omegabook.server.domain.SupplierTransaction;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.GoodsReceiptRepository;
import com.omegabook.server.repository.PurchaseOrderRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Phiếu nhập kho theo đơn đặt hàng. Mỗi lần hàng về lập một phiếu: kiểm đếm số nhận và số từ chối, cộng tồn
 * hàng bán được, cập nhật giá vốn bình quân và ghi công nợ phải trả nhà cung cấp. Phiếu đã lập không sửa được.
 */
@Service
public class GoodsReceiptService {

	private final GoodsReceiptRepository receiptRepository;
	private final PurchaseOrderRepository orderRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final PurchasingMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public GoodsReceiptService(GoodsReceiptRepository receiptRepository, PurchaseOrderRepository orderRepository,
			StockService stockService, StoreContext storeContext,
			DocumentIds documentIds, PurchasingMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.receiptRepository = receiptRepository;
		this.orderRepository = orderRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	public GoodsReceiptDto receive(CurrentEmployee current, GoodsReceiptRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			PurchaseOrder order = orderRepository.findForUpdate(PurchaseOrderService.normalize(request.purchaseOrderId()))
					.orElseThrow(() -> PurchaseOrderService.notFound(request.purchaseOrderId()));
			accessService.requireHome(current, Permission.GOODS_RECEIPT_CREATE, order.getStore());
			StoreContext.requireActive(order.getStore());
			if (!order.getStatus().awaitingDelivery()) {
				throw PurchaseOrderService.statusError(order, "Đơn " + order.getPurchaseOrderId()
						+ " đang ở trạng thái \"" + order.getStatus().displayName() + "\", không nhận hàng được");
			}
			List<ReceiptLineRequest> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()), "lines");
			Map<String, PurchaseOrderDetail> details = order.getDetails().stream()
					.collect(Collectors.toMap(PurchaseOrderDetail::getProductId, Function.identity()));
			Map<String, Integer> accepted = new HashMap<>();
			int totalAccepted = 0;
			for (int i = 0; i < lines.size(); i++) {
				ReceiptLineRequest line = lines.get(i);
				String productId = Texts.normalizeId(line.productId());
				PurchaseOrderDetail detail = details.get(productId);
				if (detail == null) {
					throw FieldErrors.invalid("lines[" + i + "].productId",
							"Sản phẩm " + productId + " không có trong đơn " + order.getPurchaseOrderId());
				}
				if (line.acceptedQuantity() > detail.getRemainingQuantity()) {
					throw new ApiException(ApiErrorCode.RECEIPT_QUANTITY_EXCEEDED,
							"Sản phẩm " + productId + " chỉ còn " + detail.getRemainingQuantity() + " chưa nhận",
							Map.of("productId", productId, "remaining", detail.getRemainingQuantity()));
				}
				if (line.rejectedQuantity() > 0 && blankToNull(line.note()) == null) {
					throw FieldErrors.invalid("lines[" + i + "].note",
							"Cần ghi lý do từ chối nhận cho sản phẩm " + productId);
				}
				accepted.put(productId, line.acceptedQuantity());
				totalAccepted += line.acceptedQuantity();
			}
			if (totalAccepted == 0) {
				throw FieldErrors.invalid("lines", "Phiếu nhập phải nhận ít nhất một sản phẩm");
			}

			LocalDateTime now = LocalDateTime.now(clock);
			Map<String, Product> products = stockService.lockProducts(accepted.keySet());
			GoodsReceipt receipt = new GoodsReceipt(documentIds.next(DocumentIds.Type.GOODS_RECEIPT, now), order,
					employee, now, blankToNull(request.supplierDocument()), blankToNull(request.note()));
			List<StockService.Change> changes = new ArrayList<>();
			for (ReceiptLineRequest line : lines) {
				String productId = Texts.normalizeId(line.productId());
				PurchaseOrderDetail detail = details.get(productId);
				Product product = products.get(productId);
				receipt.addDetail(product, line.acceptedQuantity(), line.rejectedQuantity(), detail.getUnitCost(),
						blankToNull(line.note()));
				if (line.acceptedQuantity() > 0) {
					// Giá vốn tính trước khi cộng tồn.
					stockService.applyPurchaseCost(product, line.acceptedQuantity(), detail.getUnitCost());
					changes.add(new StockService.Change(order.getStore().getStoreId(), productId,
							StockBucket.SELLABLE, line.acceptedQuantity(), MovementType.PURCHASE_RECEIPT,
							detail.getUnitCost(), null));
				}
			}
			entityManager.persist(receipt);
			entityManager.flush();
			stockService.apply(changes, receipt.getReceiptId(), employee, now);
			order.recordReceipt(accepted, now);

			var supplier = order.getSupplier();
			LocalDate dueDate = now.toLocalDate().plusDays(supplier.getPaymentTermDays());
			entityManager.persist(SupplierTransaction.purchase(supplier, receipt.getReceiptId(), receipt.getTotal(),
					dueDate, employee, now));
			entityManager.flush();
			return mapper.toDto(receipt, true);
		});
	}

	@Transactional(readOnly = true)
	public PageResponse<GoodsReceiptDto> search(CurrentEmployee current, String query, String supplierId,
			String storeId, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.GOODS_RECEIPT_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "receivedAt"));
		Specification<GoodsReceipt> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("supplier", JoinType.LEFT);
				root.fetch("store", JoinType.LEFT);
				root.fetch("employee", JoinType.LEFT);
				root.fetch("purchaseOrder", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (supplierId != null && !supplierId.isBlank()) {
				predicates.add(cb.equal(root.get("supplier").get("supplierId"), Texts.normalizeId(supplierId)));
			}
			if (query != null && !query.isBlank()) {
				String text = query.trim().toUpperCase(Locale.ROOT);
				predicates.add(cb.or(cb.like(cb.upper(root.get("receiptId")), Likes.prefix(text), Likes.ESCAPE),
						cb.like(cb.upper(root.get("purchaseOrder").get("purchaseOrderId")), Likes.prefix(text),
								Likes.ESCAPE),
						// Số hoá đơn của nhà cung cấp có thể có chữ tiếng Việt ("HĐ-0012").
						Likes.foldedContains(cb, root.get("supplierDocument"), query)));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("receivedAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(receiptRepository.findAll(spec, pageable),
				receipts -> receipts.stream().map(receipt -> mapper.toDto(receipt, false)).toList());
	}

	@Transactional(readOnly = true)
	public GoodsReceiptDto get(CurrentEmployee current, String receiptId) {
		String id = receiptId.trim().toUpperCase(Locale.ROOT);
		GoodsReceipt receipt = receiptRepository.findById(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.GOODS_RECEIPT_NOT_FOUND,
						"Không tìm thấy phiếu nhập " + id, Map.of("receiptId", id)));
		accessService.requireAt(current, Permission.GOODS_RECEIPT_VIEW, receipt.getStore().getStoreId());
		return mapper.toDto(receipt, true);
	}
}
