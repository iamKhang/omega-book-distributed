package com.omegabook.server.inventory;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.StockWriteOff;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.StockWriteOffRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Xuất huỷ hàng hư hỏng, mất mát không trả được nhà cung cấp; ghi giảm tồn theo giá vốn. */
@Service
public class WriteOffService {

	private final StockWriteOffRepository writeOffRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final InventoryMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public WriteOffService(StockWriteOffRepository writeOffRepository, StockService stockService, StoreContext storeContext,
			DocumentIds documentIds, InventoryMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.writeOffRepository = writeOffRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	public WriteOffDto create(CurrentEmployee current, WriteOffRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Store store = storeContext.operatingStoreOf(employee);
			List<StockLineRequest> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()) + "/" + line.bucket(), "lines");
			LocalDateTime now = LocalDateTime.now(clock);
			Map<String, Product> products = stockService
					.lockProducts(lines.stream().map(line -> Texts.normalizeId(line.productId())).toList());
			StockWriteOff writeOff = new StockWriteOff(documentIds.next(DocumentIds.Type.WRITE_OFF, now), store,
					employee, now, request.reason().trim());
			List<StockService.Change> changes = new ArrayList<>();
			for (StockLineRequest line : lines) {
				Product product = products.get(Texts.normalizeId(line.productId()));
				writeOff.addDetail(product, line.bucket(), line.quantity(), product.getCostPrice());
				changes.add(new StockService.Change(store.getStoreId(), product.getProductId(), line.bucket(),
						-line.quantity(), MovementType.WRITE_OFF, null, null));
			}
			entityManager.persist(writeOff);
			entityManager.flush();
			stockService.apply(changes, writeOff.getWriteOffId(), employee, now);
			return mapper.toDto(writeOff, true);
		});
	}

	@Transactional(readOnly = true)
	public PageResponse<WriteOffDto> search(CurrentEmployee current, String query, String storeId, LocalDate from,
			LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.WRITE_OFF_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		Specification<StockWriteOff> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("employee", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (query != null && !query.isBlank()) {
				predicates.add(cb.like(cb.upper(root.get("writeOffId")),
						Likes.prefix(query.trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(writeOffRepository.findAll(spec, pageable),
				writeOffs -> writeOffs.stream().map(w -> mapper.toDto(w, false)).toList());
	}

	@Transactional(readOnly = true)
	public WriteOffDto get(CurrentEmployee current, String writeOffId) {
		String id = writeOffId.trim().toUpperCase(Locale.ROOT);
		StockWriteOff writeOff = writeOffRepository.findById(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.WRITE_OFF_NOT_FOUND,
						"Không tìm thấy phiếu xuất huỷ " + id, Map.of("writeOffId", id)));
		accessService.requireAt(current, Permission.WRITE_OFF_VIEW, writeOff.getStore().getStoreId());
		return mapper.toDto(writeOff, true);
	}
}
