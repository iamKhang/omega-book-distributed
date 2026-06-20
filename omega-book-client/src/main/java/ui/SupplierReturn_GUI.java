package ui;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.LineEditor;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLineDto;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.enums.Permission;

/**
 * Trả hàng cho nhà cung cấp (hàng lỗi, sách hết thời vụ...): xuất kho ngay khi lập phiếu, trừ công nợ theo giá
 * nhập gần nhất từ nhà cung cấp đó. Chỉ cửa hàng trưởng lập phiếu.
 */
public final class SupplierReturn_GUI extends DocumentScreen<SupplierReturnDto> {

	private static final long serialVersionUID = 1L;

	private final JButton btn_create = Ui.primaryButton("Lập phiếu trả hàng", "add.svg");

	public SupplierReturn_GUI() {
		btn_create.addActionListener(e -> create());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu trả hàng nhà cung cấp";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.SUPPLIER_RETURN_VIEW;
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu trả hàng";
	}

	@Override
	protected boolean supplierFilter() {
		return true;
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày lập", "Nhà cung cấp", "Cửa hàng", "Người lập", "Lí do", "Giá trị" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 6 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 200, 150, 150, 260, 120 };
	}

	@Override
	protected Object[] row(SupplierReturnDto item) {
		return new Object[] { item.supplierReturnId(), Ui.format(item.createdAt()), item.supplierName(),
				item.storeName(), item.employeeName(), item.reason(), Money.vnd(item.total()) };
	}

	@Override
	protected String idOf(SupplierReturnDto item) {
		return item.supplierReturnId();
	}

	@Override
	protected PageResponse<SupplierReturnDto> search(DocumentQuery query, int page, int size) {
		return api.supplierReturns(query, page, size);
	}

	@Override
	protected SupplierReturnDto load(String id) {
		return api.supplierReturn(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Nhà cung cấp", "Cửa hàng", "Người lập", "Giá trị trừ công nợ", "Lí do" };
	}

	@Override
	protected String[] detailColumns() {
		return StockLines.COLUMNS;
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return StockLines.RIGHT_ALIGNED;
	}

	@Override
	protected int[] detailColumnWidths() {
		return StockLines.WIDTHS;
	}

	@Override
	protected void showDetail(SupplierReturnDto item) {
		info("Nhà cung cấp", item.supplierId() + " - " + item.supplierName());
		info("Cửa hàng", item.storeName());
		info("Người lập", item.employeeName() + " lúc " + Ui.format(item.createdAt()));
		info("Giá trị trừ công nợ", Money.vnd(item.total()));
		info("Lí do", item.reason());
		StockLines.fill(detailModel(), item.lines());
	}

	@Override
	protected List<JButton> actions() {
		return ClientContext.can(Permission.SUPPLIER_RETURN_CREATE) ? List.of(btn_create) : List.of();
	}

	private void create() {
		guard.run(() -> api.suppliers(null), suppliers -> {
			SupplierReturnDto created = showCreateDialog(suppliers);
			if (created != null) {
				Toasts.success("Đã lập phiếu trả hàng " + created.supplierReturnId() + ", trừ công nợ "
						+ Money.vnd(created.total()));
				reloadFirstPage(created.supplierReturnId());
			}
		}, "Không tải được danh sách nhà cung cấp: ");
	}

	private SupplierReturnDto showCreateDialog(List<SupplierDto> suppliers) {
		JComboBox<Choice<String>> cmb_supplier = new JComboBox<>();
		for (SupplierDto supplier : suppliers) {
			cmb_supplier.addItem(new Choice<>(supplier.supplierId() + " - " + supplier.name(), supplier.supplierId()));
		}
		JTextField txt_reason = new JTextField(40);
		LineEditor lines = new LineEditor(LineEditor.Option.BUCKET);
		JPanel header = new JPanel(new BorderLayout());
		header.add(Ui.row(new JLabel("Nhà cung cấp:"), cmb_supplier), BorderLayout.NORTH);
		header.add(Ui.row(new JLabel("Lí do trả hàng:"), txt_reason), BorderLayout.SOUTH);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(header, BorderLayout.NORTH);
		content.add(lines, BorderLayout.CENTER);
		return FormDialog.show(this, "Lập phiếu trả hàng nhà cung cấp", content, "Trả hàng",
				() -> submit(cmb_supplier, txt_reason, lines));
	}

	private Callable<SupplierReturnDto> submit(JComboBox<Choice<String>> cmb_supplier, JTextField txt_reason,
			LineEditor lines) {
		String supplierId = Choice.selected(cmb_supplier);
		if (supplierId == null) {
			return FormDialog.invalid(cmb_supplier, "Chưa chọn nhà cung cấp");
		}
		if (txt_reason.getText().isBlank()) {
			return FormDialog.invalid(txt_reason, "Vui lòng nhập lí do trả hàng");
		}
		String problem = lines.validateRows();
		if (problem != null) {
			FormDialog.error(lines, problem);
			return null;
		}
		List<StockLineRequest> requests = new ArrayList<>();
		lines.rows().forEach(row -> requests.add(new StockLineRequest(row.productId(), row.quantity(), row.bucket())));
		SupplierReturnRequest request = new SupplierReturnRequest(supplierId, txt_reason.getText().trim(), requests);
		if (!FormDialog.confirm(lines, "Trả hàng", "Hàng sẽ được xuất kho ngay và trừ vào công nợ nhà cung cấp. Tiếp tục?")) {
			return null;
		}
		return () -> api.createSupplierReturn(request);
	}

	/** Bảng dòng hàng dùng chung cho phiếu trả hàng NCC và phiếu xuất huỷ. */
	static final class StockLines {
		static final String[] COLUMNS = { "Mã sản phẩm", "Tên sản phẩm", "Lấy từ", "Số lượng", "Đơn giá", "Thành tiền" };
		static final int[] RIGHT_ALIGNED = { 3, 4, 5 };
		static final int[] WIDTHS = { 110, 300, 120, 80, 110, 130 };

		private StockLines() {
		}

		static void fill(javax.swing.table.DefaultTableModel model, List<StockLineDto> lines) {
			for (StockLineDto line : lines) {
				model.addRow(new Object[] { line.productId(), line.productName(), Ui.label(line.bucket()),
						line.quantity(), Money.vnd(line.unitCost()), Money.vnd(line.lineTotal()) });
			}
		}
	}
}
