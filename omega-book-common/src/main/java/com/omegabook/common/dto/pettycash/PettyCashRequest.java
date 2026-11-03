package com.omegabook.common.dto.pettycash;

import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

/**
 * Lập phiếu thu / phiếu chi trong ca đang mở của quầy.
 *
 * @param amount       số tiền (đồng, số nguyên dương)
 * @param counterparty người nhận tiền (phiếu chi) hoặc người nộp tiền (phiếu thu), không bắt buộc
 * @param reference    số chứng từ kèm theo (hoá đơn mua hàng, biên nhận...), không bắt buộc
 * @param registerId   quầy (chỉ máy quầy JavaFX, Swing gửi; bản web lấy quầy theo máy, gửi kèm thì phải đúng quầy đó)
 * @param approver     quản lí duyệt tại quầy (mã, mật khẩu) khi phiếu chi vượt hạn mức và người lập không có quyền
 *                     duyệt; bỏ trống nếu không cần
 */
public record PettyCashRequest(@NotNull(message = "Vui lòng chọn loại phiếu") PettyCashKind kind,
		@NotNull(message = "Vui lòng chọn khoản mục") PettyCashCategory category,
		@NotNull(message = "Vui lòng nhập số tiền") @Positive(message = "Số tiền phải lớn hơn 0") @Max(value = 1_000_000_000, message = "Số tiền tối đa 1.000.000.000 đ") Long amount,
		@NotBlank(message = "Vui lòng nhập lí do") @Size(max = 500, message = "Lí do tối đa 500 kí tự") String reason,
		@Size(max = 150, message = "Tên người nhận / nộp tối đa 150 kí tự") String counterparty,
		@Size(max = 100, message = "Số chứng từ kèm theo tối đa 100 kí tự") String reference, String registerId,
		@Valid Confirmation approver) {
}
