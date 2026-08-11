-- =============================================================================
-- V11 - Nhập sản phẩm từ Excel (giai đoạn 9)
-- Thiết kế: docs/nghiep-vu-nhap-san-pham-excel.md
-- =============================================================================

-- 1) ISBN và mã vạch của sản phẩm. Sản phẩm cũ chưa có (NULL), bổ sung dần ở màn hình Sản phẩm.
--    ISBN luôn lưu dạng ISBN-13 (ISBN-10 được đổi khi nhập); mã vạch là GTIN 8, 12, 13 hoặc 14 chữ số.
--    Không trùng giữa các sản phẩm (index unique bỏ qua NULL). Số kiểm tra do server kiểm tra.
ALTER TABLE Product ADD COLUMN isbn varchar(13) NULL;
ALTER TABLE Product ADD COLUMN barcode varchar(14) NULL;
ALTER TABLE Product ADD CONSTRAINT CK_Product_isbn CHECK (isbn ~ '^97[89][0-9]{10}$');
ALTER TABLE Product ADD CONSTRAINT CK_Product_barcode CHECK (barcode ~ '^([0-9]{8}|[0-9]{12,14})$');
CREATE UNIQUE INDEX UX_Product_isbn ON Product (isbn) WHERE isbn IS NOT NULL;
CREATE UNIQUE INDEX UX_Product_barcode ON Product (barcode) WHERE barcode IS NOT NULL;

-- 2) Lần nhập: file đã đọc và kiểm tra, chờ ghi trong 24 giờ. Lần nhập đã ghi được giữ lại để tra cứu
--    (ai đã thêm sản phẩm nào, từ file nào). File gốc và ảnh tạm nằm ở {omega.storage.dir}/imports/{importID}/.
CREATE TABLE ProductImport (
	importID varchar(20) NOT NULL,
	employeeID varchar(255) NOT NULL,
	fileName varchar(255) NOT NULL,
	sha256 char(64) NOT NULL,
	uploadedAt timestamp(6) NOT NULL,
	committedAt timestamp(6) NULL,
	status varchar(20) NOT NULL,
	totalRows integer NOT NULL,
	validRows integer NOT NULL,
	errorRows integer NOT NULL,
	skippedRows integer NOT NULL,
	warningRows integer NOT NULL,
	createdRows integer NOT NULL DEFAULT 0,
	failedRows integer NOT NULL DEFAULT 0,
	CONSTRAINT PK_ProductImport PRIMARY KEY (importID),
	CONSTRAINT FK_ProductImport_employee FOREIGN KEY (employeeID) REFERENCES Employee (employeeID),
	CONSTRAINT CK_ProductImport_status CHECK (status IN ('VALIDATED', 'COMMITTED', 'EXPIRED', 'CANCELLED')),
	CONSTRAINT CK_ProductImport_counts CHECK (totalRows >= 0 AND validRows >= 0 AND errorRows >= 0
		AND skippedRows >= 0 AND warningRows >= 0 AND createdRows >= 0 AND failedRows >= 0)
);
-- Dọn lần nhập quá hạn; tìm lần nhập trước của cùng một file.
CREATE INDEX IX_ProductImport_status ON ProductImport (status, uploadedAt);
CREATE INDEX IX_ProductImport_sha256 ON ProductImport (sha256);
-- Mã lần nhập NSP + ddMMyyyy + số thứ tự do DocumentIds sinh: tìm mã lớn nhất theo tiền tố bằng chỉ mục
-- text_pattern_ops (như các chứng từ ở V9).
CREATE INDEX IX_ProductImport_importID_pattern ON ProductImport (importID text_pattern_ops);

-- 3) Dòng của file nhập (mọi dòng có dữ liệu, kể cả dòng lỗi và dòng bỏ qua).
--    data: giá trị các ô đã chuẩn hoá ({"cells": {...}, "request": {...}}); errors, warnings: {cột: [thông báo]};
--    images: ảnh tạm đã kiểm tra theo thứ tự (ảnh đầu là ảnh chính); productID: sản phẩm đã có (SKIP) hoặc vừa thêm
--    (CREATED).
CREATE TABLE ProductImportRow (
	importID varchar(20) NOT NULL,
	sheet varchar(20) NOT NULL,
	rowNumber integer NOT NULL,
	kind varchar(20) NOT NULL,
	data jsonb NOT NULL,
	outcome varchar(20) NOT NULL,
	errors jsonb NULL,
	warnings jsonb NULL,
	productID varchar(255) NULL,
	images jsonb NULL,
	CONSTRAINT PK_ProductImportRow PRIMARY KEY (importID, sheet, rowNumber),
	CONSTRAINT FK_ProductImportRow_import FOREIGN KEY (importID) REFERENCES ProductImport (importID)
		ON DELETE CASCADE,
	CONSTRAINT FK_ProductImportRow_product FOREIGN KEY (productID) REFERENCES Product (productID),
	CONSTRAINT CK_ProductImportRow_kind CHECK (kind IN ('BOOK', 'STATIONERY')),
	CONSTRAINT CK_ProductImportRow_outcome CHECK (outcome IN ('CREATE', 'SKIP', 'ERROR', 'CREATED', 'FAILED'))
);
CREATE INDEX IX_ProductImportRow_product ON ProductImportRow (productID) WHERE productID IS NOT NULL;

-- 4) Quyền nhập sản phẩm từ Excel (danh mục, toàn chuỗi). Quản trị hệ thống có mọi quyền; vai trò mẫu Cửa hàng
--    trưởng được thêm. Nhân viên bán hàng vẫn thêm tay được (PRODUCT_EDIT) nhưng không nhập hàng loạt.
INSERT INTO RolePermission (roleID, permission)
SELECT r.roleID, v.p FROM Role r JOIN (VALUES
	('STORE_MANAGER', 'PRODUCT_IMPORT')) AS v(roleID, p) ON v.roleID = r.roleID
WHERE NOT EXISTS (SELECT 1 FROM RolePermission rp WHERE rp.roleID = r.roleID AND rp.permission = v.p);

-- 5) Khoá so tên khi cảnh báo "có thể trùng" (tên, tác giả, nhà xuất bản): omega_fold rồi bỏ khoảng trắng hai đầu,
--    gộp khoảng trắng liên tiếp. Dùng cho cả giá trị trong CSDL lẫn giá trị trong file, để hai bên gấp cùng một cách
--    (unaccent đổi cả ø, æ, ß... mà Java không đổi).
CREATE FUNCTION omega_name_key(text) RETURNS text
	LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
	AS $$ SELECT regexp_replace(btrim(omega_fold($1)), '\s+', ' ', 'g') $$;
