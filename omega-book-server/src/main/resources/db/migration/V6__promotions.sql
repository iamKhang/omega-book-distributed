-- =============================================================================
-- V6 - Khuyến mãi làm lại theo thực tế (giai đoạn 6)
-- Thiết kế: docs/nghiep-vu-khuyen-mai.md
-- =============================================================================

-- 1) Thông tin chương trình.
--    status: DRAFT (nháp), ACTIVE (đã kích hoạt, hiệu lực theo ngày), STOPPED (dừng sớm, hiệu lực ngay).
--    discountMethod: PERCENT, PRICE, FIXED_PRICE (đồng giá). Cột cũ typeDiscount (0 = %, 1 = tiền) vẫn được ghi
--    cho các màn hình RMI còn đọc bảng này.
--    membersOnly: khuyến mãi hoá đơn chỉ dành cho thành viên; condition (hạng tối thiểu) chỉ có nghĩa khi = 1.
ALTER TABLE Promotion ADD
	name nvarchar(200) NULL,
	description nvarchar(500) NULL,
	status varchar(20) NOT NULL CONSTRAINT DF_Promotion_status DEFAULT 'ACTIVE',
	discountMethod varchar(20) NULL,
	maxDiscount float(53) NULL,
	minSubtotal float(53) NOT NULL CONSTRAINT DF_Promotion_minSubtotal DEFAULT 0,
	membersOnly bit NOT NULL CONSTRAINT DF_Promotion_membersOnly DEFAULT 0,
	excludeDiscountedItems bit NOT NULL CONSTRAINT DF_Promotion_excludeDiscounted DEFAULT 0,
	allowReturns bit NOT NULL CONSTRAINT DF_Promotion_allowReturns DEFAULT 0,
	allStores bit NOT NULL CONSTRAINT DF_Promotion_allStores DEFAULT 1,
	createdAt datetime2(6) NULL,
	stoppedAt datetime2(6) NULL,
	stoppedBy varchar(255) NULL,
	stopReason nvarchar(500) NULL;
GO

-- Chương trình cũ: tên = mã, áp dụng toàn chuỗi, không cho đổi trả (quy tắc mới, chỉ ảnh hưởng hoá đơn bán sau
-- khi cập nhật). Khuyến mãi hoá đơn cũ đều theo hạng thành viên nên giữ "chỉ thành viên": khách lẻ vẫn không được.
UPDATE Promotion
SET name = promotionID,
	discountMethod = CASE WHEN typeDiscount = 1 THEN 'PRICE' ELSE 'PERCENT' END,
	membersOnly = CASE WHEN promotionType = 'PromotionForOrder' THEN 1 ELSE 0 END;
GO

ALTER TABLE Promotion ALTER COLUMN name nvarchar(200) NOT NULL;
ALTER TABLE Promotion ALTER COLUMN discountMethod varchar(20) NOT NULL;
ALTER TABLE Promotion ADD
	CONSTRAINT CK_Promotion_status CHECK (status IN ('DRAFT', 'ACTIVE', 'STOPPED')),
	CONSTRAINT CK_Promotion_discountMethod CHECK (discountMethod IN ('PERCENT', 'PRICE', 'FIXED_PRICE')),
	CONSTRAINT FK_Promotion_stoppedBy FOREIGN KEY (stoppedBy) REFERENCES Employee (employeeID);
GO

-- 2) Cửa hàng áp dụng khi allStores = 0.
CREATE TABLE PromotionStore (
	promotionID varchar(255) NOT NULL,
	storeID varchar(255) NOT NULL,
	CONSTRAINT PK_PromotionStore PRIMARY KEY (promotionID, storeID),
	CONSTRAINT FK_PromotionStore_promotion FOREIGN KEY (promotionID) REFERENCES Promotion (promotionID)
		ON DELETE CASCADE,
	CONSTRAINT FK_PromotionStore_store FOREIGN KEY (storeID) REFERENCES Store (storeID)
);

-- 3) Lịch sử thao tác trên chương trình (tạo, sửa, kích hoạt, dừng).
CREATE TABLE PromotionLog (
	logID bigint IDENTITY(1, 1) NOT NULL,
	promotionID varchar(255) NOT NULL,
	createdAt datetime2(6) NOT NULL,
	employeeID varchar(255) NULL,
	action varchar(20) NOT NULL,
	detail nvarchar(1000) NULL,
	CONSTRAINT PK_PromotionLog PRIMARY KEY (logID),
	CONSTRAINT FK_PromotionLog_promotion FOREIGN KEY (promotionID) REFERENCES Promotion (promotionID)
		ON DELETE CASCADE,
	CONSTRAINT FK_PromotionLog_employee FOREIGN KEY (employeeID) REFERENCES Employee (employeeID)
);
CREATE INDEX IX_PromotionLog_promotion ON PromotionLog (promotionID, createdAt);
GO

-- 4) Mỗi dòng hoá đơn ghi khuyến mãi sản phẩm đã áp dụng và dòng đó có được đổi trả không.
--    Hoá đơn bán trước khi cập nhật: promotionID NULL, returnable = 1 (đổi trả như cũ).
ALTER TABLE OrderDetail ADD
	promotionID varchar(255) NULL,
	returnable bit NOT NULL CONSTRAINT DF_OrderDetail_returnable DEFAULT 1,
	CONSTRAINT FK_OrderDetail_promotion FOREIGN KEY (promotionID) REFERENCES Promotion (promotionID);
GO
