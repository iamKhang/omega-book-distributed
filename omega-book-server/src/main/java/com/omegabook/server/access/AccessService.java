package com.omegabook.server.access;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessCalculator.Adjustment;
import com.omegabook.server.access.AccessCalculator.RoleGrant;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.PermissionOverrideRepository;
import com.omegabook.server.repository.RoleAssignmentRepository;
import com.omegabook.server.repository.StoreRepository;

/**
 * Quyền thực tế của nhân viên và các phép kiểm tra quyền. Quyền đọc từ CSDL (không nằm trong JWT) nên thu hồi có
 * hiệu lực ngay; bộ nhớ đệm ngắn được xoá mỗi khi vai trò, phân công, quyền lẻ hay hồ sơ nhân viên thay đổi.
 */
@Service
public class AccessService {

	private static final Duration TTL = Duration.ofSeconds(60);

	private final EmployeeRepository employeeRepository;
	private final RoleAssignmentRepository assignmentRepository;
	private final PermissionOverrideRepository overrideRepository;
	private final StoreRepository storeRepository;
	private final Clock clock;

	private final Map<String, Cached<AccessDto>> cache = new ConcurrentHashMap<>();
	private volatile Cached<List<String>> storeIds;

	public AccessService(EmployeeRepository employeeRepository, RoleAssignmentRepository assignmentRepository,
			PermissionOverrideRepository overrideRepository, StoreRepository storeRepository, Clock clock) {
		this.employeeRepository = employeeRepository;
		this.assignmentRepository = assignmentRepository;
		this.overrideRepository = overrideRepository;
		this.storeRepository = storeRepository;
		this.clock = clock;
	}

	private record Cached<T>(T value, Instant expiresAt) {
	}

	/** Quyền của người đang gọi API. Nhân viên đã thôi việc không có quyền gì. */
	public AccessDto of(CurrentEmployee current) {
		return of(current.employeeId());
	}

	public AccessDto of(String employeeId) {
		Instant now = clock.instant();
		Cached<AccessDto> cached = cache.get(employeeId);
		if (cached != null && cached.expiresAt().isAfter(now)) {
			return cached.value();
		}
		Employee employee = employeeRepository.findWithStore(employeeId).orElse(null);
		AccessDto access;
		if (employee == null || !employee.isActive()) {
			access = new AccessDto(false, employee == null ? null : employee.getStoreId(), Set.of(), Map.of());
		} else {
			access = compute(employee);
		}
		cache.put(employeeId, new Cached<>(access, now.plus(TTL)));
		return access;
	}

	/** Quyền theo phân công hiện có, không xét đang làm việc hay không (xem trên màn hình phân quyền). */
	public AccessDto compute(Employee employee) {
		String employeeId = employee.getEmployeeId();
		List<RoleGrant> roles = assignmentRepository.findByEmployee(employeeId).stream()
				.map(a -> new RoleGrant(a.getRole().getPermissions(), a.getStoreId(), a.getRole().isAdmin()))
				.toList();
		List<Adjustment> adjustments = overrideRepository.findByEmployee(employeeId).stream()
				.map(o -> new Adjustment(o.getPermission(), o.getStoreId(), o.isGrant())).toList();
		return compute(employee.getStoreId(), roles, adjustments);
	}

	public AccessDto compute(String homeStoreId, List<RoleGrant> roles, List<Adjustment> adjustments) {
		return AccessCalculator.compute(homeStoreId, storeIds(), roles, adjustments);
	}

	/** Mã mọi cửa hàng, theo thứ tự. */
	public List<String> storeIds() {
		Instant now = clock.instant();
		Cached<List<String>> cached = storeIds;
		if (cached != null && cached.expiresAt().isAfter(now)) {
			return cached.value();
		}
		List<String> ids = storeRepository.findAll(Sort.by("storeId")).stream().map(Store::getStoreId).toList();
		storeIds = new Cached<>(ids, now.plus(TTL));
		return ids;
	}

	/** Xoá bộ nhớ đệm ngay và một lần nữa khi transaction hiện tại commit (để không giữ lại quyền cũ). */
	public void invalidate() {
		cache.clear();
		storeIds = null;
		if (TransactionSynchronizationManager.isSynchronizationActive()) {
			TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
				@Override
				public void afterCompletion(int status) {
					cache.clear();
					storeIds = null;
				}
			});
		}
	}

	/**
	 * Nhân viên có phân công (hoặc quyền lẻ cộng) ở phạm vi toàn chuỗi hoặc tại một cửa hàng đang hoạt động khác cửa hàng
	 * gốc: người như vậy vẫn đăng nhập được khi cửa hàng gốc ngừng hoạt động.
	 */
	public boolean worksOutsideHome(Employee employee) {
		String home = employee.getStoreId();
		Set<String> active = storeRepository.findAll().stream().filter(Store::isActive).map(Store::getStoreId)
				.collect(Collectors.toSet());
		java.util.function.Predicate<String> elsewhere = storeId -> storeId == null
				|| !storeId.equals(home) && active.contains(storeId);
		String employeeId = employee.getEmployeeId();
		return assignmentRepository.findByEmployee(employeeId).stream().anyMatch(a -> elsewhere.test(a.getStoreId()))
				|| overrideRepository.findByEmployee(employeeId).stream()
						.anyMatch(o -> o.isGrant() && elsewhere.test(o.getStoreId()));
	}

	// ---------------------------------------------------------------- kiểm tra

	/** Có ít nhất một trong các quyền, ở nơi dùng được (dùng cho {@link RequiresPermission}). */
	public void require(CurrentEmployee current, Permission... anyOf) {
		AccessDto access = of(current);
		if (Arrays.stream(anyOf).noneMatch(access::canAnywhere)) {
			String names = Arrays.stream(anyOf).map(p -> "\"" + p.displayName() + "\"")
					.collect(Collectors.joining(" hoặc "));
			throw new ApiException(ApiErrorCode.ACCESS_DENIED, "Bạn không có quyền " + names,
					Map.of("permissions", Arrays.stream(anyOf).map(Enum::name).toList()));
		}
	}

	public boolean canAt(CurrentEmployee current, Permission permission, String storeId) {
		return of(current).canAt(permission, storeId);
	}

	/** Có quyền tại cửa hàng của chứng từ. */
	public void requireAt(CurrentEmployee current, Permission permission, String storeId) {
		if (!canAt(current, permission, storeId)) {
			throw denied(permission, storeId);
		}
	}

	/** Thao tác tại cửa hàng gốc: trả về mã cửa hàng gốc. */
	public String requireHome(CurrentEmployee current, Permission permission) {
		AccessDto access = of(current);
		if (access.homeStoreId() == null) {
			throw new ApiException(ApiErrorCode.NO_STORE_ASSIGNED);
		}
		if (!access.canAt(permission, access.homeStoreId())) {
			throw denied(permission, access.homeStoreId());
		}
		return access.homeStoreId();
	}

	/** Thao tác tại cửa hàng gốc trên một chứng từ: chứng từ phải thuộc cửa hàng gốc. */
	public void requireHome(CurrentEmployee current, Permission permission, Store documentStore) {
		String home = requireHome(current, permission);
		if (!home.equals(documentStore.getStoreId())) {
			throw new ApiException(ApiErrorCode.OTHER_STORE,
					"Chứng từ thuộc cửa hàng " + documentStore.getName() + "; thao tác \"" + permission.displayName()
							+ "\" chỉ làm được ở cửa hàng của bạn",
					Map.of("storeId", documentStore.getStoreId()));
		}
	}

	/**
	 * Phạm vi cửa hàng của một danh sách chứng từ: cửa hàng được chọn (phải có quyền xem ở đó), hoặc mọi cửa hàng
	 * có quyền xem.
	 */
	public StoreScope listScope(CurrentEmployee current, Permission permission, String requestedStoreId) {
		if (requestedStoreId != null && !requestedStoreId.isBlank()) {
			String store = existingStore(requestedStoreId);
			requireAt(current, permission, store);
			return StoreScope.of(Set.of(store));
		}
		AccessDto access = of(current);
		Set<String> stores = access.storesWith(permission);
		if (stores.isEmpty()) {
			throw denied(permission, null);
		}
		return stores.containsAll(storeIds()) ? StoreScope.all() : StoreScope.of(stores);
	}

	/** Một cửa hàng để xem số liệu: cửa hàng được chọn, hoặc cửa hàng gốc, hoặc cửa hàng đầu tiên có quyền xem. */
	public String viewStore(CurrentEmployee current, Permission permission, String requestedStoreId) {
		if (requestedStoreId != null && !requestedStoreId.isBlank()) {
			String store = existingStore(requestedStoreId);
			requireAt(current, permission, store);
			return store;
		}
		AccessDto access = of(current);
		if (access.homeStoreId() != null && access.canAt(permission, access.homeStoreId())) {
			return access.homeStoreId();
		}
		return access.storesWith(permission).stream().findFirst().orElseThrow(() -> denied(permission, null));
	}

	private String existingStore(String storeId) {
		String id = storeId.trim();
		if (!storeIds().contains(id) && !storeRepository.existsById(id)) {
			throw new ApiException(ApiErrorCode.STORE_NOT_FOUND, "Không tìm thấy cửa hàng " + id,
					Map.of("storeId", id));
		}
		return id;
	}

	public static ApiException denied(Permission permission, String storeId) {
		Map<String, Object> properties = new HashMap<>();
		properties.put("permission", permission.name());
		if (storeId != null) {
			properties.put("storeId", storeId);
		}
		return new ApiException(ApiErrorCode.ACCESS_DENIED, "Bạn không có quyền \"" + permission.displayName() + "\""
				+ (storeId == null ? "" : " tại cửa hàng " + storeId), properties);
	}
}
