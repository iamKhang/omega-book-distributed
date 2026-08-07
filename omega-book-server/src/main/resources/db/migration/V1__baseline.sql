-- =============================================================================
-- V1 - Baseline: schema của hệ thống cũ (Hibernate 6.4 + hbm2ddl=update), viết cho PostgreSQL
-- =============================================================================
-- Hệ thống cũ (server RMI, omega-book-source) chạy trên SQL Server; bảng do Hibernate sinh từ entity.
-- Script này tạo lại đúng các bảng đó trên PostgreSQL: cùng tên bảng, tên cột, kiểu tương đương
-- (bit -> boolean, float(53) -> double precision, nvarchar(max) -> text, nvarchar(n)/varchar(n) -> varchar(n),
-- datetime2(6) -> timestamp(6), varbinary(max) -> bytea), cùng NULL/NOT NULL, khoá, ràng buộc.
--
-- * CSDL PostgreSQL luôn được tạo từ trống, theo một trong hai cách:
--   - Flyway chạy lần lượt V1, V2, ... (server mới, máy dev, integration test);
--   - công cụ chuyển dữ liệu một lần từ CSDL SQL Server cũ: chạy migration PostgreSQL tới đúng phiên bản N
--     của CSDL nguồn (V1 = hệ thống cũ chưa cập nhật), chép dữ liệu từng bảng rồi migrate tiếp tới bản mới nhất.
--   Vì vậy ở MỌI phiên bản N, schema PostgreSQL phải giống schema SQL Server sau V1..N, và không dùng
--   baseline-on-migrate.
-- * Tên bảng, cột không đặt trong ngoặc kép: PostgreSQL chuyển về chữ thường (productID -> productid),
--   khớp với tên Hibernate sinh ra (cũng không có ngoặc kép).
-- * Mọi ràng buộc, chỉ mục đều có tên cố định. Khoá chính, CHECK của hệ thống cũ do SQL Server tự đặt tên;
--   ở đây đặt PK_<Bảng>, CK_<Bảng>_<cột> để migration sau xoá được theo tên.
-- * Hàm omega_fold: bỏ dấu tiếng Việt (kể cả đ/Đ) và chuyển chữ thường, dùng cho tìm kiếm không phân biệt
--   hoa thường và dấu (omega_fold(cột) LIKE omega_fold(:mẫu)) và cho V5 (so khớp chức danh cũ).
--
-- Mọi thay đổi schema về sau phải viết thành migration mới (V2__..., V3__...),
-- không chỉnh sửa file này.
-- =============================================================================

-- Tiện ích unaccent là "trusted": chủ CSDL tự tạo được, không cần superuser.
-- Ghi rõ SCHEMA public: không ghi thì tiện ích vào schema ĐẦU TIÊN của search_path (ví dụ schema trùng tên tài khoản
-- "$user"), còn omega_fold bên dưới gọi public.unaccent. Nếu tiện ích đã được tạo sẵn ở schema khác (IF NOT EXISTS
-- khi đó không làm gì) thì dừng với thông báo rõ ràng.
CREATE EXTENSION IF NOT EXISTS unaccent SCHEMA public;
DO $$
DECLARE
	ext_schema text := (SELECT extnamespace::regnamespace::text FROM pg_extension WHERE extname = 'unaccent');
BEGIN
	IF ext_schema IS DISTINCT FROM 'public' THEN
		RAISE EXCEPTION 'Tiện ích unaccent đang nằm ở schema "%", cần nằm ở schema public. Chủ CSDL chạy DROP EXTENSION unaccent; (hoặc superuser chạy ALTER EXTENSION unaccent SET SCHEMA public;) rồi chạy lại.', ext_schema;
	END IF;
END $$;

-- Ghi rõ schema của unaccent và từ điển để hàm dùng được trong biểu thức chỉ mục (không phụ thuộc search_path).
-- Gấp được cả chuỗi NFC (chữ dựng sẵn) lẫn NFD (chữ + dấu tổ hợp): unaccent bỏ luôn các dấu tổ hợp.
CREATE FUNCTION omega_fold(text) RETURNS text
	LANGUAGE sql IMMUTABLE STRICT PARALLEL SAFE
	AS $$ SELECT lower(public.unaccent('public.unaccent'::regdictionary, $1)) $$;


create table Account (
    employeeID varchar(255) not null,
    password varchar(255),
    constraint PK_Account primary key (employeeID)
);

create table AcountingVoucher (
    difference double precision not null,
    payViaATM double precision not null,
    sale double precision not null,
    withDraw double precision not null,
    createdDate timestamp(6),
    endedDate timestamp(6),
    accountingVoucherID varchar(255) not null,
    cashCountSheetID varchar(255),
    constraint PK_AcountingVoucher primary key (accountingVoucherID)
);

create table Bill (
    moneyGiven double precision not null,
    payment boolean not null,
    status boolean not null,
    subTotal double precision not null,
    totalDue double precision not null,
    orderAt timestamp(6),
    accountingVoucherID varchar(255),
    customerID varchar(255),
    employeeID varchar(255),
    orderID varchar(255) not null,
    promotionID varchar(255),
    constraint PK_Bill primary key (orderID)
);

create table Brand (
    brandID varchar(255) not null,
    country text,
    name text,
    constraint PK_Brand primary key (brandID)
);

create table CashCount (
    quantity integer not null,
    value double precision not null,
    cashCountSheetID varchar(255) not null,
    constraint PK_CashCount primary key (value, cashCountSheetID)
);

create table CashCountSheet (
    difference double precision not null,
    total double precision not null,
    createdDate timestamp(6),
    endedDate timestamp(6),
    cashCountSheetID varchar(255) not null,
    constraint PK_CashCountSheet primary key (cashCountSheetID)
);

create table CashCountSheetDetail (
    isChecker boolean not null,
    cashCountSheetID varchar(255) not null,
    employeeID varchar(255) not null,
    constraint PK_CashCountSheetDetail primary key (cashCountSheetID, employeeID)
);

create table Customer (
    dateOfBirth date,
    gender boolean not null,
    score integer not null,
    address text,
    customerID varchar(255) not null,
    name text,
    phoneNumber varchar(255),
    constraint PK_Customer primary key (customerID)
);

create table Employee (
    gender boolean not null,
    status boolean not null,
    dateOfBirth timestamp(6),
    address text,
    citizenIdentification varchar(255),
    employeeID varchar(255) not null,
    name text,
    phoneNumber varchar(255),
    role text,
    storeID varchar(255),
    constraint PK_Employee primary key (employeeID)
);

create table OrderDetail (
    VAT double precision not null,
    lineTotal double precision not null,
    price double precision not null,
    quantity integer not null,
    seasonalDiscount double precision not null,
    orderID varchar(255) not null,
    productID varchar(255) not null,
    constraint PK_OrderDetail primary key (orderID, productID)
);

create table Product (
    VAT double precision,
    bookCategory smallint constraint CK_Product_bookCategory check (bookCategory between 0 and 7),
    bookOrigin smallint constraint CK_Product_bookOrigin check (bookOrigin between 0 and 1),
    costPrice double precision,
    inventory integer,
    isHardCover boolean,
    pageQuantity integer,
    price double precision,
    publishYear integer,
    stationeryType smallint constraint CK_Product_stationeryType check (stationeryType between 0 and 5),
    type smallint constraint CK_Product_type check (type between 0 and 1),
    weight double precision,
    productType varchar(31) not null,
    author text,
    brandID varchar(255),
    color varchar(255),
    description text,
    image bytea,
    language text,
    material text,
    name text,
    origin text,
    productID varchar(255) not null,
    publisher text,
    translator text,
    constraint PK_Product primary key (productID)
);

create table ProductPromotionDetail (
    productID varchar(255) not null,
    promotionID varchar(255) not null,
    constraint PK_ProductPromotionDetail primary key (productID, promotionID)
);

create table Promotion (
    condition smallint constraint CK_Promotion_condition check (condition between 0 and 3),
    discount double precision not null,
    endedDate date,
    startedDate date,
    typeDiscount smallint constraint CK_Promotion_typeDiscount check (typeDiscount between 0 and 1),
    promotionType varchar(31) not null,
    promotionID varchar(255) not null,
    constraint PK_Promotion primary key (promotionID)
);

create table PurchaseOrder (
    status smallint constraint CK_PurchaseOrder_status check (status between 0 and 2),
    total double precision not null,
    orderDate timestamp(6),
    receiveDate timestamp(6),
    employeeID varchar(255),
    note varchar(255),
    purchaseOrderID varchar(255) not null,
    supplierID varchar(255),
    constraint PK_PurchaseOrder primary key (purchaseOrderID)
);

create table PurchaseOrderDetail (
    costPrice double precision not null,
    lineTotal double precision not null,
    quantity integer not null,
    productID varchar(255) not null,
    purchaseOrderID varchar(255) not null,
    constraint PK_PurchaseOrderDetail primary key (productID, purchaseOrderID)
);

create table ReturnOrder (
    refund double precision not null,
    status smallint constraint CK_ReturnOrder_status check (status between 0 and 2),
    type boolean not null,
    orderDate timestamp(6),
    employeeID varchar(255),
    orderID varchar(255),
    reason varchar(255),
    returnOrderID varchar(255) not null,
    constraint PK_ReturnOrder primary key (returnOrderID)
);

create table ReturnOrderDetail (
    price double precision not null,
    quantity integer not null,
    productID varchar(255) not null,
    returnOrderID varchar(255) not null,
    constraint PK_ReturnOrderDetail primary key (productID, returnOrderID)
);

create table Shift (
    endedAt timestamp(6),
    startedAt timestamp(6),
    accountID varchar(255),
    shiftID varchar(255) not null,
    constraint PK_Shift primary key (shiftID)
);

create table Store (
    address text,
    name text,
    storeID varchar(255) not null,
    constraint PK_Store primary key (storeID)
);

create table Supplier (
    address text,
    name text,
    supplierID varchar(255) not null,
    constraint PK_Supplier primary key (supplierID)
);

-- Hibernate @OneToOne cũ: chỉ mục duy nhất bỏ qua NULL (giữ đúng điều kiện WHERE của bản SQL Server).
create unique index UK_dnb7gvlvl5g029g7yfehkaxqr
   on AcountingVoucher (cashCountSheetID) where cashCountSheetID is not null;

create unique index UK_t9ym0ch5hcak7sdjh69smv8m
   on ReturnOrder (orderID) where orderID is not null;

alter table Account
   add constraint FKvm67lwioobf2lwob72wpy38s
   foreign key (employeeID)
   references Employee;

alter table AcountingVoucher
   add constraint FK18qptvbj36p7snhrv2jy0fgiq
   foreign key (cashCountSheetID)
   references CashCountSheet;

alter table Bill
   add constraint FKdqqsl9hx8vrcwdjhh4ctr2w6k
   foreign key (accountingVoucherID)
   references AcountingVoucher;

alter table Bill
   add constraint FKaj4rmcx96ae1ha9585yi8ebim
   foreign key (customerID)
   references Customer;

alter table Bill
   add constraint FKc12kqo24sj2rvf9fa04sqcs3h
   foreign key (employeeID)
   references Employee;

alter table Bill
   add constraint FK5468x9sgge3f5na5epv06xtuu
   foreign key (promotionID)
   references Promotion;

alter table CashCount
   add constraint FK2laoued5r8bax2a2cix92uikl
   foreign key (cashCountSheetID)
   references CashCountSheet;

alter table CashCountSheetDetail
   add constraint FKrj8f5qjlwqkl5gjlv860n56jx
   foreign key (cashCountSheetID)
   references CashCountSheet;

alter table CashCountSheetDetail
   add constraint FKr5y5bx45lx6s5k44gi1tacbas
   foreign key (employeeID)
   references Employee;

alter table Employee
   add constraint FKf8aqi41bvij6mpo61rgfi8uej
   foreign key (storeID)
   references Store;

alter table OrderDetail
   add constraint FKic1bk0tqco7l3ndtkel36xpcs
   foreign key (productID)
   references Product;

alter table OrderDetail
   add constraint FK2xierd5chce4o8vkekq3p2m7d
   foreign key (orderID)
   references Bill;

alter table Product
   add constraint FKm15t0i3hy0176l11rxsm7ow9f
   foreign key (brandID)
   references Brand;

alter table ProductPromotionDetail
   add constraint FKb4e0gv413rwu0rqu5mx0a4ryn
   foreign key (promotionID)
   references Promotion;

alter table ProductPromotionDetail
   add constraint FKr0t29e5kd1ryp9gul6fld0bb7
   foreign key (productID)
   references Product;

alter table PurchaseOrder
   add constraint FK78dl0bd1vjrrle51ycitni5yq
   foreign key (employeeID)
   references Employee;

alter table PurchaseOrder
   add constraint FKnyjv4k1qo5xnw21ayx2br58qp
   foreign key (supplierID)
   references Supplier;

alter table PurchaseOrderDetail
   add constraint FKo0llxc4j0he15n6ojt1p84obt
   foreign key (purchaseOrderID)
   references PurchaseOrder;

alter table PurchaseOrderDetail
   add constraint FKs6uuvfscgm235fac45bmd7l4r
   foreign key (productID)
   references Product;

alter table ReturnOrder
   add constraint FK3wqmyxvf1vwo0d34gertv1hbd
   foreign key (employeeID)
   references Employee;

alter table ReturnOrder
   add constraint FK82264wy2qlli0lsj13uj4b15l
   foreign key (orderID)
   references Bill;

alter table ReturnOrderDetail
   add constraint FKrlgewgu2btpjcfqnanwon026x
   foreign key (returnOrderID)
   references ReturnOrder;

alter table ReturnOrderDetail
   add constraint FK9wyxf0n9funmcqhkuj28hrn7w
   foreign key (productID)
   references Product;

alter table Shift
   add constraint FKlkep6yfk8mg136ftd70x28536
   foreign key (accountID)
   references Account;
