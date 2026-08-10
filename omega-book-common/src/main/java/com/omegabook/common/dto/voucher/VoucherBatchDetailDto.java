package com.omegabook.common.dto.voucher;

import java.time.LocalDateTime;
import java.util.List;

import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.VoucherBatchStatus;

/**
 * Đợt phát hành voucher đầy đủ.
 *
 * @param stores     cửa hàng áp dụng; rỗng khi {@code allStores}
 * @param terms      điều kiện dùng mã viết thành câu (mức giảm, đơn tối thiểu, đối tượng, hạn dùng, cửa hàng, ...), để
 *                   hiển thị và in lên phiếu; dòng cuối luôn là "Không quy đổi thành tiền mặt..."
 * @param warnings   cảnh báo (không chặn) khi đợt chưa dừng: giảm sâu quá 50%, cộng dồn khuyến mãi
 * @param manageable người xem có quyền quản lí voucher ở mọi cửa hàng của đợt (sửa, phát hành, huỷ, dừng...)
 * @param exportable người xem có quyền xem toàn bộ mã ở mọi cửa hàng của đợt (mã không bị che, xuất, in phiếu)
 */
public record VoucherBatchDetailDto(VoucherBatchDto batch, String description, VoucherBatchStatus status,
		boolean allStores, List<StoreDto> stores, VoucherCodeCounts counts, List<String> terms,
		LocalDateTime createdAt, String createdById, String createdByName, LocalDateTime stoppedAt,
		String stoppedByName, String stopReason, List<VoucherWarningDto> warnings, boolean manageable,
		boolean exportable) {
}
