package com.omegabook.common.dto.cash;

import java.time.LocalDateTime;

/**
 * Quầy thu ngân và ca đang mở của quầy (nếu có).
 *
 * @param openSessionId ca đang mở, {@code null} nếu quầy chưa mở ca
 */
public record RegisterDto(String registerId, String storeId, String storeName, String name, boolean active,
		String openSessionId, String openedById, String openedByName, LocalDateTime openedAt) {
}
