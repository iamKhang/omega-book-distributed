package com.omegabook.server.dbtool;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.omegabook.server.dbtool.TableOrder.Edge;

class TableOrderTest {

	@Test
	void parentsComeBeforeChildrenAndTiesAreSortedByName() {
		// Một phần schema thật: bill -> customer, employee; employee -> store; orderdetail -> bill, product.
		List<Edge> edges = List.of(new Edge("bill", "customer"), new Edge("bill", "employee"),
				new Edge("employee", "store"), new Edge("orderdetail", "bill"), new Edge("orderdetail", "product"),
				new Edge("account", "employee"));
		TableOrder.Result result = TableOrder.sort(
				List.of("orderdetail", "bill", "product", "store", "employee", "customer", "account", "brand"), edges);

		assertThat(result.cycles()).isEmpty();
		assertThat(result.order()).containsExactly("brand", "customer", "product", "store", "employee", "account",
				"bill", "orderdetail");
		for (Edge e : edges) {
			assertThat(result.order().indexOf(e.parent())).as(e.toString())
					.isLessThan(result.order().indexOf(e.child()));
		}
	}

	@Test
	void severalForeignKeysToTheSameParentCountOnce() {
		// stocktransfer có fromStoreID và toStoreID cùng trỏ tới store.
		TableOrder.Result result = TableOrder.sort(List.of("stocktransfer", "store"),
				List.of(new Edge("stocktransfer", "store"), new Edge("stocktransfer", "store")));
		assertThat(result.order()).containsExactly("store", "stocktransfer");
		assertThat(result.cycles()).isEmpty();
	}

	@Test
	void edgesToTablesOutsideTheListAreIgnored() {
		TableOrder.Result result = TableOrder.sort(List.of("b", "a"), List.of(new Edge("a", "khong_chep")));
		assertThat(result.order()).containsExactly("a", "b");
	}

	@Test
	void reportsCyclesAndSelfReferences() {
		List<Edge> edges = List.of(new Edge("a", "b"), new Edge("b", "c"), new Edge("c", "a"), // chu trình a-b-c
				new Edge("d", "a"), // d chỉ phụ thuộc chu trình: không phải chu trình, nhưng cũng không xếp được
				new Edge("e", "e"), // tự tham chiếu
				new Edge("f", "g")); // bình thường
		TableOrder.Result result = TableOrder.sort(List.of("a", "b", "c", "d", "e", "f", "g"), edges);

		assertThat(result.cycles()).containsExactly(List.of("a", "b", "c"), List.of("e"));
		assertThat(result.order()).containsExactly("g", "f");
	}

	@Test
	void emptyInputGivesEmptyOrder() {
		TableOrder.Result result = TableOrder.sort(List.of(), List.of());
		assertThat(result.order()).isEmpty();
		assertThat(result.cycles()).isEmpty();
	}
}
