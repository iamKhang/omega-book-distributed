package com.omegabook.fx.screens.cash;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.cash.CashSettingsDto;
import com.omegabook.common.dto.cash.CashSettingsRequest;
import com.omegabook.common.dto.cash.RegisterDto;
import com.omegabook.common.dto.cash.RegisterRequest;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.staff.Opener;
import com.omegabook.fx.screens.staff.Staff;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.screens.staff.StaffStyles;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import atlantafx.base.theme.Styles;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.input.MouseButton;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Quầy thu ngân và cài đặt quỹ của một cửa hàng (thay {@code Register_GUI}, cần "Xem" hoặc "Quản lý quỹ tiền mặt"):
 * danh sách quầy với ca đang mở; thêm, sửa, ngừng dùng quầy; tiền lẻ để lại đầu ca và ngưỡng chênh lệch cần quản lý
 * xác nhận. Sửa cần "Quản lý quỹ tiền mặt" tại cửa hàng đang chọn.
 */
public final class RegistersView extends BorderPane {

	private final ChoiceField<String> store = new ChoiceField<>(List.of());
	private final TableView<RegisterDto> table = new TableView<>();
	private final Button add = Ui.primary("Thêm quầy", Icons.ADD);
	private final Button edit = Ui.button("Sửa quầy", Icons.EDIT);
	private final Button refresh = Ui.iconButton(Icons.REFRESH, "Làm mới (F5)");
	private final MoneyField openingFloat = new MoneyField();
	private final MoneyField tolerance = new MoneyField();
	private final Button saveSettings = Ui.primary("Lưu cài đặt", Icons.SAVE);
	private final Label settingsStore = Ui.label("", "ob-note");
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final BooleanProperty manage = new SimpleBooleanProperty();
	private final Opener opener = new Opener();
	private int request;

	public RegistersView() {
		StaffStyles.apply(this);
		setId("registers-view");
		getStyleClass().add("ob-page");

		VBox titles = new VBox(2, Ui.label("Quầy thu ngân", "ob-page-title"),
				Ui.label("Các quầy của cửa hàng, ca đang mở và cài đặt quỹ tiền mặt", "ob-page-subtitle"));
		store.setId("register-store");
		store.setPrefWidth(240);
		HBox header = new HBox(Ui.SPACE_2, titles, Ui.spacer(), Ui.label("Cửa hàng"), store, refresh);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("ob-page-header");

		table.setId("registers-table");
		table.getStyleClass().addAll("ob-table", Styles.STRIPED);
		table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		table.getColumns().setAll(List.of(Columns.text("Mã quầy", RegisterDto::registerId, 100),
				Columns.text("Tên quầy", RegisterDto::name, 180),
				Columns.badge("Đang dùng", r -> r.active() ? "Có" : "Ngừng dùng",
						text -> "Có".equals(text) ? Tone.SUCCESS : Tone.NEUTRAL, 110),
				Columns.text("Ca đang mở", r -> StaffParts.text(r.openSessionId()), 120),
				Columns.text("Người mở ca", r -> StaffParts.text(r.openedByName()), 160),
				Columns.dateTime("Mở lúc", RegisterDto::openedAt)));
		table.setPlaceholder(Skeleton.lines(4, 400));
		table.setRowFactory(view -> {
			var row = new javafx.scene.control.TableRow<RegisterDto>();
			row.setOnMouseClicked(e -> {
				if (!row.isEmpty() && e.getButton() == MouseButton.PRIMARY && e.getClickCount() == 2
						&& !edit.isDisabled()) {
					editRegister(row.getItem());
				}
			});
			return row;
		});
		add.setId("register-add");
		edit.setId("register-edit");
		refresh.setId("register-refresh");
		add.setOnAction(e -> editRegister(null));
		edit.setOnAction(e -> {
			RegisterDto selected = table.getSelectionModel().getSelectedItem();
			if (selected == null) {
				Toasts.warning("Vui lòng chọn quầy cần sửa");
				return;
			}
			editRegister(selected);
		});
		refresh.setOnAction(e -> load());
		add.disableProperty().bind(busy.or(manage.not()));
		edit.disableProperty().bind(busy.or(manage.not()).or(table.getSelectionModel().selectedItemProperty().isNull()));
		refresh.disableProperty().bind(busy);
		Ui.show(ClientContext.canAnywhere(Permission.CASH_MANAGE), add, edit);

		Card registers = new Card("Quầy thu ngân");
		registers.actions(add, edit);
		registers.body(table, true);
		VBox.setVgrow(table, Priority.ALWAYS);

		openingFloat.setId("settings-float");
		tolerance.setId("settings-tolerance");
		saveSettings.setId("settings-save");
		settingsStore.setId("settings-store");
		saveSettings.setOnAction(e -> saveSettings());
		Form form = new Form(2);
		form.add("Tiền lẻ để lại đầu ca (mặc định khi kết ca)", openingFloat);
		form.add("Ngưỡng chênh lệch cần quản lý xác nhận", tolerance);
		openingFloat.disableProperty().bind(busy.or(manage.not()));
		tolerance.disableProperty().bind(busy.or(manage.not()));
		saveSettings.disableProperty().bind(busy.or(manage.not()));
		Ui.show(ClientContext.canAnywhere(Permission.CASH_MANAGE), saveSettings);
		VBox settingsBody = new VBox(Ui.SPACE_3, settingsStore, form, new HBox(Ui.spacer(), saveSettings));
		settingsBody.getStyleClass().add("ob-settings-card");
		Card settings = new Card("Cài đặt quỹ tiền mặt");
		settings.body(settingsBody);

		HBox content = new HBox(Ui.SPACE_4, registers, settings);
		HBox.setHgrow(registers, Priority.ALWAYS);
		settings.setPrefWidth(380);
		settings.setMinWidth(340);
		VBox page = new VBox(header, content);
		VBox.setVgrow(content, Priority.ALWAYS);
		setCenter(page);
		setOnKeyPressed(e -> {
			if (e.getCode() == javafx.scene.input.KeyCode.F5) {
				refresh.fire();
				e.consume();
			}
		});

		store.valueProperty().addListener((obs, old, value) -> load());
		Tasks.call(() -> ClientContext.api().stores()).onSuccess(this::setStores)
				.errorPrefix("Không tải được danh sách cửa hàng: ").start();
	}

	private void setStores(List<StoreDto> stores) {
		List<Choice<String>> choices = Staff.storeChoices(stores, null, Permission.CASH_VIEW, Permission.CASH_MANAGE);
		store.getItems().setAll(choices);
		String home = Staff.home();
		if (home != null && choices.stream().anyMatch(c -> home.equals(c.value()))) {
			store.select(home);
		} else if (!choices.isEmpty()) {
			store.getSelectionModel().select(0);
		} else {
			table.setPlaceholder(new EmptyState(Icons.LOCK, "Không có cửa hàng nào",
					"Bạn chưa có quyền quỹ tiền mặt ở cửa hàng nào."));
		}
	}

	private String storeId() {
		return store.selectedValue();
	}

	private void load() {
		load(true);
	}

	/** Tải quầy (và cài đặt quỹ nếu {@code withSettings}; sau khi lưu quầy thì không, để không đè ô đang sửa). */
	private void load(boolean withSettings) {
		String storeId = storeId();
		int current = ++request;
		manage.set(storeId != null && ClientContext.canAt(Permission.CASH_MANAGE, storeId));
		if (storeId == null) {
			return;
		}
		table.setPlaceholder(Skeleton.lines(4, 400));
		Tasks.call(() -> new Object[] { ClientContext.api().registers(storeId),
				withSettings ? ClientContext.api().cashSettings(storeId) : null })
				.busy(busy).onSuccess(result -> {
					if (current != request) {
						return;
					}
					@SuppressWarnings("unchecked")
					List<RegisterDto> registers = (List<RegisterDto>) result[0];
					String selected = table.getSelectionModel().getSelectedItem() == null ? null
							: table.getSelectionModel().getSelectedItem().registerId();
					table.getItems().setAll(registers);
					table.setPlaceholder(new EmptyState(Icons.REGISTER, "Chưa có quầy nào",
							manage.get() ? "Bấm \"Thêm quầy\" để tạo quầy thu ngân đầu tiên." : null));
					registers.stream().filter(r -> r.registerId().equals(selected)).findFirst()
							.ifPresent(r -> table.getSelectionModel().select(r));
					if (result[1] != null) {
						showSettings((CashSettingsDto) result[1]);
					}
				}).onError(error -> {
					if (current == request) {
						table.getItems().clear();
						table.setPlaceholder(new EmptyState(Icons.OFFLINE, "Không tải được quầy thu ngân",
								Toasts.message(error)));
						Toasts.error("Không tải được quầy thu ngân: ", error);
					}
				}).start();
	}

	private void showSettings(CashSettingsDto settings) {
		openingFloat.setValue(settings.openingFloat());
		tolerance.setValue(settings.varianceTolerance());
		settingsStore.setText("Cửa hàng " + settings.storeName() + ": tiền để lại mặc định "
				+ Formats.money(settings.openingFloat()) + ", chênh lệch từ " + Formats.money(settings.varianceTolerance())
				+ " trở lên cần quản lý xác nhận.");
	}

	private void editRegister(RegisterDto register) {
		String storeId = storeId();
		if (storeId == null || busy.get()) {
			return;
		}
		opener.run(() -> {
			TextField name = new TextField(register == null ? "" : register.name());
			name.setId("register-name");
			CheckBox active = new CheckBox("Đang dùng");
			active.setId("register-active");
			active.setSelected(register == null || register.active());
			Form form = new Form(1);
			form.add("Tên quầy", name).required();
			if (register != null) {
				form.add("Trạng thái", active).hint(register.openSessionId() != null
						? "Quầy đang có ca mở: hãy kết ca trước khi ngừng dùng."
						: "Quầy ngừng dùng không mở ca mới được; lịch sử ca vẫn giữ.");
			}
			VBox content = new VBox(Ui.SPACE_3, form);
			content.setPrefWidth(420);
			FormDialog<RegisterDto> dialog = FormDialog.create(this,
					register == null ? "Thêm quầy thu ngân" : "Sửa " + register.name(), StaffStyles.apply(content),
					"Lưu", () -> {
						if (name.getText().isBlank()) {
							return form.invalid(name, "Vui lòng nhập tên quầy");
						}
						RegisterRequest request = new RegisterRequest(storeId, name.getText().strip(),
								register == null || active.isSelected());
						return register == null ? () -> ClientContext.api().createRegister(request)
								: () -> ClientContext.api().updateRegister(register.registerId(), request);
					});
			dialog.dialog().getDialogPane().setId("register-dialog");
			dialog.dialog().setOnShown(e -> name.requestFocus());
			dialog.dialog().showAndWait().ifPresent(saved -> {
				Toasts.success("Đã lưu " + saved.name() + " (" + saved.registerId() + ")");
				load(false);
			});
		});
	}

	private void saveSettings() {
		String storeId = storeId();
		if (storeId == null || busy.get()) {
			return;
		}
		Double floatValue = openingFloat.getValue();
		if (floatValue == null || floatValue < 0) {
			Toasts.warning("Tiền lẻ đầu ca không hợp lệ");
			openingFloat.requestFocus();
			return;
		}
		Double toleranceValue = tolerance.getValue();
		if (toleranceValue == null || toleranceValue < 0) {
			Toasts.warning("Ngưỡng chênh lệch không hợp lệ");
			tolerance.requestFocus();
			return;
		}
		int current = request;
		CashSettingsRequest body = new CashSettingsRequest(floatValue, toleranceValue);
		Tasks.call(() -> ClientContext.api().updateCashSettings(storeId, body)).busy(busy).onSuccess(saved -> {
			Toasts.success("Đã lưu cài đặt quỹ của " + saved.storeName());
			if (current == request) {
				showSettings(saved);
			}
		}).errorPrefix("Không lưu được cài đặt quỹ: ").start();
	}
}
