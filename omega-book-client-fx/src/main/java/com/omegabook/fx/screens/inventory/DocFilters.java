package com.omegabook.fx.screens.inventory;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.DateRangeFilter;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListQuery;

/**
 * Bộ lọc chung của danh sách chứng từ kho (như {@code DocumentScreen} của Swing): trạng thái, nhà cung cấp, cửa hàng
 * (khi xem được ở hơn một cửa hàng), khoảng ngày. {@link #query} đổi điều kiện đã chụp thành {@link DocumentQuery}.
 */
public final class DocFilters {

	private final Permission view;
	private final FilterChip<Object> status;
	private final FilterChip<String> supplier;
	private final FilterChip<String> store;
	private final DateRangeFilter dates = new DateRangeFilter("Ngày");

	/**
	 * @param view      quyền xem loại chứng từ (để biết các cửa hàng được lọc)
	 * @param suppliers có lọc theo nhà cung cấp
	 * @param statuses  các trạng thái để lọc (rỗng: không có chip trạng thái)
	 */
	public DocFilters(Permission view, boolean suppliers, Enum<?>... statuses) {
		this.view = view;
		if (statuses.length > 0) {
			List<Choice<Object>> choices = new ArrayList<>();
			choices.add(Choice.all("Tất cả"));
			for (Enum<?> value : statuses) {
				choices.add(new Choice<>(Formats.label(value), value));
			}
			status = new FilterChip<>("Trạng thái", choices);
		} else {
			status = null;
		}
		supplier = suppliers ? new FilterChip<>("Nhà cung cấp", List.of(Choice.all("Tất cả"))) : null;
		store = Stores.canChoose(view) ? new FilterChip<>("Cửa hàng", List.of(Choice.all("Tất cả"))) : null;
	}

	public List<Filter> filters() {
		List<Filter> list = new ArrayList<>();
		if (status != null) {
			list.add(status);
		}
		if (supplier != null) {
			list.add(supplier);
		}
		if (store != null) {
			list.add(store);
		}
		list.add(dates);
		return list;
	}

	/** Nạp lựa chọn nhà cung cấp, cửa hàng từ server (không chặn màn hình). Gọi trên luồng JavaFX. */
	public void loadChoices() {
		if (supplier != null) {
			Tasks.call(() -> ClientContext.api().suppliers(null)).onSuccess(list -> {
				List<Choice<String>> choices = new ArrayList<>();
				choices.add(Choice.all("Tất cả"));
				for (SupplierDto item : list) {
					choices.add(new Choice<>(item.supplierId() + " - " + item.name(), item.supplierId()));
				}
				supplier.setChoices(choices);
			}).errorPrefix("Không tải được danh sách nhà cung cấp: ").start();
		}
		if (store != null) {
			Tasks.call(() -> ClientContext.api().stores()).onSuccess(list -> {
				List<Choice<String>> choices = new ArrayList<>();
				choices.add(Choice.all("Tất cả"));
				for (StoreDto item : list) {
					if (Stores.canAt(view, item.storeId())) {
						choices.add(new Choice<>(item.name(), item.storeId()));
					}
				}
				store.setChoices(choices);
			}).errorPrefix("Không tải được danh sách cửa hàng: ").start();
		}
	}

	/** Điều kiện gửi server từ điều kiện đã chụp (đọc được trên luồng nền). */
	public DocumentQuery query(ListQuery query) {
		DateRangeFilter.Range range = query.range(dates);
		return new DocumentQuery(query.text(), status == null ? null : (Enum<?>) query.value(status),
				supplier == null ? null : query.value(supplier), store == null ? null : query.value(store),
				range.from(), range.to());
	}

	public FilterChip<Object> status() {
		return status;
	}

	public FilterChip<String> store() {
		return store;
	}

	public FilterChip<String> supplier() {
		return supplier;
	}
}
