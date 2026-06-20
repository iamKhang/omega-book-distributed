package ui;

import java.awt.BorderLayout;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.TableModelEvent;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.CountLine;
import com.omegabook.common.dto.inventory.CountRequest;
import com.omegabook.common.dto.inventory.StocktakeDto;
import com.omegabook.common.dto.inventory.StocktakeLineDto;
import com.omegabook.common.dto.inventory.StocktakeRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StocktakeStatus;

/**
 * Kiểm kê kho theo phiếu: cửa hàng trưởng mở phiếu (toàn bộ, theo loại hoặc danh sách sản phẩm), nhân viên đếm
 * và nhập số (gõ hoặc quét mã để cộng dồn), lưu nhiều lần; tồn hệ thống chỉ hiện sau khi lưu số đếm để người
 * đếm không bị ảnh hưởng. Cửa hàng trưởng ghi nguyên nhân chênh lệch rồi cân bằng kho.
 */
public final class Stocktake_GUI extends DocumentScreen<StocktakeDto> {

	private static final long serialVersionUID = 1L;
	private static final int PRODUCT = 0;
	private static final int COUNTED = 3;
	private static final int DIFFERENCE = 4;
	private static final int REASON = 6;

	private final JButton btn_open = Ui.primaryButton("Mở phiếu kiểm kê", "add.svg");
	private final JButton btn_save = Ui.button("Lưu số đếm", "check.svg");
	private final JButton btn_balance = Ui.button("Cân bằng kho", "update.svg");
	private final JButton btn_cancel = Ui.button("Huỷ phiếu", "clear.svg");
	private final JTextField txt_scan = new JTextField(16);
	private final JLabel lbl_summary = Ui.bold("");
	private final transient Set<String> dirty = new LinkedHashSet<>();
	private boolean editable;
	private boolean filling;

	public Stocktake_GUI() {
		btn_open.addActionListener(e -> open());
		btn_save.addActionListener(e -> save(null));
		btn_balance.addActionListener(e -> balance());
		btn_cancel.addActionListener(e -> cancel());
		txt_scan.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Quét/nhập mã, Enter để +1");
		txt_scan.addActionListener(e -> scan());
		build();
		detailModel().addTableModelListener(e -> {
			if (!filling && e.getType() == TableModelEvent.UPDATE
					&& (e.getColumn() == COUNTED || e.getColumn() == REASON) && e.getFirstRow() >= 0) {
				markDirty(e.getFirstRow());
			}
		});
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu kiểm kê";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.STOCKTAKE_VIEW;
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu kiểm kê";
	}

	@Override
	protected Enum<?>[] statuses() {
		return StocktakeStatus.values();
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày mở", "Cửa hàng", "Phạm vi", "Trạng thái", "Đã đếm", "Thừa", "Thiếu" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 5, 6, 7 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 160, 220, 110, 80, 110, 110 };
	}

	@Override
	protected Object[] row(StocktakeDto item) {
		return new Object[] { item.stocktakeId(), Ui.format(item.createdAt()), item.storeName(), item.scope(),
				Ui.label(item.status()), item.countedCount() + "/" + item.lineCount(), Money.vnd(item.surplusValue()),
				Money.vnd(item.shortageValue()) };
	}

	@Override
	protected String idOf(StocktakeDto item) {
		return item.stocktakeId();
	}

	@Override
	protected PageResponse<StocktakeDto> search(DocumentQuery query, int page, int size) {
		return api.stocktakes(query, page, size);
	}

	@Override
	protected StocktakeDto load(String id) {
		return api.stocktake(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Cửa hàng", "Phạm vi", "Trạng thái", "Người mở", "Ngày đóng", "Người đóng", "Ghi chú",
				"Chênh lệch" };
	}

	@Override
	protected String[] detailColumns() {
		return new String[] { "Mã sản phẩm", "Tên sản phẩm", "Tồn hệ thống", "Thực đếm", "Chênh lệch",
				"Giá trị chênh lệch", "Nguyên nhân", "Người đếm" };
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return new int[] { 2, 4, 5 };
	}

	@Override
	protected int[] detailColumnWidths() {
		return new int[] { 110, 260, 90, 80, 80, 120, 240, 180 };
	}

	@Override
	protected DefaultTableModel createDetailModel(String[] columns) {
		return new DefaultTableModel(columns, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return editable && (column == COUNTED || column == REASON);
			}

			@Override
			public Class<?> getColumnClass(int column) {
				return column == COUNTED ? Integer.class : Object.class;
			}
		};
	}

	@Override
	protected JComponent detailFooter() {
		return Ui.row(new JLabel("Đếm nhanh:"), txt_scan, lbl_summary);
	}

	@Override
	protected void showDetail(StocktakeDto item) {
		dirty.clear();
		editable = item.status() == StocktakeStatus.OPEN && item.storeId().equals(myStoreId()) && canCount();
		info("Cửa hàng", item.storeName());
		info("Phạm vi", item.scope());
		info("Trạng thái", Ui.label(item.status()));
		info("Người mở", item.createdByName() + " lúc " + Ui.format(item.createdAt()));
		info("Ngày đóng", Ui.format(item.closedAt()));
		info("Người đóng", item.closedByName());
		info("Ghi chú", item.note());
		info("Chênh lệch", "thừa " + item.surplusQuantity() + " (" + Money.vnd(item.surplusValue()) + "), thiếu "
				+ item.shortageQuantity() + " (" + Money.vnd(item.shortageValue()) + ")");
		filling = true;
		try {
			for (StocktakeLineDto line : item.lines()) {
				detailModel().addRow(new Object[] { line.productId(), line.productName(), blank(line.systemQuantity()),
						line.countedQuantity(), signed(line.difference()),
						line.difference() == null || line.difference() == 0 ? "" : Money.vnd(line.differenceValue()),
						Ui.text(line.reason()), line.countedByName() == null ? ""
								: line.countedByName() + " " + Ui.format(line.countedAt()) });
			}
		} finally {
			filling = false;
		}
		txt_scan.setEnabled(editable);
		updateSummary();
	}

	@Override
	protected List<JButton> actions() {
		List<JButton> actions = new ArrayList<>();
		if (ClientContext.can(Permission.STOCKTAKE_OPEN)) {
			actions.add(btn_open);
		}
		if (canCount()) {
			actions.add(btn_save);
		}
		if (ClientContext.canAnywhere(Permission.STOCKTAKE_BALANCE)) {
			actions.add(btn_balance);
			actions.add(btn_cancel);
		}
		return actions;
	}

	@Override
	protected void updateActions(StocktakeDto item) {
		boolean open = item != null && item.status() == StocktakeStatus.OPEN;
		// Đếm chỉ ở cửa hàng gốc; duyệt cân bằng/huỷ ở mọi cửa hàng có quyền.
		btn_save.setEnabled(open && item.storeId().equals(myStoreId()));
		boolean approve = open && canAt(Permission.STOCKTAKE_BALANCE, item.storeId());
		btn_balance.setEnabled(approve);
		btn_cancel.setEnabled(approve);
		if (item == null) {
			editable = false;
			dirty.clear();
			txt_scan.setEnabled(false);
			lbl_summary.setText("");
		}
	}

	private static boolean canCount() {
		return ClientContext.can(Permission.STOCKTAKE_COUNT);
	}

	private static Object blank(Integer value) {
		return value == null ? "" : value;
	}

	private static String signed(Integer value) {
		if (value == null) {
			return "";
		}
		return value > 0 ? "+" + value : value.toString();
	}

	private void markDirty(int row) {
		dirty.add((String) detailModel().getValueAt(row, PRODUCT));
		filling = true;
		try {
			detailModel().setValueAt("chưa lưu", row, DIFFERENCE);
		} finally {
			filling = false;
		}
		updateSummary();
	}

	private void updateSummary() {
		StocktakeDto item = shown();
		if (item == null) {
			lbl_summary.setText("");
			return;
		}
		lbl_summary.setText("Đã đếm " + item.countedCount() + "/" + item.lineCount() + " sản phẩm"
				+ (dirty.isEmpty() ? "" : " · " + dirty.size() + " dòng chưa lưu"));
	}

	private void scan() {
		String id = txt_scan.getText().trim();
		if (id.isEmpty() || !editable) {
			return;
		}
		stopEditing();
		DefaultTableModel model = detailModel();
		for (int row = 0; row < model.getRowCount(); row++) {
			if (id.equalsIgnoreCase((String) model.getValueAt(row, PRODUCT))) {
				Integer counted = (Integer) model.getValueAt(row, COUNTED);
				model.setValueAt(counted == null ? 1 : counted + 1, row, COUNTED);
				int view = detailTable().convertRowIndexToView(row);
				detailTable().setRowSelectionInterval(view, view);
				detailTable().scrollRectToVisible(detailTable().getCellRect(view, 0, true));
				txt_scan.setText("");
				return;
			}
		}
		Toasts.warning("Sản phẩm " + id + " không thuộc phiếu kiểm kê này");
		txt_scan.selectAll();
	}

	private void stopEditing() {
		if (detailTable().isEditing()) {
			detailTable().getCellEditor().stopCellEditing();
		}
	}

	/** Lưu các dòng đã sửa; {@code then} (nếu có) chạy với phiếu mới sau khi lưu thành công. */
	private void save(java.util.function.Consumer<StocktakeDto> then) {
		StocktakeDto item = shown();
		if (item == null) {
			return;
		}
		stopEditing();
		if (dirty.isEmpty()) {
			if (then == null) {
				Toasts.info("Không có số đếm nào thay đổi");
			} else {
				then.accept(item);
			}
			return;
		}
		DefaultTableModel model = detailModel();
		List<CountLine> lines = new ArrayList<>();
		for (int row = 0; row < model.getRowCount(); row++) {
			String productId = (String) model.getValueAt(row, PRODUCT);
			if (!dirty.contains(productId)) {
				continue;
			}
			Integer counted = (Integer) model.getValueAt(row, COUNTED);
			if (counted != null && counted < 0) {
				Toasts.warning("Số đếm của " + productId + " không được âm");
				return;
			}
			Object reason = model.getValueAt(row, REASON);
			String text = reason == null ? "" : reason.toString().trim();
			lines.add(new CountLine(productId, counted, text.isEmpty() ? null : text));
		}
		CountRequest request = new CountRequest(lines);
		guard.run(() -> api.countStocktake(item.stocktakeId(), request), saved -> {
			display(saved);
			if (then == null) {
				Toasts.success("Đã lưu " + lines.size() + " dòng");
				reload(saved.stocktakeId());
			} else {
				then.accept(saved);
			}
		}, "Không lưu được số đếm: ");
	}

	private void balance() {
		if (!dirty.isEmpty() && !FormDialog.confirm(this, "Cân bằng kho",
				"Có " + dirty.size() + " dòng chưa lưu. Lưu số đếm rồi cân bằng kho?")) {
			return;
		}
		save(this::confirmBalance);
	}

	private void confirmBalance(StocktakeDto item) {
		List<String> missing = new ArrayList<>();
		for (StocktakeLineDto line : item.lines()) {
			if (line.difference() != null && line.difference() != 0 && (line.reason() == null || line.reason().isBlank())) {
				missing.add(line.productId());
			}
		}
		if (!missing.isEmpty()) {
			FormDialog.error(this, "Các sản phẩm bị lệch cần ghi nguyên nhân trước khi cân bằng: "
					+ String.join(", ", missing.subList(0, Math.min(10, missing.size())))
					+ (missing.size() > 10 ? "..." : ""));
			return;
		}
		if (item.countedCount() == 0) {
			FormDialog.error(this, "Chưa nhập số đếm cho sản phẩm nào");
			return;
		}
		String message = "Đã đếm " + item.countedCount() + "/" + item.lineCount()
				+ " sản phẩm (sản phẩm chưa đếm giữ nguyên tồn).\nThừa " + item.surplusQuantity() + " ("
				+ Money.vnd(item.surplusValue()) + "), thiếu " + item.shortageQuantity() + " ("
				+ Money.vnd(item.shortageValue()) + ").\n\nĐiều chỉnh tồn kho theo số đếm? Không thể hoàn tác.";
		if (FormDialog.confirm(this, "Cân bằng kho " + item.stocktakeId(), message)) {
			act(() -> api.balanceStocktake(item.stocktakeId()), "Đã cân bằng kho theo phiếu " + item.stocktakeId(),
					"Không cân bằng được kho: ");
		}
	}

	private void cancel() {
		StocktakeDto item = shown();
		if (item != null && FormDialog.confirm(this, "Huỷ phiếu " + item.stocktakeId(),
				"Huỷ phiếu kiểm kê? Số đếm sẽ không được dùng và tồn kho giữ nguyên.")) {
			act(() -> api.cancelStocktake(item.stocktakeId()), "Đã huỷ phiếu " + item.stocktakeId(),
					"Không huỷ được phiếu: ");
		}
	}

	private void open() {
		JRadioButton rad_all = new JRadioButton("Toàn bộ sản phẩm của cửa hàng", true);
		JRadioButton rad_kind = new JRadioButton("Theo loại:");
		JRadioButton rad_list = new JRadioButton("Theo danh sách mã sản phẩm (cách nhau bởi dấu phẩy hoặc xuống dòng):");
		ButtonGroup group = new ButtonGroup();
		group.add(rad_all);
		group.add(rad_kind);
		group.add(rad_list);
		JComboBox<ProductKind> cmb_kind = Ui.enumCombo(false, ProductKind.values());
		JTextArea txa_ids = new JTextArea(5, 40);
		JTextField txt_note = new JTextField(40);
		JPanel scope = new JPanel(new GridLayout(0, 1, 0, 4));
		scope.add(rad_all);
		scope.add(Ui.row(rad_kind, cmb_kind));
		scope.add(rad_list);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(scope, BorderLayout.NORTH);
		content.add(new JScrollPane(txa_ids), BorderLayout.CENTER);
		content.add(Ui.row(new JLabel("Ghi chú:"), txt_note), BorderLayout.SOUTH);
		StocktakeDto opened = FormDialog.show(this, "Mở phiếu kiểm kê", content, "Mở phiếu", () -> {
			ProductKind kind = rad_kind.isSelected() ? Ui.selected(cmb_kind) : null;
			List<String> ids = List.of();
			if (rad_list.isSelected()) {
				ids = Arrays.stream(txa_ids.getText().split("[,;\\s]+")).map(String::trim).filter(s -> !s.isEmpty())
						.distinct().toList();
				if (ids.isEmpty()) {
					return FormDialog.invalid(txa_ids, "Nhập ít nhất một mã sản phẩm");
				}
			}
			String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
			StocktakeRequest request = new StocktakeRequest(kind, ids, note);
			return () -> api.openStocktake(request);
		});
		if (opened != null) {
			Toasts.success("Đã mở phiếu " + opened.stocktakeId() + " với " + opened.lineCount() + " sản phẩm");
			reloadFirstPage(opened.stocktakeId());
		}
	}
}
