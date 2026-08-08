-- =============================================================================
-- V5 - Phân quyền theo vai trò, có phạm vi cửa hàng (giai đoạn 5)
-- Thiết kế: docs/phan-quyen.md
-- =============================================================================

-- 1) Vai trò = một tập quyền. Quyền lưu bằng tên hằng của enum Permission.
--    isAdmin = Quản trị hệ thống: mọi quyền, không lưu trong RolePermission, không sửa, xoá được.
CREATE TABLE Role (
	roleID varchar(20) NOT NULL,
	name nvarchar(100) NOT NULL,
	description nvarchar(500) NULL,
	isAdmin bit NOT NULL CONSTRAINT DF_Role_isAdmin DEFAULT 0,
	CONSTRAINT PK_Role PRIMARY KEY (roleID),
	CONSTRAINT UQ_Role_name UNIQUE (name)
);

CREATE TABLE RolePermission (
	roleID varchar(20) NOT NULL,
	permission varchar(50) NOT NULL,
	CONSTRAINT PK_RolePermission PRIMARY KEY (roleID, permission),
	CONSTRAINT FK_RolePermission_role FOREIGN KEY (roleID) REFERENCES Role (roleID) ON DELETE CASCADE
);

-- 2) Phân công: nhân viên giữ vai trò tại một cửa hàng, hoặc toàn chuỗi (storeID NULL).
--    Chỉ mục duy nhất của SQL Server coi các NULL là trùng nhau: mỗi vai trò chỉ phân công toàn chuỗi một lần.
CREATE TABLE RoleAssignment (
	assignmentID bigint IDENTITY(1, 1) NOT NULL,
	employeeID varchar(255) NOT NULL,
	roleID varchar(20) NOT NULL,
	storeID varchar(255) NULL,
	CONSTRAINT PK_RoleAssignment PRIMARY KEY (assignmentID),
	CONSTRAINT FK_RoleAssignment_employee FOREIGN KEY (employeeID) REFERENCES Employee (employeeID),
	CONSTRAINT FK_RoleAssignment_role FOREIGN KEY (roleID) REFERENCES Role (roleID),
	CONSTRAINT FK_RoleAssignment_store FOREIGN KEY (storeID) REFERENCES Store (storeID)
);
CREATE UNIQUE INDEX UX_RoleAssignment ON RoleAssignment (employeeID, roleID, storeID);

-- 3) Quyền lẻ: cộng (isGrant = 1) hoặc trừ (0) một quyền cho riêng một nhân viên; trừ thắng cộng.
CREATE TABLE PermissionOverride (
	overrideID bigint IDENTITY(1, 1) NOT NULL,
	employeeID varchar(255) NOT NULL,
	permission varchar(50) NOT NULL,
	storeID varchar(255) NULL,
	isGrant bit NOT NULL,
	CONSTRAINT PK_PermissionOverride PRIMARY KEY (overrideID),
	CONSTRAINT FK_PermissionOverride_employee FOREIGN KEY (employeeID) REFERENCES Employee (employeeID),
	CONSTRAINT FK_PermissionOverride_store FOREIGN KEY (storeID) REFERENCES Store (storeID)
);
CREATE UNIQUE INDEX UX_PermissionOverride ON PermissionOverride (employeeID, permission, storeID);

-- 4) Nhật ký phân quyền. Không có khoá ngoại tới Role: vai trò bị xoá vẫn giữ được dòng nhật ký (roleName).
CREATE TABLE AccessAudit (
	auditID bigint IDENTITY(1, 1) NOT NULL,
	createdAt datetime2(6) NOT NULL,
	actorID varchar(255) NULL,
	action varchar(40) NOT NULL,
	employeeID varchar(255) NULL,
	roleID varchar(20) NULL,
	roleName nvarchar(100) NULL,
	detail nvarchar(max) NOT NULL,
	CONSTRAINT PK_AccessAudit PRIMARY KEY (auditID)
);
CREATE INDEX IX_AccessAudit_createdAt ON AccessAudit (createdAt DESC);
CREATE INDEX IX_AccessAudit_employee ON AccessAudit (employeeID, createdAt DESC);
GO

-- 5) Vai trò mẫu. Quyền của từng vai trò giống hệt luật cũ (SecurityConfig, menu client của giai đoạn 4).
INSERT INTO Role (roleID, name, description, isAdmin) VALUES
	('ADMIN', N'Quản trị hệ thống', N'Mọi quyền ở mọi cửa hàng. Chỉ phân công ở phạm vi toàn chuỗi.', 1),
	('STORE_MANAGER', N'Cửa hàng trưởng', N'Điều hành một cửa hàng: bán hàng, nhập hàng, kho, nhân viên của cửa hàng.', 0),
	('SALES_STAFF', N'Nhân viên bán hàng', N'Bán hàng, đổi trả, nhận hàng và đếm kiểm kê tại cửa hàng.', 0),
	('ACCOUNTANT', N'Kế toán', N'Xem chứng từ, hoàn tiền cho khách, trả nợ nhà cung cấp.', 0),
	('WAREHOUSE', N'Thủ kho', N'Nhận hàng, trả hàng nhà cung cấp, chuyển kho, đếm kiểm kê, xuất huỷ.', 0),
	('CHAIN_VIEWER', N'Xem toàn chuỗi', N'Chỉ xem chứng từ kho, tồn kho, nhân viên. Thường phân công ở phạm vi toàn chuỗi.', 0);

INSERT INTO RolePermission (roleID, permission)
SELECT 'STORE_MANAGER', p FROM (VALUES
	('SALE_CREATE'), ('BILL_VIEW'), ('RETURN_VIEW'), ('RETURN_CREATE'), ('RETURN_APPROVE'),
	('PRODUCT_EDIT'), ('CUSTOMER_EDIT'), ('SUPPLIER_EDIT'), ('BRAND_EDIT'),
	('PURCHASE_ORDER_VIEW'), ('PURCHASE_ORDER_MANAGE'), ('GOODS_RECEIPT_VIEW'), ('GOODS_RECEIPT_CREATE'),
	('SUPPLIER_RETURN_VIEW'), ('SUPPLIER_RETURN_CREATE'), ('PAYABLE_VIEW'),
	('STOCK_VIEW'), ('STOCK_LEVEL_EDIT'), ('TRANSFER_VIEW'), ('TRANSFER_CREATE'), ('TRANSFER_RECEIVE'),
	('TRANSFER_CANCEL'), ('STOCKTAKE_VIEW'), ('STOCKTAKE_OPEN'), ('STOCKTAKE_COUNT'), ('STOCKTAKE_BALANCE'),
	('WRITE_OFF_VIEW'), ('WRITE_OFF_CREATE'),
	('EMPLOYEE_VIEW'), ('EMPLOYEE_MANAGE'), ('ACCESS_ASSIGN'),
	('PROMOTION_MANAGE'), ('STATISTICS_VIEW'), ('CASH_REPORT'), ('SHIFT_VIEW')) AS v(p);

INSERT INTO RolePermission (roleID, permission)
SELECT 'SALES_STAFF', p FROM (VALUES
	('SALE_CREATE'), ('BILL_VIEW'), ('RETURN_VIEW'), ('RETURN_CREATE'), ('RETURN_APPROVE'),
	('PRODUCT_EDIT'), ('CUSTOMER_EDIT'), ('BRAND_EDIT'),
	('PURCHASE_ORDER_VIEW'), ('GOODS_RECEIPT_VIEW'), ('GOODS_RECEIPT_CREATE'),
	('STOCK_VIEW'), ('TRANSFER_VIEW'), ('TRANSFER_RECEIVE'), ('STOCKTAKE_VIEW'), ('STOCKTAKE_COUNT'),
	('STATISTICS_VIEW'), ('CASH_REPORT')) AS v(p);

INSERT INTO RolePermission (roleID, permission)
SELECT 'ACCOUNTANT', p FROM (VALUES
	('BILL_VIEW'), ('RETURN_VIEW'), ('REFUND_PROCESS'),
	('PURCHASE_ORDER_VIEW'), ('GOODS_RECEIPT_VIEW'), ('SUPPLIER_RETURN_VIEW'), ('PAYABLE_VIEW'), ('PAYABLE_PAY'),
	('STOCK_VIEW'), ('WRITE_OFF_VIEW')) AS v(p);

INSERT INTO RolePermission (roleID, permission)
SELECT 'WAREHOUSE', p FROM (VALUES
	('PURCHASE_ORDER_VIEW'), ('GOODS_RECEIPT_VIEW'), ('GOODS_RECEIPT_CREATE'),
	('SUPPLIER_RETURN_VIEW'), ('SUPPLIER_RETURN_CREATE'),
	('STOCK_VIEW'), ('TRANSFER_VIEW'), ('TRANSFER_CREATE'), ('TRANSFER_RECEIVE'),
	('STOCKTAKE_VIEW'), ('STOCKTAKE_COUNT'), ('WRITE_OFF_VIEW'), ('WRITE_OFF_CREATE')) AS v(p);

INSERT INTO RolePermission (roleID, permission)
SELECT 'CHAIN_VIEWER', p FROM (VALUES
	('PURCHASE_ORDER_VIEW'), ('GOODS_RECEIPT_VIEW'), ('SUPPLIER_RETURN_VIEW'), ('STOCK_VIEW'),
	('TRANSFER_VIEW'), ('STOCKTAKE_VIEW'), ('WRITE_OFF_VIEW'), ('EMPLOYEE_VIEW')) AS v(p);
GO

-- 6) Phân công theo chức danh cũ (cột Employee.role), để quyền giống hệt trước khi cập nhật:
--    - Cửa hàng trưởng: "Cửa hàng trưởng" tại cửa hàng gốc + "Xem toàn chuỗi" (trước đây xem được mọi cửa hàng);
--    - Kế toán: "Kế toán" toàn chuỗi;
--    - còn lại (kể cả chức danh lạ, như EmployeeRole.fromLegacy cũ): "Nhân viên bán hàng" tại cửa hàng gốc.
--    So khớp không phân biệt hoa thường và dấu. Không ai được gán Quản trị: xem OMEGA_BOOTSTRAP_ADMIN.
INSERT INTO RoleAssignment (employeeID, roleID, storeID)
SELECT employeeID, 'STORE_MANAGER', storeID FROM Employee
WHERE storeID IS NOT NULL
	AND (LTRIM(RTRIM(role)) COLLATE Latin1_General_CI_AI = N'Cửa Hàng Trưởng' OR LTRIM(RTRIM(role)) = 'STORE_MANAGER');

INSERT INTO RoleAssignment (employeeID, roleID, storeID)
SELECT employeeID, 'CHAIN_VIEWER', NULL FROM Employee
WHERE LTRIM(RTRIM(role)) COLLATE Latin1_General_CI_AI = N'Cửa Hàng Trưởng' OR LTRIM(RTRIM(role)) = 'STORE_MANAGER';

INSERT INTO RoleAssignment (employeeID, roleID, storeID)
SELECT employeeID, 'ACCOUNTANT', NULL FROM Employee
WHERE LTRIM(RTRIM(role)) COLLATE Latin1_General_CI_AI = N'Kế Toán' OR LTRIM(RTRIM(role)) = 'ACCOUNTANT';

INSERT INTO RoleAssignment (employeeID, roleID, storeID)
SELECT employeeID, 'SALES_STAFF', storeID FROM Employee
WHERE storeID IS NOT NULL
	AND NOT (ISNULL(LTRIM(RTRIM(role)), '') COLLATE Latin1_General_CI_AI IN (N'Cửa Hàng Trưởng', N'Kế Toán')
		OR ISNULL(LTRIM(RTRIM(role)), '') IN ('STORE_MANAGER', 'ACCOUNTANT'));
