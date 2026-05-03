package com.omegabook.common.dto.catalog;

/**
 * Nhà cung cấp.
 *
 * @param defaultDiscount chiết khấu mặc định (%) trên giá bìa khi đặt sách
 * @param paymentTermDays số ngày được nợ kể từ ngày nhận hàng
 */
public record SupplierDto(String supplierId, String name, String address, String phone, String email,
		String taxCode, double defaultDiscount, int paymentTermDays) {
}
