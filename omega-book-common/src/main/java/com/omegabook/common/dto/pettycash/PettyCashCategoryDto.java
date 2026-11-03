package com.omegabook.common.dto.pettycash;

import com.omegabook.common.enums.PettyCashCategory;
import com.omegabook.common.enums.PettyCashKind;

/** Khoản mục và loại phiếu dùng nó, kèm tên hiển thị. */
public record PettyCashCategoryDto(PettyCashCategory category, PettyCashKind kind, String label) {
}
