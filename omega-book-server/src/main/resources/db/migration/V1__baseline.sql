-- =============================================================================
-- V1 - Baseline: schema của hệ thống cũ (Hibernate 6.4 + hbm2ddl=update)
-- =============================================================================
-- Script này được sinh từ chính các entity của server RMI cũ (omega-book-source)
-- để làm mốc ban đầu cho Flyway.
--
-- * CSDL MỚI (trống): Flyway chạy script này để tạo toàn bộ bảng.
-- * CSDL ĐANG DÙNG (đã có bảng, chưa có bảng flyway_schema_history):
--   server đặt baseline-on-migrate=true, baseline-version=1 nên Flyway chỉ ghi
--   nhận mốc V1 và KHÔNG chạy lại script này -> dữ liệu hiện có được giữ nguyên.
--
-- Mọi thay đổi schema về sau phải viết thành migration mới (V2__..., V3__...),
-- không chỉnh sửa file này.
-- =============================================================================


create table Account (
    employeeID varchar(255) not null,
    password varchar(255),
    primary key (employeeID)
);

create table AcountingVoucher (
    difference float(53) not null,
    payViaATM float(53) not null,
    sale float(53) not null,
    withDraw float(53) not null,
    createdDate datetime2(6),
    endedDate datetime2(6),
    accountingVoucherID varchar(255) not null,
    cashCountSheetID varchar(255),
    primary key (accountingVoucherID)
);

create table Bill (
    moneyGiven float(53) not null,
    payment bit not null,
    status bit not null,
    subTotal float(53) not null,
    totalDue float(53) not null,
    orderAt datetime2(6),
    accountingVoucherID varchar(255),
    customerID varchar(255),
    employeeID varchar(255),
    orderID varchar(255) not null,
    promotionID varchar(255),
    primary key (orderID)
);

create table Brand (
    brandID varchar(255) not null,
    country nvarchar(max),
    name nvarchar(max),
    primary key (brandID)
);

create table CashCount (
    quantity int not null,
    value float(53) not null,
    cashCountSheetID varchar(255) not null,
    primary key (value, cashCountSheetID)
);

create table CashCountSheet (
    difference float(53) not null,
    total float(53) not null,
    createdDate datetime2(6),
    endedDate datetime2(6),
    cashCountSheetID varchar(255) not null,
    primary key (cashCountSheetID)
);

create table CashCountSheetDetail (
    isChecker bit not null,
    cashCountSheetID varchar(255) not null,
    employeeID varchar(255) not null,
    primary key (cashCountSheetID, employeeID)
);

create table Customer (
    dateOfBirth date,
    gender bit not null,
    score int not null,
    address nvarchar(max),
    customerID varchar(255) not null,
    name nvarchar(max),
    phoneNumber varchar(255),
    primary key (customerID)
);

create table Employee (
    gender bit not null,
    status bit not null,
    dateOfBirth datetime2(6),
    address nvarchar(max),
    citizenIdentification varchar(255),
    employeeID varchar(255) not null,
    name nvarchar(max),
    phoneNumber varchar(255),
    role nvarchar(max),
    storeID varchar(255),
    primary key (employeeID)
);

create table OrderDetail (
    VAT float(53) not null,
    lineTotal float(53) not null,
    price float(53) not null,
    quantity int not null,
    seasonalDiscount float(53) not null,
    orderID varchar(255) not null,
    productID varchar(255) not null,
    primary key (orderID, productID)
);

create table Product (
    VAT float(53),
    bookCategory smallint check (bookCategory between 0 and 7),
    bookOrigin smallint check (bookOrigin between 0 and 1),
    costPrice float(53),
    inventory int,
    isHardCover bit,
    pageQuantity int,
    price float(53),
    publishYear int,
    stationeryType smallint check (stationeryType between 0 and 5),
    type smallint check (type between 0 and 1),
    weight float(53),
    productType varchar(31) not null,
    author nvarchar(max),
    brandID varchar(255),
    color varchar(255),
    description nvarchar(max),
    image varbinary(max),
    language nvarchar(max),
    material nvarchar(max),
    name nvarchar(max),
    origin nvarchar(max),
    productID varchar(255) not null,
    publisher nvarchar(max),
    translator nvarchar(max),
    primary key (productID)
);

create table ProductPromotionDetail (
    productID varchar(255) not null,
    promotionID varchar(255) not null,
    primary key (productID, promotionID)
);

create table Promotion (
    condition smallint check (condition between 0 and 3),
    discount float(53) not null,
    endedDate date,
    startedDate date,
    typeDiscount smallint check (typeDiscount between 0 and 1),
    promotionType varchar(31) not null,
    promotionID varchar(255) not null,
    primary key (promotionID)
);

create table PurchaseOrder (
    status smallint check (status between 0 and 2),
    total float(53) not null,
    orderDate datetime2(6),
    receiveDate datetime2(6),
    employeeID varchar(255),
    note varchar(255),
    purchaseOrderID varchar(255) not null,
    supplierID varchar(255),
    primary key (purchaseOrderID)
);

create table PurchaseOrderDetail (
    costPrice float(53) not null,
    lineTotal float(53) not null,
    quantity int not null,
    productID varchar(255) not null,
    purchaseOrderID varchar(255) not null,
    primary key (productID, purchaseOrderID)
);

create table ReturnOrder (
    refund float(53) not null,
    status smallint check (status between 0 and 2),
    type bit not null,
    orderDate datetime2(6),
    employeeID varchar(255),
    orderID varchar(255),
    reason varchar(255),
    returnOrderID varchar(255) not null,
    primary key (returnOrderID)
);

create table ReturnOrderDetail (
    price float(53) not null,
    quantity int not null,
    productID varchar(255) not null,
    returnOrderID varchar(255) not null,
    primary key (productID, returnOrderID)
);

create table Shift (
    endedAt datetime2(6),
    startedAt datetime2(6),
    accountID varchar(255),
    shiftID varchar(255) not null,
    primary key (shiftID)
);

create table Store (
    address nvarchar(max),
    name nvarchar(max),
    storeID varchar(255) not null,
    primary key (storeID)
);

create table Supplier (
    address nvarchar(max),
    name nvarchar(max),
    supplierID varchar(255) not null,
    primary key (supplierID)
);

create unique nonclustered index UK_dnb7gvlvl5g029g7yfehkaxqr
   on AcountingVoucher (cashCountSheetID) where cashCountSheetID is not null;

create unique nonclustered index UK_t9ym0ch5hcak7sdjh69smv8m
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
