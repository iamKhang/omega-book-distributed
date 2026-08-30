package com.omegabook.server.vouchers;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherEvent;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.StoreRepository;
import com.omegabook.server.repository.VoucherBatchRepository;
import com.omegabook.server.repository.VoucherCodeRepository;
import com.omegabook.server.repository.VoucherEventRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Đợt phát hành voucher: soạn nháp, kích hoạt, sửa, dừng, xoá nháp. Xem nghiệp vụ trong
 * {@code docs/nghiep-vu-voucher.md}.
 * <ul>
 * <li>Thao tác trên đợt cần quyền quản lí voucher tại MỌI cửa hàng đợt áp dụng ({@link VoucherAccess}).</li>
 * <li>Đợt nháp sửa được mọi thứ (trừ tiền tố khi đã có mã); đợt đã kích hoạt chỉ sửa được tên, mô tả, ngày kết
 * thúc; đợt đã dừng không sửa được.</li>
 * <li>Mọi thao tác ghi nhật ký đợt ({@link VoucherEvent} không gắn mã).</li>
 * </ul>
 */
@Service
public class VoucherBatchService {

	private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

	private final VoucherBatchRepository batchRepository;
	private final VoucherCodeRepository codeRepository;
	private final VoucherEventRepository eventRepository;
	private final StoreRepository storeRepository;
	private final EmployeeRepository employeeRepository;
	private final VoucherAccess access;
	private final VoucherMapper mapper;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public VoucherBatchService(VoucherBatchRepository batchRepository, VoucherCodeRepository codeRepository,
			VoucherEventRepository eventRepository, StoreRepository storeRepository,
			EmployeeRepository employeeRepository, VoucherAccess access, VoucherMapper mapper, DocumentIds documentIds,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock) {
		this.batchRepository = batchRepository;
		this.codeRepository = codeRepository;
		this.eventRepository = eventRepository;
		this.storeRepository = storeRepository;
		this.employeeRepository = employeeRepository;
		this.access = access;
		this.mapper = mapper;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- xem

	/**
	 * Danh sách đợt người gọi xem được (có quyền quản lí hoặc xuất voucher tại ít nhất một cửa hàng của đợt; đợt toàn
	 * chuỗi: ở bất kì cửa hàng nào), mới tạo trước.
	 *
	 * @param query   mã đợt (bắt đầu bằng), tên (chứa) hoặc tiền tố mã
	 * @param storeId chỉ lấy đợt áp dụng tại cửa hàng này (gồm đợt toàn chuỗi)
	 */
	@Transactional(readOnly = true)
	public PageResponse<VoucherBatchSummaryDto> search(CurrentEmployee current, String query,
			VoucherBatchStatus status, String storeId, int page, int size) {
		LocalDate today = LocalDate.now(clock);
		Set<String> viewStores = access.viewStores(current);
		boolean everything = access.viewsEverything(viewStores);
		var pageable = Paging.of(page, size,
				Sort.by(Sort.Direction.DESC, "createdAt").and(Sort.by(Sort.Direction.DESC, "batchId")));
		Specification<VoucherBatch> spec = (root, q, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (query != null && !query.isBlank()) {
				String text = query.trim();
				String upper = text.toUpperCase(Locale.ROOT);
				predicates.add(cb.or(cb.like(cb.upper(root.get("batchId")), Likes.prefix(upper), Likes.ESCAPE),
						Likes.foldedContains(cb, root.get("name"), text),
						cb.equal(root.get("prefix"), VoucherCodes.normalize(text))));
			}
			if (status != null) {
				predicates.add(statusPredicate(root, cb, status, today));
			}
			if (storeId != null && !storeId.isBlank()) {
				predicates.add(cb.or(cb.isTrue(root.get("allStores")),
						cb.exists(atStores(root, q.subquery(Integer.class), cb, Set.of(Texts.normalizeId(storeId))))));
			}
			if (!everything) {
				predicates.add(viewStores.isEmpty() ? cb.disjunction()
						: cb.or(cb.isTrue(root.get("allStores")),
								cb.exists(atStores(root, q.subquery(Integer.class), cb, viewStores))));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(batchRepository.findAll(spec, pageable), batches -> {
			Map<String, VoucherCodeCounts> counts = mapper
					.counts(batches.stream().map(VoucherBatch::getBatchId).toList(), today);
			return batches.stream().map(batch -> mapper.toSummary(batch,
					counts.getOrDefault(batch.getBatchId(), VoucherCodeCounts.EMPTY), today)).toList();
		});
	}

	@Transactional(readOnly = true)
	public VoucherBatchDetailDto get(CurrentEmployee current, String batchId) {
		VoucherBatch batch = find(batchId);
		access.requireView(current, batch);
		return detail(current, batch);
	}

	/** Nhật ký của đợt, mới nhất trước. */
	@Transactional(readOnly = true)
	public PageResponse<VoucherEventDto> events(CurrentEmployee current, String batchId, int page, int size) {
		VoucherBatch batch = find(batchId);
		access.requireView(current, batch);
		var pageable = Paging.of(page, size,
				Sort.by(Sort.Direction.DESC, "occurredAt").and(Sort.by(Sort.Direction.DESC, "id")));
		return Paging.toResponse(eventRepository.findByBatchIdAndCodeIdIsNull(batch.getBatchId(), pageable),
				events -> events.stream().map(VoucherMapper::toDto).toList());
	}

	/** Cảnh báo (không chặn) cho điều kiện đang soạn, để màn hình hiện trước khi lưu. */
	public List<VoucherWarningDto> warnings(VoucherBatchRequest request) {
		if (request == null || request.discountType() == null) {
			return List.of();
		}
		return VoucherTerms.of(request).warnings();
	}

	// ---------------------------------------------------------------- soạn, sửa

	/** Tạo đợt ở trạng thái nháp (chưa phát hành được mã cho tới khi kích hoạt). */
	public VoucherBatchDetailDto create(CurrentEmployee current, VoucherBatchRequest request) {
		return transactionRetry.execute(() -> {
			LocalDate today = LocalDate.now(clock);
			VoucherTerms terms = VoucherTerms.of(request);
			terms.validate(today);
			List<Store> stores = stores(request.storeIds());
			access.requireManage(current, stores);
			StoreContext.requireActive(stores, java.util.Set.of());

			LocalDateTime now = now();
			VoucherBatch batch = VoucherBatch.draft(documentIds.next(DocumentIds.Type.VOUCHER_BATCH, now),
					employee(current), now);
			terms.applyTo(batch, request);
			batch.setStores(stores);
			entityManager.persist(batch);
			entityManager.flush();
			log(current, batch, VoucherAction.BATCH_CREATED,
					"Tạo đợt nháp: " + terms.discountText() + "; " + terms.validityText(), now);
			return detail(current, batch);
		});
	}

	/**
	 * Sửa đợt. Nháp: sửa mọi thứ (tiền tố chỉ đổi được khi chưa có mã). Đã kích hoạt (kể cả đã hết hạn): chỉ tên,
	 * mô tả, ngày kết thúc (không trước hôm nay); các trường khác phải giữ nguyên. Mã đã phát hành giữ hạn dùng đã
	 * gán.
	 */
	public VoucherBatchDetailDto update(CurrentEmployee current, String batchId, VoucherBatchRequest request) {
		return transactionRetry.execute(() -> {
			VoucherBatch batch = lock(batchId);
			LocalDate today = LocalDate.now(clock);
			VoucherBatchStatus status = batch.status(today);
			if (status == VoucherBatchStatus.STOPPED) {
				throw notEditable(batch, status, "Đợt " + batch.getBatchId() + " đã dừng, không sửa được");
			}
			access.requireManage(current, batch);
			VoucherTerms terms = VoucherTerms.of(request);
			Map<String, String> before = describe(batch);

			if (status == VoucherBatchStatus.DRAFT) {
				terms.validate(today);
				if (!terms.prefix().equals(batch.getPrefix())
						&& codeRepository.existsByBatch_BatchId(batch.getBatchId())) {
					throw FieldErrors.invalid("prefix", "Đợt đã có mã, không đổi được tiền tố");
				}
				List<Store> stores = stores(request.storeIds());
				access.requireManage(current, stores);
				StoreContext.requireActive(stores, batch.getStores().stream().map(Store::getStoreId).toList());
				terms.applyTo(batch, request);
				batch.setStores(stores);
			} else {
				List<String> locked = terms.lockedDifferences(batch, ids(request.storeIds()));
				if (!locked.isEmpty()) {
					throw new ApiException(ApiErrorCode.VOUCHER_BATCH_NOT_EDITABLE,
							"Đợt đã kích hoạt chỉ sửa được tên, mô tả và ngày kết thúc. Muốn đổi "
									+ String.join(", ", locked).toLowerCase(VIETNAMESE)
									+ " thì dừng đợt rồi tạo đợt mới",
							Map.of("batchId", batch.getBatchId(), "status", status.name(), "fields", locked));
				}
				LocalDate endDate = request.endDate();
				if (endDate == null && batch.getValidDays() == null) {
					throw FieldErrors.invalid("endDate", "Vui lòng nhập ngày kết thúc của đợt");
				}
				if (endDate != null && !endDate.equals(batch.getEndDate()) && endDate.isBefore(today)) {
					throw FieldErrors.invalid("endDate", "Ngày kết thúc không được trước hôm nay");
				}
				if (endDate != null && batch.getStartDate() != null && endDate.isBefore(batch.getStartDate())) {
					throw FieldErrors.invalid("endDate", "Ngày kết thúc phải từ ngày bắt đầu trở đi");
				}
				batch.rename(request.name().trim(), VoucherTerms.blankToNull(request.description()));
				batch.setEndDate(endDate);
			}
			entityManager.flush();

			String changes = changes(before, describe(batch));
			if (!changes.isEmpty()) {
				log(current, batch, VoucherAction.BATCH_UPDATED, changes, now());
			}
			return detail(current, batch);
		});
	}

	/** Kích hoạt đợt nháp: từ đây phát hành được mã. */
	public VoucherBatchDetailDto activate(CurrentEmployee current, String batchId) {
		return transactionRetry.execute(() -> {
			VoucherBatch batch = lock(batchId);
			LocalDate today = LocalDate.now(clock);
			if (batch.getState() != VoucherBatch.State.DRAFT) {
				VoucherBatchStatus status = batch.status(today);
				throw notEditable(batch, status, "Đợt " + batch.getBatchId() + " "
						+ status.displayName().toLowerCase(VIETNAMESE) + ", chỉ kích hoạt được đợt nháp");
			}
			access.requireManage(current, batch);
			if (batch.getEndDate() != null && batch.getEndDate().isBefore(today)) {
				throw FieldErrors.invalid("endDate", "Ngày kết thúc đã qua, hãy sửa ngày trước khi kích hoạt");
			}
			batch.activate();
			entityManager.flush();
			log(current, batch, VoucherAction.BATCH_ACTIVATED,
					"Kích hoạt; hạn dùng: " + VoucherTerms.of(batch).validityText(), now());
			return detail(current, batch);
		});
	}

	/**
	 * Dừng đợt đã kích hoạt. Có hiệu lực ngay: mọi mã chưa dùng của đợt không dùng được nữa (mã đã dùng giữ nguyên).
	 */
	public VoucherBatchDetailDto stop(CurrentEmployee current, String batchId, String reason) {
		return transactionRetry.execute(() -> {
			VoucherBatch batch = lock(batchId);
			VoucherBatchStatus status = batch.status(LocalDate.now(clock));
			if (batch.getState() != VoucherBatch.State.ACTIVE) {
				throw notEditable(batch, status,
						status == VoucherBatchStatus.DRAFT ? "Đợt nháp chưa phát hành, hãy xoá thay vì dừng"
								: "Đợt " + batch.getBatchId() + " đã dừng");
			}
			access.requireManage(current, batch);
			LocalDateTime now = now();
			String text = reason.trim();
			batch.stop(employee(current), text, now);
			entityManager.flush();
			log(current, batch, VoucherAction.BATCH_STOPPED, "Lí do: " + text, now);
			return detail(current, batch);
		});
	}

	/** Xoá đợt nháp cùng các mã chưa phát hành của đợt. */
	public void delete(CurrentEmployee current, String batchId) {
		transactionRetry.execute(() -> {
			VoucherBatch batch = lock(batchId);
			if (batch.getState() != VoucherBatch.State.DRAFT) {
				throw notEditable(batch, batch.status(LocalDate.now(clock)),
						"Chỉ xoá được đợt nháp; đợt đã kích hoạt thì dùng \"Dừng\"");
			}
			access.requireManage(current, batch);
			eventRepository.deleteByBatch(batch.getBatchId());
			codeRepository.deleteByBatch(batch.getBatchId());
			batchRepository.delete(batch);
			entityManager.flush();
			return null;
		});
	}

	// ---------------------------------------------------------------- dùng chung với VoucherCodeService

	/** Mã đợt gõ tay không phân biệt hoa thường. */
	VoucherBatch find(String batchId) {
		String id = normalizeBatchId(batchId);
		return batchRepository.findById(id).orElseThrow(() -> notFound(id));
	}

	/** Khoá ghi dòng đợt. */
	VoucherBatch lock(String batchId) {
		String id = normalizeBatchId(batchId);
		return batchRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
	}

	/** Khoá đọc dòng đợt ({@code FOR SHARE}). */
	VoucherBatch share(String batchId) {
		String id = normalizeBatchId(batchId);
		return batchRepository.findForShare(id).orElseThrow(() -> notFound(id));
	}

	VoucherBatchDetailDto detail(CurrentEmployee current, VoucherBatch batch) {
		LocalDate today = LocalDate.now(clock);
		return mapper.toDetail(batch, mapper.counts(batch.getBatchId(), today), access.canManage(current, batch),
				access.canExport(current, batch), today);
	}

	Employee employee(CurrentEmployee current) {
		return employeeRepository.findById(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
	}

	/** Thời điểm hiện tại, cắt tới micro giây như cột {@code timestamp(6)}. */
	LocalDateTime now() {
		return LocalDateTime.now(clock).truncatedTo(ChronoUnit.MICROS);
	}

	void log(CurrentEmployee current, VoucherBatch batch, VoucherAction action, String detail, LocalDateTime now) {
		eventRepository.save(new VoucherEvent(batch.getBatchId(), null, action, employee(current), null, null,
				detail, now));
	}

	static ApiException notFound(String batchId) {
		return new ApiException(ApiErrorCode.VOUCHER_BATCH_NOT_FOUND, "Không tìm thấy đợt voucher " + batchId,
				Map.of("batchId", batchId));
	}

	static ApiException notEditable(VoucherBatch batch, VoucherBatchStatus status, String message) {
		return new ApiException(ApiErrorCode.VOUCHER_BATCH_NOT_EDITABLE, message,
				Map.of("batchId", batch.getBatchId(), "status", status.name()));
	}

	// ---------------------------------------------------------------- hỗ trợ

	private static String normalizeBatchId(String batchId) {
		return batchId == null ? "" : Texts.normalizeId(batchId);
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

	/** Mã đã bỏ khoảng trắng, chữ hoa, bỏ trùng, giữ thứ tự. */
	private static Set<String> ids(List<String> values) {
		Set<String> result = new LinkedHashSet<>();
		values.stream().filter(Objects::nonNull).map(Texts::normalizeId).filter(value -> !value.isEmpty())
				.forEach(result::add);
		return result;
	}

	private static Subquery<Integer> atStores(Root<VoucherBatch> root, Subquery<Integer> subquery, CriteriaBuilder cb,
			Set<String> storeIds) {
		Root<VoucherBatch> other = subquery.from(VoucherBatch.class);
		Join<VoucherBatch, Store> store = other.join("stores");
		subquery.select(cb.literal(1)).where(cb.equal(other, root), store.get("storeId").in(storeIds));
		return subquery;
	}

	private static Predicate statusPredicate(Root<VoucherBatch> root, CriteriaBuilder cb, VoucherBatchStatus status,
			LocalDate today) {
		var state = root.<VoucherBatch.State>get("state");
		var ended = root.<LocalDate>get("endDate");
		return switch (status) {
		case DRAFT -> cb.equal(state, VoucherBatch.State.DRAFT);
		case STOPPED -> cb.equal(state, VoucherBatch.State.STOPPED);
		case ACTIVE -> cb.and(cb.equal(state, VoucherBatch.State.ACTIVE),
				cb.or(cb.isNull(ended), cb.greaterThanOrEqualTo(ended, today)));
		case ENDED -> cb.and(cb.equal(state, VoucherBatch.State.ACTIVE), cb.lessThan(ended, today));
		};
	}

	/** Nội dung đợt theo từng mục, để ghi nhật ký phần thay đổi. */
	private static Map<String, String> describe(VoucherBatch batch) {
		VoucherTerms terms = VoucherTerms.of(batch);
		Map<String, String> fields = new LinkedHashMap<>();
		fields.put("Tên", batch.getName());
		fields.put("Mô tả", Objects.toString(batch.getDescription(), ""));
		fields.put("Tiền tố", batch.getPrefix());
		fields.put("Mức giảm", terms.discountText());
		fields.put("Đơn tối thiểu", VoucherTerms.money(batch.getMinSubtotal()));
		fields.put("Đối tượng khách", terms.audienceText());
		fields.put("Dùng cùng khuyến mãi hoá đơn", batch.isCombineWithOrderPromotion() ? "Có" : "Không");
		fields.put("Không áp dụng cho hàng đang giảm giá", batch.isExcludeDiscountedItems() ? "Có" : "Không");
		fields.put("Gắn mã với khách hàng", batch.isCustomerBound() ? "Có" : "Không");
		fields.put("Hạn dùng", terms.validityText());
		fields.put("Cửa hàng", batch.isAllStores() ? "Toàn chuỗi"
				: String.join(", ", batch.getStores().stream().map(Store::getStoreId).toList()));
		return fields;
	}

	private static String changes(Map<String, String> before, Map<String, String> after) {
		List<String> lines = new ArrayList<>();
		after.forEach((field, value) -> {
			String old = before.get(field);
			if (!Objects.equals(old, value)) {
				lines.add(field + ": " + (old == null || old.isEmpty() ? "(trống)" : old) + " → "
						+ (value == null || value.isEmpty() ? "(trống)" : value));
			}
		});
		return String.join("; ", lines);
	}
}
