package com.omegabook.server.pettycash;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.pettycash.PettyCashCategoryDto;
import com.omegabook.common.dto.pettycash.PettyCashDto;
import com.omegabook.common.dto.pettycash.PettyCashPolicyDto;
import com.omegabook.common.dto.pettycash.PettyCashRequest;
import com.omegabook.common.dto.pettycash.PettyCashSummaryDto;
import com.omegabook.common.dto.pettycash.VoidPettyCashRequest;
import com.omegabook.common.enums.PettyCashAction;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;
import com.omegabook.common.enums.PettyCashStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.documents.Money;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.cash.CashConfirmations;
import com.omegabook.server.cash.CashTotals;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.devices.WebDevice;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.DocumentAccess;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.CashSessionRepository;
import com.omegabook.server.repository.RegisterRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/**
 * Phiếu thu, phiếu chi quỹ tiền mặt ngoài bán hàng (V17). Phiếu ghi vào ca đang mở của quầy (tiền đi qua két của quầy
 * đó) và đổi tiền phải có khi kết ca ({@link CashTotals}). Phiếu chi vượt hạn mức phải được duyệt ngay lúc lập, không
 * có hàng đợi chờ duyệt. Thiết kế: {@code docs/quy-tien-mat.md}.
 */
@Service
public class PettyCashService {

	/** Lệch dưới nửa đồng coi như bằng (tiền trong két tính bằng double). */
	private static final double EPSILON = 0.5;

	private final PettyCashRepository repository;
	private final CashSessionRepository sessionRepository;
	private final RegisterRepository registerRepository;
	private final CashTotals cashTotals;
	private final CashConfirmations confirmations;
	private final AccessService accessService;
	private final StoreContext storeContext;
	private final DocumentIds documentIds;
	private final TransactionRetry transactionRetry;
	private final SystemSettings settings;
	private final EntityManager entityManager;
	private final Clock clock;

	public PettyCashService(PettyCashRepository repository, CashSessionRepository sessionRepository,
			RegisterRepository registerRepository, CashTotals cashTotals, CashConfirmations confirmations,
			AccessService accessService, StoreContext storeContext, DocumentIds documentIds,
			TransactionRetry transactionRetry, SystemSettings settings, EntityManager entityManager, Clock clock) {
		this.repository = repository;
		this.sessionRepository = sessionRepository;
		this.registerRepository = registerRepository;
		this.cashTotals = cashTotals;
		this.confirmations = confirmations;
		this.accessService = accessService;
		this.storeContext = storeContext;
		this.documentIds = documentIds;
		this.transactionRetry = transactionRetry;
		this.settings = settings;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- lập phiếu

	/**
	 * Lập phiếu trong ca đang mở của quầy. Từ bản web quầy là quầy của máy (cookie mã máy; máy chưa đăng kí, bị thu hồi
	 * thì từ chối, {@code registerId} gửi kèm phải đúng quầy đó). Máy quầy JavaFX, Swing gửi {@code registerId}.
	 */
	public PettyCashDto create(CurrentEmployee current, PettyCashRequest request, WebDevice device) {
		if (request.category().kind() != request.kind()) {
			throw FieldErrors.invalid("category", "Khoản mục \"" + request.category().displayName()
					+ "\" không dùng cho " + request.kind().displayName().toLowerCase(Locale.ROOT));
		}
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
		String reason = request.reason().trim();
		return transactionRetry.execute(() -> {
			Register register = registerRepository.findById(registerId)
					.orElseThrow(() -> new ApiException(ApiErrorCode.REGISTER_NOT_FOUND,
							"Không tìm thấy quầy " + registerId, Map.of("registerId", registerId)));
			String sessionId = sessionRepository.findOpenIdAt(register.getRegisterId())
					.orElseThrow(() -> noOpenSession(register));
			// Khoá ca: không lập phiếu chen ngang lúc kết ca, thanh toán (cùng tính tiền trong két).
			CashSession session = sessionRepository.findForUpdate(sessionId)
					.filter(CashSession::isOpen).orElseThrow(() -> noOpenSession(register));
			Store store = session.getStore();
			accessService.requireHome(current, Permission.PETTY_CASH_CREATE, store);
			Employee employee = storeContext.employee(current);
			LocalDateTime now = LocalDateTime.now(clock);
			long amount = request.amount();
			Employee approver = null;
			if (request.kind() == PettyCashKind.CASH_OUT) {
				long limit = settings.pettyCashApprovalLimit();
				if (amount > limit) {
					if (accessService.canAt(current, Permission.PETTY_CASH_APPROVE, store.getStoreId())) {
						approver = employee;
					} else if (request.approver() != null) {
						approver = confirmations.confirm(request.approver(), store, employee.getEmployeeId(),
								Permission.PETTY_CASH_APPROVE, "Người duyệt chi");
					} else {
						throw new ApiException(ApiErrorCode.PETTY_CASH_APPROVAL_REQUIRED,
								"Phiếu chi " + Money.vnd(amount) + " vượt hạn mức " + Money.vnd(limit)
										+ ", cần quản lí duyệt (nhập mã, mật khẩu quản lí)",
								Map.of("approvalLimit", limit));
					}
				}
				requireDrawerCovers(current, session, -amount);
			}
			PettyCashKind kind = request.kind();
			String id = documentIds.next(kind == PettyCashKind.CASH_OUT ? DocumentIds.Type.PETTY_CASH_OUT
					: DocumentIds.Type.PETTY_CASH_IN, now);
			PettyCash petty = new PettyCash(id, request.category(), amount, reason,
					DocumentAccess.blankToNull(trim(request.counterparty())),
					DocumentAccess.blankToNull(trim(request.reference())), session, now, employee, device.deviceId());
			entityManager.persist(petty);
			entityManager.persist(new PettyCashEvent(id, PettyCashAction.CREATED, now, employee, null));
			if (approver != null) {
				petty.approve(approver, now);
				String note = "Vượt hạn mức " + Money.vnd(settings.pettyCashApprovalLimit())
						+ (approver == employee ? " (người lập có quyền duyệt)" : " (duyệt tại quầy bằng mật khẩu)");
				entityManager.persist(new PettyCashEvent(id, PettyCashAction.APPROVED, now, approver, note));
			}
			entityManager.flush();
			return detail(petty);
		});
	}

	// ---------------------------------------------------------------- huỷ

	/**
	 * Huỷ phiếu khi ca còn mở (tiền được trả lại / lấy ra khỏi két ngay), cần {@code PETTY_CASH_APPROVE} tại cửa hàng.
	 * Như kết ca hộ, quản lí huỷ được từ máy nào cũng được.
	 */
	public PettyCashDto voidSlip(CurrentEmployee current, String pettyCashId, VoidPettyCashRequest request) {
		String id = normalize(pettyCashId);
		return transactionRetry.execute(() -> {
			PettyCash found = repository.findById(id).orElseThrow(() -> notFound(id));
			accessService.requireAt(current, Permission.PETTY_CASH_APPROVE, found.getStore().getStoreId());
			// Khoá ca trước khi đọc lại phiếu: không huỷ chen ngang lúc kết ca.
			CashSession session = sessionRepository.findForUpdate(found.getSession().getSessionId())
					.orElseThrow(() -> notFound(id));
			entityManager.refresh(found);
			if (!found.isDone()) {
				throw notVoidable(found, "Phiếu " + id + " đã huỷ");
			}
			if (!session.isOpen()) {
				throw notVoidable(found, "Ca " + session.getSessionId() + " của phiếu " + id
						+ " đã kết, không huỷ được phiếu (lập phiếu ngược lại ở ca đang mở nếu cần)");
			}
			if (found.getKind() == PettyCashKind.CASH_IN) {
				// Huỷ phiếu thu: tiền được lấy lại khỏi két.
				requireDrawerCovers(current, session, -found.getAmount());
			}
			Employee employee = storeContext.employee(current);
			LocalDateTime now = LocalDateTime.now(clock);
			String reason = request.reason().trim();
			found.voidBy(employee, now, reason);
			entityManager.persist(new PettyCashEvent(id, PettyCashAction.VOIDED, now, employee, reason));
			entityManager.flush();
			return detail(found);
		});
	}

	// ---------------------------------------------------------------- xem

	/** Người có quyền xem phiếu ở cửa hàng của phiếu, hoặc chính người lập. */
	@Transactional(readOnly = true)
	public PettyCashDto get(CurrentEmployee current, String pettyCashId) {
		String id = normalize(pettyCashId);
		PettyCash petty = repository.findDetailed(id).orElseThrow(() -> notFound(id));
		if (!petty.getCreatedBy().getEmployeeId().equals(current.employeeId())) {
			accessService.requireAt(current, Permission.PETTY_CASH_VIEW, petty.getStore().getStoreId());
		}
		return detail(petty);
	}

	@Transactional(readOnly = true)
	public PageResponse<PettyCashDto> search(CurrentEmployee current, PettyCashFilter filter, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.PETTY_CASH_VIEW, filter.storeId());
		filter.check();
		var pageable = Paging.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt", "pettyCashId"));
		Specification<PettyCash> spec = (root, q, cb) -> {
			if (Long.class != q.getResultType()) {
				root.fetch("store", JoinType.LEFT);
				root.fetch("register", JoinType.LEFT);
				root.fetch("session", JoinType.LEFT);
				root.fetch("createdBy", JoinType.LEFT);
				root.fetch("approvedBy", JoinType.LEFT);
				root.fetch("voidedBy", JoinType.LEFT);
			}
			return cb.and(predicates(root, cb, scope, filter).toArray(Predicate[]::new));
		};
		return Paging.toResponse(repository.findAll(spec, pageable),
				slips -> slips.stream().map(p -> PettyCashMapper.toDto(p, List.of())).toList());
	}

	/** Tổng tiền, số phiếu theo cùng bộ lọc với danh sách (phiếu đã huỷ chỉ đếm, không cộng tiền). */
	@Transactional(readOnly = true)
	public PettyCashSummaryDto summary(CurrentEmployee current, PettyCashFilter filter) {
		StoreScope scope = accessService.listScope(current, Permission.PETTY_CASH_VIEW, filter.storeId());
		filter.check();
		CriteriaBuilder cb = entityManager.getCriteriaBuilder();
		CriteriaQuery<Object[]> query = cb.createQuery(Object[].class);
		Root<PettyCash> root = query.from(PettyCash.class);
		query.multiselect(root.get("kind"), root.get("status"), cb.count(root), cb.sum(root.<Long>get("amount")))
				.where(predicates(root, cb, scope, filter).toArray(Predicate[]::new))
				.groupBy(root.get("kind"), root.get("status"));
		int outCount = 0;
		int inCount = 0;
		int voided = 0;
		long outTotal = 0;
		long inTotal = 0;
		for (Object[] row : entityManager.createQuery(query).getResultList()) {
			int count = ((Number) row[2]).intValue();
			long total = row[3] == null ? 0 : ((Number) row[3]).longValue();
			if (row[1] == PettyCashStatus.VOIDED) {
				voided += count;
			} else if (row[0] == PettyCashKind.CASH_OUT) {
				outCount += count;
				outTotal += total;
			} else {
				inCount += count;
				inTotal += total;
			}
		}
		return new PettyCashSummaryDto(outCount, outTotal, inCount, inTotal, voided);
	}

	/** Hạn mức duyệt chi và khoản mục (để web dựng hộp lập phiếu). */
	@Transactional(readOnly = true)
	public PettyCashPolicyDto policy(CurrentEmployee current) {
		String home = accessService.of(current).homeStoreId();
		boolean canApprove = home != null && accessService.canAt(current, Permission.PETTY_CASH_APPROVE, home);
		List<PettyCashCategoryDto> categories = Arrays.stream(PettyCashCategory.values())
				.map(c -> new PettyCashCategoryDto(c, c.kind(), c.displayName())).toList();
		return new PettyCashPolicyDto(settings.pettyCashApprovalLimit(), canApprove, categories);
	}

	// ---------------------------------------------------------------- tiện ích

	private PettyCashDto detail(PettyCash petty) {
		return PettyCashMapper.toDto(petty, repository.findEvents(petty.getPettyCashId()));
	}

	/**
	 * Tiền trong két theo hệ thống (tiền đầu ca + bán hàng, đổi hàng − nộp − chi + thu) sau thay đổi {@code change}
	 * không được âm. Thu ngân đếm mù (không có quyền xem quỹ) không được biết số tiền theo hệ thống, nên câu báo chỉ
	 * ghi số tiền cho người có {@code CASH_VIEW}.
	 */
	private void requireDrawerCovers(CurrentEmployee current, CashSession session, long change) {
		double drawer = session.getOpeningCounted() + cashTotals.of(session.getSessionId()).drawerChange();
		if (drawer + change < -EPSILON) {
			boolean canView = accessService.canAt(current, Permission.CASH_VIEW, session.getStore().getStoreId());
			String message = canView
					? "Két chỉ còn " + Money.vnd(Math.max(0, drawer)) + " theo hệ thống, không đủ cho số tiền này"
					: ApiErrorCode.PETTY_CASH_EXCEEDS_DRAWER.defaultMessage() + " theo hệ thống";
			throw new ApiException(ApiErrorCode.PETTY_CASH_EXCEEDS_DRAWER, message,
					Map.of("sessionId", session.getSessionId()));
		}
	}

	private static List<Predicate> predicates(Root<PettyCash> root, CriteriaBuilder cb, StoreScope scope,
			PettyCashFilter filter) {
		List<Predicate> predicates = new ArrayList<>();
		scope.restrict(predicates, cb, root.get("store").get("storeId"));
		if (filter.kind() != null) {
			predicates.add(cb.equal(root.get("kind"), filter.kind()));
		}
		if (filter.category() != null) {
			predicates.add(cb.equal(root.get("category"), filter.category()));
		}
		if (filter.status() != null) {
			predicates.add(cb.equal(root.get("status"), filter.status()));
		}
		if (filter.sessionId() != null && !filter.sessionId().isBlank()) {
			predicates.add(cb.equal(root.get("session").get("sessionId"), normalize(filter.sessionId())));
		}
		if (filter.registerId() != null && !filter.registerId().isBlank()) {
			predicates.add(cb.equal(root.get("register").get("registerId"), filter.registerId().trim()));
		}
		if (filter.from() != null) {
			predicates.add(cb.greaterThanOrEqualTo(root.get("businessDate"), filter.from()));
		}
		if (filter.to() != null) {
			predicates.add(cb.lessThanOrEqualTo(root.get("businessDate"), filter.to()));
		}
		if (filter.q() != null && !filter.q().isBlank()) {
			String like = "%" + filter.q().trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%")
					.replace("_", "\\_") + "%";
			predicates.add(cb.or(cb.like(cb.lower(root.get("pettyCashId")), like, '\\'),
					cb.like(cb.lower(root.get("reason")), like, '\\'),
					cb.like(cb.lower(cb.coalesce(root.get("counterparty"), "")), like, '\\'),
					cb.like(cb.lower(cb.coalesce(root.get("reference"), "")), like, '\\')));
		}
		return predicates;
	}

	private static String trim(String value) {
		return value == null ? null : value.trim();
	}

	private static String normalize(String id) {
		return id == null ? "" : id.trim().toUpperCase(Locale.ROOT);
	}

	private static ApiException noOpenSession(Register register) {
		return new ApiException(ApiErrorCode.CASH_SESSION_REQUIRED,
				"Quầy " + register.getName() + " chưa mở ca, vui lòng mở ca trước khi lập phiếu thu / chi",
				Map.of("registerId", register.getRegisterId()));
	}

	private static ApiException notVoidable(PettyCash petty, String message) {
		return new ApiException(ApiErrorCode.PETTY_CASH_NOT_VOIDABLE, message,
				Map.of("pettyCashId", petty.getPettyCashId()));
	}

	static ApiException notFound(String id) {
		return new ApiException(ApiErrorCode.PETTY_CASH_NOT_FOUND, "Không tìm thấy phiếu " + id,
				Map.of("pettyCashId", id));
	}

	/** Bộ lọc của danh sách và tổng. */
	public record PettyCashFilter(String storeId, PettyCashKind kind, PettyCashCategory category,
			PettyCashStatus status, String sessionId, String registerId, LocalDate from, LocalDate to, String q) {

		void check() {
			if (from != null && to != null && from.isAfter(to)) {
				throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước ngày kết thúc");
			}
		}
	}
}
