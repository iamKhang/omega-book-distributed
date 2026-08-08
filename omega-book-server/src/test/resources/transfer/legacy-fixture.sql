-- Dữ liệu nhỏ của "hệ thống cũ" (schema V1, T-SQL) cho TransferIntegrationTest: mỗi bảng V1 ít nhất một dòng.
-- Cố ý có các trường hợp khó: chữ tiếng Việt, bit, ảnh varbinary, datetime2(6) có micro giây, kí tự NUL trong chuỗi,
-- mã khoá viết thường hoặc có khoảng trắng cuối (SQL Server coi là cùng mã, PostgreSQL thì không), cột varchar cũ
-- mất dấu (Product.color, ReturnOrder.reason). Chạy thành MỘT batch (không có GO).

INSERT INTO Store (storeID, name, address) VALUES
	('ST001', N'OmegaBook Nguyễn Văn Bảo', N'12 Nguyễn Văn Bảo, Gò Vấp'),
	('st002', N'OmegaBook Lê Đức Thọ', N'237 Lê Đức Thọ, Gò Vấp');

INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID) VALUES
	('NV01', N'Đặng Thị Ánh', N'Cửa Hàng Trưởng', 1, '1990-01-02', 0, '0900000001', '001', N'Quận 1', 'ST001'),
	('nv02', N'Nguyễn Văn Bình', N'Nhân Viên Bán Hàng', 1, '1995-05-06 07:08:09.123456', 1, '0900000002', '002', N'Quận 3', 'ST002'),
	('NV03', N'Trần Thị Cúc', N'Kế Toán', 0, NULL, 0, '0900000003', '003', NULL, 'st001 ');

INSERT INTO Account (employeeID, password) VALUES
	('NV01', '985441048ea529312dfb141f8a9e6de3'),
	('NV02', '985441048ea529312dfb141f8a9e6de3');

INSERT INTO Shift (shiftID, accountID, startedAt, endedAt) VALUES
	('PH01', 'nv01', '2024-04-02 12:46:06.783333', '2024-04-02 12:46:10.120000');

INSERT INTO Brand (brandID, name, country) VALUES ('TH0001', N'Hải Tiến', N'Việt Nam');
INSERT INTO Supplier (supplierID, name, address) VALUES ('NCC0001', N'Kim Đồng', N'Hà Nội');

INSERT INTO Product (productID, type, productType, bookOrigin, bookCategory, stationeryType, name, author, price, costPrice,
	image, publishYear, publisher, pageQuantity, isHardCover, description, language, translator, weight, color, material,
	origin, brandID, VAT, inventory) VALUES
	('SP01', 0, 'Book', 0, 1, NULL, N'Sách Giáo Khoa Toán 1', N'Bộ Giáo Dục', 25000, 15000,
		0x89504E470D0A1A0A0000000D4948445200000001000000010806000000, 2023, N'Giáo Dục', 120, 1,
		N'Dòng 1' + NCHAR(13) + NCHAR(10) + N'Dòng 2', N'Tiếng Việt', NULL, NULL, NULL, NULL, NULL, NULL, 5, 30),
	('SP02', 1, 'Stationery', NULL, NULL, 2, N'Bút bi Thiên Long', NULL, 5000, 3000,
		NULL, NULL, NULL, NULL, NULL, NULL, NULL, NULL, 10.5, N'Đen', N'Nhựa', N'Việt Nam', 'TH0001', 10, 0);

INSERT INTO Customer (customerID, name, dateOfBirth, gender, phoneNumber, score, address) VALUES
	('KH000000000', N'Chưa có tài khoản', '2023-09-20', 1, '0987654321', 0, N'Chưa có'),
	('kh01', N'Đặng Văn Long', '1990-01-01', 1, '0911111111', 120, N'Số 1' + NCHAR(0) + N' Lê Lợi');

INSERT INTO Promotion (promotionID, condition, discount, endedDate, startedDate, typeDiscount, promotionType) VALUES
	('KM01', 0, 10, '2024-12-31', '2024-01-01', 0, 'PromotionForProduct');
INSERT INTO ProductPromotionDetail (productID, promotionID) VALUES ('SP01', 'KM01');

INSERT INTO CashCountSheet (cashCountSheetID, difference, total, createdDate, endedDate) VALUES
	('KK01', 0, 1765000, '2024-03-01 18:00:00', '2024-03-01 18:30:00');
INSERT INTO CashCount (quantity, value, cashCountSheetID) VALUES (3, 500000, 'KK01'), (1, 265000, 'KK01');
INSERT INTO CashCountSheetDetail (isChecker, cashCountSheetID, employeeID) VALUES (1, 'KK01', 'NV01'), (0, 'KK01', 'NV02');
INSERT INTO AcountingVoucher (accountingVoucherID, difference, payViaATM, sale, withDraw, createdDate, endedDate, cashCountSheetID)
	VALUES ('PKT01', 0, 0, 47500, 0, '2024-03-01 08:00:00', '2024-03-01 18:30:00', 'KK01');

INSERT INTO Bill (orderID, employeeID, customerID, status, orderAt, payment, totalDue, subTotal, moneyGiven, promotionID,
	accountingVoucherID) VALUES
	('HD01', 'NV01 ', 'KH01', 1, '2024-03-01 18:39:25.123456', 0, 47500, 50000, 50000, NULL, 'PKT01');
INSERT INTO OrderDetail (orderID, productID, quantity, price, lineTotal, VAT, seasonalDiscount) VALUES
	('HD01', 'SP01', 2, 25000, 50000, 5, 0);

INSERT INTO ReturnOrder (returnOrderID, orderID, type, status, orderDate, employeeID, refund, reason) VALUES
	('HDT01', 'HD01', 1, 1, '2024-03-02', 'NV01', 25000, N'Lỗi in');
INSERT INTO ReturnOrderDetail (productID, returnOrderID, quantity, price) VALUES ('SP01', 'HDT01', 1, 25000);

INSERT INTO PurchaseOrder (purchaseOrderID, status, total, orderDate, receiveDate, employeeID, note, supplierID) VALUES
	('DH01', 1, 150000, '2024-02-01 09:00:00', '2024-02-03 10:00:00', 'NV01', 'Giao gap', 'NCC0001');
INSERT INTO PurchaseOrderDetail (costPrice, lineTotal, quantity, productID, purchaseOrderID) VALUES
	(15000, 150000, 10, 'SP01', 'DH01');
