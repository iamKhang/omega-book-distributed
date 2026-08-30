package com.omegabook.server.inventory;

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
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.enums.StocktakeStatus;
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
import com.omegabook.server.domain.Stocktake;
import com.omegabook.server.domain.StocktakeLine;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.StockLevelRepository;
import com.omegabook.server.repository.StocktakeRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Kiểm kê hàng bán được tại một cửa hàng. Cửa hàng trưởng mở phiếu (toàn bộ, theo loại hoặc danh sách sản
 * phẩm), nhân viên nhập số đếm, cửa hàng trưởng cân bằng kho. Tồn sổ sách được chụp lại ở thời điểm nhập số đếm
 * nên hàng bán ra sau đó không làm sai chênh lệch; khi cân bằng chỉ cộng/trừ đúng phần chênh lệch.
 */
@Service
public class StocktakeService {

	private final StocktakeRepository stocktakeRepository;
	private final ProductRepository productRepository;
	private final StockLevelRepository stockLevelRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final InventoryMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;

	public StocktakeService(StocktakeRepository stocktakeRepository, ProductRepository productRepository,
			StockLevelRepository stockLevelRepository, StockService stockService, StoreContext storeContext,
			DocumentIds documentIds, InventoryMapper mapper, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accessService = accessService;
		this.stocktakeRepository = stocktakeRepository;
		this.productRepository = productRepository;
		this.stockLevelRepository = stockLevelRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	public StocktakeDto open(CurrentEmployee current, StocktakeRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Store store = storeContext.lockActive(storeContext.storeOf(employee));
			if (stocktakeRepository.existsByStoreStoreIdAndStatus(store.getStoreId(), StocktakeStatus.OPEN)) {
				throw new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS,
						"Cửa hàng đang có phiếu kiểm kê chưa hoàn tất, hãy cân bằng hoặc huỷ phiếu đó trước",
						Map.of("storeId", store.getStoreId()));
			}
			List<Product> products;
			String scope;
			if (!request.productIds().isEmpty()) {
				List<String> ids = request.productIds().stream().map(String::trim).distinct().toList();
				products = productRepository.findByProductIdIn(ids);
				if (products.size() != ids.size()) {
					var found = products.stream().map(Product::getProductId).collect(Collectors.toSet());
					String missing = ids.stream().filter(id -> !found.contains(id)).findFirst().orElse("");
					throw FieldErrors.invalid("productIds", "Không tìm thấy sản phẩm có mã " + missing);
				}
				scope = "Theo danh sách (" + ids.size() + " sản phẩm)";
			} else if (request.kind() != null) {
				products = productRepository.findAll(
						(root, q, cb) -> cb.equal(root.get("kind"), request.kind()), Sort.by("productId"));
				scope = request.kind().displayName();
			} else {
				products = productRepository.findAll(Sort.by("productId"));
				scope = "Toàn bộ";
			}
			if (products.isEmpty()) {
				throw FieldErrors.invalid("productIds", "Không có sản phẩm nào để kiểm kê");
			}
			LocalDateTime now = LocalDateTime.now(clock);
			Stocktake stocktake = new Stocktake(documentIds.next(DocumentIds.Type.STOCKTAKE, now), store, scope,
					employee, now, blankToNull(request.note()));
			products.stream().sorted(java.util.Comparator.comparing(Product::getProductId))
					.forEach(stocktake::addLine);
			entityManager.persist(stocktake);
			entityManager.flush();
			return mapper.toDto(stocktake, true);
		});
	}

	/** Nhập (hoặc xoá, khi số đếm để trống) số đếm của các sản phẩm. */
	public StocktakeDto count(CurrentEmployee current, String stocktakeId, CountRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Stocktake stocktake = lockOpen(stocktakeId);
			accessService.requireHome(current, Permission.STOCKTAKE_COUNT, stocktake.getStore());
			List<CountLine> lines = request.lines();
			DocumentAccess.requireDistinct(lines, line -> Texts.normalizeId(line.productId()), "lines");
			Map<String, StocktakeLine> byProduct = stocktake.getLines().stream()
					.collect(Collectors.toMap(StocktakeLine::getProductId, Function.identity()));
			String storeId = stocktake.getStore().getStoreId();
			Map<String, Integer> onHand = new HashMap<>();
			stockLevelRepository
					.findByStore(storeId, lines.stream().map(line -> Texts.normalizeId(line.productId())).toList())
					.forEach(level -> onHand.put(level.getProductId(), level.getOnHand()));
			LocalDateTime now = LocalDateTime.now(clock);
			for (int i = 0; i < lines.size(); i++) {
				CountLine line = lines.get(i);
				String productId = Texts.normalizeId(line.productId());
				StocktakeLine stocktakeLine = byProduct.get(productId);
				if (stocktakeLine == null) {
					throw FieldErrors.invalid("lines[" + i + "].productId",
							"Sản phẩm " + productId + " không thuộc phiếu " + stocktake.getStocktakeId());
				}
				stocktakeLine.count(line.countedQuantity(), onHand.getOrDefault(productId, 0),
						blankToNull(line.reason()), employee, now);
			}
			entityManager.flush();
			return mapper.toDto(stocktake, true);
		});
	}

	/** Cân bằng kho theo số đếm. Sản phẩm chưa đếm giữ nguyên tồn. */
	public StocktakeDto balance(CurrentEmployee current, String stocktakeId) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Stocktake stocktake = lockOpen(stocktakeId);
			accessService.requireAt(current, Permission.STOCKTAKE_BALANCE, stocktake.getStore().getStoreId());
			List<StocktakeLine> counted = stocktake.getLines().stream().filter(StocktakeLine::isCounted).toList();
			if (counted.isEmpty()) {
				throw FieldErrors.invalid("lines", "Chưa nhập số đếm cho sản phẩm nào");
			}
			List<StocktakeLine> changed = counted.stream().filter(line -> line.difference() != 0).toList();
			for (StocktakeLine line : changed) {
				if (line.getReason() == null) {
					throw FieldErrors.invalid("lines",
							"Sản phẩm " + line.getProductId() + " bị lệch " + line.difference() + ", cần ghi nguyên nhân");
				}
			}
			String storeId = stocktake.getStore().getStoreId();
			LocalDateTime now = LocalDateTime.now(clock);
			stockService.lockProducts(changed.stream().map(StocktakeLine::getProductId).toList());
			List<StockService.Change> changes = new ArrayList<>();
			for (StocktakeLine line : changed) {
				int available = stockService.lockLevel(storeId, line.getProductId()).getOnHand();
				// Hàng đã bán sau khi đếm có thể làm tồn hiện tại nhỏ hơn phần thiếu: không để tồn âm.
				int delta = Math.max(line.difference(), -available);
				changes.add(new StockService.Change(storeId, line.getProductId(), StockBucket.SELLABLE, delta,
						MovementType.STOCKTAKE, null, line.getReason()));
			}
			stocktake.balance(employee, now);
			stockService.apply(changes, stocktake.getStocktakeId(), employee, now);
			return mapper.toDto(stocktake, true);
		});
	}

	public StocktakeDto cancel(CurrentEmployee current, String stocktakeId) {
		return transactionRetry.execute(() -> {
			Employee employee = storeContext.employee(current);
			Stocktake stocktake = lockOpen(stocktakeId);
			accessService.requireAt(current, Permission.STOCKTAKE_BALANCE, stocktake.getStore().getStoreId());
			stocktake.cancel(employee, LocalDateTime.now(clock));
			entityManager.flush();
			return mapper.toDto(stocktake, true);
		});
	}

	@Transactional(readOnly = true)
	public PageResponse<StocktakeDto> search(CurrentEmployee current, String query, StocktakeStatus status,
			String storeId, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.STOCKTAKE_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
		Specification<Stocktake> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("createdBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (query != null && !query.isBlank()) {
				predicates.add(cb.like(cb.upper(root.get("stocktakeId")),
						Likes.prefix(query.trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			DocumentAccess.addDateRange(predicates, cb, root.get("createdAt"), from, to);
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(stocktakeRepository.findAll(spec, pageable),
				stocktakes -> stocktakes.stream().map(s -> mapper.toDto(s, false)).toList());
	}

	@Transactional(readOnly = true)
	public StocktakeDto get(CurrentEmployee current, String stocktakeId) {
		Stocktake stocktake = stocktakeRepository.findById(normalize(stocktakeId))
				.orElseThrow(() -> notFound(stocktakeId));
		accessService.requireAt(current, Permission.STOCKTAKE_VIEW, stocktake.getStore().getStoreId());
		return mapper.toDto(stocktake, true);
	}

	private Stocktake lockOpen(String stocktakeId) {
		Stocktake stocktake = stocktakeRepository.findForUpdate(normalize(stocktakeId))
				.orElseThrow(() -> notFound(stocktakeId));
		if (stocktake.getStatus() != StocktakeStatus.OPEN) {
			throw new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS,
					"Phiếu " + stocktake.getStocktakeId() + " đang ở trạng thái \""
							+ stocktake.getStatus().displayName() + "\", không thực hiện được thao tác này",
					Map.of("stocktakeId", stocktake.getStocktakeId(), "status", stocktake.getStatus().name()));
		}
		return stocktake;
	}

	private static String normalize(String id) {
		return id.trim().toUpperCase(Locale.ROOT);
	}

	private static ApiException notFound(String stocktakeId) {
		String id = normalize(stocktakeId);
		return new ApiException(ApiErrorCode.STOCKTAKE_NOT_FOUND, "Không tìm thấy phiếu kiểm kê " + id,
				Map.of("stocktakeId", id));
	}
}
