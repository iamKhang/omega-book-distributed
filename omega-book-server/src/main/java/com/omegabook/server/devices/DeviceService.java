package com.omegabook.server.devices;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.api.ApiHeaders;
import com.omegabook.common.api.ApiPaths;
import com.omegabook.common.dto.device.CurrentDeviceDto;
import com.omegabook.common.dto.device.CurrentDeviceDto.DeviceStatus;
import com.omegabook.common.dto.device.DeviceDto;
import com.omegabook.common.dto.device.RegisterDeviceRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.release.ReleaseProtocol;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.access.StoreScope;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.RegisterDevice;
import com.omegabook.server.domain.RegisterDevice.RevokeReason;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.releases.ClientIdentity;
import com.omegabook.server.repository.CashSessionRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.RegisterDeviceRepository;
import com.omegabook.server.repository.RegisterRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;

/**
 * Máy quầy web: quản lý đăng kí trình duyệt đang dùng làm một quầy của cửa hàng (quyền {@code DEVICE_MANAGE} tại cửa
 * hàng của quầy), xem, thu hồi. Trình duyệt giữ mã máy trong cookie {@value ApiHeaders#DEVICE_COOKIE} (HttpOnly,
 * SameSite=Strict, Path=/api); máy chủ chỉ lưu SHA-256. Mã máy chỉ cho biết trình duyệt là quầy nào, không thay được
 * đăng nhập.
 */
@Service
public class DeviceService {

	/** Ghi "lần cuối thấy" tối đa mỗi phút một lần cho mỗi máy (không ghi CSDL ở mọi yêu cầu). */
	static final Duration SEEN_RESOLUTION = Duration.ofMinutes(1);
	private static final int MAX_USER_AGENT = 255;

	private final RegisterDeviceRepository devices;
	private final RegisterRepository registers;
	private final CashSessionRepository sessions;
	private final EmployeeRepository employees;
	private final ShiftRepository shifts;
	private final AccessService access;
	private final StoreContext storeContext;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final OmegaProperties.Devices settings;

	public DeviceService(RegisterDeviceRepository devices, RegisterRepository registers,
			CashSessionRepository sessions, EmployeeRepository employees, ShiftRepository shifts, AccessService access,
			StoreContext storeContext, TransactionRetry transactionRetry, EntityManager entityManager, Clock clock,
			OmegaProperties properties) {
		this.devices = devices;
		this.registers = registers;
		this.sessions = sessions;
		this.employees = employees;
		this.shifts = shifts;
		this.access = access;
		this.storeContext = storeContext;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.settings = properties.devices();
	}

	/** Kết quả đăng kí: máy và mã máy (chỉ đi vào cookie, không bao giờ vào thân trả về). */
	public record Registration(DeviceDto device, String token) {
	}

	// ---------------------------------------------------------------- quản lý

	/**
	 * Đăng kí trình duyệt đang gọi làm quầy {@code request.registerId()}. Trình duyệt đã có mã máy dùng được thì mã cũ
	 * bị thay ({@code REPLACED}) khi người đăng kí cũng quản lý được cửa hàng của máy cũ.
	 *
	 * @param currentToken mã máy trong cookie hiện tại, {@code null} nếu không có
	 */
	public Registration register(CurrentEmployee current, RegisterDeviceRequest request, String currentToken,
			String userAgent) {
		return transactionRetry.execute(() -> {
			Register register = registers.findWithStore(request.registerId().trim())
					.orElseThrow(() -> new ApiException(ApiErrorCode.REGISTER_NOT_FOUND,
							"Không tìm thấy quầy " + request.registerId().trim(),
							Map.of("registerId", request.registerId().trim())));
			String storeId = register.getStore().getStoreId();
			access.requireAt(current, Permission.DEVICE_MANAGE, storeId);
			storeContext.lockActive(register.getStore());
			if (!register.isActive()) {
				throw new ApiException(ApiErrorCode.REGISTER_INACTIVE,
						"Quầy " + register.getName() + " đã ngưng sử dụng", Map.of("registerId", register.getRegisterId()));
			}
			Employee employee = storeContext.employee(current);
			LocalDateTime now = now();
			find(currentToken).filter(old -> !old.isRevoked())
					.filter(old -> access.canAt(current, Permission.DEVICE_MANAGE, old.getStore().getStoreId()))
					.ifPresent(old -> devices.findForUpdate(old.getDeviceId())
							.ifPresent(locked -> locked.revoke(employee, now, RevokeReason.REPLACED)));
			String token = DeviceTokens.newToken();
			RegisterDevice device = new RegisterDevice(DeviceTokens.hash(token), request.name().strip(), register,
					shorten(userAgent), employee, now);
			entityManager.persist(device);
			entityManager.flush();
			return new Registration(DeviceMapper.toDto(device), token);
		});
	}

	@Transactional(readOnly = true)
	public List<DeviceDto> list(CurrentEmployee current, String storeId, boolean includeRevoked) {
		StoreScope scope = access.listScope(current, Permission.DEVICE_MANAGE, storeId);
		List<String> stores = scope.isAll() ? access.storeIds() : List.copyOf(scope.stores());
		if (stores.isEmpty()) {
			return List.of();
		}
		return devices.findInStores(stores, includeRevoked).stream().map(DeviceMapper::toDto).toList();
	}

	/** Thu hồi (gọi lại với máy đã thu hồi không đổi gì). Ca đang mở ở quầy không bị ảnh hưởng. */
	public DeviceDto revoke(CurrentEmployee current, long deviceId) {
		return transactionRetry.execute(() -> {
			RegisterDevice device = devices.findForUpdate(deviceId).orElseThrow(() -> notFound(deviceId));
			access.requireAt(current, Permission.DEVICE_MANAGE, device.getStore().getStoreId());
			if (!device.isRevoked()) {
				device.revoke(storeContext.employee(current), now(), RevokeReason.REVOKED);
				entityManager.flush();
			}
			return DeviceMapper.toDto(device);
		});
	}

	// ---------------------------------------------------------------- máy của trình duyệt đang gọi

	/** Máy của trình duyệt đang gọi (ai đăng nhập cũng xem được; chỉ thấy máy của chính trình duyệt mình). */
	@Transactional
	public CurrentDeviceDto current(CurrentEmployee current, HttpServletRequest request) {
		Optional<RegisterDevice> found = find(token(request));
		if (found.isEmpty()) {
			return new CurrentDeviceDto(DeviceStatus.NOT_REGISTERED, null, null);
		}
		RegisterDevice device = found.get();
		if (device.isRevoked()) {
			return new CurrentDeviceDto(DeviceStatus.REVOKED, DeviceMapper.toDto(device), null);
		}
		touch(device, current.employeeId());
		if (!device.getRegister().isActive()) {
			return new CurrentDeviceDto(DeviceStatus.REGISTER_INACTIVE, DeviceMapper.toDto(device), null);
		}
		return new CurrentDeviceDto(DeviceStatus.ACTIVE, DeviceMapper.toDto(device),
				sessions.findOpenIdAt(device.getRegister().getRegisterId()).orElse(null));
	}

	/**
	 * Máy quầy của một yêu cầu đụng tới tiền của quầy (mở, kết ca, nộp tiền, thanh toán, mã QR, thu thêm khi đổi trả).
	 * Yêu cầu là của bản web khi gửi header {@code X-Omega-Client-App: web} <b>hoặc</b> khi phiên đăng nhập của token là
	 * phiên web: token lấy từ trình duyệt mà bỏ header đi cũng không chọn được quầy khác. Không phải web:
	 * {@link WebDevice#NOT_WEB}. Có máy dùng được thì ghi lần cuối thấy.
	 */
	@Transactional
	public WebDevice check(HttpServletRequest request, CurrentEmployee current) {
		if (!ClientIdentity.from(request).isWeb() && !webLogin(current)) {
			return WebDevice.NOT_WEB;
		}
		Optional<RegisterDevice> found = find(token(request));
		if (found.isEmpty()) {
			return new WebDevice(true, null, null, null, null, ApiErrorCode.DEVICE_NOT_REGISTERED);
		}
		RegisterDevice device = found.get();
		if (device.isRevoked()) {
			return new WebDevice(true, null, null, null, null, ApiErrorCode.DEVICE_REVOKED);
		}
		Register register = device.getRegister();
		if (!register.isActive()) {
			return new WebDevice(true, null, null, null, null, ApiErrorCode.REGISTER_INACTIVE);
		}
		touch(device, current.employeeId());
		return new WebDevice(true, device.getDeviceId(), register.getRegisterId(), register.getName(),
				device.getStore().getStoreId(), null);
	}

	/** Máy dùng được của cookie lúc đăng nhập (để ghi vào phiên đăng nhập), {@code null} nếu không có. */
	@Transactional
	public Long loginDevice(HttpServletRequest request, String employeeId) {
		return find(token(request)).filter(device -> !device.isRevoked()).map(device -> {
			touch(device, employeeId);
			return device.getDeviceId();
		}).orElse(null);
	}

	/** Phiên đăng nhập của token được mở từ bản web. */
	private boolean webLogin(CurrentEmployee current) {
		return current.shiftId() != null && shifts.findById(current.shiftId())
				.map(shift -> ReleaseProtocol.APP_WEB.equals(shift.getClientApp())).orElse(false);
	}

	// ---------------------------------------------------------------- cookie

	public String token(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		for (Cookie cookie : cookies) {
			if (ApiHeaders.DEVICE_COOKIE.equals(cookie.getName())) {
				return cookie.getValue();
			}
		}
		return null;
	}

	/** Header {@code Set-Cookie} mang mã máy mới. */
	public String cookie(String token) {
		return ResponseCookie.from(ApiHeaders.DEVICE_COOKIE, token).httpOnly(true).secure(settings.cookieSecure())
				.sameSite("Strict").path(ApiPaths.API).maxAge(settings.cookieMaxAge()).build().toString();
	}

	// ---------------------------------------------------------------- nội bộ

	private Optional<RegisterDevice> find(String token) {
		if (!DeviceTokens.wellFormed(token)) {
			return Optional.empty();
		}
		return devices.findByTokenHash(DeviceTokens.hash(token));
	}

	private void touch(RegisterDevice device, String employeeId) {
		LocalDateTime now = now();
		boolean sameEmployee = device.getLastSeenBy() != null
				&& device.getLastSeenBy().getEmployeeId().equals(employeeId);
		if (sameEmployee && device.getLastSeenAt() != null
				&& device.getLastSeenAt().isAfter(now.minus(SEEN_RESOLUTION))) {
			return;
		}
		employees.findById(employeeId).ifPresent(employee -> device.seen(employee, now));
	}

	private LocalDateTime now() {
		return LocalDateTime.now(clock).truncatedTo(ChronoUnit.SECONDS);
	}

	private static String shorten(String userAgent) {
		if (userAgent == null || userAgent.isBlank()) {
			return null;
		}
		String clean = userAgent.strip().replaceAll("\\p{Cntrl}", " ");
		return clean.length() > MAX_USER_AGENT ? clean.substring(0, MAX_USER_AGENT) : clean;
	}

	static ApiException notFound(long deviceId) {
		return new ApiException(ApiErrorCode.DEVICE_NOT_FOUND, "Không tìm thấy máy quầy " + deviceId,
				Map.of("deviceId", deviceId));
	}
}
