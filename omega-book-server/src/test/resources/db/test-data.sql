-- Dữ liệu cố định cho integration test (PostgreSQL), nạp lại trước MỖI test.
-- Ngày khuyến mãi tính tương đối theo ngày hiện tại của PostgreSQL (CURRENT_DATE, ±10 ngày)
-- để không phụ thuộc lệch múi giờ giữa JVM và container.
-- DELETE không đặt lại identity (như bản SQL Server): mã tự tăng tiếp tục tăng qua các test.

-- V17: phiếu thu, phiếu chi quỹ tiền mặt (tham chiếu CashSession, RegisterDevice, Employee, Store).
DELETE FROM PettyCashEvent;
DELETE FROM PettyCash;

-- V16: máy quầy web (tham chiếu Store, Register, Employee; Shift, CashSession trỏ tới máy).
UPDATE Shift SET deviceID = NULL WHERE deviceID IS NOT NULL;
UPDATE CashSession SET openDeviceID = NULL, closeDeviceID = NULL
WHERE openDeviceID IS NOT NULL OR closeDeviceID IS NOT NULL;
DELETE FROM RegisterDevice;

-- V15: thanh toán qua cổng (tham chiếu Bill, ReturnOrder, CashSession, Employee).
DELETE FROM PaymentEvent;
DELETE FROM GatewayRefund;
DELETE FROM PaymentAttempt;

-- V14: bản phát hành máy quầy (tham chiếu Employee). File của bản phát hành nằm trong thư mục tạm của Spring context
-- test; ClientReleaseIntegrationTest tự dọn thư mục phiên bản nó tạo.
DELETE FROM ClientReleaseAudit;
DELETE FROM ClientRelease;
UPDATE ClientUpdatePolicy SET minimumVersion = NULL, updatedAt = NULL, updatedBy = NULL;

-- V13: quản trị hệ thống. Cài đặt về mặc định (không có dòng = giá trị application.yml), thông tin doanh nghiệp như
-- lúc migrate, nhật ký cửa hàng xoá trước Store.
DELETE FROM StoreAudit;
DELETE FROM SystemSetting;
DELETE FROM SystemSettingAudit;
DELETE FROM CompanyInfo;
INSERT INTO CompanyInfo (companyID, name, slogan, address, hotline, receiptFooter) VALUES
	(1, 'Omega Book', 'Hãy xem sách như là một loại Vitamin', '12 Nguyễn Văn Bảo, Phường 4, Gò Vấp, Hồ Chí Minh',
	 '1800 0000', 'Cảm ơn quý khách. Hẹn gặp lại');

-- Giai đoạn 9: lần nhập sản phẩm từ Excel (tham chiếu Employee, Product).
DELETE FROM ProductImportRow;
DELETE FROM ProductImport;
-- Ảnh sản phẩm (từ V10) xoá trước Product, Employee: bảng ProductImage trỏ tới Product và Employee. File ảnh nằm trong thư mục
-- tạm của Spring context test (IntegrationTest); file còn sót từ test trước không ảnh hưởng vì không còn dòng nào trỏ tới.
DELETE FROM ProductImage;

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
-- Giai đoạn 10: voucher. Lần dùng, nhật ký trỏ tới Bill, ReturnOrder nên xoá trước; mã, đợt xoá sau Bill
-- (Bill.voucherCodeID trỏ tới mã) và trước Employee, Store, Customer.
DELETE FROM VoucherRedemption;
DELETE FROM VoucherEvent;
DELETE FROM VoucherFailedAttempt;
DELETE FROM OrderDetail;
DELETE FROM ReturnOrderExchangeItem;
DELETE FROM ReturnOrderDetail;
DELETE FROM ReturnOrder;
DELETE FROM Bill;
DELETE FROM VoucherCode;
DELETE FROM VoucherBatchStore;
DELETE FROM VoucherBatch;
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
  ('ST001', 'OmegaBook Nguyễn Văn Bảo', '12 Nguyễn Văn Bảo, Gò Vấp'),
  ('ST002', 'OmegaBook Lê Đức Thọ', '237 Lê Đức Thọ, Gò Vấp');

INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID) VALUES
  ('NV120032023002', 'Lê Hoàng Khang', 'Cửa Hàng Trưởng', true, '2003-01-01', true, '0331118972', '079203000001', 'TP HCM', 'ST001'),
  ('NV020032023001', 'Trần Thị Bán', 'Nhân Viên Bán Hàng', true, '2003-02-02', false, '0331118973', '079203000002', 'TP HCM', 'ST001'),
  ('NV020032023002', 'Nguyễn Văn Khác', 'Nhân Viên Bán Hàng', true, '2003-03-03', true, '0331118974', '079203000003', 'TP HCM', 'ST002'),
  ('NV120002018001', 'Phạm Đã Nghỉ', 'Nhân Viên Bán Hàng', false, '2000-04-04', true, '0331118975', '079200000004', 'TP HCM', 'ST001'),
  ('NV220032023003', 'Võ Kế Toán', 'Kế Toán', true, '2003-05-05', false, '0331118976', '079203000005', 'TP HCM', 'ST001'),
  ('NV119902020001', 'Đỗ Chủ Chuỗi', 'Chủ chuỗi', true, '1990-06-06', true, '0331118977', '079190000006', 'TP HCM', 'ST001');

-- Mật khẩu "OmegaTest2026" băm MD5 kiểu hệ thống cũ.
INSERT INTO Account (employeeID, password) VALUES
  ('NV120032023002', '24b0fce8b9e1409e947a49db8ffcdbda'),
  ('NV020032023001', '24b0fce8b9e1409e947a49db8ffcdbda'),
  ('NV020032023002', '24b0fce8b9e1409e947a49db8ffcdbda'),
  ('NV120002018001', '24b0fce8b9e1409e947a49db8ffcdbda'),
  ('NV220032023003', '24b0fce8b9e1409e947a49db8ffcdbda'),
  ('NV119902020001', '24b0fce8b9e1409e947a49db8ffcdbda');

-- Phân công giống dữ liệu V5 sinh ra từ chức danh cũ, cộng một Quản trị hệ thống.
INSERT INTO RoleAssignment (employeeID, roleID, storeID) VALUES
  ('NV120032023002', 'STORE_MANAGER', 'ST001'),
  ('NV120032023002', 'CHAIN_VIEWER', NULL),
  ('NV020032023001', 'SALES_STAFF', 'ST001'),
  ('NV020032023002', 'SALES_STAFF', 'ST002'),
  ('NV120002018001', 'SALES_STAFF', 'ST001'),
  ('NV220032023003', 'ACCOUNTANT', NULL),
  ('NV119902020001', 'ADMIN', NULL);

-- Quầy, ca thu ngân đang mở sẵn ở "Quầy 1" mỗi cửa hàng (để test bán hàng các giai đoạn trước giữ nguyên).
-- ST001 có thêm "Quầy 2" chưa mở ca. Tiền lẻ đầu ca, ngưỡng chênh lệch lấy mặc định của V7.
-- Ngày làm việc theo giờ Việt Nam như server (omega.time-zone), không theo giờ UTC của container.
INSERT INTO Register (registerID, storeID, name, active) VALUES
  ('ST001-Q1', 'ST001', 'Quầy 1', true),
  ('ST001-Q2', 'ST001', 'Quầy 2', true),
  ('ST002-Q1', 'ST002', 'Quầy 1', true);
INSERT INTO CashSession (sessionID, storeID, registerID, businessDate, status, openedAt, openedBy, openingCounted, openingExpected) VALUES
  ('CATEST0001', 'ST001', 'ST001-Q1', (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date, 'OPEN',
   (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') - interval '30 minutes', 'NV020032023001', 1000000, 1765000),
  ('CATEST0002', 'ST002', 'ST002-Q1', (now() AT TIME ZONE 'Asia/Ho_Chi_Minh')::date, 'OPEN',
   (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') - interval '30 minutes', 'NV020032023002', 1000000, 1765000);
INSERT INTO CashSessionCount (sessionID, phase, denomination, quantity) VALUES
  ('CATEST0001', 'OPENING', 500000, 2),
  ('CATEST0002', 'OPENING', 500000, 2);

INSERT INTO Customer (customerID, name, phoneNumber, score, gender, dateOfBirth, address) VALUES
  ('KH000000000', 'Chưa có tài khoản', '0987654321', 0, true, '2000-01-01', 'Không'),
  ('KH199200001', 'Khách Hạng Bạc', '0901111111', 1500, true, '1992-01-01', 'TP HCM'),
  ('KH199200002', 'Khách Mới', '0902222222', 0, false, '1992-02-02', 'TP HCM');

INSERT INTO Brand (brandID, name, country) VALUES
  ('TH0001', 'Thiên Long', 'Việt Nam'),
  ('TH0002', 'Deli', 'Trung Quốc');

INSERT INTO Supplier (supplierID, name, address, defaultDiscount, paymentTermDays) VALUES
  ('NCC0001', 'Kim Đồng', '55 Quang Trung, Hà Nội', 30, 30),
  ('NCC0002', 'Nhã Nam', '59 Đỗ Quang, Hà Nội', 0, 45);

INSERT INTO Product (productID, productType, type, name, costPrice, price, VAT, inventory) VALUES
  ('SP11020001', 'Book', 0, 'Sách có khuyến mãi', 65000, 100000, 10, 10),
  ('SP11020002', 'Book', 0, 'Sách sắp hết hàng', 32000, 50000, 10, 2),
  ('SP11020003', 'Book', 0, 'Sách khuyến mãi đã hết hạn', 20000, 30000, 10, 5),
  ('SP21010001', 'Stationary', 1, 'Bút bi', 12000, 20000, 8, 100);
-- Chi tiết văn phòng phẩm (stationeryType: 0 = PEN).
UPDATE Product SET color = 'Xanh dương', weight = 10, material = 'Nhựa', origin = 'Việt Nam',
  stationeryType = 0, brandID = 'TH0001' WHERE productID = 'SP21010001';

-- Chương trình như dữ liệu cũ sau V6: đã kích hoạt, toàn chuỗi; khuyến mãi hoá đơn cũ chỉ dành cho thành viên.
-- Hai khuyến mãi sản phẩm đang chạy bật "cho đổi trả" để test đổi trả giai đoạn 3 giữ nguyên ý nghĩa; hàng khuyến mãi
-- không đổi trả được test riêng với chương trình tạo qua API. typeDiscount (cột cũ): 0 = %, 1 = tiền. condition: 0 = NOTHING, 1 = SILVER, 2 = GOLD, 3 = DIAMOND.
INSERT INTO Promotion (promotionID, name, promotionType, status, discountMethod, typeDiscount, discount, membersOnly, allowReturns, condition, startedDate, endedDate) VALUES
  ('KM-SP-10PCT', 'Giảm 10% sách', 'PromotionForProduct', 'ACTIVE', 'PERCENT', 0, 10, false, true, NULL, CURRENT_DATE - 10, CURRENT_DATE + 10),
  ('KM-SP-15K', 'Giảm 15.000đ sách', 'PromotionForProduct', 'ACTIVE', 'PRICE', 1, 15000, false, true, NULL, CURRENT_DATE - 10, CURRENT_DATE + 10),
  ('KM-SP-EXPIRED', 'Xả hàng đã hết hạn', 'PromotionForProduct', 'ACTIVE', 'PERCENT', 0, 50, false, false, NULL, CURRENT_DATE - 20, CURRENT_DATE - 10),
  ('KM-HD-BAC-5PCT', 'Thành viên Bạc giảm 5%', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 5, true, false, 1, CURRENT_DATE - 10, CURRENT_DATE + 10),
  ('KM-HD-ALL-20K', 'Thành viên giảm 20.000đ', 'PromotionForOrder', 'ACTIVE', 'PRICE', 1, 20000, true, false, 0, CURRENT_DATE - 10, CURRENT_DATE + 10),
  ('KM-HD-VANG-50PCT', 'Thành viên Vàng giảm 50%', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 50, true, false, 2, CURRENT_DATE - 10, CURRENT_DATE + 10),
  ('KM-HD-FUTURE', 'Sắp diễn ra', 'PromotionForOrder', 'ACTIVE', 'PERCENT', 0, 90, true, false, 0, CURRENT_DATE + 10, CURRENT_DATE + 20);

INSERT INTO ProductPromotionDetail (productID, promotionID) VALUES
  ('SP11020001', 'KM-SP-10PCT'),
  ('SP11020001', 'KM-SP-15K'),
  ('SP11020003', 'KM-SP-EXPIRED');

-- Tồn theo cửa hàng: toàn bộ hàng đang ở ST001, ST002 chưa có hàng (Product.inventory = tổng hàng bán được).
INSERT INTO StockLevel (storeID, productID, onHand, damaged, minQuantity)
SELECT 'ST001', productID, inventory, 0, 0 FROM Product;
INSERT INTO StockLevel (storeID, productID, onHand, damaged, minQuantity)
SELECT 'ST002', productID, 0, 0, 0 FROM Product;
-- Thẻ kho mở đầu như migration V4 tạo cho dữ liệu cũ.
INSERT INTO StockMovement (storeID, productID, movementType, bucket, quantity, balanceAfter, unitCost, createdAt, note)
SELECT l.storeID, l.productID, 0, 0, l.onHand, l.onHand, p.costPrice,
  (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') - interval '1 day', 'Tồn đầu kỳ'
FROM StockLevel l JOIN Product p ON p.productID = l.productID
WHERE l.onHand > 0
ORDER BY l.storeID, l.productID;
