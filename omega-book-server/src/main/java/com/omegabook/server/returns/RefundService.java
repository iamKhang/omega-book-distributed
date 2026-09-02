package com.omegabook.server.returns;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.returns.CompleteRefundRequest;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.ReturnOrder;
import com.omegabook.server.domain.GatewayRefund;
import com.omegabook.server.payments.GatewayRefundService;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.GatewayRefundRepository;
import com.omegabook.server.repository.ReturnOrderRepository;

import jakarta.persistence.criteria.JoinType;

/**
 * Khoản hoàn tiền của các đơn đổi trả đã xác nhận. Chỉ kế toán dùng: chuyển khoản cho khách rồi ghi nhận
 * mã giao dịch. Nhân viên tại quầy không chi tiền mặt từ két.
 */
@Service
public class RefundService {

	private final ReturnOrderRepository returnOrderRepository;
	private final EmployeeRepository employeeRepository;
	private final ReturnMapper mapper;
	private final Clock clock;
	private final GatewayRefundRepository gatewayRefunds;
	private final GatewayRefundService gatewayRefundService;

	RefundService(ReturnOrderRepository returnOrderRepository, EmployeeRepository employeeRepository,
			ReturnMapper mapper, Clock clock, GatewayRefundRepository gatewayRefunds,
			GatewayRefundService gatewayRefundService) {
		this.gatewayRefunds = gatewayRefunds;
		this.gatewayRefundService = gatewayRefundService;
		this.returnOrderRepository = returnOrderRepository;
		this.employeeRepository = employeeRepository;
		this.mapper = mapper;
		this.clock = clock;
	}

	/** Khoản chờ hoàn xếp theo hạn chót gần nhất; khoản đã hoàn xếp theo thời điểm hoàn mới nhất. */
	@Transactional(readOnly = true)
	public PageResponse<RefundDto> search(RefundStatus status, int page, int size) {
		RefundStatus wanted = status == null ? RefundStatus.PENDING : status;
		if (wanted == RefundStatus.NONE) {
			throw FieldErrors.invalid("status", "Chỉ lọc được khoản chờ hoàn hoặc đã hoàn");
		}
		Sort sort = wanted == RefundStatus.PENDING
				? Sort.by(Sort.Order.asc("refundDueAt"), Sort.Order.asc("returnOrderId"))
				: Sort.by(Sort.Order.desc("refundedAt"), Sort.Order.desc("returnOrderId"));
		LocalDateTime now = LocalDateTime.now(clock);
		return Paging.toResponse(returnOrderRepository.findAll(withStatus(wanted), Paging.of(page, size, sort)),
				orders -> {
					Map<String, GatewayRefund> byReturn = new HashMap<>();
					if (!orders.isEmpty()) {
						gatewayRefunds.findOfReturns(orders.stream().map(ReturnOrder::getReturnOrderId).toList())
								.forEach(refund -> byReturn.put(refund.getReturnOrderId(), refund));
					}
					return orders.stream().map(order -> mapper.toRefund(order, now, byReturn.get(order.getReturnOrderId())))
							.toList();
				});
	}

	@Transactional
	public RefundDto complete(CurrentEmployee current, String returnOrderId, CompleteRefundRequest request) {
		String id = ReturnService.normalize(returnOrderId);
		Employee accountant = employeeRepository.findById(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
		ReturnOrder order = returnOrderRepository.findForUpdate(id).orElseThrow(() -> ReturnService.notFound(id));
		if (order.getRefundStatus() != RefundStatus.PENDING) {
			throw new ApiException(ApiErrorCode.REFUND_NOT_PENDING,
					order.getRefundStatus() == RefundStatus.REFUNDED ? "Đơn " + id + " đã được hoàn tiền"
							: "Đơn " + id + " không có khoản chờ hoàn tiền",
					Map.of("returnOrderId", id, "refundStatus", order.getRefundStatus().name()));
		}
		// Đang hoàn qua MoMo (hoặc đã hoàn): không chuyển khoản tay thêm, tránh hoàn hai lần.
		gatewayRefundService.markDoneManually(id, request.reference().trim());
		LocalDateTime now = LocalDateTime.now(clock);
		order.markRefunded(accountant, now, request.reference().trim());
		returnOrderRepository.flush();
		return mapper.toRefund(order, now, gatewayRefunds.findByReturnOrderId(id).orElse(null));
	}

	/** Gửi lại lệnh hoàn qua cổng (MoMo) bị lỗi. */
	public void retryGateway(CurrentEmployee current, String returnOrderId) {
		gatewayRefundService.retryReturn(ReturnService.normalize(returnOrderId), current.employeeId());
	}

	@Transactional(readOnly = true)
	public RefundDto detail(String returnOrderId) {
		String id = ReturnService.normalize(returnOrderId);
		ReturnOrder order = returnOrderRepository.findById(id).orElseThrow(() -> ReturnService.notFound(id));
		return mapper.toRefund(order, LocalDateTime.now(clock), gatewayRefunds.findByReturnOrderId(id).orElse(null));
	}

	private static Specification<ReturnOrder> withStatus(RefundStatus status) {
		return (root, query, cb) -> {
			boolean counting = query.getResultType() == Long.class || query.getResultType() == long.class;
			if (!counting) {
				root.fetch("bill", JoinType.INNER).fetch("customer", JoinType.INNER);
				root.fetch("refundedBy", JoinType.LEFT);
			}
			return cb.equal(root.get("refundStatus"), status);
		};
	}
}
