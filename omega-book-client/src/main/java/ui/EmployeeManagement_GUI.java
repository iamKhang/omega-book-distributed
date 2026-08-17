package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.regex.Pattern;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.ExcelTable;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.EmployeeCreatedDto;
import com.omegabook.common.dto.staff.EmployeeDetailDto;
import com.omegabook.common.dto.staff.EmployeeRequest;
import com.omegabook.common.dto.staff.EmployeeSummaryDto;
import com.omegabook.common.enums.Permission;
import com.toedter.calendar.JDateChooser;

/**
 * Quản lí nhân viên qua REST: tra cứu, hồ sơ, thêm/sửa, cho thôi việc, đặt lại mật khẩu và phân quyền. Nút nào
 * hiện ra tuỳ quyền của người dùng; server luôn kiểm tra lại (docs/phan-quyen.md).
 */
public final class EmployeeManagement_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int PAGE_SIZE = 50;
	private static final Pattern PHONE = Pattern.compile("^0\\d{9}$");
	private static final Pattern CITIZEN_ID = Pattern.compile("^\\d{12}$");

	private final transient OmegaBookApi api = ClientContext.api();
	private final JTextField txt_search = new JTextField(18);
	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JComboBox<Choice<Boolean>> cmb_status = new JComboBox<>();
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JButton btn_create = Ui.primaryButton("Thêm nhân viên", "add.svg");
	private final JButton btn_edit = Ui.button("Sửa hồ sơ", "update.svg");
	private final JButton btn_access = Ui.button("Phân quyền", "check.svg");
	private final JButton btn_reset = Ui.button("Đặt lại mật khẩu", "reload.svg");
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");
	private final DefaultTableModel model = Ui.readOnlyModel("Mã NV", "Họ tên", "Chức danh", "SĐT", "Cửa hàng",
			"Trạng thái", "Vai trò");
	private final JTable table = Ui.table(model);
	private final DefaultTableModel detailModel = Ui.readOnlyModel("Thông tin", "Giá trị");
	private final JTable detailTable = Ui.table(detailModel);
	private final transient BusyGuard guard = new BusyGuard(this, btn_search, btn_refresh, btn_previous, btn_next,
			btn_create, btn_edit, btn_access, btn_reset, btn_excel);

	private transient List<EmployeeSummaryDto> employees = List.of();
	private transient List<StoreDto> stores = List.of();
	private transient EmployeeDetailDto detail;
	private String search;
	private String storeId;
	private Boolean active = Boolean.TRUE;
	private int page;
	private int totalPages;

	public EmployeeManagement_GUI() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã, họ tên hoặc SĐT");
		cmb_status.addItem(new Choice<>("Đang làm việc", Boolean.TRUE));
		cmb_status.addItem(new Choice<>("Đã nghỉ việc", Boolean.FALSE));
		cmb_status.addItem(Choice.all("Tất cả"));
		cmb_store.addItem(Choice.all("Tất cả cửa hàng"));
		List<Component> filters = new ArrayList<>(List.of(new JLabel("Tìm:"), txt_search));
		if (ClientContext.storesWith(Permission.EMPLOYEE_VIEW).size() > 1) {
			filters.addAll(List.of(new JLabel("Cửa hàng:"), cmb_store));
		}
		filters.addAll(List.of(new JLabel("Trạng thái:"), cmb_status, btn_search, btn_refresh));
		add(Ui.titled("Lọc", Ui.row(filters.toArray(Component[]::new))), BorderLayout.NORTH);

		Ui.columnWidths(table, 120, 180, 130, 100, 170, 90, 320);
		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		List<Component> actions = new ArrayList<>();
		boolean manage = ClientContext.canAnywhere(Permission.EMPLOYEE_MANAGE);
		if (manage) {
			actions.add(btn_create);
			actions.add(btn_edit);
		}
		actions.add(btn_access);
		if (manage) {
			actions.add(btn_reset);
		}
		actions.add(btn_excel);
		paging.add(Ui.row(actions.toArray(Component[]::new)), BorderLayout.EAST);
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(table), BorderLayout.CENTER);
		list.add(paging, BorderLayout.SOUTH);

		Ui.columnWidths(detailTable, 110, 260);
		JSplitPane split = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, Ui.titled("Danh sách nhân viên", list),
				Ui.titled("Hồ sơ", new JScrollPane(detailTable)));
		split.setResizeWeight(0.72);
		add(split, BorderLayout.CENTER);

		txt_search.addActionListener(e -> search());
		btn_search.addActionListener(e -> search());
		btn_refresh.addActionListener(e -> {
			txt_search.setText("");
			cmb_store.setSelectedIndex(0);
			cmb_status.setSelectedIndex(0);
			search();
		});
		btn_previous.addActionListener(e -> load(page - 1, null));
		btn_next.addActionListener(e -> load(page + 1, null));
		table.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				showSelected();
			}
		});
		btn_create.addActionListener(e -> create());
		btn_edit.addActionListener(e -> edit());
		btn_access.addActionListener(e -> openAccess());
		btn_reset.addActionListener(e -> resetPassword());
		btn_excel.addActionListener(e -> exportExcel());

		updateActions();
		loadStores();
		load(0, null);
	}

	private void loadStores() {
		Background.run(api::stores, result -> {
			stores = result;
			for (StoreDto store : result) {
				if (ClientContext.canAt(Permission.EMPLOYEE_VIEW, store.storeId())) {
					cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
				}
			}
		}, error -> Toasts.error("Không tải được danh sách cửa hàng: ", error));
	}

	private void search() {
		String text = txt_search.getText().trim();
		search = text.isEmpty() ? null : text;
		storeId = Choice.selected(cmb_store);
		active = Choice.selected(cmb_status);
		load(0, null);
	}

	/** @param selectId mã nhân viên cần chọn lại sau khi tải ({@code null}: không chọn) */
	private void load(int targetPage, String selectId) {
		String q = search;
		String store = storeId;
		Boolean status = active;
		guard.run(() -> api.employees(q, store, status, Math.max(targetPage, 0), PAGE_SIZE), result -> {
			show(result);
			if (selectId != null) {
				for (int i = 0; i < employees.size(); i++) {
					if (employees.get(i).employeeId().equals(selectId)) {
						Ui.select(table, i);
					}
				}
			}
		}, "Không tải được danh sách nhân viên: ");
	}

	private void show(PageResponse<EmployeeSummaryDto> result) {
		employees = result.content();
		page = result.page();
		totalPages = result.totalPages();
		model.setRowCount(0);
		for (EmployeeSummaryDto e : employees) {
			model.addRow(new Object[] { e.employeeId(), e.name(), Ui.text(e.title()), e.phoneNumber(),
					Ui.text(e.storeName()), e.active() ? "Đang làm" : "Đã nghỉ",
					e.roles().isEmpty() ? "(chưa phân công)" : String.join(", ", e.roles()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		detail = null;
		showDetail(null);
		updateActions();
	}

	private EmployeeSummaryDto selected() {
		int row = table.getSelectedRow();
		return row < 0 ? null : employees.get(table.convertRowIndexToModel(row));
	}

	private void showSelected() {
		EmployeeSummaryDto summary = selected();
		detail = null;
		showDetail(null);
		updateActions();
		if (summary == null) {
			return;
		}
		String id = summary.employeeId();
		Background.run(() -> api.employee(id), loaded -> {
			EmployeeSummaryDto current = selected();
			if (current != null && current.employeeId().equals(loaded.employeeId())) {
				detail = loaded;
				showDetail(loaded);
				updateActions();
			}
		}, error -> Toasts.error("Không tải được hồ sơ nhân viên: ", error));
	}

	private void showDetail(EmployeeDetailDto e) {
		detailModel.setRowCount(0);
		if (e == null) {
			return;
		}
		EmployeeSummaryDto summary = selected();
		Object[][] rows = { { "Mã nhân viên", e.employeeId() }, { "Họ tên", e.name() },
				{ "Chức danh", Ui.text(e.title()) }, { "Giới tính", e.male() ? "Nam" : "Nữ" },
				{ "Ngày sinh", Ui.format(e.dateOfBirth()) }, { "Số điện thoại", e.phoneNumber() },
				{ "Số CCCD", Ui.text(e.citizenId()) }, { "Địa chỉ", Ui.text(e.address()) },
				{ "Cửa hàng gốc", Ui.text(e.storeName()) }, { "Trạng thái", e.active() ? "Đang làm việc" : "Đã nghỉ việc" } };
		for (Object[] row : rows) {
			detailModel.addRow(row);
		}
		if (summary != null) {
			if (summary.roles().isEmpty()) {
				detailModel.addRow(new Object[] { "Vai trò", "(chưa phân công)" });
			}
			for (int i = 0; i < summary.roles().size(); i++) {
				detailModel.addRow(new Object[] { i == 0 ? "Vai trò" : "", summary.roles().get(i) });
			}
		}
	}

	private void updateActions() {
		EmployeeSummaryDto summary = selected();
		boolean self = summary != null && ClientContext.employee() != null
				&& summary.employeeId().equals(ClientContext.employee().employeeId());
		boolean manageHere = summary != null && ClientContext.canAt(Permission.EMPLOYEE_MANAGE, summary.storeId());
		btn_edit.setEnabled(manageHere && detail != null);
		btn_reset.setEnabled(manageHere && !self);
		btn_access.setEnabled(summary != null);
	}

	// ---------------------------------------------------------------- Thêm, sửa

	private void create() {
		EmployeeDetailDto created = openForm(null);
		if (created != null) {
			load(0, created.employeeId());
		}
	}

	private void edit() {
		if (detail == null) {
			return;
		}
		EmployeeDetailDto saved = openForm(detail);
		if (saved != null) {
			Toasts.success("Đã lưu hồ sơ " + saved.name());
			load(page, saved.employeeId());
		}
	}

	/** Form hồ sơ; {@code existing == null} là thêm mới. Trả về hồ sơ đã lưu, {@code null} nếu đóng. */
	private EmployeeDetailDto openForm(EmployeeDetailDto existing) {
		boolean self = existing != null && ClientContext.employee() != null
				&& existing.employeeId().equals(ClientContext.employee().employeeId());
		JTextField txt_name = new JTextField(28);
		JTextField txt_title = new JTextField(28);
		JComboBox<Choice<Boolean>> cmb_gender = new JComboBox<>();
		cmb_gender.addItem(new Choice<>("Nam", Boolean.TRUE));
		cmb_gender.addItem(new Choice<>("Nữ", Boolean.FALSE));
		JDateChooser date_birth = Ui.dateChooser();
		JTextField txt_phone = new JTextField(14);
		JTextField txt_citizenId = new JTextField(14);
		JTextField txt_address = new JTextField(28);
		JComboBox<Choice<String>> cmb_homeStore = new JComboBox<>();
		for (StoreDto store : stores) {
			boolean current = existing != null && store.storeId().equals(existing.storeId());
			if (current || ClientContext.canAt(Permission.EMPLOYEE_MANAGE, store.storeId())) {
				cmb_homeStore.addItem(new Choice<>(store.name(), store.storeId()));
			}
		}
		JCheckBox chk_active = new JCheckBox("Đang làm việc", true);
		txt_title.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Chỉ để hiển thị, quyền theo vai trò");

		if (existing != null) {
			txt_name.setText(existing.name());
			txt_title.setText(Ui.text(existing.title()));
			Choice.select(cmb_gender, existing.male());
			date_birth.setDate(existing.dateOfBirth() == null ? null
					: Date.from(existing.dateOfBirth().atStartOfDay(ZoneId.systemDefault()).toInstant()));
			txt_phone.setText(existing.phoneNumber());
			txt_citizenId.setText(Ui.text(existing.citizenId()));
			txt_address.setText(Ui.text(existing.address()));
			Choice.select(cmb_homeStore, existing.storeId());
			chk_active.setSelected(existing.active());
		} else {
			Choice.select(cmb_homeStore, ClientContext.homeStoreId());
		}
		if (self) {
			// Không tự đổi cửa hàng, không tự cho mình thôi việc (server cũng chặn).
			cmb_homeStore.setEnabled(false);
			chk_active.setEnabled(false);
		}
		if (cmb_homeStore.getItemCount() == 0) {
			Toasts.warning("Chưa tải xong danh sách cửa hàng, thử lại sau giây lát");
			return null;
		}

		List<Object[]> fields = new ArrayList<>(Arrays.asList(new Object[][] { { "Họ tên:", txt_name },
				{ "Chức danh:", txt_title }, { "Giới tính:", cmb_gender }, { "Ngày sinh:", date_birth },
				{ "Số điện thoại:", txt_phone }, { "Số CCCD:", txt_citizenId }, { "Địa chỉ:", txt_address },
				{ "Cửa hàng gốc:", cmb_homeStore } }));
		if (existing != null) {
			fields.add(new Object[] { "Trạng thái:", chk_active });
		}
		JPanel form = EmployeeAccessDialog.form(fields.toArray(Object[][]::new));
		form.setPreferredSize(new Dimension(520, form.getPreferredSize().height));

		String title = existing == null ? "Thêm nhân viên" : "Sửa hồ sơ " + existing.employeeId();
		if (existing == null) {
			EmployeeCreatedDto created = FormDialog.show(this, title, form, "Thêm", () -> {
				EmployeeRequest request = request(txt_name, txt_title, cmb_gender, date_birth, txt_phone,
						txt_citizenId, txt_address, cmb_homeStore, true);
				return request == null ? null : () -> api.createEmployee(request);
			});
			if (created == null) {
				return null;
			}
			showPassword(created.employee().employeeId(), created.employee().name(), created.temporaryPassword(),
					"Đã thêm nhân viên. Nhân viên chưa có vai trò nào: bấm \"Phân quyền\" để phân công.");
			return created.employee();
		}
		return FormDialog.show(this, title, form, "Lưu", () -> {
			if (existing.active() && !chk_active.isSelected() && !FormDialog.confirm(chk_active, "Cho thôi việc",
					"Cho " + existing.name() + " thôi việc? Phiên đăng nhập đang mở của nhân viên sẽ bị đóng.")) {
				return null;
			}
			EmployeeRequest request = request(txt_name, txt_title, cmb_gender, date_birth, txt_phone, txt_citizenId,
					txt_address, cmb_homeStore, chk_active.isSelected());
			return request == null ? null : () -> api.updateEmployee(existing.employeeId(), request);
		});
	}

	/** Đọc và kiểm tra form; {@code null} nếu sai (đã báo cho người dùng). */
	private static EmployeeRequest request(JTextField txt_name, JTextField txt_title, JComboBox<Choice<Boolean>> cmb_gender,
			JDateChooser date_birth, JTextField txt_phone, JTextField txt_citizenId, JTextField txt_address,
			JComboBox<Choice<String>> cmb_homeStore, boolean active) {
		String name = txt_name.getText().trim();
		if (name.isEmpty()) {
			return FormDialog.invalid(txt_name, "Họ tên không được để trống");
		}
		LocalDate dateOfBirth = Ui.localDate(date_birth);
		if (dateOfBirth == null) {
			return FormDialog.invalid(date_birth, "Vui lòng chọn ngày sinh");
		}
		if (dateOfBirth.isAfter(LocalDate.now().minusYears(15))) {
			return FormDialog.invalid(date_birth, "Nhân viên phải đủ 15 tuổi");
		}
		String phone = txt_phone.getText().trim();
		if (!PHONE.matcher(phone).matches()) {
			return FormDialog.invalid(txt_phone, "Số điện thoại gồm 10 chữ số, bắt đầu bằng 0");
		}
		String citizenId = txt_citizenId.getText().trim();
		if (!CITIZEN_ID.matcher(citizenId).matches()) {
			return FormDialog.invalid(txt_citizenId, "Số CCCD gồm 12 chữ số");
		}
		String title = txt_title.getText().trim();
		String address = txt_address.getText().trim();
		return new EmployeeRequest(name, title.isEmpty() ? null : title, Choice.selected(cmb_gender), dateOfBirth,
				phone, citizenId, address.isEmpty() ? null : address, Choice.selected(cmb_homeStore), active);
	}

	/** Mật khẩu tạm chỉ hiện một lần: cho phép chọn, sao chép. */
	private void showPassword(String employeeId, String name, String password, String message) {
		JTextField txt_password = new JTextField(password, 16);
		txt_password.setEditable(false);
		txt_password.putClientProperty(FlatClientProperties.STYLE, "font: bold +4");
		JPanel content = new JPanel(new BorderLayout(0, 8));
		content.add(new JLabel("<html>" + message + "<br>Mật khẩu tạm của <b>" + name + " (" + employeeId
				+ ")</b> chỉ hiện một lần. Hãy giao cho nhân viên và nhắc đổi mật khẩu sau khi đăng nhập.</html>"),
				BorderLayout.NORTH);
		content.add(Ui.row(new JLabel("Mật khẩu tạm:"), txt_password), BorderLayout.CENTER);
		content.setPreferredSize(new Dimension(460, 120));
		txt_password.selectAll();
		JOptionPane.showMessageDialog(this, content, "Mật khẩu tạm", JOptionPane.INFORMATION_MESSAGE);
	}

	private void resetPassword() {
		EmployeeSummaryDto summary = selected();
		if (summary == null || !FormDialog.confirm(this, "Đặt lại mật khẩu", "Đặt lại mật khẩu của " + summary.name()
				+ "? Mật khẩu cũ hết dùng được và phiên đăng nhập đang mở của nhân viên sẽ bị đóng.")) {
			return;
		}
		guard.run(() -> api.resetPassword(summary.employeeId()),
				reset -> showPassword(summary.employeeId(), summary.name(), reset.temporaryPassword(),
						"Đã đặt lại mật khẩu."),
				"Không đặt lại được mật khẩu: ");
	}

	// ---------------------------------------------------------------- Phân quyền, Excel

	private void openAccess() {
		EmployeeSummaryDto summary = selected();
		if (summary == null) {
			return;
		}
		guard.run(() -> EmployeeAccessDialog.Data.load(api, summary.employeeId()), data -> {
			EmployeeAccessDialog.show(this, data);
			load(page, summary.employeeId());
		}, "Không tải được phân quyền: ");
	}

	private void exportExcel() {
		Path file = ExcelChooser.chooseSaveFile(this, "NhanVien.xlsx");
		if (file == null) {
			return;
		}
		String q = search;
		String store = storeId;
		Boolean status = active;
		guard.run(() -> {
			List<List<Object>> rows = new ArrayList<>();
			for (int p = 0; p < 1000; p++) {
				PageResponse<EmployeeSummaryDto> result = api.employees(q, store, status, p, 200);
				for (EmployeeSummaryDto e : result.content()) {
					rows.add(Arrays.asList(e.employeeId(), e.name(), Ui.text(e.title()), e.phoneNumber(),
							Ui.text(e.storeName()), e.active() ? "Đang làm" : "Đã nghỉ", String.join(", ", e.roles())));
				}
				if (!result.hasNext() || result.content().isEmpty()) {
					break;
				}
			}
			new ExcelTable("Danh sách nhân viên",
					List.of("Mã NV", "Họ tên", "Chức danh", "SĐT", "Cửa hàng", "Trạng thái", "Vai trò"), rows)
					.writeTo(file, LocalDateTime.now());
			return rows.size();
		}, count -> Toasts.success("Đã xuất " + count + " nhân viên ra " + file.getFileName()),
				"Không thể xuất file Excel: ");
	}
}
