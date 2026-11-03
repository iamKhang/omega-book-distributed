package com.omegabook.common.dto.cash;

/**
 * Tiền thu theo phương thức trong một ca (hoặc cộng các ca của một ngày).
 *
 * @param cashExchange tiền mặt khách trả thêm khi đổi hàng
 * @param atmExchange  khách trả thêm khi đổi hàng bằng ATM
 * @param drops        tiền đã nộp giữa ca
 * @param payosSales   hoá đơn thanh toán chuyển khoản qua PayOS (không vào két)
 * @param momoSales    hoá đơn thanh toán ví MoMo (không vào két)
 * @param pettyCashOut phiếu chi có hiệu lực (tiền ra khỏi két ngoài bán hàng, V17; trước V17: 0)
 * @param pettyCashIn  phiếu thu có hiệu lực (tiền vào két ngoài bán hàng, V17; trước V17: 0)
 */
public record CashTotalsDto(int billCount, double cashSales, double atmSales, double cashExchange,
		double atmExchange, double drops, double payosSales, double momoSales, double pettyCashOut,
		double pettyCashIn) {

	public static final CashTotalsDto ZERO = new CashTotalsDto(0, 0, 0, 0, 0, 0, 0, 0, 0, 0);

	public CashTotalsDto(int billCount, double cashSales, double atmSales, double cashExchange, double atmExchange,
			double drops) {
		this(billCount, cashSales, atmSales, cashExchange, atmExchange, drops, 0, 0);
	}

	public CashTotalsDto(int billCount, double cashSales, double atmSales, double cashExchange, double atmExchange,
			double drops, double payosSales, double momoSales) {
		this(billCount, cashSales, atmSales, cashExchange, atmExchange, drops, payosSales, momoSales, 0, 0);
	}

	/** Tiền mặt thu vào két từ bán hàng, đổi hàng. */
	public double cashIn() {
		return cashSales + cashExchange;
	}

	/**
	 * Tiền trong két thay đổi bao nhiêu so với lúc mở ca: tiền mặt bán hàng, đổi hàng − nộp giữa ca − phiếu chi +
	 * phiếu thu. Tiền phải có = tiền đầu ca + số này.
	 */
	public double drawerChange() {
		return cashIn() - drops - pettyCashOut + pettyCashIn;
	}

	/** Thu qua ATM (đối soát với máy POS ngân hàng). */
	public double atmIn() {
		return atmSales + atmExchange;
	}

	/** Thu qua cổng thanh toán điện tử (đối soát trên màn hình Đối soát thanh toán, không qua két, máy POS). */
	public double gatewayIn() {
		return payosSales + momoSales;
	}

	public CashTotalsDto plus(CashTotalsDto other) {
		return new CashTotalsDto(billCount + other.billCount, cashSales + other.cashSales, atmSales + other.atmSales,
				cashExchange + other.cashExchange, atmExchange + other.atmExchange, drops + other.drops,
				payosSales + other.payosSales, momoSales + other.momoSales, pettyCashOut + other.pettyCashOut,
				pettyCashIn + other.pettyCashIn);
	}
}
