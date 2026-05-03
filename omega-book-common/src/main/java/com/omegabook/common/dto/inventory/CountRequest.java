package com.omegabook.common.dto.inventory;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import java.util.List;

/** Ghi số đếm cho một số dòng của phiếu kiểm kê. */
public record CountRequest(@NotEmpty(message = "Chưa nhập số đếm") List<@Valid CountLine> lines) {
}
