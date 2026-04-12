package com.omegabook.server.sales;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Comparator;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.CheckoutRequest;
import com.omegabook.common.dto.sales.QuoteRequest;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ProductRepository;

import jakarta.persistence.EntityManager;

@Service
public class SalesService {

	/** Sai số khi so sánh tiền kiểu double. */
	private static final double EPSILON = 0.000_001;

	private final PricingService pricingService;
	private final SalesMapper mapper;
	private final BillIds billIds;
	private final BillRepository billRepository;
	private final ProductRepository productRepository;
	private final CustomerRepository customerRepository;
	private final EmployeeRepository employeeRepository;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	SalesService(PricingService pricingService, SalesMapper mapper, BillIds billIds, BillRepository billRepository,
			ProductRepository productRepository, CustomerRepository customerRepository,
			EmployeeRepository employeeRepository, TransactionRetry transactionRetry, EntityManager entityManager,
			Clock clock) {
		this.pricingService = pricingService;
		this.mapper = mapper;
		this.billIds = billIds;
		this.billRepository = billRepository;
		this.productRepository = productRepository;
		this.customerRepository = customerRepository;
		this.employeeRepository = employeeRepository;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public QuoteResponse quote(QuoteRequest request) {
		return mapper.toQuote(pricingService.price(request.customerId(), request.items(), request.promotionId(), true));
	}

	/**
	 * Thanh toán trong MỘT transaction: lưu hóa đơn + chi tiết, trừ tồn kho có điều
	 * kiện, cộng điểm, xóa đơn tạm (nếu có). Bất kỳ bước nào lỗi thì không có gì
	 * được ghi xuống CSDL.
	 */
	public BillDto checkout(CurrentEmployee current, CheckoutRequest request) {
		return transactionRetry.execute(() -> doCheckout(current, request));
	}

	private BillDto doCheckout(CurrentEmployee current, CheckoutRequest request) {
		Employee employee = employeeRepository.findWithStore(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));

		Bill draft = null;
		if (request.draftId() != null && !request.draftId().isBlank()) {
			draft = billRepository.findDraft(request.draftId().trim())
					.orElseThrow(() -> new ApiException(ApiErrorCode.DRAFT_NOT_FOUND));
		}

		PricedCart cart = pricingService.price(request.customerId(), request.items(), request.promotionId(), true);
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
		Bill bill = Bill.paid(billIds.next(now), now, employee, cart.customer(), promotion, cart.subTotal(),
				cart.totalDue(), request.paymentMethod(), moneyGiven);
		for (PricedCart.Item item : cart.items()) {
			PricingCalculator.Line line = item.line();
			bill.addDetail(item.product(), line.quantity(), line.unitPrice(), item.product().getVat(),
					line.discountAmount(), line.lineTotal());
		}
		entityManager.persist(bill);
		billRepository.flush();

		// Trừ kho theo thứ tự mã sản phẩm để hai giao dịch song song không khóa chéo nhau.
		cart.items().stream().sorted(Comparator.comparing(item -> item.product().getProductId())).forEach(item -> {
			if (productRepository.decreaseInventory(item.product().getProductId(), item.line().quantity()) == 0) {
				entityManager.refresh(item.product());
				throw PricingService.insufficientStock(item.product());
			}
		});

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
