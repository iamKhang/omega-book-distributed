package com.omegabook.server.catalog.imports;

import java.util.List;

/**
 * Nơi nhận ảnh của sản phẩm vừa thêm từ file Excel.
 * <p>
 * Được gọi trong CÙNG transaction thêm sản phẩm (ngay sau khi sản phẩm và dòng tồn đã được ghi, trước khi commit), nên:
 * <ul>
 * <li>lỗi ném ra ở đây làm cả dòng không được thêm (dòng chuyển sang "Lỗi khi ghi", các dòng khác vẫn chạy);</li>
 * <li>transaction có thể được chạy lại (trùng mã sản phẩm khi hai máy thêm cùng lúc), nên phải chạy lại được và phải
 *     dọn file đã ghi khi transaction rollback.</li>
 * </ul>
 * Cài đặt: {@link ProductImageImportSink} (dịch vụ ảnh sản phẩm: ghi file tạm rồi đổi tên nguyên tử vào
 * {@code {omega.storage.dir}/products/{mã}/}, dòng ProductImage với {@code position} 0 = ảnh chính và
 * {@code createdBy}, xoá file nếu transaction rollback).
 */
public interface ImportedImageSink {

	/**
	 * @param productId     sản phẩm vừa thêm
	 * @param imagesInOrder ảnh theo thứ tự, {@code position} 0, 1, 2...; danh sách rỗng nếu dòng không có ảnh
	 * @param employeeId    người nhập (ghi vào ProductImage.createdBy)
	 */
	void attach(String productId, List<StagedImage> imagesInOrder, String employeeId);
}
