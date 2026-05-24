package com.omegabook.client.api;

import java.time.LocalDate;

/**
 * Bộ lọc danh sách chứng từ kho (đơn đặt hàng, phiếu nhập, trả hàng, chuyển kho, kiểm kê, xuất huỷ); trường
 * {@code null} hoặc rỗng là không lọc. Server bỏ qua các trường không áp dụng cho loại chứng từ.
 *
 * @param search     mã chứng từ (bắt đầu bằng), với đơn đặt hàng thêm tên nhà cung cấp
 * @param status     trạng thái (enum của loại chứng từ)
 * @param supplierId nhà cung cấp
 * @param storeId    cửa hàng; nhân viên bán hàng luôn chỉ thấy cửa hàng mình
 */
public record DocumentQuery(String search, Enum<?> status, String supplierId, String storeId, LocalDate from,
		LocalDate to) {

	public static final DocumentQuery ALL = new DocumentQuery(null, null, null, null, null, null);

	public static DocumentQuery status(Enum<?> status) {
		return new DocumentQuery(null, status, null, null, null, null);
	}

	String appendTo(String path, int page, int size) {
		return new QueryString().add("q", search).add("status", status).add("supplierId", supplierId)
				.add("storeId", storeId).add("from", from).add("to", to).add("page", page).add("size", size)
				.appendTo(path);
	}
}
