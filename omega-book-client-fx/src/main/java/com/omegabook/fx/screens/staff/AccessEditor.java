package com.omegabook.fx.screens.staff;

import java.util.ArrayList;
import java.util.List;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.auth.AccessDto;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.EmployeeAccessDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;

import atlantafx.base.theme.Styles;
import javafx.event.ActionEvent;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Sửa phân công vai trò và quyền lẻ của một nhân viên (thay {@code EmployeeAccessDialog}). Bên trái là các phân công
 * và quyền lẻ (thêm, gỡ ngay trên danh sách), bên phải là quyền thực tế theo cửa hàng: lúc mở là số server tính, khi
 * đang sửa là bản xem trước tính trên máy cùng quy tắc. Chỉ gửi lên server khi bấm "Lưu"; lỗi chốt chặn
 * ({@code SELF_ACCESS_CHANGE}, {@code EMPLOYEE_OUTRANKS}, {@code PERMISSION_NOT_HELD}, {@code LAST_ADMIN}) hiện ngay
 * trên hộp thoại kèm gợi ý, phần đang sửa giữ nguyên.
 */
final class AccessEditor {

	/** Dữ liệu cần để mở, tải trên luồng nền. */
	record Data(EmployeeAccessDto access, List<RoleDto> roles, List<StoreDto> stores) {

		static Data load(OmegaBookApi api, String employeeId) {
			EmployeeAccessDto access = api.employeeAccess(employeeId);
			boolean roles = ClientContext.canAnywhere(Permission.ACCESS_ASSIGN, Permission.ROLE_MANAGE);
			return new Data(access, roles ? api.roles() : List.of(), api.stores());
		}
	}

	private final Dialog<ButtonType> dialog = new Dialog<>();
	private final AccessDraft draft;
	private final List<StoreDto> stores;
	private final boolean editable;
	private final VBox assignmentList = new VBox(Ui.SPACE_1);
	private final VBox adjustmentList = new VBox(Ui.SPACE_1);
	private final StackPane effectiveSlot = new StackPane();
	private final Label effectiveTitle = Ui.label("", "ob-card-title");
	private final StatusBadge previewBadge = new StatusBadge("Xem trước, chưa lưu", Tone.WARNING);
	private final CheckBox onlyHeld = new CheckBox("Chỉ hiện quyền đang có");
	private final VBox errorBox = new VBox();
	private final Button save;
	private final Button close;
	private AccessDto serverEffective;
	private boolean busy;
	private boolean saved;

	private AccessEditor(Node owner, Data data) {
		this.stores = data.stores();
		this.draft = new AccessDraft(data.access(), data.roles(), data.stores());
		this.serverEffective = data.access().effective();
		boolean self = Staff.isMe(data.access().employeeId());
		editable = !self && ClientContext.canAnywhere(Permission.ACCESS_ASSIGN);

		dialog.setTitle("Phân quyền " + data.access().employeeName());
		dialog.setHeaderText("Phân quyền · " + data.access().employeeName() + " (" + data.access().employeeId() + ")");
		dialog.setResizable(true);
		dialog.getDialogPane().setId("access-dialog");
		ButtonType closeType = new ButtonType("Đóng", ButtonBar.ButtonData.CANCEL_CLOSE);
		ButtonType saveType = new ButtonType("Lưu phân quyền", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().add(closeType);
		if (editable) {
			dialog.getDialogPane().getButtonTypes().add(saveType);
		}
		close = (Button) dialog.getDialogPane().lookupButton(closeType);
		save = editable ? (Button) dialog.getDialogPane().lookupButton(saveType) : new Button();
		save.setId("access-save");
		save.getStyleClass().add(Styles.ACCENT);
		close.setId("access-close");
		save.addEventFilter(ActionEvent.ACTION, e -> {
			e.consume();
			save();
		});
		dialog.setOnCloseRequest(e -> {
			if (!confirmClose()) {
				e.consume();
			}
		});

		String note = self ? "Bạn không tự sửa quyền của mình được; nhờ người quản lý thực hiện."
				: editable ? "Chỉ giao được vai trò, quyền mà bạn có tại phạm vi đó. Trừ quyền luôn thắng cộng quyền. "
						+ "Thay đổi chỉ có hiệu lực khi bấm \"Lưu phân quyền\"."
						: "Bạn chỉ được xem phân quyền của nhân viên này.";
		errorBox.setId("access-error");
		Ui.show(false, errorBox);

		VBox left = new VBox(Ui.SPACE_4,
				StaffParts.section("Vai trò được phân công", assignmentList),
				editable ? assignmentAdder(data.roles()) : new VBox(),
				StaffParts.section("Quyền lẻ (cộng/trừ)", adjustmentList),
				editable ? adjustmentAdder() : new VBox());
		left.setPrefWidth(400);
		left.setMinWidth(360);
		ScrollPane leftScroll = new ScrollPane(left);
		leftScroll.setFitToWidth(true);
		leftScroll.getStyleClass().add("ob-scroll");

		onlyHeld.setId("access-only-held");
		onlyHeld.setSelected(true);
		onlyHeld.selectedProperty().addListener((obs, old, value) -> renderEffective());
		Ui.show(false, previewBadge);
		previewBadge.setId("access-preview");
		effectiveTitle.setId("access-effective-title");
		HBox effectiveHead = Ui.row(Ui.SPACE_2, effectiveTitle, previewBadge, Ui.spacer(), onlyHeld);
		ScrollPane effectiveScroll = new ScrollPane(effectiveSlot);
		effectiveScroll.setFitToWidth(true);
		effectiveScroll.getStyleClass().add("ob-scroll");
		VBox right = new VBox(Ui.SPACE_2, effectiveHead, effectiveScroll);
		VBox.setVgrow(effectiveScroll, Priority.ALWAYS);
		HBox.setHgrow(right, Priority.ALWAYS);

		HBox body = new HBox(Ui.SPACE_6, leftScroll, right);
		VBox.setVgrow(body, Priority.ALWAYS);
		VBox root = new VBox(Ui.SPACE_3, StaffParts.callout(self ? Icons.LOCK : Icons.INFO, note,
				self ? Tone.WARNING : Tone.INFO), errorBox, body);
		root.setPrefSize(1040, 620);
		dialog.getDialogPane().setContent(StaffStyles.apply(root));
		render();
		Dialogs.prepare(dialog, owner);
	}

	/** Mở hộp thoại (chặn tới khi đóng); {@code true} nếu đã lưu ít nhất một lần. */
	static boolean show(Node owner, Data data) {
		AccessEditor editor = new AccessEditor(owner, data);
		editor.dialog.showAndWait();
		return editor.saved;
	}

	// ---------------------------------------------------------------- danh sách

	private void render() {
		assignmentList.getChildren().clear();
		for (AccessDraft.Assignment a : draft.assignments()) {
			RoleDto role = draft.roles().stream().filter(r -> r.roleId().equals(a.roleId())).findFirst().orElse(null);
			Label name = Ui.label(a.roleName(), "ob-role-name");
			Label scope = Ui.label(draft.scope(a.storeId()), "ob-scope-pill");
			if (a.storeId() == null) {
				scope.getStyleClass().add("chain");
			}
			HBox row = Ui.row(Ui.SPACE_2, Icons.of(role != null && role.admin() ? Icons.LOCK : Icons.PERSON, 16), name,
					scope, Ui.spacer());
			row.getStyleClass().add("ob-perm-row");
			row.setId("assignment-" + a.roleId() + "-" + (a.storeId() == null ? "chain" : a.storeId()));
			if (editable) {
				Button remove = Ui.iconButton(Icons.CLOSE, "Gỡ phân công");
				remove.setId("remove-assignment-" + a.roleId() + "-" + (a.storeId() == null ? "chain" : a.storeId()));
				remove.setOnAction(e -> {
					draft.removeAssignment(a);
					changed();
				});
				row.getChildren().add(remove);
			}
			assignmentList.getChildren().add(row);
		}
		if (draft.assignments().isEmpty()) {
			assignmentList.getChildren().add(StaffParts.note("Chưa được phân công vai trò nào."));
		}
		adjustmentList.getChildren().clear();
		for (AccessDraft.Adjustment o : draft.adjustments()) {
			StatusBadge kind = new StatusBadge(o.grant() ? "Cộng" : "Trừ", o.grant() ? Tone.SUCCESS : Tone.DANGER);
			Label name = Ui.label(o.permission().displayName(), "ob-perm-name");
			name.setWrapText(true);
			HBox.setHgrow(name, Priority.ALWAYS);
			Label scope = Ui.label(draft.scope(o.storeId()), "ob-scope-pill");
			HBox row = Ui.row(Ui.SPACE_2, kind, name, scope);
			row.getStyleClass().add("ob-perm-row");
			String key = o.permission().name() + "-" + (o.storeId() == null ? "chain" : o.storeId());
			row.setId("adjustment-" + key);
			if (editable) {
				Button remove = Ui.iconButton(Icons.CLOSE, "Gỡ quyền lẻ");
				remove.setId("remove-adjustment-" + key);
				remove.setOnAction(e -> {
					draft.removeAdjustment(o);
					changed();
				});
				row.getChildren().add(remove);
			}
			adjustmentList.getChildren().add(row);
		}
		if (draft.adjustments().isEmpty()) {
			adjustmentList.getChildren().add(StaffParts.note("Không có quyền lẻ."));
		}
		save.setDisable(busy || !draft.isDirty());
		renderEffective();
	}

	private void renderEffective() {
		AccessDto shown = draft.isDirty() ? draft.preview() : serverEffective;
		Ui.show(draft.isDirty(), previewBadge);
		if (shown == null) {
			effectiveTitle.setText("Quyền thực tế");
			effectiveSlot.getChildren().setAll(StaffParts.callout(Icons.INFO,
					"Không xem trước được (chưa tải được danh sách vai trò). Bấm \"Lưu phân quyền\" để server tính "
							+ "lại quyền thực tế.",
					Tone.INFO));
			return;
		}
		effectiveTitle.setText("Quyền thực tế · " + EffectiveGrid.count(shown, stores) + " quyền");
		VBox box = new VBox(Ui.SPACE_2);
		if (shown.admin()) {
			box.getChildren().add(StaffParts.callout(Icons.LOCK,
					"Quản trị hệ thống: có mọi quyền ở mọi cửa hàng (quyền lẻ không áp dụng; quyền \"tại cửa hàng gốc\" "
							+ "vẫn chỉ dùng ở cửa hàng gốc).",
					Tone.INFO));
		}
		box.getChildren().add(EffectiveGrid.build(shown, stores, onlyHeld.isSelected()));
		effectiveSlot.getChildren().setAll(box);
	}

	private void changed() {
		Ui.show(false, errorBox);
		render();
	}

	// ---------------------------------------------------------------- thêm

	private List<Choice<String>> scopes(boolean chainOnly) {
		List<Choice<String>> choices = new ArrayList<>();
		choices.add(new Choice<>("Toàn chuỗi (mọi cửa hàng)", null));
		if (!chainOnly) {
			stores.forEach(store -> choices.add(new Choice<>(store.name(), store.storeId())));
		}
		return choices;
	}

	private Node assignmentAdder(List<RoleDto> roles) {
		List<Choice<RoleDto>> choices = roles.stream().map(r -> new Choice<>(r.name(), r)).toList();
		ChoiceField<RoleDto> role = new ChoiceField<>(choices);
		role.setId("add-role");
		role.setPromptText("Chọn vai trò");
		ChoiceField<String> scope = new ChoiceField<>(scopes(false));
		scope.setId("add-role-scope");
		Label description = StaffParts.note("");
		Label error = Ui.label("", "ob-field-error");
		error.setId("add-role-error");
		error.setWrapText(true);
		Ui.show(false, error);
		Runnable describe = () -> {
			RoleDto selected = role.selectedValue();
			description.setText(selected == null ? "" : StaffParts.text(selected.description()));
			if (selected != null && selected.admin()) {
				scope.getItems().setAll(scopes(true));
			} else if (scope.getItems().size() != stores.size() + 1) {
				scope.getItems().setAll(scopes(false));
			}
			if (scope.getValue() == null || !scope.getItems().contains(scope.getValue())) {
				scope.getSelectionModel().select(0);
			}
		};
		role.valueProperty().addListener((obs, old, value) -> describe.run());
		describe.run();
		Button add = Ui.button("Thêm phân công", Icons.ADD);
		add.setId("add-role-button");
		add.setOnAction(e -> {
			String problem = draft.addAssignment(role.selectedValue(), scope.selectedValue());
			error.setText(problem == null ? "" : problem);
			Ui.show(problem != null, error);
			if (problem == null) {
				changed();
			}
		});
		if (roles.isEmpty()) {
			add.setDisable(true);
			description.setText("Không tải được danh sách vai trò");
		}
		HBox controls = Ui.row(Ui.SPACE_2, role, scope, add);
		HBox.setHgrow(role, Priority.ALWAYS);
		HBox.setHgrow(scope, Priority.ALWAYS);
		VBox box = new VBox(Ui.SPACE_1, controls, description, error);
		box.getStyleClass().add("ob-card");
		return box;
	}

	private Node adjustmentAdder() {
		List<Choice<Permission>> choices = new ArrayList<>();
		for (PermissionMatrix.Group group : PermissionMatrix.groups()) {
			for (Permission permission : group.permissions()) {
				choices.add(new Choice<>(group.group().displayName() + " › " + permission.displayName(), permission));
			}
		}
		ChoiceField<Permission> permission = new ChoiceField<>(choices);
		permission.setId("add-permission");
		ChoiceField<String> scope = new ChoiceField<>(scopes(false));
		scope.setId("add-permission-scope");
		ToggleGroup kind = new ToggleGroup();
		ToggleButton grant = new ToggleButton("Cộng quyền");
		ToggleButton deny = new ToggleButton("Trừ quyền");
		grant.setId("add-permission-grant");
		deny.setId("add-permission-deny");
		grant.setToggleGroup(kind);
		deny.setToggleGroup(kind);
		grant.setSelected(true);
		grant.getStyleClass().add(Styles.LEFT_PILL);
		deny.getStyleClass().add(Styles.RIGHT_PILL);
		kind.selectedToggleProperty().addListener((obs, old, value) -> {
			if (value == null) {
				old.setSelected(true);
			}
		});
		Label hint = StaffParts.note("");
		Label error = Ui.label("", "ob-field-error");
		error.setId("add-permission-error");
		error.setWrapText(true);
		Ui.show(false, error);
		Runnable update = () -> {
			Permission selected = permission.selectedValue();
			boolean chain = selected != null && !selected.storeScoped();
			String keep = scope.selectedValue();
			scope.getItems().setAll(scopes(chain));
			scope.select(keep);
			if (scope.getValue() == null) {
				scope.getSelectionModel().select(0);
			}
			hint.setText(selected == null ? "" : StaffParts.scopeHint(selected) + ". Trừ quyền thắng mọi vai trò.");
		};
		permission.valueProperty().addListener((obs, old, value) -> update.run());
		update.run();
		Button add = Ui.button("Thêm quyền lẻ", Icons.ADD);
		add.setId("add-permission-button");
		add.setOnAction(e -> {
			String problem = draft.addAdjustment(permission.selectedValue(), scope.selectedValue(),
					grant.isSelected());
			error.setText(problem == null ? "" : problem);
			Ui.show(problem != null, error);
			if (problem == null) {
				changed();
			}
		});
		HBox.setHgrow(permission, Priority.ALWAYS);
		HBox top = Ui.row(Ui.SPACE_2, permission);
		HBox bottom = Ui.row(Ui.SPACE_2, scope, new HBox(grant, deny), Ui.spacer(), add);
		VBox box = new VBox(Ui.SPACE_1, top, bottom, hint, error);
		box.getStyleClass().add("ob-card");
		return box;
	}

	// ---------------------------------------------------------------- lưu, đóng

	private void save() {
		if (busy || !draft.isDirty()) {
			return;
		}
		busy = true;
		save.setDisable(true);
		String employeeId = draft.employeeId();
		var request = draft.request();
		Tasks.call(() -> ClientContext.api().updateEmployeeAccess(employeeId, request)).disable(close)
				.onSuccess(result -> {
					busy = false;
					saved = true;
					serverEffective = result.effective();
					draft.reset(result);
					Ui.show(false, errorBox);
					render();
					Toasts.success("Đã lưu phân quyền của " + result.employeeName());
				}).onError(error -> {
					busy = false;
					showError(error);
					render();
				}).start();
	}

	private void showError(Throwable error) {
		AccessErrors.Explained explained = AccessErrors.explain(error);
		Label message = Ui.label(explained.message(), "text-strong");
		message.setWrapText(true);
		message.setId("access-error-message");
		VBox texts = new VBox(Ui.SPACE_1, message);
		if (explained.hint() != null) {
			Label hint = StaffParts.note(explained.hint());
			hint.setId("access-error-hint");
			texts.getChildren().add(hint);
		}
		HBox.setHgrow(texts, Priority.ALWAYS);
		HBox box = new HBox(Ui.SPACE_2, Icons.of(Icons.ERROR, 18), texts);
		box.getStyleClass().addAll("ob-callout", "danger");
		errorBox.getChildren().setAll(box);
		Ui.show(true, errorBox);
	}

	private boolean confirmClose() {
		if (busy) {
			return false;
		}
		return !draft.isDirty() || Dialogs.confirmDanger(dialog.getDialogPane(), "Chưa lưu",
				"Bỏ các thay đổi phân quyền chưa lưu?", null, "Bỏ thay đổi");
	}
}
