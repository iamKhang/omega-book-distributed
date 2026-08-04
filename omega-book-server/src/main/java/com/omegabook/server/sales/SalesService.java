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
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;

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

	SalesService(PricingService pricingService, SalesMapper mapper, BillIds billIds, BillRepository billRepository,
			StockService stockService, StoreContext storeContext, CustomerRepository customerRepository,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock,
			CashSessionService cashSessionService) {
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

	@Transactional(readOnly = true)
	public QuoteResponse quote(CurrentEmployee current, QuoteRequest request) {
		return mapper.toQuote(pricingService.price(storeContext.storeId(current), request.customerId(),
				request.items(), request.promotionId(), true));
	}

	/**
	 * Thanh toán trong MỘT transaction: lưu hóa đơn + chi tiết, trừ tồn kho của cửa
	 * hàng (ghi thẻ kho), cộng điểm, xóa đơn tạm (nếu có). Bất kỳ bước nào lỗi thì không có gì
	 * được ghi xuống CSDL. Hoá đơn (tiền mặt hay ATM) phải vào một ca thu ngân đang mở của cửa hàng.
	 */
	public BillDto checkout(CurrentEmployee current, CheckoutRequest request) {
		return transactionRetry.execute(() -> doCheckout(current, request));
	}

	private BillDto doCheckout(CurrentEmployee current, CheckoutRequest request) {
		Employee employee = storeContext.employee(current);
		Store store = storeContext.storeOf(employee);
		String storeId = store.getStoreId();
		// Chưa mở ca thì báo ngay (màn hình bán hàng mở hộp thoại mở ca); ca bị khoá tới hết transaction.
		CashSession cashSession = cashSessionService.sessionForPayment(store, request.registerId());

		Bill draft = null;
		if (request.draftId() != null && !request.draftId().isBlank()) {
			draft = billRepository.findDraft(Texts.normalizeId(request.draftId()))
					.orElseThrow(() -> new ApiException(ApiErrorCode.DRAFT_NOT_FOUND));
		}

		PricedCart cart = pricingService.price(storeId, request.customerId(), request.items(), request.promotionId(),
				true);
		if (cart.items().isEmpty()) {
			throw new ApiException(ApiErrorCode.EMPTY_CART);
		}

		double moneyGiven;
		if (request.paymentMethod() == PaymentMethod.ATM) {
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
				cart.subTotal(), cart.totalDue(), request.paymentMethod(), moneyGiven);
		for (PricedCart.Item item : cart.items()) {
			PricingCalculator.Line line = item.line();
			bill.addDetail(item.product(), line.quantity(), line.unitPrice(), item.product().getVat(),
					line.discountAmount(), line.lineTotal(), item.promotion());
		}
		entityManager.persist(bill);
		billRepository.flush();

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
