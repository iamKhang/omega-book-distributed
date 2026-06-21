package ui;

import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import javax.swing.JTable;
import javax.swing.SwingConstants;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionGroup;
import com.omegabook.common.enums.PermissionScope;

/** Các mảnh giao diện dùng chung cho màn hình nhân viên và vai trò: bảng quyền theo nhóm. */
final class AccessViews {

	static final String CHECK = "✓";

	private AccessViews() {
	}

	/** Một dòng của bảng quyền: tiêu đề nhóm ({@code permission == null}) hoặc một quyền. */
	record PermissionRow(PermissionGroup group, Permission permission) {

		boolean header() {
			return permission == null;
		}
	}

	/** Các dòng theo nhóm: tiêu đề nhóm rồi các quyền của nhóm, theo thứ tự khai báo. */
	static List<PermissionRow> permissionRows() {
		List<PermissionRow> rows = new ArrayList<>();
		for (PermissionGroup group : PermissionGroup.values()) {
			rows.add(new PermissionRow(group, null));
			for (Permission permission : Permission.values()) {
				if (permission.group() == group) {
					rows.add(new PermissionRow(group, permission));
				}
			}
		}
		return rows;
	}

	/** Giải thích phạm vi của một quyền (để làm tooltip). */
	static String scopeHint(Permission permission) {
		return switch (permission.scope()) {
		case CHAIN -> "Toàn chuỗi: có ở một phân công bất kỳ là có";
		case STORE -> "Theo cửa hàng: chỉ có hiệu lực tại cửa hàng được phân công (phân công toàn chuỗi: mọi cửa hàng)";
		case HOME -> "Tại cửa hàng gốc: chỉ làm ở cửa hàng gốc của nhân viên, và phải được phân công tại đó";
		};
	}

	/** "Toàn chuỗi" hoặc tên cửa hàng. */
	static String scope(String storeId, Map<String, String> storeNames) {
		return storeId == null ? "Toàn chuỗi" : storeNames.getOrDefault(storeId, storeId);
	}

	/**
	 * Bảng quyền thực tế: mỗi quyền một dòng, mỗi cửa hàng một cột ("✓" là dùng được ở đó). Quyền toàn chuỗi đánh
	 * dấu ở cột "Toàn chuỗi".
	 */
	static DefaultTableModel effectiveModel(AccessDto access, List<StoreDto> stores) {
		List<String> columns = new ArrayList<>(List.of("Quyền", "Phạm vi", "Toàn chuỗi"));
		stores.forEach(store -> columns.add(store.name()));
		DefaultTableModel model = Ui.readOnlyModel(columns.toArray(String[]::new));
		for (PermissionRow row : permissionRows()) {
			List<Object> cells = new ArrayList<>();
			if (row.header()) {
				cells.add(row.group().displayName());
				while (cells.size() < columns.size()) {
					cells.add("");
				}
			} else {
				Permission permission = row.permission();
				cells.add("    " + permission.displayName());
				cells.add(permission.scope().displayName());
				cells.add(permission.scope() == PermissionScope.CHAIN && access.chain().contains(permission) ? CHECK
						: "");
				for (StoreDto store : stores) {
					cells.add(permission.scope() != PermissionScope.CHAIN && access.canAt(permission, store.storeId())
							? CHECK
							: "");
				}
			}
			model.addRow(cells.toArray());
		}
		return model;
	}

	/** Dòng tiêu đề nhóm in đậm, các ô đánh dấu canh giữa. */
	static void styleMatrix(JTable table, int firstMarkColumn) {
		List<PermissionRow> rows = permissionRows();
		DefaultTableCellRenderer renderer = new DefaultTableCellRenderer() {
			private static final long serialVersionUID = 1L;

			@Override
			public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
					boolean hasFocus, int row, int column) {
				Component cell = super.getTableCellRendererComponent(table, value, isSelected, hasFocus, row, column);
				int modelRow = table.convertRowIndexToModel(row);
				boolean header = modelRow < rows.size() && rows.get(modelRow).header();
				cell.setFont(header ? cell.getFont().deriveFont(Font.BOLD) : cell.getFont().deriveFont(Font.PLAIN));
				setHorizontalAlignment(column >= firstMarkColumn ? SwingConstants.CENTER : SwingConstants.LEFT);
				if (!header && modelRow < rows.size() && column < firstMarkColumn) {
					setToolTipText(scopeHint(rows.get(modelRow).permission()));
				} else {
					setToolTipText(null);
				}
				return cell;
			}
		};
		for (int i = 0; i < table.getColumnCount(); i++) {
			table.getColumnModel().getColumn(i).setCellRenderer(renderer);
		}
	}
}
