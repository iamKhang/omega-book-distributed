package com.omegabook.client.swing;

/**
 * Khung chung cho các màn hình chứng từ kho (đơn đặt hàng, phiếu nhập, phiếu chuyển, kiểm kê...): danh sách và
 * chi tiết dùng cùng một kiểu DTO.
 * <p>
 * Lớp con khai báo cột, cách tải dữ liệu và các nút, rồi gọi {@link #build()} ở cuối constructor.
 */
public abstract class DocumentScreen<T> extends ListDetailScreen<T, T> {

	private static final long serialVersionUID = 1L;

	@Override
	protected final String detailId(T document) {
		return idOf(document);
	}
}
