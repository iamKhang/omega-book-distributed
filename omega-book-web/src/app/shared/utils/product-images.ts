/**
 * Địa chỉ nội dung ảnh sản phẩm, đặt thẳng vào `<img src>` (cùng nguồn, trình duyệt tự gửi cookie
 * phiên; máy chủ nhận cookie không kèm header của bản web riêng cho hai địa chỉ này).
 *
 * Không tải bằng HttpClient: khi máy chủ lưu ảnh trên S3 (OMEGA_STORAGE_TYPE=s3), các địa chỉ này
 * trả 302 tới địa chỉ có chữ ký trên tên miền S3. Thẻ `<img>` theo chuyển hướng sang nguồn khác mà
 * không cần CORS (chỉ cần CSP img-src cho phép tên miền S3), còn fetch / XMLHttpRequest thì không.
 *
 * @param imageId mã ảnh (nội dung một mã ảnh không bao giờ đổi, trình duyệt cache được); bỏ trống
 *   thì là ảnh chính hiện tại của sản phẩm
 */
export function productImageUrl(productId: string, imageId?: string | null): string {
  const product = `/api/products/${encodeURIComponent(productId)}`;
  return imageId ? `${product}/images/${encodeURIComponent(imageId)}` : `${product}/image`;
}
