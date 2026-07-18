package com.omegabook.common.dto.cash;

/**
 * Tiền thu theo phương thức trong một ca (hoặc cộng các ca của một ngày).
 *
 * @param cashExchange tiền mặt khách trả thêm khi đổi hàng
 * @param atmExchange  khách trả thêm khi đổi hàng bằng ATM
 * @param drops        tiền đã nộp giữa ca
 */
public record CashTotalsDto(int billCount, double cashSales, double atmSales, double cashExchange,
		double atmExchange, double drops) {

	public static final CashTotalsDto ZERO = new CashTotalsDto(0, 0, 0, 0, 0, 0);

	/** Tiền mặt thu vào két. */
	public double cashIn() {
		return cashSales + cashExchange;
	}

	/** Thu qua ATM (đối soát với máy POS ngân hàng). */
	public double atmIn() {
		return atmSales + atmExchange;
	}

	public CashTotalsDto plus(CashTotalsDto other) {
		return new CashTotalsDto(billCount + other.billCount, cashSales + other.cashSales, atmSales + other.atmSales,
				cashExchange + other.cashExchange, atmExchange + other.atmExchange, drops + other.drops);
	}
}
