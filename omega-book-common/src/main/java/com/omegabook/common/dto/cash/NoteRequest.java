package com.omegabook.common.dto.cash;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Giải trình chênh lệch của ca, hoặc kết luận khi quản lý xác nhận. */
public record NoteRequest(@NotBlank(message = "Vui lòng nhập nội dung") @Size(max = 500, message = "Nội dung tối đa 500 kí tự") String note) {
}
