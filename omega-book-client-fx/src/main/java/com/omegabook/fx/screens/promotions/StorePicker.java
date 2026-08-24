package com.omegabook.fx.screens.promotions;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.ui.Ui;

import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.RadioButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Chọn nơi áp dụng: toàn chuỗi hoặc một số cửa hàng. Chỉ chọn được cửa hàng mình có quyền quản lí ({@code permission});
 * toàn chuỗi cần quyền ở mọi cửa hàng. Mặc định: toàn chuỗi nếu được, không thì cửa hàng gốc. Server kiểm tra lại.
 */
public final class StorePicker {

	private final Permission permission;
	private final List<StoreDto> stores;
	private final RadioButton all = new RadioButton("Toàn chuỗi");
	private final RadioButton some = new RadioButton("Chọn cửa hàng");
	private final Map<String, CheckBox> boxes = new LinkedHashMap<>();
	private final Label error = new Label();
	private final VBox node;
	private boolean locked;
	private Runnable onChange = () -> {
	};

	public StorePicker(List<StoreDto> stores, Permission permission) {
		this.stores = List.copyOf(stores);
		this.permission = permission;
		ToggleGroup group = new ToggleGroup();
		all.setToggleGroup(group);
		some.setToggleGroup(group);
		all.setId("stores-all");
		some.setId("stores-some");
		FlowPane list = new FlowPane(Ui.SPACE_3, Ui.SPACE_2);
		list.getStyleClass().add("promo-stores");
		for (StoreDto store : this.stores) {
			CheckBox box = new CheckBox(store.name());
			box.setId("store-" + Ui.slug(store.storeId()));
			boolean allowed = allowed(store.storeId());
			box.setTooltip(new Tooltip(allowed ? store.storeId() + (store.address() == null ? "" : " - " + store.address())
					: "Bạn không có quyền quản lí tại cửa hàng này"));
			box.selectedProperty().addListener((obs, old, now) -> changed());
			boxes.put(store.storeId(), box);
			list.getChildren().add(box);
		}
		group.selectedToggleProperty().addListener((obs, old, now) -> {
			update();
			changed();
		});
		error.setId("stores-error");
		node = new VBox(Ui.SPACE_2, new HBox(Ui.SPACE_4, all, some), list, error);
		node.getStyleClass().add("promo-store-picker");
	}

	private boolean allowed(String storeId) {
		return ClientContext.canAt(permission, storeId);
	}

	/** Có quyền ở mọi cửa hàng (được chọn toàn chuỗi). */
	public boolean everyStore() {
		return !stores.isEmpty() && stores.stream().allMatch(s -> allowed(s.storeId()));
	}

	/** Mặc định cho chương trình, đợt mới. */
	public void defaults() {
		if (everyStore()) {
			all.setSelected(true);
		} else {
			some.setSelected(true);
			all.setDisable(true);
			all.setTooltip(new Tooltip("Áp dụng toàn chuỗi cần quyền quản lí ở mọi cửa hàng"));
			CheckBox home = boxes.get(ClientContext.homeStoreId());
			if (home != null && allowed(ClientContext.homeStoreId())) {
				home.setSelected(true);
			}
		}
		update();
	}

	/** Lựa chọn đã lưu của chương trình, đợt đang sửa. */
	public void select(boolean allStores, Collection<StoreDto> selected) {
		(allStores ? all : some).setSelected(true);
		for (StoreDto store : selected) {
			CheckBox box = boxes.get(store.storeId());
			if (box != null) {
				box.setSelected(true);
			}
		}
		update();
	}

	/** Không đổi được (chương trình đang chạy, đợt đã kích hoạt). */
	public void lock() {
		locked = true;
		update();
	}

	private void update() {
		all.setDisable(locked || !everyStore());
		some.setDisable(locked);
		boolean pick = some.isSelected() && !locked;
		boxes.forEach((id, box) -> box.setDisable(!pick || !allowed(id)));
	}

	private void changed() {
		onChange.run();
	}

	public void setOnChange(Runnable action) {
		onChange = action == null ? () -> {
		} : action;
	}

	public boolean allStores() {
		return all.isSelected();
	}

	/** Cửa hàng đã chọn (rỗng khi toàn chuỗi). */
	public List<String> selectedIds() {
		List<String> ids = new ArrayList<>();
		if (some.isSelected()) {
			boxes.forEach((id, box) -> {
				if (box.isSelected()) {
					ids.add(id);
				}
			});
		}
		return ids;
	}

	/** Tên các cửa hàng đã chọn (để viết câu xem trước). */
	public List<String> selectedNames() {
		List<String> ids = selectedIds();
		return stores.stream().filter(s -> ids.contains(s.storeId())).map(StoreDto::name).toList();
	}

	public VBox node() {
		return node;
	}

	/** Nhãn lỗi của nhóm (gắn vào {@link FieldTargets#label}). */
	public Label error() {
		return error;
	}

	public CheckBox box(String storeId) {
		return boxes.get(storeId);
	}
}
