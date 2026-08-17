package com.omegabook.fx.screens.dev;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.fx.shell.Command;

/** Dữ liệu giả cho trang mẫu và test: sách trong bộ nhớ, tìm theo tên, lọc theo trạng thái, chia trang. */
public final class DemoBooks {

	/** Trạng thái giả. */
	public enum Status {
		SELLING("Đang bán"), LOW("Sắp hết"), STOPPED("Ngừng bán");

		private final String displayName;

		Status(String displayName) {
			this.displayName = displayName;
		}

		public String displayName() {
			return displayName;
		}
	}

	public record Book(String id, String title, String author, double price, int stock, Status status,
			LocalDate updated) {
	}

	private static final String[] TITLES = { "Dế Mèn phiêu lưu ký", "Số đỏ", "Tắt đèn", "Truyện Kiều",
			"Nhà giả kim", "Đắc nhân tâm", "Cho tôi xin một vé đi tuổi thơ", "Mắt biếc", "Tuổi trẻ đáng giá bao nhiêu",
			"Sapiens: Lược sử loài người", "Bố già", "Không gia đình", "Hoàng tử bé", "Lão Hạc", "Chí Phèo" };
	private static final String[] AUTHORS = { "Tô Hoài", "Vũ Trọng Phụng", "Ngô Tất Tố", "Nguyễn Du",
			"Paulo Coelho", "Dale Carnegie", "Nguyễn Nhật Ánh", "Nguyễn Nhật Ánh", "Rosie Nguyễn", "Yuval Noah Harari",
			"Mario Puzo", "Hector Malot", "Antoine de Saint-Exupéry", "Nam Cao", "Nam Cao" };

	private final List<Book> books;

	public DemoBooks(int count) {
		List<Book> list = new ArrayList<>();
		for (int i = 0; i < count; i++) {
			int n = i % TITLES.length;
			Status status = i % 7 == 0 ? Status.STOPPED : i % 5 == 0 ? Status.LOW : Status.SELLING;
			list.add(new Book(String.format(Locale.ROOT, "SP%04d", i + 1),
					TITLES[n] + (i < TITLES.length ? "" : " (tập " + (i / TITLES.length + 1) + ")"), AUTHORS[n],
					45_000 + (i * 7_500 % 300_000), status == Status.LOW ? 2 : (i * 13) % 120, status,
					LocalDate.of(2026, 1, 1).plusDays(i % 330)));
		}
		books = List.copyOf(list);
	}

	public List<Book> all() {
		return books;
	}

	/** Tìm (không phân biệt dấu, tên hoặc mã hoặc tác giả) rồi lấy một trang. */
	public PageResponse<Book> search(String text, Status status, int page, int size) {
		String query = text == null ? "" : Command.fold(text);
		List<Book> matched = books.stream()
				.filter(book -> status == null || book.status() == status)
				.filter(book -> query.isEmpty() || Command.fold(book.title() + " " + book.author() + " " + book.id())
						.contains(query))
				.toList();
		int from = Math.min(page * size, matched.size());
		int to = Math.min(from + size, matched.size());
		int pages = (matched.size() + size - 1) / size;
		return new PageResponse<>(matched.subList(from, to), page, size, matched.size(), pages);
	}
}
