-- =============================================================================
-- V2 - Danh mục (giai đoạn 2)
-- =============================================================================

-- Màu sắc văn phòng phẩm là tiếng Việt nhưng cột cũ là varchar nên mất dấu
-- (ví dụ "Nhiều màu" bị lưu thành "Nhi?u màu"). Mở rộng sang nvarchar không làm
-- mất dữ liệu đang có; các giá trị đã hỏng cần sửa lại bằng tay.
ALTER TABLE Product ALTER COLUMN color nvarchar(255) NULL;

-- Tra cứu khách hàng theo số điện thoại (bán hàng, kiểm tra trùng khi thêm/sửa).
-- Không đặt UNIQUE vì dữ liệu cũ có thể đã có số trùng; server chặn trùng khi ghi.
CREATE INDEX IX_Customer_phoneNumber ON Customer (phoneNumber);
