package com.omegabook.common.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

/** Cửa hàng nhận kiểm đếm và xác nhận phiếu chuyển kho. */
public record ReceiveTransferRequest(@Size(max = 1000, message = "Ghi chú tối đa 1000 kí tự") String note,
		@NotEmpty(message = "Chưa nhập số thực nhận") List<@Valid ReceiveLineRequest> lines) {
}
