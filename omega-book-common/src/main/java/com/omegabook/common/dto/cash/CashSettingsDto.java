package com.omegabook.common.dto.cash;

/**
 * Cài đặt quỹ tiền mặt của một cửa hàng.
 *
 * @param openingFloat      tiền lẻ để lại trong két cho ca sau
 * @param varianceTolerance chênh lệch (thừa hoặc thiếu) vượt số này thì cần quản lý xác nhận
 */
public record CashSettingsDto(String storeId, String storeName, double openingFloat, double varianceTolerance) {
}
