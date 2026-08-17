package com.omegabook.fx.view;

/**
 * Khung cho màn hình chứng từ (đơn đặt hàng, phiếu nhập, phiếu chuyển, kiểm kê...): danh sách và chi tiết cùng một
 * kiểu DTO; chi tiết được tải lại theo mã (đủ các dòng hàng). Thay {@code DocumentScreen} của Swing.
 * <p>
 * Chi tiết thường gồm {@link DetailGrid} (thông tin chung) và một bảng dòng hàng chỉ đọc dựng bằng {@link Columns},
 * hoặc {@link LineEditor} khi sửa được.
 */
public abstract class DocumentView<T> extends ListDetailView<T, T> {

	/** Tải lại một chứng từ (đủ các dòng hàng) từ server. <b>Chạy trên luồng nền.</b> */
	protected abstract T load(String id) throws Exception;

	@Override
	protected final T load(T item) throws Exception {
		return load(idOf(item));
	}

	@Override
	protected final String detailId(T document) {
		return idOf(document);
	}
}
