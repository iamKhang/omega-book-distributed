package com.omegabook.server.sales;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.cash.CashSessionService;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.devices.WebDevice;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.PaymentAttemptRepository;
import com.omegabook.server.vouchers.VoucherUsage;

import jakarta.persistence.EntityManager;

@Service
public class SalesService {

	/** Sai số khi so sánh tiền kiểu double. */
	private static final double EPSILON = 0.000_001;

	private final PricingService pricingService;
	private final SalesMapper mapper;
	private final BillIds billIds;
	private final BillRepository billRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final CustomerRepository customerRepository;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final CashSessionService cashSessionService;
	private final VoucherUsage voucherUsage;
	private final PaymentAttemptRepository paymentAttemptRepository;

	SalesService(PricingService pricingService, SalesMapper mapper, BillIds billIds, BillRepository billRepository,
			StockService stockService, StoreContext storeContext, CustomerRepository customerRepository,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock,
			CashSessionService cashSessionService, VoucherUsage voucherUsage,
			PaymentAttemptRepository paymentAttemptRepository) {
		this.paymentAttemptRepository = paymentAttemptRepository;
		this.voucherUsage = voucherUsage;
		this.pricingService = pricingService;
		this.mapper = mapper;
		this.billIds = billIds;
		this.billRepository = billRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.customerRepository = customerRepository;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.cashSessionService = cashSessionService;
	}

	/**
	 * Báo giá: chỉ đọc. Mã voucher chỉ được xét, không bị đánh dấu đã dùng; lần nhập sai (mã không có, chưa phát
	 * hành, đã huỷ, sai định dạng) vẫn được ghi trong transaction riêng.
	 */
	@Transactional(readOnly = true)
	public QuoteResponse quote(CurrentEmployee current, QuoteRequest request) {
		return mapper.toQuote(pricingService.price(storeContext.storeId(current), request.customerId(),
				request.items(), request.promotionId(), true,
				PricingService.VoucherEntry.of(current.employeeId(), request.voucherCode(), false)));
	}

	/**
	 * Thanh toán trong MỘT transaction: lưu hóa đơn + chi tiết, trừ tồn kho của cửa
	 * hàng (ghi thẻ kho), cộng điểm, xóa đơn tạm (nếu có), đánh dấu mã voucher đã dùng. Bất kỳ bước nào lỗi thì không
	 * có gì được ghi xuống CSDL (mã voucher vẫn ở trạng thái đã phát hành). Hoá đơn (tiền mặt hay ATM) phải vào một ca
	 * thu ngân đang mở của cửa hàng.
	 * <p>
	 * Thứ tự khoá: ca thu ngân, mã voucher ({@code FOR NO KEY UPDATE}) và đợt của mã ({@code FOR SHARE}), hoá đơn, tồn
	 * kho, điểm khách. Hai quầy dùng cùng một mã: quầy sau chờ khoá dòng mã, đọc lại thấy mã đã dùng và nhận
	 * {@code VOUCHER_NOT_APPLICABLE} lí do {@code USED} (kể cả khi {@link TransactionRetry} chạy lại).
	 */
	public BillDto checkout(CurrentEmployee current, CheckoutRequest request) {
		return checkout(current, request, WebDevice.NOT_WEB);
	}

	/** Thanh toán; từ bản web hoá đơn vào ca của quầy của máy ({@link WebDevice#paymentRegister}). */
	public BillDto checkout(CurrentEmployee current, CheckoutRequest request, WebDevice device) {
		return transactionRetry.execute(() -> doCheckout(current, request, device));
	}

	private BillDto doCheckout(CurrentEmployee current, CheckoutRequest request, WebDevice device) {
		if (request.paymentMethod().viaGateway()) {
			// PayOS, MoMo: tạo mã QR qua /api/payment-attempts; hoá đơn chỉ được tạo khi cổng báo đã nhận tiền.
			throw new ApiException(ApiErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
					request.paymentMethod().displayName() + " phải thanh toán bằng mã QR");
		}
		Employee employee = storeContext.employee(current);
		Store store = storeContext.operatingStoreOf(employee);
		// Chưa mở ca thì báo ngay (màn hình bán hàng mở hộp thoại mở ca); ca bị khoá tới hết transaction.
		CashSession cashSession = cashSessionService.sessionForPayment(store, request.registerId(), device);
		requireNoLivePayment(cashSession, request.draftId());
		return sell(employee, store, cashSession, request, request.paymentMethod(), null);
	}

	/**
	 * Tạo hoá đơn cho một lần thanh toán qua cổng đã nhận đủ tiền, đúng giỏ hàng lúc tạo mã. Gọi trong transaction đang
	 * mở (lần thanh toán đã bị khoá dòng); lỗi nghiệp vụ (hết hàng, giá đổi, voucher đã dùng, ca đã kết, đơn tạm không
	 * còn) ném {@link ApiException} và transaction phải rollback.
	 *
	 * @param employee      thu ngân tạo mã
	 * @param cashSessionId ca lúc tạo mã: hoá đơn vào đúng ca này (ca phải còn mở)
	 * @param expectedTotal số tiền của mã: tính lại khác số này thì không tạo hoá đơn
	 */
	public BillDto sellPaidByGateway(Employee employee, String cashSessionId, CheckoutRequest request,
			PaymentMethod method, double expectedTotal) {
		CashSession cashSession = cashSessionService.lockOpenForPayment(cashSessionId);
		return sell(employee, cashSession.getStore(), cashSession, request, method, expectedTotal);
	}

	/**
	 * Giá của giỏ hàng khi tạo mã QR (chỉ đọc, không đánh dấu voucher): số tiền của mã. Kiểm tra giống lúc thanh toán:
	 * giỏ không trống, khách, sản phẩm, tồn kho, khuyến mãi, voucher.
	 */
	@Transactional(readOnly = true)
	public double gatewayAmount(CurrentEmployee current, Store store, CheckoutRequest request) {
		PricedCart cart = pricingService.price(store.getStoreId(), request.customerId(), request.items(),
				request.promotionId(), true, PricingService.VoucherEntry.of(current.employeeId(), request.voucherCode(),
						false));
		if (cart.items().isEmpty()) {
			throw new ApiException(ApiErrorCode.EMPTY_CART);
		}
		if (request.draftId() != null && !request.draftId().isBlank()
				&& billRepository.findDraft(Texts.normalizeId(request.draftId())).isEmpty()) {
			throw new ApiException(ApiErrorCode.DRAFT_NOT_FOUND);
		}
		return cart.totalDue();
	}

	/**
	 * Quầy đang có mã QR chờ khách trả (chưa hết hạn), hoặc đơn tạm đang chờ trả qua mã: không thu tiền mặt / ATM
	 * song song (khách có thể trả hai lần). Máy quầy huỷ mã trước rồi mới đổi hình thức.
	 */
	private void requireNoLivePayment(CashSession session, String draftId) {
		LocalDateTime now = LocalDateTime.now(clock);
		List<String> pending = paymentAttemptRepository.findPendingIdsAtRegister(session.getRegister().getRegisterId());
		if (draftId != null && !draftId.isBlank()) {
			pending = new java.util.ArrayList<>(pending);
			pending.addAll(paymentAttemptRepository.findPendingIdsOfDraft(Texts.normalizeId(draftId)));
		}
		for (String attemptId : pending) {
			paymentAttemptRepository.findById(attemptId).filter(a -> a.getExpiresAt().isAfter(now))
					.ifPresent(a -> {
						throw new ApiException(ApiErrorCode.PAYMENT_PENDING,
								"Đang chờ khách thanh toán " + a.getProvider().displayName() + " (" + a.getAttemptId()
										+ "), vui lòng huỷ mã QR trước khi đổi hình thức thanh toán",
								java.util.Map.of("attemptId", a.getAttemptId()));
					});
		}
	}

	private BillDto sell(Employee employee, Store store, CashSession cashSession, CheckoutRequest request,
			PaymentMethod method, Double expectedTotal) {
		String storeId = store.getStoreId();
		Bill draft = null;
		if (request.draftId() != null && !request.draftId().isBlank()) {
			draft = billRepository.findDraft(Texts.normalizeId(request.draftId()))
					.orElseThrow(() -> new ApiException(ApiErrorCode.DRAFT_NOT_FOUND));
		}

		PricedCart cart = pricingService.price(storeId, request.customerId(), request.items(), request.promotionId(),
				true, PricingService.VoucherEntry.of(employee.getEmployeeId(), request.voucherCode(), true));
		if (cart.items().isEmpty()) {
			throw new ApiException(ApiErrorCode.EMPTY_CART);
		}

		double moneyGiven;
		if (expectedTotal != null) {
			if (Math.abs(cart.totalDue() - expectedTotal) > 0.5) {
				throw new ApiException(ApiErrorCode.INSUFFICIENT_PAYMENT, "Số tiền của đơn đã đổi ("
						+ Math.round(cart.totalDue()) + "đ) khác số tiền khách đã trả (" + Math.round(expectedTotal)
						+ "đ)");
			}
			moneyGiven = cart.totalDue();
		} else if (method == PaymentMethod.ATM) {
			// Hệ thống cũ ghi nhầm tạm tính (subTotal); số tiền đúng là số phải trả.
			moneyGiven = cart.totalDue();
		} else {
			if (request.moneyGiven() == null) {
				throw new ApiException(ApiErrorCode.INSUFFICIENT_PAYMENT, "Vui lòng nhập số tiền khách đã đưa");
			}
			moneyGiven = request.moneyGiven();
			if (moneyGiven + EPSILON < cart.totalDue()) {
				throw new ApiException(ApiErrorCode.INSUFFICIENT_PAYMENT);
			}
		}

		if (draft != null) {
			billRepository.delete(draft);
			billRepository.flush();
		}

		LocalDateTime now = LocalDateTime.now(clock);
		Promotion promotion = cart.appliedPromotion() == null ? null : cart.appliedPromotion().promotion();
		Bill bill = Bill.paid(billIds.next(now), now, employee, cashSession, cart.customer(), promotion,
				cart.subTotal(), cart.totalDue(), method, moneyGiven);
		for (int i = 0; i < cart.items().size(); i++) {
			PricedCart.Item item = cart.items().get(i);
			PricingCalculator.Line line = item.line();
			bill.addDetail(item.product(), line.quantity(), line.unitPrice(), item.product().getVat(),
					line.discountAmount(), line.lineTotal(), item.promotion());
			bill.getDetails().get(i).setVoucherDiscount(cart.voucherShare(i));
		}
		entityManager.persist(bill);
		billRepository.flush();
		if (cart.voucher() != null) {
			// Mã đã bị khoá khi tính tiền: UPDATE ... WHERE status = 'ISSUED' phải đổi đúng một dòng.
			voucherUsage.redeem(cart.voucher(), bill, employee, cart.voucherDiscount(), now);
			billRepository.flush();
		}

		List<StockService.Change> changes = cart.items().stream().map(item -> StockService.Change
				.sellable(storeId, item.product().getProductId(), -item.line().quantity(), MovementType.SALE))
				.toList();
		stockService.apply(changes, bill.getOrderId(), employee, now);

		int points = 0;
		if (!cart.defaultCustomer()) {
			points = (int) Math.round(cart.totalDue() / 100);
			if (points > 0) {
				customerRepository.addPoints(cart.customer().getCustomerId(), points);
			}
		}
		return mapper.toBill(bill, cart, points);
	}
}
