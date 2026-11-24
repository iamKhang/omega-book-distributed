package com.omegabook.server.demo;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.dto.admin.StoreRequest;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.dto.catalog.BookDetails;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.catalog.BrandRequest;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.catalog.ProductDto;
import com.omegabook.common.dto.catalog.ProductRequest;
import com.omegabook.common.dto.catalog.StationeryDetails;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.BookOrigin;
import com.omegabook.common.enums.Gender;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.server.demo.DemoWorld.Item;
import com.omegabook.server.demo.DemoWorld.Member;
import com.omegabook.server.demo.DemoWorld.Staff;
import com.omegabook.server.demo.DemoWorld.StoreState;
import com.omegabook.server.demo.DemoWorld.SupplierState;

/**
 * Phần dựng sẵn của dữ liệu mẫu, trước ngày bán đầu tiên: cửa hàng, quầy, máy quầy, vai trò, nhân viên, thương hiệu,
 * nhà cung cấp, sản phẩm và ảnh. Mọi thứ đi qua dịch vụ nghiệp vụ thật với giờ giả lập là ngày việc đó xảy ra.
 */
final class DemoSetup {

	private static final Logger LOGGER = LoggerFactory.getLogger(DemoSetup.class);

	static final String HOME_STORE = "ST001";
	static final double OPENING_FLOAT = 2_000_000;
	static final double VARIANCE_TOLERANCE = 20_000;

	private static final String[] USER_AGENTS = {
			"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36",
			"Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/130.0.0.0 Safari/537.36 Edg/130.0.0.0",
			"Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36" };

	private final DemoServices svc;
	private final DemoWorld world;
	private final DemoCovers covers = new DemoCovers();
	private final Map<String, String> roleIds = new HashMap<>();
	private final Map<String, String> brandIds = new LinkedHashMap<>();
	private int isbnSequence;
	private int barcodeSequence;

	DemoSetup(DemoServices svc, DemoWorld world) {
		this.svc = svc;
		this.world = world;
	}

	private record Hire(LocalDate date, String storeId, String kind, String title, boolean resigned) {
	}

	// ------------------------------------------------------------------ tổ chức: cửa hàng, quầy, nhân viên

	void organisation() {
		Staff admin = world.admin;
		// Cửa hàng đầu tiên do khởi tạo lần đầu tạo: bổ sung địa chỉ nếu còn trống, không đổi dữ liệu đã nhập.
		world.at(LocalDateTime.of(2022, 2, 14, 9, 0));
		StoreState first = storeState(0, HOME_STORE, "HCM", 8.0);
		Map<String, Object> existing = svc.jdbc.queryForMap("SELECT name, address FROM Store WHERE storeID = ?",
				HOME_STORE);
		String name = (String) existing.get("name");
		String address = (String) existing.get("address");
		if (address == null || address.isBlank()) {
			String newName = "Omega Book".equals(name) ? "Omega Book Nguyễn Huệ" : name;
			world.call("Cập nhật cửa hàng", () -> svc.stores.update(admin.current(), HOME_STORE, new StoreRequest(
					HOME_STORE, newName, "42 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh", "02855501001")));
			name = newName;
		}
		first.name = name;
		// Cửa hàng do khởi tạo lần đầu tạo mang ngày tạo là hôm nay; dữ liệu mẫu bắt đầu từ trước đó.
		svc.jdbc.update("UPDATE Store SET createdAt = ? WHERE storeID = ? AND createdAt > ?",
				LocalDateTime.of(2022, 2, 14, 9, 0), HOME_STORE, LocalDateTime.of(2022, 2, 14, 9, 0));
		company(admin);
		customRoles(admin);
		registers(admin, first, 3);

		List<Hire> hires = new ArrayList<>();
		hires.add(new Hire(LocalDate.of(2022, 2, 21), HOME_STORE, "DIRECTOR", "Giám đốc vận hành", false));
		hires.add(new Hire(LocalDate.of(2022, 2, 21), HOME_STORE, "CHIEF_ACCOUNTANT", "Kế toán trưởng", false));
		hires.add(new Hire(LocalDate.of(2022, 3, 1), HOME_STORE, "ACCOUNTANT", "Kế toán", false));
		hires.add(new Hire(LocalDate.of(2023, 10, 2), HOME_STORE, "ACCOUNTANT", "Kế toán", false));
		hires.add(new Hire(LocalDate.of(2022, 4, 4), HOME_STORE, "MARKETING", "Trưởng phòng Marketing", false));
		hires.add(new Hire(LocalDate.of(2024, 6, 3), HOME_STORE, "MARKETING", "Chuyên viên Marketing", false));
		hires.add(new Hire(LocalDate.of(2025, 5, 5), HOME_STORE, "ACCOUNTANT", "Kế toán công nợ", false));
		storeHires(hires, HOME_STORE, LocalDate.of(2022, 2, 21), 13, 3);
		storeHires(hires, "ST002", LocalDate.of(2023, 9, 18), 12, 3);
		storeHires(hires, "ST003", LocalDate.of(2025, 2, 24), 9, 2);

		// Dòng thời gian dựng tổ chức: mở cửa hàng, tuyển người, người nghỉ việc, phân quyền lẻ, máy quầy.
		List<Action> timeline = new ArrayList<>();
		timeline.add(new Action(LocalDateTime.of(2023, 9, 11, 9, 30), () -> newStore(admin, 1, "ST002", "HCM", 6.5,
				"Omega Book Thủ Đức", "216 Võ Văn Ngân, Phường Bình Thọ, Thành phố Thủ Đức, TP. Hồ Chí Minh",
				"02855502002", 3)));
		timeline.add(new Action(LocalDateTime.of(2025, 2, 17, 9, 30), () -> newStore(admin, 2, "ST003", "DN", 4.5,
				"Omega Book Đà Nẵng", "78 Lê Duẩn, Phường Hải Châu 1, Quận Hải Châu, Đà Nẵng", "02365503003", 2)));
		LocalDate latest = world.firstDay.minusDays(45);
		Map<LocalDate, Integer> sameDay = new HashMap<>();
		for (Hire hire : hires) {
			LocalDate date = hire.date().isAfter(latest) ? latest : hire.date();
			int order = sameDay.merge(date, 1, Integer::sum);
			timeline.add(new Action(date.atTime(10, 0).plusMinutes(7L * order), () -> hire(hire, timeline)));
		}
		timeline.add(new Action(LocalDateTime.of(2025, 6, 2, 10, 0), () -> overrides(admin)));
		// Vài lần chỉnh tham số hệ thống theo thời gian (giá trị cuối cùng là giá trị đang dùng).
		timeline.add(new Action(LocalDateTime.of(2023, 3, 1, 9, 15),
				() -> setting(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT, 300_000)));
		timeline.add(new Action(LocalDateTime.of(2024, 1, 15, 9, 40), () -> setting(SystemSettingKey.RETURN_WINDOW_DAYS, 5)));
		timeline.add(new Action(LocalDateTime.of(2024, 9, 2, 10, 5), () -> setting(SystemSettingKey.RETURN_WINDOW_DAYS, 7)));
		timeline.add(new Action(LocalDateTime.of(2025, 1, 6, 9, 20),
				() -> setting(SystemSettingKey.PETTY_CASH_APPROVAL_LIMIT, 500_000)));
		timeline.add(new Action(LocalDateTime.of(2025, 3, 10, 14, 30),
				() -> setting(SystemSettingKey.MAX_DRAFTS_PER_EMPLOYEE, 5)));
		timeline.add(new Action(LocalDateTime.of(2025, 3, 10, 14, 32), () -> setting(SystemSettingKey.DRAFT_MAX_AGE_HOURS, 24)));
		timeline.add(new Action(LocalDateTime.of(2025, 8, 4, 11, 0), () -> setting(SystemSettingKey.REFUND_DAYS, 5)));
		timeline.add(new Action(LocalDateTime.of(2025, 9, 8, 8, 30), () -> devices(false)));
		timeline.add(new Action(LocalDateTime.of(2025, 10, 20, 8, 30), () -> devices(true)));
		// Việc phát sinh thêm trong lúc chạy (nhân viên nghỉ việc) được chèn vào đúng chỗ theo thời gian.
		while (!timeline.isEmpty()) {
			Action next = timeline.stream().min(Comparator.comparing(Action::time)).orElseThrow();
			timeline.remove(next);
			world.at(next.time());
			next.run().run();
		}
		svc.access.invalidate();
		LOGGER.info("Dữ liệu mẫu: {} cửa hàng, {} nhân viên", world.stores.size(), world.staff.size());
	}

	/** Đổi một tham số hệ thống (ghi lịch sử thay đổi như khi Quản trị sửa trên màn hình). */
	private void setting(SystemSettingKey key, int value) {
		Map<SystemSettingKey, Integer> values = new HashMap<>();
		values.put(key, value);
		world.call("Cài đặt hệ thống",
				() -> svc.systemSettings.update(world.admin.current(), new SystemSettingsRequest(values)));
	}

	private record Action(LocalDateTime time, Runnable run) {
	}

	private StoreState storeState(int index, String id, String city, double volume) {
		StoreState store = new StoreState();
		store.index = index;
		store.id = id;
		store.city = city;
		store.volume = volume;
		world.stores.add(store);
		return store;
	}

	private void newStore(Staff admin, int index, String id, String city, double volume, String name, String address,
			String phone, int registers) {
		StoreState store = storeState(index, id, city, volume);
		store.name = name;
		world.call("Thêm cửa hàng", () -> svc.stores.create(admin.current(), new StoreRequest(id, name, address, phone)));
		registers(admin, store, registers);
	}

	private void registers(Staff admin, StoreState store, int count) {
		store.registers.add(store.id + "-Q1");
		for (int i = 2; i <= count; i++) {
			String registerName = "Quầy " + i;
			RegisterDto register = world.call("Thêm quầy",
					() -> svc.registers.create(admin.current(), new RegisterRequest(store.id, registerName, true)));
			if (register != null) {
				store.registers.add(register.registerId());
			}
		}
		world.call("Cài đặt quỹ cửa hàng", () -> svc.registers.updateSettings(admin.current(), store.id,
				new CashSettingsRequest(OPENING_FLOAT, VARIANCE_TOLERANCE)));
	}

	private void company(Staff admin) {
		CompanyInfoDto company = svc.systemSettings.company();
		if (company.taxCode() != null && !company.taxCode().isBlank()) {
			return; // Đã nhập thông tin công ty thật: giữ nguyên.
		}
		world.call("Thông tin công ty", () -> svc.systemSettings.updateCompany(admin.current(),
				new CompanyInfoRequest("Công ty TNHH Nhà sách Omega Book", "Tri thức trong tầm tay", "0399900012",
						"42 Nguyễn Huệ, Phường Bến Nghé, Quận 1, TP. Hồ Chí Minh", "1900 5550 12", "omegabook.vn",
						"Cảm ơn quý khách. Hàng mua được đổi trả trong 7 ngày kèm hoá đơn.")));
	}

	private void customRoles(Staff admin) {
		role(admin, "MARKETING", "Marketing", "Lập chương trình khuyến mãi, đợt voucher cho toàn chuỗi; xem báo cáo bán hàng.",
				EnumSet.of(Permission.PROMOTION_MANAGE, Permission.VOUCHER_MANAGE, Permission.VOUCHER_EXPORT,
						Permission.REPORT_VIEW, Permission.BILL_VIEW));
		role(admin, "SENIOR_CASHIER", "Thu ngân trưởng",
				"Thu ngân nhiều kinh nghiệm: duyệt phiếu chi vượt hạn mức, xem quỹ và ca của cửa hàng.",
				EnumSet.of(Permission.PETTY_CASH_APPROVE, Permission.CASH_VIEW, Permission.SHIFT_VIEW));
		role(admin, "REPORTS", "Xem báo cáo", "Xem báo cáo doanh thu, lợi nhuận, hoá đơn và quỹ tiền mặt.",
				EnumSet.of(Permission.REPORT_VIEW, Permission.REPORT_PROFIT_VIEW, Permission.BILL_VIEW,
						Permission.CASH_VIEW, Permission.RETURN_VIEW, Permission.PAYABLE_VIEW));
	}

	private void role(Staff admin, String key, String name, String description, Set<Permission> permissions) {
		RoleDto role = world.call("Thêm vai trò",
				() -> svc.roles.create(admin.current(), new RoleRequest(name, description, permissions)));
		if (role != null) {
			roleIds.put(key, role.roleId());
		}
	}

	private static void storeHires(List<Hire> hires, String storeId, LocalDate opening, int cashiers, int warehouse) {
		hires.add(new Hire(opening, storeId, "MANAGER", "Cửa hàng trưởng", false));
		hires.add(new Hire(opening.plusDays(7), storeId, "DEPUTY", "Cửa hàng phó", false));
		hires.add(new Hire(opening.plusDays(7), storeId, "SENIOR_CASHIER", "Thu ngân trưởng", false));
		for (int i = 0; i < cashiers; i++) {
			// Tuyển dần: đợt đầu lúc mở cửa hàng, các đợt sau cách nhau vài tháng; vài người đã nghỉ việc.
			LocalDate date = opening.plusDays(7 + 14L * (i / 3)).plusMonths(i < 4 ? 0 : (i - 3) * 4L);
			hires.add(new Hire(date, storeId, "CASHIER", "Nhân viên bán hàng", false));
		}
		for (int i = 0; i < warehouse; i++) {
			hires.add(new Hire(opening.plusDays(3 + 60L * i), storeId, "WAREHOUSE", i == 0 ? "Thủ kho" : "Nhân viên kho",
					false));
		}
		hires.add(new Hire(opening.plusDays(21), storeId, "CASHIER", "Nhân viên bán hàng", true));
		hires.add(new Hire(opening.plusDays(35), storeId, "WAREHOUSE", "Nhân viên kho", true));
	}

	private void hire(Hire hire, List<Action> timeline) {
		Staff admin = world.admin;
		boolean male = switch (hire.kind()) {
		case "WAREHOUSE" -> world.chance(0.8);
		case "CASHIER", "SENIOR_CASHIER" -> world.chance(0.3);
		default -> world.chance(0.5);
		};
		String name = world.personName(male);
		boolean senior = Set.of("DIRECTOR", "CHIEF_ACCOUNTANT", "MANAGER", "MARKETING").contains(hire.kind());
		LocalDate born = hire.date().minusYears(senior ? world.between(28, 42) : world.between(19, 30))
				.minusDays(world.between(0, 364));
		StoreState store = world.store(hire.storeId());
		String citizenId = (store.city.equals("DN") ? "048" : "079") + (male ? "0" : "1")
				+ String.format("%02d", born.getYear() % 100) + String.format("%06d", world.random.nextInt(1_000_000));
		EmployeeRequest request = new EmployeeRequest(name, hire.title(), male, born, world.mobile(), citizenId,
				world.address(store.city), store.id, true);
		// Cửa hàng trưởng tuyển nhân viên của cửa hàng mình; người chưa có cửa hàng trưởng thì Quản trị thêm.
		boolean byManager = store.manager != null && Set.of("CASHIER", "WAREHOUSE").contains(hire.kind());
		Staff actor = byManager ? store.manager : admin;
		EmployeeCreatedDto created = world.call("Thêm nhân viên", () -> svc.employees.create(actor.current(), request));
		if (created == null) {
			return;
		}
		Staff staff = new Staff();
		staff.id = created.employee().employeeId();
		staff.name = name;
		staff.storeId = store.id;
		staff.kind = hire.kind();
		staff.title = hire.title();
		staff.male = male;
		staff.hired = hire.date();
		List<AssignmentRequest> assignments = new ArrayList<>();
		switch (hire.kind()) {
		case "MANAGER" -> {
			assignments.add(new AssignmentRequest("STORE_MANAGER", store.id));
			assignments.add(new AssignmentRequest("CHAIN_VIEWER", null));
			store.manager = staff;
		}
		case "DEPUTY" -> {
			assignments.add(new AssignmentRequest("STORE_MANAGER", store.id));
			store.deputy = staff;
		}
		case "SENIOR_CASHIER" -> {
			assignments.add(new AssignmentRequest("SALES_STAFF", store.id));
			assignments.add(new AssignmentRequest(roleIds.get("SENIOR_CASHIER"), store.id));
			store.cashiers.add(staff);
		}
		case "CASHIER" -> {
			assignments.add(new AssignmentRequest("SALES_STAFF", store.id));
			if (!hire.resigned()) {
				store.cashiers.add(staff);
			}
		}
		case "WAREHOUSE" -> {
			assignments.add(new AssignmentRequest("WAREHOUSE", store.id));
			if (!hire.resigned()) {
				store.warehouse.add(staff);
			}
		}
		case "CHIEF_ACCOUNTANT" -> {
			assignments.add(new AssignmentRequest("ACCOUNTANT", null));
			assignments.add(new AssignmentRequest(roleIds.get("REPORTS"), null));
			world.accountants.add(staff);
		}
		case "ACCOUNTANT" -> {
			assignments.add(new AssignmentRequest("ACCOUNTANT", null));
			world.accountants.add(staff);
		}
		case "MARKETING" -> {
			assignments.add(new AssignmentRequest(roleIds.get("MARKETING"), null));
			if (world.marketing == null) {
				world.marketing = staff;
			}
		}
		case "DIRECTOR" -> {
			assignments.add(new AssignmentRequest("CHAIN_VIEWER", null));
			assignments.add(new AssignmentRequest(roleIds.get("REPORTS"), null));
			world.director = staff;
		}
		default -> throw new IllegalStateException(hire.kind());
		}
		assignments.removeIf(assignment -> assignment.roleId() == null);
		AccessRequest access = new AccessRequest(assignments, List.of());
		// Vai trò do Quản trị giao (cửa hàng trưởng mới chưa đủ mọi quyền của vai trò để tự giao).
		world.call("Phân quyền nhân viên", () -> svc.employeeAccess.update(admin.current(), staff.id, access));
		world.staff.add(staff);
		if (hire.resigned()) {
			// Làm vài tháng rồi nghỉ: khoá tài khoản, giữ lịch sử.
			staff.active = false;
			EmployeeRequest left = new EmployeeRequest(request.name(), request.title(), request.male(),
					request.dateOfBirth(), request.phoneNumber(), request.citizenId(), request.address(),
					request.storeId(), false);
			timeline.add(new Action(world.now().plusDays(world.between(60, 200)).withHour(17),
					() -> world.call("Nhân viên nghỉ việc", () -> svc.employees.update(actor.current(), staff.id, left))));
		}
	}

	/** Vài quyền lẻ cộng, trừ cho từng người (ngoài vai trò). */
	private void overrides(Staff admin) {
		for (StoreState store : world.stores) {
			if (store.warehouse.isEmpty() || store.cashiers.size() < 4) {
				continue;
			}
			// Thủ kho được lập đơn đặt hàng; một thu ngân lâu năm được xem quỹ; một thu ngân mới chưa được xác nhận đổi trả.
			override(admin, store.warehouse.get(0), "WAREHOUSE", store.id,
					List.of(new OverrideRequest(Permission.PURCHASE_ORDER_MANAGE, store.id, true),
							new OverrideRequest(Permission.STOCKTAKE_OPEN, store.id, true)));
			override(admin, store.cashiers.get(1), "SALES_STAFF", store.id,
					List.of(new OverrideRequest(Permission.CASH_VIEW, store.id, true)));
			override(admin, store.cashiers.get(store.cashiers.size() - 1), "SALES_STAFF", store.id,
					List.of(new OverrideRequest(Permission.RETURN_APPROVE, store.id, false)));
		}
	}

	private void override(Staff admin, Staff staff, String roleId, String storeId, List<OverrideRequest> overrides) {
		world.call("Quyền lẻ", () -> svc.employeeAccess.update(admin.current(), staff.id,
				new AccessRequest(List.of(new AssignmentRequest(roleId, storeId)), overrides)));
	}

	/** Mỗi quầy một máy quầy web đã đăng kí; sau đó máy của Quầy 1 hỏng, được thay máy mới (máy cũ bị thu hồi). */
	private void devices(boolean replaceFirst) {
		for (StoreState store : world.stores) {
			Staff manager = store.manager == null ? world.admin : store.manager;
			for (int i = 0; i < store.registers.size(); i++) {
				if (replaceFirst && i > 0) {
					break;
				}
				String registerId = store.registers.get(i);
				String deviceName = "Máy quầy " + (i + 1) + " - " + store.name + (replaceFirst ? " (máy mới)" : "");
				Long old = store.devices.get(registerId);
				if (replaceFirst && old != null) {
					world.call("Thu hồi máy quầy", () -> svc.devices.revoke(manager.current(), old));
				}
				var registration = world.call("Đăng kí máy quầy", () -> svc.devices.register(manager.current(),
						new RegisterDeviceRequest(registerId, deviceName), null, world.pick(USER_AGENTS)));
				if (registration != null) {
					store.devices.put(registerId, registration.device().deviceId());
				}
			}
		}
	}

	// ------------------------------------------------------------------ danh mục

	void catalog() {
		LocalDate day = weekday(world.firstDay.minusDays(30));
		world.at(day.atTime(9, 0));
		setting(SystemSettingKey.MAX_IMAGES_PER_PRODUCT, 8);
		for (DemoCatalog.Brand brand : world.catalog.brands) {
			BrandDto created = world.call("Thêm thương hiệu",
					() -> svc.brands.create(new BrandRequest(brand.name(), brand.country())));
			if (created != null) {
				brandIds.put(brand.name(), created.brandId());
			}
		}
		world.at(day.atTime(14, 0));
		int number = 0;
		for (DemoCatalog.SupplierSeed seed : world.catalog.suppliers) {
			number++;
			String taxCode = "03999" + String.format("%05d", 100 + number * 37);
			String phone = switch (seed.city()) {
			case "HN" -> "024 5550 " + String.format("%04d", 1000 + number * 13);
			case "DN" -> "0236 555 " + String.format("%04d", 1000 + number * 13);
			default -> "028 5550 " + String.format("%04d", 1000 + number * 13);
			};
			String email = "kinhdoanh@ncc" + String.format("%02d", number) + ".omegabook.example";
			SupplierDto created = world.call("Thêm nhà cung cấp", () -> svc.suppliers.create(new SupplierRequest(
					seed.name(), world.address(seed.city()), phone, email, taxCode, seed.discount(), seed.termDays())));
			if (created != null) {
				SupplierState supplier = new SupplierState();
				supplier.id = created.supplierId();
				supplier.seed = seed;
				world.suppliers.add(supplier);
				world.suppliersById.put(supplier.id, supplier);
			}
		}

		// Sản phẩm: phần lớn có từ trước ngày mở dữ liệu; một số là hàng mới về trong kỳ.
		List<Object> seeds = new ArrayList<>();
		seeds.addAll(world.catalog.books);
		seeds.addAll(world.catalog.stationery);
		int total = seeds.size();
		int span = (int) java.time.temporal.ChronoUnit.DAYS.between(world.firstDay, world.lastDay);
		List<Item> created = new ArrayList<>();
		LocalDate productDay = weekday(day.plusDays(1));
		world.at(productDay.atTime(8, 30));
		for (int i = 0; i < total; i++) {
			if (i > 0 && i % 90 == 0) {
				productDay = weekday(productDay.plusDays(1));
				world.at(productDay.atTime(8, 30));
			}
			Object seed = seeds.get(i);
			boolean later = span > 30 && i % 17 == 11;
			LocalDate availableFrom = later ? world.firstDay.plusDays(10 + (i * 7L) % (span - 20)) : null;
			Item item = item(seed, i, availableFrom);
			if (later) {
				pending.add(new PendingProduct(item, seed));
			} else if (create(item, seed)) {
				created.add(item);
			}
		}
		images(created, world.now());
		LOGGER.info("Dữ liệu mẫu: {} thương hiệu, {} nhà cung cấp, {} sản phẩm ({} sản phẩm về sau)",
				brandIds.size(), world.suppliers.size(), world.items.size(), pending.size());
	}

	private record PendingProduct(Item item, Object seed) {
	}

	private final List<PendingProduct> pending = new ArrayList<>();

	/** Hàng mới về trong ngày: thêm sản phẩm và ảnh (cửa hàng trưởng cửa hàng đầu tiên nhập danh mục). */
	List<Item> release(LocalDate day) {
		List<Item> released = new ArrayList<>();
		for (PendingProduct product : List.copyOf(pending)) {
			if (!product.item().availableFrom.isAfter(day)) {
				pending.remove(product);
				world.at(day.atTime(7, 20));
				if (create(product.item(), product.seed())) {
					released.add(product.item());
				}
			}
		}
		if (!released.isEmpty()) {
			images(released, world.now());
		}
		return released;
	}

	private Item item(Object seed, int index, LocalDate availableFrom) {
		Item item = new Item();
		item.availableFrom = availableFrom;
		if (seed instanceof DemoCatalog.Book book) {
			item.book = true;
			item.name = book.title();
			item.category = book.category();
			item.maker = book.publisher();
			item.author = book.author();
			item.price = book.price();
		} else {
			DemoCatalog.Stationery product = (DemoCatalog.Stationery) seed;
			item.name = product.name();
			item.type = product.type();
			item.maker = product.brand();
			item.price = product.price();
		}
		// Sức bán: phân bố lệch (vài đầu sách bán rất chạy), hàng rẻ bán nhiều hơn.
		double rank = 1 + world.random.nextInt(400);
		double priceFactor = item.price < 30_000 ? 2.2 : item.price < 100_000 ? 1.4 : item.price < 200_000 ? 1.0
				: item.price < 400_000 ? 0.55 : 0.25;
		item.weight = priceFactor / Math.pow(rank, 0.55);
		return item;
	}

	private boolean create(Item item, Object seed) {
		ProductRequest request;
		if (seed instanceof DemoCatalog.Book book) {
			String language = !book.foreign() ? "Tiếng Việt" : "Tiếng Anh";
			String description = book.title() + " - " + book.author() + ". " + switch (book.category()) {
			case LITERATURE -> "Tác phẩm văn học được nhiều thế hệ bạn đọc yêu thích.";
			case ECONOMICS -> "Sách kinh tế, quản trị và đầu tư dành cho người đi làm.";
			case PSYCHOLOGY -> "Sách tâm lý, kỹ năng sống giúp hiểu mình và phát triển bản thân.";
			case CHILDRENS_BOOK -> "Sách dành cho thiếu nhi và bạn đọc nhỏ tuổi.";
			case PARENTING -> "Cẩm nang dành cho cha mẹ trong hành trình nuôi dạy con.";
			case BIOGRAPHY -> "Chân dung và câu chuyện cuộc đời truyền cảm hứng.";
			case TEXTBOOK_REFERENCE -> "Sách giáo khoa, giáo trình và sách tham khảo.";
			case LANGUAGE_LEARNING -> "Tài liệu học và luyện thi ngoại ngữ.";
			};
			int year = Math.min(book.year(), world.now().getYear());
			request = new ProductRequest(book.title(), ProductKind.BOOK, (double) book.price(),
					book.category() == BookCategory.TEXTBOOK_REFERENCE ? 0.0 : 5.0,
					new BookDetails(book.author(), book.publisher(), year, description, book.pages(), book.hardCover(),
							language, book.translator(), book.foreign() ? BookOrigin.FOREIGN : BookOrigin.LOCAL,
							book.category()),
					null, isbn(book.foreign()), null);
		} else {
			DemoCatalog.Stationery product = (DemoCatalog.Stationery) seed;
			String brandId = brandIds.get(product.brand());
			if (brandId == null) {
				return false;
			}
			request = new ProductRequest(product.name(), ProductKind.STATIONERY, (double) product.price(), 8.0, null,
					new StationeryDetails(product.color(), product.weight(), product.material(), product.origin(),
							product.type(), brandId, null),
					null, barcode(product.origin()));
		}
		ProductDto created = world.call("Thêm sản phẩm", () -> svc.products.create(request));
		if (created == null) {
			return false;
		}
		item.id = created.productId();
		item.index = world.items.size();
		item.supplierIds = suppliersOf(item);
		world.items.add(item);
		world.itemsById.put(item.id, item);
		itemSeeds.put(item.id, seed);
		return true;
	}

	private final Map<String, Object> itemSeeds = new HashMap<>();

	/** Mỗi cửa hàng lấy hàng của một nhà cung cấp có phân phối nhà xuất bản / thương hiệu đó, ưu tiên cùng thành phố. */
	private String[] suppliersOf(Item item) {
		List<SupplierState> candidates = world.suppliers.stream()
				.filter(supplier -> supplier.seed.books() == item.book && supplier.seed.keywords().contains(item.maker))
				.toList();
		if (candidates.isEmpty()) {
			candidates = world.suppliers.stream().filter(supplier -> supplier.seed.books() == item.book).limit(1)
					.toList();
		}
		String[] ids = new String[3];
		for (int store = 0; store < ids.length; store++) {
			String city = store == 2 ? "DN" : "HCM";
			List<SupplierState> local = candidates.stream().filter(supplier -> supplier.seed.city().equals(city))
					.toList();
			List<SupplierState> pool = local.isEmpty() ? candidates : local;
			ids[store] = pool.get(Math.floorMod(item.name.hashCode() + store, pool.size())).id;
		}
		return ids;
	}

	private String isbn(boolean foreign) {
		String body = (foreign ? "9780" : "978604") + String.format(foreign ? "%08d" : "%06d", 310_000 + ++isbnSequence * 7);
		return body + checkDigit(body);
	}

	private String barcode(String origin) {
		String prefix = switch (origin) {
		case "Việt Nam" -> "893";
		case "Nhật Bản" -> "490";
		case "Đức" -> "400";
		case "Trung Quốc" -> "690";
		case "Thái Lan" -> "885";
		case "Indonesia" -> "899";
		case "Hàn Quốc" -> "880";
		case "Pháp" -> "300";
		case "Ấn Độ" -> "890";
		case "Đài Loan" -> "471";
		case "Malaysia" -> "955";
		default -> "001";
		};
		String body = prefix + String.format("%09d", 505_000_000 + ++barcodeSequence * 131);
		return body + checkDigit(body);
	}

	/** Số kiểm tra EAN-13 / ISBN-13 của 12 chữ số đầu. */
	static int checkDigit(String body) {
		int sum = 0;
		for (int i = 0; i < 12; i++) {
			sum += (body.charAt(i) - '0') * (i % 2 == 0 ? 1 : 3);
		}
		return (10 - sum % 10) % 10;
	}

	/** Vẽ và lưu ảnh sản phẩm (qua dịch vụ ảnh, tức qua nơi lưu file đang cấu hình: đĩa hoặc S3). */
	private void images(List<Item> items, LocalDateTime time) {
		String actor = world.admin.id;
		String shift = world.admin.shiftId;
		ExecutorService pool = Executors.newFixedThreadPool(4, runnable -> {
			Thread thread = new Thread(runnable, "demo-images");
			thread.setDaemon(true);
			return thread;
		});
		try {
			List<Future<Integer>> futures = new ArrayList<>();
			for (Item item : items) {
				// Số ảnh quyết định ở luồng chính để kết quả không phụ thuộc thứ tự chạy của các luồng.
				int count = item.book ? (world.chance(0.62) ? 1 : world.chance(0.75) ? 2 : 3) : (world.chance(0.7) ? 1 : 2);
				futures.add(pool.submit(() -> {
					svc.clock.setForCurrentThread(time);
					try {
						int added = 0;
						for (int variant = 0; variant < count; variant++) {
							byte[] data = cover(item, variant);
							svc.images.add(new com.omegabook.server.auth.CurrentEmployee(actor, shift), item.id, data);
							added++;
						}
						return added;
					} finally {
						svc.clock.clearForCurrentThread();
					}
				}));
			}
			int images = 0;
			for (Future<Integer> future : futures) {
				try {
					images += future.get();
				} catch (java.util.concurrent.ExecutionException e) {
					world.skipped.merge("Ảnh sản phẩm [" + e.getCause().getClass().getSimpleName() + "]", 1, Integer::sum);
					LOGGER.warn("Dữ liệu mẫu: không lưu được một ảnh sản phẩm: {}", e.getCause().toString());
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new IllegalStateException(e);
				}
			}
			world.counts.merge("Ảnh sản phẩm", images, Integer::sum);
		} finally {
			pool.shutdownNow();
		}
	}

	private byte[] cover(Item item, int variant) {
		Object seed = itemSeeds.get(item.id);
		long hash = item.name.hashCode() * 31L + variant;
		if (seed instanceof DemoCatalog.Book book) {
			String detail = (book.translator() == null ? "" : "Dịch giả: " + book.translator() + "\n") + book.pages()
					+ " trang · " + (book.hardCover() ? "Bìa cứng" : "Bìa mềm") + "\nNăm xuất bản " + book.year()
					+ "\nGiá bìa " + String.format("%,d", book.price()).replace(',', '.') + " đ";
			return covers.book(book.title(), book.author(), book.publisher(), book.category().displayName(), detail,
					book.category().ordinal() + (int) Math.floorMod(hash, 2L) * 8, variant, hash);
		}
		DemoCatalog.Stationery product = (DemoCatalog.Stationery) seed;
		String detail = "Màu: " + product.color() + "\nChất liệu: " + product.material() + "\nXuất xứ: "
				+ product.origin();
		return covers.stationery(product.name(), product.brand(), product.type().displayName(), detail,
				product.type().ordinal() + 3, variant, hash);
	}

	// ------------------------------------------------------------------ khách hàng

	/** Thêm một khách hàng thành viên (tại quầy hoặc từ trước). */
	Member member(int homeStore) {
		boolean male = world.chance(0.42);
		String name = world.personName(male);
		StoreState store = world.stores.get(homeStore);
		CustomerRequest request = new CustomerRequest(name, world.mobile(), male ? Gender.MALE : Gender.FEMALE,
				world.birthDate(16, 62), world.address(store.city));
		CustomerDto created = world.call("Thêm khách hàng", () -> svc.customers.create(request));
		if (created == null) {
			return null;
		}
		Member member = new Member();
		member.id = created.customerId();
		member.name = name;
		member.homeStore = homeStore;
		// Mức độ thân thiết lệch mạnh: ít khách mua rất thường xuyên, đa số mua vài lần.
		member.weight = 1 / Math.pow(1 + world.random.nextInt(60), 0.9);
		world.members.add(member);
		return member;
	}

	static LocalDate weekday(LocalDate day) {
		LocalDate result = day;
		while (result.getDayOfWeek() == DayOfWeek.SATURDAY || result.getDayOfWeek() == DayOfWeek.SUNDAY) {
			result = result.plusDays(1);
		}
		return result;
	}
}
