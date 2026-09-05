package com.omegabook.server.cash;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.CashSession;
import com.omegabook.server.domain.Register;
import com.omegabook.server.domain.Store;
import com.omegabook.server.inventory.StoreContext;
import com.omegabook.server.repository.CashSessionRepository;
import com.omegabook.server.repository.RegisterRepository;

import jakarta.persistence.EntityManager;

/** Quầy thu ngân và cài đặt quỹ (tiền lẻ đầu ca, ngưỡng chênh lệch) của cửa hàng. */
@Service
public class RegisterService {

	private static final Pattern REGISTER_NUMBER = Pattern.compile("-Q(\\d+)$");

	private final RegisterRepository registerRepository;
	private final CashSessionRepository sessionRepository;
	private final StoreContext storeContext;
	private final AccessService accessService;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;

	public RegisterService(RegisterRepository registerRepository, CashSessionRepository sessionRepository,
			StoreContext storeContext, AccessService accessService, TransactionRetry transactionRetry,
			EntityManager entityManager) {
		this.registerRepository = registerRepository;
		this.sessionRepository = sessionRepository;
		this.storeContext = storeContext;
		this.accessService = accessService;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
	}

	/** Quầy của một cửa hàng (mặc định cửa hàng gốc) kèm ca đang mở. */
	@Transactional(readOnly = true)
	public List<RegisterDto> list(CurrentEmployee current, String storeId) {
		String store = storeId == null || storeId.isBlank() ? storeContext.storeId(current) : storeId.trim();
		requireView(current, store);
		Map<String, CashSession> open = sessionRepository.findOpenInStore(store).stream()
				.collect(Collectors.toMap(s -> s.getRegister().getRegisterId(), Function.identity()));
		return registerRepository.findInStore(store).stream()
				.map(r -> CashMapper.toDto(r, open.get(r.getRegisterId()))).toList();
	}

	public RegisterDto create(CurrentEmployee current, RegisterRequest request) {
		return transactionRetry.execute(() -> {
			Store store = storeContext.find(request.storeId());
			accessService.requireAt(current, Permission.CASH_MANAGE, store.getStoreId());
			String name = request.name().trim();
			if (registerRepository.existsByStoreStoreIdAndNameIgnoreCase(store.getStoreId(), name)) {
				throw FieldErrors.invalid("name", "Cửa hàng đã có quầy tên \"" + name + "\"");
			}
			int next = registerRepository.findIdsInStore(store.getStoreId()).stream().mapToInt(RegisterService::number)
					.max().orElse(0) + 1;
			Register register = new Register(store.getStoreId() + "-Q" + next, store, name);
			register.update(name, request.active());
			entityManager.persist(register);
			entityManager.flush();
			return CashMapper.toDto(register, null);
		});
	}

	public RegisterDto update(CurrentEmployee current, String registerId, RegisterRequest request) {
		return transactionRetry.execute(() -> {
			Register register = registerRepository.findForUpdate(registerId.trim()).orElseThrow(() -> notFound(registerId));
			String storeId = register.getStore().getStoreId();
			accessService.requireAt(current, Permission.CASH_MANAGE, storeId);
			if (!storeId.equals(request.storeId().trim())) {
				throw FieldErrors.invalid("storeId", "Không chuyển quầy sang cửa hàng khác");
			}
			String name = request.name().trim();
			if (registerRepository.existsByStoreStoreIdAndNameIgnoreCaseAndRegisterIdNot(storeId, name,
					register.getRegisterId())) {
				throw FieldErrors.invalid("name", "Cửa hàng đã có quầy tên \"" + name + "\"");
			}
			CashSession open = sessionRepository.findOpenAt(register.getRegisterId()).orElse(null);
			if (!request.active() && open != null) {
				throw new ApiException(ApiErrorCode.CASH_SESSION_ALREADY_OPEN,
						"Quầy " + register.getName() + " đang có ca chưa kết; kết ca trước khi ngưng sử dụng quầy",
						Map.of("sessionId", open.getSessionId()));
			}
			register.update(name, request.active());
			entityManager.flush();
			return CashMapper.toDto(register, open);
		});
	}

	@Transactional(readOnly = true)
	public CashSettingsDto settings(CurrentEmployee current, String storeId) {
		Store store = storeContext.find(storeId);
		requireView(current, store.getStoreId());
		return toDto(store);
	}

	public CashSettingsDto updateSettings(CurrentEmployee current, String storeId, CashSettingsRequest request) {
		return transactionRetry.execute(() -> {
			Store store = storeContext.find(storeId);
			accessService.requireAt(current, Permission.CASH_MANAGE, store.getStoreId());
			store.updateCashSettings(request.openingFloat(), request.varianceTolerance());
			entityManager.flush();
			return toDto(store);
		});
	}

	Register find(String registerId) {
		String id = registerId == null ? "" : registerId.trim();
		return registerRepository.findWithStore(id).orElseThrow(() -> notFound(id));
	}

	/** Thu ngân xem quầy của cửa hàng gốc; người có quyền xem, quản lý quỹ xem cửa hàng mình được giao. */
	private void requireView(CurrentEmployee current, String storeId) {
		var access = accessService.of(current);
		boolean cashier = storeId.equals(access.homeStoreId()) && access.canAt(Permission.SALE_CREATE, storeId);
		// DEVICE_MANAGE: người đăng kí máy quầy web phải thấy các quầy để chọn
		if (!cashier && !access.canAt(Permission.CASH_VIEW, storeId)
				&& !access.canAt(Permission.CASH_MANAGE, storeId)
				&& !access.canAt(Permission.DEVICE_MANAGE, storeId)) {
			throw AccessService.denied(Permission.CASH_VIEW, storeId);
		}
	}

	private static CashSettingsDto toDto(Store store) {
		return new CashSettingsDto(store.getStoreId(), store.getName(), store.getOpeningFloat(),
				store.getVarianceTolerance());
	}

	private static int number(String registerId) {
		Matcher matcher = REGISTER_NUMBER.matcher(registerId);
		return matcher.find() ? Integer.parseInt(matcher.group(1)) : 0;
	}

	static ApiException notFound(String registerId) {
		String id = registerId == null ? "" : registerId.trim();
		return new ApiException(ApiErrorCode.REGISTER_NOT_FOUND, "Không tìm thấy quầy " + id,
				Map.of("registerId", id));
	}
}
