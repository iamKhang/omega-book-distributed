-- =============================================================================
-- V3 - Đơn hàng & Đổi trả (giai đoạn 3)
-- =============================================================================

-- 1) Mỗi hóa đơn được đổi trả NHIỀU lần. CSDL cũ (Hibernate @OneToOne) có unique index trên
--    ReturnOrder.orderID; tên index do Hibernate sinh nên tìm theo cột thay vì theo tên.
IF 1 = 1
BEGIN
	DECLARE @dropUnique nvarchar(max) = N'';
	-- IIF thay cho CASE ... END: Flyway đếm END để tìm cuối khối BEGIN ... END.
	SELECT @dropUnique = @dropUnique + IIF(i.is_unique_constraint = 1,
			N'ALTER TABLE ReturnOrder DROP CONSTRAINT ' + QUOTENAME(i.name) + N'; ',
			N'DROP INDEX ' + QUOTENAME(i.name) + N' ON ReturnOrder; ')
	FROM sys.indexes i
	JOIN sys.index_columns ic ON ic.object_id = i.object_id AND ic.index_id = i.index_id
	JOIN sys.columns c ON c.object_id = ic.object_id AND c.column_id = ic.column_id
	WHERE i.object_id = OBJECT_ID(N'ReturnOrder') AND i.is_unique = 1 AND i.is_primary_key = 0
	  AND c.name = N'orderID'
	  AND (SELECT COUNT(*) FROM sys.index_columns x WHERE x.object_id = i.object_id AND x.index_id = i.index_id) = 1;
	EXEC sp_executesql @dropUnique;
END;
GO

CREATE INDEX IX_ReturnOrder_orderID ON ReturnOrder (orderID);
CREATE INDEX IX_ReturnOrderDetail_returnOrderID ON ReturnOrderDetail (returnOrderID);

-- 2) Lí do đổi trả là tiếng Việt nhưng cột cũ là varchar (mất dấu, như Product.color ở V2).
ALTER TABLE ReturnOrder ALTER COLUMN reason nvarchar(500) NULL;

-- 3) Thông tin mới của đơn đổi trả.
--    returnValue/exchangeValue NULL = đơn lập từ hệ thống cũ (chỉ có số tiền hoàn).
ALTER TABLE ReturnOrder ADD
	returnValue float(53) NULL,
	exchangeValue float(53) NULL,
	amountDue float(53) NOT NULL CONSTRAINT DF_ReturnOrder_amountDue DEFAULT 0,
	amountDueAtm bit NULL,
	bankName nvarchar(100) NULL,
	bankAccountNumber varchar(30) NULL,
	bankAccountHolder nvarchar(100) NULL,
	refundStatus smallint NOT NULL CONSTRAINT DF_ReturnOrder_refundStatus DEFAULT 0
		CONSTRAINT CK_ReturnOrder_refundStatus CHECK (refundStatus BETWEEN 0 AND 2),
	refundDueAt datetime2(6) NULL,
	refundedBy varchar(255) NULL CONSTRAINT FK_ReturnOrder_refundedBy REFERENCES Employee (employeeID),
	refundedAt datetime2(6) NULL,
	refundReference nvarchar(100) NULL,
	decidedBy varchar(255) NULL CONSTRAINT FK_ReturnOrder_decidedBy REFERENCES Employee (employeeID),
	decidedAt datetime2(6) NULL,
	pointsChange int NOT NULL CONSTRAINT DF_ReturnOrder_pointsChange DEFAULT 0;
GO

-- 4) Cột status cũ cho phép NULL (ứng dụng cũ đọc NULL là "đang chờ"); chuẩn hóa để lọc được bằng SQL.
UPDATE ReturnOrder SET status = 0 WHERE status IS NULL;

-- 5) Hệ thống cũ hoàn tiền mặt ngay tại quầy: đơn trả đã xác nhận coi như đã hoàn.
UPDATE ReturnOrder
SET refundStatus = 2, refundReference = N'Hoàn tiền mặt tại quầy (hệ thống cũ)'
WHERE type = 1 AND status = 1 AND refund > 0;

-- 6) Số lượng hàng trả còn nguyên vẹn, được nhập lại kho khi đơn được xác nhận.
ALTER TABLE ReturnOrderDetail ADD
	restockQuantity int NOT NULL CONSTRAINT DF_ReturnOrderDetail_restockQuantity DEFAULT 0;
GO

-- 7) Hàng khách nhận thay thế khi đổi hàng (có thể khác sản phẩm đã mua).
CREATE TABLE ReturnOrderExchangeItem (
	returnOrderID varchar(255) NOT NULL,
	productID varchar(255) NOT NULL,
	quantity int NOT NULL CONSTRAINT CK_ReturnOrderExchangeItem_quantity CHECK (quantity > 0),
	unitPrice float(53) NOT NULL,
	unitDiscount float(53) NOT NULL,
	lineTotal float(53) NOT NULL,
	CONSTRAINT PK_ReturnOrderExchangeItem PRIMARY KEY (returnOrderID, productID),
	CONSTRAINT FK_ReturnOrderExchangeItem_returnOrder FOREIGN KEY (returnOrderID) REFERENCES ReturnOrder (returnOrderID),
	CONSTRAINT FK_ReturnOrderExchangeItem_product FOREIGN KEY (productID) REFERENCES Product (productID)
);

-- 8) Danh sách chờ hoàn tiền của kế toán.
CREATE INDEX IX_ReturnOrder_refundStatus ON ReturnOrder (refundStatus, refundDueAt);
