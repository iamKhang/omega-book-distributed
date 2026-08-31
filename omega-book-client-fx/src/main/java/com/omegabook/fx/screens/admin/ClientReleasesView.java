package com.omegabook.fx.screens.admin;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import com.omegabook.client.format.Formats;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.release.ClientPlatformPolicyDto;
import com.omegabook.common.dto.release.ClientReleaseAuditDto;
import com.omegabook.common.dto.release.ClientReleaseDetailDto;
import com.omegabook.common.dto.release.ClientReleaseDto;
import com.omegabook.common.dto.release.ClientReleaseOverviewDto;
import com.omegabook.common.dto.release.ClientUsageDto;
import com.omegabook.common.enums.ClientReleaseStatus;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.release.ClientVersion;
import com.omegabook.common.release.ReleaseBundle;
import com.omegabook.common.release.ReleasePlatform;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.screens.staff.StaffParts;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.FileDialogs;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Columns;

import atlantafx.base.theme.Styles;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.collections.FXCollections;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Dialog;
import javafx.scene.control.Label;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.SplitPane;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.layout.BorderPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Quản trị hệ thống › Phiên bản máy quầy (quyền {@link Permission#CLIENT_RELEASE_MANAGE}): tải gói phát hành lên (máy
 * chủ kiểm tra bản kê, SHA-256 từng file, chữ ký), phát hành, thu hồi, xoá bản nháp; phiên bản tối thiểu theo nền tảng;
 * số máy đang đăng nhập theo phiên bản; nhật ký.
 */
public final class ClientReleasesView extends BorderPane {

	static final int HISTORY_PAGE_SIZE = 50;

	private final TableView<ClientReleaseDto> releases = new TableView<>();
	private final VBox detail = new VBox(Ui.SPACE_3);
	private final TableView<ClientPlatformPolicyDto> platforms = new TableView<>();
	private final TableView<ClientUsageDto> usage = new TableView<>();
	private final TableView<ClientReleaseAuditDto> history = new TableView<>();
	private final Label keyInfo = Ui.label("", "ob-note");
	private final Button upload = Ui.primary("Tải gói phát hành lên", Icons.UPLOAD);
	private final Button refresh = Ui.button("Làm mới", Icons.REFRESH);
	private final Button setMinimum = Ui.button("Đặt phiên bản tối thiểu", Icons.EDIT);
	private final Button previous = Ui.iconButton(Icons.PREVIOUS, "Trang trước");
	private final Button next = Ui.iconButton(Icons.NEXT, "Trang sau");
	private final Label pageInfo = Ui.label("", "ob-note");
	private final BooleanProperty busy = new SimpleBooleanProperty();
	private final TabPane tabs = new TabPane();
	private ClientReleaseOverviewDto overview;
	private ClientReleaseDetailDto shown;
	private Long selectAfterLoad;
	private int historyPage;
	private int loads;

	public ClientReleasesView() {
		AdminStyles.apply(this);
		setId("client-releases-view");
		getStyleClass().add("ob-page");

		VBox titles = new VBox(2, Ui.label("Phiên bản máy quầy", "ob-page-title"), Ui.label(
				"Máy chủ phát bản mới, máy quầy tự cập nhật khi mở lại ứng dụng", "ob-page-subtitle"));
		upload.setId("release-upload");
		refresh.setId("release-refresh");
		upload.setOnAction(e -> chooseAndUpload());
		refresh.setOnAction(e -> load());
		upload.disableProperty().bind(busy);
		HBox header = new HBox(Ui.SPACE_2, titles, Ui.spacer(), refresh, upload);
		header.setAlignment(Pos.CENTER_LEFT);
		header.getStyleClass().add("ob-page-header");
		keyInfo.setId("release-key");

		releases.setId("release-table");
		releases.getStyleClass().addAll("ob-table", Styles.STRIPED);
		releases.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		releases.getColumns().setAll(List.of(Columns.text("Nền tảng", r -> platformName(r.platform()), 150),
				Columns.text("Phiên bản", ClientReleaseDto::version, 110),
				Columns.badge("Trạng thái", ClientReleaseDto::status, ClientReleasesView::tone, 130),
				Columns.text("Chữ ký", r -> signatureText(r.signature()), 130),
				Columns.text("Dung lượng", r -> r.fileCount() + " file · " + size(r.totalBytes()), 150),
				Columns.dateTime("Tải lên lúc", ClientReleaseDto::uploadedAt),
				Columns.dateTime("Phát hành lúc", ClientReleaseDto::publishedAt)));
		releases.setPlaceholder(new EmptyState(Icons.EMPTY, "Chưa có bản phát hành nào",
				"Tạo gói bằng lệnh release-bundle (docs/phat-trien.md) rồi bấm \"Tải gói phát hành lên\""));
		releases.getSelectionModel().selectedItemProperty().addListener((obs, old, row) -> openDetail(row));
		detail.setId("release-detail");
		detail.getStyleClass().add("ob-doc");
		detail.getChildren().setAll(StaffParts.note("Chọn một bản phát hành để xem chi tiết"));
		ScrollPane detailScroll = new ScrollPane(detail);
		detailScroll.setFitToWidth(true);
		detailScroll.getStyleClass().add("edge-to-edge");
		SplitPane split = new SplitPane(releases, detailScroll);
		split.setDividerPositions(0.6);

		platforms.setId("platform-table");
		platforms.getStyleClass().addAll("ob-table", Styles.STRIPED);
		platforms.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		platforms.getColumns().setAll(List.of(Columns.text("Nền tảng", ClientPlatformPolicyDto::platformName, 180),
				Columns.text("Bản mới nhất", p -> orDash(p.latestVersion()), 120),
				Columns.text("Tối thiểu được đăng nhập", p -> p.minimumVersion() == null ? "Không giới hạn"
						: p.minimumVersion(), 180),
				Columns.dateTime("Đổi lúc", ClientPlatformPolicyDto::updatedAt),
				Columns.text("Người đổi", p -> StaffParts.text(p.updatedByName()), 160)));
		platforms.setPrefHeight(220);
		setMinimum.setId("release-set-minimum");
		setMinimum.setOnAction(e -> askMinimum());
		setMinimum.disableProperty().bind(busy.or(platforms.getSelectionModel().selectedItemProperty().isNull()));
		usage.setId("usage-table");
		usage.getStyleClass().addAll("ob-table", Styles.STRIPED);
		usage.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		usage.getColumns().setAll(List.of(Columns.text("Ứng dụng", u -> appName(u.app()), 160),
				Columns.text("Nền tảng", u -> u.platform() == null ? "Không rõ" : platformName(u.platform()), 160),
				Columns.text("Phiên bản", u -> u.version() == null ? "Không rõ" : u.version(), 120),
				Columns.integer("Số máy đang đăng nhập", ClientUsageDto::openSessions, 160),
				Columns.dateTime("Đăng nhập gần nhất", ClientUsageDto::lastLoginAt)));
		usage.setPlaceholder(new EmptyState(Icons.EMPTY, "Không có máy nào đang đăng nhập", null));
		VBox policyPane = new VBox(Ui.SPACE_3, StaffParts.sectionTitle("Phiên bản theo nền tảng"),
				StaffParts.note("Máy quầy JavaFX cũ hơn phiên bản tối thiểu không đăng nhập được, phải cập nhật trước."
						+ " Bản Swing cũ không bị kiểm tra."),
				platforms, Ui.row(Ui.SPACE_2, Ui.spacer(), setMinimum), StaffParts.sectionTitle("Máy đang đăng nhập"),
				usage);
		VBox.setVgrow(usage, Priority.ALWAYS);

		history.setId("release-history");
		history.getStyleClass().addAll("ob-table", Styles.STRIPED);
		history.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_FLEX_LAST_COLUMN);
		history.getColumns().setAll(List.of(Columns.dateTime("Lúc", ClientReleaseAuditDto::at),
				Columns.text("Người làm", a -> StaffParts.text(a.actorName()), 160),
				Columns.text("Nền tảng", a -> platformName(a.platform()), 140),
				Columns.text("Phiên bản", a -> orDash(a.version()), 100),
				Columns.text("Việc", a -> Formats.label(a.action()), 160),
				Columns.text("Chi tiết", ClientReleaseAuditDto::detail, 320)));
		history.setPlaceholder(new EmptyState(Icons.EMPTY, "Chưa có thay đổi nào", null));
		previous.setOnAction(e -> loadHistory(historyPage - 1));
		next.setOnAction(e -> loadHistory(historyPage + 1));
		previous.setDisable(true);
		next.setDisable(true);
		HBox pager = new HBox(Ui.SPACE_2, pageInfo, Ui.spacer(), previous, next);
		pager.setAlignment(Pos.CENTER_LEFT);
		VBox historyPane = new VBox(Ui.SPACE_3, history, pager);
		VBox.setVgrow(history, Priority.ALWAYS);

		Tab releasesTab = new Tab("Bản phát hành", split);
		Tab policyTab = new Tab("Nền tảng và máy quầy", policyPane);
		Tab historyTab = new Tab("Nhật ký", historyPane);
		releasesTab.setId("tab-releases");
		policyTab.setId("tab-platforms");
		historyTab.setId("tab-history");
		tabs.getTabs().setAll(releasesTab, policyTab, historyTab);
		tabs.setId("release-tabs");
		tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
		tabs.getSelectionModel().selectedItemProperty().addListener((obs, old, tab) -> {
			if (tab == historyTab) {
				loadHistory(0);
			} else if (tab == policyTab) {
				loadUsage();
			}
		});
		VBox page = new VBox(Ui.SPACE_2, header, keyInfo, tabs);
		VBox.setVgrow(tabs, Priority.ALWAYS);
		setCenter(page);
		load();
	}

	// ---------------------------------------------------------------- tải dữ liệu

	void load() {
		int request = ++loads;
		Tasks.call(() -> new Loaded(ClientContext.api().clientReleaseOverview(), ClientContext.api().clientReleases(null)))
				.busy(busy).onSuccess(loaded -> {
					if (request == loads) {
						show(loaded);
					}
				}).onError(error -> {
					releases.setPlaceholder(new EmptyState(Icons.OFFLINE, "Không tải được bản phát hành",
							Toasts.message(error)));
					Toasts.error("Không tải được bản phát hành: ", error);
				}).start();
	}

	private record Loaded(ClientReleaseOverviewDto overview, List<ClientReleaseDto> releases) {
	}

	private void show(Loaded loaded) {
		overview = loaded.overview();
		keyInfo.setText(overview.publicKeyFingerprint() == null
				? "Máy chủ chưa cấu hình khoá công khai (OMEGA_RELEASE_PUBLIC_KEY): tải gói lên được nhưng chưa phát hành"
						+ " được. Đặt khoá công khai rồi khởi động lại máy chủ."
				: "Khoá công khai của máy chủ: " + overview.publicKeyFingerprint() + " · gói tải lên tối đa "
						+ size(overview.maxBundleBytes())
						+ (overview.allowDevClients() ? " · bản dev được đăng nhập" : ""));
		platforms.setItems(FXCollections.observableArrayList(overview.platforms()));
		Long keep = selectAfterLoad != null ? selectAfterLoad : shown == null ? null : shown.release().releaseId();
		selectAfterLoad = null;
		releases.setItems(FXCollections.observableArrayList(loaded.releases()));
		if (keep != null) {
			loaded.releases().stream().filter(r -> r.releaseId() == keep).findFirst()
					.ifPresent(r -> releases.getSelectionModel().select(r));
		}
	}

	private void loadUsage() {
		Tasks.call(() -> ClientContext.api().clientUsage())
				.onSuccess(list -> usage.setItems(FXCollections.observableArrayList(list)))
				.onError(error -> Toasts.error("Không tải được số máy đang đăng nhập: ", error)).start();
	}

	private void loadHistory(int page) {
		Tasks.call(() -> ClientContext.api().clientReleaseHistory(page, HISTORY_PAGE_SIZE)).onSuccess(result -> {
			historyPage = page;
			showHistory(result);
		}).onError(error -> Toasts.error("Không tải được nhật ký: ", error)).start();
	}

	private void showHistory(PageResponse<ClientReleaseAuditDto> result) {
		history.setItems(FXCollections.observableArrayList(result.content()));
		previous.setDisable(historyPage <= 0);
		next.setDisable(!result.hasNext());
		pageInfo.setText(result.totalElements() == 0 ? "" : "Trang " + (historyPage + 1) + "/"
				+ Math.max(1, result.totalPages()) + " · " + result.totalElements() + " dòng");
	}

	private void openDetail(ClientReleaseDto row) {
		if (row == null) {
			shown = null;
			detail.getChildren().setAll(StaffParts.note("Chọn một bản phát hành để xem chi tiết"));
			return;
		}
		Tasks.call(() -> ClientContext.api().clientRelease(row.releaseId())).onSuccess(this::showDetail)
				.onError(error -> Toasts.error("Không tải được chi tiết: ", error)).start();
	}

	// ---------------------------------------------------------------- chi tiết

	void showDetail(ClientReleaseDetailDto value) {
		shown = value;
		ClientReleaseDto r = value.release();
		Label title = Ui.label(r.version() + " · " + platformName(r.platform()), "ob-doc-id");
		title.setId("release-title");
		HBox badges = new HBox(Ui.SPACE_2, badge(r.status()), signatureBadge(r.signature()));
		if (r.rollback()) {
			badges.getChildren().add(new com.omegabook.fx.ui.StatusBadge("Bản lùi cho " + String.join(", ",
					value.rollbackFrom()), Tone.WARNING));
		}
		badges.getStyleClass().add("ob-badge-row");

		HBox check = StaffParts.callout(r.signature() == ReleaseBundle.SignatureState.VERIFIED ? Icons.SUCCESS
				: Icons.WARNING, checkText(value), r.signature() == ReleaseBundle.SignatureState.VERIFIED ? Tone.SUCCESS
						: Tone.WARNING);
		check.setId("release-check");

		VBox info = StaffParts.section("Bản kê", line("Tạo lúc", Formats.dateTime(r.builtAt())),
				line("Jar chính", value.mainJar()), line("Số file", r.fileCount() + " (" + size(r.totalBytes()) + ")"),
				line("Tải lên", StaffParts.text(r.uploadedByName()) + " · " + Formats.dateTime(r.uploadedAt())),
				line("Phát hành", r.publishedAt() == null ? "Chưa" : StaffParts.text(r.publishedByName()) + " · "
						+ Formats.dateTime(r.publishedAt())));
		if (r.withdrawnAt() != null) {
			info.getChildren().add(line("Thu hồi", StaffParts.text(r.withdrawnByName()) + " · "
					+ Formats.dateTime(r.withdrawnAt()) + " · " + StaffParts.text(r.withdrawReason())));
		}
		Label notes = new Label(r.notes() == null || r.notes().isBlank() ? "Không có ghi chú" : r.notes());
		notes.setWrapText(true);
		notes.setId("release-notes");

		TableView<com.omegabook.common.dto.release.ClientReleaseFileDto> files = StaffParts.table("release-files",
				value.files(), List.of(Columns.text("File", com.omegabook.common.dto.release.ClientReleaseFileDto::path,
						260), Columns.text("Dung lượng", f -> size(f.size()), 90),
						Columns.text("SHA-256", f -> f.sha256().substring(0, 16) + "…", 150)), 8);

		Button publish = Ui.primary(r.status() == ClientReleaseStatus.WITHDRAWN ? "Phát hành lại" : "Phát hành",
				Icons.UPDATE);
		publish.setId("release-publish");
		publish.setOnAction(e -> publish(value));
		Button withdraw = Ui.danger("Thu hồi", Icons.CLOSE);
		withdraw.setId("release-withdraw");
		withdraw.setOnAction(e -> withdraw(value));
		Button delete = Ui.danger("Xoá bản nháp", Icons.DELETE);
		delete.setId("release-delete");
		delete.setOnAction(e -> delete(value));
		Ui.show(r.status() != ClientReleaseStatus.PUBLISHED, publish);
		Ui.show(r.status() == ClientReleaseStatus.PUBLISHED, withdraw);
		Ui.show(r.status() == ClientReleaseStatus.DRAFT && r.publishedAt() == null, delete);
		for (Button button : List.of(publish, withdraw, delete)) {
			button.disableProperty().bind(busy);
		}
		HBox actions = new HBox(Ui.SPACE_2, publish, withdraw, delete);

		detail.getChildren().setAll(title, badges, check, actions, info,
				StaffParts.section("Ghi chú phát hành", notes), StaffParts.section("File", files));
	}

	private static HBox line(String label, String value) {
		Label name = Ui.label(label, "ob-detail-label");
		name.setMinWidth(110);
		Label text = Ui.label(value == null ? "" : value, "ob-detail-value");
		text.setWrapText(true);
		HBox row = new HBox(Ui.SPACE_3, name, text);
		row.setAlignment(Pos.TOP_LEFT);
		return row;
	}

	/** Kết quả kiểm tra của máy chủ lúc tải lên. */
	static String checkText(ClientReleaseDetailDto value) {
		ClientReleaseDto r = value.release();
		String hashes = "Bản kê hợp lệ, SHA-256 của cả " + r.fileCount() + " file khớp.";
		return r.signature() == ReleaseBundle.SignatureState.VERIFIED
				? hashes + " Chữ ký đúng với khoá công khai " + value.publicKeyFingerprint() + "."
				: hashes + " Chữ ký chưa được máy chủ kiểm tra (chưa cấu hình khoá công khai): chưa phát hành được bản"
						+ " này.";
	}

	// ---------------------------------------------------------------- thao tác

	private void chooseAndUpload() {
		Path file = FileDialogs.openZip(this);
		if (file != null) {
			upload(file);
		}
	}

	/** Gửi gói lên máy chủ; xong thì chọn bản vừa tải. */
	void upload(Path file) {
		Toasts.info("Đang tải " + file.getFileName() + " lên máy chủ…");
		Tasks.call(() -> ClientContext.api().uploadClientRelease(file)).busy(busy).onSuccess(result -> {
			ClientReleaseDto r = result.release();
			Toasts.success("Đã tải lên " + r.version() + " (" + platformName(r.platform()) + "): "
					+ (r.signature() == ReleaseBundle.SignatureState.VERIFIED ? "chữ ký đúng" : "chưa kiểm tra chữ ký")
					+ ". Bấm \"Phát hành\" để máy quầy cập nhật.");
			selectAfterLoad = r.releaseId();
			tabs.getSelectionModel().select(0);
			load();
		}).onError(error -> Dialogs.error(this, "Gói phát hành không hợp lệ", error)).start();
	}

	private void publish(ClientReleaseDetailDto value) {
		ClientReleaseDto r = value.release();
		String platform = platformName(r.platform());
		if (!Dialogs.confirm(this, "Phát hành " + r.version() + "?", "Máy quầy " + platform
				+ " sẽ thấy phiên bản " + r.version() + " và tự cập nhật khi mở lại ứng dụng.",
				"Máy chủ kiểm tra lại SHA-256 của mọi file trước khi phát hành. Muốn lùi lại thì thu hồi rồi phát hành"
						+ " một bản số lớn hơn.",
				"Phát hành")) {
			return;
		}
		Tasks.call(() -> ClientContext.api().publishClientRelease(r.releaseId())).busy(busy).onSuccess(result -> {
			Toasts.success("Đã phát hành " + r.version() + " cho " + platform);
			load();
		}).onError(error -> Dialogs.error(this, "Chưa phát hành được", error)).start();
	}

	private void withdraw(ClientReleaseDetailDto value) {
		ClientReleaseDto r = value.release();
		Optional<String> reason = Dialogs.askReason(this, "Thu hồi " + r.version() + "?",
				"Máy chưa cài sẽ không cài bản này nữa; máy đã cài vẫn giữ tới khi có bản mới hơn.");
		if (reason.isEmpty() || reason.get().isBlank()) {
			return;
		}
		Tasks.call(() -> ClientContext.api().withdrawClientRelease(r.releaseId(), reason.get())).busy(busy)
				.onSuccess(result -> {
					Toasts.success("Đã thu hồi " + r.version());
					load();
				}).onError(error -> Dialogs.error(this, "Chưa thu hồi được", error)).start();
	}

	private void delete(ClientReleaseDetailDto value) {
		ClientReleaseDto r = value.release();
		if (!Dialogs.confirmDanger(this, "Xoá bản nháp " + r.version() + "?", "Bản nháp và các file của nó bị xoá"
				+ " khỏi máy chủ.", "Không hoàn tác được.", "Xoá")) {
			return;
		}
		Tasks.run(() -> ClientContext.api().deleteClientRelease(r.releaseId())).busy(busy).onSuccess(ok -> {
			Toasts.success("Đã xoá bản nháp " + r.version());
			shown = null;
			detail.getChildren().setAll(StaffParts.note("Chọn một bản phát hành để xem chi tiết"));
			load();
		}).onError(error -> Dialogs.error(this, "Chưa xoá được", error)).start();
	}

	private void askMinimum() {
		ClientPlatformPolicyDto policy = platforms.getSelectionModel().getSelectedItem();
		if (policy == null) {
			return;
		}
		Optional<String> value = minimumDialog(policy);
		if (value.isEmpty()) {
			return;
		}
		String minimum = value.get().isBlank() ? null : value.get().strip();
		Tasks.call(() -> ClientContext.api().setClientMinimumVersion(policy.platform(), minimum)).busy(busy)
				.onSuccess(result -> {
					Toasts.success(minimum == null ? "Đã bỏ giới hạn phiên bản cho " + policy.platformName()
							: "Máy quầy " + policy.platformName() + " cần tối thiểu " + result.minimumVersion());
					load();
				}).onError(error -> Dialogs.error(this, "Chưa đặt được phiên bản tối thiểu", error)).start();
	}

	/** Hỏi phiên bản tối thiểu; để trống là bỏ giới hạn. Rỗng ({@code Optional.empty()}) nếu bấm "Quay lại". */
	private Optional<String> minimumDialog(ClientPlatformPolicyDto policy) {
		Dialog<String> dialog = new Dialog<>();
		dialog.setTitle("Phiên bản tối thiểu");
		dialog.setHeaderText("Phiên bản tối thiểu · " + policy.platformName());
		ButtonType ok = new ButtonType("Lưu", ButtonBar.ButtonData.OK_DONE);
		dialog.getDialogPane().getButtonTypes().addAll(new ButtonType("Quay lại", ButtonBar.ButtonData.CANCEL_CLOSE),
				ok);
		TextField input = new TextField(policy.minimumVersion() == null ? "" : policy.minimumVersion());
		input.setId("minimum-version");
		input.setPromptText(policy.latestVersion() == null ? "ví dụ 2.1.0" : policy.latestVersion());
		Label error = Ui.label("", "ob-field-error");
		Ui.show(false, error);
		Label hint = StaffParts.note("Máy quầy cũ hơn số này phải cập nhật trước khi đăng nhập. Để trống: không giới"
				+ " hạn. Không được cao hơn bản mới nhất đã phát hành (" + orDash(policy.latestVersion()) + ").");
		VBox content = new VBox(Ui.SPACE_2, input, error, hint);
		content.setPrefWidth(420);
		dialog.getDialogPane().setContent(content);
		Button okButton = (Button) dialog.getDialogPane().lookupButton(ok);
		okButton.getStyleClass().add(Styles.ACCENT);
		okButton.addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
			String problem = minimumError(input.getText(), policy.latestVersion());
			if (problem != null) {
				error.setText(problem);
				Ui.show(true, error);
				e.consume();
			}
		});
		dialog.setResultConverter(button -> button == ok ? input.getText() : null);
		javafx.application.Platform.runLater(input::requestFocus);
		return Dialogs.prepare(dialog, this).showAndWait();
	}

	/** Kiểm tra trên máy trước khi gửi (máy chủ kiểm tra lại). */
	static String minimumError(String text, String latest) {
		if (text == null || text.isBlank()) {
			return null;
		}
		ClientVersion version = ClientVersion.tryParse(text.strip());
		if (version == null || version.isDev()) {
			return "Phiên bản có dạng số.số[.số], ví dụ 2.1.0";
		}
		ClientVersion newest = latest == null ? null : ClientVersion.tryParse(latest);
		if (newest == null) {
			return "Chưa có bản nào được phát hành cho nền tảng này";
		}
		if (version.isNewerThan(newest)) {
			return "Không được cao hơn bản mới nhất đã phát hành (" + latest + ")";
		}
		return null;
	}

	// ---------------------------------------------------------------- chữ hiển thị

	static String platformName(String id) {
		return id == null ? "" : ReleasePlatform.fromId(id).map(ReleasePlatform::displayName).orElse(id);
	}

	static String appName(String app) {
		if (app == null) {
			return "Không rõ (bản cũ)";
		}
		return switch (app) {
		case "fx" -> "JavaFX";
		case "swing" -> "Swing (bản cũ)";
		default -> app;
		};
	}

	static String signatureText(ReleaseBundle.SignatureState state) {
		return state == ReleaseBundle.SignatureState.VERIFIED ? "Đúng" : "Chưa kiểm tra";
	}

	private static Node signatureBadge(ReleaseBundle.SignatureState state) {
		return new com.omegabook.fx.ui.StatusBadge("Chữ ký: " + signatureText(state),
				state == ReleaseBundle.SignatureState.VERIFIED ? Tone.SUCCESS : Tone.WARNING);
	}

	private static Node badge(ClientReleaseStatus status) {
		com.omegabook.fx.ui.StatusBadge badge = new com.omegabook.fx.ui.StatusBadge(status.displayName(), tone(status));
		badge.setId("release-status");
		return badge;
	}

	static Tone tone(ClientReleaseStatus status) {
		return switch (status) {
		case DRAFT -> Tone.NEUTRAL;
		case PUBLISHED -> Tone.SUCCESS;
		case WITHDRAWN -> Tone.WARNING;
		};
	}

	static String size(long bytes) {
		if (bytes >= 1024 * 1024) {
			return Formats.decimal(bytes / (1024.0 * 1024.0), 1) + " MB";
		}
		return Math.max(1, (bytes + 1023) / 1024) + " KB";
	}

	private static String orDash(String text) {
		return text == null || text.isBlank() ? "—" : text;
	}

	// ---------------------------------------------------------------- cho test

	TableView<ClientReleaseDto> releaseTable() {
		return releases;
	}

	TableView<ClientPlatformPolicyDto> platformTable() {
		return platforms;
	}

	TableView<ClientUsageDto> usageTable() {
		return usage;
	}

	TableView<ClientReleaseAuditDto> historyTable() {
		return history;
	}

	BooleanProperty busyProperty() {
		return busy;
	}

	TabPane tabs() {
		return tabs;
	}

	ClientReleaseDetailDto shownDetail() {
		return shown;
	}
}
