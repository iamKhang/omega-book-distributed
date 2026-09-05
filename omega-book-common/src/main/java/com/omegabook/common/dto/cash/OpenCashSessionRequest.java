package com.omegabook.common.dto.cash;

import java.util.List;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Mở ca tại một quầy: đếm tiền đầu ca theo mệnh giá.
 *
 * @param registerId quầy mở ca (bắt buộc với máy quầy JavaFX, Swing). Bản web để trống: máy chủ dùng quầy của máy đã
 *                   đăng kí ({@code DEVICE_NOT_REGISTERED} nếu chưa đăng kí); có gửi thì phải đúng quầy đó
 * @param note ghi chú khi tiền đầu ca khác số ca trước để lại
 */
public record OpenCashSessionRequest(String registerId,
		@NotNull(message = "Vui lòng nhập số tiền đầu ca") List<@Valid CashCountLine> counts,
		@Size(max = 500, message = "Ghi chú tối đa 500 kí tự") String note) {

	public OpenCashSessionRequest {
		counts = counts == null ? null : List.copyOf(counts);
	}
}
