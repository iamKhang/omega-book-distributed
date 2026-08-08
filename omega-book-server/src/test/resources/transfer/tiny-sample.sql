-- Mẫu nhỏ cho LoadSampleIntegrationTest: cú pháp PostgreSQL, schema V1 (như data.sql của client).
-- Có ; trong chuỗi và trong chú thích để kiểm tra cách tách câu lệnh.
INSERT INTO Store (storeID, name, address) VALUES ('ST001', 'OmegaBook; Nguyễn Văn Bảo', '12 Nguyễn Văn Bảo, Gò Vấp');
INSERT INTO Store (storeID, name, address) VALUES ('ST002', 'OmegaBook Lê Đức Thọ', NULL);

/* Nhân viên: chức danh cũ, V5 sẽ phân công vai trò theo chức danh; */
INSERT INTO Employee (employeeID, name, role, status, dateOfBirth, gender, phoneNumber, citizenIdentification, address, storeID)
VALUES ('NV01', 'Đặng Thị Ánh', 'Cửa Hàng Trưởng', true, '1990-01-02', false, '0900000001', '001', 'Quận 1', 'ST001'),
       ('NV02', 'Lê Văn Bình', 'Nhân Viên Bán Hàng', true, '1995-05-06 07:08:09.123456', true, '0900000002', '002', NULL, 'ST002');
INSERT INTO Account (employeeID, password) VALUES ('NV01', '985441048ea529312dfb141f8a9e6de3');

INSERT INTO Product (productID, type, productType, bookOrigin, bookCategory, name, author, price, costPrice, image, isHardCover,
                     VAT, inventory)
VALUES ('SP01', 0, 'Book', 0, 1, 'Sách Giáo Khoa Toán 1', 'Bộ Giáo Dục', 25000, 15000, '\x89504e470d0a1a0a00', true, 5, 30);

INSERT INTO Customer (customerID, name, dateOfBirth, gender, phoneNumber, score, address)
VALUES ('KH000000000', 'Chưa có tài khoản', '2023-09-20', true, '0987654321', 0, 'Chưa có'),
       ('KH01', 'O''Brien Đặng', '1990-01-01', true, '0911111111', 120, 'Số 1; Lê Lợi');

INSERT INTO Bill (orderID, employeeID, customerID, status, orderAt, payment, totalDue, subTotal, moneyGiven)
VALUES ('HD01', 'NV01', 'KH01', true, '2024-03-01 18:39:25.226667', false, 47500, 50000, 50000);
INSERT INTO OrderDetail (orderID, productID, quantity, price, lineTotal, VAT, seasonalDiscount)
VALUES ('HD01', 'SP01', 2, 25000, 50000, 5, 0)
