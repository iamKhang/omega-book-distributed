package com.omegabook.common.dto.report;

import com.omegabook.common.enums.VoucherBatchStatus;

/**
 * Số liệu một đợt voucher trong kỳ.
 *
 * @param status         trạng thái hiện tại của đợt
 * @param created        số mã tạo (sinh, nhập) trong kỳ
 * @param issued         số mã phát hành trong kỳ
 * @param used           số lần dùng mã trên hoá đơn thanh toán trong kỳ (không tính lần dùng đã khôi phục)
 * @param expiredUnused  số mã đã phát hành, hết hạn trong kỳ mà chưa dùng
 * @param cancelled      số mã huỷ trong kỳ
 * @param billCount      số hoá đơn dùng mã của đợt (bằng {@code used})
 * @param discountAmount tổng tiền voucher đã giảm
 * @param salesAmount    doanh số (gồm VAT, sau mọi khoản giảm) của các hoá đơn đó
 */
public record VoucherReportRow(String batchId, String name, VoucherBatchStatus status, int created, int issued,
		int used, int expiredUnused, int cancelled, int billCount, double discountAmount, double salesAmount) {

	/** Tỉ lệ dùng (%): số lần dùng trên số mã phát hành trong kỳ; {@code null} khi kỳ không phát hành mã nào. */
	public Double useRate() {
		return issued == 0 ? null : used * 100.0 / issued;
	}

	/** Giá trị trung bình một hoá đơn dùng mã của đợt. */
	public double averageBill() {
		return billCount == 0 ? 0 : salesAmount / billCount;
	}
}
