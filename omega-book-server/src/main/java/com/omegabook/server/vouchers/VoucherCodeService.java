package com.omegabook.server.vouchers;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

import org.hibernate.Session;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherRedemptionDto;
import com.omegabook.common.enums.VoucherAction;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeSource;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.VoucherBatch;
import com.omegabook.server.domain.VoucherCode;
import com.omegabook.server.domain.VoucherEvent;
import com.omegabook.server.domain.VoucherRedemption;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.VoucherCodeRepository;
import com.omegabook.server.repository.VoucherEventRepository;
import com.omegabook.server.repository.VoucherRedemptionRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;

/**
 * Mã của đợt voucher: sinh, nhập mã đối tác, phát hành, huỷ, xem (che mã), xuất, tra một mã.
 * <ul>
 * <li>Sinh, nhập: khoá ghi dòng đợt (đếm số mã của đợt an toàn). Sinh dùng {@code ON CONFLICT DO NOTHING}: mã trùng
 * (rất hiếm) thì sinh mã khác. Nhập mã đối tác là "tất cả hoặc không": có mã lỗi thì không nhập mã nào, lỗi trả về
 * theo vị trí ({@code errors["codes[i]"]}).</li>
 * <li>Phát hành, huỷ: khoá đọc dòng đợt ({@code FOR SHARE}, chặn sửa hay dừng đợt cùng lúc) rồi khoá các dòng mã theo
 * thứ tự codeID ({@code FOR NO KEY UPDATE}, như khoá của Hibernate khi thanh toán) trong cùng một câu SQL (đổi trạng
 * thái và ghi nhật ký từng mã).</li>
 * <li>Mã chỉ hiện đầy đủ cho người có quyền xuất mã tại mọi cửa hàng của đợt; người khác thấy mã đã che.</li>
 * </ul>
 */
@Service
public class VoucherCodeService {

	/** Số mã tối đa của một đợt. */
	public static final int MAX_CODES_PER_BATCH = 100_000;
	/** Số mã tối đa mỗi lần sinh, nhập, chọn để phát hành hay huỷ. */
	public static final int MAX_CODES_PER_REQUEST = 10_000;
	/** Số lỗi tối đa liệt kê khi nhập mã. */
	static final int MAX_LISTED_ERRORS = 1_000;
	private static final int MAX_GENERATE_ROUNDS = 20;
	private static final int CHUNK = 1_000;
	private static final Locale VIETNAMESE = Locale.forLanguageTag("vi-VN");

	private enum Mode {
		ALL, IDS, RANGE, CUSTOMER
	}

	/**
	 * Các mã được chọn: điều kiện SQL thêm vào câu chọn mã (tham số theo thứ tự) và mô tả để ghi nhật ký.
	 */
	private record Selection(Mode mode, String condition, List<Object> params, int requested, String description) {
	}

	private final VoucherBatchService batches;
	private final VoucherCodeRepository codeRepository;
	private final VoucherRedemptionRepository redemptionRepository;
	private final VoucherEventRepository eventRepository;
	private final CustomerRepository customerRepository;
	private final VoucherAccess access;
	private final VoucherMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final String defaultCustomerId;
	private final Clock clock;
	private RandomGenerator random = new SecureRandom();

	public VoucherCodeService(VoucherBatchService batches, VoucherCodeRepository codeRepository,
			VoucherRedemptionRepository redemptionRepository, VoucherEventRepository eventRepository,
			CustomerRepository customerRepository, VoucherAccess access, VoucherMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager, OmegaProperties properties, Clock clock) {
		this.batches = batches;
		this.codeRepository = codeRepository;
		this.redemptionRepository = redemptionRepository;
		this.eventRepository = eventRepository;
		this.customerRepository = customerRepository;
		this.access = access;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.defaultCustomerId = properties.sales().defaultCustomerId();
		this.clock = clock;
	}

	/** Chỉ dùng trong test: thay nguồn ngẫu nhiên (giả lập mã sinh ra trùng mã đã có). */
	void useRandom(RandomGenerator random) {
		this.random = random;
	}

	// ---------------------------------------------------------------- xem

	/**
	 * Mã của đợt, theo thứ tự tạo. Mã bị che nếu người gọi không có quyền xuất mã tại mọi cửa hàng của đợt.
	 *
	 * @param status {@link VoucherCodeStatus#EXPIRED}: đã phát hành mà hạn dùng đã qua
	 * @param query  một phần mã (bỏ gạch nối, không phân biệt hoa thường)
	 */
	@Transactional(readOnly = true)
	public PageResponse<VoucherCodeDto> codes(CurrentEmployee current, String batchId, VoucherCodeStatus status,
			String query, int page, int size) {
		VoucherBatch batch = batches.find(batchId);
		access.requireView(current, batch);
		boolean masked = !access.canExport(current, batch);
		LocalDate today = LocalDate.now(clock);
		String text = VoucherCodes.normalize(query);
		Specification<VoucherCode> spec = (root, q, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.equal(root.get("batch").get("batchId"), batch.getBatchId()));
			if (status != null) {
				var state = root.<VoucherCode.State>get("state");
				var validTo = root.<LocalDate>get("validTo");
				predicates.add(switch (status) {
				case NEW -> cb.equal(state, VoucherCode.State.NEW);
				case USED -> cb.equal(state, VoucherCode.State.USED);
				case CANCELLED -> cb.equal(state, VoucherCode.State.CANCELLED);
				case ISSUED -> cb.and(cb.equal(state, VoucherCode.State.ISSUED),
						cb.greaterThanOrEqualTo(validTo, today));
				case EXPIRED -> cb.and(cb.equal(state, VoucherCode.State.ISSUED), cb.lessThan(validTo, today));
				});
			}
			if (text != null && !text.isEmpty()) {
				predicates.add(cb.like(root.get("code"), "%" + escapeLike(text) + "%", '\\'));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.ASC, "id"));
		return Paging.toResponse(codeRepository.findAll(spec, pageable), codes -> toDtos(codes, masked, today));
	}

	/**
	 * Tra một mã (nhập đúng mã, có hoặc không có gạch nối): trạng thái, đợt, các lần dùng và toàn bộ lịch sử.
	 * Người tra đã biết mã nên mã hiện đầy đủ. Cần xem được đợt của mã (quyền quản lí hoặc xuất voucher tại ít nhất
	 * một cửa hàng của đợt).
	 */
	@Transactional(readOnly = true)
	public VoucherLookupDto lookup(CurrentEmployee current, String input) {
		String code = VoucherCodes.normalize(input);
		if (code == null || code.isEmpty() || !VoucherCodes.isPossibleCode(code)) {
			throw codeNotFound(input == null ? "" : input.trim(), "Mã voucher không đúng định dạng");
		}
		VoucherCode found = codeRepository.findByCode(code)
				.orElseThrow(() -> codeNotFound(VoucherCodes.format(code), null));
		access.requireView(current, found.getBatch());
		LocalDate today = LocalDate.now(clock);
		List<VoucherRedemption> history = redemptionRepository.findHistory(found.getId());
		VoucherRedemption active = history.stream().filter(VoucherRedemption::isActive).findFirst().orElse(null);
		List<VoucherEventDto> events = new ArrayList<>();
		events.add(creation(found));
		eventRepository.findByCode(found.getId()).stream().map(VoucherMapper::toDto).forEach(events::add);
		return new VoucherLookupDto(VoucherMapper.toDto(found, false, active, today),
				batches.detail(current, found.getBatch()),
				history.stream().map(VoucherMapper::toDto).toList(), events);
	}

	/** Toàn bộ mã của đợt, không che (quyền xuất mã tại mọi cửa hàng của đợt). Ghi nhật ký "Xuất mã". */
	public VoucherExportDto export(CurrentEmployee current, String batchId) {
		return transactionRetry.execute(() -> {
			VoucherBatch batch = batches.find(batchId);
			access.requireExport(current, batch);
			LocalDate today = LocalDate.now(clock);
			List<VoucherCode> codes = codeRepository.findAllOfBatch(batch.getBatchId());
			Map<Long, VoucherRedemption> used = redemptionRepository.findActiveOfBatch(batch.getBatchId()).stream()
					.collect(Collectors.toMap(redemption -> redemption.getCode().getId(), Function.identity(),
							(first, second) -> first));
			LocalDateTime now = batches.now();
			batches.log(current, batch, VoucherAction.EXPORTED, "Xuất " + codes.size() + " mã", now);
			return new VoucherExportDto(batches.detail(current, batch),
					codes.stream().map(code -> VoucherMapper.toDto(code, false, used.get(code.getId()), today))
							.toList(),
					now);
		});
	}

	// ---------------------------------------------------------------- sinh, nhập

	/** Sinh mã mới (chưa phát hành) cho đợt nháp hoặc đang chạy. */
	public VoucherCodesResult generate(CurrentEmployee current, String batchId, int quantity) {
		if (quantity < 1 || quantity > MAX_CODES_PER_REQUEST) {
			throw FieldErrors.invalid("quantity", "Mỗi lần sinh từ 1 đến 10.000 mã");
		}
		return transactionRetry.execute(() -> {
			VoucherBatch batch = batches.lock(batchId);
			LocalDate today = LocalDate.now(clock);
			requireAddable(batch, today);
			access.requireManage(current, batch);
			requireRoom(batch, quantity, "quantity");

			LocalDateTime now = batches.now();
			int inserted = 0;
			for (int round = 0; inserted < quantity; round++) {
				if (round >= MAX_GENERATE_ROUNDS) {
					throw new ApiException(ApiErrorCode.CONCURRENT_UPDATE);
				}
				Set<String> candidates = new LinkedHashSet<>();
				while (candidates.size() < quantity - inserted) {
					candidates.add(VoucherCodes.generate(batch.getPrefix(), random));
				}
				inserted += insertCodes(batch.getBatchId(), candidates, VoucherCodeSource.GENERATED, now, true);
			}
			batches.log(current, batch, VoucherAction.GENERATED, "Sinh " + quantity + " mã", now);
			return result(batch, quantity, 0, List.of(), today);
		});
	}

	/**
	 * Nhập mã của đối tác (đã đọc từ file Excel mẫu ở máy khách). Tất cả hoặc không: mã sai định dạng, trùng trong
	 * danh sách hay đã có trong hệ thống thì báo lỗi theo vị trí ({@code errors["codes[i]"]}, i tính từ 0) và không
	 * nhập mã nào.
	 */
	public VoucherCodesResult importCodes(CurrentEmployee current, String batchId, List<String> codes) {
		if (codes == null || codes.isEmpty()) {
			throw FieldErrors.invalid("codes", "Danh sách mã trống");
		}
		if (codes.size() > MAX_CODES_PER_REQUEST) {
			throw FieldErrors.invalid("codes", "Mỗi lần nhập tối đa 10.000 mã");
		}
		return transactionRetry.execute(() -> {
			VoucherBatch batch = batches.lock(batchId);
			LocalDate today = LocalDate.now(clock);
			requireAddable(batch, today);
			access.requireManage(current, batch);
			requireRoom(batch, codes.size(), "codes");

			TreeMap<Integer, String> errors = new TreeMap<>();
			Map<String, Integer> firstIndex = new LinkedHashMap<>();
			for (int i = 0; i < codes.size(); i++) {
				String raw = codes.get(i);
				String problem = VoucherCodes.importProblem(raw);
				String code = VoucherCodes.normalize(raw);
				if (problem != null) {
					errors.put(i, describe(i, raw, problem));
				} else if (firstIndex.containsKey(code)) {
					errors.put(i, describe(i, raw, "Trùng với mã thứ " + (firstIndex.get(code) + 1) + " trong danh sách"));
				} else {
					firstIndex.put(code, i);
				}
			}
			List<String> unique = new ArrayList<>(firstIndex.keySet());
			for (int from = 0; from < unique.size(); from += CHUNK) {
				for (String existing : codeRepository
						.findExistingCodes(unique.subList(from, Math.min(unique.size(), from + CHUNK)))) {
					int index = firstIndex.get(existing);
					errors.put(index, describe(index, codes.get(index), "Mã đã có trong hệ thống"));
				}
			}
			if (!errors.isEmpty()) {
				throw importRejected(errors);
			}

			LocalDateTime now = batches.now();
			insertCodes(batch.getBatchId(), unique, VoucherCodeSource.IMPORTED, now, false);
			batches.log(current, batch, VoucherAction.IMPORTED, "Nhập " + unique.size() + " mã của đối tác", now);
			return result(batch, unique.size(), 0, List.of(), today);
		});
	}

	// ---------------------------------------------------------------- phát hành, huỷ

	/**
	 * Phát hành mã của đợt đang chạy: tất cả mã chưa phát hành, các mã đã chọn, một dãy mã (theo thứ tự tạo, tính cả
	 * hai đầu) hoặc một mã cho một khách hàng (bắt buộc với đợt gắn mã với khách). Hạn dùng của mã = từ
	 * max(ngày bắt đầu, hôm nay) đến min(ngày kết thúc, hôm nay + số ngày dùng − 1). Mã không ở trạng thái chưa phát
	 * hành thì bỏ qua ({@link VoucherCodesResult#skipped()}).
	 * <p>
	 * Mã trả về hiện đầy đủ khi phát hành cho khách (để đưa cho khách) hoặc người gọi có quyền xuất mã; ngược lại bị
	 * che.
	 */
	public VoucherCodesResult issue(CurrentEmployee current, String batchId, IssueCodesRequest request) {
		Mode mode = issueMode(request);
		return transactionRetry.execute(() -> {
			VoucherBatch batch = batches.share(batchId);
			LocalDate today = LocalDate.now(clock);
			VoucherBatchStatus status = batch.status(today);
			if (status != VoucherBatchStatus.ACTIVE) {
				throw VoucherBatchService.notEditable(batch, status, status == VoucherBatchStatus.DRAFT
						? "Đợt " + batch.getBatchId() + " chưa kích hoạt, hãy kích hoạt trước khi phát hành mã"
						: "Đợt " + batch.getBatchId() + " " + status.displayName().toLowerCase(VIETNAMESE)
								+ ", không phát hành được mã");
			}
			access.requireManage(current, batch);
			if (batch.isCustomerBound() && mode != Mode.CUSTOMER) {
				throw FieldErrors.invalid("customerId",
						"Đợt gắn mã với khách hàng: hãy chọn khách để phát hành từng mã");
			}
			VoucherBatch.Validity validity = batch.validity(today);
			if (validity == null) {
				throw VoucherBatchService.notEditable(batch, status,
						"Mã phát hành hôm nay không có ngày dùng nào (đợt bắt đầu ngày "
								+ VoucherTerms.date(batch.getStartDate()) + ", mỗi mã dùng " + batch.getValidDays()
								+ " ngày). Hãy phát hành gần ngày bắt đầu hơn hoặc sửa đợt");
			}
			Customer customer = mode == Mode.CUSTOMER ? customer(request.customerId()) : null;
			Selection selection = select(batch, mode, request.codeIds(), request.fromCode(), request.toCode(),
					!access.canExport(current, batch));

			LocalDateTime now = batches.now();
			String note = VoucherTerms.blankToNull(request.note());
			String validityText = VoucherTerms.date(validity.from()) + " - " + VoucherTerms.date(validity.to());
			String codeDetail = VoucherEvent.truncate("Hạn dùng " + validityText
					+ (customer == null ? "" : "; khách " + customerText(customer))
					+ (note == null ? "" : "; ghi chú: " + note));
			String sql = """
					WITH target AS (
						SELECT codeID FROM VoucherCode
						WHERE batchID = ? AND status = 'NEW' AND (%s)
						ORDER BY codeID %s
					), issued AS (
						UPDATE VoucherCode c SET status = 'ISSUED', validFrom = ?, validTo = ?, customerID = ?,
							issuedAt = ?, issuedBy = ?, issueNote = ?
						FROM target t WHERE c.codeID = t.codeID
						RETURNING c.codeID
					)
					INSERT INTO VoucherEvent (batchID, codeID, action, employeeID, detail, at)
					SELECT ?, codeID, 'ISSUED', ?, ?, ? FROM issued
					RETURNING codeID
					""".formatted(selection.condition(),
					mode == Mode.CUSTOMER ? "LIMIT 1 FOR NO KEY UPDATE SKIP LOCKED" : "FOR NO KEY UPDATE");
			List<Object> params = new ArrayList<>();
			params.add(batch.getBatchId());
			params.addAll(selection.params());
			params.addAll(Arrays.asList(validity.from(), validity.to(),
					customer == null ? null : customer.getCustomerId(), now, current.employeeId(), note,
					batch.getBatchId(), current.employeeId(), codeDetail, now));
			List<Long> issued = queryIds(sql, params);
			if (issued.isEmpty()) {
				throw noCode(batch, mode);
			}

			String summary = "Phát hành " + issued.size() + " mã" + selection.description()
					+ (customer == null ? "" : " cho khách " + customerText(customer)) + "; hạn dùng " + validityText
					+ (note == null ? "" : "; ghi chú: " + note);
			batches.log(current, batch, VoucherAction.ISSUED, VoucherEvent.truncate(summary), now);
			boolean masked = mode != Mode.CUSTOMER && !access.canExport(current, batch);
			return result(batch, issued.size(), Math.max(0, selection.requested() - issued.size()),
					codesOf(issued, masked, today), today);
		});
	}

	/** Huỷ mã chưa phát hành hoặc đã phát hành (chưa dùng); mã đã dùng hay đã huỷ thì bỏ qua. */
	public VoucherCodesResult cancel(CurrentEmployee current, String batchId, CancelCodesRequest request) {
		Mode mode = cancelMode(request);
		if (request.reason() == null || request.reason().isBlank()) {
			throw FieldErrors.invalid("reason", "Vui lòng nhập lí do huỷ");
		}
		String reason = request.reason().trim();
		return transactionRetry.execute(() -> {
			VoucherBatch batch = batches.share(batchId);
			LocalDate today = LocalDate.now(clock);
			access.requireManage(current, batch);
			Selection selection = select(batch, mode, request.codeIds(), request.fromCode(), request.toCode(),
					!access.canExport(current, batch));

			LocalDateTime now = batches.now();
			String sql = """
					WITH target AS (
						SELECT codeID FROM VoucherCode
						WHERE batchID = ? AND status IN ('NEW', 'ISSUED') AND (%s)
						ORDER BY codeID FOR NO KEY UPDATE
					), cancelled AS (
						UPDATE VoucherCode c SET status = 'CANCELLED', cancelledAt = ?, cancelledBy = ?, cancelReason = ?
						FROM target t WHERE c.codeID = t.codeID
						RETURNING c.codeID
					)
					INSERT INTO VoucherEvent (batchID, codeID, action, employeeID, detail, at)
					SELECT ?, codeID, 'CANCELLED', ?, ?, ? FROM cancelled
					RETURNING codeID
					""".formatted(selection.condition());
			List<Object> params = new ArrayList<>();
			params.add(batch.getBatchId());
			params.addAll(selection.params());
			params.addAll(Arrays.asList(now, current.employeeId(), reason, batch.getBatchId(), current.employeeId(),
					VoucherEvent.truncate("Lí do: " + reason), now));
			List<Long> cancelled = queryIds(sql, params);
			if (cancelled.isEmpty()) {
				throw new ApiException(ApiErrorCode.VOUCHER_NO_CODE_AVAILABLE,
						"Các mã đã chọn đều đã dùng hoặc đã huỷ, không có mã nào để huỷ",
						Map.of("batchId", batch.getBatchId()));
			}
			batches.log(current, batch, VoucherAction.CANCELLED, VoucherEvent
					.truncate("Huỷ " + cancelled.size() + " mã" + selection.description() + "; lí do: " + reason),
					now);
			return result(batch, cancelled.size(), Math.max(0, selection.requested() - cancelled.size()), List.of(),
					today);
		});
	}

	// ---------------------------------------------------------------- hỗ trợ

	/** Chỉ thêm mã vào đợt nháp hoặc đang chạy. */
	private static void requireAddable(VoucherBatch batch, LocalDate today) {
		VoucherBatchStatus status = batch.status(today);
		if (status != VoucherBatchStatus.DRAFT && status != VoucherBatchStatus.ACTIVE) {
			throw VoucherBatchService.notEditable(batch, status, "Đợt " + batch.getBatchId() + " "
					+ status.displayName().toLowerCase(VIETNAMESE) + ", không thêm mã được");
		}
	}

	private void requireRoom(VoucherBatch batch, int adding, String field) {
		long existing = codeRepository.countByBatch_BatchId(batch.getBatchId());
		if (existing + adding > MAX_CODES_PER_BATCH) {
			throw FieldErrors.invalid(field, "Mỗi đợt tối đa 100.000 mã; đợt đã có " + VoucherTerms.number(existing)
					+ " mã, chỉ thêm được " + VoucherTerms.number(Math.max(0, MAX_CODES_PER_BATCH - existing))
					+ " mã nữa");
		}
	}

	private static Mode issueMode(IssueCodesRequest request) {
		boolean range = hasRange(request.fromCode(), request.toCode());
		boolean customer = request.customerId() != null && !request.customerId().isBlank();
		int chosen = (request.all() ? 1 : 0) + (request.codeIds().isEmpty() ? 0 : 1) + (range ? 1 : 0)
				+ (customer ? 1 : 0);
		if (chosen != 1) {
			throw FieldErrors.invalid("mode", "Chọn đúng một cách phát hành: tất cả mã chưa phát hành, các mã đã "
					+ "chọn, một dãy mã hoặc một mã cho khách hàng");
		}
		return request.all() ? Mode.ALL
				: !request.codeIds().isEmpty() ? Mode.IDS : range ? Mode.RANGE : Mode.CUSTOMER;
	}

	private static Mode cancelMode(CancelCodesRequest request) {
		boolean range = hasRange(request.fromCode(), request.toCode());
		if (range == !request.codeIds().isEmpty()) {
			throw FieldErrors.invalid("mode", "Chọn các mã cần huỷ hoặc nhập một dãy mã");
		}
		return range ? Mode.RANGE : Mode.IDS;
	}

	private static boolean hasRange(String fromCode, String toCode) {
		boolean from = fromCode != null && !fromCode.isBlank();
		boolean to = toCode != null && !toCode.isBlank();
		if (from != to) {
			throw FieldErrors.invalid(from ? "toCode" : "fromCode", "Vui lòng nhập cả mã đầu và mã cuối của dãy");
		}
		return from;
	}

	/**
	 * Điều kiện chọn mã; kiểm tra các mã được chọn thuộc đợt.
	 *
	 * @param masked che mã trong mô tả ghi nhật ký (người làm không xem được mã đầy đủ)
	 */
	private Selection select(VoucherBatch batch, Mode mode, List<Long> codeIds, String fromCode, String toCode,
			boolean masked) {
		String batchId = batch.getBatchId();
		return switch (mode) {
		case ALL -> new Selection(mode, "TRUE", List.of(), 0, " (tất cả mã chưa phát hành)");
		case CUSTOMER -> new Selection(mode, "TRUE", List.of(), 1, "");
		case IDS -> {
			Set<Long> ids = codeIds.stream().filter(Objects::nonNull).collect(Collectors.toCollection(LinkedHashSet::new));
			if (ids.size() > MAX_CODES_PER_REQUEST) {
				throw FieldErrors.invalid("codeIds", "Mỗi lần chọn tối đa 10.000 mã");
			}
			Set<Long> found = new LinkedHashSet<>();
			List<Long> list = new ArrayList<>(ids);
			for (int from = 0; from < list.size(); from += CHUNK) {
				found.addAll(codeRepository.findExistingIdsInBatch(batchId,
						list.subList(from, Math.min(list.size(), from + CHUNK))));
			}
			List<Long> missing = ids.stream().filter(id -> !found.contains(id)).limit(20).toList();
			if (!missing.isEmpty()) {
				throw new ApiException(ApiErrorCode.VOUCHER_CODE_NOT_FOUND,
						"Có " + (ids.size() - found.size()) + " mã đã chọn không thuộc đợt " + batchId,
						Map.of("batchId", batchId, "codeIds", missing));
			}
			yield new Selection(mode, "codeID = ANY(?)", List.of((Object) ids.toArray(Long[]::new)), ids.size(),
					" (" + ids.size() + " mã đã chọn)");
		}
		case RANGE -> {
			long fromId = codeId(batch, fromCode, "fromCode");
			long toId = codeId(batch, toCode, "toCode");
			long low = Math.min(fromId, toId);
			long high = Math.max(fromId, toId);
			long count = codeRepository.countInRange(batchId, low, high);
			if (count > MAX_CODES_PER_BATCH) {
				throw FieldErrors.invalid("toCode", "Dãy mã quá dài");
			}
			yield new Selection(mode, "codeID BETWEEN ? AND ?", List.of(low, high), (int) count,
					" (dãy " + display(fromCode, masked) + " đến " + display(toCode, masked) + ")");
		}
		};
	}

	/** codeID của một mã (đã chuẩn hoá) trong đợt. */
	private long codeId(VoucherBatch batch, String code, String field) {
		String normalized = VoucherCodes.normalize(code);
		List<Object[]> rows = codeRepository.findIdsInBatch(batch.getBatchId(), List.of(normalized));
		if (rows.isEmpty()) {
			throw new ApiException(ApiErrorCode.VOUCHER_CODE_NOT_FOUND,
					"Không tìm thấy mã " + code.trim() + " trong đợt " + batch.getBatchId(),
					Map.of("batchId", batch.getBatchId(), "field", field));
		}
		return ((Number) rows.get(0)[0]).longValue();
	}

	private Customer customer(String customerId) {
		String id = Texts.normalizeId(customerId);
		Customer customer = customerRepository.findById(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND, "Không tìm thấy khách hàng " + id,
						Map.of("customerId", id)));
		if (customer.getCustomerId().equals(defaultCustomerId)) {
			throw FieldErrors.invalid("customerId", "Không phát hành mã cho khách lẻ; hãy chọn khách hàng thành viên");
		}
		return customer;
	}

	private static String customerText(Customer customer) {
		return customer.getName() + " (" + customer.getCustomerId() + ")";
	}

	private static ApiException noCode(VoucherBatch batch, Mode mode) {
		String message = mode == Mode.ALL || mode == Mode.CUSTOMER
				? "Đợt " + batch.getBatchId() + " không còn mã chưa phát hành; hãy sinh hoặc nhập thêm mã"
				: "Các mã đã chọn đều đã phát hành, đã dùng hoặc đã huỷ";
		return new ApiException(ApiErrorCode.VOUCHER_NO_CODE_AVAILABLE, message,
				Map.of("batchId", batch.getBatchId()));
	}

	private static ApiException codeNotFound(String code, String message) {
		return new ApiException(ApiErrorCode.VOUCHER_CODE_NOT_FOUND,
				message == null ? "Không tìm thấy mã voucher " + code : message, Map.of("voucherCode", code));
	}

	private static String describe(int index, String raw, String problem) {
		String shown = raw == null ? "" : raw.strip();
		return "Mã thứ " + (index + 1) + (shown.isEmpty() ? "" : " (" + abbreviate(shown) + ")") + ": " + problem;
	}

	private static String abbreviate(String text) {
		return text.length() <= 30 ? text : text.substring(0, 30) + "…";
	}

	private static ApiException importRejected(TreeMap<Integer, String> errors) {
		Map<String, String> listed = new LinkedHashMap<>();
		errors.entrySet().stream().limit(MAX_LISTED_ERRORS)
				.forEach(entry -> listed.put("codes[" + entry.getKey() + "]", entry.getValue()));
		String first = errors.firstEntry().getValue();
		String message = errors.size() == 1 ? first + ". Chưa nhập mã nào"
				: "Có " + VoucherTerms.number(errors.size()) + " mã không nhập được (" + first + "...). Chưa nhập mã nào";
		Map<String, Object> properties = new HashMap<>();
		properties.put("errors", listed);
		properties.put("errorCount", errors.size());
		return new ApiException(ApiErrorCode.VALIDATION_FAILED, message, properties);
	}

	/** Mã hiển thị trong nhật ký đợt: che nếu người làm không xem được mã đầy đủ. */
	private static String display(String input, boolean masked) {
		String normalized = VoucherCodes.normalize(input);
		VoucherCodeSource source = VoucherCodes.isWellFormed(normalized) ? VoucherCodeSource.GENERATED
				: VoucherCodeSource.IMPORTED;
		return masked ? VoucherCodes.mask(normalized, source) : VoucherCodes.format(normalized, source);
	}

	private VoucherCodesResult result(VoucherBatch batch, int affected, int skipped, List<VoucherCodeDto> codes,
			LocalDate today) {
		return new VoucherCodesResult(affected, skipped, mapper.counts(batch.getBatchId(), today), codes);
	}

	/** Tối đa {@link VoucherCodesResult#MAX_CODES} mã đầu tiên trong danh sách. */
	private List<VoucherCodeDto> codesOf(List<Long> ids, boolean masked, LocalDate today) {
		List<Long> shown = ids.stream().sorted().limit(VoucherCodesResult.MAX_CODES).toList();
		return toDtos(codeRepository.findWithCustomer(shown), masked, today);
	}

	private List<VoucherCodeDto> toDtos(List<VoucherCode> codes, boolean masked, LocalDate today) {
		List<Long> used = codes.stream().filter(code -> code.getState() == VoucherCode.State.USED)
				.map(VoucherCode::getId).toList();
		Map<Long, VoucherRedemption> redemptions = used.isEmpty() ? Map.of()
				: redemptionRepository.findActive(used).stream()
						.collect(Collectors.toMap(redemption -> redemption.getCode().getId(), Function.identity(),
								(first, second) -> first));
		return codes.stream().map(code -> VoucherMapper.toDto(code, masked, redemptions.get(code.getId()), today))
				.toList();
	}

	/** Dòng "Tạo mã" đầu lịch sử của một mã: lấy từ dòng tóm tắt lần sinh hoặc nhập đã tạo ra mã. */
	private VoucherEventDto creation(VoucherCode code) {
		VoucherAction action = code.getSource() == VoucherCodeSource.IMPORTED ? VoucherAction.IMPORTED
				: VoucherAction.GENERATED;
		Optional<VoucherEvent> summary = eventRepository.findFirstByBatchIdAndCodeIdIsNullAndActionInAndOccurredAt(
				code.getBatch().getBatchId(), List.of(VoucherAction.GENERATED, VoucherAction.IMPORTED),
				code.getCreatedAt());
		if (summary.isEmpty()) {
			return new VoucherEventDto(0, code.getCreatedAt(), action, null, null, null, null, "Tạo mã");
		}
		VoucherEvent event = summary.get();
		VoucherEventDto dto = VoucherMapper.toDto(event);
		return new VoucherEventDto(dto.eventId(), dto.at(), dto.action(), dto.employeeId(), dto.employeeName(),
				dto.storeId(), dto.orderId(), "Tạo mã (" + event.getDetail() + ")");
	}

	/** Thêm mã chưa phát hành; trả về số mã đã thêm. */
	private int insertCodes(String batchId, Collection<String> codes, VoucherCodeSource source, LocalDateTime now,
			boolean skipExisting) {
		if (codes.isEmpty()) {
			return 0;
		}
		String sql = "INSERT INTO VoucherCode (batchID, code, status, source, createdAt) "
				+ "SELECT ?, c, 'NEW', ?, ? FROM unnest(CAST(? AS varchar[])) WITH ORDINALITY AS t(c, n) ORDER BY n"
				+ (skipExisting ? " ON CONFLICT (code) DO NOTHING" : "");
		List<Object> params = Arrays.asList(batchId, source.name(), now, codes.toArray(String[]::new));
		entityManager.flush();
		return entityManager.unwrap(Session.class).doReturningWork(connection -> {
			try (PreparedStatement statement = connection.prepareStatement(sql)) {
				bind(connection, statement, params);
				return statement.executeUpdate();
			}
		});
	}

	/** Chạy câu SQL trả về một cột codeID (đã sắp tăng dần). */
	private List<Long> queryIds(String sql, List<Object> params) {
		entityManager.flush();
		List<Long> ids = entityManager.unwrap(Session.class).doReturningWork(connection -> {
			try (PreparedStatement statement = connection.prepareStatement(sql)) {
				bind(connection, statement, params);
				List<Long> result = new ArrayList<>();
				try (ResultSet rows = statement.executeQuery()) {
					while (rows.next()) {
						result.add(rows.getLong(1));
					}
				}
				return result;
			}
		});
		return ids.stream().sorted().toList();
	}

	private static void bind(Connection connection, PreparedStatement statement, List<Object> params)
			throws SQLException {
		for (int i = 0; i < params.size(); i++) {
			int index = i + 1;
			switch (params.get(i)) {
			case null -> statement.setNull(index, Types.VARCHAR);
			case Long[] ids -> statement.setArray(index, connection.createArrayOf("bigint", ids));
			case String[] texts -> statement.setArray(index, connection.createArrayOf("varchar", texts));
			case Object value -> statement.setObject(index, value);
			}
		}
	}

	private static String escapeLike(String text) {
		return text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
	}
}
