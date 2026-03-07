package com.omegabook.server.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.enums.Gender;
import com.omegabook.server.support.IntegrationTest;

import tools.jackson.core.type.TypeReference;

class CustomerIntegrationTest extends IntegrationTest {

	private static final String SILVER_PHONE = "0901111111";

	@Autowired
	private Clock clock;

	private String token;

	@BeforeEach
	void setUp() throws Exception {
		token = login(STAFF);
	}

	private static CustomerRequest request(String name, String phone, Gender gender, LocalDate dateOfBirth) {
		return new CustomerRequest(name, phone, gender, dateOfBirth, "12 Nguyễn Văn Bảo, Gò Vấp");
	}

	private CustomerDto create(CustomerRequest request) throws Exception {
		return read(postJson(token, "/api/customers", request).andExpect(status().isCreated()).andReturn(),
				CustomerDto.class);
	}

	private List<String> searchIds(String query, Object... uriVariables) throws Exception {
		byte[] body = getWith(token, "/api/customers?" + query, uriVariables).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsByteArray();
		PageResponse<CustomerDto> page = json.readValue(body, new TypeReference<PageResponse<CustomerDto>>() {
		});
		return page.content().stream().map(CustomerDto::customerId).toList();
	}

	private void insertCustomer(String id, String phone, int score, boolean male, LocalDate dateOfBirth) {
		jdbc.update("insert into Customer (customerID, name, phoneNumber, score, gender, dateOfBirth, address) "
				+ "values (?, N'Khách test', ?, ?, ?, ?, N'TP HCM')", id, phone, score, male, dateOfBirth);
	}

	@Test
	void createGeneratesLegacyIdFromBirthYearAndGender() throws Exception {
		CustomerDto first = create(request("Nguyễn Văn A", "0911000001", Gender.MALE, LocalDate.of(1990, 3, 4)));
		CustomerDto second = create(request("Nguyễn Văn B", "0911000002", Gender.MALE, LocalDate.of(1990, 8, 9)));
		CustomerDto female = create(request("Trần Thị C", "0911000003", Gender.FEMALE, LocalDate.of(1990, 1, 1)));

		assertThat(first.customerId()).isEqualTo("KH199010000");
		assertThat(second.customerId()).isEqualTo("KH199010001");
		assertThat(female.customerId()).isEqualTo("KH199000000");
		assertThat(first.score()).isZero();
		assertThat(first.rank()).isEqualTo(CustomerRank.NOTHING);
		assertThat(first.gender()).isEqualTo(Gender.MALE);
		assertThat(first.dateOfBirth()).isEqualTo(LocalDate.of(1990, 3, 4));
		assertThat(row("select gender, address from Customer where customerID = ?", first.customerId()))
				.containsEntry("gender", true).containsEntry("address", "12 Nguyễn Văn Bảo, Gò Vấp");
	}

	@Test
	void rejectsDuplicateOrInvalidData() throws Exception {
		postJson(token, "/api/customers", request("Trùng số", SILVER_PHONE, Gender.MALE, LocalDate.of(1990, 1, 1)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHONE_NUMBER_IN_USE"))
				.andExpect(jsonPath("$.customerId").value(SILVER_CUSTOMER));
		postJson(token, "/api/customers", request("Sai số", "0123456789", Gender.MALE, LocalDate.of(1990, 1, 1)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.phoneNumber").exists());
		postJson(token, "/api/customers",
				request("Chưa sinh", "0911000009", Gender.MALE, LocalDate.now(clock).plusDays(1)))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.dateOfBirth").exists());
		postJson(token, "/api/customers", new CustomerRequest(" ", "0911000009", null, null, ""))
				.andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.name").exists())
				.andExpect(jsonPath("$.errors.gender").exists()).andExpect(jsonPath("$.errors.address").exists());
		assertThat(jdbc.queryForObject("select count(*) from Customer", Integer.class)).isEqualTo(3);
	}

	@Test
	void concurrentCreatesWithSamePhoneCreateOnlyOneCustomer() throws Exception {
		ExecutorService pool = Executors.newFixedThreadPool(5);
		try {
			List<Future<Integer>> results = new ArrayList<>();
			for (int i = 0; i < 5; i++) {
				LocalDate dateOfBirth = LocalDate.of(1980 + i, 1, 1); // mã khác nhau, chỉ trùng số điện thoại
				Callable<Integer> create = () -> postJson(token, "/api/customers",
						request("Khách " + dateOfBirth.getYear(), "0933000000", Gender.FEMALE, dateOfBirth)).andReturn()
						.getResponse().getStatus();
				results.add(pool.submit(create));
			}
			List<Integer> statuses = new ArrayList<>();
			for (Future<Integer> result : results) {
				statuses.add(result.get());
			}
			assertThat(statuses).filteredOn(s -> s == 201).hasSize(1);
			assertThat(statuses).filteredOn(s -> s != 201).allMatch(s -> s == 409);
			assertThat(jdbc.queryForObject("select count(*) from Customer where phoneNumber = '0933000000'",
					Integer.class)).isEqualTo(1);
		} finally {
			pool.shutdownNow();
		}
	}

	@Test
	void updateChangesPersonalInfoButNeverScoreOrId() throws Exception {
		CustomerDto updated = read(putJson(token, "/api/customers/" + SILVER_CUSTOMER,
				new CustomerRequest("Khách Bạc (đã sửa)", "0901111112", Gender.FEMALE, LocalDate.of(1993, 5, 6),
						"Quận 1"))
				.andExpect(status().isOk()).andReturn(), CustomerDto.class);

		assertThat(updated.customerId()).isEqualTo(SILVER_CUSTOMER);
		assertThat(updated.name()).isEqualTo("Khách Bạc (đã sửa)");
		assertThat(updated.phoneNumber()).isEqualTo("0901111112");
		assertThat(updated.gender()).isEqualTo(Gender.FEMALE);
		assertThat(updated.score()).isEqualTo(1500);
		assertThat(scoreOf(SILVER_CUSTOMER)).isEqualTo(1500);
	}

	@Test
	void updateChecksPhoneOnlyWhenItChanges() throws Exception {
		// Dữ liệu cũ có thể đã trùng số: vẫn sửa được tên nếu giữ nguyên số
		insertCustomer("KH199210000", SILVER_PHONE, 0, true, LocalDate.of(1992, 1, 1));
		putJson(token, "/api/customers/KH199210000",
				request("Khách trùng số cũ", SILVER_PHONE, Gender.MALE, LocalDate.of(1992, 1, 1)))
				.andExpect(status().isOk());

		putJson(token, "/api/customers/KH199200002",
				request("Đổi sang số đã có", SILVER_PHONE, Gender.FEMALE, LocalDate.of(1992, 2, 2)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PHONE_NUMBER_IN_USE"));
	}

	@Test
	void defaultCustomerCannotBeEdited() throws Exception {
		putJson(token, "/api/customers/" + DEFAULT_CUSTOMER,
				request("Khách lẻ", "0987654321", Gender.MALE, LocalDate.of(2000, 1, 1)))
				.andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DEFAULT_CUSTOMER_LOCKED"));
		putJson(token, "/api/customers/KH999999999",
				request("Không có", "0911000009", Gender.MALE, LocalDate.of(2000, 1, 1)))
				.andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("CUSTOMER_NOT_FOUND"));
	}

	@Test
	void filtersByGenderRankAndSearchText() throws Exception {
		assertThat(searchIds("gender=FEMALE")).containsExactly("KH199200002");
		assertThat(searchIds("rank=SILVER")).containsExactly(SILVER_CUSTOMER);
		assertThat(searchIds("rank=NOTHING")).containsExactly(DEFAULT_CUSTOMER, "KH199200002");
		assertThat(searchIds("search=090111")).containsExactly(SILVER_CUSTOMER);
		assertThat(searchIds("search=kh1992")).containsExactly(SILVER_CUSTOMER, "KH199200002");
		assertThat(searchIds("search={text}", "hạng bạc"))
				.containsExactly(SILVER_CUSTOMER);
		assertThat(searchIds("page=1&size=2")).containsExactly("KH199200002");

		// Tra cứu chính xác theo số điện thoại (màn hình bán hàng) vẫn dùng cùng đường dẫn
		getWith(token, "/api/customers?phone=" + SILVER_PHONE).andExpect(status().isOk())
				.andExpect(jsonPath("$.customerId").value(SILVER_CUSTOMER));
	}

	@Test
	void ageGroupsDoNotOverlap() throws Exception {
		jdbc.update("delete from Customer");
		LocalDate today = LocalDate.now(clock);
		insertCustomer("KH000000017", "0911000017", 0, true, today.minusYears(18).plusDays(1)); // 17 tuổi
		insertCustomer("KH000000018", "0911000018", 0, true, today.minusYears(18)); // tròn 18 tuổi hôm nay
		insertCustomer("KH000000040", "0911000040", 0, true, today.minusYears(41).plusDays(1)); // 40 tuổi
		insertCustomer("KH000000041", "0911000041", 0, true, today.minusYears(41)); // tròn 41 tuổi hôm nay

		assertThat(searchIds("ageGroup=UNDER_18")).containsExactly("KH000000017");
		assertThat(searchIds("ageGroup=FROM_18_TO_40")).containsExactly("KH000000018", "KH000000040");
		assertThat(searchIds("ageGroup=OVER_40")).containsExactly("KH000000041");
	}
}
