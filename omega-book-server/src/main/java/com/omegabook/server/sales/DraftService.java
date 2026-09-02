package com.omegabook.server.sales;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftRequest;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;

import jakarta.persistence.EntityManager;

/**
 * Đơn lưu tạm: lưu trong bảng Bill với status = false (tương thích hệ thống cũ).
 * <ul>
 * <li>Giới hạn số đơn tạm tính theo TỪNG nhân viên (hệ thống cũ giới hạn chung toàn hệ thống).</li>
 * <li>Nhân viên xem/xử lí được đơn tạm của đồng nghiệp cùng cửa hàng.</li>
 * <li>"Xóa toàn bộ" chỉ xóa đơn tạm của chính mình.</li>
 * <li>Đơn tạm nhớ mã voucher đang nhập nhưng không giữ chỗ mã: chỉ kiểm tra định dạng; mở lại đơn thì client báo giá
 * lại, mã không còn dùng được thì báo lí do và bỏ mã.</li>
 * </ul>
 */
@Service
public class DraftService {

	private static final Logger log = LoggerFactory.getLogger(DraftService.class);

	private final PricingService pricingService;
	private final SalesMapper mapper;
	private final BillIds billIds;
	private final BillRepository billRepository;
	private final EmployeeRepository employeeRepository;
	private final StoreContext storeContext;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final OmegaProperties.Sales settings;
	private final SystemSettings systemSettings;
	private final Clock clock;
	private final PaymentAttemptRepository paymentAttemptRepository;

	DraftService(PricingService pricingService, SalesMapper mapper, BillIds billIds, BillRepository billRepository,
			EmployeeRepository employeeRepository, StoreContext storeContext, TransactionRetry transactionRetry,
			EntityManager entityManager, OmegaProperties properties, SystemSettings systemSettings, Clock clock,
			PaymentAttemptRepository paymentAttemptRepository) {
		this.paymentAttemptRepository = paymentAttemptRepository;
		this.pricingService = pricingService;
		this.mapper = mapper;
		this.billIds = billIds;
		this.billRepository = billRepository;
		this.employeeRepository = employeeRepository;
		this.storeContext = storeContext;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.settings = properties.sales();
		this.systemSettings = systemSettings;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public List<DraftSummaryDto> list(CurrentEmployee current) {
		Employee employee = employee(current);
		String storeId = employee.getStore() == null ? null : employee.getStore().getStoreId();
		return billRepository.findDraftsInStore(storeId).stream().map(mapper::toSummary).toList();
	}

	@Transactional(readOnly = true)
	public DraftDto get(CurrentEmployee current, String draftId) {
		return mapper.toDraft(accessibleDraft(employee(current), draftId));
	}

	public DraftDto create(CurrentEmployee current, DraftRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = employee(current);
			ensureBelowLimit(employee);
			String voucherCode = draftVoucherCode(request);
			PricedCart cart = priceDraft(employee, request);
			LocalDateTime now = LocalDateTime.now(clock);
			Bill draft = Bill.draft(billIds.next(now), now, employee, cart.customer());
			fill(draft, cart);
			draft.setDraftVoucherCode(voucherCode);
			entityManager.persist(draft);
			billRepository.flush();
			return mapper.toDraft(draft);
		});
	}

	@Transactional
	public DraftDto update(CurrentEmployee current, String draftId, DraftRequest request) {
		Employee employee = employee(current);
		Bill draft = accessibleDraft(employee, draftId);
		requireNoPendingPayment(draft.getOrderId());
		if (!draft.getEmployee().getEmployeeId().equals(employee.getEmployeeId())) {
			// Nhận lại đơn tạm của đồng nghiệp -> tính vào giới hạn của người nhận.
			ensureBelowLimit(employee);
		}
		String voucherCode = draftVoucherCode(request);
		PricedCart cart = priceDraft(employee, request);
		draft.replaceDraftContent(cart.customer(), employee, LocalDateTime.now(clock));
		billRepository.flush(); // xóa chi tiết cũ trước khi thêm lại (cùng khóa chính)
		fill(draft, cart);
		draft.setDraftVoucherCode(voucherCode);
		billRepository.flush();
		return mapper.toDraft(draft);
	}

	@Transactional
	public void delete(CurrentEmployee current, String draftId) {
		Bill draft = accessibleDraft(employee(current), draftId);
		requireNoPendingPayment(draft.getOrderId());
		billRepository.delete(draft);
	}

	@Transactional
	public int deleteMine(CurrentEmployee current) {
		// Đơn tạm đang có mã QR chờ khách trả được giữ lại (tiền về thì server cần đơn để tạo hoá đơn).
		List<Bill> drafts = billRepository.findDraftsOf(current.employeeId()).stream()
				.filter(draft -> !hasPendingPayment(draft.getOrderId())).toList();
		billRepository.deleteAll(drafts);
		return drafts.size();
	}

	/** Tự xóa đơn tạm bị bỏ quên quá lâu. */
	@Scheduled(cron = "${omega.sales.draft-cleanup.cron:0 0 * * * *}")
	@Transactional
	public void purgeExpiredDrafts() {
		OmegaProperties.DraftCleanup cleanup = settings.draftCleanup();
		if (!cleanup.enabled()) {
			return;
		}
		LocalDateTime before = LocalDateTime.now(clock).minus(systemSettings.draftMaxAge());
		List<Bill> expired = billRepository.findDraftsCreatedBefore(before).stream()
				.filter(draft -> !hasPendingPayment(draft.getOrderId())).toList();
		if (!expired.isEmpty()) {
			billRepository.deleteAll(expired);
			log.info("Đã xóa {} đơn lưu tạm tạo trước {}", expired.size(), before);
		}
	}

	private PricedCart priceDraft(Employee employee, DraftRequest request) {
		PricedCart cart = pricingService.price(storeContext.operatingStoreOf(employee).getStoreId(), request.customerId(),
				request.items(), null, false);
		if (cart.items().isEmpty()) {
			throw new ApiException(ApiErrorCode.EMPTY_CART);
		}
		return cart;
	}

	/**
	 * Mã voucher đơn tạm nhớ (dạng chuẩn hoá), {@code null} nếu không nhập. Chỉ kiểm tra định dạng: không xét mã có
	 * dùng được không, không tính lần nhập sai.
	 */
	static String draftVoucherCode(DraftRequest request) {
		String input = request.voucherCode();
		if (input == null || input.isBlank()) {
			return null;
		}
		String code = VoucherCodes.normalize(input);
		if (!VoucherCodes.isPossibleCode(code)) {
			throw FieldErrors.invalid("voucherCode", "Mã voucher không đúng định dạng: mã chỉ gồm chữ và số, dài "
					+ VoucherCodes.MIN_IMPORTED_LENGTH + " đến " + VoucherCodes.MAX_IMPORTED_LENGTH + " kí tự");
		}
		return code;
	}

	private static void fill(Bill draft, PricedCart cart) {
		for (PricedCart.Item item : cart.items()) {
			PricingCalculator.Line line = item.line();
			draft.addDetail(item.product(), line.quantity(), line.unitPrice(), item.product().getVat(), 0,
					line.grossAmount(), null);
		}
		draft.recalculateDraftTotals();
	}

	private void ensureBelowLimit(Employee employee) {
		int maxDrafts = systemSettings.maxDraftsPerEmployee();
		if (billRepository.countDraftsOf(employee.getEmployeeId()) >= maxDrafts) {
			throw new ApiException(ApiErrorCode.DRAFT_LIMIT_REACHED, "Bạn đã lưu tối đa "
					+ maxDrafts + " đơn tạm, vui lòng xử lí các đơn lưu tạm trước đó");
		}
	}

	private boolean hasPendingPayment(String draftId) {
		return !paymentAttemptRepository.findPendingIdsOfDraft(draftId).isEmpty();
	}

	/** Đơn tạm đang có mã QR chờ khách thanh toán: không sửa, không xoá (huỷ mã trước). */
	private void requireNoPendingPayment(String draftId) {
		List<String> pending = paymentAttemptRepository.findPendingIdsOfDraft(draftId);
		if (!pending.isEmpty()) {
			throw new ApiException(ApiErrorCode.PAYMENT_PENDING,
					"Đơn tạm " + draftId + " đang chờ khách thanh toán qua mã QR, vui lòng huỷ mã trước",
					java.util.Map.of("attemptId", pending.get(0)));
		}
	}

	private Employee employee(CurrentEmployee current) {
		return employeeRepository.findWithStore(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
	}

	/** Đơn tạm tồn tại và thuộc cùng cửa hàng với người gọi. */
	private Bill accessibleDraft(Employee employee, String draftId) {
		Bill draft = billRepository.findDraft(Texts.normalizeId(draftId))
				.orElseThrow(() -> new ApiException(ApiErrorCode.DRAFT_NOT_FOUND));
		if (!Objects.equals(storeId(employee), storeId(draft.getEmployee()))) {
			throw new ApiException(ApiErrorCode.DRAFT_NOT_FOUND);
		}
		return draft;
	}

	private static String storeId(Employee employee) {
		Store store = employee.getStore();
		return store == null ? null : store.getStoreId();
	}
}
