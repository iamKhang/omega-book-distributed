package com.omegabook.common.dto.report;

import java.util.List;

/**
 * Báo cáo voucher: số liệu từng đợt, so sánh hoá đơn có và không có mã, tiền giảm theo thuế suất. Hoá đơn tính theo
 * ngày thanh toán tại cửa hàng bán (chưa trừ hàng trả), như các báo cáo khác.
 *
 * @param rows                 các đợt có số liệu trong kỳ
 * @param billsWithVoucher     số hoá đơn có dùng mã
 * @param salesWithVoucher     doanh số của các hoá đơn đó (gồm VAT)
 * @param voucherDiscount      tổng tiền voucher đã giảm
 * @param billsWithoutVoucher  số hoá đơn không dùng mã
 * @param salesWithoutVoucher  doanh số của các hoá đơn đó
 * @param discountByVat        tiền voucher đã giảm theo thuế suất
 */
public record VoucherReportDto(ReportHeader header, List<VoucherReportRow> rows, int billsWithVoucher,
		double salesWithVoucher, double voucherDiscount, int billsWithoutVoucher, double salesWithoutVoucher,
		List<VoucherVatLine> discountByVat) {

	/** Giá trị trung bình một hoá đơn có dùng mã. */
	public double averageWithVoucher() {
		return billsWithVoucher == 0 ? 0 : salesWithVoucher / billsWithVoucher;
	}

	/** Giá trị trung bình một hoá đơn không dùng mã. */
	public double averageWithoutVoucher() {
		return billsWithoutVoucher == 0 ? 0 : salesWithoutVoucher / billsWithoutVoucher;
	}
}
