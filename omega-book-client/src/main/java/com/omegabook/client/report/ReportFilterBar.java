package com.omegabook.client.report;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.report.ReportHeader;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ReportCompare;
import com.toedter.calendar.JDateChooser;

/**
 * Bộ lọc chung của các màn hình thống kê: cửa hàng, kỳ (chọn nhanh hoặc tùy chọn hai ngày), kỳ so sánh, nút Làm mới,
 * Xuất Excel và dòng trạng thái (phạm vi số liệu server đã trả về, hoặc lỗi). Chỉ dùng trên EDT.
 */
public final class ReportFilterBar extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final String ALL_STORES = "Tất cả cửa hàng được xem";

	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JComboBox<ReportPeriod> cmb_period = Ui.enumCombo(false, ReportPeriod.values());
	private final JDateChooser date_from = Ui.dateChooser();
	private final JDateChooser date_to = Ui.dateChooser();
	private final JComboBox<ReportCompare> cmb_compare = Ui.enumCombo(false, ReportCompare.values());
	private final JButton btn_refresh = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_excel = Ui.button("Xuất Excel", "excel.svg");
	private final JLabel lbl_status = new JLabel(" ");
	private final JPanel pnl_extras = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 0));
	private final boolean withCompare;
	private final List<Runnable> changeListeners = new ArrayList<>();
	/** Đang đặt giá trị từ code: không báo thay đổi. */
	private boolean adjusting;
	private boolean exportAvailable;
	private boolean busy;

	/** @param withCompare báo cáo có kỳ so sánh (doanh thu, khách hàng) */
	public ReportFilterBar(boolean withCompare) {
		super(new BorderLayout(0, 2));
		this.withCompare = withCompare;
		cmb_store.addItem(Choice.all(ALL_STORES));
		cmb_store.setPrototypeDisplayValue(Choice.all(ALL_STORES));
		cmb_period.setSelectedItem(ReportPeriod.THIS_MONTH);
		cmb_compare.setSelectedItem(ReportCompare.PREVIOUS_PERIOD);
		applyPeriod();

		cmb_store.addActionListener(e -> changed());
		cmb_compare.addActionListener(e -> changed());
		cmb_period.addActionListener(e -> {
			if (adjusting) {
				return;
			}
			applyPeriod();
			changed();
		});
		date_from.addPropertyChangeListener("date", e -> dateEdited());
		date_to.addPropertyChangeListener("date", e -> dateEdited());
		btn_refresh.setToolTipText("Tải lại số liệu từ máy chủ");
		btn_excel.setEnabled(false);

		List<Component> filters = new ArrayList<>(List.of(new JLabel("Cửa hàng:"), cmb_store, new JLabel("Kỳ:"),
				cmb_period, new JLabel("Từ:"), date_from, new JLabel("Đến:"), date_to));
		if (withCompare) {
			filters.add(new JLabel("So sánh:"));
			filters.add(cmb_compare);
		}
		JPanel south = new JPanel(new BorderLayout());
		JPanel west = new JPanel(new BorderLayout());
		west.add(pnl_extras, BorderLayout.WEST);
		west.add(lbl_status, BorderLayout.CENTER);
		south.add(west, BorderLayout.CENTER);
		south.add(Ui.row(btn_refresh, btn_excel), BorderLayout.EAST);
		add(Ui.row(filters.toArray(Component[]::new)), BorderLayout.NORTH);
		add(south, BorderLayout.CENTER);
		pnl_extras.setVisible(false);
	}

	/** Thêm ô lọc riêng của màn hình (ví dụ "Nhóm theo") vào dòng thứ hai, trước dòng trạng thái. */
	public void addExtras(JComponent... components) {
		for (JComponent component : components) {
			pnl_extras.add(component);
		}
		pnl_extras.setVisible(pnl_extras.getComponentCount() > 0);
	}

	/** Được gọi khi người dùng đổi cửa hàng, kỳ, so sánh hoặc bấm Làm mới. */
	public void onChange(Runnable listener) {
		changeListeners.add(listener);
	}

	/** Bấm Làm mới: kỳ chọn nhanh được tính lại theo ngày hiện tại (màn hình mở qua nửa đêm) rồi tải lại. */
	public void onRefresh(Runnable listener) {
		btn_refresh.addActionListener(e -> {
			applyPeriod();
			listener.run();
		});
	}

	public void onExport(Runnable listener) {
		btn_excel.addActionListener(e -> listener.run());
	}

	/** Tải danh sách cửa hàng có quyền xem thống kê (chạy nền). */
	public void loadStores() {
		Background.run(() -> ClientContext.api().stores(), stores -> {
			List<Choice<String>> choices = new ArrayList<>();
			for (StoreDto store : stores) {
				if (ClientContext.canAt(Permission.REPORT_VIEW, store.storeId())) {
					choices.add(new Choice<>(store.name(), store.storeId()));
				}
			}
			addStores(choices.isEmpty() ? storeIdsOnly() : choices);
		}, error -> {
			addStores(storeIdsOnly());
			Toasts.error("Không tải được danh sách cửa hàng: ", error);
		});
	}

	private static List<Choice<String>> storeIdsOnly() {
		return ClientContext.storesWith(Permission.REPORT_VIEW).stream().map(id -> new Choice<>(id, id)).toList();
	}

	private void addStores(List<Choice<String>> stores) {
		adjusting = true;
		try {
			for (Choice<String> store : stores) {
				cmb_store.addItem(store);
			}
		} finally {
			adjusting = false;
		}
	}

	/** Tên cửa hàng đang chọn (để đặt tên file). */
	public String storeLabel() {
		Object selected = cmb_store.getSelectedItem();
		return selected == null ? ALL_STORES : selected.toString();
	}

	public String storeId() {
		return Choice.selected(cmb_store);
	}

	/**
	 * Bộ lọc đang chọn; {@code null} nếu kỳ chưa hợp lệ (đã báo ở dòng trạng thái).
	 */
	public ReportFilter filter() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		String problem = null;
		if (from == null || to == null) {
			problem = "Chọn ngày bắt đầu và ngày kết thúc của kỳ";
		} else if (from.isAfter(to)) {
			problem = "Ngày bắt đầu phải trước hoặc bằng ngày kết thúc";
		} else if (new ReportPeriod.Range(from, to).days() > ReportPeriod.MAX_DAYS) {
			problem = "Kỳ thống kê dài tối đa " + ReportPeriod.MAX_DAYS + " ngày";
		}
		if (problem != null) {
			showError(problem);
			return null;
		}
		ReportCompare compare = withCompare ? Ui.selected(cmb_compare) : ReportCompare.NONE;
		return new ReportFilter(storeId(), from, to, compare == null ? ReportCompare.NONE : compare);
	}

	/** Khoảng ngày đang chọn, {@code null} nếu chưa hợp lệ (không báo lỗi). */
	public ReportPeriod.Range range() {
		LocalDate from = Ui.localDate(date_from);
		LocalDate to = Ui.localDate(date_to);
		return from == null || to == null || from.isAfter(to) ? null : new ReportPeriod.Range(from, to);
	}

	private void applyPeriod() {
		ReportPeriod period = Ui.selected(cmb_period);
		ReportPeriod.Range range = period == null ? null : period.range(LocalDate.now());
		if (range == null) {
			return;
		}
		adjusting = true;
		try {
			date_from.setDate(toDate(range.from()));
			date_to.setDate(toDate(range.to()));
		} finally {
			adjusting = false;
		}
	}

	/** Người dùng sửa ngày: chuyển sang "Tùy chọn". */
	private void dateEdited() {
		if (adjusting) {
			return;
		}
		if (cmb_period.getSelectedItem() != ReportPeriod.CUSTOM) {
			adjusting = true;
			try {
				cmb_period.setSelectedItem(ReportPeriod.CUSTOM);
			} finally {
				adjusting = false;
			}
		}
		changed();
	}

	private void changed() {
		if (adjusting) {
			return;
		}
		changeListeners.forEach(Runnable::run);
	}

	private static Date toDate(LocalDate date) {
		return Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}

	// ---------------------------------------------------------------- trạng thái

	/** Đang tải: khoá nút xuất (các ô lọc vẫn đổi được; kết quả của lần tải cũ bị bỏ qua). */
	public void setBusy(boolean value) {
		busy = value;
		if (value) {
			status("Đang tải số liệu...", null);
		}
		btn_excel.setEnabled(!busy && exportAvailable);
	}

	/** Có số liệu để xuất hay không. */
	public void setExportAvailable(boolean available) {
		exportAvailable = available;
		btn_excel.setEnabled(!busy && available);
	}

	/** Hiện phạm vi số liệu server đã trả về. */
	public void showHeader(ReportHeader header, ReportCompare compare) {
		status(String.join("  ·  ", describeLines(header, withCompare ? compare : null)), null);
	}

	public void showError(String message) {
		status(message, "$Actions.Red");
	}

	private void status(String text, String color) {
		lbl_status.setText(text == null || text.isEmpty() ? " " : text);
		lbl_status.setToolTipText(text);
		lbl_status.putClientProperty(FlatClientProperties.STYLE, color == null ? null : "foreground: " + color);
	}

	/**
	 * Các dòng mô tả phạm vi số liệu server đã trả về (dòng trạng thái, đầu file Excel), ví dụ "Cửa hàng: Toàn chuỗi",
	 * "Kỳ: 01/12/2026 – 31/12/2026 (số liệu tới 14/12/2026)", "So sánh: Kỳ trước (01/11/2026 – 14/11/2026)".
	 *
	 * @param compare kỳ so sánh đã chọn; {@code null} với báo cáo không có so sánh
	 */
	public static List<String> describeLines(ReportHeader header, ReportCompare compare) {
		List<String> lines = new ArrayList<>();
		lines.add("Cửa hàng: " + Ui.text(header.storeName()));
		String period = "Kỳ: " + ReportFormat.range(header.from(), header.to());
		if (header.effectiveTo() != null && header.to() != null && header.effectiveTo().isBefore(header.to())) {
			period += " (số liệu tới " + Ui.format(header.effectiveTo()) + ")";
		}
		lines.add(period);
		if (compare != null) {
			String text = "So sánh: " + compare.displayName();
			if (compare != ReportCompare.NONE && header.compareFrom() != null) {
				text += " (" + ReportFormat.range(header.compareFrom(), header.compareTo()) + ")";
			}
			lines.add(text);
		}
		return lines;
	}

	/** Báo cáo có kỳ so sánh hay không. */
	public boolean withCompare() {
		return withCompare;
	}

	@Override
	public Dimension getMinimumSize() {
		return new Dimension(0, super.getMinimumSize().height);
	}
}
