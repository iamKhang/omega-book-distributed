package com.omegabook.server.staff;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.common.Texts;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Role;
import com.omegabook.server.domain.RoleAssignment;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.RoleAssignmentRepository;
import com.omegabook.server.repository.RoleRepository;

/**
 * Hệ thống cũ không có vai trò nào cao hơn cửa hàng trưởng nên V5 không tự gán Quản trị cho ai. Khi chưa có Quản trị
 * đang làm việc, gán Quản trị (toàn chuỗi) cho nhân viên ở {@code omega.security.bootstrap-admin}.
 */
@Component
public class BootstrapAdmin implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(BootstrapAdmin.class);

	private final OmegaProperties properties;
	private final EmployeeRepository employeeRepository;
	private final RoleRepository roleRepository;
	private final RoleAssignmentRepository assignmentRepository;
	private final AccessAuditService auditService;
	private final AccessService accessService;
	private final TransactionTemplate transactionTemplate;

	public BootstrapAdmin(OmegaProperties properties, EmployeeRepository employeeRepository,
			RoleRepository roleRepository, RoleAssignmentRepository assignmentRepository,
			AccessAuditService auditService, AccessService accessService,
			PlatformTransactionManager transactionManager) {
		this.properties = properties;
		this.employeeRepository = employeeRepository;
		this.roleRepository = roleRepository;
		this.assignmentRepository = assignmentRepository;
		this.auditService = auditService;
		this.accessService = accessService;
		this.transactionTemplate = new TransactionTemplate(transactionManager);
	}

	@Override
	public void run(ApplicationArguments args) {
		transactionTemplate.executeWithoutResult(status -> assignIfMissing());
	}

	void assignIfMissing() {
		if (assignmentRepository.countActiveAdmins() > 0) {
			return;
		}
		String employeeId = properties.security().bootstrapAdmin();
		if (employeeId == null || employeeId.isBlank()) {
			LOGGER.warn("Chưa có Quản trị hệ thống nào đang làm việc. Đặt OMEGA_BOOTSTRAP_ADMIN=<mã nhân viên> rồi "
					+ "khởi động lại để gán vai trò này (xem docs/phan-quyen.md, mục 7).");
			return;
		}
		Employee employee = employeeRepository.findById(Texts.normalizeId(employeeId)).orElse(null);
		if (employee == null || !employee.isActive()) {
			LOGGER.error("OMEGA_BOOTSTRAP_ADMIN={}: không có nhân viên đang làm việc với mã này", employeeId);
			return;
		}
		grant(employee, "cấu hình omega.security.bootstrap-admin");
	}

	/**
	 * Gán Quản trị (toàn chuỗi) cho nhân viên, bỏ các vai trò Quản trị theo cửa hàng của người đó, ghi nhật ký phân
	 * quyền. Gọi trong transaction đang mở.
	 *
	 * @param source nguồn của lần gán, ghi vào nhật ký
	 */
	void grant(Employee employee, String source) {
		Role admin = roleRepository.findById(Role.ADMIN).orElseThrow();
		assignmentRepository.findByEmployee(employee.getEmployeeId()).stream()
				.filter(a -> a.getRole().isAdmin()).forEach(assignmentRepository::delete);
		assignmentRepository.flush();
		assignmentRepository.save(new RoleAssignment(employee, admin, null));
		auditService.record(null, AccessAuditAction.BOOTSTRAP_ADMIN, employee.getEmployeeId(), admin.getRoleId(),
				admin.getName(), "Gán Quản trị hệ thống lần đầu cho " + employee.getName() + " (" + source + ")");
		accessService.invalidate();
		LOGGER.info("Đã gán Quản trị hệ thống cho nhân viên {}", employee.getEmployeeId());
	}
}
