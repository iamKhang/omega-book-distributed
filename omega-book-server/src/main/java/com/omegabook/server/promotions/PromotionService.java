package com.omegabook.server.promotions;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionLogDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionRequest;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.promotion.PromotionWarningDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionAction;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.ProductPromotionDetail;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.PromotionLog;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ProductPromotionDetailRepository;
import com.omegabook.server.repository.ProductRepository;
import com.omegabook.server.repository.PromotionLogRepository;
import com.omegabook.server.repository.PromotionRepository;
import com.omegabook.server.repository.StoreRepository;
import com.omegabook.server.sales.PricingCalculator;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Chương trình khuyến mãi: soạn nháp, kích hoạt, sửa, dừng sớm. Xem nghiệp vụ trong
 * {@code docs/nghiep-vu-khuyen-mai.md}.
 * <ul>
 * <li>Thao tác trên chương trình cần quyền {@link Permission#PROMOTION_MANAGE} tại MỌI cửa hàng chương trình áp
 * dụng (chương trình toàn chuỗi: mọi cửa hàng). Khi sửa danh sách cửa hàng thì cần quyền ở cả cửa hàng cũ và
 * mới.</li>
 * <li>Chương trình chưa bắt đầu sửa được mọi thứ; đang diễn ra chỉ sửa được tên, mô tả, ngày kết thúc, cho đổi trả;
 * đã kết thúc hoặc đã dừng thì không sửa được.</li>
 * <li>Mọi thao tác đều ghi lịch sử (người làm, thời điểm, nội dung thay đổi).</li>
 * </ul>
 */
@Service
public class PromotionService {

	static final String OVERLAP = "OVERLAP";
	static final String BELOW_COST = "BELOW_COST";

	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
	private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

	private final PromotionRepository promotionRepository;
	private final ProductPromotionDetailRepository detailRepository;
	private final PromotionLogRepository logRepository;
	private final ProductRepository productRepository;
	private final StoreRepository storeRepository;
	private final EmployeeRepository employeeRepository;
	private final AccessService accessService;
	private final CatalogMapper catalogMapper;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public PromotionService(PromotionRepository promotionRepository, ProductPromotionDetailRepository detailRepository,
			PromotionLogRepository logRepository, ProductRepository productRepository, StoreRepository storeRepository,
			EmployeeRepository employeeRepository, AccessService accessService, CatalogMapper catalogMapper,
			DocumentIds documentIds, TransactionRetry transactionRetry, EntityManager entityManager, Clock clock) {
		this.promotionRepository = promotionRepository;
		this.detailRepository = detailRepository;
		this.logRepository = logRepository;
		this.productRepository = productRepository;
		this.storeRepository = storeRepository;
		this.employeeRepository = employeeRepository;
		this.accessService = accessService;
		this.catalogMapper = catalogMapper;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- xem

	/**
	 * @param query   mã (bắt đầu bằng) hoặc tên (chứa) chương trình
	 * @param storeId chỉ lấy chương trình áp dụng tại cửa hàng này (gồm chương trình toàn chuỗi)
	 */
	@Transactional(readOnly = true)
	public PageResponse<PromotionSummaryDto> search(String query, PromotionKind kind, PromotionStatus status,
			String storeId, int page, int size) {
		LocalDate today = LocalDate.now(clock);
		var pageable = Paging.of(page, size,
				Sort.by(Sort.Direction.DESC, "startedDate").and(Sort.by(Sort.Direction.DESC, "promotionId")));
		Specification<Promotion> spec = (root, q, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (query != null && !query.isBlank()) {
				String text = query.trim();
				predicates.add(cb.or(
						cb.like(cb.upper(root.get("promotionId")),
								Likes.prefix(text.toUpperCase(Locale.ROOT)), Likes.ESCAPE),
						Likes.foldedContains(cb, root.get("name"), text)));
			}
			if (kind != null) {
				predicates.add(cb.equal(root.get("kind"), kind));
			}
			if (status != null) {
				predicates.add(statusPredicate(root, cb, status, today));
			}
			if (storeId != null && !storeId.isBlank()) {
				Subquery<Integer> atStore = q.subquery(Integer.class);
				Root<Promotion> other = atStore.from(Promotion.class);
				Join<Promotion, Store> store = other.join("stores");
				atStore.select(cb.literal(1)).where(cb.equal(other, root),
						cb.equal(store.get("storeId"), Texts.normalizeId(storeId)));
				predicates.add(cb.or(cb.isTrue(root.get("allStores")), cb.exists(atStore)));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(promotionRepository.findAll(spec, pageable), promotions -> {
			Map<String, Integer> counts = productCounts(promotions);
			return promotions.stream().map(promotion -> new PromotionSummaryDto(catalogMapper.toDto(promotion),
					promotion.status(today), promotion.isAllStores(),
					promotion.getStores().stream().map(Store::getName).toList(),
					counts.getOrDefault(promotion.getPromotionId(), 0))).toList();
		});
	}

	@Transactional(readOnly = true)
	public PromotionDetailDto get(String promotionId) {
		return toDetail(find(promotionId));
	}

	// ---------------------------------------------------------------- soạn, sửa

	/** Tạo chương trình ở trạng thái nháp (chưa áp dụng cho tới khi kích hoạt). */
	public PromotionDetailDto create(CurrentEmployee current, PromotionRequest request) {
		return transactionRetry.execute(() -> {
			LocalDate today = LocalDate.now(clock);
			Terms terms = Terms.of(request);
			terms.validate(today);
			List<Store> stores = stores(request.storeIds());
			requireManage(current, stores);
			StoreContext.requireActive(stores, java.util.Set.of());
			List<Product> products = terms.kind() == PromotionKind.PRODUCT ? products(request.productIds())
					: List.of();

			LocalDateTime now = LocalDateTime.now(clock);
			Promotion promotion = Promotion.draft(documentIds.next(DocumentIds.Type.PROMOTION, now), terms.kind(),
					now);
			terms.applyTo(promotion, request);
			promotion.setStores(stores);
			promotion.setProducts(products);
			entityManager.persist(promotion);
			entityManager.flush();
			log(current, promotion, PromotionAction.CREATED, "Tạo chương trình nháp", now);
			return toDetail(promotion);
		});
	}

	/**
	 * Sửa chương trình. Nháp, sắp diễn ra: sửa mọi thứ trừ loại. Đang diễn ra: chỉ tên, mô tả, ngày kết thúc (không
	 * trước hôm nay) và cho đổi trả; các trường khác phải giữ nguyên.
	 */
	public PromotionDetailDto update(CurrentEmployee current, String promotionId, PromotionRequest request) {
		return transactionRetry.execute(() -> {
			Promotion promotion = lock(promotionId);
			LocalDate today = LocalDate.now(clock);
			PromotionStatus status = promotion.status(today);
			if (status == PromotionStatus.ENDED || status == PromotionStatus.STOPPED) {
				throw notEditable(promotion, status,
						"Chương trình " + promotion.getPromotionId() + " " + status.displayName().toLowerCase(VIETNAMESE)
								+ ", không sửa được");
			}
			requireManage(current, promotion.getStores());
			if (request.kind() != promotion.getKind()) {
				throw FieldErrors.invalid("kind", "Không đổi được loại khuyến mãi của chương trình đã tạo");
			}
			Terms terms = Terms.of(request);
			Map<String, String> before = describe(promotion);

			if (status.fullyEditable()) {
				terms.validate(today);
				List<Store> stores = stores(request.storeIds());
				requireManage(current, stores);
				StoreContext.requireActive(stores, promotion.getStores().stream().map(Store::getStoreId).toList());
				List<Product> products = terms.kind() == PromotionKind.PRODUCT ? products(request.productIds())
						: List.of();
				terms.applyTo(promotion, request);
				promotion.setStores(stores);
				promotion.setProducts(products);
			} else {
				List<String> locked = terms.lockedDifferences(promotion, ids(request.storeIds()),
						ids(request.productIds()));
				if (!locked.isEmpty()) {
					throw new ApiException(ApiErrorCode.PROMOTION_NOT_EDITABLE,
							"Chương trình đang diễn ra chỉ sửa được tên, mô tả, ngày kết thúc và cho đổi trả. Muốn đổi "
									+ String.join(", ", locked).toLowerCase(VIETNAMESE)
									+ " thì dừng chương trình rồi tạo chương trình mới",
							Map.of("promotionId", promotion.getPromotionId(), "status", status.name(), "fields",
									locked));
				}
				if (request.endedDate().isBefore(today)) {
					throw FieldErrors.invalid("endedDate", "Ngày kết thúc không được trước hôm nay");
				}
				promotion.rename(request.name().trim(), blankToNull(request.description()));
				promotion.setEndedDate(request.endedDate());
				promotion.setAllowReturns(terms.allowReturns());
			}
			entityManager.flush();

			String changes = changes(before, describe(promotion));
			if (!changes.isEmpty()) {
				log(current, promotion, PromotionAction.UPDATED, changes, LocalDateTime.now(clock));
			}
			return toDetail(promotion);
		});
	}

	/** Kích hoạt chương trình nháp: áp dụng theo ngày bắt đầu, kết thúc. */
	public PromotionDetailDto activate(CurrentEmployee current, String promotionId) {
		return transactionRetry.execute(() -> {
			Promotion promotion = lock(promotionId);
			LocalDate today = LocalDate.now(clock);
			if (promotion.getState() != Promotion.State.DRAFT) {
				PromotionStatus status = promotion.status(today);
				throw notEditable(promotion, status, "Chương trình " + promotion.getPromotionId() + " "
						+ status.displayName().toLowerCase(VIETNAMESE) + ", chỉ kích hoạt được chương trình nháp");
			}
			requireManage(current, promotion.getStores());
			if (promotion.getEndedDate().isBefore(today)) {
				throw FieldErrors.invalid("endedDate", "Ngày kết thúc đã qua, hãy sửa ngày trước khi kích hoạt");
			}
			if (promotion.getKind() == PromotionKind.PRODUCT && promotion.getDetails().isEmpty()) {
				throw FieldErrors.invalid("productIds", "Chương trình chưa có sản phẩm nào");
			}
			promotion.activate();
			entityManager.flush();
			log(current, promotion, PromotionAction.ACTIVATED, "Áp dụng " + period(promotion),
					LocalDateTime.now(clock));
			return toDetail(promotion);
		});
	}

	/**
	 * Dừng chương trình sắp diễn ra hoặc đang diễn ra. Có hiệu lực ngay: hoá đơn tính tiền sau thời điểm này không
	 * còn được hưởng.
	 */
	public PromotionDetailDto stop(CurrentEmployee current, String promotionId, String reason) {
		return transactionRetry.execute(() -> {
			Promotion promotion = lock(promotionId);
			PromotionStatus status = promotion.status(LocalDate.now(clock));
			if (status != PromotionStatus.SCHEDULED && status != PromotionStatus.RUNNING) {
				throw notEditable(promotion, status,
						status == PromotionStatus.DRAFT ? "Chương trình nháp chưa áp dụng, hãy xoá thay vì dừng"
								: "Chương trình " + promotion.getPromotionId() + " "
										+ status.displayName().toLowerCase(VIETNAMESE) + ", không dừng được");
			}
			requireManage(current, promotion.getStores());
			LocalDateTime now = LocalDateTime.now(clock);
			promotion.stop(employee(current), reason.trim(), now);
			entityManager.flush();
			log(current, promotion, PromotionAction.STOPPED, "Lí do: " + reason.trim(), now);
			return toDetail(promotion);
		});
	}

	/** Xoá chương trình nháp (chưa từng áp dụng). */
	public void delete(CurrentEmployee current, String promotionId) {
		transactionRetry.execute(() -> {
			Promotion promotion = lock(promotionId);
			if (promotion.getState() != Promotion.State.DRAFT) {
				PromotionStatus status = promotion.status(LocalDate.now(clock));
				throw notEditable(promotion, status,
						"Chỉ xoá được chương trình nháp; chương trình đã kích hoạt thì dùng \"Dừng\"");
			}
			requireManage(current, promotion.getStores());
			promotionRepository.delete(promotion);
			entityManager.flush();
			return null;
		});
	}

	// ---------------------------------------------------------------- hỗ trợ

	/** Mã chương trình gõ tay không phân biệt hoa thường (mọi mã đều là chữ hoa). */
	private Promotion find(String promotionId) {
		String id = promotionId == null ? "" : Texts.normalizeId(promotionId);
		return promotionRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	private Promotion lock(String promotionId) {
		String id = promotionId == null ? "" : Texts.normalizeId(promotionId);
		return promotionRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
	}

	static ApiException notFound(String promotionId) {
		return new ApiException(ApiErrorCode.PROMOTION_NOT_FOUND,
				"Không tìm thấy chương trình khuyến mãi " + promotionId, Map.of("promotionId", promotionId));
	}

	private static ApiException notEditable(Promotion promotion, PromotionStatus status, String message) {
		return new ApiException(ApiErrorCode.PROMOTION_NOT_EDITABLE, message,
				Map.of("promotionId", promotion.getPromotionId(), "status", status.name()));
	}

	/**
	 * Cần quyền quản lí khuyến mãi tại mọi cửa hàng chương trình áp dụng.
	 *
	 * @param stores rỗng = toàn chuỗi
	 */
	private void requireManage(CurrentEmployee current, Collection<Store> stores) {
		Permission permission = Permission.PROMOTION_MANAGE;
		if (stores.isEmpty()) {
			List<String> missing = accessService.storeIds().stream()
					.filter(storeId -> !accessService.canAt(current, permission, storeId)).toList();
			if (!missing.isEmpty()) {
				throw new ApiException(ApiErrorCode.ACCESS_DENIED,
						"Chương trình toàn chuỗi cần quyền \"" + permission.displayName()
								+ "\" ở mọi cửa hàng; bạn chưa có quyền tại " + String.join(", ", missing)
								+ ". Hãy chọn cửa hàng áp dụng",
						Map.of("permission", permission.name(), "storeIds", missing));
			}
			return;
		}
		stores.forEach(store -> accessService.requireAt(current, permission, store.getStoreId()));
	}

	private List<Store> stores(List<String> storeIds) {
		List<String> ids = ids(storeIds).stream().toList();
		if (ids.isEmpty()) {
			return List.of();
		}
		List<Store> stores = storeRepository.findAllById(ids);
		if (stores.size() != ids.size()) {
			Set<String> found = stores.stream().map(Store::getStoreId).collect(Collectors.toSet());
			String missing = ids.stream().filter(id -> !found.contains(id)).findFirst().orElse("");
			throw new ApiException(ApiErrorCode.STORE_NOT_FOUND, "Không tìm thấy cửa hàng " + missing,
					Map.of("storeId", missing));
		}
		return stores;
	}

	private List<Product> products(List<String> productIds) {
		List<String> ids = ids(productIds).stream().toList();
		if (ids.isEmpty()) {
			throw FieldErrors.invalid("productIds", "Vui lòng chọn sản phẩm cho chương trình");
		}
		List<Product> products = productRepository.findByProductIdIn(ids);
		if (products.size() != ids.size()) {
			Set<String> found = products.stream().map(Product::getProductId).collect(Collectors.toSet());
			String missing = ids.stream().filter(id -> !found.contains(id)).findFirst().orElse("");
			throw FieldErrors.invalid("productIds", "Không tìm thấy sản phẩm có mã " + missing);
		}
		return products;
	}

	/** Mã đã bỏ khoảng trắng, chữ hoa, bỏ trùng, giữ thứ tự. */
	private static Set<String> ids(List<String> values) {
		Set<String> result = new LinkedHashSet<>();
		values.stream().filter(Objects::nonNull).map(Texts::normalizeId).filter(value -> !value.isEmpty())
				.forEach(result::add);
		return result;
	}

	private Employee employee(CurrentEmployee current) {
		return employeeRepository.findById(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
	}

	private void log(CurrentEmployee current, Promotion promotion, PromotionAction action, String detail,
			LocalDateTime now) {
		logRepository.save(new PromotionLog(promotion.getPromotionId(), now, employee(current), action, detail));
	}

	private Map<String, Integer> productCounts(List<Promotion> promotions) {
		List<String> ids = promotions.stream().filter(promotion -> promotion.getKind() == PromotionKind.PRODUCT)
				.map(Promotion::getPromotionId).toList();
		Map<String, Integer> counts = new HashMap<>();
		if (!ids.isEmpty()) {
			for (Object[] row : detailRepository.countByPromotion(ids)) {
				counts.put((String) row[0], ((Number) row[1]).intValue());
			}
		}
		return counts;
	}

	private static Predicate statusPredicate(Root<Promotion> root, jakarta.persistence.criteria.CriteriaBuilder cb,
			PromotionStatus status, LocalDate today) {
		var state = root.<Promotion.State>get("state");
		var started = root.<LocalDate>get("startedDate");
		var ended = root.<LocalDate>get("endedDate");
		Predicate active = cb.equal(state, Promotion.State.ACTIVE);
		return switch (status) {
		case DRAFT -> cb.equal(state, Promotion.State.DRAFT);
		case STOPPED -> cb.equal(state, Promotion.State.STOPPED);
		case SCHEDULED -> cb.and(active, cb.greaterThanOrEqualTo(ended, today), cb.greaterThan(started, today));
		case RUNNING -> cb.and(active, cb.greaterThanOrEqualTo(ended, today),
				cb.or(cb.isNull(started), cb.lessThanOrEqualTo(started, today)));
		case ENDED -> cb.and(active, cb.or(cb.isNull(ended), cb.lessThan(ended, today)));
		};
	}

	// ---------------------------------------------------------------- hiển thị

	private PromotionDetailDto toDetail(Promotion promotion) {
		LocalDate today = LocalDate.now(clock);
		PromotionStatus status = promotion.status(today);
		List<PromotionProductDto> products = promotion.getDetails().stream()
				.map(ProductPromotionDetail::getProduct)
				.sorted(java.util.Comparator.comparing(Product::getProductId))
				.map(product -> new PromotionProductDto(product.getProductId(), product.getName(), product.getPrice(),
						promotionPrice(promotion, product), product.getCostPrice() > 0 ? product.getCostPrice() : null))
				.toList();
		List<PromotionWarningDto> warnings = status == PromotionStatus.ENDED || status == PromotionStatus.STOPPED
				? List.of()
				: warnings(promotion, products, today);
		List<PromotionLogDto> history = logRepository.findHistory(promotion.getPromotionId()).stream()
				.map(log -> new PromotionLogDto(log.getCreatedAt(),
						log.getEmployee() == null ? null : log.getEmployee().getEmployeeId(),
						log.getEmployee() == null ? null : log.getEmployee().getName(), log.getAction(),
						log.getDetail()))
				.toList();
		Employee stoppedBy = promotion.getStoppedBy();
		return new PromotionDetailDto(catalogMapper.toDto(promotion), promotion.getDescription(), status,
				promotion.isAllStores(),
				promotion.getStores().stream()
						.map(store -> new StoreDto(store.getStoreId(), store.getName(), store.getAddress(), store.getPhoneNumber(), store.isActive())).toList(),
				products, promotion.getStoppedAt(), stoppedBy == null ? null : stoppedBy.getName(),
				promotion.getStopReason(), warnings, history);
	}

	private static double promotionPrice(Promotion promotion, Product product) {
		return product.getPrice() - PricingCalculator.unitDiscount(promotion.getDiscountType(),
				promotion.getDiscount(), product.getPrice());
	}

	/**
	 * Cảnh báo (không chặn): sản phẩm có chương trình khác đã kích hoạt trùng thời gian và trùng cửa hàng (khách được
	 * mức giảm tốt nhất), giá sau giảm thấp hơn giá vốn.
	 */
	private List<PromotionWarningDto> warnings(Promotion promotion, List<PromotionProductDto> products,
			LocalDate today) {
		if (promotion.getKind() != PromotionKind.PRODUCT || products.isEmpty()) {
			return List.of();
		}
		List<PromotionWarningDto> warnings = new ArrayList<>();
		Map<String, String> names = products.stream()
				.collect(Collectors.toMap(PromotionProductDto::productId, PromotionProductDto::name));
		LocalDate from = promotion.getStartedDate() == null ? today : promotion.getStartedDate();
		for (ProductPromotionDetail other : detailRepository.findOverlapping(names.keySet(),
				promotion.getPromotionId(), from, promotion.getEndedDate(), today)) {
			Promotion otherPromotion = other.getPromotion();
			if (!sharesStore(promotion, otherPromotion)) {
				continue;
			}
			warnings.add(new PromotionWarningDto(OVERLAP, other.getProductId(), names.get(other.getProductId()),
					"Đang có chương trình \"" + otherPromotion.getName() + "\" (" + period(otherPromotion)
							+ "); khách được mức giảm tốt nhất"));
		}
		for (PromotionProductDto product : products) {
			if (product.costPrice() != null && product.promotionPrice() < product.costPrice()) {
				warnings.add(new PromotionWarningDto(BELOW_COST, product.productId(), product.name(),
						"Giá sau giảm " + money(product.promotionPrice()) + " thấp hơn giá vốn "
								+ money(product.costPrice())));
			}
		}
		return warnings;
	}

	private static boolean sharesStore(Promotion first, Promotion second) {
		if (first.isAllStores() || second.isAllStores()) {
			return true;
		}
		Set<String> stores = first.getStores().stream().map(Store::getStoreId).collect(Collectors.toSet());
		return second.getStores().stream().anyMatch(store -> stores.contains(store.getStoreId()));
	}

	private static String period(Promotion promotion) {
		return (promotion.getStartedDate() == null ? "" : DATE.format(promotion.getStartedDate())) + " - "
				+ DATE.format(promotion.getEndedDate());
	}

	static String money(double amount) {
		return String.format(VIETNAMESE, "%,.0fđ", amount);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	// ---------------------------------------------------------------- lịch sử thay đổi

	/** Các trường hiển thị của chương trình, để ghi lịch sử "trước → sau". */
	private static Map<String, String> describe(Promotion promotion) {
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("Tên", promotion.getName());
		fields.put("Mô tả", Objects.toString(promotion.getDescription(), ""));
		fields.put("Từ ngày", promotion.getStartedDate() == null ? "" : DATE.format(promotion.getStartedDate()));
		fields.put("Đến ngày", DATE.format(promotion.getEndedDate()));
		fields.put("Cách giảm", promotion.getDiscountType().displayName());
		fields.put("Mức giảm", promotion.getDiscountType() == DiscountType.PERCENT
				? String.format(VIETNAMESE, "%,.2f%%", promotion.getDiscount())
				: money(promotion.getDiscount()));
		if (promotion.getKind() == PromotionKind.ORDER) {
			fields.put("Giảm tối đa", promotion.getMaxDiscount() == null ? "Không giới hạn"
					: money(promotion.getMaxDiscount()));
			fields.put("Đơn tối thiểu", money(promotion.getMinSubtotal()));
			fields.put("Đối tượng", audience(promotion.isMembersOnly(), promotion.getMinimumRank()));
			fields.put("Không áp dụng cho hàng đang giảm giá", yesNo(promotion.isExcludeDiscountedItems()));
		} else {
			fields.put("Cho đổi trả", yesNo(promotion.isAllowReturns()));
			fields.put("Sản phẩm", promotion.getDetails().stream().map(ProductPromotionDetail::getProductId)
					.collect(Collectors.toCollection(TreeSet::new)).toString());
		}
		fields.put("Cửa hàng", promotion.isAllStores() ? "Toàn chuỗi"
				: promotion.getStores().stream().map(Store::getStoreId).toList().toString());
		return fields;
	}

	private static String changes(Map<String, String> before, Map<String, String> after) {
		List<String> changes = new ArrayList<>();
		after.forEach((field, value) -> {
			String old = before.get(field);
			if (!Objects.equals(old, value)) {
				changes.add(field.equals("Sản phẩm") ? productChanges(old, value)
						: field + ": " + old + " → " + value);
			}
		});
		return String.join("; ", changes);
	}

	private static String productChanges(String before, String after) {
		Set<String> old = parseList(before);
		Set<String> now = parseList(after);
		Set<String> added = new TreeSet<>(now);
		added.removeAll(old);
		Set<String> removed = new TreeSet<>(old);
		removed.removeAll(now);
		List<String> parts = new ArrayList<>();
		if (!added.isEmpty()) {
			parts.add("thêm " + added.size() + " sản phẩm " + abbreviate(added));
		}
		if (!removed.isEmpty()) {
			parts.add("bỏ " + removed.size() + " sản phẩm " + abbreviate(removed));
		}
		return "Sản phẩm: " + String.join(", ", parts);
	}

	private static Set<String> parseList(String value) {
		Set<String> result = new TreeSet<>();
		if (value != null && value.length() > 2) {
			for (String item : value.substring(1, value.length() - 1).split(", ")) {
				result.add(item);
			}
		}
		return result;
	}

	private static String abbreviate(Set<String> ids) {
		List<String> list = List.copyOf(ids);
		return list.size() <= 5 ? list.toString()
				: list.subList(0, 5).toString().replace("]", ", ... ]");
	}

	static String audience(boolean membersOnly, CustomerRank minimumRank) {
		if (!membersOnly) {
			return "Mọi khách";
		}
		return minimumRank == null || minimumRank == CustomerRank.NOTHING ? "Thành viên"
				: "Thành viên từ hạng " + minimumRank.displayName();
	}

	private static String yesNo(boolean value) {
		return value ? "Có" : "Không";
	}
}
