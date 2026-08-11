package com.omegabook.server.catalog.imports;

import java.nio.file.Path;

/**
 * Một ảnh đã kiểm tra (đúng quy tắc ảnh sản phẩm V10, đã thu nhỏ nếu cần) của dòng nhập, nằm trong thư mục tạm
 * {@code {omega.storage.dir}/imports/{mã lần nhập}/}, chờ gắn vào sản phẩm khi ghi.
 *
 * @param path        file ảnh (tuyệt đối, server sinh tên); file vẫn còn sau khi gắn (để dựng file lỗi), bên nhận phải
 *                    sao chép chứ không chuyển đi
 * @param contentType {@code image/jpeg}, {@code image/png} hoặc {@code image/gif} (theo nội dung file)
 * @param sizeBytes   dung lượng file
 * @param width       chiều rộng (pixel)
 * @param height      chiều cao (pixel)
 * @param position    vị trí trong sản phẩm: 0 là ảnh chính, rồi 1, 2... liên tục (ảnh bên trái trước)
 */
public record StagedImage(Path path, String contentType, long sizeBytes, int width, int height, int position) {
}
