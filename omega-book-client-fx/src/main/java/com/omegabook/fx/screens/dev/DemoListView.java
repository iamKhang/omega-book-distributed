package com.omegabook.fx.screens.dev;

import java.util.List;

import com.omegabook.client.format.Formats;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.Permission;
import com.omegabook.fx.screens.dev.DemoBooks.Book;
import com.omegabook.fx.screens.dev.DemoBooks.Status;
import com.omegabook.fx.ui.Icons;
import com.omegabook.fx.ui.StatusBadge;
import com.omegabook.fx.ui.Toasts;
import com.omegabook.fx.ui.Tone;
import com.omegabook.fx.view.Action;
import com.omegabook.fx.view.Choice;
import com.omegabook.fx.view.Columns;
import com.omegabook.fx.view.Filter;
import com.omegabook.fx.view.FilterChip;
import com.omegabook.fx.view.ListDetailView;
import com.omegabook.fx.view.ListQuery;

import javafx.scene.Node;
import javafx.scene.control.TableColumn;

/** Danh sách mẫu dùng {@link ListDetailView} với dữ liệu giả (trang "Mẫu giao diện" và test). */
public final class DemoListView extends ListDetailView<Book, Book> {

	private final DemoBooks data;
	private final DetailMode mode;
	private final FilterChip<Status> status = new FilterChip<>("Trạng thái",
			Choice.ofEnum("Tất cả", Status.values()));
	private volatile int searches;

	public DemoListView(DemoBooks data, DetailMode mode) {
		this.data = data;
		this.mode = mode;
		build();
	}

	@Override
	protected String title() {
		return "Sách (dữ liệu mẫu)";
	}

	@Override
	protected String subtitle() {
		return "Tìm, lọc, chia trang và xem chi tiết — không gọi máy chủ.";
	}

	@Override
	protected List<TableColumn<Book, ?>> columns() {
		return List.of(Columns.text("Mã", Book::id, 90), Columns.text("Tên sách", Book::title, 280),
				Columns.text("Tác giả", Book::author, 180), Columns.money("Giá bán", Book::price, 120),
				Columns.integer("Tồn", Book::stock, 70),
				Columns.badge("Trạng thái", Book::status, DemoListView::tone, 120),
				Columns.date("Cập nhật", Book::updated));
	}

	static Tone tone(Status value) {
		return switch (value) {
		case SELLING -> Tone.SUCCESS;
		case LOW -> Tone.WARNING;
		case STOPPED -> Tone.NEUTRAL;
		};
	}

	@Override
	protected List<Filter> filters() {
		return List.of(status);
	}

	@Override
	protected PageResponse<Book> search(ListQuery query, int page, int size) {
		searches++;
		return data.search(query.text(), query.value(status), page, size);
	}

	/** Số lần đã tìm (cho test). */
	public int searches() {
		return searches;
	}

	@Override
	protected String idOf(Book item) {
		return item.id();
	}

	@Override
	protected Book load(Book item) {
		return item;
	}

	@Override
	protected String detailId(Book value) {
		return value.id();
	}

	@Override
	protected String detailTitle(Book value) {
		return value.title();
	}

	@Override
	protected DetailMode detailMode() {
		return mode;
	}

	@Override
	protected Node detail(Book value) {
		return grid().field("Mã", value.id()).field("Tác giả", value.author())
				.field("Giá bán", Formats.money(value.price())).field("Tồn", Formats.number(value.stock()))
				.field("Trạng thái", new StatusBadge(value.status().displayName(), tone(value.status())))
				.field("Cập nhật", Formats.date(value.updated()));
	}

	@Override
	protected List<Action<Book>> actions() {
		return List.of(Action.<Book>global("Thêm sách", Icons.ADD, () -> Toasts.info("Mẫu: mở biểu mẫu thêm sách"))
				.primary(),
				Action.<Book>onItem("Sửa", Icons.EDIT, book -> Toasts.info("Mẫu: sửa " + book.id())),
				Action.<Book>onItem("Ngừng bán", Icons.DELETE, book -> Toasts.warning("Mẫu: ngừng bán " + book.id()))
						.enabledWhen(book -> book.status() != Status.STOPPED, "Sách đã ngừng bán").danger(),
				Action.<Book>onItem("Xem giá vốn", Icons.MONEY, book -> Toasts.info("Mẫu: giá vốn"))
						.requires(Permission.REPORT_PROFIT_VIEW));
	}
}
