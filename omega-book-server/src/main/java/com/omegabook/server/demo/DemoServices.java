package com.omegabook.server.demo;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.server.access.AccessService;
import com.omegabook.server.admin.StoreAdminService;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.admin.SystemSettingsService;
import com.omegabook.server.cash.CashSessionService;
import com.omegabook.server.cash.CashTotals;
import com.omegabook.server.cash.DayCloseService;
import com.omegabook.server.cash.RegisterService;
import com.omegabook.server.catalog.BrandService;
import com.omegabook.server.common.DocumentIds;
import com.omegabook.server.catalog.CustomerService;
import com.omegabook.server.catalog.ProductImageService;
import com.omegabook.server.catalog.ProductService;
import com.omegabook.server.catalog.SupplierService;
import com.omegabook.server.config.AdjustableClock;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.devices.DeviceService;
import com.omegabook.server.inventory.StocktakeService;
import com.omegabook.server.inventory.TransferService;
import com.omegabook.server.inventory.WriteOffService;
import com.omegabook.server.payables.PayableService;
import com.omegabook.server.payments.PaymentAudit;
import com.omegabook.server.payments.PaymentFinalizer;
import com.omegabook.server.pettycash.PettyCashService;
import com.omegabook.server.promotions.PromotionService;
import com.omegabook.server.purchasing.GoodsReceiptService;
import com.omegabook.server.purchasing.PurchaseOrderService;
import com.omegabook.server.purchasing.SupplierReturnService;
import com.omegabook.server.repository.ShiftRepository;
import com.omegabook.server.repository.VoucherCodeRepository;
import com.omegabook.server.returns.RefundService;
import com.omegabook.server.returns.ReturnService;
import com.omegabook.server.sales.SalesService;
import com.omegabook.server.staff.EmployeeAccessService;
import com.omegabook.server.staff.EmployeeService;
import com.omegabook.server.staff.RoleService;
import com.omegabook.server.vouchers.VoucherBatchService;
import com.omegabook.server.vouchers.VoucherCodeService;

import jakarta.persistence.EntityManager;
import tools.jackson.databind.json.JsonMapper;

/** Các dịch vụ nghiệp vụ thật mà bộ sinh dữ liệu mẫu gọi (gom một chỗ cho gọn). */
@Component
class DemoServices {

	final OmegaProperties properties;
	final AdjustableClock clock;
	final JdbcTemplate jdbc;
	final EntityManager entityManager;
	final TransactionTemplate transaction;
	final PasswordEncoder passwordEncoder;
	final JsonMapper json;
	final AccessService access;
	final SystemSettings settings;
	final SystemSettingsService systemSettings;
	final StoreAdminService stores;
	final RegisterService registers;
	final DeviceService devices;
	final RoleService roles;
	final EmployeeService employees;
	final EmployeeAccessService employeeAccess;
	final BrandService brands;
	final SupplierService suppliers;
	final ProductService products;
	final ProductImageService images;
	final CustomerService customers;
	final SalesService sales;
	final CashSessionService sessions;
	final CashTotals cashTotals;
	final DayCloseService dayCloses;
	final PettyCashService pettyCash;
	final PaymentFinalizer paymentFinalizer;
	final PaymentAudit paymentAudit;
	final ReturnService returns;
	final RefundService refunds;
	final PurchaseOrderService purchaseOrders;
	final GoodsReceiptService goodsReceipts;
	final SupplierReturnService supplierReturns;
	final PayableService payables;
	final TransferService transfers;
	final StocktakeService stocktakes;
	final WriteOffService writeOffs;
	final PromotionService promotions;
	final VoucherBatchService voucherBatches;
	final VoucherCodeService voucherCodes;
	final VoucherCodeRepository voucherCodeRepository;
	final ShiftRepository shifts;
	final DocumentIds documentIds;

	DemoServices(OmegaProperties properties, AdjustableClock clock, JdbcTemplate jdbc, EntityManager entityManager,
			PlatformTransactionManager transactionManager, PasswordEncoder passwordEncoder, JsonMapper json,
			AccessService access, SystemSettings settings, SystemSettingsService systemSettings,
			StoreAdminService stores, RegisterService registers, DeviceService devices, RoleService roles,
			EmployeeService employees, EmployeeAccessService employeeAccess, BrandService brands,
			SupplierService suppliers, ProductService products, ProductImageService images, CustomerService customers,
			SalesService sales, CashSessionService sessions, CashTotals cashTotals, DayCloseService dayCloses,
			PettyCashService pettyCash, PaymentFinalizer paymentFinalizer, PaymentAudit paymentAudit,
			ReturnService returns, RefundService refunds, PurchaseOrderService purchaseOrders,
			GoodsReceiptService goodsReceipts, SupplierReturnService supplierReturns, PayableService payables,
			TransferService transfers, StocktakeService stocktakes, WriteOffService writeOffs,
			PromotionService promotions, VoucherBatchService voucherBatches, VoucherCodeService voucherCodes,
			VoucherCodeRepository voucherCodeRepository, ShiftRepository shifts, DocumentIds documentIds) {
		this.properties = properties;
		this.clock = clock;
		this.jdbc = jdbc;
		this.entityManager = entityManager;
		this.transaction = new TransactionTemplate(transactionManager);
		this.passwordEncoder = passwordEncoder;
		this.json = json;
		this.access = access;
		this.settings = settings;
		this.systemSettings = systemSettings;
		this.stores = stores;
		this.registers = registers;
		this.devices = devices;
		this.roles = roles;
		this.employees = employees;
		this.employeeAccess = employeeAccess;
		this.brands = brands;
		this.suppliers = suppliers;
		this.products = products;
		this.images = images;
		this.customers = customers;
		this.sales = sales;
		this.sessions = sessions;
		this.cashTotals = cashTotals;
		this.dayCloses = dayCloses;
		this.pettyCash = pettyCash;
		this.paymentFinalizer = paymentFinalizer;
		this.paymentAudit = paymentAudit;
		this.returns = returns;
		this.refunds = refunds;
		this.purchaseOrders = purchaseOrders;
		this.goodsReceipts = goodsReceipts;
		this.supplierReturns = supplierReturns;
		this.payables = payables;
		this.transfers = transfers;
		this.stocktakes = stocktakes;
		this.writeOffs = writeOffs;
		this.promotions = promotions;
		this.voucherBatches = voucherBatches;
		this.voucherCodes = voucherCodes;
		this.voucherCodeRepository = voucherCodeRepository;
		this.shifts = shifts;
		this.documentIds = documentIds;
	}
}
