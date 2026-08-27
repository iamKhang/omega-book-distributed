package com.omegabook.fx.screens.reports;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.omegabook.client.report.ReportFilter;
import com.omegabook.client.report.ReportPeriod;
import com.omegabook.client.report.ReportText;
import com.omegabook.client.session.ClientContext;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReportCompare;
import com.omegabook.fx.concurrent.Tasks;
import com.omegabook.fx.ui.DatePickers;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.FilterChip;

import atlantafx.base.theme.Styles;
import javafx.scene.Node;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Bộ lọc chung của các màn hình thống kê: cửa hàng (các cửa hàng có quyền xem thống kê, hoặc "Tất cả cửa hàng được
 * xem"), kỳ chọn nhanh (nút liền nhau) hoặc tuỳ chọn hai ngày, kỳ so sánh (báo cáo có so sánh), các ô riêng của màn
 * hình (ví dụ "Nhóm theo") và dòng trạng thái (phạm vi số liệu server đã trả về, hoặc lỗi của kỳ). Chỉ dùng trên luồng
 * JavaFX.
 */
public final class ReportFilterBar extends VBox {

	static final String ALL_STORES = "Tất cả cửa hàng được xem";

	private final boolean withCompare;
	private final FilterChip<String> store = new FilterChip<>("Cửa hàng", List.of(Choice.all(ALL_STORES)));
	private final FilterChip<ReportCompare> compare = new FilterChip<>("So sánh",
			List.of(new Choice<>(ReportCompare.PREVIOUS_PERIOD.displayName(), ReportCompare.PREVIOUS_PERIOD),
					new Choice<>(ReportCompare.PREVIOUS_YEAR.displayName(), ReportCompare.PREVIOUS_YEAR),
					new Choice<>(ReportCompare.NONE.displayName(), ReportCompare.NONE)));
	private final ToggleGroup periods = new ToggleGroup();
	private final Map<ReportPeriod, ToggleButton> periodButtons = new EnumMap<>(ReportPeriod.class);
	private final DatePicker from = DatePickers.create();
	private final DatePicker to = DatePickers.create();
	private final HBox extras = new HBox(Ui.SPACE_2);
	private final Label status = Ui.label("", "ob-report-status");
	private final List<Runnable> listeners = new ArrayList<>();
	/** Ngày hôm nay (đổi được khi test). */
	private Supplier<LocalDate> today = LocalDate::now;
	private ReportPeriod period = ReportPeriod.THIS_MONTH;
	/** Đang đặt giá trị từ code: không báo thay đổi. */
	private boolean adjusting;

	/** @param withCompare báo cáo có kỳ so sánh (doanh thu, khách hàng) */
	public ReportFilterBar(boolean withCompare) {
		this.withCompare = withCompare;
		getStyleClass().add("ob-report-filters");
		setId("report-filters");
		store.node().setId("report-store");
		compare.node().setId("report-compare");
		from.setId("report-from");
		to.setId("report-to");
		status.setId("report-status");
		status.setWrapText(true);

		HBox segmented = new HBox();
		segmented.getStyleClass().add("ob-segmented");
		ReportPeriod[] values = ReportPeriod.values();
		for (int i = 0; i < values.length; i++) {
			ReportPeriod value = values[i];
			ToggleButton button = new ToggleButton(value.displayName());
			button.setId("period-" + value.name().toLowerCase().replace('_', '-'));
			button.setToggleGroup(periods);
			button.setUserData(value);
			button.getStyleClass().add(i == 0 ? Styles.LEFT_PILL
					: i == values.length - 1 ? Styles.RIGHT_PILL : Styles.CENTER_PILL);
			button.setFocusTraversable(true);
			periodButtons.put(value, button);
			segmented.getChildren().add(button);
		}
		periods.selectedToggleProperty().addListener((obs, old, selected) -> {
			if (selected == null) {
				// không cho bỏ chọn: bấm lại nút đang chọn thì giữ nguyên
				adjusting(() -> periods.selectToggle(old));
				return;
			}
			if (adjusting) {
				return;
			}
			period = (ReportPeriod) selected.getUserData();
			if (period != ReportPeriod.CUSTOM) {
				applyPeriod();
			}
			changed();
		});
		adjusting(() -> periods.selectToggle(periodButtons.get(period)));
		applyPeriod();

		from.valueProperty().addListener((obs, old, value) -> dateEdited());
		to.valueProperty().addListener((obs, old, value) -> dateEdited());
		store.setOnChange(this::changed);
		compare.setOnChange(this::changed);

		Label dash = Ui.label("–", "text-muted");
		HBox dates = Ui.row(Ui.SPACE_2, Icons.of(Icons.CALENDAR), from, dash, to);
		FlowPane row = new FlowPane(Ui.SPACE_3, Ui.SPACE_2);
		row.getStyleClass().add("ob-report-filter-row");
		row.getChildren().addAll(store.node(), segmented, dates);
		if (withCompare) {
			row.getChildren().add(compare.node());
		}
		extras.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
		row.getChildren().add(extras);
		Ui.show(false, extras);
		getChildren().addAll(row, status);
	}

	private void adjusting(Runnable action) {
		boolean previous = adjusting;
		adjusting = true;
		try {
			action.run();
		} finally {
			adjusting = previous;
		}
	}

	/** Thêm ô lọc riêng của màn hình (ví dụ "Nhóm theo") vào cuối dòng lọc. */
	public void addExtras(Node... nodes) {
		extras.getChildren().addAll(nodes);
		Ui.show(!extras.getChildren().isEmpty(), extras);
	}

	/** Được gọi khi người dùng đổi cửa hàng, kỳ, so sánh. */
	public void onChange(Runnable listener) {
		listeners.add(listener);
	}

	private void changed() {
		if (!adjusting) {
			listeners.forEach(Runnable::run);
		}
	}

	/** Người dùng sửa ngày: chuyển sang "Tuỳ chọn". */
	private void dateEdited() {
		if (adjusting) {
			return;
		}
		if (period != ReportPeriod.CUSTOM) {
			period = ReportPeriod.CUSTOM;
			adjusting(() -> periods.selectToggle(periodButtons.get(ReportPeriod.CUSTOM)));
		}
		changed();
	}

	/** Đặt lại ngày của kỳ chọn nhanh theo hôm nay (Làm mới khi màn hình mở qua nửa đêm). */
	public void applyPeriod() {
		ReportPeriod.Range range = period.range(today.get());
		if (range == null) {
			return;
		}
		adjusting(() -> {
			from.setValue(range.from());
			to.setValue(range.to());
		});
	}

	/** Tải danh sách cửa hàng có quyền xem thống kê (chạy nền); không tải lại số liệu. */
	public void loadStores() {
		Tasks.call(() -> ClientContext.api().stores()).onSuccess(stores -> {
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all(ALL_STORES));
			for (StoreDto value : stores) {
				if (ClientContext.canAt(Permission.REPORT_VIEW, value.storeId())) {
					choices.add(new Choice<>(value.name(), value.storeId()));
				}
			}
			if (choices.size() == 1) {
				storeIdsOnly(choices);
			}
			setStores(choices);
		}).onError(error -> {
			List<Choice<String>> choices = new ArrayList<>();
			choices.add(Choice.all(ALL_STORES));
			storeIdsOnly(choices);
			setStores(choices);
			Toasts.error("Không tải được danh sách cửa hàng: ", error);
		}).start();
	}

	private static void storeIdsOnly(List<Choice<String>> choices) {
		if (ClientContext.isLoggedIn()) {
			ClientContext.storesWith(Permission.REPORT_VIEW).stream().sorted()
					.forEach(id -> choices.add(new Choice<>(id, id)));
		}
	}

	private void setStores(List<Choice<String>> choices) {
		adjusting(() -> store.setChoices(choices));
	}

	public String storeId() {
		return store.value();
	}

	public FilterChip<String> storeChip() {
		return store;
	}

	public FilterChip<ReportCompare> compareChip() {
		return compare;
	}

	public boolean withCompare() {
		return withCompare;
	}

	public ReportPeriod period() {
		return period;
	}

	public DatePicker fromPicker() {
		return from;
	}

	public DatePicker toPicker() {
		return to;
	}

	public ToggleButton periodButton(ReportPeriod value) {
		return periodButtons.get(value);
	}

	/** Đổi "hôm nay" (test). */
	void setToday(Supplier<LocalDate> value) {
		today = value;
		applyPeriod();
	}

	/** Bộ lọc đang chọn; {@code null} nếu kỳ chưa hợp lệ (đã báo ở dòng trạng thái). */
	public ReportFilter filter() {
		LocalDate start = from.getValue();
		LocalDate end = to.getValue();
		String problem = ReportText.periodProblem(start, end);
		if (problem != null) {
			showError(problem);
			return null;
		}
		ReportCompare chosen = withCompare ? compare.value() : ReportCompare.NONE;
		return new ReportFilter(storeId(), start, end, chosen == null ? ReportCompare.NONE : chosen);
	}

	/** Khoảng ngày đang chọn, {@code null} nếu chưa hợp lệ (không báo lỗi). */
	public ReportPeriod.Range range() {
		LocalDate start = from.getValue();
		LocalDate end = to.getValue();
		return start == null || end == null || start.isAfter(end) ? null : new ReportPeriod.Range(start, end);
	}

	// ---------------------------------------------------------------- dòng trạng thái

	public void showLoading() {
		status("Đang tải số liệu...", false);
	}

	/** Hiện phạm vi số liệu server đã trả về. */
	public void showHeader(ReportHeader header, ReportCompare chosen) {
		status(String.join("  ·  ", ReportText.describeLines(header, withCompare ? chosen : null)), false);
	}

	public void showError(String message) {
		status(message, true);
	}

	private void status(String text, boolean error) {
		status.setText(text == null ? "" : text);
		status.getStyleClass().removeAll("text-danger");
		if (error) {
			status.getStyleClass().add("text-danger");
		}
	}

	public String statusText() {
		return status.getText();
	}

	public boolean statusIsError() {
		return status.getStyleClass().contains("text-danger");
	}
}
