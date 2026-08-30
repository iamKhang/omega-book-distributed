package com.omegabook.server.sales;

import java.util.ArrayList;
import java.util.List;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.sales.BillDto;
import com.omegabook.common.dto.sales.BillLineDto;
import com.omegabook.common.dto.sales.DraftDto;
import com.omegabook.common.dto.sales.DraftLineDto;
import com.omegabook.common.dto.sales.DraftSummaryDto;
import com.omegabook.common.dto.sales.PromotionHint;
import com.omegabook.common.dto.sales.PromotionOption;
import com.omegabook.common.dto.sales.QuoteLine;
import com.omegabook.common.dto.sales.QuoteResponse;
import com.omegabook.common.voucher.VoucherCodes;
import com.omegabook.server.catalog.CatalogMapper;
import com.omegabook.server.domain.Bill;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Promotion;
import com.omegabook.server.domain.Store;
import com.omegabook.server.orders.BillMapper;
import com.omegabook.server.vouchers.VoucherValidator;

@Component
class SalesMapper {

	private final CatalogMapper catalogMapper;

	SalesMapper(CatalogMapper catalogMapper) {
		this.catalogMapper = catalogMapper;
	}

	QuoteResponse toQuote(PricedCart cart) {
		List<QuoteLine> lines = new ArrayList<>();
		for (int i = 0; i < cart.items().size(); i++) {
			PricedCart.Item item = cart.items().get(i);
			PricingCalculator.Line line = item.line();
			Promotion promotion = item.promotion();
			lines.add(new QuoteLine(item.product().getProductId(), item.product().getName(), line.quantity(),
					line.unitPrice(), item.product().getVat(), line.unitDiscount(), line.grossAmount(),
					line.discountAmount(), line.lineTotal(), item.available(),
					promotion == null ? null : promotion.getPromotionId(),
					promotion == null ? null : promotion.getName(), item.returnable(), cart.voucherShare(i)));
		}
		List<PromotionHint> hints = cart.hints().stream().map(hint -> new PromotionHint(
				catalogMapper.toDto(hint.promotion()), hint.missingAmount(), hint.discountAmount())).toList();
		return new QuoteResponse(catalogMapper.toDto(cart.customer()), lines, cart.subTotal(),
				toOption(cart.appliedPromotion()), cart.orderDiscount(), cart.totalDue(),
				cart.availablePromotions().stream().map(this::toOption).toList(), hints,
				cart.voucher() == null ? null : VoucherValidator.applied(cart.voucher(), cart.voucherEvaluation()),
				toOption(cart.betterPromotion()));
	}

	BillDto toBill(Bill bill, PricedCart cart, int pointsEarned) {
		Employee employee = bill.getEmployee();
		Store store = bill.getStore();
		List<BillLineDto> lines = bill.getDetails().stream().map(BillMapper::toLine).toList();
		double change = bill.getPaymentMethod() == com.omegabook.common.enums.PaymentMethod.CASH
				? Math.max(0, bill.getMoneyGiven() - bill.getTotalDue())
				: 0;
		return new BillDto(bill.getOrderId(), bill.getOrderAt(), employee.getEmployeeId(), employee.getName(),
				store == null ? null : store.getName(), store == null ? null : store.getAddress(),
				catalogMapper.toDto(bill.getCustomer()), lines, bill.getSubTotal(), toOption(cart.appliedPromotion()),
				cart.orderDiscount(), bill.getTotalDue(), bill.getPaymentMethod(), bill.getMoneyGiven(), change,
				pointsEarned, BillMapper.voucherCode(bill), bill.getVoucherDiscount(),
				store == null ? null : store.getPhoneNumber());
	}

	DraftSummaryDto toSummary(Bill draft) {
		return new DraftSummaryDto(draft.getOrderId(), draft.getOrderAt(), draft.getCustomer().getCustomerId(),
				draft.getCustomer().getName(), draft.getEmployee().getEmployeeId(), draft.getEmployee().getName(),
				draft.getDetails().size());
	}

	DraftDto toDraft(Bill draft) {
		List<DraftLineDto> lines = draft.getDetails().stream()
				.map(d -> new DraftLineDto(d.getProductId(), d.getProduct().getName(), d.getQuantity())).toList();
		return new DraftDto(draft.getOrderId(), draft.getOrderAt(), catalogMapper.toDto(draft.getCustomer()),
				draft.getEmployee().getEmployeeId(), draft.getEmployee().getName(), lines,
				VoucherCodes.format(draft.getDraftVoucherCode()));
	}

	private PromotionOption toOption(PricingCalculator.Choice<Promotion> choice) {
		return choice == null ? null : new PromotionOption(catalogMapper.toDto(choice.promotion()), choice.amount());
	}
}
