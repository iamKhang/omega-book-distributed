-- =============================================================================
-- V3 - Đơn hàng & Đổi trả (giai đoạn 3)
-- =============================================================================

-- 1) Mỗi hóa đơn được đổi trả NHIỀU lần. CSDL cũ (Hibernate @OneToOne) có chỉ mục duy nhất trên
--    ReturnOrder.orderID; trên PostgreSQL chỉ mục này do V1 tạo nên có tên cố định.
DROP INDEX UK_t9ym0ch5hcak7sdjh69smv8m;

CREATE INDEX IX_ReturnOrder_orderID ON ReturnOrder (orderID);
CREATE INDEX IX_ReturnOrderDetail_returnOrderID ON ReturnOrderDetail (returnOrderID);

-- 2) Lí do đổi trả là tiếng Việt; trên SQL Server cột cũ là varchar (mất dấu, như Product.color ở V2).
--    PostgreSQL: chỉ nới độ dài như bản SQL Server (varchar(255) -> varchar(500)).
ALTER TABLE ReturnOrder ALTER COLUMN reason TYPE varchar(500);

-- 3) Thông tin mới của đơn đổi trả.
--    returnValue/exchangeValue NULL = đơn lập từ hệ thống cũ (chỉ có số tiền hoàn).
ALTER TABLE ReturnOrder
	ADD COLUMN returnValue double precision NULL,
	ADD COLUMN exchangeValue double precision NULL,
	ADD COLUMN amountDue double precision NOT NULL DEFAULT 0,
	ADD COLUMN amountDueAtm boolean NULL,
	ADD COLUMN bankName varchar(100) NULL,
	ADD COLUMN bankAccountNumber varchar(30) NULL,
	ADD COLUMN bankAccountHolder varchar(100) NULL,
	ADD COLUMN refundStatus smallint NOT NULL DEFAULT 0
		CONSTRAINT CK_ReturnOrder_refundStatus CHECK (refundStatus BETWEEN 0 AND 2),
	ADD COLUMN refundDueAt timestamp(6) NULL,
	ADD COLUMN refundedBy varchar(255) NULL CONSTRAINT FK_ReturnOrder_refundedBy REFERENCES Employee (employeeID),
	ADD COLUMN refundedAt timestamp(6) NULL,
	ADD COLUMN refundReference varchar(100) NULL,
	ADD COLUMN decidedBy varchar(255) NULL CONSTRAINT FK_ReturnOrder_decidedBy REFERENCES Employee (employeeID),
	ADD COLUMN decidedAt timestamp(6) NULL,
	ADD COLUMN pointsChange integer NOT NULL DEFAULT 0;

-- 4) Cột status cũ cho phép NULL (ứng dụng cũ đọc NULL là "đang chờ"); chuẩn hóa để lọc được bằng SQL.
UPDATE ReturnOrder SET status = 0 WHERE status IS NULL;

-- 5) Hệ thống cũ hoàn tiền mặt ngay tại quầy: đơn trả đã xác nhận coi như đã hoàn.
UPDATE ReturnOrder
SET refundStatus = 2, refundReference = 'Hoàn tiền mặt tại quầy (hệ thống cũ)'
WHERE type = true AND status = 1 AND refund > 0;

-- 6) Số lượng hàng trả còn nguyên vẹn, được nhập lại kho khi đơn được xác nhận.
ALTER TABLE ReturnOrderDetail
	ADD COLUMN restockQuantity integer NOT NULL DEFAULT 0;

-- 7) Hàng khách nhận thay thế khi đổi hàng (có thể khác sản phẩm đã mua).
CREATE TABLE ReturnOrderExchangeItem (
	returnOrderID varchar(255) NOT NULL,
	productID varchar(255) NOT NULL,
	quantity integer NOT NULL CONSTRAINT CK_ReturnOrderExchangeItem_quantity CHECK (quantity > 0),
	unitPrice double precision NOT NULL,
	unitDiscount double precision NOT NULL,
	lineTotal double precision NOT NULL,
	CONSTRAINT PK_ReturnOrderExchangeItem PRIMARY KEY (returnOrderID, productID),
	CONSTRAINT FK_ReturnOrderExchangeItem_returnOrder FOREIGN KEY (returnOrderID) REFERENCES ReturnOrder (returnOrderID),
	CONSTRAINT FK_ReturnOrderExchangeItem_product FOREIGN KEY (productID) REFERENCES Product (productID)
);

-- 8) Danh sách chờ hoàn tiền của kế toán.
CREATE INDEX IX_ReturnOrder_refundStatus ON ReturnOrder (refundStatus, refundDueAt);
