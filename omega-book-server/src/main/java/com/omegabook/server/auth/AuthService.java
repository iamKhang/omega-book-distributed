package com.omegabook.server.auth;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.function.Function;
import java.util.regex.Pattern;

import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.enums.SessionEndReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.releases.ClientIdentity;
import com.omegabook.server.releases.ClientUpdateService;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Account;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Shift;
import com.omegabook.server.repository.AccountRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;

/**
 * Đăng nhập/đăng xuất. Mỗi lần đăng nhập mở một phiên đăng nhập (bảng {@code Shift}); đăng xuất đóng phiên. Một tài
 * khoản chỉ có một phiên mở tại một thời điểm. Phiên đăng nhập khác với ca thu ngân (quỹ tiền mặt của quầy).
 */
@Service
public class AuthService {

	/** Ít nhất 8 kí tự, có chữ hoa, chữ thường và số (giữ quy tắc của hệ thống cũ). */
	private static final Pattern PASSWORD_POLICY = Pattern.compile("^(?=.*[A-Z])(?=.*[a-z])(?=.*\\d).{8,}$");
	private static final DateTimeFormatter ID_DATE = DateTimeFormatter.ofPattern("ddMMyyyy");

	private final AccountRepository accountRepository;
	private final EmployeeRepository employeeRepository;
	private final ShiftRepository shiftRepository;
	private final PasswordEncoder passwordEncoder;
	private final JwtTokenService tokenService;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final AccessService accessService;
	private final Duration tokenTtl;
	private final ClientUpdateService clientUpdates;

	public AuthService(AccountRepository accountRepository, EmployeeRepository employeeRepository,
			ShiftRepository shiftRepository, PasswordEncoder passwordEncoder, JwtTokenService tokenService,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock, AccessService accessService,
			OmegaProperties properties, ClientUpdateService clientUpdates) {
		this.clientUpdates = clientUpdates;
		this.accountRepository = accountRepository;
		this.employeeRepository = employeeRepository;
		this.shiftRepository = shiftRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.accessService = accessService;
		this.tokenTtl = properties.security().jwt().ttl();
	}

	/**
	 * @param clientAddress địa chỉ máy đăng nhập (lưu vào phiên để quản lí xem phiên đang mở ở đâu)
	 */
	public LoginResponse login(LoginRequest request, String clientAddress) {
		return login(request, clientAddress, ClientIdentity.NONE);
	}

	/**
	 * @param client ứng dụng, phiên bản, nền tảng máy đăng nhập (header {@code X-Omega-Client-*}); máy quầy JavaFX cũ
	 *               hơn phiên bản tối thiểu bị từ chối ({@code CLIENT_UPDATE_REQUIRED})
	 */
	public LoginResponse login(LoginRequest request, String clientAddress, ClientIdentity client) {
		return login(request, clientAddress, client, employeeId -> null);
	}

	/**
	 * @param device máy quầy web của trình duyệt đăng nhập (theo cookie mã máy), nhận mã nhân viên đã xác thực; trả
	 *               {@code null} nếu không có máy dùng được
	 */
	public LoginResponse login(LoginRequest request, String clientAddress, ClientIdentity client,
			Function<String, Long> device) {
		return transactionRetry.execute(() -> doLogin(request, clientAddress, client, device));
	}

	private LoginResponse doLogin(LoginRequest request, String clientAddress, ClientIdentity client,
			Function<String, Long> device) {
		// Mã nhân viên gõ tay không phân biệt hoa thường (SQL Server cũ so sánh không phân biệt; mọi mã là chữ hoa).
		String employeeId = Texts.normalizeId(request.employeeId());
		Account account = authenticate(employeeId, request.password());
		// Sau khi đúng mật khẩu (người lạ không dò được chính sách), trước mọi thay đổi.
		clientUpdates.checkLogin(client);
		Employee employee = employeeRepository.findWithStore(employeeId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.INVALID_CREDENTIALS));
		if (!employee.isActive()) {
			throw new ApiException(ApiErrorCode.ACCOUNT_DISABLED);
		}
		if (employee.getStore() != null && !employee.getStore().isActive()
				&& !accessService.worksOutsideHome(employee)) {
			throw new ApiException(ApiErrorCode.STORE_INACTIVE, "Cửa hàng " + employee.getStore().getName()
					+ " đã ngừng hoạt động. Nhờ quản lý chuyển bạn sang cửa hàng khác để đăng nhập",
					java.util.Map.of("storeId", employee.getStore().getStoreId()));
		}

		LocalDateTime now = LocalDateTime.now(clock);
		List<Shift> openShifts = shiftRepository.findByAccountIdAndEndedAtIsNull(employeeId);
		// Phiên mà token đã hết hạn (ứng dụng bị tắt đột ngột, quên đăng xuất) không còn dùng được: tự đóng, không
		// bắt người dùng phải chọn "đăng nhập lại".
		LocalDateTime expiredBefore = now.minus(tokenTtl);
		openShifts.stream().filter(shift -> !shift.getStartedAt().isAfter(expiredBefore))
				.forEach(shift -> shift.close(now, SessionEndReason.EXPIRED));
		List<Shift> liveShifts = openShifts.stream().filter(Shift::isOpen).toList();
		if (!liveShifts.isEmpty()) {
			if (!request.forceLogin()) {
				throw new ApiException(ApiErrorCode.ALREADY_LOGGED_IN);
			}
			// Phiên cũ (máy khác) bị đóng, token cũ mất hiệu lực.
			liveShifts.forEach(shift -> shift.close(now, SessionEndReason.REPLACED));
		}

		// Nâng cấp mật khẩu MD5 cũ lên BCrypt ngay khi biết mật khẩu gốc.
		if (passwordEncoder.upgradeEncoding(account.getPasswordHash())) {
			account.changePasswordHash(passwordEncoder.encode(request.password()));
		}

		Shift shift = Shift.open(nextShiftId(now), employeeId, employee.getStore(), clientAddress(clientAddress), now);
		shift.recordClient(client.app(), client.version(), client.platform() == null ? null : client.platform().id());
		shift.recordDevice(device.apply(employeeId));
		entityManager.persist(shift);
		entityManager.flush();

		JwtTokenService.IssuedToken token = tokenService.issue(employee, shift.getShiftId());
		return new LoginResponse(token.value(), token.expiresAt(), shift.getShiftId(), EmployeeMapper.toDto(employee),
				accessService.compute(employee));
	}

	@Transactional
	public void logout(CurrentEmployee current) {
		shiftRepository.findById(current.shiftId())
				.ifPresent(shift -> shift.close(LocalDateTime.now(clock), SessionEndReason.LOGOUT));
	}

	@Transactional(readOnly = true)
	public SessionDto session(CurrentEmployee current) {
		Employee employee = employeeRepository.findWithStore(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
		return new SessionDto(current.shiftId(), EmployeeMapper.toDto(employee), accessService.of(current));
	}

	@Transactional
	public void changePassword(ChangePasswordRequest request) {
		String employeeId = Texts.normalizeId(request.employeeId());
		Account account = authenticate(employeeId, request.currentPassword());
		Employee employee = employeeRepository.findById(employeeId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.INVALID_CREDENTIALS));
		if (!employee.isActive()) {
			throw new ApiException(ApiErrorCode.ACCOUNT_DISABLED);
		}
		if (!PASSWORD_POLICY.matcher(request.newPassword()).matches()) {
			throw new ApiException(ApiErrorCode.WEAK_PASSWORD);
		}
		if (request.newPassword().equals(request.currentPassword())) {
			throw new ApiException(ApiErrorCode.PASSWORD_UNCHANGED);
		}
		account.changePasswordHash(passwordEncoder.encode(request.newPassword()));
	}

	private Account authenticate(String employeeId, String rawPassword) {
		Account account = accountRepository.findById(employeeId).orElse(null);
		if (account == null || account.getPasswordHash() == null
				|| !passwordEncoder.matches(rawPassword, account.getPasswordHash())) {
			throw new ApiException(ApiErrorCode.INVALID_CREDENTIALS);
		}
		return account;
	}

	private static String clientAddress(String address) {
		if (address == null || address.isBlank()) {
			return null;
		}
		String trimmed = address.trim();
		return trimmed.length() > 64 ? trimmed.substring(0, 64) : trimmed;
	}

	/** PH + 01 (ca sáng, trước 14h) / 02 (ca chiều) + ddMMyyyy + 4 chữ số. */
	private String nextShiftId(LocalDateTime now) {
		String prefix = "PH" + (now.getHour() < 14 ? "01" : "02") + ID_DATE.format(now);
		List<String> last = shiftRepository.findIdsWithPrefix(prefix, Limit.of(1));
		return SequentialIds.next(prefix, last.isEmpty() ? null : last.get(0));
	}
}
