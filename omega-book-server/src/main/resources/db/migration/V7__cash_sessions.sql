-- =============================================================================
-- V7 - Ca thu ngân, quỹ tiền mặt, phiên đăng nhập (giai đoạn 7)
-- Thiết kế: docs/nghiep-vu-ca-va-quy-tien-mat.md
-- Bảng của hệ thống cũ (CashCountSheet, CashCount, CashCountSheetDetail, AcountingVoucher) giữ nguyên, chỉ đọc.
-- =============================================================================

-- 1) Cài đặt quỹ của cửa hàng. Tiền lẻ đầu ca giữ số hệ thống cũ viết cứng (1.765.000đ).
ALTER TABLE Store
	ADD COLUMN openingFloat double precision NOT NULL DEFAULT 1765000,
	ADD COLUMN varianceTolerance double precision NOT NULL DEFAULT 0,
	ADD CONSTRAINT CK_Store_cashSettings CHECK (openingFloat >= 0 AND varianceTolerance >= 0);

-- 2) Quầy thu ngân. Mỗi cửa hàng có sẵn "Quầy 1".
CREATE TABLE Register (
	registerID varchar(50) NOT NULL,
	storeID varchar(255) NOT NULL,
	name varchar(100) NOT NULL,
	active boolean NOT NULL DEFAULT true,
	CONSTRAINT PK_Register PRIMARY KEY (registerID),
	CONSTRAINT FK_Register_store FOREIGN KEY (storeID) REFERENCES Store (storeID),
	CONSTRAINT UQ_Register_store_name UNIQUE (storeID, name)
);
INSERT INTO Register (registerID, storeID, name)
SELECT storeID || '-Q1', storeID, 'Quầy 1' FROM Store;

-- 3) Ca thu ngân. Mỗi quầy tối đa một ca đang mở (chỉ mục duy nhất có điều kiện).
--    businessDate: ngày làm việc = ngày mở ca. expectedCash, countedCash, keptFloat ghi lúc kết ca.
CREATE TABLE CashSession (
	sessionID varchar(50) NOT NULL,
	storeID varchar(255) NOT NULL,
	registerID varchar(50) NOT NULL,
	businessDate date NOT NULL,
	status varchar(10) NOT NULL,
	openedAt timestamp(6) NOT NULL,
	openedBy varchar(255) NOT NULL,
	openingCounted double precision NOT NULL,
	openingExpected double precision NOT NULL,
	openingNote varchar(500) NULL,
	closedAt timestamp(6) NULL,
	closedBy varchar(255) NULL,
	witnessID varchar(255) NULL,
	closedOnBehalf boolean NOT NULL DEFAULT false,
	expectedCash double precision NULL,
	countedCash double precision NULL,
	keptFloat double precision NULL,
	closingNote varchar(500) NULL,
	explanation varchar(500) NULL,
	needsReview boolean NOT NULL DEFAULT false,
	reviewedBy varchar(255) NULL,
	reviewedAt timestamp(6) NULL,
	reviewNote varchar(500) NULL,
	CONSTRAINT PK_CashSession PRIMARY KEY (sessionID),
	CONSTRAINT CK_CashSession_status CHECK (status IN ('OPEN', 'CLOSED')),
	CONSTRAINT FK_CashSession_store FOREIGN KEY (storeID) REFERENCES Store (storeID),
	CONSTRAINT FK_CashSession_register FOREIGN KEY (registerID) REFERENCES Register (registerID),
	CONSTRAINT FK_CashSession_openedBy FOREIGN KEY (openedBy) REFERENCES Employee (employeeID),
	CONSTRAINT FK_CashSession_closedBy FOREIGN KEY (closedBy) REFERENCES Employee (employeeID),
	CONSTRAINT FK_CashSession_witness FOREIGN KEY (witnessID) REFERENCES Employee (employeeID),
	CONSTRAINT FK_CashSession_reviewedBy FOREIGN KEY (reviewedBy) REFERENCES Employee (employeeID)
);
CREATE UNIQUE INDEX UX_CashSession_openPerRegister ON CashSession (registerID) WHERE status = 'OPEN';
CREATE INDEX IX_CashSession_store_date ON CashSession (storeID, businessDate);

-- Số tờ từng mệnh giá khi mở ca (OPENING) và kết ca (CLOSING).
CREATE TABLE CashSessionCount (
	sessionID varchar(50) NOT NULL,
	phase varchar(10) NOT NULL,
	denomination integer NOT NULL,
	quantity integer NOT NULL,
	CONSTRAINT PK_CashSessionCount PRIMARY KEY (sessionID, phase, denomination),
	CONSTRAINT CK_CashSessionCount_phase CHECK (phase IN ('OPENING', 'CLOSING')),
	CONSTRAINT CK_CashSessionCount_quantity CHECK (quantity >= 0),
	CONSTRAINT FK_CashSessionCount_session FOREIGN KEY (sessionID) REFERENCES CashSession (sessionID)
		ON DELETE CASCADE
);

-- 4) Nộp tiền giữa ca (rút bớt tiền khỏi két), quản lý xác nhận.
CREATE TABLE CashDrop (
	dropID varchar(50) NOT NULL,
	sessionID varchar(50) NOT NULL,
	createdAt timestamp(6) NOT NULL,
	createdBy varchar(255) NOT NULL,
	approvedBy varchar(255) NOT NULL,
	amount double precision NOT NULL,
	note varchar(500) NULL,
	CONSTRAINT PK_CashDrop PRIMARY KEY (dropID),
	CONSTRAINT CK_CashDrop_amount CHECK (amount > 0),
	CONSTRAINT FK_CashDrop_session FOREIGN KEY (sessionID) REFERENCES CashSession (sessionID),
	CONSTRAINT FK_CashDrop_createdBy FOREIGN KEY (createdBy) REFERENCES Employee (employeeID),
	CONSTRAINT FK_CashDrop_approvedBy FOREIGN KEY (approvedBy) REFERENCES Employee (employeeID)
);
CREATE INDEX IX_CashDrop_session ON CashDrop (sessionID);

CREATE TABLE CashDropCount (
	dropID varchar(50) NOT NULL,
	denomination integer NOT NULL,
	quantity integer NOT NULL,
	CONSTRAINT PK_CashDropCount PRIMARY KEY (dropID, denomination),
	CONSTRAINT CK_CashDropCount_quantity CHECK (quantity >= 0),
	CONSTRAINT FK_CashDropCount_drop FOREIGN KEY (dropID) REFERENCES CashDrop (dropID) ON DELETE CASCADE
);

-- 5) Kết toán ngày của cửa hàng: số liệu chốt lại tại thời điểm kết toán.
CREATE TABLE DayClose (
	dayCloseID varchar(50) NOT NULL,
	storeID varchar(255) NOT NULL,
	businessDate date NOT NULL,
	createdAt timestamp(6) NOT NULL,
	createdBy varchar(255) NOT NULL,
	billCount integer NOT NULL,
	cashSales double precision NOT NULL,
	atmSales double precision NOT NULL,
	cashExchange double precision NOT NULL,
	atmExchange double precision NOT NULL,
	drops double precision NOT NULL,
	varianceTotal double precision NOT NULL,
	cashToDeposit double precision NOT NULL,
	atmSettlement double precision NOT NULL,
	note varchar(500) NULL,
	CONSTRAINT PK_DayClose PRIMARY KEY (dayCloseID),
	CONSTRAINT UQ_DayClose_store_date UNIQUE (storeID, businessDate),
	CONSTRAINT FK_DayClose_store FOREIGN KEY (storeID) REFERENCES Store (storeID),
	CONSTRAINT FK_DayClose_createdBy FOREIGN KEY (createdBy) REFERENCES Employee (employeeID)
);

-- 6) Hoá đơn ghi cửa hàng lúc bán và ca thu ngân. Hoá đơn cũ: cửa hàng hiện tại của nhân viên bán, không có ca.
ALTER TABLE Bill
	ADD COLUMN storeID varchar(255) NULL CONSTRAINT FK_Bill_store REFERENCES Store (storeID),
	ADD COLUMN cashSessionID varchar(50) NULL CONSTRAINT FK_Bill_cashSession REFERENCES CashSession (sessionID);
UPDATE Bill b SET storeID = e.storeID
FROM Employee e
WHERE e.employeeID = b.employeeID AND b.storeID IS NULL;
CREATE INDEX IX_Bill_cashSession ON Bill (cashSessionID);

-- 7) Đơn đổi trả ghi cửa hàng lập đơn và ca thu tiền chênh lệch (khi khách trả thêm).
ALTER TABLE ReturnOrder
	ADD COLUMN storeID varchar(255) NULL CONSTRAINT FK_ReturnOrder_store REFERENCES Store (storeID),
	ADD COLUMN cashSessionID varchar(50) NULL CONSTRAINT FK_ReturnOrder_cashSession REFERENCES CashSession (sessionID);
UPDATE ReturnOrder r SET storeID = e.storeID
FROM Employee e
WHERE e.employeeID = r.employeeID AND r.storeID IS NULL;
CREATE INDEX IX_ReturnOrder_cashSession ON ReturnOrder (cashSessionID);

-- 8) Phiên đăng nhập: cửa hàng, máy, cách kết thúc. Phiên cũ còn mở quá một ngày coi như hết hạn
--    ("bây giờ" theo giờ Việt Nam như giờ ghi trong bảng; container CSDL chạy giờ UTC).
ALTER TABLE Shift
	ADD COLUMN storeID varchar(255) NULL CONSTRAINT FK_Shift_store REFERENCES Store (storeID),
	ADD COLUMN clientAddress varchar(64) NULL,
	ADD COLUMN endReason varchar(20) NULL,
	ADD COLUMN endedBy varchar(255) NULL CONSTRAINT FK_Shift_endedBy REFERENCES Employee (employeeID);
UPDATE Shift SET endedAt = startedAt + interval '12 hours', endReason = 'EXPIRED'
WHERE endedAt IS NULL AND startedAt < (now() AT TIME ZONE 'Asia/Ho_Chi_Minh') - interval '1 day';
CREATE INDEX IX_Shift_startedAt ON Shift (startedAt DESC);

-- 9) Quyền: CASH_REPORT (màn hình cũ) thành CASH_VIEW. Nhân viên bán hàng mở, kết ca bằng quyền bán hàng và đếm mù,
--    nên vai trò mẫu Nhân viên bán hàng không giữ quyền xem quỹ.
DELETE FROM RolePermission WHERE roleID = 'SALES_STAFF' AND permission = 'CASH_REPORT';
UPDATE RolePermission SET permission = 'CASH_VIEW' WHERE permission = 'CASH_REPORT';
UPDATE PermissionOverride SET permission = 'CASH_VIEW' WHERE permission = 'CASH_REPORT';

INSERT INTO RolePermission (roleID, permission)
SELECT r.roleID, v.p FROM Role r JOIN (VALUES
	('STORE_MANAGER', 'CASH_VIEW'), ('STORE_MANAGER', 'CASH_MANAGE'),
	('ACCOUNTANT', 'CASH_VIEW'), ('CHAIN_VIEWER', 'CASH_VIEW')) AS v(roleID, p) ON v.roleID = r.roleID
WHERE NOT EXISTS (SELECT 1 FROM RolePermission rp WHERE rp.roleID = r.roleID AND rp.permission = v.p);
