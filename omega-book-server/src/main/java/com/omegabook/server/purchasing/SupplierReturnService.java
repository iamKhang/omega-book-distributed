package com.omegabook.server.purchasing;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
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
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.Supplier;
import com.omegabook.server.domain.SupplierReturn;
import com.omegabook.server.domain.SupplierTransaction;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.GoodsReceiptRepository;
import com.omegabook.server.repository.SupplierRepository;
import com.omegabook.server.repository.SupplierReturnRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Phiếu trả hàng nhà cung cấp (hàng lỗi, sai, sách ế được nhận lại). Xuất kho ngay khi lập và giảm công nợ phải
 * trả theo giá nhập gần nhất từ nhà cung cấp đó.
 */
@Service
public class SupplierReturnService {

	private final SupplierReturnRepository returnRepository;
	private final SupplierRepository supplierRepository;
	private final GoodsReceiptRepository receiptRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final PurchasingMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public SupplierReturnService(SupplierReturnRepository returnRepository, SupplierRepository supplierRepository,
			GoodsReceiptRepository receiptRepository, StockService stockService, StoreContext storeContext,
			DocumentIds documentIds, PurchasingMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.returnRepository = returnRepository;
		this.supplierRepository = supplierRepository;
		this.receiptRepository = receiptRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	public SupplierReturnDto create(CurrentEmployee current, SupplierReturnRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Store store = storeContext.operatingStoreOf(employee);
			String supplierId = Texts.normalizeId(request.supplierId());
			supplierRepository.findById(supplierId).orElseThrow(
					() -> FieldErrors.invalid("supplierId", "Không tìm thấy nhà cung cấp có mã " + supplierId));
			List<StockLineRequest> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()) + "/" + line.bucket(), "lines");
			LocalDateTime now = LocalDateTime.now(clock);
			Map<String, Product> products = stockService
					.lockProducts(lines.stream().map(line -> Texts.normalizeId(line.productId())).toList());
			Supplier supplier = supplierRepository.findForUpdate(supplierId).orElseThrow();
			SupplierReturn supplierReturn = new SupplierReturn(
					documentIds.next(DocumentIds.Type.SUPPLIER_RETURN, now), supplier, store, employee, now,
					request.reason().trim());
			List<StockService.Change> changes = new ArrayList<>();
			for (StockLineRequest line : lines) {
				Product product = products.get(Texts.normalizeId(line.productId()));
				double unitCost = receiptRepository
						.lastUnitCosts(supplierId, product.getProductId(), Limit.of(1)).stream().findFirst()
						.orElse(product.getCostPrice());
				supplierReturn.addDetail(product, line.bucket(), line.quantity(), unitCost);
				changes.add(new StockService.Change(store.getStoreId(), product.getProductId(), line.bucket(),
						-line.quantity(), MovementType.SUPPLIER_RETURN, unitCost, null));
			}
			entityManager.persist(supplierReturn);
			entityManager.flush();
			stockService.apply(changes, supplierReturn.getSupplierReturnId(), employee, now);
			entityManager.persist(SupplierTransaction.supplierReturn(supplier, supplierReturn.getSupplierReturnId(),
					supplierReturn.getTotal(), employee, now));
			entityManager.flush();
			return mapper.toDto(supplierReturn, true);
		});
	}

	@Transactional(readOnly = true)
	public PageResponse<SupplierReturnDto> search(CurrentEmployee current, String query, String supplierId,
			String storeId, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.SUPPLIER_RETURN_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		Specification<SupplierReturn> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("supplier", JoinType.LEFT);
				root.fetch("store", JoinType.LEFT);
				root.fetch("employee", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (supplierId != null && !supplierId.isBlank()) {
				predicates.add(cb.equal(root.get("supplier").get("supplierId"), Texts.normalizeId(supplierId)));
			}
			if (query != null && !query.isBlank()) {
				predicates.add(cb.like(cb.upper(root.get("supplierReturnId")),
						Likes.prefix(query.trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(returnRepository.findAll(spec, pageable),
				returns -> returns.stream().map(r -> mapper.toDto(r, false)).toList());
	}

	@Transactional(readOnly = true)
	public SupplierReturnDto get(CurrentEmployee current, String supplierReturnId) {
		String id = supplierReturnId.trim().toUpperCase(Locale.ROOT);
		SupplierReturn supplierReturn = returnRepository.findById(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.SUPPLIER_RETURN_NOT_FOUND,
						"Không tìm thấy phiếu trả hàng " + id, Map.of("supplierReturnId", id)));
		accessService.requireAt(current, Permission.SUPPLIER_RETURN_VIEW, supplierReturn.getStore().getStoreId());
		return mapper.toDto(supplierReturn, true);
	}
}
