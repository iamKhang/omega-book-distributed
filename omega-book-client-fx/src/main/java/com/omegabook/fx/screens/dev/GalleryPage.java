package com.omegabook.fx.screens.dev;

import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.Callable;

import com.omegabook.client.api.ApiException;
import com.omegabook.common.error.ApiError;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.theme.Theme;
import com.omegabook.fx.theme.ThemeColors;
import com.omegabook.fx.theme.ThemeMode;
import com.omegabook.fx.ui.Card;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.Drawer;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.KpiTile;
import com.omegabook.fx.ui.MoneyField;
import com.omegabook.fx.ui.Skeleton;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Form;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.ListDetailView.DetailMode;

import atlantafx.base.theme.Styles;
import javafx.beans.value.ChangeListener;
import javafx.scene.Node;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.CheckBox;
import javafx.scene.control.ProgressBar;
import javafx.scene.control.ScrollPane;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Trang "Mẫu giao diện" (chỉ khi chạy với {@code -Domega.dev=true}): mọi thành phần dùng chung, đặt cạnh nhau ở chế
 * độ sáng và tối, cùng nút thử thông báo, hộp thoại, ngăn kéo, biểu mẫu và một danh sách dữ liệu giả.
 * <p>
 * Hai cột sáng/tối lấy màu từ bảng màu đang dùng (kể cả màu người dùng tự chọn) bằng cách đặt biến màu của từng chế
 * độ lên cột đó.
 */
public final class GalleryPage extends ScrollPane {

	private final VBox lightColumn = column(ThemeMode.LIGHT);
	private final VBox darkColumn = column(ThemeMode.DARK);
	private final ChangeListener<ThemeColors> colorsListener = (obs, old, colors) -> restyle();

	public GalleryPage() {
		setId("gallery");
		setFitToWidth(true);
		getStyleClass().add("ob-scroll");

		VBox page = new VBox();
		page.getStyleClass().add("ob-page");
		VBox titles = new VBox(2, Ui.label("Mẫu giao diện", "ob-page-title"), Ui.label(
				"Các thành phần dùng chung ở hai chế độ. Chỉ hiện khi chạy với -Domega.dev=true.", "ob-page-subtitle"));
		HBox header = new HBox(Ui.SPACE_2, titles);
		header.getStyleClass().add("ob-page-header");

		HBox.setHgrow(lightColumn, Priority.ALWAYS);
		HBox.setHgrow(darkColumn, Priority.ALWAYS);
		HBox sideBySide = new HBox(Ui.SPACE_4, lightColumn, darkColumn);

		DemoListView list = new DemoListView(new DemoBooks(137), DetailMode.DRAWER);
		list.setPrefHeight(560);
		Card listCard = new Card("Danh sách – chi tiết (ListDetailView)",
				"Tìm theo tên, lọc trạng thái, chia trang 50 dòng, bấm dòng để mở ngăn kéo chi tiết.");
		listCard.body(list, true);

		page.getChildren().addAll(header, sideBySide, interactions(), listCard);
		setContent(page);

		sceneProperty().addListener((obs, old, scene) -> attach(scene));
		restyle();
	}

	private void attach(Scene scene) {
		Theme.colorsProperty().removeListener(colorsListener);
		if (scene != null) {
			Theme.colorsProperty().addListener(colorsListener);
			restyle();
		}
	}

	/** Đặt biến màu của từng chế độ lên cột tương ứng. */
	private void restyle() {
		ThemeColors colors = Theme.colors();
		if (colors == null) {
			return;
		}
		lightColumn.setStyle(colors.style(ThemeMode.LIGHT) + "-fx-background-color: -ob-app-bg;");
		darkColumn.setStyle(colors.style(ThemeMode.DARK) + "-fx-background-color: -ob-app-bg;");
		darkColumn.pseudoClassStateChanged(Theme.DARK, true);
	}

	private static VBox column(ThemeMode mode) {
		VBox column = new VBox(Ui.SPACE_4);
		column.setId("gallery-" + mode.prefix());
		column.getStyleClass().add("ob-gallery-column");
		column.setPadding(new javafx.geometry.Insets(Ui.SPACE_4));
		column.getChildren().addAll(Ui.label("Chế độ " + mode.displayName().toLowerCase(java.util.Locale.ROOT),
				"title-sm"), typography(), buttons(), badges(), kpis(), inputs(), states());
		return column;
	}

	private static Card typography() {
		VBox body = new VBox(Ui.SPACE_1, Ui.label("Tiêu đề lớn 32", "display"), Ui.label("Tiêu đề trang 24", "title-lg"),
				Ui.label("Tiêu đề mục 20", "title"), Ui.label("Tiêu đề thẻ 16", "title-sm"),
				Ui.label("Chữ thường 13 — Tiếng Việt có dấu: ạ ả ã ầ ấ ậ ẩ ẫ ằ ắ ặ ẳ ẵ ề ế ệ ể ễ ồ ố ộ ổ ỗ ờ ớ ợ ở ỡ ừ ứ ự ử ữ đ"),
				Ui.label("Chữ phụ 12 · 1.234.000 ₫ · 15/12/2026", "text-muted", "text-xs"));
		return new Card("Chữ (Inter)", null).body(body);
	}

	private static Card buttons() {
		Button primary = Ui.primary("Lưu", Icons.SAVE);
		Button normal = Ui.button("Xuất Excel", Icons.EXPORT);
		Button danger = Ui.danger("Huỷ phiếu", Icons.DELETE);
		Button flat = Ui.button("Bỏ qua", null);
		flat.getStyleClass().add(Styles.FLAT);
		Button disabled = Ui.button("Không có quyền", Icons.LOCK);
		disabled.setDisable(true);
		ToggleButton toggle = new ToggleButton("Bật/tắt");
		toggle.setSelected(true);
		FlowPane row = new FlowPane(Ui.SPACE_2, Ui.SPACE_2, primary, normal, danger, flat, disabled, toggle,
				Ui.iconButton(Icons.REFRESH, "Tải lại"), Ui.iconButton(Icons.MORE, "Thêm"));
		return new Card("Nút", null).body(row);
	}

	private static Card badges() {
		FlowPane row = new FlowPane(Ui.SPACE_2, Ui.SPACE_2);
		for (Tone tone : Tone.values()) {
			row.getChildren().add(new StatusBadge(label(tone), tone));
		}
		return new Card("Nhãn trạng thái", null).body(row);
	}

	private static String label(Tone tone) {
		return switch (tone) {
		case NEUTRAL -> "Nháp";
		case ACCENT -> "Mới";
		case SUCCESS -> "Hoàn tất";
		case INFO -> "Đang đi đường";
		case WARNING -> "Chờ duyệt";
		case DANGER -> "Đã huỷ";
		};
	}

	private static Node kpis() {
		KpiTile sales = new KpiTile("Doanh số hôm nay", Icons.MONEY);
		sales.value("12.450.000 ₫").delta(12.5).caption("so với hôm qua");
		KpiTile bills = new KpiTile("Số hoá đơn", Icons.RECEIPT);
		bills.value("86").delta(-3.0).caption("so với hôm qua");
		KpiTile loading = new KpiTile("Đang tải", Icons.STOCK_LOW);
		loading.setLoading(true);
		FlowPane row = new FlowPane(Ui.SPACE_3, Ui.SPACE_3, sales, bills, loading);
		for (Node tile : row.getChildren()) {
			((KpiTile) tile).setPrefWidth(220);
		}
		return row;
	}

	private static Card inputs() {
		Form form = new Form(2);
		form.add("Tên sách", new TextField("Dế Mèn phiêu lưu ký")).required();
		MoneyField price = new MoneyField();
		price.valueProperty().set(85_000d);
		form.add("Giá bán", price);
		form.add("Ngày nhập", DatePickers.create(LocalDate.now()));
		form.add("Loại", new ChoiceField<>(List.of(new Choice<>("Sách", "BOOK"), new Choice<>("Văn phòng phẩm",
				"STATIONERY"))));
		TextField invalid = new TextField();
		invalid.setPromptText("Ô bắt buộc");
		form.add("Ô lỗi", invalid).required();
		CheckBox check = new CheckBox("Đang kinh doanh");
		check.setSelected(true);
		form.add("", check);
		form.validate();
		ProgressBar progress = new ProgressBar(0.6);
		progress.setMaxWidth(Double.MAX_VALUE);
		return new Card("Ô nhập", null).body(new VBox(Ui.SPACE_3, form, progress));
	}

	private static Card states() {
		EmptyState empty = new EmptyState(Icons.EMPTY, "Chưa có phiếu nào", "Phiếu mới tạo sẽ hiện ở đây.");
		empty.action(Ui.primary("Tạo phiếu", Icons.ADD));
		VBox skeleton = Skeleton.lines(3, 260);
		return new Card("Trạng thái rỗng và đang tải", null).body(new VBox(Ui.SPACE_4, empty, skeleton));
	}

	private Card interactions() {
		Button success = Ui.button("Thông báo thành công", Icons.SUCCESS);
		success.setOnAction(e -> Toasts.success("Đã lưu phiếu nhập PN0001"));
		Button info = Ui.button("Thông báo", Icons.INFO);
		info.setOnAction(e -> Toasts.info("Có 3 phiếu chuyển kho đang chờ nhận"));
		Button warning = Ui.button("Cảnh báo", Icons.WARNING);
		warning.setOnAction(e -> Toasts.warning("Sản phẩm SP0001 sắp hết hàng"));
		Button error = Ui.button("Lỗi", Icons.ERROR);
		error.setOnAction(e -> Toasts.error("Không lưu được: ",
				problem(409, ApiErrorCode.CONCURRENT_UPDATE, "Phiếu vừa bị người khác sửa, vui lòng tải lại")));

		Button confirm = Ui.button("Hộp xác nhận", Icons.HELP);
		confirm.setOnAction(e -> Toasts.info(Dialogs.confirm(this, "Gửi đơn đặt hàng",
				"Gửi đơn ĐH0012 cho nhà cung cấp?", "Đơn đã gửi không sửa được số lượng.", "Gửi đơn") ? "Đã đồng ý"
						: "Đã thôi"));
		Button danger = Ui.danger("Hộp xác nhận nguy hiểm", Icons.DELETE);
		danger.setOnAction(e -> Dialogs.confirmDanger(this, "Huỷ phiếu", "Huỷ phiếu chuyển kho CK0007?",
				"Hàng đang đi đường sẽ trả về cửa hàng gửi.", "Huỷ phiếu"));
		Button errorDialog = Ui.button("Hộp báo lỗi", Icons.ERROR);
		errorDialog.setOnAction(e -> Dialogs.error(this, "Không lưu được",
				problem(400, ApiErrorCode.VALIDATION_FAILED, "Số lượng phải lớn hơn 0")));
		Button reason = Ui.button("Hỏi lí do", Icons.EDIT);
		reason.setOnAction(e -> Dialogs.askReason(this, "Từ chối đơn đổi trả", "Lí do từ chối")
				.ifPresent(text -> Toasts.info("Lí do: " + text)));

		Button drawer = Ui.button("Ngăn kéo", Icons.MENU_OPEN);
		drawer.setOnAction(e -> {
			Button close = Ui.button("Đóng", null);
			Drawer opened = Drawer.open("Chi tiết phiếu", new VBox(Ui.SPACE_2, Ui.label("Nội dung ngăn kéo."),
					Skeleton.lines(4, 360)), close);
			close.setOnAction(ev -> opened.close());
		});
		Button formDialog = Ui.primary("Biểu mẫu", Icons.ADD);
		formDialog.setOnAction(e -> openForm());
		Button task = Ui.button("Việc nền 1,5 giây", Icons.REFRESH);
		task.setOnAction(e -> Tasks.run(() -> Thread.sleep(1500)).disable(task).waitCursor(this)
				.onSuccess(ok -> Toasts.success("Xong việc nền")).start());

		FlowPane row = new FlowPane(Ui.SPACE_2, Ui.SPACE_2, success, info, warning, error, confirm, danger, errorDialog,
				reason, drawer, formDialog, task);
		return new Card("Thử tương tác", "Thông báo, hộp thoại, ngăn kéo, biểu mẫu và việc chạy nền.").body(row);
	}

	private void openForm() {
		Form form = new Form();
		TextField name = new TextField();
		Form.Field<TextField> nameField = form.add("Tên thương hiệu", name).required();
		nameField.check(() -> name.getText().trim().length() < 2 ? "Tên cần ít nhất 2 kí tự" : null);
		MoneyField limit = new MoneyField();
		form.add("Hạn mức", limit).hint("Để trống nếu không giới hạn");
		FormDialog.show(this, "Thêm thương hiệu (mẫu)", form, "Lưu", () -> {
			if (!form.validate()) {
				return null;
			}
			String value = name.getText().trim();
			Callable<String> work = () -> {
				Thread.sleep(600);
				return value;
			};
			return work;
		}).ifPresent(value -> Toasts.success("Đã thêm \"" + value + "\" (mẫu)"));
	}

	/** Lỗi máy chủ giả để thử cách hiển thị lỗi. */
	static ApiException problem(int status, ApiErrorCode code, String detail) {
		return new ApiException(status, new ApiError(code.name(), status, detail, code.name(), null, null, null),
				detail, null);
	}
}
