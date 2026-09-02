package com.omegabook.server.returns;

import java.time.LocalDateTime;
import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.returns.BankAccount;
import com.omegabook.common.dto.returns.ExchangeLineDto;
import com.omegabook.common.dto.returns.RefundDto;
import com.omegabook.common.dto.returns.ReturnLineDto;
import com.omegabook.common.dto.returns.ReturnOrderDto;
import com.omegabook.common.dto.returns.ReturnOrderSummaryDto;
import com.omegabook.common.enums.RefundStatus;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.GatewayRefund;
import com.omegabook.server.domain.ReturnOrder;

@Component
class ReturnMapper {

	private final CatalogMapper catalogMapper;

	ReturnMapper(CatalogMapper catalogMapper) {
		this.catalogMapper = catalogMapper;
	}

	ReturnOrderDto toDto(ReturnOrder order) {
		Customer customer = order.getBill().getCustomer();
		List<ReturnLineDto> lines = order.getDetails().stream()
				.map(d -> new ReturnLineDto(d.getProductId(), d.getProduct().getName(), d.getQuantity(),
						d.getRestockQuantity(), d.getAmount()))
				.toList();
		List<ExchangeLineDto> exchangeItems = order.getExchangeItems().stream()
				.map(e -> new ExchangeLineDto(e.getProductId(), e.getProduct().getName(), e.getQuantity(),
						e.getUnitPrice(), e.getUnitDiscount(), e.getLineTotal()))
				.toList();
		return new ReturnOrderDto(order.getReturnOrderId(), order.getBill().getOrderId(), order.getCreatedAt(),
				id(order.getEmployee()), name(order.getEmployee()), catalogMapper.toDto(customer), order.getType(),
				order.getStatus(), order.getReason(), lines, exchangeItems, order.getReturnValue(),
				order.getExchangeValue(), order.getRefund(), order.getAmountDue(), order.getAmountDuePaymentMethod(),
				bankAccount(order), order.getRefundStatus(), order.getRefundDueAt(), id(order.getDecidedBy()),
				name(order.getDecidedBy()), order.getDecidedAt(), id(order.getRefundedBy()),
				name(order.getRefundedBy()), order.getRefundedAt(), order.getRefundReference(),
				order.getPointsChange(), order.isLegacy());
	}

	ReturnOrderSummaryDto toSummary(ReturnOrder order) {
		return new ReturnOrderSummaryDto(order.getReturnOrderId(), order.getBill().getOrderId(),
				order.getCreatedAt(), order.getType(), order.getStatus(), order.getBill().getCustomer().getName(),
				name(order.getEmployee()), order.getRefund(), order.getAmountDue(), order.getRefundStatus());
	}

	RefundDto toRefund(ReturnOrder order, LocalDateTime now, GatewayRefund gatewayRefund) {
		Customer customer = order.getBill().getCustomer();
		boolean overdue = order.getRefundStatus() == RefundStatus.PENDING && order.getRefundDueAt() != null
				&& now.isAfter(order.getRefundDueAt());
		return new RefundDto(order.getReturnOrderId(), order.getBill().getOrderId(), customer.getName(),
				customer.getPhoneNumber(), order.getRefund(), bankAccount(order), order.getDecidedAt(),
				order.getRefundDueAt(), overdue, order.getRefundStatus(), order.getRefundedAt(),
				name(order.getRefundedBy()), order.getRefundReference(), order.getBill().getPaymentMethod(),
				gatewayRefund == null ? null : gatewayRefund.getStatus(),
				gatewayRefund == null ? null : gatewayRefund.getMessage());
	}

	private static BankAccount bankAccount(ReturnOrder order) {
		return order.hasBankAccount()
				? new BankAccount(order.getBankName(), order.getBankAccountNumber(), order.getBankAccountHolder())
				: null;
	}

	private static String id(Employee employee) {
		return employee == null ? null : employee.getEmployeeId();
	}

	private static String name(Employee employee) {
		return employee == null ? null : employee.getName();
	}
}
