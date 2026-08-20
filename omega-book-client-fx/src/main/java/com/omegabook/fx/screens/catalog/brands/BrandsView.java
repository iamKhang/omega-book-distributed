package com.omegabook.fx.screens.catalog.brands;

import java.util.List;

import com.omegabook.client.api.ProductQuery;
import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.catalog.BrandDto;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.fx.screens.catalog.CatalogStyles;
import com.omegabook.fx.screens.catalog.LocalPage;
import com.omegabook.fx.screens.catalog.Lists;
import com.omegabook.fx.screens.catalog.Parts;
import com.omegabook.fx.ui.EmptyState;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.ui.Ui;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;

/**
 * Thương hiệu (thay {@code BrandManagement_GUI}): danh sách tìm theo mã, tên, quốc gia; chi tiết trong ngăn kéo kèm
 * số sản phẩm văn phòng phẩm của thương hiệu; thêm, sửa cần quyền {@link Permission#BRAND_EDIT}.
 */
public final class BrandsView extends ListDetailView<BrandDto, BrandsView.BrandDetail> {

	/** Thương hiệu và số văn phòng phẩm của nó ({@code -1} nếu không đếm được). */
	public record BrandDetail(BrandDto brand, long products) {
	}

	public BrandsView() {
		CatalogStyles.apply(this);
		setId("brands-view");
		build();
	}

	@Override
	protected String title() {
		return "Thương hiệu";
	}

	@Override
	protected String subtitle() {
		return "Nhãn hàng của văn phòng phẩm";
	}

	@Override
	protected String searchHint() {
		return "Mã, tên thương hiệu hoặc quốc gia";
	}

	@Override
	protected List<TableColumn<BrandDto, ?>> columns() {
		return List.of(Columns.text("Mã", BrandDto::brandId, 110), Columns.text("Tên thương hiệu", BrandDto::name, 280),
				Columns.text("Quốc gia", BrandDto::country, 200));
	}

	@Override
	protected PageResponse<BrandDto> search(ListQuery query, int page, int size) {
		return LocalPage.of(api().brands(query.text()), page, size);
	}

	@Override
	protected String idOf(BrandDto item) {
		return item.brandId();
	}

	@Override
	protected BrandDetail load(BrandDto item) {
		return new BrandDetail(item, countProducts(item.brandId()));
	}

	private static long countProducts(String brandId) {
		try {
			return api().searchProducts(
					new ProductQuery(null, null, ProductKind.STATIONERY, null, null, null, null, brandId), 0, 1)
					.totalElements();
		} catch (RuntimeException e) {
			return -1;
		}
	}

	@Override
	protected String detailId(BrandDetail value) {
		return value.brand().brandId();
	}

	@Override
	protected String detailTitle(BrandDetail value) {
		return "Thương hiệu " + value.brand().brandId();
	}

	@Override
	protected Node detail(BrandDetail value) {
		BrandDto brand = value.brand();
		HBox head = Ui.row(Ui.SPACE_4, Parts.avatar(brand.name()),
				Parts.hero(brand.name(), Parts.badges(Parts.badge(brand.country(), Tone.INFO))));
		VBox box = new VBox(Ui.SPACE_4, head);
		if (value.products() >= 0) {
			box.getChildren().add(Parts.stats(Parts.stat(Formats.number(value.products()), "văn phòng phẩm")));
		}
		box.getChildren().add(Parts.section("Thông tin",
				grid().field("Mã thương hiệu", brand.brandId()).field("Quốc gia", brand.country())
						.wide("Tên thương hiệu", brand.name())));
		return CatalogStyles.apply(box);
	}

	@Override
	protected EmptyState emptyState() {
		return new EmptyState(Icons.feature(com.omegabook.client.menu.Feature.BRANDS), "Chưa có thương hiệu nào",
				"Thêm thương hiệu để gán cho văn phòng phẩm.");
	}

	@Override
	protected List<Action<BrandDetail>> actions() {
		return List.of(Action.<BrandDetail>global("Thêm thương hiệu", Icons.ADD, this::create)
				.requires(Permission.BRAND_EDIT).primary(),
				Action.<BrandDetail>onItem("Sửa", Icons.EDIT, this::edit).requires(Permission.BRAND_EDIT));
	}

	private void create() {
		BrandForm.open(this, api(), null).ifPresent(brand -> {
			Toasts.success("Đã thêm thương hiệu " + brand.brandId());
			Lists.searchNow(this, brand.brandId());
		});
	}

	private void edit(BrandDetail detail) {
		BrandForm.open(this, api(), detail.brand()).ifPresent(brand -> {
			Toasts.success("Đã cập nhật thương hiệu " + brand.brandId());
			display(new BrandDetail(brand, detail.products()));
			reload(brand.brandId());
		});
	}
}
