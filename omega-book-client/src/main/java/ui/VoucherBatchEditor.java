package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.Insets;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Callable;

import javax.swing.ButtonGroup;
import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JComponent;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.event.DocumentEvent;
import javax.swing.event.DocumentListener;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.inventory.StoreDto;
import com.omegabook.common.dto.voucher.VoucherBatchDetailDto;
import com.omegabook.common.dto.voucher.VoucherBatchDto;
import com.omegabook.common.dto.voucher.VoucherBatchRequest;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.DiscountType;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.VoucherBatchStatus;
import com.omegabook.common.voucher.VoucherCodes;
import com.toedter.calendar.JDateChooser;

/**
 * Hộp thoại thêm, sửa đợt phát hành voucher. Đợt nháp sửa được mọi thứ (tiền tố bị khoá khi đợt đã có mã); đợt đã
 * kích hoạt chỉ sửa được tên, mô tả và ngày kết thúc (server kiểm tra lại); các ô khác bị khoá.
 */
final class VoucherBatchEditor {

	/** Phần ngẫu nhiên mẫu để hiển thị ví dụ mã theo tiền tố đang gõ. */
	private static final String SAMPLE_BODY = "K7QM8XPA";

	private final transient OmegaBookApi api = ClientContext.api();
	private final VoucherBatchDetailDto editing;
	/** Đợt đã kích hoạt: chỉ đổi tên, mô tả, ngày kết thúc. */
	private final boolean limited;
	/** Đợt đã có mã: không đổi tiền tố. */
	private final boolean prefixFrozen;
	private final List<StoreDto> stores;

	private final JTextField txt_name = new JTextField(30);
	private final JTextArea txt_description = new JTextArea(2, 30);
	private final JTextField txt_prefix = new JTextField(8);
	private final JLabel lbl_prefix = new JLabel();
	private final JComboBox<DiscountType> cmb_discountType = Ui.enumCombo(false, DiscountType.PRICE,
			DiscountType.PERCENT);
	private final JTextField txt_discount = new JTextField(10);
	private final JLabel lbl_discountUnit = new JLabel();
	private final JTextField txt_maxDiscount = new JTextField(10);
	private final JTextField txt_minSubtotal = new JTextField("0", 10);
	private final JRadioButton rad_everyone = new JRadioButton("Mọi khách (kể cả khách lẻ)", true);
	private final JRadioButton rad_members = new JRadioButton("Thành viên từ hạng");
	private final JComboBox<CustomerRank> cmb_rank = Ui.enumCombo(false, CustomerRank.values());
	private final JCheckBox chk_combine = new JCheckBox("Dùng cùng khuyến mãi hoá đơn (voucher tính sau, trên phần còn lại)");
	private final JCheckBox chk_excludeDiscounted = new JCheckBox("Không áp dụng cho hàng đang giảm giá");
	private final JCheckBox chk_customerBound = new JCheckBox("Mã gắn tên: phát hành cho từng thành viên, chỉ người đó dùng được");
	private final JDateChooser date_start = Ui.dateChooser();
	private final JDateChooser date_end = Ui.dateChooser();
	private final JTextField txt_validDays = new JTextField(5);
	private final JRadioButton rad_allStores = new JRadioButton("Toàn chuỗi", true);
	private final JRadioButton rad_someStores = new JRadioButton("Chọn cửa hàng:");
	private final Map<String, JCheckBox> storeBoxes = new LinkedHashMap<>();

	private VoucherBatchEditor(VoucherBatchDetailDto editing, List<StoreDto> stores) {
		this.editing = editing;
		this.limited = editing != null && editing.status() != VoucherBatchStatus.DRAFT;
		this.prefixFrozen = editing != null && (limited || editing.counts().total() > 0);
		this.stores = stores;
	}

	/** Thêm đợt mới (lưu thành nháp). */
	static VoucherBatchDetailDto create(Component parent, List<StoreDto> stores) {
		VoucherBatchEditor editor = new VoucherBatchEditor(null, stores);
		editor.fillDefaults();
		return FormDialog.show(parent, "Thêm đợt phát hành voucher", editor.content(), "Lưu nháp", editor::submit);
	}

	static VoucherBatchDetailDto edit(Component parent, VoucherBatchDetailDto batch, List<StoreDto> stores) {
		VoucherBatchEditor editor = new VoucherBatchEditor(batch, stores);
		editor.fill(batch);
		return FormDialog.show(parent, "Sửa đợt " + batch.batch().batchId(), editor.content(), "Lưu",
				editor::submit);
	}

	/** Sửa được (một phần hoặc toàn bộ): nháp, đang chạy, hết hạn. Đợt đã dừng không sửa được. */
	static boolean editable(VoucherBatchStatus status) {
		return status == VoucherBatchStatus.DRAFT || status == VoucherBatchStatus.ACTIVE
				|| status == VoucherBatchStatus.ENDED;
	}

	/**
	 * Thông báo về tiền tố đang gõ: lí do không dùng được, hoặc ví dụ mã sẽ sinh ra ("Ví dụ: TET26-K7QM-8XPA-R").
	 */
	static String prefixHint(String prefix) {
		String problem = VoucherCodes.prefixProblem(prefix);
		if (problem != null) {
			return problem;
		}
		String body = VoucherCodes.normalizePrefix(prefix) + SAMPLE_BODY;
		return "Ví dụ mã: " + VoucherCodes.format(body + VoucherCodes.checkChar(body));
	}

	// ---------------------------------------------------------------- giao diện

	private JComponent content() {
		JPanel form = new JPanel(new GridBagLayout());
		int row = 0;
		if (limited) {
			JLabel note = new JLabel("<html>Đợt đã kích hoạt: chỉ sửa được tên, mô tả và ngày kết thúc."
					+ "<br>Muốn đổi mức giảm, điều kiện, cửa hàng... hãy dừng đợt rồi tạo đợt mới.</html>");
			note.putClientProperty(FlatClientProperties.STYLE, "foreground:$Component.warning.focusedBorderColor");
			addRow(form, row++, null, note);
		}
		txt_name.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Ví dụ: Tết 2026 tặng khách thân thiết");
		addRow(form, row++, "Tên đợt (*)", txt_name);
		txt_description.setLineWrap(true);
		txt_description.setWrapStyleWord(true);
		addRow(form, row++, "Mô tả (in lên phiếu)", new JScrollPane(txt_description));

		txt_prefix.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Ví dụ: TET26");
		txt_prefix.getDocument().addDocumentListener(new DocumentListener() {
			@Override
			public void insertUpdate(DocumentEvent e) {
				updatePrefixHint();
			}

			@Override
			public void removeUpdate(DocumentEvent e) {
				updatePrefixHint();
			}

			@Override
			public void changedUpdate(DocumentEvent e) {
				updatePrefixHint();
			}
		});
		addRow(form, row++, "Tiền tố của mã", Ui.row(txt_prefix, lbl_prefix));

		addRow(form, row++, "Cách giảm", Ui.row(cmb_discountType, new JLabel("Mức:"), txt_discount, lbl_discountUnit));
		cmb_discountType.addActionListener(e -> updateDiscountFields());
		addRow(form, row++, "Giảm tối đa", Ui.row(txt_maxDiscount, new JLabel("(chỉ với giảm %; để trống: không giới hạn)")));
		addRow(form, row++, "Đơn tối thiểu",
				Ui.row(txt_minSubtotal, new JLabel("(tính trên phần hàng được giảm)")));
		ButtonGroup audience = new ButtonGroup();
		audience.add(rad_everyone);
		audience.add(rad_members);
		rad_everyone.addActionListener(e -> cmb_rank.setEnabled(false));
		rad_members.addActionListener(e -> cmb_rank.setEnabled(!limited));
		addRow(form, row++, "Đối tượng", Ui.row(rad_everyone, rad_members, cmb_rank));
		chk_combine.setToolTipText("Tắt (mặc định): voucher thay khuyến mãi hoá đơn, hoá đơn dùng mã thì không có"
				+ " khuyến mãi hoá đơn");
		chk_excludeDiscounted.setToolTipText("Bật thì hàng đang hưởng khuyến mãi sản phẩm không tính vào đơn tối "
				+ "thiểu và không được giảm thêm");
		addRow(form, row++, null, chk_combine);
		addRow(form, row++, null, chk_excludeDiscounted);
		addRow(form, row++, null, chk_customerBound);

		addRow(form, row++, "Thời gian của đợt", Ui.row(new JLabel("Từ"), date_start, new JLabel("đến"), date_end,
				new JLabel("(tính cả hai ngày; để trống ngày bắt đầu: dùng được ngay khi phát hành)")));
		addRow(form, row++, "Số ngày dùng", Ui.row(txt_validDays, new JLabel(
				"ngày kể từ ngày phát hành (để trống: theo ngày kết thúc của đợt; có cả hai thì lấy hạn sớm hơn)")));
		addRow(form, row++, "Áp dụng tại", storesPanel());

		lock();
		updateDiscountFields();
		updatePrefixHint();
		return form;
	}

	private static void addRow(JPanel form, int row, String label, Component field) {
		GridBagConstraints c = new GridBagConstraints();
		c.gridy = row;
		c.insets = new Insets(3, 0, 3, 8);
		c.anchor = GridBagConstraints.WEST;
		if (label != null) {
			c.gridx = 0;
			form.add(new JLabel(label + ":"), c);
		}
		c.gridx = 1;
		c.fill = GridBagConstraints.HORIZONTAL;
		c.weightx = 1;
		form.add(field, c);
	}

	private JComponent storesPanel() {
		ButtonGroup group = new ButtonGroup();
		group.add(rad_allStores);
		group.add(rad_someStores);
		JPanel list = new JPanel(new GridLayout(0, 2, 8, 0));
		for (StoreDto store : stores) {
			JCheckBox box = new JCheckBox(store.name());
			boolean allowed = ClientContext.canAt(Permission.VOUCHER_MANAGE, store.storeId());
			box.setToolTipText(allowed ? store.storeId() + " - " + store.address()
					: "Bạn không có quyền quản lí voucher tại cửa hàng này");
			box.setEnabled(allowed);
			storeBoxes.put(store.storeId(), box);
			list.add(box);
		}
		rad_allStores.addActionListener(e -> updateStoreBoxes());
		rad_someStores.addActionListener(e -> updateStoreBoxes());
		JPanel panel = new JPanel(new BorderLayout());
		panel.add(Ui.row(rad_allStores, rad_someStores), BorderLayout.NORTH);
		panel.add(list, BorderLayout.CENTER);
		return panel;
	}

	private void updateStoreBoxes() {
		boolean some = rad_someStores.isSelected() && !limited;
		storeBoxes.forEach((id, box) -> box.setEnabled(some && ClientContext.canAt(Permission.VOUCHER_MANAGE, id)));
	}

	private void updatePrefixHint() {
		String problem = VoucherCodes.prefixProblem(txt_prefix.getText());
		lbl_prefix.setText(prefixHint(txt_prefix.getText()) + (prefixFrozen ? " (đợt đã có mã, không đổi được)" : ""));
		lbl_prefix.putClientProperty(FlatClientProperties.STYLE,
				problem == null ? "foreground: $Label.disabledForeground" : "foreground: $Component.error.focusedBorderColor");
		txt_prefix.putClientProperty(FlatClientProperties.OUTLINE, problem == null ? null : FlatClientProperties.OUTLINE_ERROR);
	}

	private void lock() {
		if (prefixFrozen) {
			txt_prefix.setEnabled(false);
		}
		if (!limited) {
			return;
		}
		for (JComponent field : List.of(cmb_discountType, txt_discount, txt_maxDiscount, txt_minSubtotal, rad_everyone,
				rad_members, cmb_rank, chk_combine, chk_excludeDiscounted, chk_customerBound, txt_validDays,
				rad_allStores, rad_someStores)) {
			field.setEnabled(false);
		}
		date_start.setEnabled(false);
		storeBoxes.values().forEach(box -> box.setEnabled(false));
	}

	private void updateDiscountFields() {
		DiscountType type = Ui.selected(cmb_discountType);
		lbl_discountUnit.setText(type == DiscountType.PERCENT ? "% tiền hàng được giảm" : "đ trên hoá đơn");
		txt_maxDiscount.setEnabled(!limited && type == DiscountType.PERCENT);
		if (type != DiscountType.PERCENT) {
			txt_maxDiscount.setText("");
		}
	}

	// ---------------------------------------------------------------- dữ liệu

	private void fillDefaults() {
		LocalDate today = LocalDate.now();
		date_start.setDate(toDate(today));
		date_end.setDate(toDate(today.plusDays(30)));
		cmb_rank.setEnabled(false);
		boolean everyStore = stores.stream()
				.allMatch(store -> ClientContext.canAt(Permission.VOUCHER_MANAGE, store.storeId()));
		if (everyStore) {
			rad_allStores.setSelected(true);
		} else {
			rad_someStores.setSelected(true);
			rad_allStores.setEnabled(false);
			rad_allStores.setToolTipText("Đợt toàn chuỗi cần quyền quản lí voucher ở mọi cửa hàng");
			JCheckBox home = storeBoxes.get(ClientContext.homeStoreId());
			if (home != null && home.isEnabled()) {
				home.setSelected(true);
			}
		}
		updateStoreBoxes();
	}

	private void fill(VoucherBatchDetailDto detail) {
		VoucherBatchDto batch = detail.batch();
		txt_name.setText(batch.name());
		txt_description.setText(Ui.text(detail.description()));
		txt_prefix.setText(Ui.text(batch.prefix()));
		cmb_discountType.setSelectedItem(batch.discountType());
		txt_discount.setText(number(batch.discount()));
		txt_maxDiscount.setText(batch.maxDiscount() == null ? "" : number(batch.maxDiscount()));
		txt_minSubtotal.setText(number(batch.minSubtotal()));
		rad_members.setSelected(batch.membersOnly());
		rad_everyone.setSelected(!batch.membersOnly());
		cmb_rank.setSelectedItem(batch.minimumRank() == null ? CustomerRank.NOTHING : batch.minimumRank());
		cmb_rank.setEnabled(batch.membersOnly() && !limited);
		chk_combine.setSelected(batch.combineWithOrderPromotion());
		chk_excludeDiscounted.setSelected(batch.excludeDiscountedItems());
		chk_customerBound.setSelected(batch.customerBound());
		date_start.setDate(toDate(batch.startDate()));
		date_end.setDate(toDate(batch.endDate()));
		txt_validDays.setText(batch.validDays() == null ? "" : String.valueOf(batch.validDays()));
		rad_allStores.setSelected(detail.allStores());
		rad_someStores.setSelected(!detail.allStores());
		detail.stores().forEach(store -> {
			JCheckBox box = storeBoxes.get(store.storeId());
			if (box != null) {
				box.setSelected(true);
			}
		});
		updateStoreBoxes();
	}

	// ---------------------------------------------------------------- gửi

	private Callable<VoucherBatchDetailDto> submit() {
		String name = txt_name.getText().trim();
		if (name.isEmpty()) {
			return FormDialog.invalid(txt_name, "Vui lòng nhập tên đợt phát hành");
		}
		String description = blankToNull(txt_description.getText());
		LocalDate end = Ui.localDate(date_end);
		if (limited) {
			return limitedRequest(name, description, end);
		}
		String prefixProblem = VoucherCodes.prefixProblem(txt_prefix.getText());
		if (prefixProblem != null) {
			return FormDialog.invalid(txt_prefix, prefixProblem);
		}
		String prefix = VoucherCodes.normalizePrefix(txt_prefix.getText());
		DiscountType type = Ui.selected(cmb_discountType);
		Double discount = type == DiscountType.PERCENT ? percent(txt_discount) : Ui.amount(txt_discount);
		if (discount == null || discount <= 0) {
			return FormDialog.invalid(txt_discount, "Mức giảm phải là số lớn hơn 0");
		}
		if (type == DiscountType.PERCENT && discount > 100) {
			return FormDialog.invalid(txt_discount, "Mức giảm theo % không được lớn hơn 100");
		}
		Double maxDiscount = null;
		if (type == DiscountType.PERCENT && !txt_maxDiscount.getText().isBlank()) {
			maxDiscount = Ui.amount(txt_maxDiscount);
			if (maxDiscount == null || maxDiscount <= 0) {
				return FormDialog.invalid(txt_maxDiscount, "Giảm tối đa phải là số tiền lớn hơn 0");
			}
		}
		Double minSubtotal = txt_minSubtotal.getText().isBlank() ? Double.valueOf(0) : Ui.amount(txt_minSubtotal);
		if (minSubtotal == null || minSubtotal < 0) {
			return FormDialog.invalid(txt_minSubtotal, "Đơn tối thiểu phải là số tiền không âm");
		}
		boolean membersOnly = rad_members.isSelected();
		CustomerRank rank = membersOnly ? Ui.selected(cmb_rank) : null;
		LocalDate start = Ui.localDate(date_start);
		Integer validDays = null;
		if (!txt_validDays.getText().isBlank()) {
			validDays = Ui.nonNegativeInt(txt_validDays);
			if (validDays == null || validDays <= 0 || validDays > 3650) {
				return FormDialog.invalid(txt_validDays, "Số ngày dùng phải là số nguyên từ 1 đến 3650");
			}
		}
		if (end == null && validDays == null) {
			return FormDialog.invalid(date_end, "Hãy chọn ngày kết thúc của đợt hoặc nhập số ngày dùng của mã");
		}
		if (start != null && end != null && end.isBefore(start)) {
			return FormDialog.invalid(date_end, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		if (end != null && end.isBefore(LocalDate.now())) {
			return FormDialog.invalid(date_end, "Ngày kết thúc không được trước hôm nay");
		}
		List<String> storeIds = new ArrayList<>();
		if (rad_someStores.isSelected()) {
			storeBoxes.forEach((id, box) -> {
				if (box.isSelected()) {
					storeIds.add(id);
				}
			});
			if (storeIds.isEmpty()) {
				return FormDialog.invalid(rad_someStores, "Hãy chọn ít nhất một cửa hàng");
			}
		}
		VoucherBatchRequest request = new VoucherBatchRequest(name, description, prefix.isEmpty() ? null : prefix,
				type, discount, maxDiscount, minSubtotal, membersOnly, rank, chk_combine.isSelected(),
				chk_excludeDiscounted.isSelected(), chk_customerBound.isSelected(), start, end, validDays, storeIds);
		if (editing == null) {
			return () -> api.createVoucherBatch(request);
		}
		String id = editing.batch().batchId();
		return () -> api.updateVoucherBatch(id, request);
	}

	/** Đợt đã kích hoạt: giữ nguyên mọi trường như server đang lưu, chỉ thay tên, mô tả, ngày kết thúc. */
	private Callable<VoucherBatchDetailDto> limitedRequest(String name, String description, LocalDate end) {
		VoucherBatchDto b = editing.batch();
		if (end == null && b.validDays() == null) {
			return FormDialog.invalid(date_end, "Đợt không có số ngày dùng nên phải có ngày kết thúc");
		}
		if (end != null && b.startDate() != null && end.isBefore(b.startDate())) {
			return FormDialog.invalid(date_end, "Ngày kết thúc phải từ ngày bắt đầu trở đi");
		}
		if (end != null && !end.equals(b.endDate()) && end.isBefore(LocalDate.now())) {
			return FormDialog.invalid(date_end, "Ngày kết thúc mới không được trước hôm nay");
		}
		List<String> storeIds = editing.allStores() ? List.of()
				: editing.stores().stream().map(StoreDto::storeId).toList();
		VoucherBatchRequest request = new VoucherBatchRequest(name, description, b.prefix(), b.discountType(),
				b.discount(), b.maxDiscount(), b.minSubtotal(), b.membersOnly(), b.minimumRank(),
				b.combineWithOrderPromotion(), b.excludeDiscountedItems(), b.customerBound(), b.startDate(), end,
				b.validDays(), storeIds);
		String id = b.batchId();
		return () -> api.updateVoucherBatch(id, request);
	}

	/** Phần trăm, chấp nhận dấu phẩy hoặc chấm thập phân ("12,5" hoặc "12.5"). */
	private static Double percent(JTextField field) {
		try {
			double value = Double.parseDouble(field.getText().trim().replace("%", "").replace(',', '.'));
			return Double.isFinite(value) ? value : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	private static String number(double value) {
		return value == Math.rint(value) ? String.format(Locale.ROOT, "%.0f", value)
				: String.format(Locale.ROOT, "%s", value);
	}

	private static String blankToNull(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private static Date toDate(LocalDate date) {
		return date == null ? null : Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant());
	}
}
