package ui;

import java.awt.BorderLayout;
import java.awt.FlowLayout;
import java.util.List;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.enums.Permission;

/**
 * Thanh ca thu ngân ở đầu màn hình Bán hàng: quầy của máy này, ca đang mở và các nút Mở ca, Nộp tiền, Kết ca, Đổi
 * quầy. Quầy nhớ trên máy theo cửa hàng ({@link RegisterPreference}).
 */
final class CashSessionBar extends JPanel {

	private static final long serialVersionUID = 1L;

	private final JLabel lbl_status = new JLabel("Đang tải quầy thu ngân...");
	private final JButton btn_open = Ui.button("Mở ca", "add.svg");
	private final JButton btn_drop = Ui.button("Nộp tiền", "update.svg");
	private final JButton btn_close = Ui.button("Kết ca", "lock.svg");
	private final JButton btn_register = Ui.button("Đổi quầy", null);
	private final JButton btn_refresh = Ui.button(null, "refresh.svg");
	private final transient BusyGuard guard;

	/** Quầy của cửa hàng gốc (kể cả quầy ngừng dùng), tải lại mỗi lần làm mới. */
	private transient List<RegisterDto> registers = List.of();
	private boolean loaded;

	CashSessionBar() {
		super(new BorderLayout(8, 0));
		setBorder(BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(0, 0, 1, 0,
				javax.swing.UIManager.getColor("Component.borderColor")), BorderFactory.createEmptyBorder(2, 8, 2, 4)));
		lbl_status.putClientProperty(FlatClientProperties.STYLE, "font: bold");
		btn_refresh.setToolTipText("Tải lại trạng thái ca");
		JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 2));
		buttons.add(btn_open);
		buttons.add(btn_drop);
		buttons.add(btn_close);
		buttons.add(btn_register);
		buttons.add(btn_refresh);
		add(lbl_status, BorderLayout.CENTER);
		add(buttons, BorderLayout.EAST);
		for (JButton button : new JButton[] { btn_open, btn_drop, btn_close, btn_register, btn_refresh }) {
			button.setFocusable(false);
		}

		btn_open.addActionListener(e -> openSession());
		btn_drop.addActionListener(e -> drop());
		btn_close.addActionListener(e -> close());
		btn_register.addActionListener(e -> chooseRegister(null));
		btn_refresh.addActionListener(e -> refresh());
		guard = new BusyGuard(this, btn_open, btn_drop, btn_close, btn_register, btn_refresh);
		render();
	}

	/** Tải lại quầy và ca đang mở. */
	void refresh() {
		refresh(null);
	}

	private void refresh(Runnable then) {
		guard.run(() -> ClientContext.api().registers(null), list -> {
			registers = list;
			loaded = true;
			render();
			if (then != null) {
				then.run();
			}
		}, "Không tải được quầy thu ngân: ");
	}

	/**
	 * Thanh toán bị từ chối vì quầy chưa mở ca: tải lại trạng thái rồi mở hộp thoại mở ca (hoặc chọn quầy nếu máy
	 * chưa chọn).
	 */
	void requireOpenSession() {
		refresh(() -> {
			RegisterDto register = current();
			if (register == null) {
				chooseRegister(this::openSession);
			} else if (register.openSessionId() != null) {
				Toasts.info(register.name() + " đã có ca đang mở, vui lòng thanh toán lại");
			} else {
				Toasts.warning(register.name() + " chưa mở ca. Vui lòng mở ca trước khi thanh toán");
				openSession();
			}
		});
	}

	/** Cửa hàng có nhiều quầy đang mở ca mà máy chưa chọn quầy. */
	void requireRegister() {
		refresh(() -> chooseRegister(null));
	}

	/** Quầy đang mở ca của máy này (để nhắc khi đăng xuất), {@code null} nếu không có. */
	RegisterDto openRegister() {
		RegisterDto register = current();
		return register != null && register.openSessionId() != null ? register : null;
	}

	// ---------------------------------------------------------------- trạng thái

	private List<RegisterDto> activeRegisters() {
		return registers.stream().filter(RegisterDto::active).toList();
	}

	/**
	 * Quầy của máy này. Máy chưa chọn quầy mà cửa hàng chỉ có một quầy đang dùng thì tự chọn quầy đó.
	 */
	private RegisterDto current() {
		String home = ClientContext.homeStoreId();
		String preferred = RegisterPreference.get(home);
		List<RegisterDto> active = activeRegisters();
		for (RegisterDto register : active) {
			if (register.registerId().equals(preferred)) {
				return register;
			}
		}
		if (active.size() == 1) {
			RegisterPreference.set(home, active.get(0).registerId());
			return active.get(0);
		}
		return null;
	}

	private boolean canManageCash() {
		return ClientContext.canAt(Permission.CASH_MANAGE, ClientContext.homeStoreId());
	}

	private void render() {
		RegisterDto register = loaded ? current() : null;
		boolean busy = guard != null && guard.isBusy();
		String color = null;
		if (!loaded) {
			lbl_status.setText("Đang tải quầy thu ngân...");
		} else if (activeRegisters().isEmpty()) {
			lbl_status.setText("Cửa hàng chưa có quầy thu ngân. Vui lòng liên hệ quản lý để thêm quầy.");
			color = "$Actions.Red";
		} else if (register == null) {
			lbl_status.setText("Máy này chưa chọn quầy thu ngân");
			color = "$Actions.Yellow";
		} else if (register.openSessionId() == null) {
			lbl_status.setText(register.name() + ": chưa mở ca");
			color = "$Actions.Yellow";
		} else {
			lbl_status.setText(register.name() + ": ca " + register.openSessionId() + " - " + register.openedByName()
					+ ", mở lúc " + Ui.format(register.openedAt()));
			color = "$Actions.Green";
		}
		lbl_status.putClientProperty(FlatClientProperties.STYLE,
				"font: bold" + (color == null ? "" : "; foreground: " + color));
		boolean open = register != null && register.openSessionId() != null;
		boolean mine = open && register.openedById().equals(ClientContext.employee().employeeId());
		btn_open.setEnabled(!busy && loaded && !open && !activeRegisters().isEmpty());
		btn_drop.setEnabled(!busy && open);
		btn_close.setEnabled(!busy && open && (mine || canManageCash()));
		btn_close.setToolTipText(open && !mine && !canManageCash()
				? "Chỉ người mở ca hoặc quản lý quỹ mới kết được ca này"
				: null);
		btn_register.setEnabled(!busy && activeRegisters().size() > 1);
		btn_register.setText(register == null && activeRegisters().size() > 1 ? "Chọn quầy" : "Đổi quầy");
		btn_refresh.setEnabled(!busy);
	}

	// ---------------------------------------------------------------- thao tác

	private void chooseRegister(Runnable then) {
		List<RegisterDto> active = activeRegisters();
		if (active.isEmpty()) {
			Toasts.warning("Cửa hàng chưa có quầy thu ngân đang dùng");
			return;
		}
		JComboBox<Choice<String>> combo = new JComboBox<>();
		for (RegisterDto register : active) {
			combo.addItem(new Choice<>(register.name() + " (" + register.registerId() + ")"
					+ (register.openSessionId() == null ? " - chưa mở ca" : " - " + register.openedByName() + " đang mở ca"),
					register.registerId()));
		}
		RegisterDto current = current();
		if (current != null) {
			Choice.select(combo, current.registerId());
		}
		int answer = JOptionPane.showConfirmDialog(this, Ui.row(new JLabel("Quầy của máy này:"), combo),
				"Chọn quầy thu ngân", JOptionPane.OK_CANCEL_OPTION, JOptionPane.QUESTION_MESSAGE);
		if (answer != JOptionPane.OK_OPTION) {
			return;
		}
		RegisterPreference.set(ClientContext.homeStoreId(), Choice.selected(combo));
		render();
		if (then != null) {
			then.run();
		}
	}

	private void openSession() {
		RegisterDto register = current();
		if (register == null) {
			chooseRegister(this::openSession);
			return;
		}
		if (register.openSessionId() != null) {
			Toasts.info(register.name() + " đã có ca đang mở");
			return;
		}
		CashDialogs.open(this, register);
		// Tải lại cả khi người dùng đóng hộp thoại: quầy có thể vừa được mở ca ở máy khác
		refresh();
	}

	private void drop() {
		RegisterDto register = openRegister();
		if (register == null) {
			return;
		}
		CashDialogs.drop(this, CashDialogs.SessionRef.of(register));
	}

	private void close() {
		RegisterDto register = openRegister();
		if (register == null) {
			return;
		}
		CashDialogs.close(this, CashDialogs.SessionRef.of(register), closed -> refresh());
	}
}
