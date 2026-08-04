package com.omegabook.server.cash;

import java.util.Map;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import com.omegabook.common.dto.cash.Confirmation;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.Texts;
import com.omegabook.server.domain.Account;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.AccountRepository;
import com.omegabook.server.repository.EmployeeRepository;

/**
 * Người thứ hai xác nhận ngay tại quầy bằng mật khẩu của chính họ (đồng kiểm khi kết ca, quản lý duyệt nộp tiền): phải
 * là nhân viên khác, đang làm việc, cùng cửa hàng.
 */
@Component
public class CashConfirmations {

	private final EmployeeRepository employeeRepository;
	private final AccountRepository accountRepository;
	private final PasswordEncoder passwordEncoder;
	private final AccessService accessService;

	public CashConfirmations(EmployeeRepository employeeRepository, AccountRepository accountRepository,
			PasswordEncoder passwordEncoder, AccessService accessService) {
		this.employeeRepository = employeeRepository;
		this.accountRepository = accountRepository;
		this.passwordEncoder = passwordEncoder;
		this.accessService = accessService;
	}

	/**
	 * @param actorId  người đang thao tác (không được tự xác nhận)
	 * @param required quyền người xác nhận phải có tại cửa hàng ({@code null} nếu không cần)
	 * @param role     vai trò hiện trong thông báo lỗi, ví dụ "Người đồng kiểm"
	 */
	public Employee confirm(Confirmation confirmation, Store store, String actorId, Permission required, String role) {
		String employeeId = Texts.normalizeId(confirmation.employeeId());
		Account account = accountRepository.findById(employeeId).orElse(null);
		Employee employee = employeeRepository.findWithStore(employeeId).orElse(null);
		if (employee == null || account == null || account.getPasswordHash() == null
				|| !passwordEncoder.matches(confirmation.password(), account.getPasswordHash())) {
			throw new ApiException(ApiErrorCode.CONFIRMATION_FAILED);
		}
		if (employee.getEmployeeId().equals(actorId)) {
			throw notAllowed(role + " phải là nhân viên khác", employeeId);
		}
		if (!employee.isActive()) {
			throw notAllowed(role + " " + employee.getName() + " đã thôi việc", employeeId);
		}
		if (employee.getStore() == null || !employee.getStore().getStoreId().equals(store.getStoreId())) {
			throw notAllowed(role + " " + employee.getName() + " không thuộc cửa hàng " + store.getName(), employeeId);
		}
		if (required != null && !holds(employee, required, store)) {
			throw notAllowed(role + " " + employee.getName() + " không có quyền \"" + required.displayName() + "\"",
					employeeId);
		}
		return employee;
	}

	public boolean holds(Employee employee, Permission permission, Store store) {
		return accessService.of(employee.getEmployeeId()).canAt(permission, store.getStoreId());
	}

	private static ApiException notAllowed(String message, String employeeId) {
		return new ApiException(ApiErrorCode.CONFIRMER_NOT_ALLOWED, message, Map.of("employeeId", employeeId));
	}
}
