package com.omegabook.server.inventory;

import java.util.Collection;
import java.util.Map;

import org.springframework.stereotype.Component;

import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Employee;
import com.omegabook.server.domain.Store;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.StoreRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/** Cửa hàng của người đang gọi API; nhân viên chỉ thao tác trên chứng từ của cửa hàng mình. */
@Component
public class StoreContext {

	private final EmployeeRepository employeeRepository;
	private final StoreRepository storeRepository;
	private final EntityManager entityManager;

	public StoreContext(EmployeeRepository employeeRepository, StoreRepository storeRepository,
			EntityManager entityManager) {
		this.employeeRepository = employeeRepository;
		this.storeRepository = storeRepository;
		this.entityManager = entityManager;
	}

	/**
	 * Khoá dòng cửa hàng (chia sẻ) tới hết transaction, đọc lại trạng thái và kiểm tra cửa hàng đang hoạt động. Dùng khi
	 * lập chứng từ làm cửa hàng chưa ngừng hoạt động được (ca, phiếu chuyển, đơn đặt hàng, kiểm kê, đổi trả): lệnh ngừng
	 * hoạt động khoá ghi cùng dòng nên hai việc không chen nhau.
	 */
	public Store lockActive(Store store) {
		return lockActive(store, LockModeType.PESSIMISTIC_READ);
	}

	public Store lockActive(Store store, LockModeType mode) {
		entityManager.refresh(store, mode);
		return requireActive(store);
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

	/**
	 * Cửa hàng gốc, phải đang hoạt động: dùng khi tác nghiệp (bán, mở ca, lập chứng từ) tại cửa hàng gốc.
	 */
	public Store operatingStoreOf(Employee employee) {
		return requireActive(storeOf(employee));
	}

	/** Cửa hàng phải đang hoạt động (bán, mở ca, nhận hàng, chọn cho chứng từ mới). */
	public static Store requireActive(Store store) {
		if (!store.isActive()) {
			throw inactive(store);
		}
		return store;
	}

	/**
	 * Các cửa hàng được chọn cho chương trình, đợt voucher: cửa hàng ngừng hoạt động chỉ được giữ nếu đã có từ trước
	 * ({@code alreadyLinked}), không thêm mới được.
	 */
	public static void requireActive(Collection<Store> stores, Collection<String> alreadyLinked) {
		for (Store store : stores) {
			if (!store.isActive() && !alreadyLinked.contains(store.getStoreId())) {
				throw inactive(store);
			}
		}
	}

	public static ApiException inactive(Store store) {
		return new ApiException(ApiErrorCode.STORE_INACTIVE,
				"Cửa hàng " + store.getName() + " (" + store.getStoreId() + ") đã ngừng hoạt động",
				Map.of("storeId", store.getStoreId()));
	}

	public Store find(String storeId) {
		String id = storeId.trim();
		return storeRepository.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.STORE_NOT_FOUND,
				"Không tìm thấy cửa hàng " + id, Map.of("storeId", id)));
	}
}
