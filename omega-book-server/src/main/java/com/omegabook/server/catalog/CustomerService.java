package com.omegabook.server.catalog;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.catalog.CustomerDto;
import com.omegabook.common.dto.catalog.CustomerRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.CustomerRank;
import com.omegabook.common.error.ApiErrorCode;
import com.omegabook.server.common.ApiException;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Likes;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.SequentialIds;
import com.omegabook.server.common.Texts;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.config.OmegaProperties;
import com.omegabook.server.domain.Customer;
import com.omegabook.server.repository.CustomerRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.criteria.Predicate;

/** Quản lý khách hàng và tra cứu khách hàng cho màn hình bán hàng. */
@Service
public class CustomerService {

	private final CustomerRepository customerRepository;
	private final CatalogMapper mapper;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;
	private final String defaultCustomerId;

	public CustomerService(CustomerRepository customerRepository, CatalogMapper mapper,
			TransactionRetry transactionRetry, EntityManager entityManager, Clock clock, OmegaProperties properties) {
		this.customerRepository = customerRepository;
		this.mapper = mapper;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
		this.defaultCustomerId = properties.sales().defaultCustomerId();
	}

	@Transactional(readOnly = true)
	public PageResponse<CustomerDto> search(CustomerFilter filter, int page, int size) {
		var pageable = Paging.of(page, size, Sort.by("customerId"));
		LocalDate today = LocalDate.now(clock);
		return Paging.toResponse(customerRepository.findAll(matching(filter, today), pageable),
				customers -> customers.stream().map(mapper::toDto).toList());
	}

	@Transactional(readOnly = true)
	public CustomerDto get(String customerId) {
		return mapper.toDto(find(customerId));
	}

	/** Tra cứu khi bán hàng. Nếu dữ liệu cũ có số trùng thì lấy khách hàng có mã nhỏ nhất. */
	@Transactional(readOnly = true)
	public CustomerDto findByPhone(String phone) {
		String normalized = phone.replaceAll("\\D", "");
		return customerRepository.findFirstByPhoneNumberOrderByCustomerIdAsc(normalized).map(mapper::toDto)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND,
						"Không tìm thấy khách hàng có số điện thoại \"" + normalized + "\""));
	}

	@Transactional(readOnly = true)
	public CustomerDto defaultCustomer() {
		return customerRepository.findById(defaultCustomerId).map(mapper::toDto)
				.orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND,
						"CSDL chưa có khách hàng mặc định " + defaultCustomerId));
	}

	public CustomerDto create(CustomerRequest request) {
		validateDateOfBirth(request);
		String phone = request.phoneNumber().trim();
		return transactionRetry.execute(() -> {
			ensurePhoneAvailable(phone, null);
			String prefix = CatalogIds.customerPrefix(request.dateOfBirth(), request.gender());
			String id = SequentialIds.next(prefix,
					customerRepository.findMaxId(prefix, CatalogIds.length(prefix)));
			Customer customer = new Customer(id, request.name().trim(), phone, request.gender(),
					request.dateOfBirth(), request.address().trim());
			entityManager.persist(customer);
			entityManager.flush();
			return mapper.toDto(customer);
		});
	}

	/**
	 * Sửa thông tin cá nhân (không sửa điểm). Chỉ kiểm tra trùng số điện thoại khi số bị đổi, để vẫn sửa được
	 * những khách hàng mà dữ liệu cũ đã trùng số.
	 */
	public CustomerDto update(String customerId, CustomerRequest request) {
		validateDateOfBirth(request);
		if (defaultCustomerId.equals(Texts.normalizeId(customerId))) {
			throw new ApiException(ApiErrorCode.DEFAULT_CUSTOMER_LOCKED);
		}
		String phone = request.phoneNumber().trim();
		return transactionRetry.execute(() -> {
			Customer customer = find(customerId);
			if (!phone.equals(customer.getPhoneNumber())) {
				ensurePhoneAvailable(phone, customer.getCustomerId());
			}
			customer.update(request.name().trim(), phone, request.gender(), request.dateOfBirth(),
					request.address().trim());
			entityManager.flush();
			return mapper.toDto(customer);
		});
	}

	// ------------------------------------------------------------------------------------------------

	/** Khóa số điện thoại tới hết transaction rồi kiểm tra đã có khách hàng khác dùng chưa. */
	private void ensurePhoneAvailable(String phone, String ownerId) {
		List<String> holders = customerRepository.lockIdsByPhoneNumber(phone);
		holders.stream().filter(id -> !id.equals(ownerId)).findFirst().ifPresent(other -> {
			throw new ApiException(ApiErrorCode.PHONE_NUMBER_IN_USE,
					"Số điện thoại " + phone + " đã được dùng cho khách hàng " + other, Map.of("customerId", other));
		});
	}

	private void validateDateOfBirth(CustomerRequest request) {
		if (request.dateOfBirth().isAfter(LocalDate.now(clock))) {
			throw FieldErrors.invalid("dateOfBirth", "Ngày sinh không được sau ngày hiện tại");
		}
	}

	private Customer find(String customerId) {
		String id = Texts.normalizeId(customerId);
		return customerRepository.findById(id).orElseThrow(() -> new ApiException(ApiErrorCode.CUSTOMER_NOT_FOUND,
				"Không tìm thấy khách hàng có mã " + id));
	}

	private static Specification<Customer> matching(CustomerFilter filter, LocalDate today) {
		return (root, query, cb) -> {
			List<Predicate> predicates = new ArrayList<>();
			if (ProductService.hasText(filter.search())) {
				String text = filter.search().trim();
				predicates.add(cb.or(
						cb.like(cb.upper(root.get("customerId")), Likes.prefix(text.toUpperCase(Locale.ROOT)),
								Likes.ESCAPE),
						cb.like(root.get("phoneNumber"), Likes.prefix(text), Likes.ESCAPE),
						Likes.foldedContains(cb, root.get("name"), text)));
			}
			if (filter.gender() != null) {
				predicates.add(cb.equal(root.get("male"), filter.gender().isMale()));
			}
			if (filter.rank() != null) {
				CustomerRank rank = filter.rank();
				predicates.add(cb.greaterThanOrEqualTo(root.get("score"), rank.minScore()));
				if (rank.ordinal() + 1 < CustomerRank.values().length) {
					predicates.add(cb.lessThan(root.get("score"), CustomerRank.values()[rank.ordinal() + 1].minScore()));
				}
			}
			if (filter.ageGroup() != null) {
				// Tuổi >= n  <=>  ngày sinh <= hôm nay lùi n năm.
				LocalDate turned18 = today.minusYears(18);
				LocalDate turned41 = today.minusYears(41);
				switch (filter.ageGroup()) {
				case UNDER_18 -> predicates.add(cb.greaterThan(root.get("dateOfBirth"), turned18));
				case FROM_18_TO_40 -> {
					predicates.add(cb.lessThanOrEqualTo(root.get("dateOfBirth"), turned18));
					predicates.add(cb.greaterThan(root.get("dateOfBirth"), turned41));
				}
				case OVER_40 -> predicates.add(cb.lessThanOrEqualTo(root.get("dateOfBirth"), turned41));
				}
			}
			return cb.and(predicates.toArray(Predicate[]::new));
		};
	}
}
