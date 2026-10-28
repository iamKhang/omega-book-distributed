package com.omegabook.server.customerhistory;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.customerhistory.CustomerBillDto;
import com.omegabook.common.dto.customerhistory.CustomerPurchaseSummaryDto;
import com.omegabook.common.dto.customerhistory.CustomerTopProductDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.enums.ReturnStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.ReturnOrder;
import com.omegabook.server.domain.Store;
import com.omegabook.server.orders.BillMapper;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.CustomerRepository;
import com.omegabook.server.repository.ReturnOrderRepository;
import com.omegabook.server.returns.ReturnService;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Lịch sử mua hàng của một khách (chỉ bản web): tóm tắt (chi tiêu, số hoá đơn, đổi trả, sản phẩm hay mua), danh
 * sách hoá đơn và đơn đổi trả của khách, mới nhất trước. Chỉ đọc; mọi phép cộng làm trong CSDL.
 */
@Service
public class CustomerHistoryService {

	/** Số sản phẩm hay mua trả về. */
	static final int TOP_PRODUCTS = 5;

	private static final String BILLS_OF_CUSTOMER = " b.paid = true and b.customer.customerId = :customerId";

	private final EntityManager em;
	private final CustomerRepository customerRepository;
	private final BillRepository billRepository;
	private final ReturnOrderRepository returnOrderRepository;

	CustomerHistoryService(EntityManager em, CustomerRepository customerRepository, BillRepository billRepository,
			ReturnOrderRepository returnOrderRepository) {
		this.em = em;
		this.customerRepository = customerRepository;
		this.billRepository = billRepository;
		this.returnOrderRepository = returnOrderRepository;
	}

	@Transactional(readOnly = true)
	public CustomerPurchaseSummaryDto summary(String customerId, LocalDate from, LocalDate to) {
		String id = existing(customerId);
		Range range = Range.of(from, to);

		Object[] bills = query(Object[].class,
				"select count(b), coalesce(sum(b.totalDue), 0), min(b.orderAt), max(b.orderAt) from Bill b where"
						+ BILLS_OF_CUSTOMER + range.where("b.orderAt"),
				id, range).getSingleResult();
		int billCount = ((Number) bills[0]).intValue();
		double totalSpent = ((Number) bills[1]).doubleValue();

		Number items = query(Number.class,
				"select coalesce(sum(d.quantity), 0) from OrderDetail d join d.bill b where" + BILLS_OF_CUSTOMER
						+ range.where("b.orderAt"),
				id, range).getSingleResult();

		List<CustomerTopProductDto> top = query(Object[].class,
				"select p.productId, p.name, sum(d.quantity), sum(d.lineTotal), count(distinct b.orderId),"
						+ " max(b.orderAt) from OrderDetail d join d.bill b join d.product p where" + BILLS_OF_CUSTOMER
						+ range.where("b.orderAt")
						+ " group by p.productId, p.name order by sum(d.quantity) desc, sum(d.lineTotal) desc,"
						+ " p.productId",
				id, range).setMaxResults(TOP_PRODUCTS).getResultList().stream()
				.map(row -> new CustomerTopProductDto((String) row[0], (String) row[1], ((Number) row[2]).intValue(),
						((Number) row[3]).doubleValue(), ((Number) row[4]).intValue(), (LocalDateTime) row[5]))
				.toList();

		int returnCount = 0;
		int pending = 0;
		double refunded = 0;
		for (Object[] row : query(Object[].class,
				"select r.status, count(r), coalesce(sum(r.refund), 0) from ReturnOrder r join r.bill b"
						+ " where b.customer.customerId = :customerId" + range.where("r.createdAt")
						+ " group by r.status",
				id, range).getResultList()) {
			ReturnStatus status = (ReturnStatus) row[0];
			int count = ((Number) row[1]).intValue();
			if (status == ReturnStatus.PENDING) {
				pending += count;
				returnCount += count;
			} else if (status == ReturnStatus.APPROVED) {
				returnCount += count;
				refunded += ((Number) row[2]).doubleValue();
			}
		}
		double average = billCount == 0 ? 0 : Math.round(totalSpent / billCount);
		return new CustomerPurchaseSummaryDto(id, billCount, totalSpent, average, items.intValue(),
				(LocalDateTime) bills[2], (LocalDateTime) bills[3], returnCount, pending, refunded,
				totalSpent - refunded, top);
	}

	@Transactional(readOnly = true)
	public PageResponse<CustomerBillDto> bills(String customerId, LocalDate from, LocalDate to, int page, int size) {
		String id = existing(customerId);
		Range range = Range.of(from, to);
		var pageable = Paging.of(page, size, Sort.by(Sort.Order.desc("orderAt"), Sort.Order.desc("orderId")));
		return Paging.toResponse(billRepository.findAll(billsOf(id, range), pageable), this::toBills);
	}

	@Transactional(readOnly = true)
	public PageResponse<ReturnOrderSummaryDto> returns(String customerId, LocalDate from, LocalDate to, int page,
			int size) {
		String id = existing(customerId);
		Range range = Range.of(from, to);
		var pageable = Paging.of(page, size,
				Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("returnOrderId")));
		return Paging.toResponse(returnOrderRepository.findAll(returnsOf(id, range), pageable),
				orders -> orders.stream().map(CustomerHistoryService::toReturn).toList());
	}

	private String existing(String customerId) {
		String id = customerId == null ? "" : Texts.normalizeId(customerId);
		if (!customerRepository.existsById(id)) {
			throw new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND, "Không tìm thấy khách hàng có mã " + id);
		}
		return id;
	}

	private <T> TypedQuery<T> query(Class<T> type, String jpql, String customerId, Range range) {
		TypedQuery<T> query = em.createQuery(jpql, type).setParameter("customerId", customerId);
		if (range.from() != null) {
			query.setParameter("from", range.from());
		}
		if (range.until() != null) {
			query.setParameter("until", range.until());
		}
		return query;
	}

	private List<CustomerBillDto> toBills(List<Bill> bills) {
		if (bills.isEmpty()) {
			return List.of();
		}
		List<String> ids = bills.stream().map(Bill::getOrderId).toList();
		Map<String, int[]> lines = new HashMap<>();
		for (Object[] row : em.createQuery("select d.bill.orderId, sum(d.quantity), count(d) from OrderDetail d"
				+ " where d.bill.orderId in :ids group by d.bill.orderId", Object[].class).setParameter("ids", ids)
				.getResultList()) {
			lines.put((String) row[0], new int[] { ((Number) row[1]).intValue(), ((Number) row[2]).intValue() });
		}
		Map<String, Integer> returnCounts = new HashMap<>();
		for (Object[] row : returnOrderRepository.countByBills(ids, ReturnService.ACTIVE_STATUSES)) {
			returnCounts.put((String) row[0], ((Number) row[1]).intValue());
		}
		return bills.stream().map(bill -> {
			Store store = bill.getStore();
			int[] counts = lines.getOrDefault(bill.getOrderId(), new int[2]);
			return new CustomerBillDto(bill.getOrderId(), bill.getOrderAt(), store == null ? null : store.getStoreId(),
					store == null ? null : store.getName(), name(bill.getEmployee()), counts[0], counts[1],
					bill.getSubTotal(), bill.getTotalDue(), bill.getPaymentMethod(),
					returnCounts.getOrDefault(bill.getOrderId(), 0), BillMapper.voucherCode(bill));
		}).toList();
	}

	private static ReturnOrderSummaryDto toReturn(ReturnOrder order) {
		return new ReturnOrderSummaryDto(order.getReturnOrderId(), order.getBill().getOrderId(), order.getCreatedAt(),
				order.getType(), order.getStatus(), order.getBill().getCustomer().getName(), name(order.getEmployee()),
				order.getRefund(), order.getAmountDue(), order.getRefundStatus());
	}

	private static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}

	private static Specification<Bill> billsOf(String customerId, Range range) {
		return (root, query, cb) -> {
			boolean counting = query.getResultType() == Long.class || query.getResultType() == long.class;
			Join<Object, Object> customer = root.join("customer");
			if (!counting) {
				// Nhân viên, cửa hàng, mã voucher hiện trên từng dòng: lấy luôn, không truy vấn riêng từng dòng
				root.fetch("employee", JoinType.LEFT);
				root.fetch("store", JoinType.LEFT);
				root.fetch("voucherCode", JoinType.LEFT);
			}
			List<Predicate> predicates = new java.util.ArrayList<>();
			predicates.add(cb.isTrue(root.get("paid")));
			predicates.add(cb.equal(customer.get("customerId"), customerId));
			if (range.from() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("orderAt"), range.from()));
			}
			if (range.until() != null) {
				predicates.add(cb.lessThan(root.get("orderAt"), range.until()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	private static Specification<ReturnOrder> returnsOf(String customerId, Range range) {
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
			List<Predicate> predicates = new java.util.ArrayList<>();
			predicates.add(cb.equal(customer.get("customerId"), customerId));
			if (range.from() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), range.from()));
			}
			if (range.until() != null) {
				predicates.add(cb.lessThan(root.get("createdAt"), range.until()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	/** Khoảng ngày tính cả hai đầu: {@code from} lúc 0 giờ tới trước 0 giờ ngày sau {@code to}. */
	private record Range(LocalDateTime from, LocalDateTime until) {

		static Range of(LocalDate from, LocalDate to) {
			if (from != null && to != null && from.isAfter(to)) {
				throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
			}
			return new Range(from == null ? null : from.atStartOfDay(),
					to == null ? null : to.plusDays(1).atStartOfDay());
		}

		String where(String column) {
			return (from == null ? "" : " and " + column + " >= :from")
					+ (until == null ? "" : " and " + column + " < :until");
		}
	}
}
