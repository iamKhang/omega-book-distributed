package com.omegabook.fx.screens.purchasing;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.payables.SupplierBalanceDto;
import com.omegabook.common.enums.SupplierPaymentMethod;

/**
 * Quy tắc ghi nhận thanh toán công nợ nhà cung cấp (như {@code SupplierPayable_GUI} của Swing): gợi ý trả phần quá hạn
 * (không có thì trả hết), số tiền lớn hơn 0 và không vượt số còn nợ. Server trừ vào khoản nợ cũ nhất trước và cũng
 * chặn trả vượt ({@code PAYMENT_EXCEEDS_BALANCE}). Không phụ thuộc giao diện.
 */
final class PaymentRules {

	/** Câu giải thích cách trừ nợ, hiện trên hộp thoại thanh toán. */
	static final String OLDEST_FIRST = "Số tiền thanh toán được trừ vào các khoản nợ cũ nhất trước (theo hạn thanh "
			+ "toán của từng lần nhập hàng). Không ghi nhận được số tiền lớn hơn công nợ còn lại.";

	private PaymentRules() {
	}

	/** Số tiền gợi ý: phần quá hạn nếu có, không thì toàn bộ số còn nợ. */
	static double suggested(SupplierBalanceDto balance) {
		return balance.overdueAmount() > 0 ? balance.overdueAmount() : balance.balance();
	}

	/** Lỗi của số tiền, {@code null} nếu hợp lệ. */
	static String amountError(Double amount, double balance) {
		if (amount == null || amount <= 0) {
			return "Số tiền phải lớn hơn 0";
		}
		if (amount > balance + 0.005) {
			return "Số tiền vượt quá công nợ còn lại " + Formats.money(balance);
		}
		return null;
	}

	/** Chuyển khoản mà chưa có mã giao dịch: hỏi lại trước khi ghi. */
	static boolean missingReference(SupplierPaymentMethod method, String reference) {
		return method == SupplierPaymentMethod.BANK_TRANSFER && (reference == null || reference.isBlank());
	}
}
