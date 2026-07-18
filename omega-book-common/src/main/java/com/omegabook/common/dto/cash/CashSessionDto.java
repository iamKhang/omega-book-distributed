package com.omegabook.common.dto.cash;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.enums.CashSessionStatus;

/**
 * Chi tiết một ca thu ngân.
 * <p>
 * {@code blind = true}: người xem đang giữ ca và không có quyền xem quỹ, nên các số hệ thống (tiền phải có, tiền thu
 * theo phương thức, tiền đầu ca theo sổ) để {@code null} để việc đếm tiền không bị "chỉnh" cho khớp.
 *
 * @param openingCounted  tiền đếm được lúc mở ca
 * @param openingExpected số ca trước để lại (hoặc tiền lẻ đầu ca của cửa hàng)
 * @param closedOnBehalf  quản lý kết ca thay người mở ca
 * @param expected        tiền phải có khi kết ca
 * @param handedOver      tiền nộp khi kết ca (đếm được trừ tiền để lại)
 * @param explanation     lí do chênh lệch
 */
public record CashSessionDto(String sessionId, String storeId, String storeName, String registerId,
		String registerName, CashSessionStatus status, LocalDate businessDate, boolean blind,
		LocalDateTime openedAt, String openedById, String openedByName, double openingCounted,
		Double openingExpected, String openingNote,
		LocalDateTime closedAt, String closedById, String closedByName, String witnessId, String witnessName,
		boolean closedOnBehalf, Double expected, Double counted, Double variance, Double keptFloat,
		Double handedOver, String closingNote, String explanation, boolean needsReview, String reviewedByName,
		LocalDateTime reviewedAt, String reviewNote, CashTotalsDto totals, List<CashCountLine> openingCounts,
		List<CashCountLine> closingCounts, List<CashDropDto> drops) {
}
