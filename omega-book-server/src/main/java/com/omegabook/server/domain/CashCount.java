package com.omegabook.server.domain;

import java.util.Collection;
import java.util.List;

import com.omegabook.common.dto.cash.CashCountLine;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

/** Số tờ một mệnh giá khi đếm két (giá trị nhúng trong ca thu ngân, phiếu nộp tiền). */
@Embeddable
public class CashCount {

	@Column(name = "denomination", nullable = false)
	private int denomination;

	@Column(name = "quantity", nullable = false)
	private int quantity;

	protected CashCount() {
	}

	public CashCount(int denomination, int quantity) {
		this.denomination = denomination;
		this.quantity = quantity;
	}

	public static List<CashCount> of(Collection<CashCountLine> lines) {
		return lines.stream().filter(line -> line.quantity() > 0)
				.map(line -> new CashCount(line.denomination(), line.quantity())).toList();
	}

	public static double total(Collection<CashCount> counts) {
		return counts.stream().mapToDouble(CashCount::amount).sum();
	}

	public int getDenomination() {
		return denomination;
	}

	public int getQuantity() {
		return quantity;
	}

	public double amount() {
		return (double) denomination * quantity;
	}

	public CashCountLine toLine() {
		return new CashCountLine(denomination, quantity);
	}
}
