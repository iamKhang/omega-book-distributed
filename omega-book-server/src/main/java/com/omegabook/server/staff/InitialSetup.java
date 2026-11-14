package com.omegabook.server.staff;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Gender;
import com.omegabook.server.admin.StoreSetup;
import com.omegabook.server.common.Texts;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Account;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.EmployeeRepository;

import jakarta.persistence.EntityManager;

/**
 * Khởi tạo lần đầu, để máy chủ mới dùng được ngay mà không phải chạy SQL tay: khi CSDL chưa có nhân viên nào, tạo
 * trong một transaction cửa hàng {@value #STORE_ID}, tài khoản Quản trị hệ thống (mặc định tên đăng nhập
 * {@code admin}, mật khẩu {@code admin}, băm như mọi mật khẩu mới), khách lẻ, rồi gán Quản trị (toàn chuỗi) như
 * {@link BootstrapAdmin} và tạo "Quầy 1" như {@link StoreSetup}.
 * <p>
 * Tên đăng nhập không theo dạng mã nhân viên do hệ thống sinh (NV + giới tính + năm sinh + năm vào làm + số thứ tự);
 * hệ thống không suy gì từ mã nên không sao. Mã được lưu ở dạng chữ hoa ({@code ADMIN}) như mọi mã, vì mọi nơi tra
 * mã đều đưa mã gõ tay về chữ hoa ({@link Texts#normalizeId}); đăng nhập gõ {@code admin} hay {@code ADMIN} đều được.
 * Mật khẩu ban đầu không qua chính sách mật khẩu (chính sách chỉ áp dụng khi đổi mật khẩu).
 * <p>
 * Chạy trước {@link BootstrapAdmin}. Có nhân viên rồi (kể cả lần khởi động sau) thì không làm gì, không sửa dữ liệu đã
 * có. Lỗi: ghi log, không tạo gì, máy chủ vẫn chạy. Không bao giờ ghi mật khẩu ra log.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class InitialSetup implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(InitialSetup.class);

	static final String STORE_ID = "ST001";
	static final String DEFAULT_ID = "admin";
	static final String DEFAULT_PASSWORD = "admin";
	static final String DEFAULT_STORE_NAME = "Omega Book";
	static final String ADMIN_NAME = "Quản trị hệ thống";
	static final String WALK_IN_NAME = "Khách lẻ";

	/** Tên đăng nhập (sau khi đưa về chữ hoa): 3 đến 32 chữ cái không dấu, chữ số, dấu chấm, gạch nối, gạch dưới. */
	private static final Pattern LOGIN_ID = Pattern.compile("^[A-Z0-9][A-Z0-9._-]{2,31}$");

	private final OmegaProperties properties;
	private final EmployeeRepository employeeRepository;
	private final PasswordEncoder passwordEncoder;
	private final BootstrapAdmin bootstrapAdmin;
	private final StoreSetup storeSetup;
	private final AccessAuditService auditService;
	private final EntityManager entityManager;
	private final Clock clock;
	private final TransactionTemplate transactionTemplate;

	public InitialSetup(OmegaProperties properties, EmployeeRepository employeeRepository,
			PasswordEncoder passwordEncoder, BootstrapAdmin bootstrapAdmin, StoreSetup storeSetup,
			AccessAuditService auditService, EntityManager entityManager, Clock clock,
			PlatformTransactionManager transactionManager) {
		this.properties = properties;
		this.employeeRepository = employeeRepository;
		this.passwordEncoder = passwordEncoder;
		this.bootstrapAdmin = bootstrapAdmin;
		this.storeSetup = storeSetup;
		this.auditService = auditService;
		this.entityManager = entityManager;
		this.clock = clock;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	@Override
	public void run(ApplicationArguments args) {
		initialize(properties.initialAdmin());
	}

	/** @return {@code true} nếu đã khởi tạo */
	boolean initialize(OmegaProperties.InitialAdmin config) {
		if (!config.enabled()) {
			LOGGER.debug("Khởi tạo lần đầu đang tắt (omega.initial-admin.enabled=false)");
			return false;
		}
		try {
			Boolean created = transactionTemplate.execute(status -> createIfEmpty(config));
			return Boolean.TRUE.equals(created);
		} catch (RuntimeException e) {
			// Không ném tiếp: máy chủ vẫn chạy (không khởi động lại liên tục), người quản trị đọc log rồi sửa.
			LOGGER.error("Khởi tạo lần đầu thất bại, chưa tạo gì (initial setup failed, nothing created)", e);
			return false;
		}
	}

	private boolean createIfEmpty(OmegaProperties.InitialAdmin config) {
		if (employeeRepository.count() > 0) {
			LOGGER.debug("CSDL đã có nhân viên: bỏ qua khởi tạo lần đầu");
			return false;
		}
		String employeeId = Texts.normalizeId(orDefault(config.employeeId(), DEFAULT_ID));
		if (!LOGIN_ID.matcher(employeeId).matches()) {
			LOGGER.error("OMEGA_INITIAL_ADMIN_ID={} không hợp lệ (3 đến 32 chữ cái không dấu, chữ số, dấu chấm, gạch "
					+ "nối, gạch dưới): bỏ qua khởi tạo lần đầu. (Invalid initial admin id: initial setup skipped.)",
					employeeId);
			return false;
		}
		String password = orDefault(config.password(), DEFAULT_PASSWORD);

		Store store = entityManager.find(Store.class, STORE_ID);
		if (store == null) {
			store = new Store(STORE_ID, orDefault(config.storeName(), DEFAULT_STORE_NAME).strip(),
					config.storeAddress() == null ? "" : config.storeAddress().strip(), null,
					LocalDateTime.now(clock));
			entityManager.persist(store);
			LOGGER.info("Khởi tạo lần đầu: đã tạo cửa hàng {} ({})", store.getStoreId(), store.getName());
		}

		// Ngày sinh, số điện thoại, CCCD để trống: điền sau ở màn hình Nhân viên nếu cần.
		Employee employee = Employee.create(employeeId,
				new Employee.Profile(ADMIN_NAME, ADMIN_NAME, true, null, null, null, null), store);
		entityManager.persist(employee);
		entityManager.persist(Account.create(employeeId, passwordEncoder.encode(password)));

		String customerId = properties.sales().defaultCustomerId();
		if (entityManager.find(Customer.class, customerId) == null) {
			entityManager.persist(new Customer(customerId, WALK_IN_NAME, "0000000000", Gender.MALE,
					LocalDate.of(2000, 1, 1), ""));
			LOGGER.info("Khởi tạo lần đầu: đã tạo khách lẻ {}", customerId);
		}
		entityManager.flush();

		auditService.record(null, AccessAuditAction.EMPLOYEE_CREATED, employeeId, null, null,
				"Khởi tạo lần đầu: thêm nhân viên " + ADMIN_NAME + " (" + employeeId + ") tại cửa hàng " + STORE_ID);
		bootstrapAdmin.grant(employee, "khởi tạo lần đầu, cấu hình omega.initial-admin");
		storeSetup.createMissingRegisters();
		LOGGER.warn("Khởi tạo lần đầu xong: đã tạo tài khoản Quản trị hệ thống, tên đăng nhập {}. Hãy đăng nhập và ĐỔI "
				+ "MẬT KHẨU NGAY. (Initial admin account {} created: log in and change its password now.)",
				employeeId, employeeId);
		return true;
	}

	private static String orDefault(String value, String fallback) {
		return value == null || value.isBlank() ? fallback : value;
	}
}
