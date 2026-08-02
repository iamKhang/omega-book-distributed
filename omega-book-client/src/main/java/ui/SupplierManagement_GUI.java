package ui;

import java.awt.event.KeyEvent;
import java.util.List;

import javax.swing.table.DefaultTableModel;

import com.formdev.flatlaf.FlatClientProperties;
import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.BusyGuard;
import com.omegabook.client.swing.SVGIcon;
import com.omegabook.client.swing.Toasts;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.catalog.SupplierRequest;
import com.omegabook.common.enums.Permission;

/**
 * Quản lý nhà cung cấp qua REST API. Chỉ cửa hàng trưởng được thêm/sửa (server cũng kiểm tra).
 *
 * @author thanhcanhit
 */
public class SupplierManagement_GUI extends javax.swing.JPanel {

	private static final long serialVersionUID = -8491343702182644534L;
	private static final String[] COLUMNS = { "Mã nhà cung cấp", "Tên nhà cung cấp", "Địa chỉ", "Số điện thoại",
			"Chiết khấu sách", "Số ngày nợ" };

	private final transient OmegaBookApi api = ClientContext.api();
	private final transient BusyGuard guard;
	private DefaultTableModel tblModel_supplier;
	/** Các nhà cung cấp đang hiển thị, cùng thứ tự với các dòng của {@link #tblModel_supplier}. */
	private transient List<SupplierDto> suppliers = List.of();
	private final javax.swing.JTextField txt_phone = new javax.swing.JTextField();
	private final javax.swing.JTextField txt_email = new javax.swing.JTextField();
	private final javax.swing.JTextField txt_taxCode = new javax.swing.JTextField();
	private final javax.swing.JTextField txt_discount = new javax.swing.JTextField();
	private final javax.swing.JTextField txt_paymentTerm = new javax.swing.JTextField();

	public SupplierManagement_GUI() {
		initComponents();
		guard = new BusyGuard(this, btn_search, btn_create, btn_update, btn_clear);
		init();
		loadSuppliers(null);
	}

	private void init() {
		txt_search.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mã, tên nhà cung cấp hoặc địa chỉ");
		txt_supplierID.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Tự tạo khi thêm mới");
		txa_address.setLineWrap(true);
		txa_address.setWrapStyleWord(true);
		txa_address.setRows(4);
		txa_address.setPreferredSize(null);
		txt_discount.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "% trên giá bìa, ví dụ 30");
		txt_paymentTerm.putClientProperty(FlatClientProperties.PLACEHOLDER_TEXT, "Mặc định 30 ngày");
		txt_discount.setToolTipText("Chiết khấu mặc định khi đặt sách của nhà cung cấp này (giá nhập = giá bìa × (100 - CK)%)");
		txt_paymentTerm.setToolTipText("Số ngày được nợ kể từ ngày nhập hàng, dùng để tính hạn thanh toán công nợ");
		int index = 2;
		for (Object[] field : new Object[][] { { "Số điện thoại: ", txt_phone }, { "Email: ", txt_email },
				{ "Mã số thuế: ", txt_taxCode }, { "Chiết khấu sách (%): ", txt_discount },
				{ "Số ngày nợ: ", txt_paymentTerm } }) {
			pnl_orderInfo.add(fieldRow((String) field[0], (javax.swing.JTextField) field[1]), index++);
		}
		pnl_orderInfo.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 520));
		pnl_orderInfo.setPreferredSize(new java.awt.Dimension(500, 520));
		if (!ClientContext.can(Permission.SUPPLIER_EDIT)) {
			String tip = "Bạn không có quyền thêm hoặc sửa nhà cung cấp";
			btn_create.setEnabled(false);
			btn_update.setEnabled(false);
			btn_create.setToolTipText(tip);
			btn_update.setToolTipText(tip);
		}

		tblModel_supplier = new DefaultTableModel(COLUMNS, 0) {
			private static final long serialVersionUID = 1L;

			@Override
			public boolean isCellEditable(int row, int column) {
				return false;
			}
		};
		tbl_supplier.setModel(tblModel_supplier);
		tbl_supplier.getSelectionModel().addListSelectionListener(event -> {
			if (!event.getValueIsAdjusting()) {
				showSelectedSupplier();
			}
		});
	}

	/** Tải danh sách theo ô tìm kiếm rồi chọn lại nhà cung cấp {@code selectId} (nếu có). */
	private void loadSuppliers(String selectId) {
		String search = txt_search.getText().trim();
		guard.run(() -> api.suppliers(search), result -> {
			suppliers = result;
			tblModel_supplier.setRowCount(0);
			for (SupplierDto supplier : suppliers) {
				tblModel_supplier.addRow(new Object[] { supplier.supplierId(), supplier.name(), supplier.address(),
						supplier.phone(), supplier.defaultDiscount() > 0 ? percent(supplier.defaultDiscount()) + "%" : "",
						supplier.paymentTermDays() });
			}
			selectSupplier(selectId);
		}, "Không thể tải danh sách nhà cung cấp: ");
	}

	private void selectSupplier(String supplierId) {
		for (int row = 0; supplierId != null && row < suppliers.size(); row++) {
			if (suppliers.get(row).supplierId().equals(supplierId)) {
				int viewRow = tbl_supplier.convertRowIndexToView(row);
				if (viewRow >= 0) {
					tbl_supplier.setRowSelectionInterval(viewRow, viewRow);
					tbl_supplier.scrollRectToVisible(tbl_supplier.getCellRect(viewRow, 0, true));
					return;
				}
			}
		}
		clearForm();
	}

	private void showSelectedSupplier() {
		int viewRow = tbl_supplier.getSelectedRow();
		if (viewRow < 0) {
			return;
		}
		// Bảng có sắp xếp theo cột nên phải đổi chỉ số dòng hiển thị sang chỉ số trong model
		SupplierDto supplier = suppliers.get(tbl_supplier.convertRowIndexToModel(viewRow));
		txt_supplierID.setText(supplier.supplierId());
		txt_supplierName.setText(supplier.name());
		txa_address.setText(supplier.address());
		txt_phone.setText(text(supplier.phone()));
		txt_email.setText(text(supplier.email()));
		txt_taxCode.setText(text(supplier.taxCode()));
		txt_discount.setText(percent(supplier.defaultDiscount()));
		txt_paymentTerm.setText(Integer.toString(supplier.paymentTermDays()));
	}

	private static javax.swing.JPanel fieldRow(String label, javax.swing.JTextField field) {
		javax.swing.JPanel row = new javax.swing.JPanel();
		row.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
		row.setMaximumSize(new java.awt.Dimension(Integer.MAX_VALUE, 40));
		row.setPreferredSize(new java.awt.Dimension(561, 40));
		row.setLayout(new javax.swing.BoxLayout(row, javax.swing.BoxLayout.LINE_AXIS));
		javax.swing.JLabel title = new javax.swing.JLabel(label);
		title.setPreferredSize(new java.awt.Dimension(130, 40));
		row.add(title);
		field.setPreferredSize(new java.awt.Dimension(64, 40));
		row.add(field);
		return row;
	}

	private static String text(String value) {
		return value == null ? "" : value;
	}

	private static String percent(double value) {
		return value == Math.rint(value) ? Long.toString((long) value) : Double.toString(value);
	}

	private static String blankToNull(String value) {
		String trimmed = value.trim();
		return trimmed.isEmpty() ? null : trimmed;
	}

	private void clearForm() {
		tbl_supplier.clearSelection();
		txt_supplierID.setText("");
		txt_supplierName.setText("");
		txa_address.setText("");
		for (javax.swing.JTextField field : new javax.swing.JTextField[] { txt_phone, txt_email, txt_taxCode,
				txt_discount, txt_paymentTerm }) {
			field.setText("");
		}
	}

	/** Đọc form; {@code null} (đã báo lỗi) nếu chiết khấu hoặc số ngày nợ không phải số. */
	private SupplierRequest formRequest() {
		Double discount = null;
		String discountText = txt_discount.getText().trim().replace(",", ".").replace("%", "");
		if (!discountText.isEmpty()) {
			try {
				discount = Double.valueOf(discountText);
			} catch (NumberFormatException e) {
				Toasts.warning("Chiết khấu phải là số từ 0 đến 100");
				txt_discount.requestFocus();
				return null;
			}
		}
		Integer term = null;
		String termText = txt_paymentTerm.getText().trim();
		if (!termText.isEmpty()) {
			try {
				term = Integer.valueOf(termText);
			} catch (NumberFormatException e) {
				Toasts.warning("Số ngày nợ phải là số nguyên");
				txt_paymentTerm.requestFocus();
				return null;
			}
		}
		return new SupplierRequest(txt_supplierName.getText().trim(), txa_address.getText().trim(),
				blankToNull(txt_phone.getText()), blankToNull(txt_email.getText()), blankToNull(txt_taxCode.getText()),
				discount, term);
	}

    /**
     * This method is called from within the constructor to initialize the form.
     * WARNING: Do NOT modify this code. The content of this method is always
     * regenerated by the Form Editor.
     */
    // <editor-fold defaultstate="collapsed" desc="Generated Code">//GEN-BEGIN:initComponents
    private void initComponents() {

        splitPane_main = new javax.swing.JSplitPane();
        pnl_left = new javax.swing.JPanel();
        pnl_header = new javax.swing.JPanel();
        txt_search = new javax.swing.JTextField();
        btn_search = new javax.swing.JButton();
        pnl_cart = new javax.swing.JPanel();
        scr_cart = new javax.swing.JScrollPane();
        tbl_supplier = new javax.swing.JTable();
        pnl_right = new javax.swing.JPanel();
        pnl_info = new javax.swing.JPanel();
        pnl_orderInfo = new javax.swing.JPanel();
        pnl_orderID = new javax.swing.JPanel();
        lbl_supplierID = new javax.swing.JLabel();
        txt_supplierID = new javax.swing.JTextField();
        pnl_orderDate = new javax.swing.JPanel();
        lbl_supplierName = new javax.swing.JLabel();
        txt_supplierName = new javax.swing.JTextField();
        pnl_orderCustomerGive = new javax.swing.JPanel();
        pnl_container = new javax.swing.JPanel();
        lbl_address = new javax.swing.JLabel();
        scr_description = new javax.swing.JScrollPane();
        txa_address = new javax.swing.JTextArea();
        pnl_btnGroup = new javax.swing.JPanel();
        btn_clear = new javax.swing.JButton();
        btn_update = new javax.swing.JButton();
        btn_create = new javax.swing.JButton();

        setLayout(new java.awt.GridLayout(1, 0));

        splitPane_main.setResizeWeight(0.7);
        splitPane_main.setMinimumSize(new java.awt.Dimension(1305, 768));

        pnl_left.setMinimumSize(new java.awt.Dimension(700, 59));
        pnl_left.setPreferredSize(new java.awt.Dimension(900, 768));
        pnl_left.setLayout(new java.awt.BorderLayout());

        pnl_header.setBorder(javax.swing.BorderFactory.createTitledBorder(null, "Tìm kiếm", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14), new java.awt.Color(71, 118, 185))); // NOI18N
        pnl_header.setPreferredSize(new java.awt.Dimension(1366, 60));
        pnl_header.setLayout(new javax.swing.BoxLayout(pnl_header, javax.swing.BoxLayout.LINE_AXIS));

        txt_search.addKeyListener(new java.awt.event.KeyAdapter() {
            public void keyPressed(java.awt.event.KeyEvent evt) {
                txt_searchKeyPressed(evt);
            }
        });
        pnl_header.add(txt_search);

        btn_search.setText("Tìm kiếm");
        btn_search.setMaximumSize(new java.awt.Dimension(100, 50));
        btn_search.setMinimumSize(new java.awt.Dimension(100, 50));
        btn_search.setPreferredSize(new java.awt.Dimension(100, 50));
        btn_search.putClientProperty(FlatClientProperties.STYLE,""
            + "background:$Menu.background;"
            + "foreground:$Menu.foreground;");
        btn_search.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btn_searchActionPerformed(evt);
            }
        });
        pnl_header.add(btn_search);

        pnl_left.add(pnl_header, java.awt.BorderLayout.NORTH);

        pnl_cart.setBorder(javax.swing.BorderFactory.createTitledBorder(null, "Danh sách nhà cung cấp", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14), new java.awt.Color(71, 118, 185))); // NOI18N
        pnl_cart.setLayout(new java.awt.BorderLayout());

        tbl_supplier.setSelectionMode(javax.swing.ListSelectionModel.SINGLE_SELECTION);
        scr_cart.setViewportView(tbl_supplier);

        pnl_cart.add(scr_cart, java.awt.BorderLayout.CENTER);

        pnl_left.add(pnl_cart, java.awt.BorderLayout.CENTER);

        splitPane_main.setLeftComponent(pnl_left);

        pnl_right.setPreferredSize(new java.awt.Dimension(400, 768));
        pnl_right.setLayout(new java.awt.BorderLayout());

        pnl_info.setBorder(javax.swing.BorderFactory.createTitledBorder(""));
        pnl_info.setLayout(new javax.swing.BoxLayout(pnl_info, javax.swing.BoxLayout.Y_AXIS));

        pnl_orderInfo.setBorder(javax.swing.BorderFactory.createCompoundBorder(javax.swing.BorderFactory.createTitledBorder(null, "Thông tin nhà cung cấp:", javax.swing.border.TitledBorder.DEFAULT_JUSTIFICATION, javax.swing.border.TitledBorder.DEFAULT_POSITION, new java.awt.Font("Segoe UI", 1, 14), new java.awt.Color(71, 118, 185)), javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5))); // NOI18N
        pnl_orderInfo.setMaximumSize(new java.awt.Dimension(2147483647, 300));
        pnl_orderInfo.setPreferredSize(new java.awt.Dimension(500, 400));
        pnl_orderInfo.setLayout(new javax.swing.BoxLayout(pnl_orderInfo, javax.swing.BoxLayout.Y_AXIS));

        pnl_orderID.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
        pnl_orderID.setMaximumSize(new java.awt.Dimension(2147483647, 40));
        pnl_orderID.setPreferredSize(new java.awt.Dimension(561, 40));
        pnl_orderID.setLayout(new javax.swing.BoxLayout(pnl_orderID, javax.swing.BoxLayout.LINE_AXIS));

        lbl_supplierID.setText("Mã nhà cung cấp: ");
        lbl_supplierID.setPreferredSize(new java.awt.Dimension(130, 40));
        pnl_orderID.add(lbl_supplierID);

        txt_supplierID.setEnabled(false);
        txt_supplierID.setPreferredSize(new java.awt.Dimension(64, 40));
        pnl_orderID.add(txt_supplierID);

        pnl_orderInfo.add(pnl_orderID);

        pnl_orderDate.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
        pnl_orderDate.setMaximumSize(new java.awt.Dimension(2147483647, 40));
        pnl_orderDate.setPreferredSize(new java.awt.Dimension(561, 40));
        pnl_orderDate.setLayout(new javax.swing.BoxLayout(pnl_orderDate, javax.swing.BoxLayout.LINE_AXIS));

        lbl_supplierName.setText("Tên nhà cung cấp: ");
        lbl_supplierName.setPreferredSize(new java.awt.Dimension(130, 40));
        pnl_orderDate.add(lbl_supplierName);

        txt_supplierName.setPreferredSize(new java.awt.Dimension(64, 40));
        txt_supplierName.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                txt_supplierNameActionPerformed(evt);
            }
        });
        pnl_orderDate.add(txt_supplierName);

        pnl_orderInfo.add(pnl_orderDate);

        pnl_orderCustomerGive.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 0, 0, 0));
        pnl_orderCustomerGive.setMaximumSize(new java.awt.Dimension(32767, 120));
        pnl_orderCustomerGive.setPreferredSize(new java.awt.Dimension(561, 100));
        pnl_orderCustomerGive.setLayout(new javax.swing.BoxLayout(pnl_orderCustomerGive, javax.swing.BoxLayout.Y_AXIS));

        pnl_container.setLayout(new java.awt.GridLayout(1, 0));

        lbl_address.setText("Địa chỉ:");
        lbl_address.setToolTipText("");
        lbl_address.setPreferredSize(new java.awt.Dimension(130, 40));
        pnl_container.add(lbl_address);

        pnl_orderCustomerGive.add(pnl_container);

        txa_address.setColumns(20);
        txa_address.setRows(10);
        txa_address.setTabSize(4);
        txa_address.setWrapStyleWord(true);
        txa_address.setMinimumSize(new java.awt.Dimension(13, 200));
        txa_address.setPreferredSize(new java.awt.Dimension(232, 200));
        scr_description.setViewportView(txa_address);

        pnl_orderCustomerGive.add(scr_description);

        pnl_orderInfo.add(pnl_orderCustomerGive);

        pnl_info.add(pnl_orderInfo);

        pnl_right.add(pnl_info, java.awt.BorderLayout.CENTER);

        pnl_btnGroup.setBorder(javax.swing.BorderFactory.createEmptyBorder(5, 5, 5, 5));
        pnl_btnGroup.setPreferredSize(new java.awt.Dimension(281, 60));
        pnl_btnGroup.setLayout(new java.awt.GridLayout(1, 2, 5, 5));

        btn_clear.setText("Xóa trắng");
        btn_clear.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/clear.svg"));
        btn_clear.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btn_clearActionPerformed(evt);
            }
        });
        pnl_btnGroup.add(btn_clear);

        btn_update.setText("Cập nhật");
        btn_update.setIcon(SVGIcon.getSVGIcon("resources/imgs/public/update.svg"));
        btn_update.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btn_updateActionPerformed(evt);
            }
        });
        pnl_btnGroup.add(btn_update);

        btn_create.setText("Thêm mới");
        btn_create.putClientProperty(FlatClientProperties.STYLE,""
            + "background:$Menu.background;"
            + "foreground:$Menu.foreground;");
        btn_create.setIcon(SVGIcon.getPrimarySVGIcon("resources/imgs/public/add.svg"));
        btn_create.addActionListener(new java.awt.event.ActionListener() {
            public void actionPerformed(java.awt.event.ActionEvent evt) {
                btn_createActionPerformed(evt);
            }
        });
        pnl_btnGroup.add(btn_create);

        pnl_right.add(pnl_btnGroup, java.awt.BorderLayout.SOUTH);

        splitPane_main.setRightComponent(pnl_right);

        add(splitPane_main);
    }// </editor-fold>//GEN-END:initComponents

	private void btn_searchActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_searchActionPerformed
		loadSuppliers(txt_supplierID.getText().trim());
	}// GEN-LAST:event_btn_searchActionPerformed

	private void btn_createActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_createActionPerformed
		if (!txt_supplierID.getText().isBlank()) {
			Toasts.warning(
					"Đang chọn nhà cung cấp " + txt_supplierID.getText() + ", hãy bấm \"Xóa trắng\" trước khi thêm mới");
			return;
		}
		SupplierRequest request = formRequest();
		if (request == null) {
			return;
		}
		guard.run(() -> api.createSupplier(request), supplier -> {
			Toasts.success("Đã thêm nhà cung cấp " + supplier.supplierId());
			txt_search.setText("");
			loadSuppliers(supplier.supplierId());
		}, "Thêm nhà cung cấp thất bại: ");
	}// GEN-LAST:event_btn_createActionPerformed

	private void txt_searchKeyPressed(java.awt.event.KeyEvent evt) {// GEN-FIRST:event_txt_searchKeyPressed
		if (evt.getKeyCode() == KeyEvent.VK_ENTER) {
			btn_search.doClick();
		}
	}// GEN-LAST:event_txt_searchKeyPressed

	private void btn_clearActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_clearActionPerformed
		txt_search.setText("");
		clearForm();
		loadSuppliers(null);
	}// GEN-LAST:event_btn_clearActionPerformed

	private void txt_supplierNameActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_txt_supplierNameActionPerformed
		txa_address.requestFocusInWindow();
	}// GEN-LAST:event_txt_supplierNameActionPerformed

	private void btn_updateActionPerformed(java.awt.event.ActionEvent evt) {// GEN-FIRST:event_btn_updateActionPerformed
		String supplierId = txt_supplierID.getText().trim();
		if (supplierId.isEmpty()) {
			Toasts.warning("Hãy chọn nhà cung cấp cần cập nhật trong danh sách");
			return;
		}
		SupplierRequest request = formRequest();
		if (request == null) {
			return;
		}
		guard.run(() -> api.updateSupplier(supplierId, request), supplier -> {
			Toasts.success("Đã cập nhật nhà cung cấp " + supplier.supplierId());
			loadSuppliers(supplier.supplierId());
		}, "Cập nhật nhà cung cấp thất bại: ");
	}// GEN-LAST:event_btn_updateActionPerformed
    // Variables declaration - do not modify//GEN-BEGIN:variables
    private javax.swing.JButton btn_clear;
    private javax.swing.JButton btn_create;
    private javax.swing.JButton btn_search;
    private javax.swing.JButton btn_update;
    private javax.swing.JLabel lbl_address;
    private javax.swing.JLabel lbl_supplierID;
    private javax.swing.JLabel lbl_supplierName;
    private javax.swing.JPanel pnl_btnGroup;
    private javax.swing.JPanel pnl_cart;
    private javax.swing.JPanel pnl_container;
    private javax.swing.JPanel pnl_header;
    private javax.swing.JPanel pnl_info;
    private javax.swing.JPanel pnl_left;
    private javax.swing.JPanel pnl_orderCustomerGive;
    private javax.swing.JPanel pnl_orderDate;
    private javax.swing.JPanel pnl_orderID;
    private javax.swing.JPanel pnl_orderInfo;
    private javax.swing.JPanel pnl_right;
    private javax.swing.JScrollPane scr_cart;
    private javax.swing.JScrollPane scr_description;
    private javax.swing.JSplitPane splitPane_main;
    private javax.swing.JTable tbl_supplier;
    private javax.swing.JTextArea txa_address;
    private javax.swing.JTextField txt_search;
    private javax.swing.JTextField txt_supplierID;
    private javax.swing.JTextField txt_supplierName;
    // End of variables declaration//GEN-END:variables
}
