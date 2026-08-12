package com.omegabook.server.report;

import java.util.HashSet;
import java.util.Set;

import com.omegabook.common.dto.report.SalesFigures;
import com.omegabook.server.report.ReportFacts.BillFact;
import com.omegabook.server.report.ReportFacts.ReturnFact;
import com.omegabook.server.report.ReportFacts.ReturnLine;
import com.omegabook.server.report.ReportFacts.SaleLine;

/** Cộng dồn chứng từ thành {@link SalesFigures}. */
final class FiguresBuilder {

	private final boolean profitVisible;
	private final Set<String> bills = new HashSet<>();
	private final Set<String> returns = new HashSet<>();
	private int quantitySold;
	private int quantityReturned;
	private int quantityExchanged;
	private double grossAmount;
	private double productDiscount;
	private double orderDiscount;
	private double voucherDiscount;
	private double salesAmount;
	private double returnAmount;
	private double exchangeAmount;
	private double vat;
	private double costedRevenue;
	private double cost;

	FiguresBuilder(boolean profitVisible) {
		this.profitVisible = profitVisible;
	}

	FiguresBuilder addBill(BillFact bill) {
		bills.add(bill.orderId());
		bill.lines().forEach(this::addSaleLine);
		return this;
	}

	FiguresBuilder addReturn(ReturnFact returnFact) {
		returns.add(returnFact.returnOrderId());
		returnFact.lines().forEach(this::addReturnLine);
		return this;
	}

	private void addSaleLine(SaleLine line) {
		quantitySold += line.quantity();
		grossAmount += line.grossAmount();
		productDiscount += line.productDiscount();
		orderDiscount += line.orderDiscount();
		voucherDiscount += line.voucherDiscount();
		salesAmount += line.net();
		double lineVat = line.vat();
		vat += lineVat;
		if (line.cost() != null) {
			costedRevenue += line.net() - lineVat;
			cost += line.cost();
		}
	}

	private void addReturnLine(ReturnLine line) {
		if (line.exchange()) {
			quantityExchanged += line.quantity();
			exchangeAmount += line.amount();
		} else {
			quantityReturned += line.quantity();
			returnAmount += line.amount();
		}
		double lineVat = line.vat();
		vat += line.sign() * lineVat;
		if (line.cost() != null) {
			costedRevenue += line.sign() * (line.amount() - lineVat);
			cost += line.sign() * line.cost();
		}
	}

	SalesFigures build() {
		double netSalesAmount = salesAmount - returnAmount + exchangeAmount;
		double netRevenue = netSalesAmount - vat;
		return new SalesFigures(bills.size(), quantitySold, returns.size(), quantityReturned, quantityExchanged,
				grossAmount, productDiscount, orderDiscount, salesAmount, returnAmount, exchangeAmount, netSalesAmount,
				vat, netRevenue, profitVisible ? costedRevenue : null,
				profitVisible ? netRevenue - costedRevenue : null, profitVisible ? cost : null,
				profitVisible ? costedRevenue - cost : null, voucherDiscount);
	}
}
