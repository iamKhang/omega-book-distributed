-- =============================================================================
-- V15: thanh toán qua cổng (PayOS chuyển khoản VietQR, ví MoMo).
-- Thông tin kết nối cổng (client id, khoá, secret) KHÔNG nằm trong CSDL: chỉ đọc từ biến môi trường của server.
-- =============================================================================

-- 1) Hình thức thanh toán của hoá đơn: tên hằng PaymentMethod. Bill.payment (boolean cũ) từ nay nghĩa là "không phải
--    tiền mặt", để mọi chỗ cũ chỉ phân biệt tiền mặt / không tiền mặt vẫn đúng (két chỉ nhận tiền mặt).
ALTER TABLE Bill ADD COLUMN paymentMethod varchar(16) NULL;
UPDATE Bill SET paymentMethod = CASE WHEN payment THEN 'ATM' ELSE 'CASH' END;
ALTER TABLE Bill ALTER COLUMN paymentMethod SET NOT NULL,
	ADD CONSTRAINT CK_Bill_paymentMethod CHECK (paymentMethod IN ('CASH', 'ATM', 'PAYOS', 'MOMO')),
	ADD CONSTRAINT CK_Bill_payment_matches CHECK (payment = (paymentMethod <> 'CASH'));

-- Câu INSERT/UPDATE chỉ ghi cột cũ (dữ liệu nạp bằng tay, công cụ cũ): điền theo Bill.payment.
CREATE FUNCTION omega_bill_payment_method() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
	IF NEW.paymentMethod IS NULL THEN
		NEW.paymentMethod := CASE WHEN NEW.payment THEN 'ATM' ELSE 'CASH' END;
	END IF;
	RETURN NEW;
END $$;
CREATE TRIGGER TR_Bill_payment_method BEFORE INSERT OR UPDATE ON Bill
	FOR EACH ROW EXECUTE FUNCTION omega_bill_payment_method();

-- 2) Kết toán ngày tách tiền thu qua cổng (không vào két, không đối soát với máy POS ngân hàng).
ALTER TABLE DayClose
	ADD COLUMN payosSales double precision NOT NULL DEFAULT 0,
	ADD COLUMN momoSales double precision NOT NULL DEFAULT 0;

-- 3) Mỗi lần tạo mã QR là một dòng. Giỏ hàng lúc tạo mã được giữ nguyên văn (checkoutRequest, JSON) để khi cổng báo
--    đã nhận tiền thì server tạo hoá đơn đúng như thu ngân thấy, kể cả khi máy quầy đã tắt.
--    orderCode: số nguyên gửi PayOS (duy nhất mãi mãi với cổng nên lấy theo thời gian, không theo bộ đếm của CSDL);
--    providerOrderId: mã đơn gửi cổng (PayOS: orderCode dạng chữ, MoMo: orderId).
CREATE TABLE PaymentAttempt (
	attemptID varchar(50) NOT NULL,
	provider varchar(16) NOT NULL,
	orderCode bigint NOT NULL,
	providerOrderID varchar(64) NOT NULL,
	providerRef varchar(100) NULL,
	providerTransactionID varchar(100) NULL,
	status varchar(16) NOT NULL,
	amount double precision NOT NULL,
	paidAmount double precision NULL,
	description varchar(100) NOT NULL,
	qrCode text NULL,
	checkoutUrl varchar(1000) NULL,
	deeplink varchar(1000) NULL,
	sandbox boolean NOT NULL DEFAULT false,
	storeID varchar(255) NOT NULL,
	registerID varchar(50) NOT NULL,
	cashSessionID varchar(50) NOT NULL,
	employeeID varchar(255) NOT NULL,
	draftID varchar(255) NULL,
	checkoutRequest text NOT NULL,
	createdAt timestamp(6) NOT NULL,
	expiresAt timestamp(6) NOT NULL,
	paidAt timestamp(6) NULL,
	closedAt timestamp(6) NULL,
	lastCheckedAt timestamp(6) NULL,
	orderID varchar(255) NULL,
	payer varchar(300) NULL,
	failureMessage varchar(500) NULL,
	manualConfirmedBy varchar(255) NULL,
	manualConfirmedAt timestamp(6) NULL,
	manualNote varchar(700) NULL,
	issue varchar(30) NULL,
	issueDetail varchar(1000) NULL,
	issueAt timestamp(6) NULL,
	resolvedBy varchar(255) NULL,
	resolvedAt timestamp(6) NULL,
	resolutionNote varchar(500) NULL,
	CONSTRAINT PK_PaymentAttempt PRIMARY KEY (attemptID),
	CONSTRAINT UQ_PaymentAttempt_order UNIQUE (provider, providerOrderID),
	CONSTRAINT UQ_PaymentAttempt_orderCode UNIQUE (provider, orderCode),
	-- Một hoá đơn chỉ từ một lần thanh toán: không bao giờ tạo hai hoá đơn cho một lần trả tiền và ngược lại.
	CONSTRAINT UQ_PaymentAttempt_bill UNIQUE (orderID),
	CONSTRAINT CK_PaymentAttempt_provider CHECK (provider IN ('PAYOS', 'MOMO')),
	CONSTRAINT CK_PaymentAttempt_status CHECK (status IN ('PENDING', 'PAID', 'CANCELLED', 'EXPIRED', 'FAILED')),
	CONSTRAINT CK_PaymentAttempt_issue CHECK (issue IS NULL OR issue IN ('LATE_PAYMENT', 'AMOUNT_MISMATCH',
		'ORDER_NOT_CREATED', 'ALREADY_COMPLETED', 'MANUAL_CONFIRMED', 'REFUND_FAILED')),
	CONSTRAINT FK_PaymentAttempt_store FOREIGN KEY (storeID) REFERENCES Store (storeID),
	CONSTRAINT FK_PaymentAttempt_register FOREIGN KEY (registerID) REFERENCES Register (registerID),
	CONSTRAINT FK_PaymentAttempt_session FOREIGN KEY (cashSessionID) REFERENCES CashSession (sessionID),
	CONSTRAINT FK_PaymentAttempt_employee FOREIGN KEY (employeeID) REFERENCES Employee (employeeID),
	CONSTRAINT FK_PaymentAttempt_bill FOREIGN KEY (orderID) REFERENCES Bill (orderID),
	CONSTRAINT FK_PaymentAttempt_manual FOREIGN KEY (manualConfirmedBy) REFERENCES Employee (employeeID),
	CONSTRAINT FK_PaymentAttempt_resolvedBy FOREIGN KEY (resolvedBy) REFERENCES Employee (employeeID)
);
-- Không có khoá ngoại tới đơn tạm: đơn tạm bị xoá khi thanh toán, dòng này vẫn giữ mã để đối soát.
-- Mã TT + ddMMyyyy + số thứ tự do DocumentIds sinh (như V9, V12).
CREATE INDEX IX_PaymentAttempt_attemptID_pattern ON PaymentAttempt (attemptID text_pattern_ops);
CREATE INDEX IX_PaymentAttempt_pending ON PaymentAttempt (status, expiresAt) WHERE status = 'PENDING';
CREATE INDEX IX_PaymentAttempt_session ON PaymentAttempt (cashSessionID, status);
CREATE INDEX IX_PaymentAttempt_draft ON PaymentAttempt (draftID) WHERE draftID IS NOT NULL;
CREATE INDEX IX_PaymentAttempt_createdAt ON PaymentAttempt (createdAt DESC);
CREATE INDEX IX_PaymentAttempt_issue ON PaymentAttempt (issueAt DESC) WHERE issue IS NOT NULL AND resolvedAt IS NULL;

-- 4) Nhật ký mọi lần gọi cổng và cổng gọi về (cả lời gọi chữ kí sai, mã đơn lạ). Chỉ thêm, không sửa. Nội dung đã bỏ
--    chữ kí, khoá; không có khoá ngoại để không mất dòng nào.
CREATE TABLE PaymentEvent (
	eventID bigint GENERATED BY DEFAULT AS IDENTITY NOT NULL,
	attemptID varchar(50) NULL,
	refundID bigint NULL,
	provider varchar(16) NOT NULL,
	kind varchar(20) NOT NULL,
	outcome varchar(30) NOT NULL,
	httpStatus integer NULL,
	resultCode varchar(40) NULL,
	message varchar(1000) NULL,
	employeeID varchar(255) NULL,
	remoteAddress varchar(100) NULL,
	payload text NULL,
	at timestamp(6) NOT NULL,
	CONSTRAINT PK_PaymentEvent PRIMARY KEY (eventID)
);
CREATE INDEX IX_PaymentEvent_attempt ON PaymentEvent (attemptID, eventID);
CREATE INDEX IX_PaymentEvent_at ON PaymentEvent (at DESC);

-- 5) Hoàn tiền của giao dịch cổng: theo đơn đổi trả (returnOrderID), hoặc hoàn cả giao dịch không thành hoá đơn.
--    providerRefundID: mã đơn hoàn gửi cổng (MoMo: orderId mới, duy nhất); MANUAL = cổng không có API hoàn (PayOS),
--    nhân viên chuyển khoản tay.
CREATE TABLE GatewayRefund (
	refundID bigint GENERATED BY DEFAULT AS IDENTITY NOT NULL,
	attemptID varchar(50) NOT NULL,
	returnOrderID varchar(255) NULL,
	provider varchar(16) NOT NULL,
	amount double precision NOT NULL,
	status varchar(16) NOT NULL,
	providerRefundID varchar(64) NOT NULL,
	providerTransactionID varchar(100) NULL,
	message varchar(500) NULL,
	createdBy varchar(255) NULL,
	createdAt timestamp(6) NOT NULL,
	completedAt timestamp(6) NULL,
	lastCheckedAt timestamp(6) NULL,
	CONSTRAINT PK_GatewayRefund PRIMARY KEY (refundID),
	CONSTRAINT UQ_GatewayRefund_provider UNIQUE (provider, providerRefundID),
	CONSTRAINT CK_GatewayRefund_status CHECK (status IN ('PENDING', 'SUCCEEDED', 'FAILED', 'MANUAL', 'DONE_MANUALLY')),
	CONSTRAINT CK_GatewayRefund_amount CHECK (amount > 0),
	CONSTRAINT FK_GatewayRefund_attempt FOREIGN KEY (attemptID) REFERENCES PaymentAttempt (attemptID),
	CONSTRAINT FK_GatewayRefund_return FOREIGN KEY (returnOrderID) REFERENCES ReturnOrder (returnOrderID),
	CONSTRAINT FK_GatewayRefund_createdBy FOREIGN KEY (createdBy) REFERENCES Employee (employeeID)
);
CREATE INDEX IX_GatewayRefund_attempt ON GatewayRefund (attemptID);
CREATE UNIQUE INDEX UX_GatewayRefund_return ON GatewayRefund (returnOrderID) WHERE returnOrderID IS NOT NULL;
CREATE INDEX IX_GatewayRefund_pending ON GatewayRefund (status) WHERE status = 'PENDING';

-- 6) Quyền mới (Quản trị ngầm có mọi quyền): đối soát cho cửa hàng trưởng, kế toán; xác nhận tay cho cửa hàng trưởng.
INSERT INTO RolePermission (roleID, permission)
SELECT r.roleID, v.p FROM Role r JOIN (VALUES
	('STORE_MANAGER', 'PAYMENT_RECONCILE'),
	('STORE_MANAGER', 'PAYMENT_MANUAL_CONFIRM'),
	('ACCOUNTANT', 'PAYMENT_RECONCILE')) AS v(roleID, p) ON v.roleID = r.roleID
WHERE NOT EXISTS (SELECT 1 FROM RolePermission rp WHERE rp.roleID = r.roleID AND rp.permission = v.p);
