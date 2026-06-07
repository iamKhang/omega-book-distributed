package com.omegabook.server.auth;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.regex.Pattern;

import org.springframework.data.domain.Limit;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.auth.ChangePasswordRequest;
import com.omegabook.common.dto.auth.LoginRequest;
import com.omegabook.common.dto.auth.LoginResponse;
import com.omegabook.common.dto.auth.SessionDto;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.Account;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Shift;
import com.omegabook.server.repository.AccountRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.ShiftRepository;

import jakarta.persistence.EntityManager;

/**
 * Đăng nhập/đăng xuất. Mỗi lần đăng nhập mở một ca làm việc (Shift); đăng xuất
 * đóng ca. Một tài khoản chỉ có một ca mở tại một thời điểm.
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

	public AuthService(AccountRepository accountRepository, EmployeeRepository employeeRepository,
			ShiftRepository shiftRepository, PasswordEncoder passwordEncoder, JwtTokenService tokenService,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock, AccessService accessService) {
		this.accountRepository = accountRepository;
		this.employeeRepository = employeeRepository;
		this.shiftRepository = shiftRepository;
		this.passwordEncoder = passwordEncoder;
		this.tokenService = tokenService;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.accessService = accessService;
	}

	public LoginResponse login(LoginRequest request) {
		return transactionRetry.execute(() -> doLogin(request));
	}

	private LoginResponse doLogin(LoginRequest request) {
		String employeeId = request.employeeId().trim();
		Account account = authenticate(employeeId, request.password());
		Employee employee = employeeRepository.findWithStore(employeeId)
				.orElseThrow(() -> new ApiException(ApiErrorCode.INVALID_CREDENTIALS));
		if (!employee.isActive()) {
			throw new ApiException(ApiErrorCode.ACCOUNT_DISABLED);
		}

		LocalDateTime now = LocalDateTime.now(clock);
		List<Shift> openShifts = shiftRepository.findByAccountIdAndEndedAtIsNull(employeeId);
		if (!openShifts.isEmpty()) {
			if (!request.forceLogin()) {
				throw new ApiException(ApiErrorCode.ALREADY_LOGGED_IN);
			}
			// Phiên cũ (máy khác hoặc ứng dụng bị tắt đột ngột) bị đóng, token cũ mất hiệu lực.
			openShifts.forEach(shift -> shift.close(now));
		}

		// Nâng cấp mật khẩu MD5 cũ lên BCrypt ngay khi biết mật khẩu gốc.
		if (passwordEncoder.upgradeEncoding(account.getPasswordHash())) {
			account.changePasswordHash(passwordEncoder.encode(request.password()));
		}

		Shift shift = Shift.open(nextShiftId(now), employeeId, now);
		entityManager.persist(shift);
		entityManager.flush();

		JwtTokenService.IssuedToken token = tokenService.issue(employee, shift.getShiftId());
		return new LoginResponse(token.value(), token.expiresAt(), shift.getShiftId(), EmployeeMapper.toDto(employee),
				accessService.compute(employee));
	}

	@Transactional
	public void logout(CurrentEmployee current) {
		shiftRepository.findById(current.shiftId()).ifPresent(shift -> shift.close(LocalDateTime.now(clock)));
	}

	@Transactional(readOnly = true)
	public SessionDto session(CurrentEmployee current) {
		Employee employee = employeeRepository.findWithStore(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
		return new SessionDto(current.shiftId(), EmployeeMapper.toDto(employee), accessService.of(current));
	}

	@Transactional
	public void changePassword(ChangePasswordRequest request) {
		String employeeId = request.employeeId().trim();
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

	/** PH + 01 (ca sáng, trước 14h) / 02 (ca chiều) + ddMMyyyy + 4 chữ số. */
	private String nextShiftId(LocalDateTime now) {
		String prefix = "PH" + (now.getHour() < 14 ? "01" : "02") + ID_DATE.format(now);
		List<String> last = shiftRepository.findIdsWithPrefix(prefix, Limit.of(1));
		return SequentialIds.next(prefix, last.isEmpty() ? null : last.get(0));
	}
}
