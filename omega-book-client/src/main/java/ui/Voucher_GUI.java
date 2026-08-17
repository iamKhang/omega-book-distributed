package ui;

import com.omegabook.client.swing.ExcelChooser;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.GridLayout;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.ApiException;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.export.ExcelFiles;
import com.omegabook.client.export.VoucherExcel;
import com.omegabook.client.export.VoucherTemplate;
import com.omegabook.client.print.BillPdfWriter;
import com.omegabook.client.print.Money;
import com.omegabook.client.print.VoucherSheetWriter;
import com.omegabook.client.print.VoucherText;
import com.omegabook.client.report.ReportScreen;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.CancelCodesRequest;
import com.omegabook.common.dto.voucher.IssueCodesRequest;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchSummaryDto;
import com.omegabook.common.dto.voucher.VoucherCodeCounts;
import com.omegabook.common.dto.voucher.VoucherCodeDto;
import com.omegabook.common.dto.voucher.VoucherCodesResult;
import com.omegabook.common.dto.voucher.VoucherEntryLockDto;
import com.omegabook.common.dto.voucher.VoucherEventDto;
import com.omegabook.common.dto.voucher.VoucherExportDto;
import com.omegabook.common.dto.voucher.VoucherFailedAttemptDto;
import com.omegabook.common.dto.voucher.VoucherLookupDto;
import com.omegabook.common.dto.voucher.VoucherRedemptionDto;
import com.omegabook.common.dto.voucher.VoucherUnlockResult;
import com.omegabook.common.dto.voucher.VoucherWarningDto;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.enums.VoucherCodeStatus;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.common.voucher.VoucherCodes;

/**
 * Voucher (mã giảm giá dùng một lần, phát hành theo đợt): danh sách đợt, chi tiết đợt với các thẻ Mã, Điều kiện, Lịch
 * sử. Xem cần quyền quản lí hoặc xuất voucher; nút thao tác bật theo quyền của người xem ở mọi cửa hàng của đợt
 * ({@link VoucherBatchDetailDto#manageable()}, {@link VoucherBatchDetailDto#exportable()}). Server luôn kiểm tra
 * lại.
 */
public final class Voucher_GUI extends JPanel {

	private static final long serialVersionUID = 1L;
	private static final int PAGE_SIZE = 50;
	private static final int CODE_PAGE_SIZE = 100;

	private final transient OmegaBookApi api = ClientContext.api();
	private final boolean manager = ClientContext.canAnywhere(Permission.VOUCHER_MANAGE);
	private transient List<StoreDto> stores = List.of();

	// Bộ lọc
	private final JTextField txt_search = new JTextField(16);
	private final JComboBox<VoucherBatchStatus> cmb_status = Ui.enumCombo(true, VoucherBatchStatus.values());
	private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
	private final JButton btn_search = Ui.button("Lọc", "filter.svg");
	private final JButton btn_reset = Ui.button("Làm mới", "refresh.svg");
	private final JButton btn_lookup = Ui.button("Tra mã", "filter.svg");
	private final JButton btn_unlock = Ui.button("Mở khoá nhập voucher", "check.svg");

	// Danh sách đợt
	private final JButton btn_previous = Ui.button(null, "prev.svg");
	private final JButton btn_next = Ui.button(null, "next.svg");
	private final JLabel lbl_page = new JLabel("0/0");
	private final JButton btn_create = Ui.primaryButton("Thêm", "add.svg");
	private final JButton btn_edit = Ui.button("Sửa", "update.svg");
	private final JButton btn_activate = Ui.button("Kích hoạt", "check.svg");
	private final JButton btn_stop = Ui.button("Dừng", "close.svg");
	private final JButton btn_delete = Ui.button("Xoá nháp", "clear.svg");
	private final DefaultTableModel listModel = Ui.readOnlyModel("Mã đợt", "Tên đợt", "Mức giảm", "Đơn tối thiểu",
			"Đối tượng", "Hạn dùng", "Áp dụng tại", "Số mã", "Chưa phát hành", "Đã phát hành", "Đã dùng",
			"Trạng thái");
	private final JTable listTable = Ui.table(listModel);

	// Chi tiết
	private final Map<String, JLabel> info = new LinkedHashMap<>();
	private final JTabbedPane detailTabs = new JTabbedPane();
	private final JTextArea txt_terms = new JTextArea(6, 40);

	// Thẻ Mã
	private final JComboBox<VoucherCodeStatus> cmb_codeStatus = Ui.enumCombo(true, VoucherCodeStatus.values());
	private final JTextField txt_codeSearch = new JTextField(12);
	private final JButton btn_codeSearch = Ui.button("Lọc", "filter.svg");
	private final JButton btn_codePrevious = Ui.button(null, "prev.svg");
	private final JButton btn_codeNext = Ui.button(null, "next.svg");
	private final JLabel lbl_codePage = new JLabel("0/0");
	private final JButton btn_generate = Ui.button("Sinh mã", "add.svg");
	private final JButton btn_import = Ui.button("Nhập mã", "excel.svg");
	private final JButton btn_issue = Ui.button("Phát hành", "check.svg");
	private final JButton btn_cancelCodes = Ui.button("Huỷ mã", "close.svg");
	private final JButton btn_export = Ui.button("Xuất Excel", "excel.svg");
	private final JButton btn_print = Ui.button("In phiếu", "barcode.svg");
	private final DefaultTableModel codeModel = Ui.readOnlyModel("Mã", "Trạng thái", "Nguồn", "Dùng từ", "Dùng đến",
			"Khách hàng", "Phát hành lúc", "Người phát hành", "Ghi chú", "Dùng lúc", "Hoá đơn", "Cửa hàng dùng",
			"Huỷ lúc", "Lí do huỷ");
	private final JTable codeTable = Ui.table(codeModel);

	// Thẻ Lịch sử
	private final DefaultTableModel historyModel = Ui.readOnlyModel("Thời điểm", "Nhân viên", "Thao tác",
			"Cửa hàng", "Hoá đơn", "Chi tiết");
	private final JButton btn_historyPrevious = Ui.button(null, "prev.svg");
	private final JButton btn_historyNext = Ui.button(null, "next.svg");
	private final JLabel lbl_historyPage = new JLabel("0/0");

	private final BusyGuard guard;

	private transient List<VoucherBatchSummaryDto> items = List.of();
	private transient VoucherBatchDetailDto shown;
	private transient List<VoucherCodeDto> codes = List.of();
	private String search;
	private VoucherBatchStatus status;
	private String storeId;
	private int page;
	private int totalPages;
	private int codePage;
	private int codeTotalPages;
	private int historyPage;
	private int historyTotalPages;
	private int detailRequest;

	public Voucher_GUI() {
		setLayout(new BorderLayout(0, 6));
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));

		// Bộ lọc
		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hoặc tên đợt");
		txt_search.addActionListener(e -> applyFilters());
		btn_search.addActionListener(e -> applyFilters());
		btn_reset.addActionListener(e -> resetFilters());
		btn_lookup.addActionListener(e -> lookup());
		btn_unlock.addActionListener(e -> unlockDialog());
		btn_lookup.setToolTipText("Nhập một mã để xem trạng thái và toàn bộ lịch sử của mã");
		btn_unlock.setToolTipText("Mở khoá ô voucher cho thu ngân đã nhập sai mã quá nhiều lần");
		cmb_store.addItem(Choice.all("Tất cả cửa hàng"));
		JPanel filters = new JPanel(new BorderLayout());
		filters.add(Ui.row(new JLabel("Tìm:"), txt_search, new JLabel("Trạng thái:"), cmb_status,
				new JLabel("Áp dụng tại:"), cmb_store, btn_search, btn_reset), BorderLayout.WEST);
		filters.add(Ui.row(btn_lookup, btn_unlock), BorderLayout.EAST);
		add(Ui.titled("Lọc", filters), BorderLayout.NORTH);

		// Danh sách đợt
		Ui.columnWidths(listTable, 130, 220, 140, 100, 150, 190, 170, 70, 100, 90, 70, 90);
		Ui.alignRight(listTable, 2, 3, 7, 8, 9, 10);
		listTable.getSelectionModel().addListSelectionListener(e -> {
			if (!e.getValueIsAdjusting()) {
				showSelected();
			}
		});
		btn_previous.addActionListener(e -> load(page - 1, null));
		btn_next.addActionListener(e -> load(page + 1, null));
		btn_create.addActionListener(e -> create());
		btn_edit.addActionListener(e -> edit());
		btn_activate.addActionListener(e -> activate());
		btn_stop.addActionListener(e -> stop());
		btn_delete.addActionListener(e -> delete());
		JPanel list = new JPanel(new BorderLayout());
		list.add(new JScrollPane(listTable), BorderLayout.CENTER);
		JPanel paging = new JPanel(new BorderLayout());
		paging.add(Ui.row(btn_previous, lbl_page, btn_next), BorderLayout.WEST);
		if (manager) {
			paging.add(Ui.row(btn_create, btn_edit, btn_activate, btn_stop, btn_delete), BorderLayout.EAST);
		}
		list.add(paging, BorderLayout.SOUTH);

		// Chi tiết: thông tin chung
		String[] fields = { "Mã đợt", "Tên", "Trạng thái", "Mức giảm", "Đơn tối thiểu", "Đối tượng", "Hạn dùng",
				"Áp dụng tại", "Tiền tố", "Khuyến mãi hoá đơn", "Hàng đang giảm giá", "Số mã", "Tạo", "Mô tả",
				"Dừng", "Lí do dừng" };
		JPanel infoGrid = new JPanel(new GridLayout((fields.length + 1) / 2, 4, 8, 4));
		for (String field : fields) {
			JLabel value = new JLabel();
			info.put(field, value);
			infoGrid.add(Ui.bold(field + ":"));
			infoGrid.add(value);
		}

		// Thẻ Mã
		codeTable.setSelectionMode(ListSelectionModel.MULTIPLE_INTERVAL_SELECTION);
		Ui.columnWidths(codeTable, 170, 110, 100, 90, 90, 170, 120, 140, 160, 120, 130, 140, 120, 200);
		txt_codeSearch.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Một phần của mã");
		txt_codeSearch.addActionListener(e -> loadCodes(0));
		btn_codeSearch.addActionListener(e -> loadCodes(0));
		cmb_codeStatus.addActionListener(e -> loadCodes(0));
		btn_codePrevious.addActionListener(e -> loadCodes(codePage - 1));
		btn_codeNext.addActionListener(e -> loadCodes(codePage + 1));
		btn_generate.addActionListener(e -> generate());
		btn_import.addActionListener(e -> importCodes());
		btn_issue.addActionListener(e -> issue());
		btn_cancelCodes.addActionListener(e -> cancelCodes());
		btn_export.addActionListener(e -> exportExcel());
		btn_print.addActionListener(e -> print());
		btn_generate.setToolTipText("Sinh mã ngẫu nhiên (tối đa 10.000 mã mỗi lần)");
		btn_import.setToolTipText("Tải file Excel mẫu hoặc nhập danh sách mã của đối tác (cả file hoặc không gì)");
		btn_print.setToolTipText("In phiếu A4 có mã vạch: các mã đang chọn, hoặc mọi mã chưa dùng của đợt");
		JPanel codeTop = new JPanel(new BorderLayout());
		codeTop.add(Ui.row(new JLabel("Trạng thái:"), cmb_codeStatus, txt_codeSearch, btn_codeSearch,
				btn_codePrevious, lbl_codePage, btn_codeNext), BorderLayout.WEST);
		codeTop.add(Ui.row(btn_generate, btn_import, btn_issue, btn_cancelCodes, btn_export, btn_print),
				BorderLayout.EAST);
		JPanel codePanel = new JPanel(new BorderLayout(0, 4));
		codePanel.add(codeTop, BorderLayout.NORTH);
		codePanel.add(new JScrollPane(codeTable), BorderLayout.CENTER);
		detailTabs.addTab("Mã", codePanel);

		// Thẻ Điều kiện
		txt_terms.setEditable(false);
		txt_terms.setLineWrap(true);
		txt_terms.setWrapStyleWord(true);
		detailTabs.addTab("Điều kiện", new JScrollPane(txt_terms));

		// Thẻ Lịch sử
		JTable history = Ui.table(historyModel);
		Ui.columnWidths(history, 130, 170, 110, 90, 140, 600);
		btn_historyPrevious.addActionListener(e -> loadHistory(historyPage - 1));
		btn_historyNext.addActionListener(e -> loadHistory(historyPage + 1));
		JPanel historyPanel = new JPanel(new BorderLayout(0, 4));
		historyPanel.add(Ui.row(btn_historyPrevious, lbl_historyPage, btn_historyNext,
				new JLabel("Thao tác trên đợt; lịch sử từng mã xem bằng \"Tra mã\"")), BorderLayout.NORTH);
		historyPanel.add(new JScrollPane(history), BorderLayout.CENTER);
		detailTabs.addTab("Lịch sử", historyPanel);

		JPanel detail = new JPanel(new BorderLayout(0, 6));
		detail.add(infoGrid, BorderLayout.NORTH);
		detail.add(detailTabs, BorderLayout.CENTER);

		JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT, Ui.titled("Đợt phát hành voucher", list),
				Ui.titled("Chi tiết", detail));
		split.setResizeWeight(0.4);
		add(split, BorderLayout.CENTER);

		guard = new BusyGuard(this, btn_search, btn_reset, btn_previous, btn_next, btn_create, btn_edit,
				btn_activate, btn_stop, btn_delete, btn_codeSearch, btn_codePrevious, btn_codeNext, btn_generate,
				btn_import, btn_issue, btn_cancelCodes, btn_export, btn_print, btn_historyPrevious, btn_historyNext,
				btn_lookup, btn_unlock);
		btn_lookup.setVisible(manager);
		btn_unlock.setVisible(manager);
		clearDetail();

		Background.run(api::stores, loaded -> {
			stores = loaded;
			for (StoreDto store : stores) {
				cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
			}
		}, error -> Toasts.error("Không tải được danh sách cửa hàng: ", error));
		load(0, null);
	}

	// ---------------------------------------------------------------- hiển thị chung

	static String where(boolean allStores, List<String> storeNames) {
		return allStores ? "Toàn chuỗi" : String.join(", ", storeNames);
	}

	static String countsText(VoucherCodeCounts counts) {
		return counts.total() + " mã: " + counts.unissued() + " chưa phát hành, " + counts.issued()
				+ " đã phát hành, " + counts.used() + " đã dùng, " + counts.expired() + " hết hạn, "
				+ counts.cancelled() + " đã huỷ";
	}

	// ---------------------------------------------------------------- danh sách đợt

	private void applyFilters() {
		String text = txt_search.getText().trim();
		search = text.isEmpty() ? null : text;
		status = Ui.selected(cmb_status);
		storeId = Choice.selected(cmb_store);
		load(0, null);
	}

	private void resetFilters() {
		txt_search.setText("");
		cmb_status.setSelectedIndex(0);
		cmb_store.setSelectedIndex(0);
		applyFilters();
	}

	private void load(int newPage, String selectId) {
		String q = search;
		VoucherBatchStatus s = status;
		String store = storeId;
		guard.run(() -> api.voucherBatches(q, s, store, Math.max(0, newPage), PAGE_SIZE), result -> {
			render(result);
			if (selectId != null) {
				select(selectId);
			}
		}, "Không tải được danh sách đợt voucher: ");
	}

	private void render(PageResponse<VoucherBatchSummaryDto> result) {
		items = result.content();
		page = result.page();
		totalPages = result.totalPages();
		listModel.setRowCount(0);
		for (VoucherBatchSummaryDto item : items) {
			VoucherBatchDto b = item.batch();
			VoucherCodeCounts counts = item.counts() == null ? VoucherCodeCounts.EMPTY : item.counts();
			listModel.addRow(new Object[] { b.batchId(), b.name(), VoucherText.discount(b), Money.vnd(b.minSubtotal()),
					VoucherText.audience(b), VoucherText.validity(b), where(item.allStores(), item.storeNames()),
					counts.total(), counts.unissued(), counts.issued(), counts.used(), Ui.label(item.status()) });
		}
		lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
		btn_previous.setEnabled(page > 0);
		btn_next.setEnabled(page + 1 < totalPages);
		clearDetail();
	}

	private void select(String id) {
		for (int i = 0; i < items.size(); i++) {
			if (items.get(i).batch().batchId().equals(id)) {
				Ui.select(listTable, i);
				return;
			}
		}
	}

	private void showSelected() {
		int row = listTable.getSelectedRow();
		int request = ++detailRequest;
		if (row < 0) {
			clearDetail();
			return;
		}
		String id = items.get(listTable.convertRowIndexToModel(row)).batch().batchId();
		Background.run(() -> api.voucherBatch(id), detail -> {
			if (request == detailRequest) {
				display(detail);
			}
		}, error -> {
			if (request == detailRequest) {
				Toasts.error("Không tải được chi tiết đợt: ", error);
			}
		});
	}

	/** Tải lại chi tiết đợt đang xem (sau khi sinh, phát hành, huỷ mã...) và dòng của nó trong danh sách. */
	private void refreshShown(String batchId) {
		load(page, batchId);
	}

	// ---------------------------------------------------------------- chi tiết

	private void clearDetail() {
		shown = null;
		codes = List.of();
		info.values().forEach(label -> label.setText(""));
		txt_terms.setText("");
		codeModel.setRowCount(0);
		historyModel.setRowCount(0);
		lbl_codePage.setText("0/0");
		lbl_historyPage.setText("0/0");
		codePage = 0;
		codeTotalPages = 0;
		historyPage = 0;
		historyTotalPages = 0;
		detailTabs.setTitleAt(1, "Điều kiện");
		updateActions();
	}

	private void display(VoucherBatchDetailDto detail) {
		shown = detail;
		VoucherBatchDto b = detail.batch();
		set("Mã đợt", b.batchId());
		set("Tên", b.name());
		set("Trạng thái", Ui.label(detail.status()));
		set("Mức giảm", VoucherText.discount(b));
		set("Đơn tối thiểu", Money.vnd(b.minSubtotal()));
		set("Đối tượng", VoucherText.audience(b));
		set("Hạn dùng", VoucherText.validity(b));
		set("Áp dụng tại", where(detail.allStores(), detail.stores().stream().map(StoreDto::name).toList()));
		set("Tiền tố", b.prefix() == null || b.prefix().isEmpty() ? "(không có)" : b.prefix());
		set("Khuyến mãi hoá đơn", b.combineWithOrderPromotion() ? "Dùng cùng (voucher tính sau)"
				: "Không dùng cùng (voucher thay khuyến mãi hoá đơn)");
		set("Hàng đang giảm giá", b.excludeDiscountedItems() ? "Không được giảm thêm" : "Vẫn được giảm");
		set("Số mã", countsText(detail.counts() == null ? VoucherCodeCounts.EMPTY : detail.counts()));
		set("Tạo", Ui.format(detail.createdAt()) + " bởi " + Ui.text(detail.createdByName()));
		set("Mô tả", Ui.text(detail.description()));
		set("Dừng", detail.stoppedAt() == null ? ""
				: Ui.format(detail.stoppedAt()) + " bởi " + Ui.text(detail.stoppedByName()));
		set("Lí do dừng", Ui.text(detail.stopReason()));

		StringBuilder terms = new StringBuilder();
		for (String line : detail.terms()) {
			terms.append("- ").append(line).append('\n');
		}
		if (!detail.warnings().isEmpty()) {
			terms.append("\nCảnh báo (không chặn):\n");
			for (VoucherWarningDto warning : detail.warnings()) {
				terms.append("- ").append(warning.message()).append('\n');
			}
		}
		txt_terms.setText(terms.toString());
		txt_terms.setCaretPosition(0);
		detailTabs.setTitleAt(1, detail.warnings().isEmpty() ? "Điều kiện"
				: "Điều kiện (" + detail.warnings().size() + " cảnh báo)");
		updateActions();
		loadCodes(0);
		loadHistory(0);
	}

	private void set(String field, String value) {
		JLabel label = info.get(field);
		if (label != null) {
			label.setText(value);
			label.setToolTipText(value != null && value.length() > 40 ? value : null);
		}
	}

	private void updateActions() {
		VoucherBatchDetailDto detail = guard != null && guard.isBusy() ? null : shown;
		boolean manage = detail != null && detail.manageable();
		boolean export = detail != null && detail.exportable();
		VoucherBatchStatus s = detail == null ? null : detail.status();
		btn_create.setEnabled(manager);
		btn_edit.setEnabled(manage && VoucherBatchEditor.editable(s));
		btn_activate.setEnabled(manage && s == VoucherBatchStatus.DRAFT);
		btn_stop.setEnabled(manage && (s == VoucherBatchStatus.ACTIVE || s == VoucherBatchStatus.ENDED));
		btn_delete.setEnabled(manage && s == VoucherBatchStatus.DRAFT);
		boolean addCodes = manage && (s == VoucherBatchStatus.DRAFT || s == VoucherBatchStatus.ACTIVE);
		btn_generate.setEnabled(addCodes);
		btn_import.setEnabled(addCodes);
		btn_issue.setEnabled(manage && s == VoucherBatchStatus.ACTIVE);
		btn_cancelCodes.setEnabled(manage);
		btn_export.setEnabled(export);
		btn_print.setEnabled(export);
		String noExport = "Cần quyền \"" + Permission.VOUCHER_EXPORT.displayName() + "\" ở mọi cửa hàng của đợt";
		btn_export.setToolTipText(detail != null && !export ? noExport : null);
		btn_print.setToolTipText(detail != null && !export ? noExport
				: "In phiếu A4 có mã vạch: các mã đang chọn, hoặc mọi mã chưa dùng của đợt");
		btn_codePrevious.setEnabled(detail != null && codePage > 0);
		btn_codeNext.setEnabled(detail != null && codePage + 1 < codeTotalPages);
		btn_historyPrevious.setEnabled(detail != null && historyPage > 0);
		btn_historyNext.setEnabled(detail != null && historyPage + 1 < historyTotalPages);
	}

	// ---------------------------------------------------------------- thẻ Mã, Lịch sử

	private void loadCodes(int newPage) {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String id = detail.batch().batchId();
		VoucherCodeStatus codeStatus = Ui.selected(cmb_codeStatus);
		String text = txt_codeSearch.getText().trim();
		String q = text.isEmpty() ? null : VoucherCodes.normalize(text);
		Background.run(() -> api.voucherCodes(id, codeStatus, q, Math.max(0, newPage), CODE_PAGE_SIZE), result -> {
			if (shown == null || !shown.batch().batchId().equals(id)) {
				return;
			}
			codes = result.content();
			codePage = result.page();
			codeTotalPages = result.totalPages();
			codeModel.setRowCount(0);
			for (VoucherCodeDto code : codes) {
				codeModel.addRow(new Object[] { code.code(), Ui.label(code.status()), Ui.label(code.source()),
						VoucherText.format(code.validFrom()), VoucherText.format(code.validTo()),
						code.customerId() == null ? "" : code.customerId() + " - " + Ui.text(code.customerName()),
						Ui.format(code.issuedAt()), Ui.text(code.issuedByName()), Ui.text(code.issueNote()),
						Ui.format(code.usedAt()), Ui.text(code.usedOrderId()), Ui.text(code.usedStoreName()),
						Ui.format(code.cancelledAt()), Ui.text(code.cancelReason()) });
			}
			lbl_codePage.setText(codeTotalPages == 0 ? "0/0"
					: (codePage + 1) + "/" + codeTotalPages + " (" + result.totalElements() + " mã)");
			updateActions();
		}, error -> Toasts.error("Không tải được danh sách mã: ", error));
	}

	private void loadHistory(int newPage) {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String id = detail.batch().batchId();
		Background.run(() -> api.voucherBatchEvents(id, Math.max(0, newPage), PAGE_SIZE), result -> {
			if (shown == null || !shown.batch().batchId().equals(id)) {
				return;
			}
			historyPage = result.page();
			historyTotalPages = result.totalPages();
			historyModel.setRowCount(0);
			for (VoucherEventDto event : result.content()) {
				historyModel.addRow(eventRow(event));
			}
			lbl_historyPage.setText(historyTotalPages == 0 ? "0/0" : (historyPage + 1) + "/" + historyTotalPages);
			updateActions();
		}, error -> Toasts.error("Không tải được lịch sử đợt: ", error));
	}

	private static Object[] eventRow(VoucherEventDto event) {
		return new Object[] { Ui.format(event.at()), Ui.text(event.employeeName()), Ui.label(event.action()),
				Ui.text(event.storeId()), Ui.text(event.orderId()), Ui.text(event.detail()) };
	}

	/** Các mã đang chọn trong bảng (trang đang xem). */
	private List<VoucherCodeDto> selectedCodes() {
		List<VoucherCodeDto> selected = new ArrayList<>();
		for (int row : codeTable.getSelectedRows()) {
			int model = codeTable.convertRowIndexToModel(row);
			if (model >= 0 && model < codes.size()) {
				selected.add(codes.get(model));
			}
		}
		return selected;
	}

	// ---------------------------------------------------------------- thao tác trên đợt

	private void create() {
		VoucherBatchDetailDto created = VoucherBatchEditor.create(this, stores);
		if (created != null) {
			Toasts.success("Đã lưu nháp đợt " + created.batch().batchId()
					+ ". Sinh hoặc nhập mã, rồi bấm \"Kích hoạt\"");
			showWarnings(created);
			load(0, created.batch().batchId());
		}
	}

	private void edit() {
		if (shown == null) {
			return;
		}
		VoucherBatchDetailDto updated = VoucherBatchEditor.edit(this, shown, stores);
		if (updated != null) {
			Toasts.success("Đã lưu đợt " + updated.batch().batchId());
			showWarnings(updated);
			refreshShown(updated.batch().batchId());
		}
	}

	/** Cảnh báo (không chặn) của đợt vừa lưu: giảm sâu, cộng dồn với khuyến mãi hoá đơn. */
	private void showWarnings(VoucherBatchDetailDto detail) {
		if (detail.warnings() == null || detail.warnings().isEmpty()) {
			return;
		}
		StringBuilder message = new StringBuilder("Đã lưu, nhưng lưu ý:");
		for (VoucherWarningDto warning : detail.warnings()) {
			message.append("\n- ").append(warning.message());
		}
		JOptionPane.showMessageDialog(this, message.toString(), "Cảnh báo về đợt " + detail.batch().batchId(),
				JOptionPane.WARNING_MESSAGE);
	}

	private void activate() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		StringBuilder message = new StringBuilder("Kích hoạt đợt \"" + detail.batch().name() + "\"?\n"
				+ "Sau khi kích hoạt mới phát hành được mã; chỉ còn sửa được tên, mô tả và ngày kết thúc.");
		if (detail.counts() != null && detail.counts().total() == 0) {
			message.append("\nĐợt chưa có mã nào: có thể sinh hoặc nhập mã sau khi kích hoạt.");
		}
		if (!detail.warnings().isEmpty()) {
			message.append("\n\nLưu ý:");
			detail.warnings().forEach(warning -> message.append("\n- ").append(warning.message()));
		}
		if (!FormDialog.confirm(this, "Kích hoạt đợt voucher", message.toString())) {
			return;
		}
		String id = detail.batch().batchId();
		guard.run(() -> api.activateVoucherBatch(id), result -> {
			Toasts.success("Đã kích hoạt đợt " + id);
			refreshShown(id);
		}, "Không kích hoạt được: ");
	}

	private void stop() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String reason = FormDialog.askReason(this, "Dừng đợt voucher", "Dừng đợt \"" + detail.batch().name()
				+ "\" ngay bây giờ? Mọi mã chưa dùng của đợt mất hiệu lực, không chạy lại được.\nLí do:");
		if (reason == null) {
			return;
		}
		String id = detail.batch().batchId();
		guard.run(() -> api.stopVoucherBatch(id, reason), result -> {
			Toasts.success("Đã dừng đợt " + id);
			refreshShown(id);
		}, "Không dừng được: ");
	}

	private void delete() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null || !FormDialog.confirm(this, "Xoá nháp",
				"Xoá đợt nháp \"" + detail.batch().name() + "\" cùng mọi mã của đợt?")) {
			return;
		}
		String id = detail.batch().batchId();
		guard.run(() -> {
			api.deleteVoucherBatch(id);
			return id;
		}, deleted -> {
			Toasts.success("Đã xoá đợt nháp " + deleted);
			load(page, null);
		}, "Không xoá được: ");
	}

	// ---------------------------------------------------------------- sinh, nhập mã

	private void generate() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String text = JOptionPane.showInputDialog(this,
				"Số mã cần sinh cho đợt " + detail.batch().batchId() + " (1 - 10.000):", "Sinh mã voucher",
				JOptionPane.QUESTION_MESSAGE);
		if (text == null) {
			return;
		}
		int quantity;
		try {
			quantity = Integer.parseInt(text.trim().replace(".", "").replace(",", ""));
		} catch (NumberFormatException e) {
			FormDialog.error(this, "Số mã phải là số nguyên");
			return;
		}
		if (quantity < 1 || quantity > 10_000) {
			FormDialog.error(this, "Mỗi lần sinh từ 1 đến 10.000 mã");
			return;
		}
		String id = detail.batch().batchId();
		guard.run(() -> api.generateVoucherCodes(id, quantity), result -> {
			Toasts.success("Đã sinh " + result.affected() + " mã cho đợt " + id);
			refreshShown(id);
		}, "Không sinh được mã: ");
	}

	private void importCodes() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		Object[] options = { "Chọn file để nhập", "Tải file mẫu", "Đóng" };
		int choice = JOptionPane.showOptionDialog(this,
				"Nhập mã của đối tác từ file Excel mẫu (một cột \"" + VoucherTemplate.HEADER + "\", mỗi dòng một mã)."
						+ "\nCó một mã sai thì không mã nào được nhập.",
				"Nhập mã voucher", JOptionPane.DEFAULT_OPTION, JOptionPane.QUESTION_MESSAGE, null, options,
				options[0]);
		if (choice == 1) {
			saveTemplate();
		} else if (choice == 0) {
			chooseImportFile(detail);
		}
	}

	private void saveTemplate() {
		Path file = ExcelChooser.chooseSaveFile(this, "MauNhapMaVoucher.xlsx");
		if (file == null) {
			return;
		}
		guard.run(() -> {
			VoucherTemplate.writeTemplate(file);
			return file;
		}, saved -> Toasts.success("Đã lưu file mẫu " + saved.getFileName()), "Không lưu được file mẫu: ");
	}

	private void chooseImportFile(VoucherBatchDetailDto detail) {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Chọn file Excel mã voucher");
		chooser.setFileFilter(new FileNameExtensionFilter("Excel (*.xlsx, *.xls)", "xlsx", "xls"));
		if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) {
			return;
		}
		Path file = chooser.getSelectedFile().toPath();
		String id = detail.batch().batchId();
		guard.run(() -> VoucherTemplate.read(file), parsed -> {
			if (!parsed.ok()) {
				showProblems("File " + file.getFileName() + " có lỗi, chưa nhập mã nào. Sửa các dòng sau rồi nhập lại:",
						parsed.problems());
				return;
			}
			if (!FormDialog.confirm(this, "Nhập mã voucher",
					"Nhập " + parsed.lines().size() + " mã từ file " + file.getFileName() + " vào đợt " + id + "?")) {
				return;
			}
			guard.run(() -> api.importVoucherCodes(id, parsed.codes()), result -> {
				Toasts.success("Đã nhập " + result.affected() + " mã vào đợt " + id);
				refreshShown(id);
			}, error -> {
				if (error instanceof ApiException api && api.is(ApiErrorCode.VALIDATION_FAILED) && api.error() != null
						&& api.error().errors() != null && !api.error().errors().isEmpty()) {
					List<String> problems = VoucherTemplate.serverProblems(parsed, api.error().errors());
					showProblems(Ui.text(api.error().detail()) + "\nCác dòng lỗi:", problems);
				} else {
					Toasts.error("Không nhập được mã: ", error);
				}
			});
		}, "Không đọc được file: ");
	}

	private void showProblems(String title, List<String> problems) {
		JTextArea text = new JTextArea(String.join("\n", problems), Math.min(problems.size(), 15) + 1, 70);
		text.setEditable(false);
		JPanel panel = new JPanel(new BorderLayout(0, 6));
		JLabel heading = new JLabel("<html>" + title.replace("\n", "<br>") + "</html>");
		panel.add(heading, BorderLayout.NORTH);
		panel.add(new JScrollPane(text), BorderLayout.CENTER);
		JOptionPane.showMessageDialog(this, panel, "Không nhập được mã", JOptionPane.WARNING_MESSAGE);
	}

	// ---------------------------------------------------------------- phát hành, huỷ

	private void issue() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		List<VoucherCodeDto> selected = selectedCodes();
		boolean bound = detail.batch().customerBound();
		int unissued = detail.counts() == null ? 0 : detail.counts().unissued();

		JRadioButton rad_all = new JRadioButton("Mọi mã chưa phát hành của đợt (" + unissued + " mã)");
		JRadioButton rad_selected = new JRadioButton("Các mã đang chọn trong bảng (" + selected.size() + " mã)");
		JRadioButton rad_range = new JRadioButton("Khoảng mã theo thứ tự tạo:");
		JRadioButton rad_customer = new JRadioButton("Cho một khách hàng (hệ thống lấy một mã chưa phát hành):");
		ButtonGroup group = new ButtonGroup();
		for (JRadioButton radio : List.of(rad_all, rad_selected, rad_range, rad_customer)) {
			group.add(radio);
		}
		JTextField txt_from = new JTextField(16);
		JTextField txt_to = new JTextField(16);
		prefillRange(selected, txt_from, txt_to);
		JTextField txt_phone = new JTextField(12);
		txt_phone.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Số điện thoại");
		JButton btn_find = Ui.button("Tìm", "filter.svg");
		JLabel lbl_customer = new JLabel(" ");
		CustomerDto[] customer = new CustomerDto[1];
		btn_find.addActionListener(e -> findCustomer(txt_phone, lbl_customer, customer));
		txt_phone.addActionListener(e -> findCustomer(txt_phone, lbl_customer, customer));
		JTextField txt_note = new JTextField(30);
		txt_note.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Ví dụ: Tặng khách hội sách");

		if (bound) {
			rad_all.setEnabled(false);
			rad_selected.setEnabled(false);
			rad_range.setEnabled(false);
			rad_customer.setSelected(true);
		} else if (!selected.isEmpty()) {
			rad_selected.setSelected(true);
		} else {
			rad_all.setSelected(true);
			rad_selected.setEnabled(false);
		}
		JPanel form = new JPanel(new GridLayout(0, 1, 0, 4));
		if (bound) {
			form.add(new JLabel("Đợt gắn tên khách: mỗi mã phải phát hành cho một thành viên."));
		}
		form.add(rad_all);
		form.add(rad_selected);
		form.add(rad_range);
		form.add(Ui.row(new JLabel("Từ mã"), txt_from, new JLabel("đến mã"), txt_to));
		form.add(rad_customer);
		form.add(Ui.row(txt_phone, btn_find, lbl_customer));
		form.add(Ui.row(new JLabel("Ghi chú:"), txt_note));
		String id = detail.batch().batchId();

		VoucherCodesResult result = FormDialog.show(this, "Phát hành mã đợt " + id, form, "Phát hành", () -> {
			String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
			IssueCodesRequest request;
			String question;
			if (rad_all.isSelected()) {
				request = IssueCodesRequest.allCodes(note);
				question = "Phát hành mọi mã chưa phát hành (" + unissued + " mã) của đợt " + id + "?";
			} else if (rad_selected.isSelected()) {
				if (selected.isEmpty()) {
					return FormDialog.invalid(rad_selected, "Chưa chọn mã nào trong bảng");
				}
				request = IssueCodesRequest.codes(selected.stream().map(VoucherCodeDto::codeId).toList(), note);
				question = "Phát hành " + selected.size() + " mã đang chọn?";
			} else if (rad_range.isSelected()) {
				String from = txt_from.getText().trim();
				String to = txt_to.getText().trim();
				if (from.isEmpty() || to.isEmpty() || from.contains("*") || to.contains("*")) {
					return FormDialog.invalid(txt_from, "Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)");
				}
				request = IssueCodesRequest.range(from, to, note);
				question = "Phát hành các mã chưa phát hành từ " + from + " đến " + to + "?";
			} else {
				if (customer[0] == null) {
					return FormDialog.invalid(txt_phone, "Hãy tìm khách hàng theo số điện thoại");
				}
				request = IssueCodesRequest.customer(customer[0].customerId(), note);
				question = null;
			}
			if (question != null && !FormDialog.confirm(form, "Phát hành mã", question)) {
				return null;
			}
			IssueCodesRequest send = request;
			return () -> api.issueVoucherCodes(id, send);
		});
		if (result == null) {
			return;
		}
		String message = "Đã phát hành " + result.affected() + " mã"
				+ (result.skipped() > 0 ? " (bỏ qua " + result.skipped() + " mã không còn chưa phát hành)" : "");
		Toasts.success(message);
		if (rad_customer.isSelected() && !result.codes().isEmpty() && customer[0] != null) {
			showIssuedCode(customer[0], result.codes().get(0));
		}
		refreshShown(id);
	}

	/** Mã đầu, mã cuối của khoảng: lấy từ các mã đang chọn nếu thấy được mã đầy đủ. */
	private static void prefillRange(List<VoucherCodeDto> selected, JTextField from, JTextField to) {
		if (selected.isEmpty() || selected.get(0).masked()) {
			return;
		}
		from.setText(selected.get(0).code());
		to.setText(selected.get(selected.size() - 1).code());
	}

	private void findCustomer(JTextField phoneField, JLabel label, CustomerDto[] holder) {
		String phone = phoneField.getText().replaceAll("\\D", "");
		if (phone.isEmpty()) {
			label.setText("Nhập số điện thoại của khách");
			return;
		}
		holder[0] = null;
		label.setText("Đang tìm...");
		Background.run(() -> api.findCustomerByPhone(phone), found -> {
			if (found == null) {
				label.setText("Không có khách hàng có số " + phone);
			} else if (found.defaultCustomer()) {
				label.setText("Không phát hành mã cho khách lẻ");
			} else {
				holder[0] = found;
				label.setText(found.customerId() + " - " + found.name() + " (hạng " + Ui.label(found.rank()) + ")");
			}
		}, error -> label.setText(Toasts.message(error)));
	}

	/** Mã vừa phát hành cho khách: hiện đầy đủ để đọc hoặc gửi cho khách. */
	private void showIssuedCode(CustomerDto customer, VoucherCodeDto code) {
		JTextField text = new JTextField(code.code(), 24);
		text.setEditable(false);
		text.putClientProperty(FlatClientProperties.STYLE, "font: bold +4");
		JPanel panel = new JPanel(new GridLayout(0, 1, 0, 4));
		panel.add(new JLabel("Mã đã phát hành cho " + customer.name() + ":"));
		panel.add(text);
		String validity = VoucherText.codeValidity(code);
		if (!validity.isEmpty()) {
			panel.add(new JLabel("Hạn dùng: " + validity));
		}
		if (code.masked()) {
			panel.add(new JLabel("Mã bị che vì bạn không có quyền xem toàn bộ mã."));
		}
		JOptionPane.showMessageDialog(this, panel, "Mã voucher của khách", JOptionPane.INFORMATION_MESSAGE);
	}

	private void cancelCodes() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		List<VoucherCodeDto> selected = selectedCodes();
		JRadioButton rad_selected = new JRadioButton("Các mã đang chọn trong bảng (" + selected.size() + " mã)");
		JRadioButton rad_range = new JRadioButton("Khoảng mã theo thứ tự tạo (ví dụ khi mất một xấp phiếu):");
		ButtonGroup group = new ButtonGroup();
		group.add(rad_selected);
		group.add(rad_range);
		JTextField txt_from = new JTextField(16);
		JTextField txt_to = new JTextField(16);
		prefillRange(selected, txt_from, txt_to);
		if (selected.isEmpty()) {
			rad_selected.setEnabled(false);
			rad_range.setSelected(true);
		} else {
			rad_selected.setSelected(true);
		}
		JTextField txt_reason = new JTextField(30);
		JPanel form = new JPanel(new GridLayout(0, 1, 0, 4));
		form.add(new JLabel("Chỉ huỷ mã chưa phát hành hoặc đã phát hành mà chưa dùng. Mã đã huỷ không khôi phục được."));
		form.add(rad_selected);
		form.add(rad_range);
		form.add(Ui.row(new JLabel("Từ mã"), txt_from, new JLabel("đến mã"), txt_to));
		form.add(Ui.row(new JLabel("Lí do (*):"), txt_reason));
		String id = detail.batch().batchId();
		VoucherCodesResult result = FormDialog.show(this, "Huỷ mã đợt " + id, form, "Huỷ mã", () -> {
			String reason = txt_reason.getText().trim();
			if (reason.isEmpty()) {
				return FormDialog.invalid(txt_reason, "Vui lòng nhập lí do huỷ");
			}
			CancelCodesRequest request;
			String question;
			if (rad_selected.isSelected()) {
				request = new CancelCodesRequest(selected.stream().map(VoucherCodeDto::codeId).toList(), null, null,
						reason);
				question = "Huỷ " + selected.size() + " mã đang chọn? Không khôi phục được.";
			} else {
				String from = txt_from.getText().trim();
				String to = txt_to.getText().trim();
				if (from.isEmpty() || to.isEmpty() || from.contains("*") || to.contains("*")) {
					return FormDialog.invalid(txt_from, "Nhập đầy đủ mã đầu và mã cuối của khoảng (mã in trên phiếu)");
				}
				request = new CancelCodesRequest(null, from, to, reason);
				question = "Huỷ các mã từ " + from + " đến " + to + "? Không khôi phục được.";
			}
			if (!FormDialog.confirm(form, "Huỷ mã", question)) {
				return null;
			}
			return () -> api.cancelVoucherCodes(id, request);
		});
		if (result != null) {
			Toasts.success("Đã huỷ " + result.affected() + " mã"
					+ (result.skipped() > 0 ? " (bỏ qua " + result.skipped() + " mã đã dùng hoặc đã huỷ)" : ""));
			refreshShown(id);
		}
	}

	// ---------------------------------------------------------------- xuất, in

	private void exportExcel() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String id = detail.batch().batchId();
		Path file = ExcelChooser.chooseSaveFile(this, VoucherExcel.fileName(id));
		if (file == null) {
			return;
		}
		String exportedBy = ReportScreen.exportedBy();
		guard.run(() -> {
			VoucherExportDto export = api.exportVoucherCodes(id);
			VoucherExcel.table(export).writeTo(file, LocalDateTime.now(), exportedBy);
			return export.codes().size();
		}, count -> {
			Toasts.success("Đã xuất " + count + " mã ra " + file.getFileName());
			loadHistory(0);
		}, "Không xuất được danh sách mã: ");
	}

	private void print() {
		VoucherBatchDetailDto detail = shown;
		if (detail == null) {
			return;
		}
		String id = detail.batch().batchId();
		Set<Long> selectedIds = selectedCodes().stream().map(VoucherCodeDto::codeId).collect(Collectors.toSet());
		guard.run(() -> api.exportVoucherCodes(id), export -> {
			List<VoucherCodeDto> printable = printable(export.codes(), selectedIds);
			if (printable.isEmpty()) {
				Toasts.info(selectedIds.isEmpty() ? "Đợt không có mã chưa dùng để in"
						: "Các mã đang chọn đã dùng, hết hạn hoặc đã huỷ");
				return;
			}
			String scope = selectedIds.isEmpty() ? "mọi mã chưa dùng của đợt" : "các mã đang chọn";
			if (!FormDialog.confirm(this, "In phiếu voucher", "In " + printable.size() + " phiếu (" + scope + "), "
					+ VoucherSheetWriter.pages(printable.size()) + " trang A4?")) {
				return;
			}
			Path file = choosePdf(id);
			if (file == null) {
				return;
			}
			guard.run(() -> {
				VoucherSheetWriter.write(file, export.batch(), printable);
				return BillPdfWriter.open(file) ? null : file;
			}, notOpened -> {
				Toasts.success("Đã tạo file phiếu " + file.getFileName());
				loadHistory(0);
			}, "Không tạo được file phiếu: ");
		}, "Không tải được danh sách mã: ");
	}

	/** Mã để in: các mã chọn (nếu có), chỉ mã chưa phát hành hoặc đã phát hành còn dùng được. */
	static List<VoucherCodeDto> printable(List<VoucherCodeDto> all, Set<Long> selectedIds) {
		return all.stream().filter(code -> selectedIds.isEmpty() || selectedIds.contains(code.codeId()))
				.filter(code -> code.status() == VoucherCodeStatus.NEW || code.status() == VoucherCodeStatus.ISSUED)
				.toList();
	}

	private Path choosePdf(String batchId) {
		JFileChooser chooser = new JFileChooser();
		chooser.setDialogTitle("Lưu file phiếu voucher");
		chooser.setFileFilter(new FileNameExtensionFilter("PDF (*.pdf)", "pdf"));
		chooser.setSelectedFile(new File("PhieuVoucher_" + batchId + ".pdf"));
		while (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
			Path file = VoucherSheetWriter.withExtension(chooser.getSelectedFile().toPath());
			if (!Files.exists(file) || JOptionPane.showConfirmDialog(this,
					"File " + file.getFileName() + " đã tồn tại. Ghi đè?", "Xác nhận",
					JOptionPane.YES_NO_OPTION) == JOptionPane.YES_OPTION) {
				return file;
			}
		}
		return null;
	}

	// ---------------------------------------------------------------- tra mã

	private void lookup() {
		String input = JOptionPane.showInputDialog(this, "Nhập hoặc quét mã voucher:", "Tra mã voucher",
				JOptionPane.QUESTION_MESSAGE);
		if (input == null || input.isBlank()) {
			return;
		}
		if (!VoucherCodes.isPossibleCode(input)) {
			FormDialog.error(this, VoucherCodes.checkInput(input).message());
			return;
		}
		guard.run(() -> api.lookupVoucherCode(input), found -> JOptionPane.showMessageDialog(this,
				lookupPanel(found), "Mã voucher " + found.code().code(), JOptionPane.PLAIN_MESSAGE),
				"Không tra được mã: ");
	}

	private static JPanel lookupPanel(VoucherLookupDto found) {
		VoucherCodeDto code = found.code();
		VoucherBatchDto b = found.batch().batch();
		JPanel info = new JPanel(new GridLayout(0, 4, 8, 4));
		field(info, "Mã", code.code());
		field(info, "Trạng thái", Ui.label(code.status()));
		field(info, "Đợt", b.batchId() + " - " + b.name());
		field(info, "Trạng thái đợt", Ui.label(found.batch().status()));
		field(info, "Mức giảm", VoucherText.discount(b));
		field(info, "Đơn tối thiểu", Money.vnd(b.minSubtotal()));
		field(info, "Hạn dùng của mã", VoucherText.codeValidity(code));
		field(info, "Khách hàng",
				code.customerId() == null ? "Vô danh" : code.customerId() + " - " + Ui.text(code.customerName()));
		field(info, "Nguồn", Ui.label(code.source()));
		field(info, "Phát hành", code.issuedAt() == null ? ""
				: Ui.format(code.issuedAt()) + " bởi " + Ui.text(code.issuedByName()));
		field(info, "Huỷ", code.cancelledAt() == null ? ""
				: Ui.format(code.cancelledAt()) + " bởi " + Ui.text(code.cancelledByName()));
		field(info, "Lí do huỷ", Ui.text(code.cancelReason()));

		DefaultTableModel uses = Ui.readOnlyModel("Hoá đơn", "Dùng lúc", "Cửa hàng", "Thu ngân", "Tiền giảm",
				"Khôi phục lúc", "Đơn đổi trả");
		for (VoucherRedemptionDto use : found.redemptions()) {
			uses.addRow(new Object[] { use.orderId(), Ui.format(use.usedAt()), Ui.text(use.storeName()),
					Ui.text(use.employeeName()), Money.vnd(use.discount()), Ui.format(use.reversedAt()),
					Ui.text(use.returnOrderId()) });
		}
		DefaultTableModel history = Ui.readOnlyModel("Thời điểm", "Nhân viên", "Thao tác", "Cửa hàng", "Hoá đơn",
				"Chi tiết");
		for (VoucherEventDto event : found.history()) {
			history.addRow(eventRow(event));
		}
		JTable usesTable = Ui.table(uses);
		JTable historyTable = Ui.table(history);
		Ui.columnWidths(historyTable, 130, 150, 110, 80, 130, 400);
		JScrollPane usesScroll = new JScrollPane(usesTable);
		usesScroll.setPreferredSize(new Dimension(900, 90));
		JScrollPane historyScroll = new JScrollPane(historyTable);
		historyScroll.setPreferredSize(new Dimension(900, 220));
		JPanel tables = new JPanel(new BorderLayout(0, 6));
		tables.add(Ui.titled("Các lần dùng", usesScroll), BorderLayout.NORTH);
		tables.add(Ui.titled("Lịch sử của mã", historyScroll), BorderLayout.CENTER);
		JPanel panel = new JPanel(new BorderLayout(0, 8));
		panel.add(info, BorderLayout.NORTH);
		panel.add(tables, BorderLayout.CENTER);
		return panel;
	}

	private static void field(JPanel panel, String label, String value) {
		panel.add(Ui.bold(label + ":"));
		JLabel text = new JLabel(value == null ? "" : value);
		text.setToolTipText(value != null && value.length() > 30 ? value : null);
		panel.add(text);
	}

	// ---------------------------------------------------------------- mở khoá nhập voucher

	private void unlockDialog() {
		DefaultTableModel model = Ui.readOnlyModel("Mã nhân viên", "Nhân viên", "Cửa hàng", "Số lần sai",
				"Đang khoá", "Tự mở lúc", "Lần sai gần nhất");
		JTable table = Ui.table(model);
		Ui.columnWidths(table, 110, 170, 80, 80, 80, 120, 330);
		JScrollPane scroll = new JScrollPane(table);
		scroll.setPreferredSize(new Dimension(900, 240));
		List<VoucherEntryLockDto> locks = new ArrayList<>();
		JLabel status = new JLabel("Đang tải...");
		JPanel panel = new JPanel(new BorderLayout(0, 6));
		panel.add(new JLabel("<html>Thu ngân nhập sai mã voucher nhiều lần (mặc định 5 lần trong 10 phút) bị khoá ô"
				+ " voucher. Chọn nhân viên rồi bấm \"Mở khoá\" để xoá các lần nhập sai đang tính.</html>"),
				BorderLayout.NORTH);
		panel.add(scroll, BorderLayout.CENTER);
		panel.add(status, BorderLayout.SOUTH);
		Runnable reload = () -> Background.run(() -> api.voucherEntryLocks(null), loaded -> {
			locks.clear();
			locks.addAll(loaded);
			model.setRowCount(0);
			for (VoucherEntryLockDto lock : loaded) {
				VoucherFailedAttemptDto last = lock.attempts().isEmpty() ? null : lock.attempts().get(0);
				model.addRow(new Object[] { lock.employeeId(), Ui.text(lock.employeeName()), Ui.text(lock.storeId()),
						lock.failedAttempts(), lock.locked() ? "Có" : "Không", Ui.format(lock.lockedUntil()),
						last == null ? "" : Ui.format(last.at()) + " \"" + Ui.text(last.input()) + "\" ("
								+ Ui.label(last.reason()) + ")" });
			}
			status.setText(loaded.isEmpty() ? "Không có nhân viên nào đang bị đếm lần nhập sai"
					: loaded.size() + " nhân viên");
		}, error -> status.setText("Không tải được: " + Toasts.message(error)));
		reload.run();
		VoucherUnlockResult unlocked = FormDialog.show(this, "Mở khoá nhập voucher", panel, "Mở khoá", () -> {
			int row = table.getSelectedRow();
			if (row < 0 || row >= locks.size()) {
				return FormDialog.invalid(table, "Chọn nhân viên cần mở khoá");
			}
			VoucherEntryLockDto lock = locks.get(table.convertRowIndexToModel(row));
			if (!FormDialog.confirm(panel, "Mở khoá nhập voucher",
					"Mở khoá ô voucher cho " + lock.employeeId() + " - " + Ui.text(lock.employeeName()) + "?")) {
				return null;
			}
			return () -> api.unlockVoucherEntry(lock.employeeId());
		});
		if (unlocked != null) {
			Toasts.success("Đã mở khoá ô voucher cho " + unlocked.employeeId() + " - "
					+ Ui.text(unlocked.employeeName()) + " (xoá " + unlocked.clearedAttempts() + " lần nhập sai)");
		}
	}
}
