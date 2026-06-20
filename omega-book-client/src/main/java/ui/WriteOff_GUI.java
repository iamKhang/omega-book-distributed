package ui;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.omegabook.client.api.DocumentQuery;
import com.omegabook.client.print.Money;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.DocumentScreen;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.LineEditor;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.inventory.StockLineRequest;
import com.omegabook.common.dto.inventory.WriteOffDto;
import com.omegabook.common.dto.inventory.WriteOffRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.StockBucket;

/**
 * Xuất huỷ hàng không bán được và không trả được nhà cung cấp (rách, ướt, mất...): trừ kho theo giá vốn, ghi
 * nhận chi phí. Chỉ cửa hàng trưởng lập phiếu.
 */
public final class WriteOff_GUI extends DocumentScreen<WriteOffDto> {

	private static final long serialVersionUID = 1L;

	private final JButton btn_create = Ui.primaryButton("Lập phiếu xuất huỷ", "add.svg");

	public WriteOff_GUI() {
		btn_create.addActionListener(e -> create());
		build();
	}

	@Override
	protected String listTitle() {
		return "Danh sách phiếu xuất huỷ";
	}

	@Override
	protected Permission viewPermission() {
		return Permission.WRITE_OFF_VIEW;
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu xuất huỷ";
	}

	@Override
	protected String[] columns() {
		return new String[] { "Mã phiếu", "Ngày lập", "Cửa hàng", "Người lập", "Lí do", "Giá trị" };
	}

	@Override
	protected int[] rightAlignedColumns() {
		return new int[] { 5 };
	}

	@Override
	protected int[] columnWidths() {
		return new int[] { 150, 130, 160, 160, 320, 120 };
	}

	@Override
	protected Object[] row(WriteOffDto item) {
		return new Object[] { item.writeOffId(), Ui.format(item.createdAt()), item.storeName(), item.employeeName(),
				item.reason(), Money.vnd(item.total()) };
	}

	@Override
	protected String idOf(WriteOffDto item) {
		return item.writeOffId();
	}

	@Override
	protected PageResponse<WriteOffDto> search(DocumentQuery query, int page, int size) {
		return api.writeOffs(query, page, size);
	}

	@Override
	protected WriteOffDto load(String id) {
		return api.writeOff(id);
	}

	@Override
	protected String[] infoFields() {
		return new String[] { "Cửa hàng", "Người lập", "Giá trị (giá vốn)", "Lí do" };
	}

	@Override
	protected String[] detailColumns() {
		return SupplierReturn_GUI.StockLines.COLUMNS;
	}

	@Override
	protected int[] rightAlignedDetailColumns() {
		return SupplierReturn_GUI.StockLines.RIGHT_ALIGNED;
	}

	@Override
	protected int[] detailColumnWidths() {
		return SupplierReturn_GUI.StockLines.WIDTHS;
	}

	@Override
	protected void showDetail(WriteOffDto item) {
		info("Cửa hàng", item.storeName());
		info("Người lập", item.employeeName() + " lúc " + Ui.format(item.createdAt()));
		info("Giá trị (giá vốn)", Money.vnd(item.total()));
		info("Lí do", item.reason());
		SupplierReturn_GUI.StockLines.fill(detailModel(), item.lines());
	}

	@Override
	protected List<JButton> actions() {
		return ClientContext.can(Permission.WRITE_OFF_CREATE) ? List.of(btn_create) : List.of();
	}

	private void create() {
		JTextField txt_reason = new JTextField(40);
		LineEditor lines = new LineEditor(LineEditor.Option.BUCKET);
		lines.onAdded(row -> row.bucket(StockBucket.DAMAGED));
		JPanel content = new JPanel(new BorderLayout(0, 6));
		content.add(Ui.row(new JLabel("Lí do xuất huỷ:"), txt_reason), BorderLayout.NORTH);
		content.add(lines, BorderLayout.CENTER);
		WriteOffDto created = FormDialog.show(this, "Lập phiếu xuất huỷ", content, "Xuất huỷ",
				() -> submit(txt_reason, lines));
		if (created != null) {
			Toasts.success("Đã xuất huỷ " + created.writeOffId() + ", giá trị " + Money.vnd(created.total()));
			reloadFirstPage(created.writeOffId());
		}
	}

	private Callable<WriteOffDto> submit(JTextField txt_reason, LineEditor lines) {
		if (txt_reason.getText().isBlank()) {
			return FormDialog.invalid(txt_reason, "Vui lòng nhập lí do xuất huỷ");
		}
		String problem = lines.validateRows();
		if (problem != null) {
			FormDialog.error(lines, problem);
			return null;
		}
		List<StockLineRequest> requests = new ArrayList<>();
		lines.rows().forEach(row -> requests.add(new StockLineRequest(row.productId(), row.quantity(), row.bucket())));
		if (!FormDialog.confirm(lines, "Xuất huỷ", "Hàng sẽ bị trừ khỏi kho và không khôi phục được. Tiếp tục?")) {
			return null;
		}
		WriteOffRequest request = new WriteOffRequest(txt_reason.getText().trim(), requests);
		return () -> api.createWriteOff(request);
	}
}
