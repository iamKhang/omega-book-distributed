package com.omegabook.server.orders;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.repository.BillRepository;
import com.omegabook.server.repository.ReturnOrderRepository;
import com.omegabook.server.returns.ReturnService;

import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/**
 * Tra cứu hóa đơn đã thanh toán. Hệ thống cũ lọc trên toàn bộ hóa đơn trong bộ nhớ (kể cả đơn tạm do
 * vòng lặp xóa bỏ sót phần tử) và lọc theo tạm tính; ở đây lọc trong CSDL theo số tiền khách trả.
 */
@Service
public class BillService {

	private final BillRepository billRepository;
	private final ReturnOrderRepository returnOrderRepository;
	private final BillMapper mapper;

	BillService(BillRepository billRepository, ReturnOrderRepository returnOrderRepository, BillMapper mapper) {
		this.billRepository = billRepository;
		this.returnOrderRepository = returnOrderRepository;
		this.mapper = mapper;
	}

	@Transactional(readOnly = true)
	public PageResponse<BillSummaryDto> search(BillFilter filter, int page, int size) {
		if (filter.from() != null && filter.to() != null && filter.from().isAfter(filter.to())) {
			throw FieldErrors.invalid("from", "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc");
		}
		var pageable = Paging.of(page, size, Sort.by(Sort.Order.desc("orderAt"), Sort.Order.desc("orderId")));
		return Paging.toResponse(billRepository.findAll(matching(filter), pageable), this::toSummaries);
	}

	@Transactional(readOnly = true)
	public BillDto get(String orderId) {
		return mapper.toDto(findPaid(orderId));
	}

	Bill findPaid(String orderId) {
		String id = orderId == null ? "" : Texts.normalizeId(orderId);
		return billRepository.findPaid(id).orElseThrow(() -> new ApiException(ApiErrorCode.BILL_NOT_FOUND,
				"Không tìm thấy hóa đơn " + id, Map.of("orderId", id)));
	}

	private List<BillSummaryDto> toSummaries(List<Bill> bills) {
		Map<String, Integer> returnCounts = new HashMap<>();
		if (!bills.isEmpty()) {
			for (Object[] row : returnOrderRepository.countByBills(bills.stream().map(Bill::getOrderId).toList(),
					ReturnService.ACTIVE_STATUSES)) {
				returnCounts.put((String) row[0], ((Number) row[1]).intValue());
			}
		}
		return bills.stream().map(b -> mapper.toSummary(b, returnCounts.getOrDefault(b.getOrderId(), 0))).toList();
	}

	private static Specification<Bill> matching(BillFilter filter) {
		return (root, query, cb) -> {
			// Lấy luôn khách hàng và nhân viên (không phải truy vấn riêng từng dòng); câu đếm thì không cần.
			boolean counting = query.getResultType() == Long.class || query.getResultType() == long.class;
			Join<Object, Object> customer;
			Join<Object, Object> employee;
			if (counting) {
				customer = root.join("customer");
				employee = root.join("employee");
			} else {
				@SuppressWarnings("unchecked")
				Join<Object, Object> fetchedCustomer = (Join<Object, Object>) root.fetch("customer", JoinType.INNER);
				@SuppressWarnings("unchecked")
				Join<Object, Object> fetchedEmployee = (Join<Object, Object>) root.fetch("employee", JoinType.INNER);
				customer = fetchedCustomer;
				employee = fetchedEmployee;
			}
			List<Predicate> predicates = new ArrayList<>();
			predicates.add(cb.isTrue(root.get("paid")));
			if (hasText(filter.orderId())) {
				predicates.add(cb.like(cb.upper(root.get("orderId")),
						Likes.prefix(filter.orderId().trim().toUpperCase(Locale.ROOT)), Likes.ESCAPE));
			}
			if (hasText(filter.customer())) {
				String text = filter.customer().trim();
				predicates.add(cb.or(
						cb.like(cb.upper(customer.get("customerId")), Likes.prefix(text.toUpperCase(Locale.ROOT)),
								Likes.ESCAPE),
						cb.like(customer.get("phoneNumber"), Likes.prefix(text), Likes.ESCAPE),
						Likes.foldedContains(cb, customer.get("name"), text)));
			}
			if (hasText(filter.employeeId())) {
				predicates.add(cb.equal(employee.get("employeeId"), Texts.normalizeId(filter.employeeId())));
			}
			if (filter.from() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("orderAt"), filter.from().atStartOfDay()));
			}
			if (filter.to() != null) {
				LocalDate dayAfter = filter.to().plusDays(1);
				predicates.add(cb.lessThan(root.get("orderAt"), dayAfter.atStartOfDay()));
			}
			if (filter.minTotal() != null) {
				predicates.add(cb.greaterThanOrEqualTo(root.get("totalDue"), filter.minTotal()));
			}
			if (filter.maxTotal() != null) {
				predicates.add(cb.lessThan(root.get("totalDue"), filter.maxTotal()));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}

	private static boolean hasText(String value) {
		return value != null && !value.isBlank();
	}
}
