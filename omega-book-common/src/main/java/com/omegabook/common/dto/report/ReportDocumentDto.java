package com.omegabook.common.dto.report;

import java.time.LocalDateTime;

import com.omegabook.common.enums.PaymentMethod;

/**
 * Một chứng từ tạo nên số liệu thống kê.
 *
 * @param returnOrder    {@code true}: đơn đổi trả (số tiền là hàng giao khi đổi trừ hàng trả, thường âm)
 * @param documentId     mã hoá đơn hoặc mã đơn đổi trả
 * @param at             giờ thanh toán, hoặc giờ duyệt đơn đổi trả
 * @param employeeName   người bán, hoặc người lập đơn đổi trả
 * @param atm            hoá đơn không trả tiền mặt (ATM, PayOS, MoMo; {@code null} với đơn đổi trả). Giữ cho máy quầy cũ;
 *                       xem {@code paymentMethod}
 * @param netSalesAmount ảnh hưởng tới doanh số thuần (gồm VAT)
 * @param netRevenue     ảnh hưởng tới doanh thu thuần (chưa VAT)
 * @param grossProfit    lợi nhuận gộp ({@code null} khi không có quyền hoặc chứng từ có dòng chưa có giá vốn)
 * @param paymentMethod  hình thức thanh toán của hoá đơn ({@code null} với đơn đổi trả)
 */
public record ReportDocumentDto(boolean returnOrder, String documentId, LocalDateTime at, String storeName,
		String employeeName, String customerName, Boolean atm, double netSalesAmount, double netRevenue,
		Double grossProfit, PaymentMethod paymentMethod) {

	public ReportDocumentDto(boolean returnOrder, String documentId, LocalDateTime at, String storeName,
			String employeeName, String customerName, Boolean atm, double netSalesAmount, double netRevenue,
			Double grossProfit) {
		this(returnOrder, documentId, at, storeName, employeeName, customerName, atm, netSalesAmount, netRevenue,
				grossProfit, atm == null ? null : atm ? PaymentMethod.ATM : PaymentMethod.CASH);
	}
}
