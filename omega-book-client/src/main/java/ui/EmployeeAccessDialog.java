package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.awt.Window;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.AccessRequest;
import com.omegabook.common.dto.staff.AssignmentRequest;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.OverrideRequest;
import com.omegabook.common.dto.staff.PermissionOverrideDto;
import com.omegabook.common.dto.staff.RoleAssignmentDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionScope;

/**
 * Phân công vai trò và quyền lẻ của một nhân viên (docs/phan-quyen.md). Thay đổi chỉ gửi lên server khi bấm "Lưu";
 * server kiểm tra mọi chốt chặn (không tự sửa mình, chỉ giao quyền mình có...) và trả về quyền thực tế mới.
 */
final class EmployeeAccessDialog {

	/** Dữ liệu cần để mở hộp thoại, tải trên luồng nền. */
	record Data(EmployeeAccessDto access, List<RoleDto> roles, List<StoreDto> stores) {

		static Data load(OmegaBookApi api, String employeeId) {
			EmployeeAccessDto access = api.employeeAccess(employeeId);
			boolean canAssign = ClientContext.canAnywhere(Permission.ACCESS_ASSIGN, Permission.ROLE_MANAGE);
			return new Data(access, canAssign ? api.roles() : List.of(), api.stores());
		}
	}

	private record Assignment(String roleId, String roleName, String storeId) {
	}

	private record Adjustment(Permission permission, String storeId, boolean grant) {
	}

	private final OmegaBookApi api = ClientContext.api();
	private final JDialog dialog;
	private final String employeeId;
	private final List<RoleDto> roles;
	private final List<StoreDto> stores;
	private final Map<String, String> storeNames = new HashMap<>();
	private final boolean editable;

	private final List<Assignment> assignments = new ArrayList<>();
	private final List<Adjustment> overrides = new ArrayList<>();
	private boolean dirty;

	private final DefaultTableModel assignmentModel = Ui.readOnlyModel("Vai trò", "Phạm vi");
	private final JTable assignmentTable = Ui.table(assignmentModel);
	private final DefaultTableModel overrideModel = Ui.readOnlyModel("Quyền", "Loại", "Áp dụng tại");
	private final JTable overrideTable = Ui.table(overrideModel);
	private final JTable effectiveTable = Ui.table(Ui.readOnlyModel());
	private final JLabel lbl_effective = new JLabel();
	private final JLabel lbl_header = Ui.bold("");
	private final JButton btn_addRole = Ui.button("Thêm vai trò", "add.svg");
	private final JButton btn_removeRole = Ui.button("Gỡ", "close.svg");
	private final JButton btn_addOverride = Ui.button("Thêm quyền lẻ", "add.svg");
	private final JButton btn_removeOverride = Ui.button("Gỡ", "close.svg");
	private final JButton btn_save = Ui.primaryButton("Lưu", "check.svg");
	private final JButton btn_close = new JButton("Đóng");
	private final BusyGuard guard;

	private EmployeeAccessDialog(Component parent, Data data) {
		this.employeeId = data.access().employeeId();
		this.roles = data.roles();
		this.stores = data.stores();
		stores.forEach(store -> storeNames.put(store.storeId(), store.name()));
		boolean self = ClientContext.employee() != null && ClientContext.employee().employeeId().equals(employeeId);
		editable = !self && ClientContext.canAnywhere(Permission.ACCESS_ASSIGN);

		Window owner = parent == null ? null : SwingUtilities.getWindowAncestor(parent);
		dialog = new JDialog(owner, "Phân quyền nhân viên " + employeeId, JDialog.ModalityType.APPLICATION_MODAL);
		guard = new BusyGuard(dialog.getRootPane(), btn_save, btn_close, btn_addRole, btn_removeRole, btn_addOverride,
				btn_removeOverride);

		JPanel root = new JPanel(new BorderLayout(0, 8));
		root.setBorder(BorderFactory.createEmptyBorder(10, 12, 10, 12));
		JPanel top = new JPanel(new BorderLayout());
		top.add(lbl_header, BorderLayout.NORTH);
		String note = self ? "Bạn không tự sửa quyền của mình được; nhờ người quản lý thực hiện."
				: editable ? "Chỉ giao được vai trò, quyền mà bạn có tại phạm vi đó. Trừ quyền luôn thắng cộng quyền."
						: "Bạn chỉ được xem phân quyền của nhân viên này.";
		top.add(new JLabel(note), BorderLayout.SOUTH);
		root.add(top, BorderLayout.NORTH);

		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Vai trò được phân công", listPanel(assignmentTable, btn_addRole, btn_removeRole));
		tabs.addTab("Quyền lẻ (cộng/trừ)", listPanel(overrideTable, btn_addOverride, btn_removeOverride));
		JPanel effective = new JPanel(new BorderLayout(0, 4));
		effective.add(lbl_effective, BorderLayout.NORTH);
		effective.add(new JScrollPane(effectiveTable), BorderLayout.CENTER);
		tabs.addTab("Quyền thực tế", effective);
		root.add(tabs, BorderLayout.CENTER);

		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
		buttons.add(btn_close);
		if (editable) {
			buttons.add(btn_save);
		}
		root.add(buttons, BorderLayout.SOUTH);

		btn_addRole.addActionListener(e -> addAssignment());
		btn_removeRole.addActionListener(e -> removeSelected(assignmentTable, assignments));
		btn_addOverride.addActionListener(e -> addOverride());
		btn_removeOverride.addActionListener(e -> removeSelected(overrideTable, overrides));
		btn_save.addActionListener(e -> save());
		btn_close.addActionListener(e -> close());
		dialog.setDefaultCloseOperation(JDialog.DO_NOTHING_ON_CLOSE);
		dialog.addWindowListener(new java.awt.event.WindowAdapter() {
			@Override
			public void windowClosing(java.awt.event.WindowEvent e) {
				close();
			}
		});
		if (!editable) {
			for (JButton button : List.of(btn_addRole, btn_removeRole, btn_addOverride, btn_removeOverride)) {
				button.setVisible(false);
			}
		}

		apply(data.access());
		dialog.setContentPane(root);
		dialog.setSize(new Dimension(900, 620));
		dialog.setLocationRelativeTo(owner);
	}

	/** Mở hộp thoại (chặn tới khi đóng). */
	static void show(Component parent, Data data) {
		new EmployeeAccessDialog(parent, data).dialog.setVisible(true);
	}

	private static JPanel listPanel(JTable table, JButton add, JButton remove) {
		JPanel panel = new JPanel(new BorderLayout(0, 4));
		panel.add(new JScrollPane(table), BorderLayout.CENTER);
		panel.add(Ui.row(add, remove), BorderLayout.SOUTH);
		return panel;
	}

	/** Hiện dữ liệu server trả về (khi mở và sau khi lưu). */
	private void apply(EmployeeAccessDto access) {
		lbl_header.setText(access.employeeName() + " (" + access.employeeId() + "), cửa hàng gốc: "
				+ AccessViews.scope(access.homeStoreId(), storeNames));
		assignments.clear();
		for (RoleAssignmentDto a : access.assignments()) {
			assignments.add(new Assignment(a.roleId(), a.roleName(), a.storeId()));
		}
		overrides.clear();
		for (PermissionOverrideDto o : access.overrides()) {
			overrides.add(new Adjustment(o.permission(), o.storeId(), o.grant()));
		}
		effectiveTable.setModel(AccessViews.effectiveModel(access.effective(), stores));
		AccessViews.styleMatrix(effectiveTable, 2);
		Ui.columnWidths(effectiveTable, 260, 130);
		lbl_effective.setText(access.effective().admin()
				? "Quản trị hệ thống: có mọi quyền ở mọi cửa hàng (quyền lẻ không áp dụng)."
				: "Dấu ✓: dùng được tại đó. Quyền \"tại cửa hàng gốc\" chỉ dùng ở cửa hàng gốc.");
		setDirty(false);
		render();
	}

	private void render() {
		assignmentModel.setRowCount(0);
		for (Assignment a : assignments) {
			assignmentModel.addRow(new Object[] { a.roleName(), AccessViews.scope(a.storeId(), storeNames) });
		}
		overrideModel.setRowCount(0);
		for (Adjustment o : overrides) {
			overrideModel.addRow(new Object[] { o.permission().displayName(), o.grant() ? "Cộng quyền" : "Trừ quyền",
					AccessViews.scope(o.storeId(), storeNames) });
		}
	}

	private void setDirty(boolean value) {
		dirty = value;
		btn_save.setEnabled(value);
		if (value) {
			lbl_effective.setText("Có thay đổi chưa lưu: bấm \"Lưu\" để server tính lại quyền thực tế.");
		}
	}

	private JComboBox<Choice<String>> scopeCombo(boolean chainOnly) {
		JComboBox<Choice<String>> combo = new JComboBox<>();
		fillScopes(combo, chainOnly);
		return combo;
	}

	private void fillScopes(JComboBox<Choice<String>> combo, boolean chainOnly) {
		combo.removeAllItems();
		combo.addItem(new Choice<>("Toàn chuỗi (mọi cửa hàng)", null));
		if (!chainOnly) {
			for (StoreDto store : stores) {
				combo.addItem(new Choice<>(store.name(), store.storeId()));
			}
		}
	}

	private void addAssignment() {
		if (roles.isEmpty()) {
			Toasts.warning("Không tải được danh sách vai trò");
			return;
		}
		JComboBox<Choice<RoleDto>> cmb_role = new JComboBox<>();
		roles.forEach(role -> cmb_role.addItem(new Choice<>(role.name(), role)));
		JComboBox<Choice<String>> cmb_scope = scopeCombo(false);
		JLabel lbl_description = new JLabel();
		Runnable describe = () -> {
			RoleDto role = Choice.selected(cmb_role);
			lbl_description.setText(role == null ? "" : "<html><i>" + Ui.text(role.description()) + "</i></html>");
		};
		cmb_role.addActionListener(e -> describe.run());
		describe.run();
		lbl_description.setPreferredSize(new Dimension(420, 40));

		JPanel form = form(new Object[][] { { "Vai trò:", cmb_role }, { "Phạm vi:", cmb_scope },
				{ "", lbl_description } });
		Assignment added = FormDialog.show(dialog, "Thêm phân công", form, "Thêm", () -> {
			RoleDto role = Choice.selected(cmb_role);
			String storeId = Choice.selected(cmb_scope);
			if (role.admin() && storeId != null) {
				return FormDialog.invalid(cmb_scope, "Quản trị hệ thống chỉ phân công ở phạm vi toàn chuỗi");
			}
			for (Assignment a : assignments) {
				if (a.roleId().equals(role.roleId()) && Objects.equals(a.storeId(), storeId)) {
					return FormDialog.invalid(cmb_role, "Nhân viên đã có vai trò này ở phạm vi đó");
				}
			}
			Assignment value = new Assignment(role.roleId(), role.name(), storeId);
			return () -> value;
		});
		if (added != null) {
			assignments.add(added);
			setDirty(true);
			render();
		}
	}

	private void addOverride() {
		JComboBox<Choice<Permission>> cmb_permission = new JComboBox<>();
		for (AccessViews.PermissionRow row : AccessViews.permissionRows()) {
			if (!row.header()) {
				cmb_permission.addItem(new Choice<>(row.group().displayName() + " › " + row.permission().displayName(),
						row.permission()));
			}
		}
		JComboBox<Choice<String>> cmb_scope = scopeCombo(false);
		JLabel lbl_scope = new JLabel();
		Runnable update = () -> {
			Permission permission = Choice.selected(cmb_permission);
			boolean chain = permission != null && permission.scope() == PermissionScope.CHAIN;
			fillScopes(cmb_scope, chain);
			lbl_scope.setText(permission == null ? "" : AccessViews.scopeHint(permission));
		};
		cmb_permission.addActionListener(e -> update.run());
		update.run();
		JRadioButton rad_grant = new JRadioButton("Cộng quyền", true);
		JRadioButton rad_deny = new JRadioButton("Trừ quyền (thắng mọi vai trò)");
		ButtonGroup group = new ButtonGroup();
		group.add(rad_grant);
		group.add(rad_deny);

		JPanel form = form(new Object[][] { { "Quyền:", cmb_permission }, { "", lbl_scope },
				{ "Áp dụng tại:", cmb_scope }, { "Loại:", Ui.row(rad_grant, rad_deny) } });
		Adjustment added = FormDialog.show(dialog, "Thêm quyền lẻ", form, "Thêm", () -> {
			Permission permission = Choice.selected(cmb_permission);
			String storeId = Choice.selected(cmb_scope);
			for (Adjustment o : overrides) {
				if (o.permission() == permission && Objects.equals(o.storeId(), storeId)) {
					return FormDialog.invalid(cmb_permission, "Đã có quyền lẻ này ở phạm vi đó; gỡ trước khi thêm lại");
				}
			}
			Adjustment value = new Adjustment(permission, storeId, rad_grant.isSelected());
			return () -> value;
		});
		if (added != null) {
			overrides.add(added);
			setDirty(true);
			render();
		}
	}

	private void removeSelected(JTable table, List<?> items) {
		int row = table.getSelectedRow();
		if (row < 0) {
			Toasts.info("Chọn một dòng để gỡ");
			return;
		}
		items.remove(table.convertRowIndexToModel(row));
		setDirty(true);
		render();
	}

	private void save() {
		AccessRequest request = new AccessRequest(
				assignments.stream().map(a -> new AssignmentRequest(a.roleId(), a.storeId())).toList(),
				overrides.stream().map(o -> new OverrideRequest(o.permission(), o.storeId(), o.grant())).toList());
		guard.run(() -> api.updateEmployeeAccess(employeeId, request), saved -> {
			apply(saved);
			Toasts.success("Đã lưu phân quyền của " + saved.employeeName());
		}, error -> FormDialog.error(dialog, Toasts.message(error)));
	}

	private void close() {
		if (guard.isBusy()) {
			return;
		}
		if (dirty && !FormDialog.confirm(dialog, "Chưa lưu", "Bỏ các thay đổi chưa lưu?")) {
			return;
		}
		dialog.dispose();
	}

	/** Form hai cột: nhãn bên trái, ô nhập bên phải. */
	static JPanel form(Object[][] fields) {
		JPanel form = new JPanel(new GridBagLayout());
		GridBagConstraints c = new GridBagConstraints();
		c.insets = new Insets(4, 4, 4, 4);
		c.anchor = GridBagConstraints.WEST;
		for (int i = 0; i < fields.length; i++) {
			c.gridy = i;
			c.gridx = 0;
			c.weightx = 0;
			c.fill = GridBagConstraints.NONE;
			form.add(new JLabel((String) fields[i][0]), c);
			c.gridx = 1;
			c.weightx = 1;
			c.fill = GridBagConstraints.HORIZONTAL;
			form.add((Component) fields[i][1], c);
		}
		return form;
	}
}
