package com.omegabook.common.dto.voucher;

/**
 * Số mã của một đợt theo trạng thái (tại thời điểm xem).
 *
 * @param total     tổng số mã
 * @param unissued  chưa phát hành
 * @param issued    đã phát hành, còn hạn, chưa dùng
 * @param used      đã dùng
 * @param expired   đã phát hành, quá hạn mà chưa dùng
 * @param cancelled đã huỷ
 */
public record VoucherCodeCounts(int total, int unissued, int issued, int used, int expired, int cancelled) {

	public static final VoucherCodeCounts EMPTY = new VoucherCodeCounts(0, 0, 0, 0, 0, 0);
}
