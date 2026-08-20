package com.omegabook.fx.screens.catalog.suppliers;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.client.menu.Feature;
import com.omegabook.common.dto.catalog.SupplierDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.Inputs;
import com.omegabook.fx.screens.catalog.LocalPage;
import com.omegabook.fx.screens.catalog.Lists;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.VBox;

/**
 * Nhà cung cấp (thay {@code SupplierManagement_GUI}): tìm theo mã, tên, địa chỉ; chi tiết gồm liên hệ, mã số thuế,
 * chiết khấu sách mặc định và số ngày nợ; thêm, sửa cần quyền {@link Permission#SUPPLIER_EDIT} (server cũng chặn).
 */
public final class SuppliersView extends ListDetailView<SupplierDto, SupplierDto> {

	public SuppliersView() {
		CatalogStyles.apply(this);
		setId("suppliers-view");
		build();
	}

	@Override
	protected String title() {
		return "Nhà cung cấp";
	}

	@Override
	protected String subtitle() {
		return "Liên hệ, chiết khấu sách mặc định và hạn công nợ";
	}

	@Override
	protected String searchHint() {
		return "Mã, tên nhà cung cấp hoặc địa chỉ";
	}

	@Override
	protected List<TableColumn<SupplierDto, ?>> columns() {
		return List.of(Columns.text("Mã", SupplierDto::supplierId, 100),
				Columns.text("Tên nhà cung cấp", SupplierDto::name, 240),
				Columns.text("Địa chỉ", SupplierDto::address, 260), Columns.text("Điện thoại", SupplierDto::phone, 130),
				Columns.formatted("Chiết khấu sách", SupplierDto::defaultDiscount, SuppliersView::percent, 120),
				Columns.integer("Số ngày nợ", SupplierDto::paymentTermDays, 100));
	}

	static String percent(double value) {
		return value > 0 ? Inputs.plain(value) + "%" : "—";
	}

	@Override
	protected PageResponse<SupplierDto> search(ListQuery query, int page, int size) {
		return LocalPage.of(api().suppliers(query.text()), page, size);
	}

	@Override
	protected String idOf(SupplierDto item) {
		return item.supplierId();
	}

	@Override
	protected SupplierDto load(SupplierDto item) {
		return item;
	}

	@Override
	protected String detailId(SupplierDto value) {
		return value.supplierId();
	}

	@Override
	protected String detailTitle(SupplierDto value) {
		return "Nhà cung cấp " + value.supplierId();
	}

	@Override
	protected Node detail(SupplierDto supplier) {
		VBox box = new VBox(Ui.SPACE_4,
				Ui.row(Ui.SPACE_4, Parts.avatar(supplier.name()),
						Parts.hero(supplier.name(), Ui.label(supplier.address(), "text-muted"))),
				Parts.stats(Parts.stat(percent(supplier.defaultDiscount()), "chiết khấu sách mặc định"),
						Parts.stat(Formats.number(supplier.paymentTermDays()) + " ngày", "được nợ kể từ ngày nhận hàng")),
				Parts.section("Liên hệ",
						grid().field("Mã nhà cung cấp", supplier.supplierId()).field("Điện thoại", supplier.phone())
								.field("Email", supplier.email()).field("Mã số thuế", supplier.taxCode())
								.wide("Địa chỉ", supplier.address())));
		return CatalogStyles.apply(box);
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(Feature.SUPPLIERS), "Chưa có nhà cung cấp nào",
				"Thêm nhà cung cấp để lập đơn đặt hàng và phiếu nhập.");
	}

	@Override
	protected List<Action<SupplierDto>> actions() {
		return List.of(Action.<SupplierDto>global("Thêm nhà cung cấp", Icons.ADD, this::create)
				.requires(Permission.SUPPLIER_EDIT).primary(),
				Action.<SupplierDto>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.SUPPLIER_EDIT));
	}

	private void create() {
		SupplierForm.open(this, api(), null).ifPresent(supplier -> {
			Toasts.success("Đã thêm nhà cung cấp " + supplier.supplierId());
			Lists.searchNow(this, supplier.supplierId());
		});
	}

	private void edit(SupplierDto current) {
		SupplierForm.open(this, api(), current).ifPresent(supplier -> {
			Toasts.success("Đã cập nhật nhà cung cấp " + supplier.supplierId());
			display(supplier);
			reload(supplier.supplierId());
		});
	}
}
