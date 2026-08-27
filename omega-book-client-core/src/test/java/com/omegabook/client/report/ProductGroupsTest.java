package com.omegabook.client.report;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;

import com.omegabook.client.report.ProductGroups.Filter;
import com.omegabook.client.report.ProductGroups.GroupRow;
import com.omegabook.client.report.ProductGroups.Grouping;
import com.omegabook.client.report.ProductGroups.Measure;
import com.omegabook.common.dto.report.ProductSalesRow;
import com.omegabook.common.enums.BookCategory;
import com.omegabook.common.enums.ProductKind;
import com.omegabook.common.enums.StationeryType;

/** Lọc trên máy và gộp nhóm của thống kê hàng hoá (chép từ bản Swing). */
class ProductGroupsTest {

	static ProductSalesRow book(String id, String name, BookCategory category, String publisher, int sold,
			double revenue, Double profit) {
		return new ProductSalesRow(id, name, ProductKind.BOOK, category, null, publisher, null, sold, 1, sold * 1000.0,
				revenue, profit == null ? null : revenue, profit == null ? null : revenue - profit, profit, 5);
	}

	static ProductSalesRow pen(String id, String name, String brand, int sold, double revenue) {
		return new ProductSalesRow(id, name, ProductKind.STATIONERY, null, StationeryType.PEN, null, brand, sold, 0,
				sold * 1000.0, revenue, null, null, null, 2);
	}

	private final List<ProductSalesRow> rows = List.of(
			book("SP1", "Dế Mèn", BookCategory.LITERATURE, "NXB  Kim Đồng", 10, 900, 300.0),
			book("SP2", "Tôi thấy hoa vàng", BookCategory.LITERATURE, "nxb kim đồng ", 5, 400, 100.0),
			book("SP3", "Kinh tế học", BookCategory.ECONOMICS, "NXB Trẻ", 3, 2000, null),
			book("SP4", "Không nhóm", null, null, 1, 50, null), pen("SP5", "Bút bi", "Thiên Long", 20, 300));

	@Test
	void filtersBySearchKindCategoryAndNormalizedMaker() {
		assertEquals(5, ProductGroups.filter(rows, Filter.NONE).size());
		assertFalse(Filter.NONE.active());
		assertEquals(List.of("SP1"), ids(ProductGroups.filter(rows, Filter.NONE.withSearch(" dế "))));
		assertEquals(List.of("SP5"), ids(ProductGroups.filter(rows, Filter.NONE.withSearch("sp5"))));
		assertTrue(Filter.NONE.withSearch("x").active());
		assertFalse(Filter.NONE.withSearch("  ").active());

		Filter stationery = new Filter(null, ProductKind.STATIONERY, null, null, null, null);
		assertEquals(List.of("SP5"), ids(ProductGroups.filter(rows, stationery)));
		Filter literature = new Filter(null, null, BookCategory.LITERATURE, null, null, null);
		assertEquals(List.of("SP1", "SP2"), ids(ProductGroups.filter(rows, literature)));
		Filter kimDong = new Filter(null, null, null, null, ProductGroups.normalize("NXB Kim  Đồng"), null);
		assertEquals(List.of("SP1", "SP2"), ids(ProductGroups.filter(rows, kimDong)), "Gộp hoa thường, khoảng trắng");
		Filter brand = new Filter(null, null, null, null, null, "thiên long");
		assertEquals(List.of("SP5"), ids(ProductGroups.filter(rows, brand)));
	}

	@Test
	void makersAreUniqueSortedByDisplayName() {
		Map<String, String> publishers = ProductGroups.makers(rows, ProductKind.BOOK);
		assertEquals(List.of("NXB Kim Đồng", "NXB Trẻ"), List.copyOf(publishers.values()));
		assertEquals(List.of("nxb kim đồng", "nxb trẻ"), List.copyOf(publishers.keySet()));
		assertEquals(Map.of("thiên long", "Thiên Long"), ProductGroups.makers(rows, ProductKind.STATIONERY));
	}

	@Test
	void groupsOnlyMatchingKindSortedByMeasureWithUnknownAndShare() {
		List<GroupRow> groups = ProductGroups.group(rows, Grouping.BOOK_CATEGORY, Measure.NET_REVENUE, true);
		assertEquals(List.of("Kinh tế", "Văn học", "Không rõ"), groups.stream().map(GroupRow::label).toList());
		GroupRow literature = groups.get(1);
		assertEquals(2, literature.products());
		assertEquals(1300, literature.netRevenue());
		assertEquals(13, literature.netQuantity());
		assertEquals(1300.0 * 100 / 3350, literature.share(), 1e-9);
		assertEquals(400.0, literature.grossProfit());
		assertEquals(400.0 * 100 / 1300, literature.grossMargin(), 1e-9);

		List<GroupRow> byQuantity = ProductGroups.group(rows, Grouping.BOOK_CATEGORY, Measure.NET_QUANTITY, true);
		assertEquals("Văn học", byQuantity.get(0).label());

		List<GroupRow> publishers = ProductGroups.group(rows, Grouping.PUBLISHER, Measure.NET_REVENUE, false);
		assertEquals(List.of("NXB Trẻ", "NXB Kim Đồng", "Không rõ"), publishers.stream().map(GroupRow::label).toList());
		assertNull(publishers.get(0).grossProfit(), "Không có quyền: không có lợi nhuận");

		GroupRow total = ProductGroups.total(rows, Grouping.BOOK_CATEGORY, true);
		assertEquals("Tổng", total.label());
		assertEquals(4, total.products());
		assertEquals(100.0, total.share());
		assertNull(ProductGroups.total(List.of(), Grouping.BRAND, true));
	}

	@Test
	void measuresAndTexts() {
		assertEquals(List.of(Measure.NET_REVENUE, Measure.NET_QUANTITY), Measure.available(false));
		assertEquals(3, Measure.available(true).size());
		assertEquals("Văn học", ProductGroups.groupName(rows.get(0)));
		assertEquals("Bút - viết", ProductGroups.groupName(rows.get(4)));
		assertEquals("NXB Kim Đồng", ProductGroups.makerName(rows.get(0)));
		assertEquals("Thiên Long", ProductGroups.makerName(rows.get(4)));
		String totals = ProductGroups.totalsText(rows.subList(0, 2), 5, true);
		assertTrue(totals.startsWith("2 sản phẩm (lọc từ 5)  ·  SL thực bán: 13"), totals);
		assertTrue(totals.contains("Lợi nhuận gộp: " + ReportFormat.money(400)), totals);
		assertFalse(ProductGroups.totalsText(rows, 5, false).contains("Lợi nhuận"));
		assertEquals("Chỉ tính sách; tên nhà xuất bản gộp không phân biệt hoa thường, khoảng trắng.",
				ProductGroups.groupNote(Grouping.PUBLISHER, Measure.NET_REVENUE));
		assertEquals("Chỉ tính văn phòng phẩm; lợi nhuận gộp chỉ tính phần doanh thu đã có giá vốn.",
				ProductGroups.groupNote(Grouping.BRAND, Measure.GROSS_PROFIT));
	}

	private static List<String> ids(List<ProductSalesRow> list) {
		return list.stream().map(ProductSalesRow::productId).toList();
	}
}
