-- =============================================================================
-- V9 - Tìm kiếm không phân biệt hoa thường và dấu tiếng Việt (PostgreSQL)
-- =============================================================================
-- Ô tìm kiếm so sánh omega_fold(cột) LIKE omega_fold('%mẫu%') ESCAPE '\' (hàm omega_fold tạo ở V1): "sach" tìm
-- được "Sách", "dang" tìm được "Đặng". Mẫu bắt đầu bằng % không dùng được chỉ mục B-tree, nên dùng chỉ mục GIN
-- trigram (pg_trgm) trên ĐÚNG biểu thức mà câu truy vấn viết; viết khác biểu thức (ví dụ lower(name)) thì
-- PostgreSQL quét cả bảng. GIN trigram dùng được cả khi mẫu là tham số (?) của câu lệnh đã chuẩn bị.
--
-- Chỉ đánh chỉ mục bảng lớn dần theo thời gian: sản phẩm, khách hàng. Bảng nhỏ (nhà cung cấp, thương hiệu,
-- nhân viên, khuyến mãi) quét tuần tự vẫn nhanh.
-- Ô tìm khách hàng ghép ba điều kiện bằng OR (mã bắt đầu bằng, số điện thoại bắt đầu bằng, tên chứa); PostgreSQL
-- chỉ dùng chỉ mục cho OR khi MỌI vế đều có chỉ mục, nên mã và số điện thoại cũng có chỉ mục trigram
-- (LIKE 'mẫu%' cũng dùng được trigram). Tương tự mã sản phẩm (tìm theo mã hoặc tên ở màn hình tồn kho).
-- =============================================================================

-- pg_trgm là tiện ích "trusted": chủ CSDL tự tạo được, không cần superuser.
CREATE EXTENSION IF NOT EXISTS pg_trgm;

-- Sản phẩm: tên, nhà xuất bản (chứa), mã (bắt đầu bằng, so trên upper(productID)).
CREATE INDEX IX_Product_name_trgm ON Product USING gin (omega_fold(name) gin_trgm_ops);
CREATE INDEX IX_Product_publisher_trgm ON Product USING gin (omega_fold(publisher) gin_trgm_ops);
CREATE INDEX IX_Product_productID_trgm ON Product USING gin (upper(productID) gin_trgm_ops);

-- Khách hàng: tên (chứa), mã (bắt đầu bằng, so trên upper(customerID)), số điện thoại (bắt đầu bằng).
CREATE INDEX IX_Customer_name_trgm ON Customer USING gin (omega_fold(name) gin_trgm_ops);
CREATE INDEX IX_Customer_customerID_trgm ON Customer USING gin (upper(customerID) gin_trgm_ops);
CREATE INDEX IX_Customer_phoneNumber_trgm ON Customer USING gin (phoneNumber gin_trgm_ops);
