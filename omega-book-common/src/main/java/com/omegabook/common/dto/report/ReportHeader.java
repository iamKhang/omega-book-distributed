package com.omegabook.common.dto.report;

import java.time.LocalDate;

/**
 * Phạm vi của một báo cáo, server trả về cùng số liệu.
 *
 * @param storeId       cửa hàng được chọn; {@code null} = mọi cửa hàng người xem được xem
 * @param storeName     tên cửa hàng được chọn, hoặc "Toàn chuỗi", "Các cửa hàng được xem"
 * @param allStores     người xem có quyền ở mọi cửa hàng và không chọn cửa hàng: số liệu gồm cả hoá đơn cũ không rõ
 *                      cửa hàng
 * @param from          ngày đầu kỳ
 * @param to            ngày cuối kỳ như người dùng chọn
 * @param effectiveTo   ngày cuối có số liệu: {@code to} hoặc hôm nay nếu kỳ chưa hết
 * @param compareFrom   ngày đầu kỳ so sánh ({@code null} khi không so sánh)
 * @param compareTo     ngày cuối kỳ so sánh
 * @param profitVisible người xem có quyền xem giá vốn, lợi nhuận ở mọi cửa hàng trong phạm vi; nếu không, các trường
 *                      giá vốn, lợi nhuận là {@code null}
 */
public record ReportHeader(String storeId, String storeName, boolean allStores, LocalDate from, LocalDate to,
		LocalDate effectiveTo, LocalDate compareFrom, LocalDate compareTo, boolean profitVisible) {
}
