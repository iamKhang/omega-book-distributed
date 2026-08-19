package com.omegabook.fx.screens.sales.cash;

import java.util.List;
import java.util.Optional;

import org.kordamp.ikonli.material2.Material2OutlinedAL;
import org.kordamp.ikonli.material2.Material2OutlinedMZ;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.session.RegisterPreference;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;

import atlantafx.base.theme.Styles;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Side;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ContextMenu;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.MenuItem;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Thanh ca thu ngân ở đầu màn hình Bán hàng: quầy của máy này, ca đang mở và các nút Mở ca, Nộp tiền, Kết ca, Đổi
 * quầy (thay {@code CashSessionBar} của bản Swing). Quầy nhớ trên máy theo cửa hàng ({@link RegisterPreference});
 * cửa hàng chỉ có một quầy đang dùng thì tự chọn quầy đó. Chỉ dùng trên luồng JavaFX.
 */
public final class CashBar extends HBox {

	private final StatusBadge status = new StatusBadge("Đang tải quầy…", Tone.NEUTRAL);
	private final Label detail = Ui.label("", "ob-cash-text");
	private final Button open = Ui.button("Mở ca", Material2OutlinedAL.LOCK_OPEN);
	private final Button drop = Ui.button("Nộp tiền", Material2OutlinedAL.ACCOUNT_BALANCE_WALLET);
	private final Button close = Ui.button("Kết ca", Icons.LOCK);
	private final Button register = Ui.button("Đổi quầy", Material2OutlinedMZ.SWAP_HORIZ);
	private final Button reload = Ui.iconButton(Icons.REFRESH, "Tải lại trạng thái ca");
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final Runnable onChanged;

	/** Quầy của cửa hàng gốc (kể cả quầy ngừng dùng), tải lại mỗi lần làm mới. */
	private List<RegisterDto> registers = List.of();
	private boolean loaded;

	/** @param onChanged chạy sau mỗi lần tải lại trạng thái (cập nhật nhãn ca trên thanh trên của ứng dụng) */
	public CashBar(Runnable onChanged) {
		this.onChanged = onChanged == null ? () -> {
		} : onChanged;
		setId("cash-bar");
		getStyleClass().add("ob-cash-bar");
		status.setId("cash-state");
		detail.setId("cash-detail");
		open.setId("cash-open");
		drop.setId("cash-drop");
		close.setId("cash-close");
		register.setId("cash-register");
		reload.setId("cash-refresh");
		open.getStyleClass().add(Styles.ACCENT);
		for (Button button : new Button[] { open, drop, close, register, reload }) {
			button.setFocusTraversable(false);
		}
		open.setTooltip(new Tooltip("Mở ca: đếm tiền trong két trước khi bán (F10)"));
		drop.setTooltip(new Tooltip("Nộp bớt tiền khỏi két, quản lý xác nhận (F10)"));
		close.setTooltip(new Tooltip("Kết ca: đếm mù, có người đồng kiểm (F10)"));
		VBox texts = new VBox(1, status, detail);
		getChildren().addAll(texts, open, drop, close, register, reload);
		open.setOnAction(e -> openSession());
		drop.setOnAction(e -> drop());
		close.setOnAction(e -> close());
		register.setOnAction(e -> chooseRegister(null));
		reload.setOnAction(e -> refresh());
		render();
	}

	/** Đang tải trạng thái quầy. */
	public BooleanProperty busyProperty() {
		return busy;
	}

	/** Tải lại quầy và ca đang mở. */
	public void refresh() {
		refresh(null);
	}

	private void refresh(Runnable then) {
		Tasks.call(() -> ClientContext.api().registers(null)).disable(open, drop, close, register, reload).busy(busy)
				.onSuccess(list -> {
					registers = list;
					loaded = true;
					render();
					onChanged.run();
					if (then != null) {
						then.run();
					}
				}).errorPrefix("Không tải được quầy thu ngân: ").onFinally(this::render).start();
	}

	/**
	 * Thanh toán bị từ chối vì quầy chưa mở ca: tải lại trạng thái rồi mở hộp thoại mở ca (hoặc chọn quầy nếu máy
	 * chưa chọn).
	 */
	public void requireOpenSession() {
		refresh(() -> {
			RegisterDto current = current();
			if (current == null) {
				chooseRegister(this::openSession);
			} else if (current.openSessionId() != null) {
				Toasts.info(current.name() + " đã có ca đang mở, vui lòng thanh toán lại");
			} else {
				Toasts.warning(current.name() + " chưa mở ca. Vui lòng mở ca trước khi thanh toán");
				openSession();
			}
		});
	}

	/** Cửa hàng có nhiều quầy đang mở ca mà máy chưa chọn quầy (hoặc quầy đã nhớ không còn thuộc cửa hàng). */
	public void requireRegister() {
		refresh(() -> chooseRegister(null));
	}

	/** Quầy đang mở ca của máy này (để nhắc khi đăng xuất), {@code null} nếu không có. */
	public RegisterDto openRegister() {
		RegisterDto current = loaded ? current() : null;
		return current != null && current.openSessionId() != null ? current : null;
	}

	/** Phím F10: mở ca nếu quầy chưa mở, không thì hiện menu Nộp tiền, Kết ca, Đổi quầy. */
	public void showActions() {
		if (!loaded) {
			refresh();
			return;
		}
		if (openRegister() == null) {
			openSession();
			return;
		}
		ContextMenu menu = new ContextMenu();
		MenuItem dropItem = new MenuItem("Nộp tiền giữa ca", Icons.of(Material2OutlinedAL.ACCOUNT_BALANCE_WALLET));
		dropItem.setOnAction(e -> drop());
		MenuItem closeItem = new MenuItem("Kết ca", Icons.of(Icons.LOCK));
		closeItem.setOnAction(e -> close());
		closeItem.setDisable(close.isDisable());
		MenuItem registerItem = new MenuItem("Đổi quầy", Icons.of(Material2OutlinedMZ.SWAP_HORIZ));
		registerItem.setOnAction(e -> chooseRegister(null));
		registerItem.setDisable(activeRegisters().size() <= 1);
		menu.getItems().addAll(dropItem, closeItem, registerItem);
		menu.show(this, Side.BOTTOM, 0, 4);
	}

	// ---------------------------------------------------------------- trạng thái

	private List<RegisterDto> activeRegisters() {
		return registers.stream().filter(RegisterDto::active).toList();
	}

	/** Quầy của máy này. Máy chưa chọn quầy mà cửa hàng chỉ có một quầy đang dùng thì tự chọn quầy đó. */
	RegisterDto current() {
		String home = ClientContext.homeStoreId();
		String preferred = RegisterPreference.get(home);
		List<RegisterDto> active = activeRegisters();
		for (RegisterDto item : active) {
			if (item.registerId().equals(preferred)) {
				return item;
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
		RegisterDto current = loaded ? current() : null;
		if (!loaded) {
			status.set("Đang tải quầy…", Tone.NEUTRAL);
			detail.setText("");
		} else if (activeRegisters().isEmpty()) {
			status.set("Chưa có quầy thu ngân", Tone.DANGER);
			detail.setText("Vui lòng liên hệ quản lý để thêm quầy.");
		} else if (current == null) {
			status.set("Chưa chọn quầy", Tone.WARNING);
			detail.setText("Máy này chưa chọn quầy thu ngân");
		} else if (current.openSessionId() == null) {
			status.set(current.name() + " · chưa mở ca", Tone.WARNING);
			detail.setText("Mở ca trước khi thu tiền");
		} else {
			status.set(current.name() + " · ca " + current.openSessionId(), Tone.SUCCESS);
			detail.setText(current.openedByName() + ", mở lúc " + Formats.dateTime(current.openedAt()));
		}
		boolean isOpen = current != null && current.openSessionId() != null;
		boolean mine = isOpen && ClientContext.employee() != null
				&& current.openedById().equals(ClientContext.employee().employeeId());
		boolean locked = Tasks.isLocked(open);
		if (!locked) {
			open.setDisable(!loaded || isOpen || activeRegisters().isEmpty());
			drop.setDisable(!isOpen);
			close.setDisable(!isOpen || !(mine || canManageCash()));
			register.setDisable(activeRegisters().size() <= 1);
			reload.setDisable(false);
		}
		Ui.show(!isOpen, open);
		Ui.show(isOpen, drop, close);
		Ui.show(activeRegisters().size() > 1, register);
		register.setText(current == null && activeRegisters().size() > 1 ? "Chọn quầy" : "Đổi quầy");
		close.setTooltip(new Tooltip(isOpen && !mine && !canManageCash()
				? "Chỉ người mở ca hoặc quản lý quỹ mới kết được ca này"
				: "Kết ca: đếm mù, có người đồng kiểm (F10)"));
	}

	// ---------------------------------------------------------------- thao tác

	private void chooseRegister(Runnable then) {
		List<RegisterDto> active = activeRegisters();
		if (active.isEmpty()) {
			Toasts.warning("Cửa hàng chưa có quầy thu ngân đang dùng");
			return;
		}
		ListView<RegisterDto> list = new ListView<>();
		list.setId("register-list");
		list.getItems().setAll(active);
		list.setPrefHeight(Math.min(6, active.size()) * 44 + 8);
		list.setCellFactory(view -> new ListCell<>() {
			@Override
			protected void updateItem(RegisterDto item, boolean empty) {
				super.updateItem(item, empty);
				setText(empty || item == null ? null : registerText(item));
			}
		});
		RegisterDto selected = current();
		list.getSelectionModel().select(selected == null ? active.get(0) : selected);
		Dialog<RegisterDto> dialog = new Dialog<>();
		dialog.setTitle("Chọn quầy thu ngân");
		dialog.setHeaderText("Quầy của máy này");
		ButtonType ok = new ButtonType("Chọn quầy", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().addAll(new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE),
				ok);
		dialog.getDialogPane().lookupButton(ok).getStyleClass().add(Styles.ACCENT);
		dialog.getDialogPane().setContent(new VBox(Ui.SPACE_2,
				Ui.label("Máy nhớ quầy đã chọn cho cửa hàng này.", "ob-cash-note"), list));
		dialog.getDialogPane().getStylesheets().add(CashDialogs.STYLESHEET);
		dialog.setResultConverter(button -> button == ok ? list.getSelectionModel().getSelectedItem() : null);
		dialog.setOnShown(e -> list.requestFocus());
		Optional<RegisterDto> chosen = Dialogs.prepare(dialog, this).showAndWait();
		if (chosen.isEmpty()) {
			return;
		}
		RegisterPreference.set(ClientContext.homeStoreId(), chosen.get().registerId());
		render();
		onChanged.run();
		if (then != null) {
			then.run();
		}
	}

	static String registerText(RegisterDto register) {
		return register.name() + " (" + register.registerId() + ")" + (register.openSessionId() == null
				? " · chưa mở ca"
				: " · " + register.openedByName() + " đang mở ca");
	}

	/** Mở ca cho quầy của máy (chọn quầy trước nếu chưa chọn). */
	public void openSession() {
		RegisterDto current = current();
		if (current == null) {
			chooseRegister(this::openSession);
			return;
		}
		if (current.openSessionId() != null) {
			Toasts.info(current.name() + " đã có ca đang mở");
			return;
		}
		CashDialogs.open(this, current);
		// Tải lại cả khi người dùng đóng hộp thoại: quầy có thể vừa được mở ca ở máy khác
		refresh();
	}

	private void drop() {
		RegisterDto current = openRegister();
		if (current != null) {
			CashDialogs.drop(this, CashDialogs.SessionRef.of(current));
		}
	}

	private void close() {
		RegisterDto current = openRegister();
		if (current != null) {
			CashDialogs.close(this, CashDialogs.SessionRef.of(current), closed -> refresh());
		}
	}

	boolean isLoaded() {
		return loaded;
	}
}
