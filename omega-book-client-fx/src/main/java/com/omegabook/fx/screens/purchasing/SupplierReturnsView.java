package com.omegabook.fx.screens.purchasing;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Callable;

import com.omegabook.client.api.OmegaBookApi;
import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.dto.purchasing.SupplierReturnDto;
import com.omegabook.common.dto.purchasing.SupplierReturnRequest;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.inventory.DocFilters;
import com.omegabook.fx.screens.inventory.FitDialog;
import com.omegabook.fx.screens.inventory.Opener;
import com.omegabook.fx.screens.inventory.StockParts;
import com.omegabook.fx.screens.inventory.StockRequests;
import com.omegabook.fx.screens.inventory.StockStyles;
import com.omegabook.fx.ui.Dialogs;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.ChoiceField;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.DocumentView;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FormDialog;
import com.omegabook.fx.view.LineEditor;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TextField;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;

/**
 * Trả hàng cho nhà cung cấp (thay {@code SupplierReturn_GUI}): xuất kho ngay khi lập phiếu (từ hàng bán được hoặc
 * hàng lỗi), trừ công nợ theo giá nhập gần nhất từ nhà cung cấp đó. Chỉ cửa hàng trưởng lập phiếu.
 */
public final class SupplierReturnsView extends DocumentView<SupplierReturnDto> {

	private final DocFilters filters = new DocFilters(Permission.SUPPLIER_RETURN_VIEW, true);
	private final Opener opener = new Opener();

	public SupplierReturnsView() {
		StockStyles.apply(this);
		setId("supplier-returns-view");
		build();
		filters.loadChoices();
	}

	@Override
	protected String title() {
		return "Trả hàng nhà cung cấp";
	}

	@Override
	protected String subtitle() {
		return "Xuất kho ngay khi lập phiếu, trừ vào công nợ nhà cung cấp";
	}

	@Override
	protected String searchHint() {
		return "Mã phiếu trả hàng";
	}

	@Override
	protected List<Filter> filters() {
		return filters.filters();
	}

	@Override
	protected List<TableColumn<SupplierReturnDto, ?>> columns() {
		return List.of(Columns.text("Mã phiếu", SupplierReturnDto::supplierReturnId, 140),
				Columns.dateTime("Ngày lập", SupplierReturnDto::createdAt),
				Columns.text("Nhà cung cấp", SupplierReturnDto::supplierName, 200),
				Columns.text("Cửa hàng", SupplierReturnDto::storeName, 140),
				Columns.text("Người lập", SupplierReturnDto::employeeName, 150),
				Columns.text("Lí do", SupplierReturnDto::reason, 220),
				Columns.money("Giá trị", SupplierReturnDto::total, 120));
	}

	@Override
	protected PageResponse<SupplierReturnDto> search(ListQuery query, int page, int size) {
		return api().supplierReturns(filters.query(query), page, size);
	}

	@Override
	protected SupplierReturnDto load(String id) {
		return api().supplierReturn(id);
	}

	@Override
	protected String idOf(SupplierReturnDto item) {
		return item.supplierReturnId();
	}

	@Override
	protected double drawerWidth() {
		return 820;
	}

	@Override
	protected String detailTitle(SupplierReturnDto value) {
		return "Phiếu trả hàng " + value.supplierReturnId();
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.SUPPLIER_RETURNS), "Chưa có phiếu trả hàng",
				"Trả hàng lỗi hoặc sách hết thời vụ cho nhà cung cấp; công nợ được trừ tương ứng.");
	}

	@Override
	protected Node detail(SupplierReturnDto item) {
		VBox box = new VBox(
				StockParts.docHero(item.supplierReturnId(), null, item.supplierName() + " · " + item.storeName()),
				StockParts.totalBar(StockParts.total("return-total", "Giá trị trừ công nợ",
						Formats.money(item.total()), Tone.ACCENT)),
				StockParts.section("Thông tin",
						grid().field("Nhà cung cấp", item.supplierId() + " - " + item.supplierName())
								.field("Cửa hàng", item.storeName())
								.field("Người lập", item.employeeName() + " lúc " + Formats.dateTime(item.createdAt()))
								.wide("Lí do", item.reason())),
				StockParts.section("Dòng hàng (" + item.lines().size() + ")",
						StockParts.table("return-lines", item.lines(), StockParts.stockLineColumns(), 12)));
		box.getStyleClass().add("ob-doc");
		return box;
	}

	@Override
	protected List<Action<SupplierReturnDto>> actions() {
		return List.of(Action.<SupplierReturnDto>global("Lập phiếu trả hàng", Icons.ADD, this::create)
				.requires(Permission.SUPPLIER_RETURN_CREATE).primary());
	}

	private void create() {
		opener.run(this, () -> api().suppliers(null), suppliers -> {
			if (suppliers.isEmpty()) {
				Toasts.warning("Chưa có nhà cung cấp nào");
				return;
			}
			open(this, api(), suppliers).ifPresent(created -> {
				Toasts.success("Đã lập phiếu trả hàng " + created.supplierReturnId() + ", trừ công nợ "
						+ Formats.money(created.total()));
				reloadFirstPage(created.supplierReturnId());
			});
		}, "Không tải được danh sách nhà cung cấp: ");
	}

	static Optional<SupplierReturnDto> open(Node owner, OmegaBookApi api, List<SupplierDto> suppliers) {
		List<Choice<String>> choices = new ArrayList<>();
		for (SupplierDto supplier : suppliers) {
			choices.add(new Choice<>(supplier.supplierId() + " - " + supplier.name(), supplier.supplierId()));
		}
		ChoiceField<String> supplier = new ChoiceField<>(choices);
		supplier.setId("return-supplier");
		supplier.setPrefWidth(320);
		TextField reason = new TextField();
		reason.setId("return-reason");
		reason.setPromptText("Ví dụ: sách in lỗi, hết thời vụ");
		LineEditor lines = new LineEditor(LineEditor.Option.BUCKET);
		lines.setPrefHeight(320);
		VBox reasonBox = StockParts.field("Lí do trả hàng", reason);
		HBox.setHgrow(reasonBox, Priority.ALWAYS);
		HBox header = new HBox(Ui.SPACE_4, StockParts.field("Nhà cung cấp", supplier), reasonBox);
		header.getStyleClass().add("ob-form-row");
		VBox content = new VBox(Ui.SPACE_3, header, lines, StockParts.callout(Icons.INFO,
				"Hàng được xuất kho ngay khi lập phiếu, giá trị tính theo giá nhập gần nhất từ nhà cung cấp và trừ vào"
						+ " công nợ. Cột \"Lấy từ\" chọn hàng bán được hoặc hàng lỗi.", Tone.INFO));
		content.getStyleClass().add("ob-doc-form");
		content.setPrefWidth(820);
		StockStyles.apply(content);
		@SuppressWarnings("unchecked")
		FormDialog<SupplierReturnDto>[] form = new FormDialog[1];
		form[0] = FormDialog.create(owner, "Lập phiếu trả hàng nhà cung cấp", content, "Trả hàng",
				() -> submit(form[0], api, supplier, reason, lines));
		return FitDialog.show(form[0]);
	}

	private static Callable<SupplierReturnDto> submit(FormDialog<SupplierReturnDto> form, OmegaBookApi api,
			ChoiceField<String> supplier, TextField reason, LineEditor lines) {
		String supplierId = supplier.selectedValue();
		if (supplierId == null) {
			form.error("Chưa chọn nhà cung cấp");
			return null;
		}
		if (reason.getText() == null || reason.getText().isBlank()) {
			form.error("Vui lòng nhập lí do trả hàng");
			reason.requestFocus();
			return null;
		}
		String problem = lines.validateRows();
		if (problem != null) {
			form.error(problem);
			return null;
		}
		SupplierReturnRequest request = new SupplierReturnRequest(supplierId, reason.getText().trim(),
				StockRequests.lines(lines.rows(), true));
		if (!Dialogs.confirm(lines, "Trả hàng",
				"Hàng sẽ được xuất kho ngay và trừ vào công nợ nhà cung cấp. Tiếp tục?", null, "Trả hàng")) {
			return null;
		}
		return () -> api.createSupplierReturn(request);
	}
}
