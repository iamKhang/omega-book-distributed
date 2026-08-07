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
-- Cuối file: chỉ mục text_pattern_ops cho việc sinh mã kế tiếp (tìm mã lớn nhất theo tiền tố).
-- =============================================================================

-- pg_trgm là tiện ích "trusted": chủ CSDL tự tạo được, không cần superuser. Đặt ở schema public (như unaccent ở V1)
-- và ghi rõ public.gin_trgm_ops để không phụ thuộc search_path; nếu tiện ích đã có sẵn ở schema khác thì dừng rõ ràng.
CREATE EXTENSION IF NOT EXISTS pg_trgm SCHEMA public;
DO $$
DECLARE
	ext_schema text := (SELECT extnamespace::regnamespace::text FROM pg_extension WHERE extname = 'pg_trgm');
BEGIN
	IF ext_schema IS DISTINCT FROM 'public' THEN
		RAISE EXCEPTION 'Tiện ích pg_trgm đang nằm ở schema "%", cần nằm ở schema public. Chủ CSDL chạy DROP EXTENSION pg_trgm; (hoặc superuser chạy ALTER EXTENSION pg_trgm SET SCHEMA public;) rồi chạy lại.', ext_schema;
	END IF;
END $$;

-- Sản phẩm: tên, nhà xuất bản (chứa), mã (bắt đầu bằng, so trên upper(productID)).
CREATE INDEX IX_Product_name_trgm ON Product USING gin (omega_fold(name) public.gin_trgm_ops);
CREATE INDEX IX_Product_publisher_trgm ON Product USING gin (omega_fold(publisher) public.gin_trgm_ops);
CREATE INDEX IX_Product_productID_trgm ON Product USING gin (upper(productID) public.gin_trgm_ops);

-- Khách hàng: tên (chứa), mã (bắt đầu bằng, so trên upper(customerID)), số điện thoại (bắt đầu bằng).
CREATE INDEX IX_Customer_name_trgm ON Customer USING gin (omega_fold(name) public.gin_trgm_ops);
CREATE INDEX IX_Customer_customerID_trgm ON Customer USING gin (upper(customerID) public.gin_trgm_ops);
CREATE INDEX IX_Customer_phoneNumber_trgm ON Customer USING gin (phoneNumber public.gin_trgm_ops);

-- Sinh mã kế tiếp (hoá đơn, đơn đổi trả, ca, khách hàng, sản phẩm, chứng từ kho/quỹ/khuyến mãi): tìm mã lớn nhất có
-- tiền tố (ví dụ HD15122026). Với collation ICU/libc, B-tree của khoá chính không phục vụ được LIKE 'tiền tố%'
-- (PostgreSQL quét ngược cả khoá chính, chậm dần theo số dòng). Code so khoảng theo byte (~>=~, ~<~, ORDER BY USING ~>~,
-- xem IdPrefixes) trên các chỉ mục text_pattern_ops sau, chỉ đọc một nhánh chỉ mục kể cả khi tiền tố là tham số.
-- Bảng danh mục nhỏ (nhân viên, vai trò, thương hiệu, nhà cung cấp) không cần.
CREATE INDEX IX_Bill_orderID_pattern ON Bill (orderID text_pattern_ops);
CREATE INDEX IX_ReturnOrder_returnOrderID_pattern ON ReturnOrder (returnOrderID text_pattern_ops);
CREATE INDEX IX_Shift_shiftID_pattern ON Shift (shiftID text_pattern_ops);
CREATE INDEX IX_Customer_customerID_pattern ON Customer (customerID text_pattern_ops);
CREATE INDEX IX_Product_productID_pattern ON Product (productID text_pattern_ops);
CREATE INDEX IX_PurchaseOrder_purchaseOrderID_pattern ON PurchaseOrder (purchaseOrderID text_pattern_ops);
CREATE INDEX IX_GoodsReceipt_receiptID_pattern ON GoodsReceipt (receiptID text_pattern_ops);
CREATE INDEX IX_SupplierReturn_supplierReturnID_pattern ON SupplierReturn (supplierReturnID text_pattern_ops);
CREATE INDEX IX_StockTransfer_transferID_pattern ON StockTransfer (transferID text_pattern_ops);
CREATE INDEX IX_Stocktake_stocktakeID_pattern ON Stocktake (stocktakeID text_pattern_ops);
CREATE INDEX IX_StockWriteOff_writeOffID_pattern ON StockWriteOff (writeOffID text_pattern_ops);
CREATE INDEX IX_SupplierTransaction_referenceID_pattern ON SupplierTransaction (referenceID text_pattern_ops);
CREATE INDEX IX_Promotion_promotionID_pattern ON Promotion (promotionID text_pattern_ops);
CREATE INDEX IX_CashSession_sessionID_pattern ON CashSession (sessionID text_pattern_ops);
CREATE INDEX IX_CashDrop_dropID_pattern ON CashDrop (dropID text_pattern_ops);
CREATE INDEX IX_DayClose_dayCloseID_pattern ON DayClose (dayCloseID text_pattern_ops);
