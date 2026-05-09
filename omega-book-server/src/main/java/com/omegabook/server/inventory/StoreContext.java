package com.omegabook.server.inventory;

import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.enums.EmployeeRole;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.StoreRepository;

/** Cửa hàng của người đang gọi API; nhân viên chỉ thao tác trên chứng từ của cửa hàng mình. */
@Component
public class StoreContext {

	private final EmployeeRepository employeeRepository;
	private final StoreRepository storeRepository;

	public StoreContext(EmployeeRepository employeeRepository, StoreRepository storeRepository) {
		this.employeeRepository = employeeRepository;
		this.storeRepository = storeRepository;
	}

	/** Nhân viên (đã tải cửa hàng). */
	public Employee employee(CurrentEmployee current) {
		return employeeRepository.findWithStore(current.employeeId())
				.orElseThrow(() -> new ApiException(ApiErrorCode.UNAUTHENTICATED));
	}

	public Store storeOf(Employee employee) {
		if (employee.getStore() == null) {
			throw new ApiException(ApiErrorCode.NO_STORE_ASSIGNED);
		}
		return employee.getStore();
	}

	public String storeId(CurrentEmployee current) {
		return storeOf(employee(current)).getStoreId();
	}

	public Store find(String storeId) {
		String id = storeId.trim();
		return storeRepository.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.STORE_NOT_FOUND,
				"Không tìm thấy cửa hàng " + id, Map.of("storeId", id)));
	}

	/** Chứng từ phải thuộc cửa hàng của nhân viên. */
	public void requireSameStore(Employee employee, Store store) {
		if (!storeOf(employee).getStoreId().equals(store.getStoreId())) {
			throw new ApiException(ApiErrorCode.OTHER_STORE,
					"Chứng từ thuộc cửa hàng " + store.getName() + ", bạn chỉ thao tác được ở cửa hàng của mình",
					Map.of("storeId", store.getStoreId()));
		}
	}

	/**
	 * Cửa hàng được xem số liệu: nhân viên bán hàng chỉ xem cửa hàng mình (bỏ qua tham số), cửa hàng trưởng và
	 * kế toán xem được mọi cửa hàng (mặc định cửa hàng mình).
	 */
	public String viewableStore(CurrentEmployee current, String requested) {
		Employee employee = employee(current);
		if (requested == null || requested.isBlank() || current.role() == EmployeeRole.SALES_STAFF) {
			return storeOf(employee).getStoreId();
		}
		return find(requested).getStoreId();
	}

	/** Nhân viên bán hàng chỉ xem được chứng từ của cửa hàng mình. */
	public void requireViewable(CurrentEmployee current, Store store) {
		if (current.role() == EmployeeRole.SALES_STAFF) {
			requireSameStore(employee(current), store);
		}
	}
}
