package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridLayout;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JSplitPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.PromotionDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.promotion.PromotionDetailDto;
import com.omegabook.common.dto.promotion.PromotionLogDto;
import com.omegabook.common.dto.promotion.PromotionProductDto;
import com.omegabook.common.dto.promotion.PromotionSummaryDto;
import com.omegabook.common.dto.promotion.PromotionWarningDto;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.PromotionKind;
import com.omegabook.common.enums.PromotionStatus;

/**
 * Chương trình khuyến mãi (thay hai màn hình RMI cũ), hai thẻ: khuyến mãi sản phẩm và khuyến mãi hoá đơn. Mọi nhân
 * viên xem được; thêm, sửa, kích hoạt, dừng, xoá nháp cần quyền quản lí khuyến mãi tại mọi cửa hàng chương trình
 * áp dụng (server kiểm tra lại).
 */
public final class Promotion_GUI extends JPanel {

	private static final long serialVersionUID = 1L;

	private final transient OmegaBookApi api = ClientContext.api();
	private transient List<StoreDto> stores = List.of();
	private final List<KindPanel> panels = new ArrayList<>();

	public Promotion_GUI() {
		setLayout(new BorderLayout());
		setBorder(BorderFactory.createEmptyBorder(6, 6, 6, 6));
		JTabbedPane tabs = new JTabbedPane();
		for (PromotionKind kind : PromotionKind.values()) {
			KindPanel panel = new KindPanel(kind);
			panels.add(panel);
			tabs.addTab(kind == PromotionKind.PRODUCT ? "Khuyến mãi sản phẩm" : "Khuyến mãi hoá đơn", panel);
		}
		add(tabs, BorderLayout.CENTER);
		Background.run(api::stores, loaded -> {
			stores = loaded;
			panels.forEach(KindPanel::storesLoaded);
		}, error -> Toasts.error("Không tải được danh sách cửa hàng: ", error));
		panels.forEach(panel -> panel.load(0, null));
	}

	// ---------------------------------------------------------------- hiển thị chung

	static String discountText(PromotionDto promotion) {
		return switch (promotion.discountType()) {
		case PERCENT -> trimNumber(promotion.discount()) + "%";
		case PRICE -> Money.vnd(promotion.discount());
		case FIXED_PRICE -> "Đồng giá " + Money.vnd(promotion.discount());
		};
	}

	static String audienceText(PromotionDto promotion) {
		if (!promotion.membersOnly()) {
			return "Mọi khách";
		}
		CustomerRank rank = promotion.minimumRank();
		return rank == null || rank == CustomerRank.NOTHING ? "Thành viên" : "Thành viên từ hạng " + rank.displayName();
	}

	private static String trimNumber(double value) {
		return value == Math.rint(value) ? String.valueOf((long) value) : String.valueOf(value);
	}

	private static String period(PromotionDto promotion) {
		return Ui.format(promotion.startedDate()) + " - " + Ui.format(promotion.endedDate());
	}

	// ---------------------------------------------------------------- một thẻ (một loại khuyến mãi)

	private final class KindPanel extends JPanel {

		private static final long serialVersionUID = 1L;
		private static final int PAGE_SIZE = 50;

		private final PromotionKind kind;
		private final boolean manager = ClientContext.canAnywhere(Permission.PROMOTION_MANAGE);

		private final JTextField txt_search = new JTextField(16);
		private final JComboBox<PromotionStatus> cmb_status = Ui.enumCombo(true, PromotionStatus.values());
		private final JComboBox<Choice<String>> cmb_store = new JComboBox<>();
		private final JButton btn_search = Ui.button("Lọc", "filter.svg");
		private final JButton btn_reset = Ui.button("Làm mới", "refresh.svg");
		private final JButton btn_previous = Ui.button(null, "prev.svg");
		private final JButton btn_next = Ui.button(null, "next.svg");
		private final JLabel lbl_page = new JLabel("0/0");
		private final JButton btn_create = Ui.primaryButton("Thêm", "add.svg");
		private final JButton btn_edit = Ui.button("Sửa", "update.svg");
		private final JButton btn_activate = Ui.button("Kích hoạt", "check.svg");
		private final JButton btn_stop = Ui.button("Dừng", "close.svg");
		private final JButton btn_delete = Ui.button("Xoá nháp", "clear.svg");

		private final DefaultTableModel listModel;
		private final JTable listTable;
		private final Map<String, JLabel> info = new LinkedHashMap<>();
		private final DefaultTableModel productModel = Ui.readOnlyModel("Mã sản phẩm", "Tên sản phẩm", "Giá bán",
				"Giá khuyến mãi", "Giá vốn");
		private final DefaultTableModel warningModel = Ui.readOnlyModel("Loại", "Mã sản phẩm", "Tên sản phẩm",
				"Nội dung");
		private final DefaultTableModel historyModel = Ui.readOnlyModel("Thời điểm", "Nhân viên", "Thao tác",
				"Chi tiết");
		private final JTabbedPane detailTabs = new JTabbedPane();
		private final BusyGuard guard;

		private transient List<PromotionSummaryDto> items = List.of();
		private transient PromotionDetailDto shown;
		private String search;
		private PromotionStatus status;
		private String storeId;
		private int page;
		private int totalPages;
		private int detailRequest;

		KindPanel(PromotionKind kind) {
			this.kind = kind;
			setLayout(new BorderLayout(0, 6));
			listModel = kind == PromotionKind.PRODUCT
					? Ui.readOnlyModel("Mã", "Tên chương trình", "Mức giảm", "Thời gian", "Áp dụng tại",
							"Số sản phẩm", "Đổi trả", "Trạng thái")
					: Ui.readOnlyModel("Mã", "Tên chương trình", "Mức giảm", "Giảm tối đa", "Đơn tối thiểu",
							"Đối tượng", "Thời gian", "Áp dụng tại", "Trạng thái");
			listTable = Ui.table(listModel);
			if (kind == PromotionKind.PRODUCT) {
				Ui.columnWidths(listTable, 140, 260, 150, 170, 200, 90, 70, 110);
				Ui.alignRight(listTable, 2, 5);
			} else {
				Ui.columnWidths(listTable, 140, 240, 100, 110, 110, 170, 170, 180, 110);
				Ui.alignRight(listTable, 2, 3, 4);
			}

			// Bộ lọc
			txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã hoặc tên chương trình");
			txt_search.addActionListener(e -> applyFilters());
			btn_search.addActionListener(e -> applyFilters());
			btn_reset.addActionListener(e -> resetFilters());
			cmb_store.addItem(Choice.all("Tất cả cửa hàng"));
			JPanel filters = new JPanel(new java.awt.FlowLayout(java.awt.FlowLayout.LEFT, 8, 4));
			for (Component component : List.of(new JLabel("Tìm:"), txt_search, new JLabel("Trạng thái:"), cmb_status,
					new JLabel("Áp dụng tại:"), cmb_store, btn_search, btn_reset)) {
				filters.add(component);
			}
			add(Ui.titled("Lọc", filters), BorderLayout.NORTH);

			// Danh sách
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

			// Chi tiết
			String[] fields = kind == PromotionKind.PRODUCT
					? new String[] { "Mã", "Tên", "Trạng thái", "Mức giảm", "Thời gian", "Áp dụng tại", "Đổi trả",
							"Mô tả", "Dừng", "Lí do dừng" }
					: new String[] { "Mã", "Tên", "Trạng thái", "Mức giảm", "Giảm tối đa", "Đơn tối thiểu",
							"Đối tượng", "Hàng đang giảm giá", "Thời gian", "Áp dụng tại", "Mô tả", "Dừng",
							"Lí do dừng" };
			JPanel infoGrid = new JPanel(new GridLayout((fields.length + 1) / 2, 4, 8, 4));
			for (String field : fields) {
				JLabel value = new JLabel();
				info.put(field, value);
				infoGrid.add(Ui.bold(field + ":"));
				infoGrid.add(value);
			}
			if (kind == PromotionKind.PRODUCT) {
				JTable products = Ui.table(productModel);
				Ui.alignRight(products, 2, 3, 4);
				Ui.columnWidths(products, 130, 360, 110, 120, 110);
				detailTabs.addTab("Sản phẩm", new JScrollPane(products));
			}
			JTable warnings = Ui.table(warningModel);
			Ui.columnWidths(warnings, 120, 120, 260, 520);
			detailTabs.addTab("Cảnh báo", new JScrollPane(warnings));
			JTable history = Ui.table(historyModel);
			Ui.columnWidths(history, 130, 170, 100, 620);
			detailTabs.addTab("Lịch sử", new JScrollPane(history));
			JPanel detail = new JPanel(new BorderLayout(0, 6));
			detail.add(infoGrid, BorderLayout.NORTH);
			detail.add(detailTabs, BorderLayout.CENTER);

			JSplitPane split = new JSplitPane(JSplitPane.VERTICAL_SPLIT,
					Ui.titled(kind == PromotionKind.PRODUCT ? "Chương trình khuyến mãi sản phẩm"
							: "Chương trình khuyến mãi hoá đơn", list),
					Ui.titled("Chi tiết", detail));
			split.setResizeWeight(0.45);
			add(split, BorderLayout.CENTER);

			guard = new BusyGuard(this, btn_search, btn_reset, btn_previous, btn_next, btn_create, btn_edit,
					btn_activate, btn_stop, btn_delete);
			clearDetail();
		}

		void storesLoaded() {
			for (StoreDto store : stores) {
				cmb_store.addItem(new Choice<>(store.name(), store.storeId()));
			}
		}

		// ------------------------------------------------------------ danh sách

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

		void load(int newPage, String selectId) {
			String q = search;
			PromotionStatus s = status;
			String store = storeId;
			guard.run(() -> api.promotions(q, kind, s, store, Math.max(0, newPage), PAGE_SIZE), result -> {
				render(result);
				if (selectId != null) {
					select(selectId);
				}
			}, "Không tải được danh sách khuyến mãi: ");
		}

		private void render(PageResponse<PromotionSummaryDto> result) {
			items = result.content();
			page = result.page();
			totalPages = result.totalPages();
			listModel.setRowCount(0);
			for (PromotionSummaryDto item : items) {
				listModel.addRow(row(item));
			}
			lbl_page.setText(totalPages == 0 ? "0/0" : (page + 1) + "/" + totalPages);
			btn_previous.setEnabled(page > 0);
			btn_next.setEnabled(page + 1 < totalPages);
			clearDetail();
		}

		private Object[] row(PromotionSummaryDto item) {
			PromotionDto p = item.promotion();
			String where = item.allStores() ? "Toàn chuỗi" : String.join(", ", item.storeNames());
			if (kind == PromotionKind.PRODUCT) {
				return new Object[] { p.promotionId(), p.name(), discountText(p), period(p), where,
						item.productCount(), p.allowReturns() ? "Có" : "Không", item.status().displayName() };
			}
			return new Object[] { p.promotionId(), p.name(), discountText(p),
					p.maxDiscount() == null ? "" : Money.vnd(p.maxDiscount()), Money.vnd(p.minSubtotal()),
					audienceText(p), period(p), where, item.status().displayName() };
		}

		private void select(String id) {
			for (int i = 0; i < items.size(); i++) {
				if (items.get(i).promotion().promotionId().equals(id)) {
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
			String id = items.get(listTable.convertRowIndexToModel(row)).promotion().promotionId();
			Background.run(() -> api.promotion(id), detail -> {
				if (request == detailRequest) {
					display(detail);
				}
			}, error -> {
				if (request == detailRequest) {
					Toasts.error("Không tải được chi tiết chương trình: ", error);
				}
			});
		}

		// ------------------------------------------------------------ chi tiết

		private void clearDetail() {
			shown = null;
			info.values().forEach(label -> label.setText(""));
			productModel.setRowCount(0);
			warningModel.setRowCount(0);
			historyModel.setRowCount(0);
			updateActions();
		}

		private void display(PromotionDetailDto detail) {
			shown = detail;
			PromotionDto p = detail.promotion();
			set("Mã", p.promotionId());
			set("Tên", p.name());
			set("Trạng thái", detail.status().displayName());
			set("Mức giảm", discountText(p));
			set("Thời gian", period(p) + " (tính cả hai ngày)");
			set("Áp dụng tại", detail.allStores() ? "Toàn chuỗi"
					: String.join(", ", detail.stores().stream().map(StoreDto::name).toList()));
			set("Mô tả", Ui.text(detail.description()));
			set("Dừng", detail.stoppedAt() == null ? ""
					: Ui.format(detail.stoppedAt()) + " bởi " + Ui.text(detail.stoppedByName()));
			set("Lí do dừng", Ui.text(detail.stopReason()));
			if (kind == PromotionKind.PRODUCT) {
				set("Đổi trả", p.allowReturns() ? "Cho đổi trả" : "Không đổi trả (chỉ đổi hàng lỗi 1-1)");
			} else {
				set("Giảm tối đa", p.maxDiscount() == null ? "Không giới hạn" : Money.vnd(p.maxDiscount()));
				set("Đơn tối thiểu", Money.vnd(p.minSubtotal()));
				set("Đối tượng", audienceText(p));
				set("Hàng đang giảm giá", p.excludeDiscountedItems() ? "Không tính vào đơn, không giảm thêm"
						: "Vẫn tính và được giảm thêm");
			}
			productModel.setRowCount(0);
			for (PromotionProductDto product : detail.products()) {
				productModel.addRow(new Object[] { product.productId(), product.name(), Money.vnd(product.price()),
						Money.vnd(product.promotionPrice()),
						product.costPrice() == null ? "" : Money.vnd(product.costPrice()) });
			}
			warningModel.setRowCount(0);
			for (PromotionWarningDto warning : detail.warnings()) {
				warningModel.addRow(new Object[] {
						"OVERLAP".equals(warning.type()) ? "Trùng chương trình" : "Dưới giá vốn",
						warning.productId(), warning.productName(), warning.message() });
			}
			int warningTab = detailTabs.indexOfTab("Cảnh báo");
			detailTabs.setTitleAt(warningTab,
					detail.warnings().isEmpty() ? "Cảnh báo" : "Cảnh báo (" + detail.warnings().size() + ")");
			historyModel.setRowCount(0);
			for (PromotionLogDto log : detail.history()) {
				historyModel.addRow(new Object[] { Ui.format(log.at()), Ui.text(log.employeeName()),
						log.action().displayName(), Ui.text(log.detail()) });
			}
			updateActions();
		}

		private void set(String field, String value) {
			JLabel label = info.get(field);
			if (label != null) {
				label.setText(value);
				label.setToolTipText(value != null && value.length() > 40 ? value : null);
			}
		}

		/** Có quyền quản lí khuyến mãi ở mọi cửa hàng chương trình áp dụng. */
		private boolean canManage(PromotionDetailDto detail) {
			if (detail.allStores()) {
				return !stores.isEmpty() && stores.stream()
						.allMatch(store -> ClientContext.canAt(Permission.PROMOTION_MANAGE, store.storeId()));
			}
			return detail.stores().stream()
					.allMatch(store -> ClientContext.canAt(Permission.PROMOTION_MANAGE, store.storeId()));
		}

		private void updateActions() {
			PromotionDetailDto detail = guard != null && guard.isBusy() ? null : shown;
			boolean can = detail != null && canManage(detail);
			PromotionStatus s = detail == null ? null : detail.status();
			btn_edit.setEnabled(can && PromotionEditor.editable(s));
			btn_activate.setEnabled(can && s == PromotionStatus.DRAFT);
			btn_stop.setEnabled(can && (s == PromotionStatus.SCHEDULED || s == PromotionStatus.RUNNING));
			btn_delete.setEnabled(can && s == PromotionStatus.DRAFT);
		}

		// ------------------------------------------------------------ thao tác

		private void create() {
			PromotionDetailDto created = PromotionEditor.create(this, kind, stores);
			if (created != null) {
				Toasts.success("Đã lưu nháp chương trình " + created.promotion().promotionId()
						+ ". Bấm \"Kích hoạt\" để áp dụng");
				load(0, created.promotion().promotionId());
			}
		}

		private void edit() {
			if (shown == null) {
				return;
			}
			PromotionDetailDto updated = PromotionEditor.edit(this, shown, stores);
			if (updated != null) {
				Toasts.success("Đã lưu chương trình " + updated.promotion().promotionId());
				load(page, updated.promotion().promotionId());
			}
		}

		private void activate() {
			PromotionDetailDto detail = shown;
			if (detail == null) {
				return;
			}
			StringBuilder message = new StringBuilder("Kích hoạt chương trình \"" + detail.promotion().name()
					+ "\"?\nChương trình áp dụng từ " + period(detail.promotion()) + ".");
			if (!detail.warnings().isEmpty()) {
				message.append("\n\nLưu ý:");
				detail.warnings().stream().limit(8).forEach(warning -> message.append("\n- ")
						.append(warning.productId()).append(": ").append(warning.message()));
				if (detail.warnings().size() > 8) {
					message.append("\n... và ").append(detail.warnings().size() - 8).append(" cảnh báo khác");
				}
			}
			if (!FormDialog.confirm(this, "Kích hoạt khuyến mãi", message.toString())) {
				return;
			}
			String id = detail.promotion().promotionId();
			guard.run(() -> api.activatePromotion(id), result -> {
				Toasts.success("Đã kích hoạt chương trình " + id);
				load(page, id);
			}, "Không kích hoạt được: ");
		}

		private void stop() {
			PromotionDetailDto detail = shown;
			if (detail == null) {
				return;
			}
			String reason = FormDialog.askReason(this, "Dừng khuyến mãi",
					"Dừng chương trình \"" + detail.promotion().name()
							+ "\" ngay bây giờ? Hoá đơn tính tiền sau lúc này không còn được hưởng.\nLí do:");
			if (reason == null) {
				return;
			}
			String id = detail.promotion().promotionId();
			guard.run(() -> api.stopPromotion(id, reason), result -> {
				Toasts.success("Đã dừng chương trình " + id);
				load(page, id);
			}, "Không dừng được: ");
		}

		private void delete() {
			PromotionDetailDto detail = shown;
			if (detail == null || !FormDialog.confirm(this, "Xoá nháp",
					"Xoá chương trình nháp \"" + detail.promotion().name() + "\"?")) {
				return;
			}
			String id = detail.promotion().promotionId();
			guard.run(() -> {
				api.deletePromotion(id);
				return id;
			}, deleted -> {
				Toasts.success("Đã xoá chương trình nháp " + deleted);
				load(page, null);
			}, "Không xoá được: ");
		}
	}

	/** Mức giảm của chương trình hiển thị cho thu ngân (dùng ở màn hình bán hàng). */
	static String describe(PromotionDto promotion) {
		StringBuilder text = new StringBuilder(discountText(promotion));
		if (promotion.discountType() == DiscountType.PERCENT && promotion.maxDiscount() != null) {
			text.append(", tối đa ").append(Money.vnd(promotion.maxDiscount()));
		}
		if (promotion.minSubtotal() > 0) {
			text.append(", đơn từ ").append(Money.vnd(promotion.minSubtotal()));
		}
		if (promotion.membersOnly()) {
			text.append(", ").append(audienceText(promotion).toLowerCase(java.util.Locale.forLanguageTag("vi-VN")));
		}
		return text.toString();
	}
}
