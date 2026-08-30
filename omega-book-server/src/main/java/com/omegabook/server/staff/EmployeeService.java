package com.omegabook.server.staff;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.dto.staff.PasswordResetDto;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SessionEndReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Account;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.RoleAssignment;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.AccountRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.RoleAssignmentRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

/** Hồ sơ nhân viên: tra cứu, thêm, sửa, cho thôi việc, đặt lại mật khẩu. */
@Service
public class EmployeeService {

	private static final String PASSWORD_UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
	private static final String PASSWORD_LOWER = "abcdefghijkmnopqrstuvwxyz";
	private static final String PASSWORD_DIGITS = "23456789";
	private static final Pattern SEQUENCE = Pattern.compile("\\d{3}");

	private final EmployeeRepository employeeRepository;
	private final AccountRepository accountRepository;
	private final ShiftRepository shiftRepository;
	private final RoleAssignmentRepository assignmentRepository;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final StaffGuard guard;
	private final AccessAuditService auditService;
	private final PasswordEncoder passwordEncoder;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final SecureRandom random = new SecureRandom();

	public EmployeeService(EmployeeRepository employeeRepository, AccountRepository accountRepository,
			ShiftRepository shiftRepository, RoleAssignmentRepository assignmentRepository, StoreContext storeContext,
			AccessService accessService, StaffGuard guard, AccessAuditService auditService,
			PasswordEncoder passwordEncoder, TransactionRetry transactionRetry, EntityManager entityManager,
			Clock clock) {
		this.employeeRepository = employeeRepository;
		this.accountRepository = accountRepository;
		this.shiftRepository = shiftRepository;
		this.assignmentRepository = assignmentRepository;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.guard = guard;
		this.auditService = auditService;
		this.passwordEncoder = passwordEncoder;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	@Transactional(readOnly = true)
	public PageResponse<EmployeeSummaryDto> search(CurrentEmployee current, String query, String storeId,
			Boolean active, int page, int size) {
		StoreScope scope = accessService.listScope(current, Permission.EMPLOYEE_VIEW, storeId);
		var pageable = Paging.of(page, size, Sort.by("employeeId"));
		Specification<Employee> spec = (root, q, cb) -> {
			Join<Employee, Store> store = root.join("store", JoinType.LEFT);
			List<Predicate> predicates = new ArrayList<>();
			scope.restrict(predicates, cb, store.get("storeId"));
			if (active != null) {
				predicates.add(cb.equal(root.get("status"), active));
			}
			if (query != null && !query.isBlank()) {
				String text = query.trim();
				predicates.add(cb.or(
						cb.like(cb.upper(root.get("employeeId")), Likes.prefix(text.toUpperCase(Locale.ROOT)),
								Likes.ESCAPE),
						Likes.foldedContains(cb, root.get("name"), text),
						cb.like(root.get("phoneNumber"), Likes.prefix(text), Likes.ESCAPE)));
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
		return Paging.toResponse(employeeRepository.findAll(spec, pageable), this::toSummaries);
	}

	@Transactional(readOnly = true)
	public EmployeeDetailDto get(CurrentEmployee current, String employeeId) {
		Employee employee = find(employeeId);
		if (!current.employeeId().equals(employee.getEmployeeId())) {
			guard.requireFor(current, Permission.EMPLOYEE_VIEW, employee.getStoreId());
		}
		return toDetail(employee);
	}

	/** Cửa hàng gốc mới phải đang hoạt động (người đã ở cửa hàng ngừng hoạt động thì sửa hồ sơ vẫn được). */
	private static void requireActiveHome(Store store) {
		if (!store.isActive()) {
			throw FieldErrors.invalid("storeId", "Cửa hàng " + store.getName() + " đã ngừng hoạt động, hãy chọn cửa hàng khác");
		}
	}

	public EmployeeCreatedDto create(CurrentEmployee current, EmployeeRequest request) {
		return transactionRetry.execute(() -> {
			Store store = storeContext.find(request.storeId());
			guard.requireFor(current, Permission.EMPLOYEE_MANAGE, store.getStoreId());
			requireActiveHome(store);
			Employee.Profile profile = profile(request);
			Employee employee = Employee.create(nextId(profile), profile, store);
			employee.setActive(Boolean.TRUE.equals(request.active()));
			entityManager.persist(employee);
			String password = temporaryPassword();
			entityManager.persist(Account.create(employee.getEmployeeId(), passwordEncoder.encode(password)));
			entityManager.flush();
			auditService.record(current.employeeId(), AccessAuditAction.EMPLOYEE_CREATED, employee.getEmployeeId(),
					null, null, "Thêm nhân viên " + employee.getName() + " (" + employee.getEmployeeId() + ") tại "
							+ AccessText.scope(store.getStoreId()));
			return new EmployeeCreatedDto(toDetail(employee), password);
		});
	}

	public EmployeeDetailDto update(CurrentEmployee current, String employeeId, EmployeeRequest request) {
		return transactionRetry.execute(() -> {
			Employee employee = lock(employeeId);
			Store store = storeContext.find(request.storeId());
			boolean self = current.employeeId().equals(employee.getEmployeeId());
			boolean storeChanged = !store.getStoreId().equals(employee.getStoreId());
			boolean deactivating = employee.isActive() && !Boolean.TRUE.equals(request.active());
			boolean reactivating = !employee.isActive() && Boolean.TRUE.equals(request.active());
			if (self && (storeChanged || deactivating || reactivating)) {
				throw new ApiException(ApiErrorCode.SELF_ACCESS_CHANGE);
			}
			if (storeChanged) {
				requireActiveHome(store);
			}
			guard.requireFor(current, Permission.EMPLOYEE_MANAGE, employee.getStoreId());
			if (!self) {
				guard.requireCovers(current, employee);
			}
			if (storeChanged) {
				guard.requireFor(current, Permission.EMPLOYEE_MANAGE, store.getStoreId());
			}
			if (deactivating && guard.isAdmin(employee)) {
				guard.requireNotLastAdmin(employee);
			}

			String before = describe(employee);
			employee.update(profile(request), store);
			employee.setActive(Boolean.TRUE.equals(request.active()));
			if (deactivating) {
				closeShifts(employee.getEmployeeId());
			}
			entityManager.flush();
			String after = describe(employee);
			if (!before.equals(after)) {
				auditService.record(current.employeeId(), AccessAuditAction.EMPLOYEE_UPDATED, employee.getEmployeeId(),
						null, null, "Hồ sơ cũ: " + before + ". Hồ sơ mới: " + after);
			}
			if (deactivating || reactivating) {
				auditService.record(current.employeeId(),
						deactivating ? AccessAuditAction.EMPLOYEE_DEACTIVATED : AccessAuditAction.EMPLOYEE_REACTIVATED,
						employee.getEmployeeId(), null, null,
						(deactivating ? "Cho thôi việc " : "Cho làm việc lại ") + employee.getName());
			}
			accessService.invalidate();
			return toDetail(employee);
		});
	}

	public PasswordResetDto resetPassword(CurrentEmployee current, String employeeId) {
		return transactionRetry.execute(() -> {
			Employee employee = lock(employeeId);
			// Tự đổi mật khẩu dùng chức năng đổi mật khẩu (cần mật khẩu cũ).
			guard.requireNotSelf(current, employee);
			guard.requireFor(current, Permission.EMPLOYEE_MANAGE, employee.getStoreId());
			guard.requireCovers(current, employee);
			String password = temporaryPassword();
			String hash = passwordEncoder.encode(password);
			accountRepository.findById(employee.getEmployeeId()).ifPresentOrElse(
					account -> account.changePasswordHash(hash),
					() -> entityManager.persist(Account.create(employee.getEmployeeId(), hash)));
			// Phiên đang mở (có thể của người khác đang dùng tài khoản) bị đóng.
			closeShifts(employee.getEmployeeId());
			entityManager.flush();
			auditService.record(current.employeeId(), AccessAuditAction.PASSWORD_RESET, employee.getEmployeeId(), null,
					null, "Đặt lại mật khẩu của " + employee.getName());
			return new PasswordResetDto(password);
		});
	}

	Employee find(String employeeId) {
		String id = employeeId == null ? "" : Texts.normalizeId(employeeId);
		return employeeRepository.findWithStore(id).orElseThrow(() -> notFound(id));
	}

	Employee lock(String employeeId) {
		String id = employeeId == null ? "" : Texts.normalizeId(employeeId);
		employeeRepository.findForUpdate(id).orElseThrow(() -> notFound(id));
		return employeeRepository.findWithStore(id).orElseThrow(() -> notFound(id));
	}

	private static ApiException notFound(String id) {
		return new ApiException(ApiErrorCode.EMPLOYEE_NOT_FOUND, "Không tìm thấy nhân viên " + id,
				Map.of("employeeId", id));
	}

	private void closeShifts(String employeeId) {
		LocalDateTime now = LocalDateTime.now(clock);
		shiftRepository.findByAccountIdAndEndedAtIsNull(employeeId)
				.forEach(shift -> shift.close(now, SessionEndReason.ACCOUNT_CHANGED));
	}

	private Employee.Profile profile(EmployeeRequest request) {
		LocalDate today = LocalDate.now(clock);
		if (request.dateOfBirth().isAfter(today.minusYears(15))) {
			throw FieldErrors.invalid("dateOfBirth", "Nhân viên phải đủ 15 tuổi");
		}
		return new Employee.Profile(request.name().trim(), blankToNull(request.title()),
				Boolean.TRUE.equals(request.male()), request.dateOfBirth(), request.phoneNumber().trim(),
				request.citizenId().trim(), blankToNull(request.address()));
	}

	/**
	 * Mã như hệ thống cũ: NV + giới tính (1 nam, 0 nữ) + năm sinh + năm vào làm + 3 chữ số. Hệ thống cũ có lỗi sinh
	 * thêm mã 4 chữ số; các mã đó được bỏ qua khi tìm số kế tiếp.
	 */
	private String nextId(Employee.Profile profile) {
		String prefix = "NV" + (profile.male() ? "1" : "0") + profile.dateOfBirth().getYear()
				+ LocalDate.now(clock).getYear();
		int next = employeeRepository.findIdsWithPrefix(prefix, Limit.of(1000)).stream()
				.map(id -> id.substring(prefix.length())).filter(rest -> SEQUENCE.matcher(rest).matches())
				.mapToInt(Integer::parseInt).max().orElse(0) + 1;
		if (next > 999) {
			throw new IllegalStateException("Đã dùng hết mã nhân viên cho tiền tố " + prefix);
		}
		return prefix + String.format("%03d", next);
	}

	/** Mật khẩu tạm 10 kí tự, đủ chữ hoa, chữ thường, chữ số (đúng chính sách mật khẩu). */
	private String temporaryPassword() {
		List<Character> chars = new ArrayList<>();
		chars.add(pick(PASSWORD_UPPER));
		chars.add(pick(PASSWORD_LOWER));
		chars.add(pick(PASSWORD_DIGITS));
		String all = PASSWORD_UPPER + PASSWORD_LOWER + PASSWORD_DIGITS;
		while (chars.size() < 10) {
			chars.add(pick(all));
		}
		Collections.shuffle(chars, random);
		return chars.stream().map(String::valueOf).collect(Collectors.joining());
	}

	private char pick(String alphabet) {
		return alphabet.charAt(random.nextInt(alphabet.length()));
	}

	private static String describe(Employee e) {
		return String.join(", ", Objects.toString(e.getName(), ""), "chức danh " + Objects.toString(e.getTitle(), "-"),
				e.isMale() ? "nam" : "nữ", "sinh " + e.getDateOfBirth(), "SĐT " + e.getPhoneNumber(),
				"CCCD " + e.getCitizenId(), "địa chỉ " + Objects.toString(e.getAddress(), "-"),
				"cửa hàng " + e.getStoreId());
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private List<EmployeeSummaryDto> toSummaries(List<Employee> employees) {
		List<String> ids = employees.stream().map(Employee::getEmployeeId).toList();
		Map<String, List<String>> roles = ids.isEmpty() ? Map.of()
				: assignmentRepository.findByEmployees(ids).stream()
						.collect(Collectors.groupingBy(a -> a.getEmployee().getEmployeeId(),
								Collectors.mapping(EmployeeService::label, Collectors.toList())));
		Map<String, Employee> withStores = employeeRepository.findAllWithStore(ids).stream()
				.collect(Collectors.toMap(Employee::getEmployeeId, e -> e));
		return employees.stream().map(e -> withStores.getOrDefault(e.getEmployeeId(), e)).map(e -> {
			Store store = e.getStore();
			return new EmployeeSummaryDto(e.getEmployeeId(), e.getName(), e.getTitle(), e.getPhoneNumber(),
					store == null ? null : store.getStoreId(), store == null ? null : store.getName(), e.isActive(),
					roles.getOrDefault(e.getEmployeeId(), List.of()).stream().sorted().toList());
		}).toList();
	}

	private static String label(RoleAssignment assignment) {
		return assignment.getRole().getName() + " ("
				+ (assignment.getStoreId() == null ? "toàn chuỗi" : assignment.getStoreId()) + ")";
	}

	static EmployeeDetailDto toDetail(Employee e) {
		Store store = e.getStore();
		return new EmployeeDetailDto(e.getEmployeeId(), e.getName(), e.getTitle(), e.isMale(), e.getDateOfBirth(),
				e.getPhoneNumber(), e.getCitizenId(), e.getAddress(), store == null ? null : store.getStoreId(),
				store == null ? null : store.getName(), e.isActive());
	}
}
