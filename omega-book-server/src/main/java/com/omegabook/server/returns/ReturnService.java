package com.omegabook.server.returns;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.ApproveReturnRequest;
import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnLineRequest;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.dto.returns.ReturnQuoteDto;
import com.omegabook.common.dto.returns.ReturnQuoteRequest;
import com.omegabook.common.dto.returns.ReturnRequest;
import com.omegabook.common.dto.returns.ReturnableBillDto;
import com.omegabook.common.dto.returns.ReturnableLineDto;
import com.omegabook.common.dto.sales.CartItem;
import com.omegabook.common.enums.MovementType;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.enums.ReturnType;
import com.omegabook.common.enums.StockBucket;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.cash.CashSessionService;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.devices.WebDevice;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.OrderDetail;
import com.omegabook.server.domain.Product;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.ReturnExchangeItem;
import com.omegabook.server.domain.ReturnOrder;
import com.omegabook.server.domain.ReturnOrderDetail;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StockService;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.payments.GatewayRefundService;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ReturnOrderRepository;
import com.omegabook.server.sales.BillProration;
import com.omegabook.server.sales.PricedProduct;
import com.omegabook.server.sales.PricingCalculator;
import com.omegabook.server.sales.PricingService;
import com.omegabook.server.vouchers.VoucherUsage;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Nghiệp vụ đổi trả.
 * <ul>
 * <li>Đổi trả trong {@code omega.returns.window-days} ngày kể từ ngày mua; một hóa đơn đổi trả được nhiều
 * lần, tổng số lượng không vượt số đã mua (đơn đang chờ cũng được tính để không lập trùng).</li>
 * <li>Tiền hoàn tính theo số khách thực trả (xem {@link ReturnPricing}); hàng đổi tính theo giá bán hiện
 * tại. Đổi sang hàng đắt hơn thì khách trả thêm, rẻ hơn thì được hoàn phần chênh lệch.</li>
 * <li>Tiền hoàn không lấy từ két: khách để lại tài khoản ngân hàng, kế toán chuyển khoản trong
 * {@code omega.returns.refund-days} ngày ({@link RefundService}).</li>
 * <li>Kho và điểm chỉ thay đổi khi đơn được xác nhận: nhập lại phần hàng còn nguyên vẹn, xuất hàng đổi,
 * trừ điểm theo tiền hoàn (không âm), cộng điểm theo tiền khách trả thêm.</li>
 * <li>Voucher (giai đoạn 10): tiền hoàn là tiền khách thực trả cho hàng trả, đã trừ phần voucher của dòng; giá trị
 * voucher không bao giờ được hoàn bằng tiền. Khi đơn trả hàng được xác nhận làm cho MỌI dòng của hoá đơn đã được trả
 * hết (chỉ tính đơn trả hàng đã xác nhận, đơn đổi hàng không tính) thì mã voucher của hoá đơn được khôi phục nếu còn
 * hạn dùng và đợt chưa dừng ({@link VoucherUsage#restore}). Trả một phần không khôi phục.</li>
 * </ul>
 */
@Service
public class ReturnService {

	/** Các đơn đổi trả được tính vào số lượng đã trả của hóa đơn. */
	public static final List<ReturnStatus> ACTIVE_STATUSES = List.of(ReturnStatus.PENDING, ReturnStatus.APPROVED);

	private static final DateTimeFormatter DISPLAY_DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

	private final BillRepository billRepository;
	private final ReturnOrderRepository returnOrderRepository;
	private final StockService stockService;
	private final StoreContext storeContext;
	private final CustomerRepository customerRepository;
	private final EmployeeRepository employeeRepository;
	private final PricingService pricingService;
	private final CatalogMapper catalogMapper;
	private final ReturnMapper mapper;
	private final ReturnOrderIds returnOrderIds;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final SystemSettings settings;
	private final Clock clock;
	private final AccessService accessService;
	private final CashSessionService cashSessionService;
	private final VoucherUsage voucherUsage;
	private final GatewayRefundService gatewayRefunds;

	public ReturnService(BillRepository billRepository, ReturnOrderRepository returnOrderRepository,
			StockService stockService, StoreContext storeContext, CustomerRepository customerRepository,
			EmployeeRepository employeeRepository, PricingService pricingService, CatalogMapper catalogMapper,
			ReturnMapper mapper, ReturnOrderIds returnOrderIds, TransactionRetry transactionRetry,
			EntityManager entityManager, SystemSettings settings, Clock clock, AccessService accessService,
			CashSessionService cashSessionService, VoucherUsage voucherUsage, GatewayRefundService gatewayRefunds) {
		this.gatewayRefunds = gatewayRefunds;
		this.voucherUsage = voucherUsage;
		this.accessService = accessService;
		this.cashSessionService = cashSessionService;
		this.billRepository = billRepository;
		this.returnOrderRepository = returnOrderRepository;
		this.stockService = stockService;
		this.storeContext = storeContext;
		this.customerRepository = customerRepository;
		this.employeeRepository = employeeRepository;
		this.pricingService = pricingService;
		this.catalogMapper = catalogMapper;
		this.mapper = mapper;
		this.returnOrderIds = returnOrderIds;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.settings = settings;
		this.clock = clock;
	}

	/** Thông tin để lập đơn đổi trả: hạn đổi trả và số lượng còn được đổi trả của từng sản phẩm. */
	@Transactional(readOnly = true)
	public ReturnableBillDto returnable(String orderId) {
		Bill bill = billRepository.findPaid(normalize(orderId)).orElseThrow(() -> billNotFound(orderId));
		LocalDate deadline = deadline(bill);
		Map<String, Integer> returned = returnedQuantities(bill.getOrderId());
		BillProration proration = BillProration.of(bill);

		List<ReturnableLineDto> lines = new ArrayList<>();
		for (OrderDetail detail : bill.getDetails()) {
			int purchased = detail.getQuantity();
			int alreadyReturned = returned.getOrDefault(detail.getProductId(), 0);
			Promotion promotion = detail.getPromotion();
			lines.add(new ReturnableLineDto(detail.getProductId(), detail.getProduct().getName(), purchased,
					alreadyReturned, Math.max(0, purchased - alreadyReturned), detail.getPrice(),
					ReturnPricing.unitRefund(proration.net(detail), purchased),
					promotion == null ? null : promotion.getName(), !detail.isReturnable()));
		}

		String reason = null;
		if (LocalDate.now(clock).isAfter(deadline)) {
			reason = "Hóa đơn đã quá hạn đổi trả (hạn cuối " + DISPLAY_DATE.format(deadline) + ")";
		} else if (lines.stream().noneMatch(line -> line.remainingQuantity() > 0)) {
			reason = "Tất cả sản phẩm trong hóa đơn đã được đổi trả";
		}
		return new ReturnableBillDto(bill.getOrderId(), bill.getOrderAt(), catalogMapper.toDto(bill.getCustomer()),
				bill.getSubTotal(), bill.getTotalDue(), deadline, reason == null, reason, lines);
	}

	@Transactional(readOnly = true)
	public ReturnQuoteDto quote(CurrentEmployee current, ReturnQuoteRequest request) {
		String storeId = storeContext.storeId(current);
		Bill bill = billRepository.findPaid(normalize(request.orderId()))
				.orElseThrow(() -> billNotFound(request.orderId()));
		return evaluate(bill, request, LocalDate.now(clock), storeId).toQuote();
	}

	/**
	 * Lập đơn đổi trả (trạng thái đang chờ). Hóa đơn được khóa tới hết transaction để hai đơn lập cùng lúc
	 * không vượt số lượng đã mua. Chưa thay đổi kho, điểm hay tiền.
	 */
	public ReturnOrderDto create(CurrentEmployee current, ReturnRequest request) {
		return transactionRetry.execute(() -> doCreate(current, request));
	}

	private ReturnOrderDto doCreate(CurrentEmployee current, ReturnRequest request) {
		Employee employee = storeContext.employee(current);
		Store store = storeContext.lockActive(storeContext.storeOf(employee));
		String storeId = store.getStoreId();
		Bill bill = billRepository.findPaidForUpdate(normalize(request.orderId()))
				.orElseThrow(() -> billNotFound(request.orderId()));
		LocalDateTime now = LocalDateTime.now(clock);
		Evaluation evaluation = evaluate(bill, request.toQuote(), now.toLocalDate(), storeId);

		BankAccount bank = request.bankAccount();
		// Hoá đơn trả bằng ví MoMo: hoàn về ví qua MoMo, không cần tài khoản ngân hàng (vẫn nhận nếu khách đưa, để
		// kế toán chuyển khoản khi hoàn qua MoMo lỗi).
		boolean viaGateway = gatewayRefunds.refundableAttemptOf(bill.getOrderId()).isPresent();
		if (evaluation.refund() > 0 && bank == null && !viaGateway) {
			throw FieldErrors.invalid("bankAccount",
					"Vui lòng nhập tài khoản ngân hàng của khách để kế toán chuyển khoản hoàn tiền");
		}

		ReturnOrder order = ReturnOrder.pending(returnOrderIds.next(now), bill, employee, store, now, request.type(),
				request.reason().trim(), evaluation.returnValue(), evaluation.exchangeValue(), evaluation.refund(),
				evaluation.amountDue());
		if (evaluation.refund() > 0 && bank != null) {
			order.setBankAccount(bank.bankName().trim(), bank.accountNumber().trim(), bank.accountHolder().trim());
		}
		for (Line line : evaluation.lines()) {
			order.addDetail(line.product(), line.quantity(), line.restockQuantity(), line.amount());
		}
		for (PricedProduct item : evaluation.exchange()) {
			order.addExchangeItem(item.product(), item.line().quantity(), item.line().unitPrice(),
					item.line().unitDiscount(), item.line().lineTotal());
		}
		entityManager.persist(order);
		returnOrderRepository.flush();
		return mapper.toDto(order);
	}

	/**
	 * Xác nhận đơn (quản lí hoặc nhân viên bán hàng). Mọi thay đổi trong MỘT transaction: thiếu hàng đổi thì
	 * không có gì được ghi. Đơn bị khóa nên hai người bấm xác nhận cùng lúc chỉ một người thành công.
	 */
	public ReturnOrderDto approve(CurrentEmployee current, String returnOrderId, ApproveReturnRequest request) {
		return approve(current, returnOrderId, request, WebDevice.NOT_WEB);
	}

	/** Duyệt; khách trả thêm thì từ bản web tiền vào ca của quầy của máy ({@link WebDevice#paymentRegister}). */
	public ReturnOrderDto approve(CurrentEmployee current, String returnOrderId, ApproveReturnRequest request,
			WebDevice device) {
		ReturnOrderDto approved = transactionRetry.execute(() -> doApprove(current, returnOrderId, request, device));
		if (approved.refund() > 0) {
			// Hoá đơn trả bằng ví MoMo: gửi lệnh hoàn qua MoMo (ngoài transaction; lỗi thì khoản hoàn vẫn chờ kế toán).
			gatewayRefunds.afterReturnApproved(approved.returnOrderId(), current.employeeId());
			return transactionRetry.execute(() -> get(approved.returnOrderId()));
		}
		return approved;
	}

	private ReturnOrderDto doApprove(CurrentEmployee current, String returnOrderId, ApproveReturnRequest request,
			WebDevice device) {
		Employee employee = employee(current);
		ReturnOrder order = lockPending(returnOrderId);
		requireApprover(current, order, employee);
		if (order.isLegacy()) {
			throw new ApiException(ApiErrorCode.LEGACY_RETURN_ORDER,
					"Đơn " + order.getReturnOrderId() + " lập từ hệ thống cũ, không đủ thông tin để xác nhận; "
							+ "hãy từ chối và lập đơn mới",
					Map.of("returnOrderId", order.getReturnOrderId()));
		}
		PaymentMethod paymentMethod = null;
		CashSession cashSession = null;
		if (order.getAmountDue() > 0) {
			paymentMethod = request == null ? null : request.paymentMethod();
			if (paymentMethod == null) {
				throw FieldErrors.invalid("paymentMethod", "Vui lòng chọn hình thức khách trả phần chênh lệch");
			}
			if (paymentMethod.viaGateway()) {
				throw new ApiException(ApiErrorCode.PAYMENT_METHOD_NOT_SUPPORTED,
						"Khách trả thêm khi đổi hàng chỉ nhận tiền mặt hoặc ATM");
			}
			// Khách trả thêm (tiền mặt hay ATM) thì thu vào ca đang mở của cửa hàng lập đơn.
			cashSession = cashSessionService.sessionForPayment(returnStore(order, employee),
					request.registerId(), device);
		}

		LocalDateTime now = LocalDateTime.now(clock);
		// Thứ tự khoá như thanh toán: ca thu ngân, (hoá đơn gốc,) mã voucher, đợt, rồi tồn kho, điểm khách.
		restoreVoucherIfWholeBillReturned(order, employee, now);
		updateInventory(order, employee, now);
		int pointsChange = updatePoints(order);

		LocalDateTime refundDueAt = order.getRefund() > 0 ? now.plusDays(settings.refundDays()) : null;
		order.approve(employee, now, paymentMethod, cashSession, pointsChange, refundDueAt);
		returnOrderRepository.flush();
		return mapper.toDto(order);
	}

	public ReturnOrderDto reject(CurrentEmployee current, String returnOrderId) {
		return transactionRetry.execute(() -> {
			Employee employee = employee(current);
			ReturnOrder order = lockPending(returnOrderId);
			requireApprover(current, order, employee);
			order.reject(employee, LocalDateTime.now(clock));
			returnOrderRepository.flush();
			return mapper.toDto(order);
		});
	}

	@Transactional(readOnly = true)
	public ReturnOrderDto get(String returnOrderId) {
		String id = normalize(returnOrderId);
		return mapper.toDto(returnOrderRepository.findForView(id).orElseThrow(() -> notFound(id)));
	}

	@Transactional(readOnly = true)
	public PageResponse<ReturnOrderSummaryDto> search(ReturnFilter filter, int page, int size) {
		if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
		}
		var pageable = Paging.of(page, size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("returnOrderId")));
		return Paging.toResponse(returnOrderRepository.findAll(matching(filter), pageable),
				orders -> orders.stream().map(mapper::toSummary).toList());
	}

	// ------------------------------------------------------------------------------------------

	private Evaluation evaluate(Bill bill, ReturnQuoteRequest request, LocalDate today, String storeId) {
		LocalDate deadline = deadline(bill);
		if (today.isAfter(deadline)) {
			throw new ApiException(ApiErrorCode.RETURN_WINDOW_EXPIRED,
					"Hóa đơn " + bill.getOrderId() + " đã quá hạn đổi trả (hạn cuối " + DISPLAY_DATE.format(deadline)
							+ ")",
					Map.of("orderId", bill.getOrderId(), "deadline", deadline.toString()));
		}
		List<CartItem> exchangeItems = request.exchangeItems();
		if (request.type() == ReturnType.REFUND && !exchangeItems.isEmpty()) {
			throw FieldErrors.invalid("exchangeItems",
					"Đơn trả hàng không có sản phẩm đổi; hãy chọn loại đơn đổi hàng");
		}
		if (request.type() == ReturnType.EXCHANGE && exchangeItems.isEmpty()) {
			throw FieldErrors.invalid("exchangeItems", "Vui lòng chọn sản phẩm khách nhận khi đổi hàng");
		}

		Map<String, OrderDetail> purchased = new LinkedHashMap<>();
		bill.getDetails().forEach(detail -> purchased.put(detail.getProductId(), detail));
		Map<String, Integer> returned = returnedQuantities(bill.getOrderId());
		BillProration proration = BillProration.of(bill);
		Map<String, Integer> exchangeQuantities = new HashMap<>();
		exchangeItems.forEach(item -> exchangeQuantities.merge(normalize(item.productId()), item.quantity(),
				Integer::sum));

		List<Line> lines = new ArrayList<>();
		Map<String, Line> defectSwaps = new LinkedHashMap<>();
		Set<String> seen = new HashSet<>();
		for (int i = 0; i < request.lines().size(); i++) {
			ReturnLineRequest line = request.lines().get(i);
			String field = "lines[" + i + "]";
			String productId = normalize(line.productId());
			if (!seen.add(productId)) {
				throw FieldErrors.invalid(field + ".productId", "Sản phẩm " + productId + " bị chọn trùng");
			}
			OrderDetail detail = purchased.get(productId);
			if (detail == null) {
				throw FieldErrors.invalid(field + ".productId",
						"Sản phẩm " + productId + " không có trong hóa đơn " + bill.getOrderId());
			}
			if (line.quantity() <= 0) {
				throw FieldErrors.invalid(field + ".quantity", "Số lượng trả phải lớn hơn 0");
			}
			if (line.restockQuantity() < 0 || line.restockQuantity() > line.quantity()) {
				throw FieldErrors.invalid(field + ".restockQuantity",
						"Số lượng nhập lại kho phải từ 0 đến số lượng trả");
			}
			int alreadyReturned = returned.getOrDefault(productId, 0);
			int remaining = Math.max(0, detail.getQuantity() - alreadyReturned);
			if (line.quantity() > remaining) {
				throw new ApiException(ApiErrorCode.RETURN_QUANTITY_EXCEEDED,
						"Sản phẩm " + productId + " chỉ còn " + remaining + " sản phẩm được đổi trả",
						Map.of("productId", productId, "remaining", remaining));
			}
			if (!detail.isReturnable()) {
				requireDefectSwap(detail, line, field, request.type(), exchangeQuantities);
			}
			double amount = ReturnPricing.refundAmount(proration.net(detail), detail.getQuantity(), alreadyReturned,
					line.quantity());
			Line evaluated = new Line(detail.getProduct(), line.quantity(), line.restockQuantity(), amount);
			lines.add(evaluated);
			if (!detail.isReturnable()) {
				defectSwaps.put(productId, evaluated);
			}
		}

		List<PricedProduct> exchange = exchangeItems.isEmpty() ? List.of()
				: pricingService.priceProducts(storeId, exchangeItems).stream()
						.map(item -> defectSwaps.containsKey(item.product().getProductId())
								? swapItem(item, defectSwaps.get(item.product().getProductId()))
								: item)
						.toList();
		double returnValue = lines.stream().mapToDouble(Line::amount).sum();
		double exchangeValue = ReturnPricing
				.money(exchange.stream().mapToDouble(item -> item.line().lineTotal()).sum());
		return new Evaluation(lines, exchange, returnValue, exchangeValue, Math.max(0, returnValue - exchangeValue),
				Math.max(0, exchangeValue - returnValue));
	}

	/**
	 * Hàng mua theo khuyến mãi sản phẩm không cho đổi trả: chỉ được đổi hàng lỗi lấy đúng sản phẩm đó, cùng số
	 * lượng; toàn bộ hàng khách trả là hàng lỗi.
	 */
	private static void requireDefectSwap(OrderDetail detail, ReturnLineRequest line, String field, ReturnType type,
			Map<String, Integer> exchangeQuantities) {
		String productId = detail.getProductId();
		String promotion = detail.getPromotion() == null ? "khuyến mãi"
				: "chương trình \"" + detail.getPromotion().getName() + "\"";
		String rule = "Sản phẩm " + productId + " mua theo " + promotion
				+ ", không đổi trả; hàng lỗi chỉ được đổi đúng sản phẩm này, cùng số lượng";
		Map<String, Object> details = Map.of("productId", productId, "field", field);
		if (type != ReturnType.EXCHANGE || exchangeQuantities.getOrDefault(productId, 0) != line.quantity()) {
			throw new ApiException(ApiErrorCode.PROMOTION_ITEM_NOT_RETURNABLE, rule, details);
		}
		if (line.restockQuantity() != 0) {
			throw FieldErrors.invalid(field + ".restockQuantity",
					"Sản phẩm " + productId + " chỉ được đổi khi lỗi nên không nhập lại kho bán được");
		}
	}

	/** Hàng đổi lấy hàng lỗi 1-1: tính đúng bằng giá trị hàng trả để không hoàn tiền, không thu thêm. */
	private static PricedProduct swapItem(PricedProduct priced, Line returned) {
		int quantity = returned.quantity();
		double unitPrice = priced.line().unitPrice();
		double gross = unitPrice * quantity;
		double discount = Math.max(0, gross - returned.amount());
		return new PricedProduct(priced.product(), new PricingCalculator.Line(unitPrice, quantity,
				discount / quantity, gross, discount, returned.amount()), null);
	}

	/**
	 * Khôi phục mã voucher của hoá đơn gốc khi đơn trả hàng đang xác nhận làm cho mọi dòng của hoá đơn đã được trả hết
	 * (cộng các đơn trả hàng đã xác nhận trước đó). Hoá đơn gốc bị khoá để hai đơn trả cùng hoá đơn xác nhận cùng lúc
	 * vẫn thấy nhau. Mã hết hạn, đợt đã dừng thì không khôi phục (xem {@link VoucherUsage#restore}).
	 *
	 * @return kết quả, {@code null} khi hoá đơn không dùng voucher hoặc chưa trả toàn bộ
	 */
	private VoucherUsage.Restore restoreVoucherIfWholeBillReturned(ReturnOrder order, Employee approver,
			LocalDateTime now) {
		Bill bill = order.getBill();
		if (bill.getVoucherCode() == null || order.getType() != ReturnType.REFUND) {
			return null;
		}
		billRepository.findPaidForUpdate(bill.getOrderId());
		Map<String, Integer> refunded = new HashMap<>();
		for (Object[] row : returnOrderRepository.sumReturnedQuantitiesOfType(bill.getOrderId(),
				ReturnStatus.APPROVED, ReturnType.REFUND.legacyBit())) {
			refunded.put((String) row[0], ((Number) row[1]).intValue());
		}
		for (ReturnOrderDetail detail : order.getDetails()) {
			refunded.merge(detail.getProductId(), detail.getQuantity(), Integer::sum);
		}
		boolean whole = bill.getDetails().stream()
				.allMatch(detail -> refunded.getOrDefault(detail.getProductId(), 0) >= detail.getQuantity());
		if (!whole) {
			return null;
		}
		return voucherUsage.restore(bill, order.getReturnOrderId(), approver,
				returnStore(order, approver).getStoreId(), now.toLocalDate(), now);
	}

	/** Cửa hàng lập đơn đổi trả (đơn cũ thiếu thông tin thì là cửa hàng người duyệt). */
	private Store returnStore(ReturnOrder order, Employee approver) {
		return order.getStore() != null ? order.getStore() : storeContext.storeOf(approver);
	}

	/** Xác nhận, từ chối đơn cần quyền tại cửa hàng lập đơn. */
	private void requireApprover(CurrentEmployee current, ReturnOrder order, Employee approver) {
		accessService.requireAt(current, Permission.RETURN_APPROVE, returnStore(order, approver).getStoreId());
	}

	/**
	 * Hàng khách trả vào kho của cửa hàng lập đơn: phần nguyên vẹn vào hàng bán được, phần còn lại vào hàng lỗi
	 * (chờ trả nhà cung cấp hoặc xuất huỷ). Hàng đổi xuất từ hàng bán được; thiếu hàng thì rollback cả đơn.
	 */
	private void updateInventory(ReturnOrder order, Employee approver, LocalDateTime now) {
		String storeId = returnStore(order, approver).getStoreId();
		List<StockService.Change> changes = new ArrayList<>();
		for (ReturnOrderDetail detail : order.getDetails()) {
			int damaged = detail.getQuantity() - detail.getRestockQuantity();
			changes.add(StockService.Change.of(storeId, detail.getProductId(), StockBucket.SELLABLE,
					detail.getRestockQuantity(), MovementType.CUSTOMER_RETURN));
			changes.add(StockService.Change.of(storeId, detail.getProductId(), StockBucket.DAMAGED, damaged,
					MovementType.CUSTOMER_RETURN));
		}
		for (ReturnExchangeItem item : order.getExchangeItems()) {
			changes.add(StockService.Change.sellable(storeId, item.getProductId(), -item.getQuantity(),
					MovementType.EXCHANGE_OUT));
		}
		stockService.apply(changes, order.getReturnOrderId(), approver, now);
	}

	/**
	 * Trừ điểm tương ứng tiền hoàn (cùng tỉ lệ khi tích điểm, không để điểm âm) hoặc cộng điểm cho tiền khách
	 * trả thêm. Khách hàng mặc định (khách lẻ) không tích điểm.
	 *
	 * @return số điểm thay đổi thực tế
	 */
	private int updatePoints(ReturnOrder order) {
		Customer customer = order.getBill().getCustomer();
		if (catalogMapper.isDefaultCustomer(customer)) {
			return 0;
		}
		int change = 0;
		int deduct = (int) Math.round(order.getRefund() / 100);
		if (deduct > 0) {
			Integer score = customerRepository.lockScore(customer.getCustomerId());
			change -= Math.min(deduct, Math.max(0, score == null ? 0 : score));
		}
		change += (int) Math.round(order.getAmountDue() / 100);
		if (change != 0) {
			customerRepository.addPoints(customer.getCustomerId(), change);
			entityManager.refresh(customer);
		}
		return change;
	}

	private ReturnOrder lockPending(String returnOrderId) {
		String id = normalize(returnOrderId);
		ReturnOrder order = returnOrderRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
		if (order.getStatus() != ReturnStatus.PENDING) {
			throw new ApiException(ApiErrorCode.RETURN_ORDER_NOT_PENDING,
					"Đơn " + id + " đã được xử lí (" + order.getStatus().displayName() + ")",
					Map.of("returnOrderId", id, "status", order.getStatus().name()));
		}
		return order;
	}

	private Map<String, Integer> returnedQuantities(String orderId) {
		Map<String, Integer> result = new HashMap<>();
		for (Object[] row : returnOrderRepository.sumReturnedQuantities(orderId, ACTIVE_STATUSES)) {
			result.put((String) row[0], ((Number) row[1]).intValue());
		}
		return result;
	}

	private LocalDate deadline(Bill bill) {
		return bill.getOrderAt().toLocalDate().plusDays(settings.returnWindowDays());
	}

	private Employee employee(CurrentEmployee current) {
		return employeeRepository.findById(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
	}

	static ApiException notFound(String returnOrderId) {
		return new ApiException(ApiErrorCode.RETURN_ORDER_NOT_FOUND, "Không tìm thấy đơn đổi trả " + returnOrderId,
				Map.of("returnOrderId", returnOrderId));
	}

	private static ApiException billNotFound(String orderId) {
		String id = normalize(orderId);
		return new ApiException(ApiErrorCode.BILL_NOT_FOUND, "Không tìm thấy hóa đơn " + id, Map.of("orderId", id));
	}

	/** Mã gõ/quét (hoá đơn, đơn đổi trả, sản phẩm): bỏ khoảng trắng, chữ hoa như mọi mã hệ thống sinh. */
	static String normalize(String id) {
		return id == null ? "" : Texts.normalizeId(id);
	}

	private static Specification<ReturnOrder> matching(ReturnFilter filter) {
		return (root, query, cb) -> {
			boolean counting = query.getResultType() == Long.class || query.getResultType() == long.class;
			Join<Object, Object> bill;
			Join<Object, Object> customer;
			if (counting) {
				bill = root.join("bill");
				customer = bill.join("customer");
			} else {
				@SuppressWarnings("unchecked")
				Join<Object, Object> fetchedBill = (Join<Object, Object>) root.fetch("bill", JoinType.INNER);
				@SuppressWarnings("unchecked")
				Join<Object, Object> fetchedCustomer = (Join<Object, Object>) fetchedBill.fetch("customer",
						JoinType.INNER);
				root.fetch("employee", JoinType.LEFT);
				bill = fetchedBill;
				customer = fetchedCustomer;
			}
			List<Predicate> predicates = new ArrayList<>();
			if (filter.query() != null && !filter.query().isBlank()) {
				String text = filter.query().trim();
				String upper = Likes.prefix(text.toUpperCase(Locale.ROOT));
				predicates.add(cb.or(cb.like(cb.upper(root.get("returnOrderId")), upper, Likes.ESCAPE),
						cb.like(cb.upper(bill.get("orderId")), upper, Likes.ESCAPE),
						cb.like(customer.get("phoneNumber"), Likes.prefix(text), Likes.ESCAPE),
						Likes.foldedContains(cb, customer.get("name"), text)));
			}
			if (filter.type() != null) {
				predicates.add(cb.equal(root.get("refundType"), filter.type().legacyBit()));
			}
			if (filter.status() != null) {
				predicates.add(cb.equal(root.get("status"), filter.status()));
			}
			if (filter.refundStatus() != null) {
				predicates.add(cb.equal(root.get("refundStatus"), filter.refundStatus()));
			}
			if (filter.from() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.from().atStartOfDay()));
			}
			if (filter.to() != null) {
				predicates.add(cb.lessThan(root.get("createdAt"), filter.to().plusDays(1).atStartOfDay()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	private record Line(Product product, int quantity, int restockQuantity, double amount) {
	}

	private record Evaluation(List<Line> lines, List<PricedProduct> exchange, double returnValue,
			double exchangeValue, double refund, double amountDue) {

		ReturnQuoteDto toQuote() {
			List<ReturnLineDto> returnLines = lines.stream().map(line -> new ReturnLineDto(
					line.product().getProductId(), line.product().getName(), line.quantity(),
					line.restockQuantity(), line.amount())).toList();
			List<ExchangeLineDto> exchangeLines = exchange.stream()
					.map(item -> new ExchangeLineDto(item.product().getProductId(), item.product().getName(),
							item.line().quantity(), item.line().unitPrice(), item.line().unitDiscount(),
							item.line().lineTotal()))
					.toList();
			return new ReturnQuoteDto(returnLines, exchangeLines, returnValue, exchangeValue, refund, amountDue);
		}
	}
}
