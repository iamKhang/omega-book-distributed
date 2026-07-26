package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.List;
import java.util.Locale;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;

/**
 * Quầy thu ngân của cửa hàng (thêm, đổi tên, ngừng dùng) và cài đặt quỹ: tiền lẻ để lại đầu ca, ngưỡng chênh lệch
 * cần quản lý xác nhận.
 */
public final class Register_GUI extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient OmegaBookApi api = ClientContext.api();
	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final DefaultTableModel model = Ui.readOnlyModel("Mã quầy", "Tên quầy", "Đang dùng", "Ca đang mở",
			"Người mở ca", "Mở lúc");
	private final JTable table = Ui.table(model);
	private final JButton btn_add = Ui.primaryButton("Thêm quầy", "add.svg");
	private final JButton btn_edit = Ui.button("Sửa quầy", "update.svg");
	private final JTextField txt_openingFloat = new JTextField(14);
	private final JTextField txt_tolerance = new JTextField(14);
	private final JButton btn_saveSettings = Ui.primaryButton("Lưu cài đặt", "check.svg");
	private final transient BusyGuard guard;
	private transient List<RegisterDto> registers = List.of();

	public Register_GUI() {
		super(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		add(Ui.titled("Cửa hàng", Ui.row(new JLabel("Cửa hàng:"), cmb_store, btn_refresh)), BorderLayout.NORTH);

		Ui.columnWidths(table, 130, 220, 90, 150, 200, 140);
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(table), BorderLayout.CENTER);
		list.add(Ui.row(btn_add, btn_edit), BorderLayout.SOUTH);
		add(Ui.titled("Quầy thu ngân", list), BorderLayout.CENTER);

		JPanel settings = new JPanel(new GridLayout(2, 2, 8, 4));
		settings.add(new JLabel("Tiền lẻ để lại đầu ca (mặc định khi kết ca):"));
		settings.add(txt_openingFloat);
		settings.add(new JLabel("Ngưỡng chênh lệch cần quản lý xác nhận:"));
		settings.add(txt_tolerance);
		JPanel settingsPanel = new JPanel(new BorderLayout());
		settingsPanel.add(settings, BorderLayout.WEST);
		settingsPanel.add(Ui.row(btn_saveSettings), BorderLayout.SOUTH);
		add(Ui.titled("Cài đặt quỹ tiền mặt", settingsPanel), BorderLayout.SOUTH);

		btn_refresh.addActionListener(e -> load());
		btn_add.addActionListener(e -> edit(null));
		btn_edit.addActionListener(e -> {
			int row = table.getSelectedRow();
			if (row < 0) {
				Toasts.warning("Vui lòng chọn quầy cần sửa");
				return;
			}
			edit(registers.get(table.convertRowIndexToModel(row)));
		});
		btn_saveSettings.addActionListener(e -> saveSettings());
		guard = new BusyGuard(this, btn_refresh, btn_add, btn_edit, btn_saveSettings, cmb_store);
		updateButtons();
		loadStores();
	}

	private String storeId() {
		return Choice.selected(cmb_store);
	}

	private boolean canManage() {
		return storeId() != null && ClientContext.canAt(Permission.CASH_MANAGE, storeId());
	}

	private void updateButtons() {
		boolean manage = canManage();
		btn_add.setEnabled(manage);
		btn_edit.setEnabled(manage);
		btn_saveSettings.setEnabled(manage);
		txt_openingFloat.setEditable(manage);
		txt_tolerance.setEditable(manage);
	}

	private void loadStores() {
		Background.run(api::stores, stores -> {
			for (StoreDto store : stores) {
				if (ClientContext.canAt(Permission.CASH_VIEW, store.storeId())
						|| ClientContext.canAt(Permission.CASH_MANAGE, store.storeId())) {
					cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
				}
			}
			Choice.select(cmb_store, ClientContext.homeStoreId());
			// Gắn sau khi thêm xong cửa hàng: thêm mục đầu tiên cũng phát sự kiện chọn
			cmb_store.addActionListener(e -> load());
			load();
		}, error -> Toasts.error("Không tải được danh sách cửa hàng: ", error));
	}

	private record Data(List<RegisterDto> registers, CashSettingsDto settings) {
	}

	private void load() {
		String storeId = storeId();
		updateButtons();
		if (storeId == null) {
			return;
		}
		guard.run(() -> new Data(api.registers(storeId), api.cashSettings(storeId)), data -> {
			if (!storeId.equals(storeId())) {
				return;
			}
			registers = data.registers();
			model.setRowCount(0);
			for (RegisterDto register : registers) {
				model.addRow(new Object[] { register.registerId(), register.name(), register.active() ? "Có" : "Ngừng dùng",
						Ui.text(register.openSessionId()), Ui.text(register.openedByName()),
						Ui.format(register.openedAt()) });
			}
			txt_openingFloat.setText(plain(data.settings().openingFloat()));
			txt_tolerance.setText(plain(data.settings().varianceTolerance()));
			updateButtons();
		}, "Không tải được quầy thu ngân: ");
	}

	private static String plain(double value) {
		return String.format(Locale.of("vi", "VN"), "%,d", Math.round(value));
	}

	private void edit(RegisterDto register) {
		String storeId = storeId();
		if (storeId == null) {
			return;
		}
		JTextField txt_name = new JTextField(register == null ? "" : register.name(), 24);
		JCheckBox chk_active = new JCheckBox("Đang dùng", register == null || register.active());
		JPanel content = new JPanel(new GridLayout(0, 1, 0, 4));
		content.add(Ui.row(new JLabel("Tên quầy:"), txt_name));
		if (register != null) {
			content.add(Ui.row(chk_active));
		}
		RegisterDto saved = FormDialog.show(this, register == null ? "Thêm quầy thu ngân" : "Sửa " + register.name(),
				content, "Lưu", () -> {
					if (txt_name.getText().isBlank()) {
						return FormDialog.invalid(txt_name, "Vui lòng nhập tên quầy");
					}
					RegisterRequest request = new RegisterRequest(storeId, txt_name.getText().trim(),
							chk_active.isSelected());
					return register == null ? () -> api.createRegister(request)
							: () -> api.updateRegister(register.registerId(), request);
				});
		if (saved != null) {
			Toasts.success("Đã lưu " + saved.name() + " (" + saved.registerId() + ")");
			load();
		}
	}

	private void saveSettings() {
		String storeId = storeId();
		Double openingFloat = Ui.amount(txt_openingFloat);
		Double tolerance = Ui.amount(txt_tolerance);
		if (storeId == null) {
			return;
		}
		if (openingFloat == null || openingFloat < 0) {
			Toasts.warning("Tiền lẻ đầu ca không hợp lệ");
			txt_openingFloat.requestFocusInWindow();
			return;
		}
		if (tolerance == null || tolerance < 0) {
			Toasts.warning("Ngưỡng chênh lệch không hợp lệ");
			txt_tolerance.requestFocusInWindow();
			return;
		}
		guard.run(() -> api.updateCashSettings(storeId, new CashSettingsRequest(openingFloat, tolerance)), saved -> {
			Toasts.success("Đã lưu cài đặt quỹ của " + saved.storeName());
			txt_openingFloat.setText(plain(saved.openingFloat()));
			txt_tolerance.setText(plain(saved.varianceTolerance()));
			updateButtons();
		}, "Không lưu được cài đặt quỹ: ");
	}
}
