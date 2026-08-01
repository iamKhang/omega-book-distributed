-- =============================================================================
-- V8 - Thống kê (giai đoạn 8)
-- Thiết kế: docs/nghiep-vu-thong-ke.md
-- =============================================================================

-- 1) Quyền: STATISTICS_VIEW (màn hình cũ, toàn chuỗi) thành REPORT_VIEW (theo cửa hàng), thêm REPORT_PROFIT_VIEW
--    (giá vốn, lợi nhuận). Thu ngân xem số của mình khi kết ca nên vai trò mẫu Nhân viên bán hàng không giữ quyền
--    thống kê. Vai trò tự tạo, quyền lẻ đang có STATISTICS_VIEW giữ quyền xem thống kê.
DELETE FROM RolePermission WHERE roleID = 'SALES_STAFF' AND permission = 'STATISTICS_VIEW';
UPDATE RolePermission SET permission = 'REPORT_VIEW' WHERE permission = 'STATISTICS_VIEW';
UPDATE PermissionOverride SET permission = 'REPORT_VIEW' WHERE permission = 'STATISTICS_VIEW';

INSERT INTO RolePermission (roleID, permission)
SELECT r.roleID, v.p FROM Role r JOIN (VALUES
	('STORE_MANAGER', 'REPORT_VIEW'), ('STORE_MANAGER', 'REPORT_PROFIT_VIEW'),
	('ACCOUNTANT', 'REPORT_VIEW'), ('ACCOUNTANT', 'REPORT_PROFIT_VIEW'),
	('CHAIN_VIEWER', 'REPORT_VIEW')) AS v(roleID, p) ON v.roleID = r.roleID
WHERE NOT EXISTS (SELECT 1 FROM RolePermission rp WHERE rp.roleID = r.roleID AND rp.permission = v.p);
GO

-- 2) Thuế suất của hàng giao khi đổi, ghi lúc lập đơn. Đơn đã có: thuế suất hiện tại của sản phẩm.
ALTER TABLE ReturnOrderExchangeItem ADD
	VAT float(53) NOT NULL CONSTRAINT DF_ReturnOrderExchangeItem_VAT DEFAULT 0;
GO
UPDATE x SET VAT = COALESCE(p.VAT, 0)
FROM ReturnOrderExchangeItem x JOIN Product p ON p.productID = x.productID;
GO

-- 3) Thống kê lọc hoá đơn theo giờ thanh toán, đơn đổi trả theo ngày duyệt, khách theo lần mua đầu.
CREATE INDEX IX_Bill_orderAt ON Bill (orderAt)
	INCLUDE (status, storeID, employeeID, customerID, payment, subTotal, totalDue, promotionID);
CREATE INDEX IX_Bill_customer ON Bill (customerID, orderAt) INCLUDE (status, storeID);
CREATE INDEX IX_ReturnOrder_decidedAt ON ReturnOrder (status, decidedAt) INCLUDE (storeID, orderID, orderDate);
CREATE INDEX IX_ReturnOrder_refundedAt ON ReturnOrder (refundedAt) INCLUDE (storeID, refund);
GO
