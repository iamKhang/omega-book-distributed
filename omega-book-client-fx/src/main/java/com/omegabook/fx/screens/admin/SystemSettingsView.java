package com.omegabook.fx.screens.admin;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.admin.SystemSettingAuditDto;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.catalog.ServerErrors;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Form;

import atlantafx.base.controls.CustomTextField;
import atlantafx.base.theme.Styles;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Quản trị hệ thống › Cài đặt hệ thống (quyền {@link Permission#SYSTEM_SETTINGS}): các tham số nghiệp vụ trước đây
 * nằm trong application.yml của server (hạn đổi trả, đơn tạm, khoá voucher, ảnh sản phẩm), theo nhóm, có đơn vị, giới
 * hạn và giá trị mặc định. Lưu thì có hiệu lực ngay, không cần khởi động lại server. Thẻ "Lịch sử" ghi ai đổi gì.
 */
public final class SystemSettingsView extends BorderPane {

	static final int HISTORY_PAGE_SIZE = 50;

	private final Map<SystemSettingKey, SystemSettingDto> current = new EnumMap<>(SystemSettingKey.class);
	private final Map<SystemSettingKey, CustomTextField> inputs = new EnumMap<>(SystemSettingKey.class);
	private final Map<SystemSettingKey, Button> resets = new EnumMap<>(SystemSettingKey.class);
	private final List<Form> forms = new ArrayList<>();
	private ServerErrors serverErrors = new ServerErrors();
	private final VBox groups = new VBox(Ui.SPACE_4);
	private final Label changes = Ui.label("", "ob-note");
	private final Button save = Ui.primary("Lưu cài đặt", Icons.SAVE);
	private final Button discard = Ui.button("Bỏ thay đổi", Icons.REFRESH);
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final boolean canEdit = ClientContext.can(Permission.SYSTEM_SETTINGS);

	private final TableView<SystemSettingAuditDto> history = new TableView<>();
	private final Button previous = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
	private final Button next = Ui.iconButton(Icons.NEXT, "Trang sau");
	private final Label pageInfo = Ui.label("", "ob-note");
	private final TabPane tabs = new TabPane();
	private int historyPage;
	private int loads;

	public SystemSettingsView() {
		AdminStyles.apply(this);
		setId("system-settings-view");
		getStyleClass().add("ob-page");

		VBox titles = new VBox(2, Ui.label("Cài đặt hệ thống", "ob-page-title"),
				Ui.label("Tham số nghiệp vụ dùng chung cho mọi cửa hàng; lưu là áp dụng ngay", "ob-page-subtitle"));
		HBox header = new HBox(Ui.SPACE_2, titles);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("ob-page-header");

		save.setId("settings-save");
		discard.setId("settings-discard");
		changes.setId("settings-changes");
		save.setOnAction(e -> save());
		discard.setOnAction(e -> showSettings(List.copyOf(current.values())));
		save.disableProperty().bind(busy);
		discard.disableProperty().bind(busy);
		Ui.show(canEdit, save, discard);
		groups.setId("settings-groups");
		groups.getChildren().add(Skeleton.lines(6, 480));
		ScrollPane scroll = new ScrollPane(groups);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("edge-to-edge");
		HBox bar = new HBox(Ui.SPACE_2, changes, Ui.spacer(), discard, save);
		bar.setAlignment(Pos.CENTER_LEFT);
		bar.getStyleClass().add("ob-settings-bar");
		VBox settingsPane = new VBox(Ui.SPACE_3, scroll, bar);
		VBox.setVgrow(scroll, Priority.ALWAYS);

		history.setId("settings-history");
		history.getStyleClass().addAll("ob-table", Styles.STRIPED);
		history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		history.getColumns().setAll(List.of(Columns.dateTime("Lúc", SystemSettingAuditDto::at),
				Columns.text("Người sửa", a -> StaffParts.text(a.actorName()), 180),
				Columns.text("Tham số", SystemSettingAuditDto::label, 280),
				Columns.text("Giá trị cũ", a -> valueText(a.key(), a.oldValue()), 160),
				Columns.text("Giá trị mới", a -> valueText(a.key(), a.newValue()), 160)));
		history.setPlaceholder(new EmptyState(Icons.EMPTY, "Chưa có thay đổi nào", null));
		previous.setOnAction(e -> loadHistory(historyPage - 1));
		next.setOnAction(e -> loadHistory(historyPage + 1));
		previous.setDisable(true);
		next.setDisable(true);
		HBox pager = new HBox(Ui.SPACE_2, pageInfo, Ui.spacer(), previous, next);
		pager.setAlignment(Pos.CENTER_LEFT);
		VBox historyPane = new VBox(Ui.SPACE_3, history, pager);
		VBox.setVgrow(history, Priority.ALWAYS);

		Tab settingsTab = new Tab("Cài đặt", settingsPane);
		Tab historyTab = new Tab("Lịch sử thay đổi", historyPane);
		settingsTab.setId("tab-settings");
		historyTab.setId("tab-history");
		tabs.getTabs().setAll(settingsTab, historyTab);
		tabs.setId("settings-tabs");
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, tab) -> {
			if (tab == historyTab) {
				loadHistory(0);
			}
		});
		VBox page = new VBox(header, tabs);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		setCenter(page);
		load();
	}

	private void load() {
		int request = ++loads;
		Tasks.call(() -> ClientContext.api().systemSettings()).busy(busy).onSuccess(list -> {
			if (request == loads) {
				showSettings(list);
			}
		}).onError(error -> {
			groups.getChildren().setAll(new EmptyState(Icons.OFFLINE, "Không tải được cài đặt", Toasts.message(error)));
			Toasts.error("Không tải được cài đặt hệ thống: ", error);
		}).start();
	}

	/** Dựng lại các nhóm theo giá trị server trả về (bỏ mọi thay đổi chưa lưu). */
	void showSettings(List<SystemSettingDto> settings) {
		current.clear();
		inputs.clear();
		resets.clear();
		forms.clear();
		serverErrors = new ServerErrors();
		Map<String, List<SystemSettingDto>> byGroup = new LinkedHashMap<>();
		for (SystemSettingDto setting : settings) {
			current.put(setting.key(), setting);
			byGroup.computeIfAbsent(setting.group(), g -> new ArrayList<>()).add(setting);
		}
		List<Card> cards = new ArrayList<>();
		byGroup.forEach((group, list) -> {
			VBox rows = new VBox(Ui.SPACE_4);
			for (SystemSettingDto setting : list) {
				rows.getChildren().add(settingRow(setting));
			}
			Card card = new Card(group);
			card.getStyleClass().add("ob-settings-group");
			card.setId("settings-group-" + Ui.slug(group));
			card.body(rows);
			cards.add(card);
		});
		groups.getChildren().setAll(cards);
		updateChanges();
	}

	/** Một tham số: ô nhập có đơn vị, giới hạn và mặc định bên dưới; bên phải là giải thích, lần sửa cuối. */
	private HBox settingRow(SystemSettingDto setting) {
		SystemSettingKey key = setting.key();
		Form form = new Form(1);
		forms.add(form);
		CustomTextField input = new CustomTextField(Integer.toString(setting.value()));
		input.setId(inputId(key));
		input.setRight(Ui.label(setting.unit(), "ob-unit"));
		input.setEditable(canEdit);
		input.setPrefColumnCount(8);
		input.textProperty().addListener((obs, old, text) -> updateChanges());
		input.disableProperty().bind(busy);
		Button reset = Ui.button("Dùng mặc định", null);
		reset.getStyleClass().addAll(Styles.FLAT, Styles.SMALL);
		reset.setId(inputId(key) + "-default");
		reset.setOnAction(e -> input.setText(Integer.toString(setting.defaultValue())));
		reset.disableProperty().bind(busy);
		inputs.put(key, input);
		resets.put(key, reset);
		form.add(setting.label(), input).check(() -> rangeError(setting, input.getText())).hint(hint(setting));
		serverErrors.field(key.name(), form, input);
		Label description = Ui.label(setting.description(), "ob-note");
		description.setWrapText(true);
		Label modified = Ui.label(setting.updatedAt() == null ? "Chưa đổi lần nào"
				: "Đổi lần cuối " + Formats.dateTime(setting.updatedAt()) + " bởi " + StaffParts.text(setting.updatedByName()),
				"ob-note");
		VBox side = new VBox(Ui.SPACE_1, description, modified);
		if (canEdit) {
			side.getChildren().add(reset);
		}
		side.getStyleClass().add("ob-setting-side");
		form.setPrefWidth(300);
		form.setMinWidth(260);
		HBox row = new HBox(Ui.SPACE_6, form, side);
		HBox.setHgrow(side, Priority.ALWAYS);
		row.getStyleClass().add("ob-setting-row");
		return row;
	}

	static String inputId(SystemSettingKey key) {
		return "setting-" + key.name().toLowerCase(java.util.Locale.ROOT).replace('_', '-');
	}

	/** "Từ 0 đến 365 ngày · Mặc định 7 ngày". */
	static String hint(SystemSettingDto setting) {
		return "Từ " + setting.min() + " đến " + setting.max() + " " + setting.unit() + " · Mặc định "
				+ setting.defaultValue() + " " + setting.unit();
	}

	/** Lời nhắn nếu {@code text} không phải số trong giới hạn, {@code null} nếu hợp lệ. */
	static String rangeError(SystemSettingDto setting, String text) {
		Integer value = parse(text);
		if (value == null) {
			return "Vui lòng nhập số nguyên";
		}
		return value < setting.min() || value > setting.max()
				? setting.label() + " phải từ " + setting.min() + " đến " + setting.max() + " " + setting.unit()
				: null;
	}

	static Integer parse(String text) {
		if (text == null || text.isBlank()) {
			return null;
		}
		try {
			return Integer.valueOf(text.strip().replace(".", ""));
		} catch (NumberFormatException e) {
			return null;
		}
	}

	/** Các tham số đã sửa (giá trị hợp lệ khác giá trị đang áp dụng). */
	Map<SystemSettingKey, Integer> changed() {
		Map<SystemSettingKey, Integer> result = new EnumMap<>(SystemSettingKey.class);
		inputs.forEach((key, input) -> {
			Integer value = parse(input.getText());
			if (value != null && value != current.get(key).value()) {
				result.put(key, value);
			}
		});
		return result;
	}

	private void updateChanges() {
		int count = changed().size();
		changes.setText(count == 0 ? "Không có thay đổi chưa lưu" : count + " thay đổi chưa lưu");
		resets.forEach((key, button) -> {
			SystemSettingDto setting = current.get(key);
			Integer value = parse(inputs.get(key).getText());
			button.setVisible(value == null || value != setting.defaultValue());
		});
	}

	/** Danh sách "tên: cũ → mới" để xác nhận. */
	static String diffText(Map<SystemSettingKey, SystemSettingDto> current, Map<SystemSettingKey, Integer> changed) {
		StringBuilder sb = new StringBuilder();
		changed.forEach((key, value) -> {
			SystemSettingDto setting = current.get(key);
			if (!sb.isEmpty()) {
				sb.append('\n');
			}
			sb.append("• ").append(setting.label()).append(": ").append(setting.value()).append(" → ").append(value)
					.append(' ').append(setting.unit());
		});
		return sb.toString();
	}

	private void save() {
		if (busy.get()) {
			return;
		}
		boolean valid = true;
		for (Form form : forms) {
			valid &= form.validate();
		}
		if (!valid) {
			return;
		}
		Map<SystemSettingKey, Integer> changed = changed();
		if (changed.isEmpty()) {
			Toasts.info("Không có thay đổi nào để lưu");
			return;
		}
		if (!Dialogs.confirm(this, "Lưu " + changed.size() + " thay đổi?", diffText(current, changed),
				"Áp dụng ngay cho mọi cửa hàng, không cần khởi động lại server.", "Lưu cài đặt")) {
			return;
		}
		SystemSettingsRequest request = new SystemSettingsRequest(changed);
		Tasks.call(() -> ClientContext.api().updateSystemSettings(request)).busy(busy).onSuccess(saved -> {
			showSettings(saved);
			Toasts.success("Đã lưu " + changed.size() + " thay đổi cài đặt hệ thống");
			if (tabs.getSelectionModel().getSelectedIndex() == 1) {
				loadHistory(0);
			}
		}).onError(error -> {
			if (!serverErrors.apply(error)) {
				Toasts.error("Không lưu được cài đặt: ", error);
			}
		}).start();
	}

	private void loadHistory(int page) {
		if (page < 0) {
			return;
		}
		Tasks.call(() -> ClientContext.api().settingsHistory(page, HISTORY_PAGE_SIZE)).onSuccess(result -> {
			historyPage = result.page();
			history.getItems().setAll(result.content());
			showPage(result);
		}).errorPrefix("Không tải được lịch sử thay đổi: ").start();
	}

	private void showPage(PageResponse<SystemSettingAuditDto> result) {
		pageInfo.setText(result.totalElements() == 0 ? "" : "Trang " + (result.page() + 1) + "/"
				+ Math.max(1, result.totalPages()) + " · " + Formats.number(result.totalElements()) + " thay đổi");
		previous.setDisable(result.page() <= 0);
		next.setDisable(!result.hasNext());
	}

	/** Giá trị cũ, mới trong lịch sử: "(mặc định)" khi trống; tham số số thì kèm đơn vị. */
	static String valueText(String key, String value) {
		if (value == null || value.isBlank()) {
			return key != null && key.startsWith("COMPANY.") ? "(trống)" : "(mặc định)";
		}
		try {
			return value + " " + SystemSettingKey.valueOf(key).unit();
		} catch (IllegalArgumentException | NullPointerException e) {
			return value;
		}
	}

	// cho test
	CustomTextField input(SystemSettingKey key) {
		return inputs.get(key);
	}
}
