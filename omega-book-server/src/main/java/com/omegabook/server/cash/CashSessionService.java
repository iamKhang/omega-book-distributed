package com.omegabook.server.cash;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.cash.CashCountLine;
import com.omegabook.common.dto.cash.CashDropDto;
import com.omegabook.common.dto.cash.CashDropRequest;
import com.omegabook.common.dto.cash.CashSessionDto;
import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.CloseCashSessionRequest;
import com.omegabook.common.dto.cash.Denominations;
import com.omegabook.common.dto.cash.NoteRequest;
import com.omegabook.common.dto.cash.OpenCashSessionRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CashSessionStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.devices.WebDevice;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.CashCount;
import com.omegabook.server.domain.CashDrop;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.CashDropRepository;
import com.omegabook.server.repository.CashSessionRepository;
import com.omegabook.server.repository.DayCloseRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.repository.RegisterRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Ca thu ngân: mở ca (đếm tiền đầu ca), nộp tiền giữa ca, kết ca (đếm mù, có người đồng kiểm), giải trình và duyệt
 * chênh lệch. Thiết kế: {@code docs/nghiep-vu-ca-va-quy-tien-mat.md}.
 */
@Service
public class CashSessionService {

	private final CashSessionRepository sessionRepository;
	private final CashDropRepository dropRepository;
	private final RegisterRepository registerRepository;
	private final DayCloseRepository dayCloseRepository;
	private final StoreRepository storeRepository;
	private final RegisterService registerService;
	private final CashTotals cashTotals;
	private final CashConfirmations confirmations;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final PaymentAttemptRepository paymentAttemptRepository;
	private final Duration paymentCloseGrace;

	public CashSessionService(CashSessionRepository sessionRepository, CashDropRepository dropRepository,
			RegisterRepository registerRepository, DayCloseRepository dayCloseRepository,
			StoreRepository storeRepository, RegisterService registerService, CashTotals cashTotals,
			CashConfirmations confirmations, StoreContext storeContext, AccessService accessService,
			DocumentIds documentIds, TransactionRetry transactionRetry, EntityManager entityManager, Clock clock,
			PaymentAttemptRepository paymentAttemptRepository, OmegaProperties properties) {
		this.paymentAttemptRepository = paymentAttemptRepository;
		this.paymentCloseGrace = properties.payments().closeGrace();
		this.sessionRepository = sessionRepository;
		this.dropRepository = dropRepository;
		this.registerRepository = registerRepository;
		this.dayCloseRepository = dayCloseRepository;
		this.storeRepository = storeRepository;
		this.registerService = registerService;
		this.cashTotals = cashTotals;
		this.confirmations = confirmations;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- mở ca

	public CashSessionDto open(CurrentEmployee current, OpenCashSessionRequest request) {
		return open(current, request, WebDevice.NOT_WEB);
	}

	/**
	 * Mở ca. Từ bản web ({@code device.web()}): quầy là quầy của máy đã đăng kí (máy chưa đăng kí, bị thu hồi thì từ
	 * chối); {@code registerId} gửi kèm phải đúng quầy đó. Máy quầy JavaFX, Swing chọn quầy tường minh.
	 */
	public CashSessionDto open(CurrentEmployee current, OpenCashSessionRequest request, WebDevice device) {
		String requested = request.registerId() == null || request.registerId().isBlank() ? null
				: request.registerId().trim();
		String registerId;
		if (device.web()) {
			device.require();
			if (requested != null) {
				device.requireRegister(requested);
			}
			registerId = device.registerId();
		} else if (requested == null) {
			throw FieldErrors.invalid("registerId", "Vui lòng chọn quầy");
		} else {
			registerId = requested;
		}
		return transactionRetry.execute(() -> {
			String storeId = accessService.requireHome(current, Permission.SALE_CREATE);
			// Khoá cửa hàng: không mở ca chen ngang lúc đang kết toán ngày.
			Store store = storeRepository.findForUpdate(storeId).orElseThrow(() -> storeNotFound(storeId));
			// Đọc lại sau khi khoá (cửa hàng có thể đã nạp trước đó trong transaction này, khi tính quyền).
			storeContext.lockActive(store, jakarta.persistence.LockModeType.PESSIMISTIC_WRITE);
			Register register = registerRepository.findForUpdate(registerId)
					.orElseThrow(() -> RegisterService.notFound(registerId));
			if (!register.getStore().getStoreId().equals(storeId)) {
				throw new ApiException(ApiErrorCode.OTHER_STORE,
						"Quầy " + register.getName() + " thuộc cửa hàng " + register.getStore().getName()
								+ "; chỉ mở ca được ở quầy của cửa hàng bạn",
						Map.of("registerId", register.getRegisterId()));
			}
			if (!register.isActive()) {
				throw new ApiException(ApiErrorCode.REGISTER_INACTIVE,
						"Quầy " + register.getName() + " đã ngưng sử dụng", Map.of("registerId", register.getRegisterId()));
			}
			String openId = sessionRepository.findOpenIdAt(register.getRegisterId()).orElse(null);
			if (openId != null) {
				throw new ApiException(ApiErrorCode.CASH_SESSION_ALREADY_OPEN,
						"Quầy " + register.getName() + " đang có ca " + openId + " chưa kết",
						Map.of("registerId", register.getRegisterId(), "sessionId", openId));
			}
			LocalDateTime now = LocalDateTime.now(clock);
			requireDayOpen(store, now.toLocalDate());
			List<CashCount> counts = counts(request.counts(), "counts");
			double openingExpected = sessionRepository.findLastClosedAt(register.getRegisterId(), Limit.of(1)).stream()
					.findFirst().map(CashSession::getKeptFloat).orElse(store.getOpeningFloat());
			Employee employee = storeContext.employee(current);
			CashSession session = CashSession.open(documentIds.next(DocumentIds.Type.CASH_SESSION, now), register,
					employee, now, counts, openingExpected, DocumentAccess.blankToNull(request.note()));
			session.recordOpenDevice(device.deviceId());
			entityManager.persist(session);
			entityManager.flush();
			return CashMapper.toDto(session, CashTotalsDto.ZERO, List.of(), !canView(current, store));
		});
	}

	// ---------------------------------------------------------------- thanh toán vào ca

	/**
	 * Ca nhận tiền của một lần thanh toán tại cửa hàng: ca đang mở của quầy được chọn, hoặc ca đang mở duy nhất của cửa
	 * hàng khi máy chưa chọn quầy. Ca được khoá tới hết transaction (xem {@link CashSessionRepository#findForUpdate}).
	 */
	public CashSession sessionForPayment(Store store, String registerId) {
		return sessionForPayment(store, registerId, WebDevice.NOT_WEB);
	}

	/**
	 * Như {@link #sessionForPayment(Store, String)}; từ bản web quầy là quầy của máy đã đăng kí (máy chưa đăng kí, bị
	 * thu hồi, của cửa hàng khác thì từ chối; {@code registerId} gửi kèm phải đúng quầy đó).
	 */
	public CashSession sessionForPayment(Store store, String requestedRegisterId, WebDevice device) {
		String registerId = device.paymentRegister(requestedRegisterId, store.getStoreId());
		String sessionId;
		if (registerId != null && !registerId.isBlank()) {
			Register register = registerService.find(registerId);
			if (!register.getStore().getStoreId().equals(store.getStoreId())) {
				throw FieldErrors.invalid("registerId", "Quầy " + register.getName() + " không thuộc cửa hàng "
						+ store.getName());
			}
			sessionId = sessionRepository.findOpenIdAt(register.getRegisterId())
					.orElseThrow(() -> new ApiException(ApiErrorCode.CASH_SESSION_REQUIRED,
							"Quầy " + register.getName() + " chưa mở ca, vui lòng mở ca trước khi thu tiền",
							Map.of("registerId", register.getRegisterId())));
		} else {
			List<String> open = sessionRepository.findOpenIdsInStore(store.getStoreId());
			if (open.isEmpty()) {
				throw new ApiException(ApiErrorCode.CASH_SESSION_REQUIRED);
			}
			if (open.size() > 1) {
				throw new ApiException(ApiErrorCode.REGISTER_REQUIRED);
			}
			sessionId = open.get(0);
		}
		CashSession session = lock(sessionId);
		if (!session.isOpen()) {
			// Ca vừa kết trong lúc chờ khoá.
			throw new ApiException(ApiErrorCode.CASH_SESSION_REQUIRED);
		}
		return session;
	}

	/**
	 * Ca của một lần thanh toán qua cổng vừa nhận tiền: đúng ca lúc tạo mã, khoá tới hết transaction. Ca đã kết thì
	 * {@code CASH_SESSION_NOT_OPEN} (tiền vào đối soát, không vào ca khác).
	 */
	public CashSession lockOpenForPayment(String sessionId) {
		return requireOpen(lock(sessionId));
	}

	// ---------------------------------------------------------------- nộp tiền giữa ca

	public CashDropDto drop(CurrentEmployee current, String sessionId, CashDropRequest request) {
		return drop(current, sessionId, request, WebDevice.NOT_WEB);
	}

	/** Nộp tiền giữa ca. Từ bản web chỉ nộp được ở máy của quầy đó (tiền rút ra từ két của quầy). */
	public CashDropDto drop(CurrentEmployee current, String sessionId, CashDropRequest request, WebDevice device) {
		return transactionRetry.execute(() -> {
			CashSession session = requireOpen(lock(sessionId));
			Store store = session.getStore();
			requireCashier(current, store);
			if (device.web()) {
				device.require().requireRegister(session.getRegister().getRegisterId());
			}
			List<CashCount> counts = counts(request.counts(), "counts");
			if (CashCount.total(counts) <= 0) {
				throw FieldErrors.invalid("counts", "Số tiền nộp phải lớn hơn 0");
			}
			Employee employee = storeContext.employee(current);
			Employee approver = confirmations.confirm(request.approver(), store, employee.getEmployeeId(),
					Permission.CASH_MANAGE, "Người xác nhận");
			LocalDateTime now = LocalDateTime.now(clock);
			CashDrop drop = new CashDrop(documentIds.next(DocumentIds.Type.CASH_DROP, now), session, now, employee,
					approver, counts, DocumentAccess.blankToNull(request.note()));
			entityManager.persist(drop);
			entityManager.flush();
			return CashMapper.toDto(drop);
		});
	}

	// ---------------------------------------------------------------- kết ca

	public CashSessionDto close(CurrentEmployee current, String sessionId, CloseCashSessionRequest request) {
		return close(current, sessionId, request, WebDevice.NOT_WEB);
	}

	/**
	 * Kết ca. Từ bản web, thu ngân tự kết ca phải ở máy của quầy đó; quản lý kết hộ ({@code CASH_MANAGE}) kết được từ
	 * máy nào cũng được.
	 */
	public CashSessionDto close(CurrentEmployee current, String sessionId, CloseCashSessionRequest request,
			WebDevice device) {
		return transactionRetry.execute(() -> {
			CashSession session = requireOpen(lock(sessionId));
			Store store = session.getStore();
			requireNoLivePayment(session);
			Employee closer = storeContext.employee(current);
			boolean onBehalf = !closer.getEmployeeId().equals(session.getOpenedBy().getEmployeeId());
			if (onBehalf) {
				// Thu ngân về mà quên kết ca: quản lý kết hộ.
				accessService.requireAt(current, Permission.CASH_MANAGE, store.getStoreId());
			} else {
				requireCashier(current, store);
				if (device.web()) {
					device.require().requireRegister(session.getRegister().getRegisterId());
				}
			}
			List<CashCount> counts = counts(request.counts(), "counts");
			double counted = CashCount.total(counts);
			if (request.keptFloat() > counted) {
				throw FieldErrors.invalid("keptFloat", "Tiền để lại cho ca sau không được lớn hơn tiền đếm được");
			}
			Employee witness = confirmations.confirm(request.witness(), store, closer.getEmployeeId(), null,
					"Người đồng kiểm");

			CashTotalsDto totals = cashTotals.of(session.getSessionId());
			// Tiền đầu ca + tiền mặt bán hàng, đổi hàng − nộp giữa ca − phiếu chi + phiếu thu (V17).
			double expected = session.getOpeningCounted() + totals.drawerChange();
			double variance = counted - expected;
			boolean exceeds = Math.abs(variance) >= 0.5 && Math.abs(variance) > store.getVarianceTolerance();
			boolean witnessManages = exceeds && confirmations.holds(witness, Permission.CASH_MANAGE, store);
			session.close(closer, witness, LocalDateTime.now(clock), counts, expected, request.keptFloat(),
					DocumentAccess.blankToNull(request.note()), onBehalf, exceeds, witnessManages);
			session.recordCloseDevice(device.deviceId());
			entityManager.flush();
			// Đếm xong mới hiện tiền phải có và chênh lệch.
			return CashMapper.toDto(session, totals, dropRepository.findOfSession(session.getSessionId()), false);
		});
	}

	// ---------------------------------------------------------------- giải trình, duyệt chênh lệch

	public CashSessionDto explain(CurrentEmployee current, String sessionId, NoteRequest request) {
		return transactionRetry.execute(() -> {
			CashSession session = requireClosed(lock(sessionId));
			Store store = session.getStore();
			if (!isParticipant(current, session) && !accessService.canAt(current, Permission.CASH_MANAGE,
					store.getStoreId())) {
				throw AccessService.denied(Permission.CASH_MANAGE, store.getStoreId());
			}
			if (!session.hasVariance()) {
				throw FieldErrors.invalid("note", "Ca " + session.getSessionId() + " không có chênh lệch");
			}
			requireDayOpen(store, session.getBusinessDate());
			session.explain(request.note().trim());
			entityManager.flush();
			return detail(session, false);
		});
	}

	public CashSessionDto review(CurrentEmployee current, String sessionId, NoteRequest request) {
		return transactionRetry.execute(() -> {
			CashSession session = requireClosed(lock(sessionId));
			Store store = session.getStore();
			accessService.requireAt(current, Permission.CASH_MANAGE, store.getStoreId());
			if (!session.isNeedsReview()) {
				throw invalidStatus(session, "Chênh lệch của ca " + session.getSessionId()
						+ " trong ngưỡng cho phép, không cần xác nhận");
			}
			if (session.isReviewed()) {
				throw invalidStatus(session, "Ca " + session.getSessionId() + " đã được xác nhận");
			}
			if (session.getOpenedBy().getEmployeeId().equals(current.employeeId())) {
				throw new ApiException(ApiErrorCode.CONFIRMER_NOT_ALLOWED,
						"Không tự xác nhận chênh lệch của ca do mình mở", Map.of("sessionId", session.getSessionId()));
			}
			if (!session.isExplained()) {
				throw invalidStatus(session, "Ca " + session.getSessionId() + " chưa ghi lí do chênh lệch");
			}
			session.review(storeContext.employee(current), LocalDateTime.now(clock), request.note().trim());
			entityManager.flush();
			return detail(session, false);
		});
	}

	// ---------------------------------------------------------------- xem

	@Transactional(readOnly = true)
	public CashSessionDto get(CurrentEmployee current, String sessionId) {
		CashSession session = sessionRepository.findDetailed(normalize(sessionId))
				.orElseThrow(() -> notFound(sessionId));
		Store store = session.getStore();
		if (canView(current, store)) {
			return detail(session, false);
		}
		if (session.isOpen() && isHomeCashier(current, store)) {
			return detail(session, true);
		}
		if (!session.isOpen() && isParticipant(current, session)) {
			return detail(session, false);
		}
		throw AccessService.denied(Permission.CASH_VIEW, store.getStoreId());
	}

	/** Ca đang mở của một quầy (thu ngân xem đếm mù). */
	@Transactional(readOnly = true)
	public CashSessionDto openAt(CurrentEmployee current, String registerId) {
		Register register = registerService.find(registerId);
		Store store = register.getStore();
		boolean view = canView(current, store);
		if (!view && !isHomeCashier(current, store)) {
			throw AccessService.denied(Permission.CASH_VIEW, store.getStoreId());
		}
		CashSession session = sessionRepository.findOpenAt(register.getRegisterId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.CASH_SESSION_NOT_FOUND,
						"Quầy " + register.getName() + " chưa mở ca", Map.of("registerId", register.getRegisterId())));
		return detail(session, !view);
	}

	@Transactional(readOnly = true)
	public PageResponse<CashSessionSummaryDto> search(CurrentEmployee current, String storeId, String registerId,
			CashSessionStatus status, Boolean pendingReview, LocalDate from, LocalDate to, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.CASH_VIEW, storeId);
		if (from != null && to != null && from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
		}
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "openedAt"));
		Specification<CashSession> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("register", JoinType.LEFT);
				root.fetch("openedBy", JoinType.LEFT);
				root.fetch("closedBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (registerId != null && !registerId.isBlank()) {
				predicates.add(cb.equal(root.get("register").get("registerId"), registerId.trim()));
			}
			if (status != null) {
				predicates.add(cb.equal(root.get("status"), status));
			}
			if (Boolean.TRUE.equals(pendingReview)) {
				predicates.add(cb.isTrue(root.get("needsReview")));
				predicates.add(cb.isNull(root.get("reviewedAt")));
			}
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("businessDate"), from));
			}
			if (to != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("businessDate"), to));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(sessionRepository.findAll(spec, pageable),
				sessions -> sessions.stream().map(CashMapper::toSummary).toList());
	}

	// ---------------------------------------------------------------- tiện ích

	private CashSessionDto detail(CashSession session, boolean blind) {
		CashTotalsDto totals = blind ? null : cashTotals.of(session.getSessionId());
		return CashMapper.toDto(session, totals, dropRepository.findOfSession(session.getSessionId()), blind);
	}

	/**
	 * Còn mã QR chờ khách trả (chưa quá hạn cộng thời gian chờ tiền về): chưa kết ca được, vì tiền về sau khi kết ca
	 * không vào được ca nào. Mã đã quá hạn lâu hơn thì kết ca bình thường; tiền về muộn vào đối soát.
	 */
	private void requireNoLivePayment(CashSession session) {
		LocalDateTime after = LocalDateTime.now(clock).minus(paymentCloseGrace);
		List<String> pending = paymentAttemptRepository.findLivePendingOfSession(session.getSessionId(), after);
		if (!pending.isEmpty()) {
			throw new ApiException(ApiErrorCode.PAYMENT_PENDING,
					"Ca đang có mã QR chờ khách thanh toán (" + pending.get(0) + "), vui lòng chờ hoặc huỷ mã trước khi kết ca",
					Map.of("attemptId", pending.get(0)));
		}
	}

	private CashSession lock(String sessionId) {
		String id = normalize(sessionId);
		return sessionRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
	}

	private void requireDayOpen(Store store, LocalDate businessDate) {
		dayCloseRepository.findIdOf(store.getStoreId(), businessDate).ifPresent(id -> {
			throw new ApiException(ApiErrorCode.DAY_ALREADY_CLOSED,
					"Ngày " + businessDate + " của cửa hàng " + store.getName() + " đã kết toán (" + id + ")",
					Map.of("dayCloseId", id));
		});
	}

	/** Thu ngân thao tác trên ca của cửa hàng gốc (cần quyền bán hàng), hoặc quản lý quỹ của cửa hàng. */
	private void requireCashier(CurrentEmployee current, Store store) {
		if (!isHomeCashier(current, store)
				&& !accessService.canAt(current, Permission.CASH_MANAGE, store.getStoreId())) {
			accessService.requireHome(current, Permission.SALE_CREATE, store);
		}
	}

	private boolean isHomeCashier(CurrentEmployee current, Store store) {
		AccessDto access = accessService.of(current);
		return store.getStoreId().equals(access.homeStoreId())
				&& access.canAt(Permission.SALE_CREATE, store.getStoreId());
	}

	private boolean canView(CurrentEmployee current, Store store) {
		AccessDto access = accessService.of(current);
		return access.canAt(Permission.CASH_VIEW, store.getStoreId())
				|| access.canAt(Permission.CASH_MANAGE, store.getStoreId());
	}

	private static boolean isParticipant(CurrentEmployee current, CashSession session) {
		Set<String> people = new HashSet<>();
		for (Employee e : new Employee[] { session.getOpenedBy(), session.getClosedBy(), session.getWitness() }) {
			if (e != null) {
				people.add(e.getEmployeeId());
			}
		}
		return people.contains(current.employeeId());
	}

	/** Mệnh giá hợp lệ, không trùng; bỏ dòng 0 tờ. */
	static List<CashCount> counts(List<CashCountLine> lines, String field) {
		Set<Integer> seen = new HashSet<>();
		for (CashCountLine line : lines) {
			if (!Denominations.isValid(line.denomination())) {
				throw FieldErrors.invalid(field, "Mệnh giá " + line.denomination() + "đ không hợp lệ");
			}
			if (!seen.add(line.denomination())) {
				throw FieldErrors.invalid(field, "Mệnh giá " + line.denomination() + "đ bị nhập trùng");
			}
		}
		return CashCount.of(lines);
	}

	private static CashSession requireOpen(CashSession session) {
		if (!session.isOpen()) {
			throw new ApiException(ApiErrorCode.CASH_SESSION_NOT_OPEN,
					"Ca " + session.getSessionId() + " đã kết", Map.of("sessionId", session.getSessionId()));
		}
		return session;
	}

	private static CashSession requireClosed(CashSession session) {
		if (session.isOpen()) {
			throw invalidStatus(session, "Ca " + session.getSessionId() + " chưa kết");
		}
		return session;
	}

	private static ApiException invalidStatus(CashSession session, String message) {
		return new ApiException(ApiErrorCode.INVALID_DOCUMENT_STATUS, message,
				Map.of("sessionId", session.getSessionId()));
	}

	private static String normalize(String sessionId) {
		return sessionId == null ? "" : sessionId.trim().toUpperCase(java.util.Locale.ROOT);
	}

	static ApiException notFound(String sessionId) {
		String id = normalize(sessionId);
		return new ApiException(ApiErrorCode.CASH_SESSION_NOT_FOUND, "Không tìm thấy ca " + id,
				Map.of("sessionId", id));
	}

	private static ApiException storeNotFound(String storeId) {
		return new ApiException(ApiErrorCode.STORE_NOT_FOUND, "Không tìm thấy cửa hàng " + storeId,
				Map.of("storeId", storeId));
	}
}
