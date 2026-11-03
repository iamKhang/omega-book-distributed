package com.omegabook.common.dto.pettycash;

/**
 * Tổng các phiếu theo bộ lọc của danh sách (phiếu đã huỷ không tính vào tiền).
 *
 * @param outTotal     tổng tiền phiếu chi có hiệu lực
 * @param inTotal      tổng tiền phiếu thu có hiệu lực
 * @param voidedCount  số phiếu đã huỷ
 */
public record PettyCashSummaryDto(int outCount, long outTotal, int inCount, long inTotal, int voidedCount) {
}
