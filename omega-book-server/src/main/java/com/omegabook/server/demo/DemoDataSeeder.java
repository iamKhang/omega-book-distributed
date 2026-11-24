package com.omegabook.server.demo;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggingSystem;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.demo.DemoWorld.Staff;
import com.omegabook.server.payments.PaymentAudit;

/**
 * Tạo dữ liệu mẫu cho bản trình diễn: một chuỗi 3 nhà sách với khoảng 6 tháng hoạt động (danh mục, nhập hàng, bán
 * hàng, quỹ tiền mặt, đổi trả, công nợ, kiểm kê, khuyến mãi, voucher...). Bật bằng {@code OMEGA_DEMO_DATA=true}
 * ({@code omega.demo-data.enabled}), chạy một lần khi máy chủ khởi động xong (sau khởi tạo lần đầu).
 * <p>
 * Cách làm: lần lượt gọi các dịch vụ nghiệp vụ thật theo đúng thứ tự thời gian, với đồng hồ giả lập
 * ({@link com.omegabook.server.config.AdjustableClock}) chỉ có hiệu lực trên luồng tạo dữ liệu. Nhờ vậy tồn kho, giá
 * vốn, công nợ, quỹ tiền mặt, điểm khách hàng, nhật ký... đều do chính quy tắc nghiệp vụ tính ra. Chỉ hai thứ ghi
 * thẳng (vì bản chất là việc của bên ngoài): phiên đăng nhập, và lần thanh toán qua cổng đang chờ (mã QR), sau đó
 * "tiền về" vẫn do {@code PaymentFinalizer} thật xử lý.
 * <p>
 * An toàn: chạy đúng một lần (bảng {@code DemoDataRun}); CSDL đã có hoá đơn, sản phẩm hoặc cửa hàng thứ hai mà chưa
 * có dấu này thì từ chối, không trộn vào dữ liệu thật. Không ghi mật khẩu hay khoá bí mật nào ra log.
 */
@Component
public class DemoDataSeeder {

	private static final Logger LOGGER = LoggerFactory.getLogger(DemoDataSeeder.class);

	/** Mật khẩu chung của các tài khoản nhân viên mẫu (ghi trong tài liệu docs/du-lieu-mau.md). */
	public static final String DEMO_PASSWORD = "Demo@2026";

	static final int MEMBERS = 760;

	/** Kết quả một lần gọi. */
	/** Số sản phẩm nhập thử tối đa mà CSDL được có sẵn. */
	static final int MAX_TRIAL_PRODUCTS = 5;

	public enum Outcome {
		DISABLED, ALREADY_DONE, REFUSED, COMPLETED, FAILED
	}

	private final DemoServices svc;
	private final OmegaProperties properties;
	private final LoggingSystem loggingSystem;
	private volatile boolean running;

	public DemoDataSeeder(DemoServices svc, OmegaProperties properties, LoggingSystem loggingSystem) {
		this.svc = svc;
		this.properties = properties;
		this.loggingSystem = loggingSystem;
	}

	/** Đang tạo dữ liệu mẫu (máy chủ báo chưa sẵn sàng trong lúc này). */
	public boolean running() {
		return running;
	}

	@EventListener(ApplicationReadyEvent.class)
	public void onReady() {
		if (properties.demoData().enabled()) {
			run();
		}
	}

	/** Tạo dữ liệu mẫu nếu được phép. Không ném lỗi: thất bại thì ghi log, máy chủ vẫn chạy. */
	public synchronized Outcome run() {
		OmegaProperties.DemoData config = properties.demoData();
		if (!config.enabled()) {
			return Outcome.DISABLED;
		}
		List<String> marker = svc.jdbc.queryForList("SELECT status FROM DemoDataRun", String.class);
		if (!marker.isEmpty()) {
			if ("COMPLETED".equals(marker.get(0))) {
				LOGGER.info("Dữ liệu mẫu đã được tạo trước đây: bỏ qua (demo data already seeded)");
			} else {
				LOGGER.warn("Lần tạo dữ liệu mẫu trước chưa hoàn tất (trạng thái {}): không chạy lại trên dữ liệu dở dang. "
						+ "Xoá CSDL và file đã lưu rồi triển khai lại nếu muốn tạo lại (xem docs/du-lieu-mau.md)", marker.get(0));
			}
			return Outcome.ALREADY_DONE;
		}
		Integer bills = svc.jdbc.queryForObject("SELECT count(*) FROM Bill", Integer.class);
		if (bills != null && bills > 0) {
			LOGGER.warn("TỪ CHỐI tạo dữ liệu mẫu: CSDL đã có {} hoá đơn (dữ liệu thật?). Dữ liệu mẫu chỉ tạo trên CSDL "
					+ "chưa bán hàng (demo data refused: database already has bills)", bills);
			return Outcome.REFUSED;
		}
		Integer products = svc.jdbc.queryForObject("SELECT count(*) FROM Product", Integer.class);
		Integer stores = svc.jdbc.queryForObject("SELECT count(*) FROM Store", Integer.class);
		// Vài sản phẩm nhập thử (thử tải ảnh sau khi cài) không coi là dữ liệu thật; chúng được giữ nguyên.
		if (products != null && products > MAX_TRIAL_PRODUCTS || stores != null && stores > 1) {
			LOGGER.warn("TỪ CHỐI tạo dữ liệu mẫu: CSDL đã có {} sản phẩm, {} cửa hàng (đang nhập dữ liệu thật?). Dữ liệu mẫu "
					+ "chỉ tạo trên CSDL vừa khởi tạo lần đầu (demo data refused: database already has products or stores)",
					products, stores);
			return Outcome.REFUSED;
		}
		List<String> admins = svc.jdbc.queryForList("""
				SELECT e.employeeID FROM Employee e
				JOIN RoleAssignment ra ON ra.employeeID = e.employeeID AND ra.storeID IS NULL
				JOIN Role r ON r.roleID = ra.roleID AND r.isAdmin
				WHERE e.status ORDER BY e.employeeID
				""", String.class);
		Integer store = svc.jdbc.queryForObject("SELECT count(*) FROM Store WHERE storeID = ?", Integer.class,
				DemoSetup.HOME_STORE);
		if (admins.isEmpty() || store == null || store == 0) {
			LOGGER.warn("TỪ CHỐI tạo dữ liệu mẫu: chưa có tài khoản Quản trị hệ thống hoặc cửa hàng {} (hãy để khởi tạo "
					+ "lần đầu chạy trước)", DemoSetup.HOME_STORE);
			return Outcome.REFUSED;
		}

		long started = System.nanoTime();
		LocalDateTime realNow = svc.clock.realNow();
		DemoWorld world = new DemoWorld(svc.clock, config.scale(), config.days(), realNow);
		svc.jdbc.update("INSERT INTO DemoDataRun (runID, status, startedAt, scale, firstDay, lastDay) VALUES (1, 'STARTED', ?, ?, ?, ?)",
				realNow, config.scale(), world.firstDay, world.lastDay);
		LOGGER.info("Bắt đầu tạo dữ liệu mẫu: {} đến {} (tỉ lệ {})", world.firstDay, world.lastDay, config.scale());
		running = true;
		LogLevel auditLevel = loggingSystem.getLoggerConfiguration(PaymentAudit.class.getName()) == null ? null
				: loggingSystem.getLoggerConfiguration(PaymentAudit.class.getName()).getConfiguredLevel();
		loggingSystem.setLogLevel(PaymentAudit.class.getName(), LogLevel.WARN);
		List<String> demoAccounts = new ArrayList<>();
		try {
			seed(world, admins.get(0), demoAccounts);
			Map<String, Object> summary = summary(world, started);
			svc.jdbc.update("UPDATE DemoDataRun SET status = 'COMPLETED', finishedAt = ?, summary = ? WHERE runID = 1",
					svc.clock.realNow(), svc.json.writeValueAsString(summary));
			return Outcome.COMPLETED;
		} catch (RuntimeException e) {
			LOGGER.error("Tạo dữ liệu mẫu thất bại giữa chừng (demo data seeding failed). CSDL đang có dữ liệu mẫu dở dang: "
					+ "xoá CSDL và file đã lưu rồi triển khai lại", e);
			svc.jdbc.update("UPDATE DemoDataRun SET status = 'FAILED', finishedAt = ?, summary = ? WHERE runID = 1",
					svc.clock.realNow(), String.valueOf(e));
			return Outcome.FAILED;
		} finally {
			svc.clock.clearForCurrentThread();
			demoPasswords(demoAccounts);
			loggingSystem.setLogLevel(PaymentAudit.class.getName(), auditLevel);
			svc.access.invalidate();
			svc.settings.invalidate();
			running = false;
		}
	}

	private void seed(DemoWorld world, String adminId, List<String> demoAccounts) {
		// Mật khẩu tạm của các tài khoản mẫu trong lúc tạo dữ liệu: ngẫu nhiên mỗi lần chạy, chỉ nằm trong bộ nhớ. Người
		// đồng kiểm, người duyệt xác nhận bằng mật khẩu này (đúng luồng xác nhận thật). Xong thì đổi sang mật khẩu mẫu.
		byte[] random = new byte[24];
		new SecureRandom().nextBytes(random);
		String secret = HexFormat.of().formatHex(random);

		Staff admin = new Staff();
		admin.id = adminId;
		admin.name = "Quản trị hệ thống";
		admin.storeId = DemoSetup.HOME_STORE;
		admin.kind = "ADMIN";
		world.admin = admin;
		world.defaultCustomerId = properties.sales().defaultCustomerId();

		DemoSetup setup = new DemoSetup(svc, world);
		DemoBackOffice backOffice = new DemoBackOffice(svc, world);
		DemoMarketing marketing = new DemoMarketing(svc, world);
		long phase = System.nanoTime();
		setup.organisation();
		world.staff.forEach(staff -> demoAccounts.add(staff.id));
		String seedingHash = md5(secret);
		svc.jdbc.batchUpdate("UPDATE Account SET password = ? WHERE employeeID = ?",
				demoAccounts.stream().map(id -> new Object[] { seedingHash, id }).toList());
		phase = lap("tổ chức", phase);

		setup.catalog();
		phase = lap("danh mục và ảnh sản phẩm", phase);
		for (int i = 0; i < MEMBERS; i++) {
			setup.member(i % 10 < 4 ? 0 : i % 10 < 7 ? 1 : 2);
		}
		backOffice.prepare(world.catalog.books.size() + world.catalog.stationery.size());
		backOffice.openingStock();
		marketing.plan();
		phase = lap("khách hàng và nhập hàng đầu kỳ", phase);

		DemoDay demoDay = new DemoDay(svc, world, setup, backOffice, marketing, secret);
		int done = 0;
		for (LocalDate day = world.firstDay; !day.isAfter(world.lastDay); day = day.plusDays(1)) {
			demoDay.run(day);
			if (++done % 30 == 0) {
				LOGGER.info("Dữ liệu mẫu: đã xong {} ngày (đến {})", done, day);
			}
		}
		lap("các ngày kinh doanh", phase);
		if (!world.skipped.isEmpty()) {
			LOGGER.info("Dữ liệu mẫu: các việc bị quy tắc nghiệp vụ từ chối (đã bỏ qua): {}", world.skipped);
		}
	}

	private static long lap(String what, long since) {
		long now = System.nanoTime();
		LOGGER.info("Dữ liệu mẫu: xong phần {} ({} ms)", what, (now - since) / 1_000_000);
		return now;
	}

	/** Đặt mật khẩu mẫu (băm BCrypt một lần, dùng chung) cho mọi tài khoản nhân viên mẫu. */
	private void demoPasswords(List<String> demoAccounts) {
		if (demoAccounts.isEmpty()) {
			return;
		}
		String hash = svc.passwordEncoder.encode(DEMO_PASSWORD);
		svc.jdbc.batchUpdate("UPDATE Account SET password = ? WHERE employeeID = ?",
				demoAccounts.stream().map(id -> new Object[] { hash, id }).toList());
	}

	private static String md5(String text) {
		try {
			return HexFormat.of().formatHex(
					MessageDigest.getInstance("MD5").digest(text.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** Bảng số lượng cuối cùng (ghi log và lưu vào {@code DemoDataRun.summary}). */
	private Map<String, Object> summary(DemoWorld world, long started) {
		Map<String, String> tables = new LinkedHashMap<>();
		tables.put("Cửa hàng", "Store");
		tables.put("Quầy thu ngân", "Register");
		tables.put("Máy quầy", "RegisterDevice");
		tables.put("Nhân viên", "Employee");
		tables.put("Vai trò", "Role");
		tables.put("Phiên đăng nhập", "Shift");
		tables.put("Thương hiệu", "Brand");
		tables.put("Nhà cung cấp", "Supplier");
		tables.put("Sản phẩm", "Product");
		tables.put("Khách hàng", "Customer");
		tables.put("Đơn đặt hàng", "PurchaseOrder");
		tables.put("Phiếu nhập kho", "GoodsReceipt");
		tables.put("Phiếu trả nhà cung cấp", "SupplierReturn");
		tables.put("Giao dịch công nợ", "SupplierTransaction");
		tables.put("Phiếu chuyển kho", "StockTransfer");
		tables.put("Phiếu kiểm kê", "Stocktake");
		tables.put("Phiếu xuất huỷ", "StockWriteOff");
		tables.put("Dòng sổ kho", "StockMovement");
		tables.put("Hoá đơn", "Bill");
		tables.put("Giao dịch qua cổng", "PaymentAttempt");
		tables.put("Đơn đổi trả", "ReturnOrder");
		tables.put("Chương trình khuyến mãi", "Promotion");
		tables.put("Đợt voucher", "VoucherBatch");
		tables.put("Mã voucher", "VoucherCode");
		tables.put("Lượt dùng voucher", "VoucherRedemption");
		tables.put("Ca thu ngân", "CashSession");
		tables.put("Lần nộp tiền giữa ca", "CashDrop");
		tables.put("Phiếu thu chi", "PettyCash");
		tables.put("Chốt sổ ngày", "DayClose");
		Map<String, Object> summary = new LinkedHashMap<>();
		StringBuilder text = new StringBuilder();
		tables.forEach((label, table) -> {
			Integer count = svc.jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
			summary.put(table, count);
			text.append(String.format("%n  %-28s %,8d", label, count));
		});
		long seconds = (System.nanoTime() - started) / 1_000_000_000;
		summary.put("seconds", seconds);
		summary.put("skipped", world.skipped);
		// Vài tài khoản mẫu để đăng nhập thử (mã nhân viên không phải bí mật; mật khẩu chung ghi trong tài liệu).
		Map<String, String> accounts = new LinkedHashMap<>();
		world.stores.forEach(store -> {
			if (store.manager != null) {
				accounts.put("Cửa hàng trưởng " + store.id, store.manager.id);
			}
			if (!store.cashiers.isEmpty()) {
				accounts.put("Thu ngân " + store.id, store.cashiers.get(0).id);
			}
			if (!store.warehouse.isEmpty()) {
				accounts.put("Thủ kho " + store.id, store.warehouse.get(0).id);
			}
		});
		if (!world.accountants.isEmpty()) {
			accounts.put("Kế toán", world.accountants.get(0).id);
		}
		if (world.marketing != null) {
			accounts.put("Marketing", world.marketing.id);
		}
		summary.put("accounts", accounts);
		LOGGER.info("Đã tạo xong dữ liệu mẫu trong {} giây (demo data seeded):{}", seconds, text);
		LOGGER.info("Tài khoản mẫu để đăng nhập thử (mật khẩu chung: xem docs/du-lieu-mau.md): {}", accounts);
		return summary;
	}
}
