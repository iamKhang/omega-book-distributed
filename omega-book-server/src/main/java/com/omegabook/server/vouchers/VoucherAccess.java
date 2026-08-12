package com.omegabook.server.vouchers;

import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.access.AccessService;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.domain.Store;
import com.omegabook.server.domain.VoucherBatch;

/**
 * Quyền trên đợt voucher. Như khuyến mãi: thao tác trên đợt cần quyền tại MỌI cửa hàng đợt áp dụng (đợt toàn chuỗi:
 * mọi cửa hàng).
 * <ul>
 * <li>{@link Permission#VOUCHER_MANAGE}: tạo, sửa, kích hoạt, dừng, xoá nháp, sinh, nhập, phát hành, huỷ mã.</li>
 * <li>{@link Permission#VOUCHER_EXPORT}: xem mã không che, xuất toàn bộ mã, in phiếu.</li>
 * <li>Xem đợt (danh sách, chi tiết, mã đã che, lịch sử): có một trong hai quyền tại ít nhất một cửa hàng của đợt
 * (đợt toàn chuỗi: ở bất kì cửa hàng nào).</li>
 * </ul>
 */
@Component
public class VoucherAccess {

	private final AccessService accessService;

	VoucherAccess(AccessService accessService) {
		this.accessService = accessService;
	}

	/** Cần quyền quản lí voucher tại mọi cửa hàng (rỗng = toàn chuỗi). */
	public void requireManage(CurrentEmployee current, Collection<Store> stores) {
		require(current, Permission.VOUCHER_MANAGE, stores);
	}

	public void requireManage(CurrentEmployee current, VoucherBatch batch) {
		requireManage(current, batch.getStores());
	}

	public void requireExport(CurrentEmployee current, VoucherBatch batch) {
		require(current, Permission.VOUCHER_EXPORT, batch.getStores());
	}

	public boolean canManage(CurrentEmployee current, VoucherBatch batch) {
		return missing(current, Permission.VOUCHER_MANAGE, batch.getStores()).isEmpty();
	}

	/** Xem được mã không che của đợt (quyền xuất mã tại mọi cửa hàng của đợt). */
	public boolean canExport(CurrentEmployee current, VoucherBatch batch) {
		return missing(current, Permission.VOUCHER_EXPORT, batch.getStores()).isEmpty();
	}

	/** Cửa hàng người gọi có quyền quản lí hoặc xuất voucher. */
	public Set<String> viewStores(CurrentEmployee current) {
		AccessDto access = accessService.of(current);
		Set<String> stores = new HashSet<>(access.storesWith(Permission.VOUCHER_MANAGE));
		stores.addAll(access.storesWith(Permission.VOUCHER_EXPORT));
		return stores;
	}

	/** Người gọi có quyền ở mọi cửa hàng (không cần lọc danh sách). */
	public boolean viewsEverything(Set<String> viewStores) {
		return viewStores.containsAll(accessService.storeIds());
	}

	public void requireView(CurrentEmployee current, VoucherBatch batch) {
		Set<String> stores = viewStores(current);
		boolean visible = batch.isAllStores() ? !stores.isEmpty()
				: batch.getStores().stream().anyMatch(store -> stores.contains(store.getStoreId()));
		if (!visible) {
			throw new ApiException(ApiErrorCode.ACCESS_DENIED,
					"Bạn không có quyền xem đợt voucher " + batch.getBatchId() + " (đợt áp dụng "
							+ (batch.isAllStores() ? "toàn chuỗi"
									: "tại " + String.join(", ",
											batch.getStores().stream().map(Store::getStoreId).toList()))
							+ ")",
					Map.of("permission", Permission.VOUCHER_MANAGE.name()));
		}
	}

	/** Cần quyền tại cửa hàng (ví dụ cửa hàng gốc của nhân viên được mở khoá). */
	public void requireAt(CurrentEmployee current, Permission permission, String storeId) {
		accessService.requireAt(current, permission, storeId);
	}

	public boolean canAt(CurrentEmployee current, Permission permission, String storeId) {
		return accessService.canAt(current, permission, storeId);
	}

	private void require(CurrentEmployee current, Permission permission, Collection<Store> stores) {
		List<String> missing = missing(current, permission, stores);
		if (missing.isEmpty()) {
			return;
		}
		if (stores.isEmpty()) {
			throw new ApiException(ApiErrorCode.ACCESS_DENIED,
					"Đợt voucher toàn chuỗi cần quyền \"" + permission.displayName()
							+ "\" ở mọi cửa hàng; bạn chưa có quyền tại " + String.join(", ", missing)
							+ ". Hãy chọn cửa hàng áp dụng",
					Map.of("permission", permission.name(), "storeIds", missing));
		}
		throw new ApiException(ApiErrorCode.ACCESS_DENIED,
				"Bạn không có quyền \"" + permission.displayName() + "\" tại cửa hàng " + String.join(", ", missing),
				Map.of("permission", permission.name(), "storeIds", missing));
	}

	/** Cửa hàng còn thiếu quyền (rỗng = toàn chuỗi: xét mọi cửa hàng). */
	private List<String> missing(CurrentEmployee current, Permission permission, Collection<Store> stores) {
		List<String> storeIds = stores.isEmpty() ? accessService.storeIds()
				: stores.stream().map(Store::getStoreId).sorted().toList();
		return storeIds.stream().filter(storeId -> !accessService.canAt(current, permission, storeId)).toList();
	}
}
