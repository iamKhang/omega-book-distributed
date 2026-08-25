package com.omegabook.fx.screens.staff;

import java.util.List;

import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionScope;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Ui;

import javafx.geometry.HPos;
import javafx.scene.Node;
import javafx.scene.control.Label;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.ColumnConstraints;
import javafx.scene.layout.GridPane;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;

/**
 * Bảng quyền thực tế theo cửa hàng: mỗi quyền một dòng (theo nhóm), cột "Toàn chuỗi" cho quyền toàn chuỗi và mỗi
 * cửa hàng một cột (dấu ✓: dùng được ở đó; quyền "tại cửa hàng gốc" chỉ dùng ở cửa hàng gốc). Có thể chỉ hiện các
 * quyền đang có.
 */
final class EffectiveGrid {

	private EffectiveGrid() {
	}

	/** Quyền dùng được ở cột {@code storeId} ({@code null}: cột "Toàn chuỗi"). */
	static boolean marked(AccessDto access, Permission permission, String storeId) {
		if (permission.scope() == PermissionScope.CHAIN) {
			return storeId == null && access.chain().contains(permission);
		}
		return storeId != null && access.canAt(permission, storeId);
	}

	static boolean any(AccessDto access, Permission permission, List<StoreDto> stores) {
		if (marked(access, permission, null)) {
			return true;
		}
		return stores.stream().anyMatch(store -> marked(access, permission, store.storeId()));
	}

	/** Số quyền dùng được ở ít nhất một nơi. */
	static long count(AccessDto access, List<StoreDto> stores) {
		return java.util.Arrays.stream(Permission.values()).filter(p -> any(access, p, stores)).count();
	}

	static Node build(AccessDto access, List<StoreDto> stores, boolean onlyHeld) {
		GridPane grid = new GridPane();
		grid.getStyleClass().add("ob-eff-grid");
		grid.setId("effective-grid");
		ColumnConstraints name = new ColumnConstraints();
		name.setHgrow(Priority.ALWAYS);
		name.setMinWidth(220);
		grid.getColumnConstraints().add(name);
		for (int i = 0; i <= stores.size(); i++) {
			ColumnConstraints column = new ColumnConstraints();
			column.setHalignment(HPos.CENTER);
			column.setMinWidth(84);
			grid.getColumnConstraints().add(column);
		}
		int row = 0;
		grid.add(Ui.label("Quyền", "ob-eff-head"), 0, row);
		grid.add(Ui.label("Toàn chuỗi", "ob-eff-head"), 1, row);
		for (int i = 0; i < stores.size(); i++) {
			Label head = Ui.label(stores.get(i).name(), "ob-eff-head");
			head.setWrapText(true);
			grid.add(head, i + 2, row);
		}
		row++;
		boolean alt = false;
		for (PermissionMatrix.Group group : PermissionMatrix.groups()) {
			List<Permission> shown = group.permissions().stream()
					.filter(p -> !onlyHeld || any(access, p, stores)).toList();
			if (shown.isEmpty()) {
				continue;
			}
			grid.add(Ui.label(group.group().displayName(), "ob-eff-group"), 0, row, stores.size() + 2, 1);
			row++;
			for (Permission permission : shown) {
				if (alt) {
					Region band = new Region();
					band.getStyleClass().add("ob-eff-row-alt");
					grid.add(band, 0, row, stores.size() + 2, 1);
				}
				alt = !alt;
				Label label = Ui.label(permission.displayName(), "ob-eff-name");
				label.setWrapText(true);
				label.setTooltip(new Tooltip(StaffParts.scopeHint(permission)));
				grid.add(Ui.row(Ui.SPACE_2, label, StaffParts.scopePill(permission)), 0, row);
				grid.add(cell(access, permission, null), 1, row);
				for (int i = 0; i < stores.size(); i++) {
					grid.add(cell(access, permission, stores.get(i).storeId()), i + 2, row);
				}
				row++;
			}
		}
		if (row == 1) {
			grid.add(Ui.label("Chưa có quyền nào", "text-muted"), 0, row, stores.size() + 2, 1);
		}
		return grid;
	}

	private static Node cell(AccessDto access, Permission permission, String storeId) {
		boolean on = marked(access, permission, storeId);
		StackPane cell = new StackPane(on ? Icons.of(Icons.SUCCESS, 16) : Ui.label("·"));
		cell.getStyleClass().add("ob-eff-cell");
		if (!on) {
			cell.getStyleClass().add("no");
		}
		cell.setId("eff-" + permission.name() + "-" + (storeId == null ? "chain" : storeId));
		cell.setUserData(on);
		return cell;
	}
}
