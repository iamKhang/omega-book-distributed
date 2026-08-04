-- =============================================================================
-- V2 - Danh mục (giai đoạn 2)
-- =============================================================================

-- Màu sắc văn phòng phẩm là tiếng Việt. Trên SQL Server cột cũ là varchar nên mất dấu (ví dụ "Nhiều màu" bị
-- lưu thành "Nhi?u màu") và V2 đổi sang nvarchar(255). Trên PostgreSQL varchar lưu UTF-8 nên
-- Product.color đã là varchar(255) đúng từ V1, không cần đổi.

-- Tra cứu khách hàng theo số điện thoại (bán hàng, kiểm tra trùng khi thêm/sửa).
-- Không đặt UNIQUE vì dữ liệu cũ có thể đã có số trùng; server chặn trùng khi ghi.
CREATE INDEX IX_Customer_phoneNumber ON Customer (phoneNumber);
