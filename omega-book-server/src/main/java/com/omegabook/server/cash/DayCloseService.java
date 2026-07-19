package com.omegabook.server.cash;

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

import com.omegabook.common.dto.cash.CashSessionSummaryDto;
import com.omegabook.common.dto.cash.CashTotalsDto;
import com.omegabook.common.dto.cash.DayCloseDto;
import com.omegabook.common.dto.cash.DayClosePreviewDto;
import com.omegabook.common.dto.cash.DayCloseRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.DayClose;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.CashSessionRepository;
import com.omegabook.server.repository.DayCloseRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Kết toán ngày của cửa hàng: cộng các ca trong ngày, đối soát máy POS ngân hàng, chốt số. */
@Service
public class DayCloseService {

	private final DayCloseRepository dayCloseRepository;
	private final CashSessionRepository sessionRepository;
	private final StoreRepository storeRepository;
	private final CashTotals cashTotals;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public DayCloseService(DayCloseRepository dayCloseRepository, CashSessionRepository sessionRepository,
			StoreRepository storeRepository, CashTotals cashTotals, StoreContext storeContext,
			AccessService accessService, DocumentIds documentIds, TransactionRetry transactionRetry,
			EntityManager entityManager, Clock clock) {
		this.dayCloseRepository = dayCloseRepository;
		this.sessionRepository = sessionRepository;
		this.storeRepository = storeRepository;
		this.cashTotals = cashTotals;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	/** Số liệu một ngày trước khi chốt (mặc định cửa hàng gốc, hôm nay). */
	@Transactional(readOnly = true)
	public DayClosePreviewDto preview(CurrentEmployee current, String storeId, LocalDate date) {
		String store = accessService.viewStore(current, Permission.CASH_VIEW, storeId);
		LocalDate businessDate = date == null ? LocalDate.now(clock) : date;
		return compute(storeContext.find(store), businessDate);
	}

	public DayCloseDto create(CurrentEmployee current, DayCloseRequest request) {
		return transactionRetry.execute(() -> {
			String storeId = request.storeId().trim();
			accessService.requireAt(current, Permission.CASH_MANAGE, storeId);
			// Khoá cửa hàng: không mở ca mới trong lúc chốt.
			Store store = storeRepository.findForUpdate(storeId)
					.orElseThrow(() -> new ApiException(ApiErrorCode.STORE_NOT_FOUND,
							"Không tìm thấy cửa hàng " + storeId, Map.of("storeId", storeId)));
			LocalDateTime now = LocalDateTime.now(clock);
			if (request.businessDate().isAfter(now.toLocalDate())) {
				throw FieldErrors.invalid("businessDate", "Chưa tới ngày " + request.businessDate());
			}
			DayClosePreviewDto preview = compute(store, request.businessDate());
			if (preview.dayCloseId() != null) {
				throw new ApiException(ApiErrorCode.DAY_ALREADY_CLOSED,
						"Ngày " + request.businessDate() + " của cửa hàng " + store.getName() + " đã kết toán ("
								+ preview.dayCloseId() + ")",
						Map.of("dayCloseId", preview.dayCloseId()));
			}
			if (!preview.blockers().isEmpty()) {
				throw new ApiException(ApiErrorCode.DAY_CLOSE_BLOCKED,
						"Chưa kết toán được: " + String.join("; ", preview.blockers()),
						Map.of("blockers", preview.blockers()));
			}
			DayClose dayClose = new DayClose(documentIds.next(DocumentIds.Type.DAY_CLOSE, now), store,
					request.businessDate(), now, storeContext.employee(current), preview.totals(),
					preview.varianceTotal(), preview.cashToDeposit(), request.atmSettlement(),
					DocumentAccess.blankToNull(request.note()));
			entityManager.persist(dayClose);
			entityManager.flush();
			return CashMapper.toDto(dayClose, preview.sessions());
		});
	}

	@Transactional(readOnly = true)
	public DayCloseDto get(CurrentEmployee current, String dayCloseId) {
		String id = dayCloseId == null ? "" : dayCloseId.trim().toUpperCase(Locale.ROOT);
		DayClose dayClose = dayCloseRepository.findDetailed(id)
				.orElseThrow(() -> new ApiException(ApiErrorCode.DAY_CLOSE_NOT_FOUND,
						"Không tìm thấy phiếu kết toán " + id, Map.of("dayCloseId", id)));
		accessService.requireAt(current, Permission.CASH_VIEW, dayClose.getStore().getStoreId());
		return CashMapper.toDto(dayClose, sessionsOf(dayClose.getStore(), dayClose.getBusinessDate()));
	}

	@Transactional(readOnly = true)
	public PageResponse<DayCloseDto> search(CurrentEmployee current, String storeId, LocalDate from, LocalDate to,
			int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.CASH_VIEW, storeId);
		if (from != null && to != null && from.isAfter(to)) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
		}
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "businessDate", "dayCloseId"));
		Specification<DayClose> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("createdBy", JoinType.LEFT);
			}
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, root.get("store").get("storeId"));
			if (from != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("businessDate"), from));
			}
			if (to != null) {
				predicates.add(cb.lessThanOrEqualTo(root.get("businessDate"), to));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		// Danh sách không kèm từng ca; xem chi tiết để có danh sách ca.
		return Paging.toResponse(dayCloseRepository.findAll(spec, pageable),
				closes -> closes.stream().map(d -> CashMapper.toDto(d, List.of())).toList());
	}

	private DayClosePreviewDto compute(Store store, LocalDate businessDate) {
		List<CashSession> sessions = sessionRepository.findOfDay(store.getStoreId(), businessDate);
		Map<String, CashTotalsDto> totalsBySession = cashTotals
				.of(sessions.stream().map(CashSession::getSessionId).toList());
		CashTotalsDto totals = CashTotalsDto.ZERO;
		double varianceTotal = 0;
		double handedOver = 0;
		List<String> blockers = new ArrayList<>();
		for (CashSession session : sessions) {
			totals = totals.plus(totalsBySession.getOrDefault(session.getSessionId(), CashTotalsDto.ZERO));
			String label = session.getRegister().getName() + " (ca " + session.getSessionId() + ")";
			if (session.isOpen()) {
				blockers.add(label + " chưa kết ca");
				continue;
			}
			varianceTotal += session.getVariance();
			handedOver += session.getHandedOver();
			if (!session.isExplained()) {
				blockers.add(label + " chưa ghi lí do chênh lệch");
			}
			if (session.isNeedsReview() && !session.isReviewed()) {
				blockers.add(label + " chưa được quản lý xác nhận chênh lệch");
			}
		}
		String dayCloseId = dayCloseRepository.findIdOf(store.getStoreId(), businessDate).orElse(null);
		return new DayClosePreviewDto(store.getStoreId(), store.getName(), businessDate, totals, varianceTotal,
				totals.drops() + handedOver, sessions.stream().map(CashMapper::toSummary).toList(), blockers,
				dayCloseId);
	}

	private List<CashSessionSummaryDto> sessionsOf(Store store, LocalDate businessDate) {
		return sessionRepository.findOfDay(store.getStoreId(), businessDate).stream().map(CashMapper::toSummary)
				.toList();
	}
}
