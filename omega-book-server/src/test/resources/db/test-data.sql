-- Dữ liệu cố định cho integration test, nạp lại trước MỖI test.
-- Ngày khuyến mãi tính tương đối theo ngày hiện tại của SQL Server (±10 ngày)
-- để không phụ thuộc lệch múi giờ giữa JVM và container.

-- Giai đoạn 5: phân quyền. Vai trò mẫu của V5 được giữ (test không sửa chúng), vai trò test tự tạo bị xoá.
DELETE FROM AccessAudit;
DELETE FROM PermissionOverride;
DELETE FROM RoleAssignment;
DELETE FROM Role WHERE roleID NOT IN ('ADMIN', 'STORE_MANAGER', 'SALES_STAFF', 'ACCOUNTANT', 'WAREHOUSE', 'CHAIN_VIEWER');

-- Giai đoạn 4: công nợ, thẻ kho, chứng từ kho (con trước cha).
DELETE FROM SupplierTransaction;
DELETE FROM StockMovement;
DELETE FROM StockWriteOffDetail;
DELETE FROM StockWriteOff;
DELETE FROM StocktakeLine;
DELETE FROM Stocktake;
DELETE FROM StockTransferDetail;
DELETE FROM StockTransfer;
DELETE FROM SupplierReturnDetail;
DELETE FROM SupplierReturn;
DELETE FROM GoodsReceiptDetail;
DELETE FROM GoodsReceipt;
DELETE FROM StockLevel;
DELETE FROM OrderDetail;
DELETE FROM ReturnOrderExchangeItem;
DELETE FROM ReturnOrderDetail;
DELETE FROM ReturnOrder;
DELETE FROM Bill;
DELETE FROM ProductPromotionDetail;
DELETE FROM PromotionLog;
DELETE FROM PromotionStore;
DELETE FROM Promotion;
DELETE FROM PurchaseOrderDetail;
DELETE FROM PurchaseOrder;
DELETE FROM Shift;
-- Giai đoạn 7: ca thu ngân, quầy (sau Bill, ReturnOrder vì hai bảng này trỏ tới ca).
DELETE FROM DayClose;
DELETE FROM CashDrop;
DELETE FROM CashSession;
DELETE FROM Register;
DELETE FROM Account;
DELETE FROM CashCountSheetDetail;
DELETE FROM AcountingVoucher;
DELETE FROM CashCount;
DELETE FROM CashCountSheet;
DELETE FROM Employee;
DELETE FROM Store;
DELETE FROM Customer;
DELETE FROM Product;
DELETE FROM Brand;
DELETE FROM Supplier;

INSERT INTO Store (storeID, name, address) VALUES
  (N'ST001', N'OmegaBook Nguyễn Văn Bảo', N'12 Nguyễn Văn Bảo, Gò Vấp'),
  (N'ST002', N'OmegaBook Lê Đức Thọ', N'237 Lê Đức Thọ, Gò Vấp');

INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID) VALUES
  (N'NV120032023002', N'Lê Hoàng Khang', N'Cửa Hàng Trưởng', 1, '2003-01-01', 1, N'0331118972', N'079203000001', N'TP HCM', N'ST001'),
  (N'NV020032023001', N'Trần Thị Bán', N'Nhân Viên Bán Hàng', 1, '2003-02-02', 0, N'0331118973', N'079203000002', N'TP HCM', N'ST001'),
  (N'NV020032023002', N'Nguyễn Văn Khác', N'Nhân Viên Bán Hàng', 1, '2003-03-03', 1, N'0331118974', N'079203000003', N'TP HCM', N'ST002'),
  (N'NV120002018001', N'Phạm Đã Nghỉ', N'Nhân Viên Bán Hàng', 0, '2000-04-04', 1, N'0331118975', N'079200000004', N'TP HCM', N'ST001'),
  (N'NV220032023003', N'Võ Kế Toán', N'Kế Toán', 1, '2003-05-05', 0, N'0331118976', N'079203000005', N'TP HCM', N'ST001'),
  (N'NV119902020001', N'Đỗ Chủ Chuỗi', N'Chủ chuỗi', 1, '1990-06-06', 1, N'0331118977', N'079190000006', N'TP HCM', N'ST001');

-- Mật khẩu "OmegaTest2026" băm MD5 kiểu hệ thống cũ.
INSERT INTO Account (employeeID, password) VALUES
  (N'NV120032023002', N'24b0fce8b9e1409e947a49db8ffcdbda'),
  (N'NV020032023001', N'24b0fce8b9e1409e947a49db8ffcdbda'),
  (N'NV020032023002', N'24b0fce8b9e1409e947a49db8ffcdbda'),
  (N'NV120002018001', N'24b0fce8b9e1409e947a49db8ffcdbda'),
  (N'NV220032023003', N'24b0fce8b9e1409e947a49db8ffcdbda'),
  (N'NV119902020001', N'24b0fce8b9e1409e947a49db8ffcdbda');

-- Phân công giống dữ liệu V5 sinh ra từ chức danh cũ, cộng một Quản trị hệ thống.
INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES
  (N'NV120032023002', 'STORE_MANAGER', N'ST001'),
  (N'NV120032023002', 'CHAIN_VIEWER', NULL),
  (N'NV020032023001', 'SALES_STAFF', N'ST001'),
  (N'NV020032023002', 'SALES_STAFF', N'ST002'),
  (N'NV120002018001', 'SALES_STAFF', N'ST001'),
  (N'NV220032023003', 'ACCOUNTANT', NULL),
  (N'NV119902020001', 'ADMIN', NULL);

-- Quầy, ca thu ngân đang mở sẵn ở "Quầy 1" mỗi cửa hàng (để test bán hàng các giai đoạn trước giữ nguyên).
-- ST001 có thêm "Quầy 2" chưa mở ca. Tiền lẻ đầu ca, ngưỡng chênh lệch lấy mặc định của V7.
-- Ngày làm việc theo giờ Việt Nam như server (omega.time-zone), không theo giờ UTC của container.
INSERT INTO Register (registerID, storeID, name, active) VALUES
  (N'ST001-Q1', N'ST001', N'Quầy 1', 1),
  (N'ST001-Q2', N'ST001', N'Quầy 2', 1),
  (N'ST002-Q1', N'ST002', N'Quầy 1', 1);
INSERT INTO CashSession (sessionID, storeID, registerID, businessDate, status, openedAt, openedBy, openingCounted, openingExpected) VALUES
  (N'CATEST0001', N'ST001', N'ST001-Q1', CAST(SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00') AS date), 'OPEN',
   DATEADD(MINUTE, -30, CAST(SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00') AS datetime2)), N'NV020032023001', 1000000, 1765000),
  (N'CATEST0002', N'ST002', N'ST002-Q1', CAST(SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00') AS date), 'OPEN',
   DATEADD(MINUTE, -30, CAST(SWITCHOFFSET(SYSDATETIMEOFFSET(), '+07:00') AS datetime2)), N'NV020032023002', 1000000, 1765000);
INSERT INTO CashSessionCount (sessionID, phase, denomination, quantity) VALUES
  (N'CATEST0001', 'OPENING', 500000, 2),
  (N'CATEST0002', 'OPENING', 500000, 2);

INSERT INTO Customer (customerID, name, phoneNumber, score, gender, dateOfBirth, address) VALUES
  (N'KH000000000', N'Chưa có tài khoản', N'0987654321', 0, 1, '2000-01-01', N'Không'),
  (N'KH199200001', N'Khách Hạng Bạc', N'0901111111', 1500, 1, '1992-01-01', N'TP HCM'),
  (N'KH199200002', N'Khách Mới', N'0902222222', 0, 0, '1992-02-02', N'TP HCM');

INSERT INTO Brand (brandID, name, country) VALUES
  (N'TH0001', N'Thiên Long', N'Việt Nam'),
  (N'TH0002', N'Deli', N'Trung Quốc');

INSERT INTO Supplier (supplierID, name, address, defaultDiscount, paymentTermDays) VALUES
  (N'NCC0001', N'Kim Đồng', N'55 Quang Trung, Hà Nội', 30, 30),
  (N'NCC0002', N'Nhã Nam', N'59 Đỗ Quang, Hà Nội', 0, 45);

INSERT INTO Product (productID, productType, type, name, costPrice, price, VAT, inventory) VALUES
  (N'SP11020001', 'Book', 0, N'Sách có khuyến mãi', 65000, 100000, 10, 10),
  (N'SP11020002', 'Book', 0, N'Sách sắp hết hàng', 32000, 50000, 10, 2),
  (N'SP11020003', 'Book', 0, N'Sách khuyến mãi đã hết hạn', 20000, 30000, 10, 5),
  (N'SP21010001', 'Stationary', 1, N'Bút bi', 12000, 20000, 8, 100);
-- Chi tiết văn phòng phẩm (stationeryType: 0 = PEN).
UPDATE Product SET color = N'Xanh dương', weight = 10, material = N'Nhựa', origin = N'Việt Nam',
  stationeryType = 0, brandID = N'TH0001' WHERE productID = N'SP21010001';

-- Chương trình như dữ liệu cũ sau V6: đã kích hoạt, toàn chuỗi; khuyến mãi hoá đơn cũ chỉ dành cho thành viên.
-- Hai khuyến mãi sản phẩm đang chạy bật "cho đổi trả" để test đổi trả giai đoạn 3 giữ nguyên ý nghĩa; hàng khuyến mãi
-- không đổi trả được test riêng với chương trình tạo qua API. typeDiscount (cột cũ): 0 = %, 1 = tiền. condition: 0 = NOTHING, 1 = SILVER, 2 = GOLD, 3 = DIAMOND.
INSERT INTO Promotion (promotionID, name, promotionType, status, discountMethod, typeDiscount, discount, membersOnly, allowReturns, condition, startedDate, endedDate) VALUES
  (N'KM-SP-10PCT', N'Giảm 10% sách', 'PromotionForProduct', 'ACTIVE', 'PERCENT', 0, 10, 0, 1, NULL, DATEADD(day, -10, CAST(SYSDATETIME() AS date)), DATEADD(day, 10, CAST(SYSDATETIME() AS date))),
  (N'KM-SP-15K', N'Giảm 15.000đ sách', 'PromotionForProduct', 'ACTIVE', 'PRICE', 1, 15000, 0, 1, NULL, DATEADD(day, -10, CAST(SYSDATETIME() AS date)), DATEADD(day, 10, CAST(SYSDATETIME() AS date))),
  (N'KM-SP-EXPIRED', N'Xả hàng đã hết hạn', 'PromotionForProduct', 'ACTIVE', 'PERCENT', 0, 50, 0, 0, NULL, DATEADD(day, -20, CAST(SYSDATETIME() AS date)), DATEADD(day, -10, CAST(SYSDATETIME() AS date))),
  (N'KM-HD-BAC-5PCT', N'Thành viên Bạc giảm 5%', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 5, 1, 0, 1, DATEADD(day, -10, CAST(SYSDATETIME() AS date)), DATEADD(day, 10, CAST(SYSDATETIME() AS date))),
  (N'KM-HD-ALL-20K', N'Thành viên giảm 20.000đ', 'PromotionForOrder', 'ACTIVE', 'PRICE', 1, 20000, 1, 0, 0, DATEADD(day, -10, CAST(SYSDATETIME() AS date)), DATEADD(day, 10, CAST(SYSDATETIME() AS date))),
  (N'KM-HD-VANG-50PCT', N'Thành viên Vàng giảm 50%', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 50, 1, 0, 2, DATEADD(day, -10, CAST(SYSDATETIME() AS date)), DATEADD(day, 10, CAST(SYSDATETIME() AS date))),
  (N'KM-HD-FUTURE', N'Sắp diễn ra', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 90, 1, 0, 0, DATEADD(day, 10, CAST(SYSDATETIME() AS date)), DATEADD(day, 20, CAST(SYSDATETIME() AS date)));

INSERT INTO ProductPromotionDetail (productID, promotionID) VALUES
  (N'SP11020001', N'KM-SP-10PCT'),
  (N'SP11020001', N'KM-SP-15K'),
  (N'SP11020003', N'KM-SP-EXPIRED');

-- Tồn theo cửa hàng: toàn bộ hàng đang ở ST001, ST002 chưa có hàng (Product.inventory = tổng hàng bán được).
INSERT INTO StockLevel (storeID, productID, onHand, damaged, minQuantity)
SELECT N'ST001', productID, inventory, 0, 0 FROM Product;
INSERT INTO StockLevel (storeID, productID, onHand, damaged, minQuantity)
SELECT N'ST002', productID, 0, 0, 0 FROM Product;
-- Thẻ kho mở đầu như migration V4 tạo cho dữ liệu cũ.
INSERT INTO StockMovement (storeID, productID, movementType, bucket, quantity, balanceAfter, unitCost, createdAt, note)
SELECT l.storeID, l.productID, 0, 0, l.onHand, l.onHand, p.costPrice, DATEADD(DAY, -1, SYSDATETIME()),
  N'Tồn đầu kỳ'
FROM StockLevel l JOIN Product p ON p.productID = l.productID
WHERE l.onHand > 0;
