package com.omegabook.server.payables;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.enums.SupplierPaymentMethod;
import com.omegabook.server.domain.Supplier;
import com.omegabook.server.domain.SupplierTransaction;

class PayableBalanceTest {

	private static final LocalDate TODAY = LocalDate.of(2026, 12, 14);
	private static final LocalDateTime NOW = TODAY.atStartOfDay();
	private static final Supplier SUPPLIER = new Supplier("NCC0001");

	private static SupplierTransaction purchase(double amount, LocalDate due) {
		return SupplierTransaction.purchase(SUPPLIER, "PNK", amount, due, null, NOW);
	}

	private static SupplierTransaction payment(double amount) {
		return SupplierTransaction.payment(SUPPLIER, "PCN", amount, SupplierPaymentMethod.CASH, null, null, null, NOW);
	}

	private static SupplierBalanceDto balance(SupplierTransaction... ledger) {
		return PayableService.balance(SUPPLIER, List.of(ledger), TODAY);
	}

	@Test
	void paymentsSettleTheOldestDebtFirst() {
		SupplierBalanceDto partly = balance(purchase(100, TODAY.minusDays(10)), purchase(50, TODAY.plusDays(5)),
				payment(30));
		assertThat(partly.balance()).isEqualTo(120);
		assertThat(partly.overdueAmount()).isEqualTo(70);
		assertThat(partly.nextDueDate()).isEqualTo(TODAY.plusDays(5));

		SupplierBalanceDto settled = balance(purchase(100, TODAY.minusDays(10)), purchase(50, TODAY.plusDays(5)),
				payment(120));
		assertThat(settled.balance()).isEqualTo(30);
		assertThat(settled.overdueAmount()).isZero();
	}

	@Test
	void dueTodayIsNotOverdueAndCreditCarriesToLaterPurchases() {
		assertThat(balance(purchase(100, TODAY)).overdueAmount()).isZero();

		SupplierBalanceDto credit = balance(
				SupplierTransaction.supplierReturn(SUPPLIER, "PTN", 40, null, NOW), purchase(100, TODAY.minusDays(1)));
		assertThat(credit.balance()).isEqualTo(60);
		assertThat(credit.overdueAmount()).isEqualTo(60);

		SupplierBalanceDto empty = balance();
		assertThat(empty.balance()).isZero();
		assertThat(empty.nextDueDate()).isNull();
	}
}
