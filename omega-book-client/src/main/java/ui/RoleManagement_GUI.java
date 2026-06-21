package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingConstants;
import javax.swing.table.AbstractTableModel;
import javax.swing.table.DefaultTableModel;
import javax.swing.table.TableCellRenderer;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.staff.AccessAuditDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.AccessAuditAction;
import com.omegabook.common.enums.Permission;
import com.toedter.calendar.JDateChooser;

/**
 * Vai trò và quyền: ma trận vai trò × quyền (sửa trực tiếp khi có quyền "Quản lý vai trò") và nhật ký phân quyền.
 * Người chỉ có quyền "Phân công" được xem ma trận để biết vai trò nào gồm quyền gì.
 */
public final class RoleManagement_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int FIRST_ROLE_COLUMN = 2;
	private static final int AUDIT_PAGE_SIZE = 50;

	private final transient OmegaBookApi api = ClientContext.api();
	private final boolean editable = ClientContext.can(Permission.ROLE_MANAGE);

	// Vai trò
	private final DefaultTableModel roleModel = Ui.readOnlyModel("Mã", "Tên vai trò", "Mô tả", "Số phân công");
	private final JTable roleTable = Ui.table(roleModel);
	private final MatrixModel matrixModel = new MatrixModel();
	private final JTable matrixTable = new JTable(matrixModel);
	private final JLabel lbl_status = new JLabel();
	private final JButton btn_create = Ui.primaryButton("Thêm vai trò", "add.svg");
	private final JButton btn_rename = Ui.button("Sửa tên, mô tả", "update.svg");
	private final JButton btn_delete = Ui.button("Xoá vai trò", "close.svg");
	private final JButton btn_save = Ui.button("Lưu thay đổi quyền", "check.svg");
	private final JButton btn_discard = Ui.button("Huỷ thay đổi", "clear.svg");
	private final JButton btn_reload = Ui.button("Làm mới", "refresh.svg");

	// Nhật ký
	private final JTextField txt_auditEmployee = new JTextField(12);
	private final JComboBox<AccessAuditAction> cmb_auditAction = Ui.enumCombo(true, AccessAuditAction.values());
	private final JDateChooser date_auditFrom = Ui.dateChooser();
	private final JDateChooser date_auditTo = Ui.dateChooser();
	private final JButton btn_auditSearch = Ui.button("Lọc", "filter.svg");
	private final JButton btn_auditPrevious = Ui.button(null, "prev.svg");
	private final JButton btn_auditNext = Ui.button(null, "next.svg");
	private final JLabel lbl_auditPage = new JLabel("0/0");
	private final DefaultTableModel auditModel = Ui.readOnlyModel("Thời điểm", "Người thực hiện", "Hành động",
			"Nhân viên", "Vai trò", "Chi tiết");
	private final JTable auditTable = Ui.table(auditModel);
	private final JTextArea txt_auditDetail = new JTextArea(3, 40);

	private final transient BusyGuard guard = new BusyGuard(this, btn_create, btn_rename, btn_delete, btn_save,
			btn_discard, btn_reload, btn_auditSearch, btn_auditPrevious, btn_auditNext);

	private transient List<RoleDto> roles = List.of();
	private transient List<AccessAuditDto> audits = List.of();
	private int auditPage;
	private int auditTotalPages;

	public RoleManagement_GUI() {
		setLayout(new BorderLayout());
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		JTabbedPane tabs = new JTabbedPane();
		tabs.addTab("Vai trò và quyền", rolesTab());
		if (editable) {
			tabs.addTab("Nhật ký phân quyền", auditTab());
		}
		add(tabs, BorderLayout.CENTER);
		loadRoles();
		if (editable) {
			loadAudit(0);
		}
	}

	// ---------------------------------------------------------------- Ma trận vai trò × quyền

	private JPanel rolesTab() {
		Ui.columnWidths(roleTable, 80, 180, 520, 100);
		roleTable.getSelectionModel().addListSelectionListener(e -> updateActions());
		JScrollPane roleScroll = new JScrollPane(roleTable);
		roleScroll.setPreferredSize(new Dimension(800, 150));

		matrixTable.setRowHeight(26);
		matrixTable.getTableHeader().setReorderingAllowed(false);
		matrixTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
		matrixTable.setFillsViewportHeight(true);

		JPanel matrix = new JPanel(new BorderLayout(0, 4));
		String hint = editable
				? "Tích/bỏ tích để thêm/bớt quyền của vai trò rồi bấm \"Lưu thay đổi quyền\". Chỉ thêm được quyền mà bạn có ở mọi cửa hàng."
				: "Bạn chỉ được xem. Rê chuột lên tên quyền để xem phạm vi của quyền.";
		matrix.add(new JLabel(hint), BorderLayout.NORTH);
		matrix.add(new JScrollPane(matrixTable), BorderLayout.CENTER);
		List<Component> actions = new ArrayList<>();
		if (editable) {
			actions.addAll(List.of(btn_create, btn_rename, btn_delete, btn_save, btn_discard));
		}
		actions.add(btn_reload);
		JPanel footer = new JPanel(new BorderLayout());
		footer.add(lbl_status, BorderLayout.WEST);
		footer.add(Ui.row(actions.toArray(Component[]::new)), BorderLayout.EAST);
		matrix.add(footer, BorderLayout.SOUTH);

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.titled("Vai trò", roleScroll),
				Ui.titled("Quyền của từng vai trò", matrix));
		split.setResizeWeight(0.2);

		btn_create.addActionListener(e -> createRole());
		btn_rename.addActionListener(e -> renameRole());
		btn_delete.addActionListener(e -> deleteRole());
		btn_save.addActionListener(e -> saveMatrix());
		btn_discard.addActionListener(e -> matrixModel.setRoles(roles));
		btn_reload.addActionListener(e -> {
			if (confirmDiscard()) {
				loadRoles();
			}
		});

		JPanel panel = new JPanel(new BorderLayout());
		panel.add(split, BorderLayout.CENTER);
		return panel;
	}

	private void loadRoles() {
		guard.run(api::roles, this::showRoles, "Không tải được danh sách vai trò: ");
	}

	private void showRoles(List<RoleDto> loaded) {
		roles = loaded;
		roleModel.setRowCount(0);
		for (RoleDto role : roles) {
			roleModel.addRow(new Object[] { role.roleId(), role.name() + (role.admin() ? " (khoá)" : ""),
					Ui.text(role.description()), role.assignmentCount() });
		}
		matrixModel.setRoles(roles);
		updateActions();
	}

	private void configureMatrixColumns() {
		AccessViews.styleMatrix(matrixTable, FIRST_ROLE_COLUMN);
		TableCellRenderer checkbox = new CheckRenderer();
		for (int i = FIRST_ROLE_COLUMN; i < matrixTable.getColumnCount(); i++) {
			matrixTable.getColumnModel().getColumn(i).setCellRenderer(checkbox);
			matrixTable.getColumnModel().getColumn(i).setPreferredWidth(120);
		}
		Ui.columnWidths(matrixTable, 280, 140);
	}

	private RoleDto selectedRole() {
		int row = roleTable.getSelectedRow();
		return row < 0 ? null : roles.get(roleTable.convertRowIndexToModel(row));
	}

	private void updateActions() {
		RoleDto role = selectedRole();
		boolean dirty = matrixModel.isDirty();
		btn_rename.setEnabled(role != null && !role.admin() && !dirty);
		btn_delete.setEnabled(role != null && !role.admin() && !dirty);
		btn_create.setEnabled(!dirty);
		btn_save.setEnabled(dirty);
		btn_discard.setEnabled(dirty);
		lbl_status.setText(dirty ? "Có " + matrixModel.dirtyRoles().size() + " vai trò thay đổi chưa lưu" : "");
	}

	private boolean confirmDiscard() {
		return !matrixModel.isDirty() || FormDialog.confirm(this, "Chưa lưu", "Bỏ các thay đổi quyền chưa lưu?");
	}

	private void saveMatrix() {
		List<RoleDto> changed = new ArrayList<>();
		for (RoleDto role : roles) {
			if (matrixModel.dirtyRoles().contains(role.roleId())) {
				changed.add(role);
			}
		}
		Map<String, Set<Permission>> permissions = new HashMap<>();
		changed.forEach(role -> permissions.put(role.roleId(), matrixModel.permissionsOf(role.roleId())));
		guard.run(() -> {
			List<String> saved = new ArrayList<>();
			for (RoleDto role : changed) {
				try {
					api.updateRole(role.roleId(),
							new RoleRequest(role.name(), role.description(), permissions.get(role.roleId())));
					saved.add(role.name());
				} catch (RuntimeException e) {
					throw new IllegalStateException("Vai trò \"" + role.name() + "\": " + Toasts.message(e)
							+ (saved.isEmpty() ? "" : " (đã lưu: " + String.join(", ", saved) + ")"), e);
				}
			}
			return api.roles();
		}, loaded -> {
			showRoles(loaded);
			Toasts.success("Đã lưu quyền của " + changed.size() + " vai trò");
		}, error -> {
			FormDialog.error(this, Toasts.message(error));
			loadRoles();
		});
	}

	private void createRole() {
		JTextField txt_name = new JTextField(28);
		JTextField txt_description = new JTextField(28);
		JComboBox<Choice<RoleDto>> cmb_copy = new JComboBox<>();
		cmb_copy.addItem(Choice.all("(không, bắt đầu trống)"));
		for (RoleDto role : roles) {
			if (!role.admin()) {
				cmb_copy.addItem(new Choice<>(role.name(), role));
			}
		}
		JPanel form = EmployeeAccessDialog.form(new Object[][] { { "Tên vai trò:", txt_name },
				{ "Mô tả:", txt_description }, { "Sao chép quyền từ:", cmb_copy } });
		RoleDto created = FormDialog.show(this, "Thêm vai trò", form, "Thêm", () -> {
			String name = txt_name.getText().trim();
			if (name.isEmpty()) {
				return FormDialog.invalid(txt_name, "Tên vai trò không được để trống");
			}
			RoleDto copy = Choice.selected(cmb_copy);
			RoleRequest request = new RoleRequest(name, blankToNull(txt_description.getText()),
					copy == null ? Set.of() : copy.permissions());
			return () -> api.createRole(request);
		});
		if (created != null) {
			Toasts.success("Đã thêm vai trò " + created.name() + ". Tích các quyền cho vai trò rồi bấm lưu.");
			loadRoles();
		}
	}

	private void renameRole() {
		RoleDto role = selectedRole();
		if (role == null) {
			return;
		}
		JTextField txt_name = new JTextField(role.name(), 28);
		JTextField txt_description = new JTextField(Ui.text(role.description()), 28);
		JPanel form = EmployeeAccessDialog.form(new Object[][] { { "Tên vai trò:", txt_name },
				{ "Mô tả:", txt_description } });
		RoleDto saved = FormDialog.show(this, "Sửa vai trò " + role.roleId(), form, "Lưu", () -> {
			String name = txt_name.getText().trim();
			if (name.isEmpty()) {
				return FormDialog.invalid(txt_name, "Tên vai trò không được để trống");
			}
			RoleRequest request = new RoleRequest(name, blankToNull(txt_description.getText()), role.permissions());
			return () -> api.updateRole(role.roleId(), request);
		});
		if (saved != null) {
			Toasts.success("Đã lưu vai trò " + saved.name());
			loadRoles();
		}
	}

	private void deleteRole() {
		RoleDto role = selectedRole();
		if (role == null) {
			return;
		}
		if (role.assignmentCount() > 0) {
			FormDialog.error(this, "Vai trò \"" + role.name() + "\" đang có " + role.assignmentCount()
					+ " phân công. Hãy gỡ vai trò khỏi các nhân viên trước khi xoá.");
			return;
		}
		if (!FormDialog.confirm(this, "Xoá vai trò", "Xoá vai trò \"" + role.name() + "\"?")) {
			return;
		}
		guard.run(() -> {
			api.deleteRole(role.roleId());
			return api.roles();
		}, loaded -> {
			showRoles(loaded);
			Toasts.success("Đã xoá vai trò " + role.name());
		}, "Không xoá được vai trò: ");
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	/** Ma trận quyền: dòng là quyền (có dòng tiêu đề nhóm), cột là vai trò. */
	private final class MatrixModel extends AbstractTableModel {

		private static final long serialVersionUID = 1L;
		private final List<AccessViews.PermissionRow> rows = AccessViews.permissionRows();
		private transient List<RoleDto> columns = List.of();
		private final transient Map<String, EnumSet<Permission>> working = new HashMap<>();
		private final Set<String> dirty = new LinkedHashSet<>();

		void setRoles(List<RoleDto> roles) {
			columns = roles;
			working.clear();
			dirty.clear();
			for (RoleDto role : roles) {
				EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
				permissions.addAll(role.permissions());
				working.put(role.roleId(), permissions);
			}
			fireTableStructureChanged();
			configureMatrixColumns();
			updateActions();
		}

		boolean isDirty() {
			return !dirty.isEmpty();
		}

		Set<String> dirtyRoles() {
			return dirty;
		}

		Set<Permission> permissionsOf(String roleId) {
			return EnumSet.copyOf(working.get(roleId));
		}

		@Override
		public int getRowCount() {
			return rows.size();
		}

		@Override
		public int getColumnCount() {
			return FIRST_ROLE_COLUMN + columns.size();
		}

		@Override
		public String getColumnName(int column) {
			if (column == 0) {
				return "Quyền";
			}
			if (column == 1) {
				return "Phạm vi";
			}
			RoleDto role = columns.get(column - FIRST_ROLE_COLUMN);
			return role.name() + (dirty.contains(role.roleId()) ? " *" : "");
		}

		@Override
		public Class<?> getColumnClass(int column) {
			return column < FIRST_ROLE_COLUMN ? String.class : Boolean.class;
		}

		@Override
		public Object getValueAt(int rowIndex, int column) {
			AccessViews.PermissionRow row = rows.get(rowIndex);
			if (row.header()) {
				return column == 0 ? row.group().displayName() : null;
			}
			if (column == 0) {
				return "    " + row.permission().displayName();
			}
			if (column == 1) {
				return row.permission().scope().displayName();
			}
			RoleDto role = columns.get(column - FIRST_ROLE_COLUMN);
			return working.get(role.roleId()).contains(row.permission());
		}

		@Override
		public boolean isCellEditable(int rowIndex, int column) {
			return editable && column >= FIRST_ROLE_COLUMN && !rows.get(rowIndex).header()
					&& !columns.get(column - FIRST_ROLE_COLUMN).admin();
		}

		@Override
		public void setValueAt(Object value, int rowIndex, int column) {
			if (!isCellEditable(rowIndex, column)) {
				return;
			}
			RoleDto role = columns.get(column - FIRST_ROLE_COLUMN);
			Set<Permission> permissions = working.get(role.roleId());
			if (Boolean.TRUE.equals(value)) {
				permissions.add(rows.get(rowIndex).permission());
			} else {
				permissions.remove(rows.get(rowIndex).permission());
			}
			if (permissions.equals(role.permissions())) {
				dirty.remove(role.roleId());
			} else {
				dirty.add(role.roleId());
			}
			fireTableCellUpdated(rowIndex, column);
			matrixTable.getTableHeader().getColumnModel().getColumn(column).setHeaderValue(getColumnName(column));
			matrixTable.getTableHeader().repaint();
			updateActions();
		}
	}

	/** Ô đánh dấu; để trống ở dòng tiêu đề nhóm, mờ ở cột không sửa được. */
	private final class CheckRenderer implements TableCellRenderer {

		private final JCheckBox box = new JCheckBox();
		private final JLabel blank = new JLabel();

		CheckRenderer() {
			box.setHorizontalAlignment(SwingConstants.CENTER);
			box.setBorderPainted(false);
			blank.setOpaque(true);
		}

		@Override
		public Component getTableCellRendererComponent(JTable table, Object value, boolean isSelected,
				boolean hasFocus, int row, int column) {
			if (value == null) {
				blank.setBackground(table.getBackground());
				return blank;
			}
			box.setSelected(Boolean.TRUE.equals(value));
			box.setEnabled(table.isCellEditable(row, column));
			box.setOpaque(true);
			box.setBackground(isSelected ? table.getSelectionBackground() : table.getBackground());
			return box;
		}
	}

	// ---------------------------------------------------------------- Nhật ký phân quyền

	private JPanel auditTab() {
		txt_auditEmployee.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã nhân viên");
		JPanel filters = Ui.row(new JLabel("Nhân viên:"), txt_auditEmployee, new JLabel("Hành động:"),
				cmb_auditAction, new JLabel("Từ ngày:"), date_auditFrom, new JLabel("Đến ngày:"), date_auditTo,
				btn_auditSearch);
		Ui.columnWidths(auditTable, 130, 170, 170, 170, 140, 520);
		auditTable.getSelectionModel().addListSelectionListener(e -> {
			int row = auditTable.getSelectedRow();
			txt_auditDetail.setText(row < 0 ? "" : audits.get(auditTable.convertRowIndexToModel(row)).detail());
		});
		txt_auditDetail.setEditable(false);
		txt_auditDetail.setLineWrap(true);
		txt_auditDetail.setWrapStyleWord(true);

		JPanel list = new JPanel(new BorderLayout(0, 4));
		list.add(new JScrollPane(auditTable), BorderLayout.CENTER);
		JPanel south = new JPanel(new BorderLayout(0, 4));
		south.add(Ui.row(btn_auditPrevious, lbl_auditPage, btn_auditNext), BorderLayout.NORTH);
		south.add(Ui.titled("Chi tiết", new JScrollPane(txt_auditDetail)), BorderLayout.CENTER);
		list.add(south, BorderLayout.SOUTH);

		txt_auditEmployee.addActionListener(e -> loadAudit(0));
		btn_auditSearch.addActionListener(e -> loadAudit(0));
		btn_auditPrevious.addActionListener(e -> loadAudit(auditPage - 1));
		btn_auditNext.addActionListener(e -> loadAudit(auditPage + 1));

		JPanel panel = new JPanel(new BorderLayout(0, 6));
		panel.add(Ui.titled("Lọc", filters), BorderLayout.NORTH);
		panel.add(list, BorderLayout.CENTER);
		return panel;
	}

	private void loadAudit(int page) {
		String employeeId = blankToNull(txt_auditEmployee.getText());
		AccessAuditAction action = Ui.selected(cmb_auditAction);
		var from = Ui.localDate(date_auditFrom);
		var to = Ui.localDate(date_auditTo);
		guard.run(() -> api.accessAudit(employeeId, null, action, from, to, Math.max(page, 0), AUDIT_PAGE_SIZE),
				this::showAudit, "Không tải được nhật ký phân quyền: ");
	}

	private void showAudit(PageResponse<AccessAuditDto> result) {
		audits = result.content();
		auditPage = result.page();
		auditTotalPages = result.totalPages();
		auditModel.setRowCount(0);
		for (AccessAuditDto audit : audits) {
			auditModel.addRow(new Object[] { Ui.format(audit.at()),
					audit.actorId() == null ? "(hệ thống)" : Ui.text(audit.actorName()) + " (" + audit.actorId() + ")",
					Ui.label(audit.action()),
					audit.employeeId() == null ? "" : Ui.text(audit.employeeName()) + " (" + audit.employeeId() + ")",
					Ui.text(audit.roleName()), audit.detail() });
		}
		txt_auditDetail.setText("");
		lbl_auditPage.setText(auditTotalPages == 0 ? "0/0" : (auditPage + 1) + "/" + auditTotalPages);
		btn_auditPrevious.setEnabled(auditPage > 0);
		btn_auditNext.setEnabled(auditPage + 1 < auditTotalPages);
	}
}
