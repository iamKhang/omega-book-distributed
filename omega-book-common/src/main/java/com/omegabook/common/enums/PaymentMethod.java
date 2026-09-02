package com.omegabook.common.enums;

/**
 * Phương thức thanh toán. CSDL cũ lưu Bill.payment: false = tiền mặt, true = ATM; từ V15 cột {@code Bill.paymentMethod}
 * ghi tên hằng, còn {@code Bill.payment} nghĩa là "không phải tiền mặt".
 * <p>
 * {@link #PAYOS}, {@link #MOMO} là thanh toán qua cổng (khách quét mã QR, server nhận xác nhận từ cổng); không bao giờ
 * vào két, không tính vào tiền phải có của ca.
 */
public enum PaymentMethod {
	CASH("Tiền mặt"),
	ATM("ATM"),
	/** Chuyển khoản VietQR qua payOS. */
	PAYOS("Chuyển khoản (PayOS)"),
	/** Ví MoMo. */
	MOMO("Ví MoMo");

	private final String displayName;

	PaymentMethod(String displayName) {
		this.displayName = displayName;
	}

	public String displayName() {
		return displayName;
	}

	/** Tiền mặt vào két. */
	public boolean isCash() {
		return this == CASH;
	}

	/** Thanh toán qua cổng thanh toán (mã QR), {@code null} nếu không phải. */
	public PaymentProvider provider() {
		return switch (this) {
		case PAYOS -> PaymentProvider.PAYOS;
		case MOMO -> PaymentProvider.MOMO;
		default -> null;
		};
	}

	/** Thanh toán qua cổng: thu ngân không nhập tiền, chờ cổng xác nhận. */
	public boolean viaGateway() {
		return provider() != null;
	}
}
