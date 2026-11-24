-- V18: dấu vết của bộ sinh dữ liệu mẫu (docs/du-lieu-mau.md).
--
-- Bộ sinh dữ liệu mẫu (OMEGA_DEMO_DATA=true) chỉ chạy một lần trên CSDL chưa có hoá đơn. Bảng này ghi lại lần chạy
-- đó: có dòng rồi thì các lần khởi động sau không sinh nữa. Trạng thái STARTED còn lại sau khi máy chủ dừng giữa
-- chừng nghĩa là dữ liệu mẫu dở dang: máy chủ không tự sinh tiếp, người quản trị xoá CSDL rồi chạy lại.
-- Máy chủ không bật dữ liệu mẫu thì bảng luôn trống.
CREATE TABLE DemoDataRun (
	runID int NOT NULL,
	status varchar(20) NOT NULL,
	startedAt timestamp(6) NOT NULL,
	finishedAt timestamp(6) NULL,
	scale double precision NOT NULL,
	firstDay date NOT NULL,
	lastDay date NOT NULL,
	summary text NULL,
	CONSTRAINT PK_DemoDataRun PRIMARY KEY (runID),
	CONSTRAINT CK_DemoDataRun_single CHECK (runID = 1),
	CONSTRAINT CK_DemoDataRun_status CHECK (status IN ('STARTED', 'COMPLETED', 'FAILED'))
);
