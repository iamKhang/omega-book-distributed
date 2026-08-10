package com.omegabook.common.dto.voucher;

import java.util.List;

/**
 * Kết quả sinh, nhập, phát hành, huỷ mã.
 *
 * @param affected số mã đã sinh, nhập, phát hành hoặc huỷ
 * @param skipped  số mã trong lựa chọn bị bỏ qua vì không ở trạng thái phù hợp
 * @param counts   số mã của đợt sau thao tác
 * @param codes    các mã vừa phát hành (tối đa {@value #MAX_CODES} mã đầu, theo thứ tự tạo); mã đầy đủ khi phát hành
 *                 cho một khách hoặc người gọi có quyền xem toàn bộ mã, còn lại bị che. Rỗng với sinh, nhập, huỷ
 */
public record VoucherCodesResult(int affected, int skipped, VoucherCodeCounts counts, List<VoucherCodeDto> codes) {

	public static final int MAX_CODES = 1000;
}
