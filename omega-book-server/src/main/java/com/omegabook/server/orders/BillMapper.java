package com.omegabook.server.orders;

import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.BillSummaryDto;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.enums.PaymentMethod;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.OrderDetail;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Store;

@Component
public class BillMapper {

	private final CatalogMapper catalogMapper;

	BillMapper(CatalogMapper catalogMapper) {
		this.catalogMapper = catalogMapper;
	}

	BillSummaryDto toSummary(Bill bill, int returnCount) {
		Employee employee = bill.getEmployee();
		Customer customer = bill.getCustomer();
		return new BillSummaryDto(bill.getOrderId(), bill.getOrderAt(), employee.getEmployeeId(), employee.getName(),
				customer.getCustomerId(), customer.getName(), customer.getPhoneNumber(), bill.getSubTotal(),
				bill.getTotalDue(), bill.getPaymentMethod(), returnCount);
	}

	/** Một dòng hoá đơn, kèm khuyến mãi sản phẩm dòng đó hưởng và có được đổi trả không. */
	public static BillLineDto toLine(OrderDetail detail) {
		Promotion promotion = detail.getPromotion();
		return new BillLineDto(detail.getProductId(), detail.getProduct().getName(), detail.getQuantity(),
				detail.getPrice(), detail.getVat(), detail.getSeasonalDiscount(), detail.getLineTotal(),
				promotion == null ? null : promotion.getName(), detail.isReturnable());
	}

	/** Hóa đơn đã lưu (xem lại, in lại). Điểm tích lũy tính lại theo đúng quy tắc lúc bán. */
	public BillDto toDto(Bill bill) {
		Employee employee = bill.getEmployee();
		Store store = employee.getStore();
		List<BillLineDto> lines = bill.getDetails().stream().map(BillMapper::toLine).toList();
		double orderDiscount = Math.max(0, bill.getSubTotal() - bill.getTotalDue());
		PromotionOption promotion = bill.getPromotion() == null ? null
				: new PromotionOption(catalogMapper.toDto(bill.getPromotion()), orderDiscount);
		double change = bill.getPaymentMethod() == PaymentMethod.CASH
				? Math.max(0, bill.getMoneyGiven() - bill.getTotalDue())
				: 0;
		int points = catalogMapper.isDefaultCustomer(bill.getCustomer()) ? 0
				: Math.max(0, (int) Math.round(bill.getTotalDue() / 100));
		return new BillDto(bill.getOrderId(), bill.getOrderAt(), employee.getEmployeeId(), employee.getName(),
				store == null ? null : store.getName(), store == null ? null : store.getAddress(),
				catalogMapper.toDto(bill.getCustomer()), lines, bill.getSubTotal(), promotion, orderDiscount,
				bill.getTotalDue(), bill.getPaymentMethod(), bill.getMoneyGiven(), change, points);
	}
}
