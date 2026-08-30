package com.omegabook.server.vouchers;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherFailedAttemptDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherRejectReason;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Texts;
import com.omegabook.server.admin.SystemSettings;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.VoucherFailedAttempt;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.VoucherFailedAttemptRepository;

/**
 * Chống dò mã voucher (docs/nghiep-vu-voucher.md mục 3.8). Mỗi lần nhân viên nhập mã không có, chưa phát hành, đã huỷ
 * hoặc sai định dạng được ghi lại (transaction riêng nên vẫn lưu dù báo giá chỉ đọc và yêu cầu thất bại). Đủ
 * {@code omega.vouchers.max-failed-attempts} lần (mặc định 5) trong {@code omega.vouchers.failed-attempt-window}
 * (mặc định 10 phút) thì ô voucher của nhân viên bị khoá (lỗi {@code VOUCHER_ENTRY_LOCKED}, HTTP 429) cho tới khi
 * quản lí mở khoá ({@link #unlock}) hoặc các lần sai cũ ra khỏi khoảng thời gian đếm.
 * <p>
 * Mỗi lần xét mã đi qua {@link #reserve} (giữ chỗ, xếp hàng theo nhân viên) rồi {@link #settle} (giữ hoặc xoá dòng),
 * nên các yêu cầu gửi cùng lúc không vượt được giới hạn.
 */
@Service
public class VoucherGuard {

	/** Tiền tố khoá tư vấn theo nhân viên khi nhập voucher. */
	private static final String LOCK_PREFIX = "voucher-entry:";

	private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");

	private final VoucherFailedAttemptRepository attemptRepository;
	private final EmployeeRepository employeeRepository;
	private final VoucherAccess voucherAccess;
	private final Clock clock;
	private final SystemSettings settings;

	VoucherGuard(VoucherFailedAttemptRepository attemptRepository, EmployeeRepository employeeRepository,
			VoucherAccess voucherAccess, Clock clock, SystemSettings settings) {
		this.attemptRepository = attemptRepository;
		this.employeeRepository = employeeRepository;
		this.voucherAccess = voucherAccess;
		this.clock = clock;
		this.settings = settings;
	}

	/**
	 * Giữ chỗ một lần nhập TRƯỚC khi xét mã, trong transaction RIÊNG: xếp hàng các lần nhập của cùng nhân viên bằng
	 * khoá tư vấn, đếm lại các lần sai đang tính (kể cả lần đang xét dở của yêu cầu khác) và ném
	 * {@code VOUCHER_ENTRY_LOCKED} khi đã đủ; chưa đủ thì ghi ngay một dòng tạm (lí do {@code NOT_FOUND}) và commit.
	 * Nhờ vậy nhiều yêu cầu gửi cùng lúc cũng chỉ có tối đa {@code maxAttempts} mã được xét trong khoảng thời gian
	 * đếm. Người gọi phải gọi {@link #settle} sau khi xét xong. Lần bị chặn không được ghi.
	 *
	 * @param storeId cửa hàng nơi nhập (cửa hàng bán), có thể {@code null}
	 * @return mã dòng giữ chỗ
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public long reserve(String employeeId, String storeId, String input) {
		attemptRepository.lockAdvisory(LOCK_PREFIX + employeeId);
		LocalDateTime now = LocalDateTime.now(clock);
		int maxAttempts = settings.voucherMaxFailedAttempts();
		Duration window = settings.voucherFailedAttemptWindow();
		List<VoucherFailedAttempt> attempts = attemptRepository.findRecent(employeeId, now.minus(window));
		if (attempts.size() >= maxAttempts) {
			LocalDateTime until = lockedUntil(attempts, maxAttempts, window);
			throw new ApiException(ApiErrorCode.VOUCHER_ENTRY_LOCKED,
					"Bạn đã nhập sai mã voucher " + attempts.size() + " lần trong " + window.toMinutes()
							+ " phút nên ô voucher bị khoá tới " + TIME.format(until)
							+ ". Nhờ quản lí cửa hàng mở khoá nếu cần dùng voucher ngay",
					Map.of("errors", Map.of("lockedUntil", until.toString(), "failedAttempts",
							String.valueOf(attempts.size()))));
		}
		return attemptRepository.save(new VoucherFailedAttempt(employeeId, storeId, input,
				VoucherRejectReason.NOT_FOUND, now)).getId();
	}

	/** Nhân viên đang bị khoá ô voucher. */
	@Transactional(readOnly = true)
	public boolean isLocked(String employeeId) {
		return attemptRepository.findRecent(employeeId,
				LocalDateTime.now(clock).minus(settings.voucherFailedAttemptWindow())).size() >= settings
						.voucherMaxFailedAttempts();
	}

	/**
	 * Chốt lần nhập đã giữ chỗ ({@link #reserve}) trong transaction RIÊNG (vẫn lưu khi transaction của người gọi bị
	 * rollback hoặc chỉ đọc): lí do {@link VoucherRejectReason#failedAttempt()} thì giữ dòng với đúng lí do, còn lại
	 * (mã dùng được, lí do khác, {@code null} khi xét lỗi giữa chừng) thì xoá dòng.
	 */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void settle(long reservationId, VoucherRejectReason reason) {
		if (reason == null || !reason.failedAttempt()) {
			attemptRepository.deleteById(reservationId);
		} else if (reason != VoucherRejectReason.NOT_FOUND) {
			attemptRepository.updateReason(reservationId, reason);
		}
	}

	/**
	 * Mở khoá ô voucher cho nhân viên: các lần nhập sai đang tính không còn được đếm. Cần quyền quản lí voucher tại
	 * cửa hàng gốc của nhân viên và tại các cửa hàng nơi nhân viên đã nhập sai.
	 */
	@Transactional
	public VoucherUnlockResult unlock(CurrentEmployee current, String employeeId) {
		String id = Texts.normalizeId(Objects.requireNonNullElse(employeeId, ""));
		Employee employee = employeeRepository.findById(id).orElseThrow(() -> new ApiException(
				ApiErrorCode.EMPLOYEE_NOT_FOUND, "Không tìm thấy nhân viên " + id, Map.of("employeeId", id)));
		LocalDateTime now = LocalDateTime.now(clock);
		Set<String> stores = new LinkedHashSet<>();
		if (employee.getStoreId() != null) {
			stores.add(employee.getStoreId());
		}
		stores.addAll(attemptRepository.findUnclearedStores(id));
		stores.forEach(storeId -> voucherAccess.requireAt(current, Permission.VOUCHER_MANAGE, storeId));
		int cleared = attemptRepository.clear(id, current.employeeId(), now);
		return new VoucherUnlockResult(employee.getEmployeeId(), employee.getName(), cleared);
	}

	/**
	 * Nhân viên có lần nhập sai đang tính (trong khoảng thời gian đếm, chưa mở khoá), nhân viên bị khoá trước. Chỉ
	 * liệt kê nhân viên của các cửa hàng người xem có quyền quản lí voucher.
	 *
	 * @param storeId chỉ nhân viên có cửa hàng gốc này; {@code null} = mọi cửa hàng được xem
	 */
	@Transactional(readOnly = true)
	public List<VoucherEntryLockDto> locks(CurrentEmployee current, String storeId) {
		LocalDateTime now = LocalDateTime.now(clock);
		int maxAttempts = settings.voucherMaxFailedAttempts();
		Duration window = settings.voucherFailedAttemptWindow();
		Map<String, List<VoucherFailedAttempt>> byEmployee = new LinkedHashMap<>();
		for (VoucherFailedAttempt attempt : attemptRepository.findAllRecent(now.minus(window))) {
			byEmployee.computeIfAbsent(attempt.getEmployeeId(), key -> new ArrayList<>()).add(attempt);
		}
		String filter = storeId == null || storeId.isBlank() ? null : Texts.normalizeId(storeId);
		List<VoucherEntryLockDto> result = new ArrayList<>();
		Map<String, Employee> employees = new LinkedHashMap<>();
		employeeRepository.findAllById(byEmployee.keySet()).forEach(e -> employees.put(e.getEmployeeId(), e));
		byEmployee.forEach((employeeId, attempts) -> {
			Employee employee = employees.get(employeeId);
			String home = employee == null ? null : employee.getStoreId();
			String visibleAt = home != null ? home : attempts.get(0).getStoreId();
			if (filter != null && !filter.equals(home)) {
				return;
			}
			if (visibleAt == null || !voucherAccess.canAt(current, Permission.VOUCHER_MANAGE, visibleAt)) {
				return;
			}
			boolean locked = attempts.size() >= maxAttempts;
			result.add(new VoucherEntryLockDto(employeeId, employee == null ? null : employee.getName(), home,
					attempts.size(), locked, locked ? lockedUntil(attempts, maxAttempts, window) : null,
					attempts.stream().map(a -> new VoucherFailedAttemptDto(a.getAttemptedAt(), a.getStoreId(),
							a.getInput(), a.getReason())).toList()));
		});
		result.sort((a, b) -> Boolean.compare(b.locked(), a.locked()));
		return result;
	}

	/**
	 * Khoá tự hết khi lần sai thứ {@code maxAttempts} tính từ mới nhất ra khỏi khoảng thời gian đếm.
	 *
	 * @param attempts các lần sai đang tính, mới nhất trước
	 */
	private static LocalDateTime lockedUntil(List<VoucherFailedAttempt> attempts, int maxAttempts, Duration window) {
		return attempts.get(maxAttempts - 1).getAttemptedAt().plus(window);
	}
}
