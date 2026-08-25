package com.omegabook.fx.screens.staff;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.Callable;

import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.staff.RoleDto;
import com.omegabook.common.dto.staff.RoleRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PermissionGroup;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;

import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.Tooltip;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;

/**
 * Vai trò và quyền (thay {@code RoleManagement_GUI}): danh sách vai trò bên trái, ma trận quyền của vai trò đang chọn
 * bên phải, chia theo nhóm, có ô tìm và "chọn cả nhóm". Ô khoá hiện rõ lí do: vai trò Quản trị (luôn đủ quyền), chỉ
 * xem (không có "Quản lý vai trò"), hoặc quyền bạn chưa có ở mọi cửa hàng (server chỉ cho thêm quyền mình có ở mọi
 * nơi). Sửa nhiều vai trò rồi "Lưu thay đổi" một lần. Thẻ thứ hai là nhật ký phân quyền.
 */
public final class RolesView extends BorderPane {

	private final boolean canManage = ClientContext.can(Permission.ROLE_MANAGE);
	private volatile List<String> storeIds = List.of();
	private final PermissionMatrix matrix = new PermissionMatrix(canManage,
			p -> AccessMath.holdsEverywhere(ClientContext.access(), p, storeIds));
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final Opener opener = new Opener();

	private final ListView<RoleDto> roleList = new ListView<>();
	private final StackPane matrixSlot = new StackPane();
	private final TextField search = new TextField();
	private final Label status = new Label();
	private final Button add = Ui.primary("Thêm vai trò", Icons.ADD);
	private final Button rename = Ui.button("Sửa tên", Icons.EDIT);
	private final Button delete = Ui.danger("Xoá", Icons.DELETE);
	private final Button discard = Ui.button("Bỏ thay đổi", Icons.CLOSE);
	private final Button save = Ui.primary("Lưu thay đổi", Icons.SAVE);
	private final Button reload = Ui.iconButton(Icons.REFRESH, "Tải lại (F5)");

	private final Map<Permission, CheckBox> boxes = new EnumMap<>(Permission.class);
	private final Map<Permission, HBox> rows = new EnumMap<>(Permission.class);
	private final Map<PermissionGroup, CheckBox> groupBoxes = new EnumMap<>(PermissionGroup.class);
	private final Map<PermissionGroup, Label> groupCounts = new EnumMap<>(PermissionGroup.class);
	private final Map<PermissionGroup, List<Permission>> shownGroups = new EnumMap<>(PermissionGroup.class);
	private Label roleTitle;
	private Label roleMeta;
	private boolean updating;
	private int loadRequest;

	public RolesView() {
		StaffStyles.apply(this);
		setId("roles-view");
		getStyleClass().add("ob-page");

		Label title = Ui.label("Vai trò và quyền", "ob-page-title");
		VBox titles = new VBox(2, title, Ui.label(canManage
				? "Tích quyền cho từng vai trò rồi bấm \"Lưu thay đổi\". Chỉ thêm được quyền mà bạn có ở mọi cửa hàng."
				: "Chỉ xem: cần quyền \"" + Permission.ROLE_MANAGE.displayName() + "\" để sửa vai trò.",
				"ob-page-subtitle"));
		HBox header = new HBox(Ui.SPACE_2, titles);
		header.getStyleClass().add("ob-page-header");

		TabPane tabs = new TabPane();
		tabs.setId("roles-tabs");
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getStyleClass().add("ob-tabs");
		Tab matrixTab = new Tab("Vai trò và quyền", matrixPane());
		matrixTab.setId("tab-roles");
		tabs.getTabs().add(matrixTab);
		if (canManage) {
			StackPane auditSlot = new StackPane();
			Tab audit = new Tab("Nhật ký phân quyền", auditSlot);
			audit.setId("tab-audit");
			tabs.getTabs().add(audit);
			tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, tab) -> {
				if (tab == audit && auditSlot.getChildren().isEmpty()) {
					auditSlot.getChildren().add(new AuditView());
				}
			});
		}
		VBox.setVgrow(tabs, Priority.ALWAYS);
		VBox page = new VBox(header, tabs);
		page.setFillWidth(true);
		setCenter(page);
		setOnKeyPressed(e -> {
			if (e.getCode() == javafx.scene.input.KeyCode.F5) {
				reload.fire();
				e.consume();
			}
		});
		busy.addListener((obs, old, value) -> refreshCells());
		load(null);
	}

	// ---------------------------------------------------------------- dựng

	private Node matrixPane() {
		roleList.setId("role-list");
		roleList.getStyleClass().add("ob-role-list");
		roleList.setCellFactory(list -> new RoleCell());
		roleList.setPrefWidth(270);
		roleList.setPlaceholder(Skeleton.lines(5, 220));
		roleList.getSelectionModel().selectedItemProperty().addListener((obs, old, role) -> renderMatrix());

		add.setId("role-add");
		rename.setId("role-rename");
		delete.setId("role-delete");
		add.setOnAction(e -> createRole());
		rename.setOnAction(e -> renameRole());
		delete.setOnAction(e -> deleteRole());
		HBox roleButtons = new HBox(Ui.SPACE_2, add, rename, delete);
		Ui.show(canManage, roleButtons);
		VBox left = new VBox(Ui.SPACE_3, Ui.label("Vai trò", "ob-section-title"), roleList, roleButtons);
		VBox.setVgrow(roleList, Priority.ALWAYS);
		Card leftCard = new Card();
		leftCard.body(left, true);
		leftCard.setMinWidth(280);
		leftCard.setMaxWidth(320);

		search.setId("permission-search");
		search.setPromptText("Tìm quyền theo tên, nhóm hoặc mã");
		search.textProperty().addListener((obs, old, text) -> renderMatrix());
		search.setPrefWidth(320);

		roleTitle = Ui.label("", "ob-doc-id");
		roleTitle.setId("role-title");
		roleMeta = Ui.label("", "ob-doc-sub");
		roleMeta.setId("role-meta");
		HBox top = new HBox(Ui.SPACE_3, new VBox(2, roleTitle, roleMeta), Ui.spacer(), search);
		top.setAlignment(Pos.CENTER_LEFT);

		ScrollPane scroll = new ScrollPane(matrixSlot);
		scroll.setFitToWidth(true);
		scroll.getStyleClass().add("edge-to-edge");
		VBox.setVgrow(scroll, Priority.ALWAYS);

		status.setId("roles-status");
		status.getStyleClass().add("ob-note");
		discard.setId("roles-discard");
		save.setId("roles-save");
		reload.setId("roles-reload");
		discard.setOnAction(e -> discardAll());
		save.setOnAction(e -> saveAll());
		reload.setOnAction(e -> reloadAsked());
		HBox footer = new HBox(Ui.SPACE_2, status, Ui.spacer(), reload, discard, save);
		footer.setAlignment(Pos.CENTER_LEFT);
		footer.getStyleClass().add("ob-drawer-footer");
		Ui.show(canManage, discard, save);

		VBox right = new VBox(Ui.SPACE_3, top, scroll, footer);
		Card rightCard = new Card();
		rightCard.body(right, true);
		HBox.setHgrow(rightCard, Priority.ALWAYS);

		add.disableProperty().bind(busy);
		rename.disableProperty().bind(busy.or(roleList.getSelectionModel().selectedItemProperty().isNull()));
		delete.disableProperty().bind(busy.or(roleList.getSelectionModel().selectedItemProperty().isNull()));
		reload.disableProperty().bind(busy);

		HBox box = new HBox(Ui.SPACE_4, leftCard, rightCard);
		box.setPadding(new javafx.geometry.Insets(Ui.SPACE_3, 0, 0, 0));
		return box;
	}

	private final class RoleCell extends ListCell<RoleDto> {
		@Override
		protected void updateItem(RoleDto role, boolean empty) {
			super.updateItem(role, empty);
			setText(null);
			if (empty || role == null) {
				setGraphic(null);
				setId(null);
				return;
			}
			setId("role-" + role.roleId());
			boolean dirty = matrix.isDirty(role.roleId());
			Label name = Ui.label(role.name() + (dirty ? " •" : ""), "ob-role-name");
			String count = role.admin() ? "Mọi quyền"
					: matrix.permissionsOf(role.roleId()).size() + " quyền";
			Label meta = Ui.label(count + " · " + role.assignmentCount() + " phân công"
					+ (dirty ? " · chưa lưu" : ""), "ob-role-meta");
			HBox item = new HBox(Ui.SPACE_2, new VBox(2, name, meta), Ui.spacer());
			item.setAlignment(Pos.CENTER_LEFT);
			if (role.admin()) {
				Node lock = Icons.of(Icons.LOCK);
				Tooltip.install(lock, new Tooltip("Vai trò Quản trị luôn có mọi quyền, không sửa được"));
				item.getChildren().add(lock);
			}
			item.getStyleClass().add("ob-role-item");
			setGraphic(item);
		}
	}

	private RoleDto selected() {
		return roleList.getSelectionModel().getSelectedItem();
	}

	private void renderMatrix() {
		boxes.clear();
		rows.clear();
		groupBoxes.clear();
		groupCounts.clear();
		shownGroups.clear();
		RoleDto role = selected();
		if (role == null) {
			roleTitle.setText("");
			roleMeta.setText("");
			matrixSlot.getChildren().setAll(new EmptyState(Icons.KEY, "Chọn một vai trò",
					"Chọn vai trò ở bên trái để xem và sửa các quyền."));
			refreshStatus();
			return;
		}
		roleTitle.setText(role.name());
		roleMeta.setText((role.description() == null || role.description().isBlank() ? "" : role.description() + " · ")
				+ role.assignmentCount() + " phân công");
		VBox list = new VBox();
		list.getStyleClass().add("ob-matrix");
		list.setId("permission-matrix");
		if (role.admin()) {
			list.getChildren().add(StaffParts.callout(Icons.LOCK,
					"Quản trị hệ thống luôn có mọi quyền ở mọi cửa hàng; vai trò này không sửa hay xoá được.", Tone.INFO));
		} else if (!canManage) {
			list.getChildren().add(StaffParts.callout(Icons.INFO,
					"Chỉ xem: cần quyền \"" + Permission.ROLE_MANAGE.displayName() + "\" để sửa vai trò.", Tone.INFO));
		}
		List<PermissionMatrix.Group> groups = PermissionMatrix.groups(search.getText());
		for (PermissionMatrix.Group group : groups) {
			list.getChildren().add(groupNode(role, group));
		}
		if (groups.isEmpty()) {
			list.getChildren().add(new EmptyState(Icons.SEARCH, "Không có quyền nào khớp", "Thử từ khoá khác."));
		}
		matrixSlot.getChildren().setAll(list);
		refreshCells();
	}

	private Node groupNode(RoleDto role, PermissionMatrix.Group group) {
		shownGroups.put(group.group(), group.permissions());
		CheckBox all = new CheckBox();
		all.setId("group-" + group.group().name());
		all.setTooltip(new Tooltip("Chọn hoặc bỏ cả nhóm (các quyền đang hiện)"));
		all.setOnAction(e -> toggleGroup(group));
		groupBoxes.put(group.group(), all);
		Label count = Ui.label("", "ob-perm-group-count");
		count.setId("group-count-" + group.group().name());
		groupCounts.put(group.group(), count);
		HBox header = new HBox(Ui.SPACE_3, all, Ui.label(group.group().displayName(), "ob-perm-group-title"),
				Ui.spacer(), count);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("ob-perm-group-header");
		VBox box = new VBox(header);
		box.getStyleClass().add("ob-perm-group");
		for (Permission permission : group.permissions()) {
			box.getChildren().add(permissionRow(role, permission));
		}
		return box;
	}

	private Node permissionRow(RoleDto role, Permission permission) {
		CheckBox check = new CheckBox();
		check.setId("perm-" + permission.name());
		check.setOnAction(e -> {
			if (updating) {
				return;
			}
			RoleDto current = selected();
			if (current == null || !matrix.set(current.roleId(), permission, check.isSelected())) {
				check.setSelected(current != null && matrix.has(current.roleId(), permission));
				return;
			}
			afterEdit();
		});
		boxes.put(permission, check);
		Label name = Ui.label(permission.displayName(), "ob-perm-name");
		Label code = Ui.label(permission.name(), "ob-perm-code");
		Label scope = StaffParts.scopePill(permission);
		HBox flag = new HBox();
		flag.getStyleClass().add("ob-perm-flag");
		flag.setId("flag-" + permission.name());
		HBox row = new HBox(Ui.SPACE_3, check, new VBox(1, name, code), Ui.spacer(), flag, scope);
		row.getStyleClass().add("ob-perm-row");
		row.setId("row-" + permission.name());
		row.setOnMouseClicked(e -> {
			if (e.getTarget() != check && !check.isDisabled()) {
				check.fire();
			}
		});
		Tooltip.install(row, new Tooltip(StaffParts.scopeHint(permission)));
		rows.put(permission, row);
		return row;
	}

	/** Cập nhật mọi ô theo ma trận (không dựng lại). */
	private void refreshCells() {
		RoleDto role = selected();
		if (role == null) {
			refreshStatus();
			return;
		}
		updating = true;
		try {
			String id = role.roleId();
			boxes.forEach((permission, check) -> {
				PermissionMatrix.Lock lock = matrix.lock(id, permission);
				check.setSelected(role.admin() || matrix.has(id, permission));
				check.setDisable(lock != PermissionMatrix.Lock.NONE || busy.get());
				HBox row = rows.get(permission);
				row.getStyleClass().removeAll("changed", "locked");
				if (matrix.changed(id, permission)) {
					row.getStyleClass().add("changed");
				}
				if (lock != PermissionMatrix.Lock.NONE) {
					row.getStyleClass().add("locked");
				}
				HBox flag = (HBox) row.lookup("#flag-" + permission.name());
				flag.getStyleClass().remove("not-held");
				flag.getChildren().clear();
				if (lock == PermissionMatrix.Lock.NOT_HELD) {
					flag.getStyleClass().add("not-held");
					flag.getChildren().addAll(Icons.of(Icons.LOCK), new Label("Bạn chưa có ở mọi cửa hàng"));
				} else if (matrix.changed(id, permission)) {
					flag.getChildren().add(new Label(matrix.has(id, permission) ? "Thêm, chưa lưu" : "Bỏ, chưa lưu"));
				}
			});
			groupBoxes.forEach((group, check) -> {
				List<Permission> permissions = shownGroups.get(group);
				PermissionMatrix.GroupState state = role.admin() ? PermissionMatrix.GroupState.ALL
						: matrix.state(id, permissions);
				check.setIndeterminate(state == PermissionMatrix.GroupState.SOME);
				check.setSelected(state == PermissionMatrix.GroupState.ALL);
				boolean editable = permissions.stream()
						.anyMatch(p -> matrix.lock(id, p) == PermissionMatrix.Lock.NONE);
				check.setDisable(!editable || busy.get());
				long on = role.admin() ? permissions.size() : permissions.stream().filter(p -> matrix.has(id, p)).count();
				groupCounts.get(group).setText(on + "/" + permissions.size() + " quyền");
			});
		} finally {
			updating = false;
		}
		refreshStatus();
	}

	private void toggleGroup(PermissionMatrix.Group group) {
		RoleDto role = selected();
		if (updating || role == null) {
			return;
		}
		boolean select = matrix.state(role.roleId(), group.permissions()) != PermissionMatrix.GroupState.ALL;
		int changed = matrix.setAll(role.roleId(), group.permissions(), select);
		long skipped = select ? matrix.notHeld(role.roleId(), group.permissions()) : 0;
		if (changed == 0 && select) {
			// Không thêm được gì (mọi ô còn lại bị khoá): bỏ chọn những ô đang tích được.
			matrix.setAll(role.roleId(), group.permissions(), false);
		}
		if (skipped > 0) {
			Toasts.info("Bỏ qua " + skipped + " quyền bạn chưa có ở mọi cửa hàng");
		}
		afterEdit();
	}

	private void afterEdit() {
		refreshCells();
		roleList.refresh();
	}

	private void refreshStatus() {
		int dirty = matrix.dirtyRoles().size();
		status.setText(busy.get() ? "Đang làm việc với server..."
				: dirty > 0 ? "Có " + dirty + " vai trò thay đổi chưa lưu"
						: canManage ? "Chỉ thêm được quyền mà bạn có ở mọi cửa hàng." : "Chỉ xem");
		discard.setDisable(busy.get() || dirty == 0);
		save.setDisable(busy.get() || dirty == 0);
	}

	// ---------------------------------------------------------------- nạp

	private void load(String selectId) {
		int request = ++loadRequest;
		Tasks.call(() -> new Object[] { api().roles(), api().stores() }).busy(busy).onSuccess(result -> {
			if (request != loadRequest) {
				return;
			}
			@SuppressWarnings("unchecked")
			List<RoleDto> roles = (List<RoleDto>) result[0];
			@SuppressWarnings("unchecked")
			List<StoreDto> stores = (List<StoreDto>) result[1];
			storeIds = Staff.ids(stores);
			matrix.setRoles(roles);
			showRoles(selectId);
		}).onError(error -> {
			if (request == loadRequest) {
				roleList.setPlaceholder(new EmptyState(Icons.OFFLINE, "Không tải được vai trò", Toasts.message(error)));
				Toasts.error("Không tải được vai trò: ", error);
			}
		}).onFinally(this::refreshCells).start();
	}

	private void showRoles(String selectId) {
		String keep = selectId != null ? selectId : selected() == null ? null : selected().roleId();
		roleList.getItems().setAll(matrix.roles());
		roleList.setPlaceholder(new EmptyState(Icons.EMPTY, "Chưa có vai trò", null));
		RoleDto target = keep == null ? null : matrix.role(keep);
		if (target == null && !roleList.getItems().isEmpty()) {
			target = roleList.getItems().get(0);
		}
		if (target != null) {
			RoleDto pick = target;
			roleList.getItems().stream().filter(r -> r.roleId().equals(pick.roleId())).findFirst()
					.ifPresent(r -> roleList.getSelectionModel().select(r));
		}
		renderMatrix();
		roleList.refresh();
	}

	private void reloadAsked() {
		if (matrix.isDirty() && !Dialogs.confirmDanger(this, "Tải lại", "Bỏ các thay đổi quyền chưa lưu?",
				"Các vai trò đang sửa sẽ trở về như trên server.", "Bỏ thay đổi")) {
			return;
		}
		load(null);
	}

	private void discardAll() {
		if (!matrix.isDirty()) {
			return;
		}
		if (!Dialogs.confirmDanger(this, "Bỏ thay đổi", "Bỏ các thay đổi quyền chưa lưu?",
				"Có " + matrix.dirtyRoles().size() + " vai trò sẽ trở về như trên server.", "Bỏ thay đổi")) {
			return;
		}
		matrix.discardAll();
		afterEdit();
	}

	/** Còn thay đổi chưa lưu không (để khung hỏi trước khi đóng màn hình, và cho test). */
	public boolean hasUnsavedChanges() {
		return matrix.isDirty();
	}

	// ---------------------------------------------------------------- lưu

	private record SaveResult(List<RoleDto> saved, RoleDto failed, Throwable error) {
	}

	private void saveAll() {
		if (busy.get() || !matrix.isDirty()) {
			return;
		}
		List<RoleRequestFor> requests = new ArrayList<>();
		for (RoleDto role : matrix.dirtyRoles()) {
			requests.add(new RoleRequestFor(role, new RoleRequest(role.name(), role.description(),
					matrix.permissionsOf(role.roleId()))));
		}
		Tasks.call(() -> {
			List<RoleDto> saved = new ArrayList<>();
			for (RoleRequestFor request : requests) {
				try {
					saved.add(api().updateRole(request.role().roleId(), request.request()));
				} catch (Exception e) {
					return new SaveResult(saved, request.role(), e);
				}
			}
			return new SaveResult(saved, null, null);
		}).busy(busy).onSuccess(result -> {
			result.saved().forEach(matrix::saved);
			showRoles(null);
			if (result.failed() == null) {
				Toasts.success("Đã lưu quyền của " + result.saved().size() + " vai trò");
				return;
			}
			AccessErrors.Explained explained = AccessErrors.explain(result.error());
			String done = result.saved().isEmpty() ? ""
					: "\n(đã lưu: " + String.join(", ", result.saved().stream().map(RoleDto::name).toList()) + ")";
			Dialogs.warning(this, "Không lưu được quyền",
					"Vai trò \"" + result.failed().name() + "\": " + explained.text() + done);
		}).errorPrefix("Không lưu được quyền: ").onFinally(this::refreshCells).start();
		refreshCells();
	}

	private record RoleRequestFor(RoleDto role, RoleRequest request) {
	}

	// ---------------------------------------------------------------- thêm, sửa, xoá vai trò

	private void createRole() {
		if (busy.get()) {
			return;
		}
		opener.run(() -> {
			TextField name = new TextField();
			name.setId("role-name");
			TextArea description = new TextArea();
			description.setId("role-description");
			description.setPrefRowCount(3);
			description.setWrapText(true);
			List<Choice<String>> copies = new ArrayList<>();
			copies.add(new Choice<>("Không sao chép (vai trò trống)", null));
			matrix.roles().stream().filter(r -> !r.admin())
					.forEach(r -> copies.add(new Choice<>(r.name(), r.roleId())));
			ChoiceField<String> copy = new ChoiceField<>(copies);
			copy.setId("role-copy");
			copy.setMaxWidth(Double.MAX_VALUE);
			Form form = new Form(1);
			form.add("Tên vai trò", name).required().check(() -> name.getText().strip().length() > 100
					? "Tên vai trò tối đa 100 kí tự" : null);
			form.add("Mô tả", description).check(() -> description.getText().length() > 500
					? "Mô tả tối đa 500 kí tự" : null);
			form.add("Sao chép quyền từ", copy).hint("Chỉ chép những quyền bạn có ở mọi cửa hàng.");
			VBox content = new VBox(Ui.SPACE_3, form);
			content.setPrefWidth(460);
			long[] skipped = new long[1];
			FormDialog<RoleDto> dialog = FormDialog.create(this, "Thêm vai trò", StaffStyles.apply(content),
					"Thêm vai trò", () -> {
						if (name.getText().isBlank()) {
							return form.invalid(name, "Tên vai trò không được để trống");
						}
						if (!form.validate()) {
							return null;
						}
						Set<Permission> permissions = EnumSet.noneOf(Permission.class);
						String from = copy.selectedValue();
						if (from != null) {
							Set<Permission> source = matrix.role(from) == null ? Set.of()
									: matrix.role(from).permissions();
							for (Permission p : source) {
								if (AccessMath.holdsEverywhere(ClientContext.access(), p, storeIds)) {
									permissions.add(p);
								}
							}
							skipped[0] = source.size() - permissions.size();
						}
						RoleRequest request = new RoleRequest(name.getText().strip(),
								description.getText().isBlank() ? null : description.getText().strip(), permissions);
						return () -> api().createRole(request);
					});
			dialog.dialog().getDialogPane().setId("role-dialog");
			Optional<RoleDto> created = dialog.dialog().showAndWait();
			created.ifPresent(role -> {
				matrix.saved(role);
				showRoles(role.roleId());
				Toasts.success("Đã thêm vai trò " + role.name() + ". Tích các quyền cho vai trò rồi bấm lưu.");
				if (skipped[0] > 0) {
					Toasts.info("Bỏ qua " + skipped[0] + " quyền bạn chưa có ở mọi cửa hàng");
				}
			});
		});
	}

	private void renameRole() {
		RoleDto role = selected();
		if (role == null || busy.get()) {
			return;
		}
		if (role.admin()) {
			Dialogs.info(this, "Sửa vai trò", AccessErrors.hint(com.omegabook.common.error.ApiErrorCode.ADMIN_ROLE_LOCKED));
			return;
		}
		opener.run(() -> {
			TextField name = new TextField(role.name());
			name.setId("role-name");
			TextArea description = new TextArea(role.description() == null ? "" : role.description());
			description.setId("role-description");
			description.setPrefRowCount(3);
			description.setWrapText(true);
			Form form = new Form(1);
			form.add("Tên vai trò", name).required();
			form.add("Mô tả", description);
			VBox content = new VBox(Ui.SPACE_3, form);
			if (matrix.isDirty(role.roleId())) {
				content.getChildren().add(StaffParts.callout(Icons.INFO,
						"Chỉ đổi tên và mô tả; các quyền đang sửa của vai trò này vẫn chờ \"Lưu thay đổi\".", Tone.INFO));
			}
			content.setPrefWidth(460);
			FormDialog<RoleDto> dialog = FormDialog.create(this, "Sửa vai trò " + role.roleId(),
					StaffStyles.apply(content), "Lưu", () -> {
						if (name.getText().isBlank()) {
							return form.invalid(name, "Tên vai trò không được để trống");
						}
						RoleRequest request = new RoleRequest(name.getText().strip(),
								description.getText().isBlank() ? null : description.getText().strip(),
								role.permissions());
						Callable<RoleDto> call = () -> api().updateRole(role.roleId(), request);
						return call;
					});
			dialog.dialog().getDialogPane().setId("role-dialog");
			dialog.dialog().showAndWait().ifPresent(saved -> {
				Set<Permission> pending = matrix.isDirty(role.roleId()) ? matrix.permissionsOf(role.roleId()) : null;
				matrix.saved(saved);
				if (pending != null) {
					for (Permission p : Permission.values()) {
						matrix.set(saved.roleId(), p, pending.contains(p));
					}
				}
				showRoles(saved.roleId());
				Toasts.success("Đã lưu vai trò " + saved.name());
			});
		});
	}

	private void deleteRole() {
		RoleDto role = selected();
		if (role == null || busy.get()) {
			return;
		}
		if (role.admin()) {
			Dialogs.info(this, "Xoá vai trò", AccessErrors.hint(com.omegabook.common.error.ApiErrorCode.ADMIN_ROLE_LOCKED));
			return;
		}
		if (role.assignmentCount() > 0) {
			Dialogs.warning(this, "Xoá vai trò", "Vai trò \"" + role.name() + "\" đang có " + role.assignmentCount()
					+ " phân công. Hãy gỡ vai trò khỏi các nhân viên trước khi xoá.");
			return;
		}
		if (!Dialogs.confirmDanger(this, "Xoá vai trò", "Xoá vai trò \"" + role.name() + "\"?",
				"Thao tác này không hoàn tác được.", "Xoá vai trò")) {
			return;
		}
		Tasks.run(() -> api().deleteRole(role.roleId())).busy(busy).onSuccess(v -> {
			matrix.remove(role.roleId());
			roleList.getSelectionModel().clearSelection();
			showRoles(null);
			Toasts.success("Đã xoá vai trò " + role.name());
		}).onError(error -> AccessErrors.report(this, "Không xoá được vai trò", error)).onFinally(this::refreshCells)
				.start();
	}

	private static com.omegabook.client.api.OmegaBookApi api() {
		return ClientContext.api();
	}

	/** Cho test. */
	PermissionMatrix matrix() {
		return matrix;
	}
}
