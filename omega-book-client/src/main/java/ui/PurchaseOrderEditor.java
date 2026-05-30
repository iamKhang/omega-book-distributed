package ui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.ArrayList;
import java.util.List;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.session.ClientContext;
import com.omegabook.client.swing.Background;
import com.omegabook.client.swing.Choice;
import com.omegabook.client.swing.FormDialog;
import com.omegabook.client.swing.LineEditor;
import com.omegabook.client.swing.Toasts;
import com.omegabook.client.swing.Ui;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineDto;
import com.omegabook.common.dto.purchasing.PurchaseOrderLineRequest;
import com.omegabook.common.dto.purchasing.PurchaseOrderRequest;
import com.omegabook.common.dto.purchasing.ReorderSuggestionDto;
import com.omegabook.common.enums.ProductKind;

/**
 * Lập hoặc sửa đơn đặt hàng nháp. Giá nhập sách mặc định theo chiết khấu của nhà cung cấp trên giá bìa, văn
 * phòng phẩm mặc định theo giá vốn hiện tại; người lập sửa được từng dòng (nhập chiết khấu hoặc giá nhập).
 */
final class PurchaseOrderEditor {

	private final OmegaBookApi api = ClientContext.api();
	private final JComboBox<Choice<SupplierDto>> cmb_supplier = new JComboBox<>();
	private final JLabel lbl_terms = new JLabel();
	private final JTextField txt_note = new JTextField(40);
	private final JButton btn_suggest = Ui.button("Thêm hàng sắp hết (gợi ý)", "add.svg");
	private final LineEditor lines = new LineEditor(LineEditor.Option.PURCHASE_COST);
	private SupplierDto supplier;

	private PurchaseOrderEditor(List<SupplierDto> suppliers, PurchaseOrderDto existing) {
		for (SupplierDto item : suppliers) {
			cmb_supplier.addItem(new Choice<>(item.supplierId() + " - " + item.name(), item));
		}
		lines.onAdded(this::applyDefaultCost);
		if (existing != null) {
			for (int i = 0; i < cmb_supplier.getItemCount(); i++) {
				if (cmb_supplier.getItemAt(i).value().supplierId().equals(existing.supplierId())) {
					cmb_supplier.setSelectedIndex(i);
				}
			}
			txt_note.setText(Ui.text(existing.note()));
		}
		supplier = Choice.selected(cmb_supplier);
		showTerms();
		if (existing != null) {
			for (PurchaseOrderLineDto line : existing.lines()) {
				LineEditor.Row row = new LineEditor.Row(line.productId(), line.productName(), line.kind(),
						line.price(), line.quantity());
				lines.add(row);
				if (line.discountPercent() != null) {
					row.discount(line.discountPercent());
				} else {
					row.unitCost(line.unitCost());
				}
			}
			lines.forEachRow(row -> {
			});
		}
		cmb_supplier.addActionListener(e -> supplierChanged());
		btn_suggest.setToolTipText("Thêm các sản phẩm có tồn (cộng hàng đang về) không quá tồn tối thiểu của cửa hàng");
		btn_suggest.addActionListener(e -> addSuggestions());
	}

	/** Mở hộp thoại; trả về đơn đã lưu (trạng thái nháp) hoặc {@code null} nếu đóng. */
	static PurchaseOrderDto show(Component parent, List<SupplierDto> suppliers, PurchaseOrderDto existing) {
		if (suppliers.isEmpty()) {
			Toasts.warning("Chưa có nhà cung cấp nào, hãy thêm nhà cung cấp trước");
			return null;
		}
		PurchaseOrderEditor editor = new PurchaseOrderEditor(suppliers, existing);
		JPanel content = new JPanel(new BorderLayout(0, 6));
		JPanel header = new JPanel(new BorderLayout());
		header.add(Ui.row(new JLabel("Nhà cung cấp:"), editor.cmb_supplier, editor.lbl_terms), BorderLayout.NORTH);
		header.add(Ui.row(new JLabel("Ghi chú:"), editor.txt_note, editor.btn_suggest), BorderLayout.SOUTH);
		content.add(header, BorderLayout.NORTH);
		content.add(editor.lines, BorderLayout.CENTER);
		String title = existing == null ? "Lập đơn đặt hàng" : "Sửa đơn đặt hàng " + existing.purchaseOrderId();
		return FormDialog.show(parent, title, content, "Lưu nháp", () -> editor.submit(existing));
	}

	private java.util.concurrent.Callable<PurchaseOrderDto> submit(PurchaseOrderDto existing) {
		SupplierDto selected = Choice.selected(cmb_supplier);
		if (selected == null) {
			return FormDialog.invalid(cmb_supplier, "Chưa chọn nhà cung cấp");
		}
		String problem = lines.validateRows();
		if (problem != null) {
			FormDialog.error(lines, problem);
			return null;
		}
		List<PurchaseOrderLineRequest> requests = new ArrayList<>();
		for (LineEditor.Row row : lines.rows()) {
			requests.add(new PurchaseOrderLineRequest(row.productId(), row.quantity(), row.unitCost(), row.discount()));
		}
		String note = txt_note.getText().isBlank() ? null : txt_note.getText().trim();
		PurchaseOrderRequest request = new PurchaseOrderRequest(selected.supplierId(), note, requests);
		return existing == null ? () -> api.createPurchaseOrder(request)
				: () -> api.updatePurchaseOrder(existing.purchaseOrderId(), request);
	}

	/** Sách: chiết khấu mặc định của nhà cung cấp; văn phòng phẩm (hoặc NCC không có chiết khấu): giá vốn. */
	private void applyDefaultCost(LineEditor.Row row) {
		if (row.kind() == ProductKind.BOOK && supplier != null && supplier.defaultDiscount() > 0) {
			row.discount(supplier.defaultDiscount());
		} else if (row.costPrice() > 0) {
			row.unitCost(row.costPrice());
		}
	}

	/** Đổi nhà cung cấp: dòng sách đang theo chiết khấu mặc định cũ chuyển sang chiết khấu của NCC mới. */
	private void supplierChanged() {
		SupplierDto previous = supplier;
		supplier = Choice.selected(cmb_supplier);
		showTerms();
		if (previous == null || supplier == null || previous.defaultDiscount() <= 0) {
			return;
		}
		lines.forEachRow(row -> {
			if (row.kind() == ProductKind.BOOK && row.discount() != null
					&& row.discount() == previous.defaultDiscount() && supplier.defaultDiscount() > 0) {
				row.discount(supplier.defaultDiscount());
			}
		});
	}

	private void showTerms() {
		if (supplier == null) {
			lbl_terms.setText("");
			return;
		}
		String discount = supplier.defaultDiscount() > 0 ? "chiết khấu sách " + supplier.defaultDiscount() + "%"
				: "không có chiết khấu mặc định";
		lbl_terms.setText("(" + discount + ", nợ " + supplier.paymentTermDays() + " ngày)");
	}

	private void addSuggestions() {
		btn_suggest.setEnabled(false);
		Background.run(api::reorderSuggestions, suggestions -> {
			btn_suggest.setEnabled(true);
			int added = 0;
			for (ReorderSuggestionDto suggestion : suggestions) {
				if (lines.contains(suggestion.productId())) {
					continue;
				}
				lines.add(new LineEditor.Row(suggestion.productId(), suggestion.productName(), suggestion.kind(),
						suggestion.price(), suggestion.suggestedQuantity()).costPrice(suggestion.costPrice()));
				added++;
			}
			if (added == 0) {
				FormDialog.error(lines, suggestions.isEmpty() ? "Không có sản phẩm nào dưới tồn tối thiểu"
						: "Các sản phẩm gợi ý đã có trong đơn");
			}
		}, error -> {
			btn_suggest.setEnabled(true);
			FormDialog.error(lines, Toasts.message(error));
		});
	}
}
