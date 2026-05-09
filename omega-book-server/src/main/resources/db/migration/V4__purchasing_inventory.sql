-- =============================================================================
-- V4 - Nhập hàng & quản lý kho (giai đoạn 4)
-- Nghiệp vụ: docs/nghiep-vu-nhap-hang-va-kho.md
-- =============================================================================

-- 1) Nhà cung cấp: liên hệ, mã số thuế, chiết khấu mặc định trên giá bìa, số ngày được nợ.
ALTER TABLE Supplier ADD
	phone varchar(20) NULL,
	email varchar(255) NULL,
	taxCode varchar(20) NULL,
	defaultDiscount float(53) NOT NULL CONSTRAINT DF_Supplier_defaultDiscount DEFAULT 0,
	paymentTermDays int NOT NULL CONSTRAINT DF_Supplier_paymentTermDays DEFAULT 30;
GO

-- 2) Tồn kho theo từng cửa hàng. Product.inventory được giữ làm tổng tồn bán được của cả chuỗi
--    (các màn hình RMI chưa chuyển vẫn đọc cột này).
UPDATE Product SET inventory = 0 WHERE inventory IS NULL OR inventory < 0;
UPDATE Product SET costPrice = 0 WHERE costPrice IS NULL OR costPrice < 0;

CREATE TABLE StockLevel (
	storeID varchar(255) NOT NULL,
	productID varchar(255) NOT NULL,
	onHand int NOT NULL CONSTRAINT DF_StockLevel_onHand DEFAULT 0,
	damaged int NOT NULL CONSTRAINT DF_StockLevel_damaged DEFAULT 0,
	minQuantity int NOT NULL CONSTRAINT DF_StockLevel_minQuantity DEFAULT 0,
	CONSTRAINT PK_StockLevel PRIMARY KEY (storeID, productID),
	CONSTRAINT FK_StockLevel_store FOREIGN KEY (storeID) REFERENCES Store (storeID),
	CONSTRAINT FK_StockLevel_product FOREIGN KEY (productID) REFERENCES Product (productID),
	CONSTRAINT CK_StockLevel_quantities CHECK (onHand >= 0 AND damaged >= 0 AND minQuantity >= 0)
);

-- 3) Thẻ kho: mọi thay đổi tồn kho đều có một dòng, kèm chứng từ gốc.
CREATE TABLE StockMovement (
	movementID bigint IDENTITY(1, 1) NOT NULL CONSTRAINT PK_StockMovement PRIMARY KEY,
	storeID varchar(255) NOT NULL CONSTRAINT FK_StockMovement_store REFERENCES Store (storeID),
	productID varchar(255) NOT NULL CONSTRAINT FK_StockMovement_product REFERENCES Product (productID),
	movementType int NOT NULL,
	bucket int NOT NULL,
	quantity int NOT NULL,
	balanceAfter int NOT NULL,
	unitCost float(53) NOT NULL,
	referenceID varchar(255) NULL,
	employeeID varchar(255) NULL CONSTRAINT FK_StockMovement_employee REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	note nvarchar(500) NULL
);
CREATE INDEX IX_StockMovement_store_product ON StockMovement (storeID, productID, createdAt);
CREATE INDEX IX_StockMovement_createdAt ON StockMovement (createdAt);
CREATE INDEX IX_StockMovement_referenceID ON StockMovement (referenceID);
GO

-- 4) Tồn hiện có (một số chung) trở thành tồn đầu kỳ của cửa hàng có mã nhỏ nhất (ST001); các cửa hàng
--    khác bắt đầu từ 0. Khi đưa vào dùng, mỗi cửa hàng nên kiểm kê một lần để có số đúng.
INSERT INTO StockLevel (storeID, productID, onHand)
SELECT s.storeID, p.productID, IIF(s.storeID = (SELECT MIN(storeID) FROM Store), p.inventory, 0)
FROM Store s CROSS JOIN Product p;

INSERT INTO StockMovement (storeID, productID, movementType, bucket, quantity, balanceAfter, unitCost, createdAt, note)
SELECT l.storeID, l.productID, 0, 0, l.onHand, l.onHand, p.costPrice, DATEADD(DAY, -1, SYSDATETIME()),
	N'Tồn kho chung của hệ thống cũ'
FROM StockLevel l JOIN Product p ON p.productID = l.productID
WHERE l.onHand > 0;
GO

-- 5) Đơn đặt hàng: thêm trạng thái Nháp (3), Đang nhận (4), Đã đóng (5). Ràng buộc CHECK cũ (0..2) do
--    Hibernate sinh, không có tên cố định nên tìm theo cột.
IF 1 = 1
BEGIN
	DECLARE @dropCheck nvarchar(max) = N'';
	SELECT @dropCheck = @dropCheck + N'ALTER TABLE PurchaseOrder DROP CONSTRAINT ' + QUOTENAME(cc.name) + N'; '
	FROM sys.check_constraints cc
	JOIN sys.columns c ON c.object_id = cc.parent_object_id AND c.column_id = cc.parent_column_id
	WHERE cc.parent_object_id = OBJECT_ID(N'PurchaseOrder') AND c.name = N'status';
	EXEC sp_executesql @dropCheck;
END;
GO

UPDATE PurchaseOrder SET status = 0 WHERE status IS NULL;
ALTER TABLE PurchaseOrder ALTER COLUMN status smallint NOT NULL;
ALTER TABLE PurchaseOrder ADD CONSTRAINT CK_PurchaseOrder_status CHECK (status BETWEEN 0 AND 5);
-- Ghi chú tiếng Việt nhưng cột cũ là varchar (mất dấu).
ALTER TABLE PurchaseOrder ALTER COLUMN note nvarchar(1000) NULL;
ALTER TABLE PurchaseOrder ADD
	storeID varchar(255) NULL CONSTRAINT FK_PurchaseOrder_store REFERENCES Store (storeID),
	orderedAt datetime2(6) NULL,
	closedAt datetime2(6) NULL,
	closedBy varchar(255) NULL CONSTRAINT FK_PurchaseOrder_closedBy REFERENCES Employee (employeeID),
	closeReason nvarchar(500) NULL;
GO

-- Đơn cũ: cửa hàng nhận = cửa hàng của người lập. Hệ thống cũ gán ngày nhận bằng ngày tạo đơn ngay từ lúc
-- lập, nên chỉ giữ ngày nhận ở đơn đã nhận.
UPDATE po SET storeID = e.storeID
FROM PurchaseOrder po JOIN Employee e ON e.employeeID = po.employeeID
WHERE po.storeID IS NULL;
UPDATE PurchaseOrder SET storeID = (SELECT MIN(storeID) FROM Store) WHERE storeID IS NULL;
UPDATE PurchaseOrder SET orderedAt = orderDate WHERE status IN (0, 1);
UPDATE PurchaseOrder SET receiveDate = NULL WHERE status <> 1;
CREATE INDEX IX_PurchaseOrder_store_status ON PurchaseOrder (storeID, status);

ALTER TABLE PurchaseOrderDetail ADD
	receivedQuantity int NOT NULL CONSTRAINT DF_PurchaseOrderDetail_receivedQuantity DEFAULT 0,
	discountPercent float(53) NULL;
GO

UPDATE d SET receivedQuantity = d.quantity
FROM PurchaseOrderDetail d JOIN PurchaseOrder po ON po.purchaseOrderID = d.purchaseOrderID
WHERE po.status = 1;

-- 6) Phiếu nhập kho: mỗi lần nhận hàng theo một đơn đặt hàng (một đơn có thể giao nhiều đợt).
CREATE TABLE GoodsReceipt (
	receiptID varchar(255) NOT NULL CONSTRAINT PK_GoodsReceipt PRIMARY KEY,
	purchaseOrderID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceipt_purchaseOrder REFERENCES PurchaseOrder (purchaseOrderID),
	storeID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceipt_store REFERENCES Store (storeID),
	supplierID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceipt_supplier REFERENCES Supplier (supplierID),
	employeeID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceipt_employee REFERENCES Employee (employeeID),
	receivedAt datetime2(6) NOT NULL,
	supplierDocument nvarchar(100) NULL,
	note nvarchar(1000) NULL,
	total float(53) NOT NULL
);
CREATE INDEX IX_GoodsReceipt_purchaseOrderID ON GoodsReceipt (purchaseOrderID);
CREATE INDEX IX_GoodsReceipt_receivedAt ON GoodsReceipt (receivedAt);

CREATE TABLE GoodsReceiptDetail (
	receiptID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceiptDetail_receipt REFERENCES GoodsReceipt (receiptID),
	productID varchar(255) NOT NULL CONSTRAINT FK_GoodsReceiptDetail_product REFERENCES Product (productID),
	acceptedQuantity int NOT NULL CONSTRAINT CK_GoodsReceiptDetail_accepted CHECK (acceptedQuantity >= 0),
	rejectedQuantity int NOT NULL CONSTRAINT CK_GoodsReceiptDetail_rejected CHECK (rejectedQuantity >= 0),
	unitCost float(53) NOT NULL,
	lineTotal float(53) NOT NULL,
	note nvarchar(500) NULL,
	CONSTRAINT PK_GoodsReceiptDetail PRIMARY KEY (receiptID, productID)
);

-- 7) Trả hàng nhà cung cấp.
CREATE TABLE SupplierReturn (
	supplierReturnID varchar(255) NOT NULL CONSTRAINT PK_SupplierReturn PRIMARY KEY,
	supplierID varchar(255) NOT NULL CONSTRAINT FK_SupplierReturn_supplier REFERENCES Supplier (supplierID),
	storeID varchar(255) NOT NULL CONSTRAINT FK_SupplierReturn_store REFERENCES Store (storeID),
	employeeID varchar(255) NOT NULL CONSTRAINT FK_SupplierReturn_employee REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	reason nvarchar(500) NOT NULL,
	total float(53) NOT NULL
);
CREATE INDEX IX_SupplierReturn_createdAt ON SupplierReturn (createdAt);

CREATE TABLE SupplierReturnDetail (
	supplierReturnID varchar(255) NOT NULL CONSTRAINT FK_SupplierReturnDetail_return REFERENCES SupplierReturn (supplierReturnID),
	productID varchar(255) NOT NULL CONSTRAINT FK_SupplierReturnDetail_product REFERENCES Product (productID),
	bucket int NOT NULL,
	quantity int NOT NULL CONSTRAINT CK_SupplierReturnDetail_quantity CHECK (quantity > 0),
	unitCost float(53) NOT NULL,
	lineTotal float(53) NOT NULL,
	CONSTRAINT PK_SupplierReturnDetail PRIMARY KEY (supplierReturnID, productID, bucket)
);

-- 8) Chuyển kho giữa hai cửa hàng.
CREATE TABLE StockTransfer (
	transferID varchar(255) NOT NULL CONSTRAINT PK_StockTransfer PRIMARY KEY,
	fromStoreID varchar(255) NOT NULL CONSTRAINT FK_StockTransfer_fromStore REFERENCES Store (storeID),
	toStoreID varchar(255) NOT NULL CONSTRAINT FK_StockTransfer_toStore REFERENCES Store (storeID),
	status int NOT NULL CONSTRAINT CK_StockTransfer_status CHECK (status BETWEEN 0 AND 2),
	createdBy varchar(255) NOT NULL CONSTRAINT FK_StockTransfer_createdBy REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	closedBy varchar(255) NULL CONSTRAINT FK_StockTransfer_closedBy REFERENCES Employee (employeeID),
	closedAt datetime2(6) NULL,
	note nvarchar(1000) NULL,
	receiveNote nvarchar(1000) NULL,
	CONSTRAINT CK_StockTransfer_stores CHECK (fromStoreID <> toStoreID)
);
CREATE INDEX IX_StockTransfer_status ON StockTransfer (status, createdAt);

CREATE TABLE StockTransferDetail (
	transferID varchar(255) NOT NULL CONSTRAINT FK_StockTransferDetail_transfer REFERENCES StockTransfer (transferID),
	productID varchar(255) NOT NULL CONSTRAINT FK_StockTransferDetail_product REFERENCES Product (productID),
	quantity int NOT NULL CONSTRAINT CK_StockTransferDetail_quantity CHECK (quantity > 0),
	receivedQuantity int NULL,
	note nvarchar(500) NULL,
	CONSTRAINT PK_StockTransferDetail PRIMARY KEY (transferID, productID),
	CONSTRAINT CK_StockTransferDetail_received CHECK (receivedQuantity IS NULL OR receivedQuantity BETWEEN 0 AND quantity)
);

-- 9) Kiểm kê.
CREATE TABLE Stocktake (
	stocktakeID varchar(255) NOT NULL CONSTRAINT PK_Stocktake PRIMARY KEY,
	storeID varchar(255) NOT NULL CONSTRAINT FK_Stocktake_store REFERENCES Store (storeID),
	status int NOT NULL CONSTRAINT CK_Stocktake_status CHECK (status BETWEEN 0 AND 2),
	scope nvarchar(200) NOT NULL,
	createdBy varchar(255) NOT NULL CONSTRAINT FK_Stocktake_createdBy REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	closedBy varchar(255) NULL CONSTRAINT FK_Stocktake_closedBy REFERENCES Employee (employeeID),
	closedAt datetime2(6) NULL,
	note nvarchar(1000) NULL
);
CREATE INDEX IX_Stocktake_store_status ON Stocktake (storeID, status);
-- Mỗi cửa hàng chỉ có một phiếu kiểm kê đang mở.
CREATE UNIQUE INDEX UX_Stocktake_open ON Stocktake (storeID) WHERE status = 0;

CREATE TABLE StocktakeLine (
	stocktakeID varchar(255) NOT NULL CONSTRAINT FK_StocktakeLine_stocktake REFERENCES Stocktake (stocktakeID),
	productID varchar(255) NOT NULL CONSTRAINT FK_StocktakeLine_product REFERENCES Product (productID),
	systemQuantity int NULL,
	countedQuantity int NULL CONSTRAINT CK_StocktakeLine_counted CHECK (countedQuantity >= 0),
	reason nvarchar(500) NULL,
	countedBy varchar(255) NULL CONSTRAINT FK_StocktakeLine_countedBy REFERENCES Employee (employeeID),
	countedAt datetime2(6) NULL,
	CONSTRAINT PK_StocktakeLine PRIMARY KEY (stocktakeID, productID)
);

-- 10) Xuất huỷ.
CREATE TABLE StockWriteOff (
	writeOffID varchar(255) NOT NULL CONSTRAINT PK_StockWriteOff PRIMARY KEY,
	storeID varchar(255) NOT NULL CONSTRAINT FK_StockWriteOff_store REFERENCES Store (storeID),
	employeeID varchar(255) NOT NULL CONSTRAINT FK_StockWriteOff_employee REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	reason nvarchar(500) NOT NULL,
	total float(53) NOT NULL
);
CREATE INDEX IX_StockWriteOff_createdAt ON StockWriteOff (createdAt);

CREATE TABLE StockWriteOffDetail (
	writeOffID varchar(255) NOT NULL CONSTRAINT FK_StockWriteOffDetail_writeOff REFERENCES StockWriteOff (writeOffID),
	productID varchar(255) NOT NULL CONSTRAINT FK_StockWriteOffDetail_product REFERENCES Product (productID),
	bucket int NOT NULL,
	quantity int NOT NULL CONSTRAINT CK_StockWriteOffDetail_quantity CHECK (quantity > 0),
	unitCost float(53) NOT NULL,
	lineTotal float(53) NOT NULL,
	CONSTRAINT PK_StockWriteOffDetail PRIMARY KEY (writeOffID, productID, bucket)
);

-- 11) Sổ chi tiết công nợ nhà cung cấp: nhập hàng (+), trả hàng (-), thanh toán (-).
CREATE TABLE SupplierTransaction (
	transactionID bigint IDENTITY(1, 1) NOT NULL CONSTRAINT PK_SupplierTransaction PRIMARY KEY,
	supplierID varchar(255) NOT NULL CONSTRAINT FK_SupplierTransaction_supplier REFERENCES Supplier (supplierID),
	transactionType int NOT NULL CONSTRAINT CK_SupplierTransaction_type CHECK (transactionType BETWEEN 0 AND 2),
	referenceID varchar(255) NOT NULL,
	amount float(53) NOT NULL,
	dueDate date NULL,
	paymentMethod int NULL,
	paymentReference nvarchar(100) NULL,
	employeeID varchar(255) NOT NULL CONSTRAINT FK_SupplierTransaction_employee REFERENCES Employee (employeeID),
	createdAt datetime2(6) NOT NULL,
	note nvarchar(500) NULL
);
CREATE INDEX IX_SupplierTransaction_supplier ON SupplierTransaction (supplierID, createdAt);
CREATE INDEX IX_SupplierTransaction_reference ON SupplierTransaction (referenceID);
