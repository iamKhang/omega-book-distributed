package com.omegabook.server.admin;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.omegabook.common.dto.admin.CatalogLimitsDto;
import com.omegabook.common.dto.admin.CompanyInfoDto;
import com.omegabook.common.dto.admin.CompanyInfoRequest;
import com.omegabook.common.dto.admin.SystemSettingAuditDto;
import com.omegabook.common.dto.admin.SystemSettingDto;
import com.omegabook.common.dto.admin.SystemSettingsRequest;
import com.omegabook.common.dto.common.PageResponse;
import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.server.auth.CurrentEmployee;
import com.omegabook.server.common.FieldErrors;
import com.omegabook.server.common.Paging;
import com.omegabook.server.common.TransactionRetry;
import com.omegabook.server.domain.CompanyInfo;
import com.omegabook.server.domain.SystemSetting;
import com.omegabook.server.domain.SystemSettingAudit;
import com.omegabook.server.repository.CompanyInfoRepository;
import com.omegabook.server.repository.EmployeeRepository;
import com.omegabook.server.repository.SystemSettingAuditRepository;
import com.omegabook.server.repository.SystemSettingRepository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;

/** Cài đặt hệ thống và thông tin doanh nghiệp: xem, sửa (kiểm tra khoảng giá trị), nhật ký. */
@Service
public class SystemSettingsService {

	/** Tiền tố khoá nhật ký của thông tin doanh nghiệp. */
	public static final String COMPANY_PREFIX = "COMPANY.";
	private static final Map<String, String> COMPANY_LABELS = new LinkedHashMap<>();
	static {
		COMPANY_LABELS.put("name", "Tên doanh nghiệp");
		COMPANY_LABELS.put("slogan", "Khẩu hiệu");
		COMPANY_LABELS.put("taxCode", "Mã số thuế");
		COMPANY_LABELS.put("address", "Địa chỉ trụ sở");
		COMPANY_LABELS.put("hotline", "Hotline");
		COMPANY_LABELS.put("website", "Website");
		COMPANY_LABELS.put("receiptFooter", "Lời chào cuối hoá đơn");
	}

	private final SystemSettings settings;
	private final SystemSettingRepository settingRepository;
	private final SystemSettingAuditRepository auditRepository;
	private final CompanyInfoRepository companyRepository;
	private final EmployeeRepository employeeRepository;
	private final TransactionRetry transactionRetry;
	private final EntityManager entityManager;
	private final Clock clock;

	public SystemSettingsService(SystemSettings settings, SystemSettingRepository settingRepository,
			SystemSettingAuditRepository auditRepository, CompanyInfoRepository companyRepository,
			EmployeeRepository employeeRepository, TransactionRetry transactionRetry, EntityManager entityManager,
			Clock clock) {
		this.settings = settings;
		this.settingRepository = settingRepository;
		this.auditRepository = auditRepository;
		this.companyRepository = companyRepository;
		this.employeeRepository = employeeRepository;
		this.transactionRetry = transactionRetry;
		this.entityManager = entityManager;
		this.clock = clock;
	}

	// ---------------------------------------------------------------- cài đặt hệ thống

	@Transactional(readOnly = true)
	public List<SystemSettingDto> list() {
		Map<SystemSettingKey, SystemSetting> rows = new EnumMap<>(SystemSettingKey.class);
		settingRepository.findAll().forEach(row -> rows.put(row.getKey(), row));
		Map<String, String> names = names(rows.values().stream().map(SystemSetting::getUpdatedBy).toList());
		List<SystemSettingDto> result = new ArrayList<>();
		for (SystemSettingKey key : SystemSettingKey.values()) {
			SystemSetting row = rows.get(key);
			int value = row != null && key.accepts(row.getValue()) ? row.getValue() : settings.defaultValue(key);
			result.add(new SystemSettingDto(key, key.group(), key.label(), key.unit(), key.min(), key.max(),
					key.description(), value, settings.defaultValue(key), row == null ? null : row.getUpdatedAt(),
					row == null ? null : row.getUpdatedBy(),
					row == null ? null : names.get(row.getUpdatedBy())));
		}
		return result;
	}

	/** Đổi các tham số được gửi; mọi giá trị phải trong khoảng cho phép (sai một ô thì không đổi gì). */
	public List<SystemSettingDto> update(CurrentEmployee current, SystemSettingsRequest request) {
		Map<String, String> errors = new LinkedHashMap<>();
		request.values().forEach((key, value) -> {
			if (key == null) {
				return;
			}
			if (value == null || !key.accepts(value)) {
				errors.put(key.name(), key.label() + " phải từ " + key.min() + " đến " + key.max() + " " + key.unit());
			}
		});
		if (request.values().containsKey(null)) {
			errors.put("values", "Có tham số không tồn tại");
		}
		if (!errors.isEmpty()) {
			throw FieldErrors.invalid(errors);
		}
		transactionRetry.execute(() -> {
			LocalDateTime now = LocalDateTime.now(clock);
			for (SystemSettingKey key : SystemSettingKey.values()) {
				Integer value = request.values().get(key);
				if (value == null) {
					continue;
				}
				SystemSetting row = entityManager.find(SystemSetting.class, key, LockModeType.PESSIMISTIC_WRITE);
				int old;
				if (row == null) {
					old = settings.defaultValue(key);
					row = new SystemSetting(key, value);
					entityManager.persist(row);
				} else {
					old = key.accepts(row.getValue()) ? row.getValue() : settings.defaultValue(key);
				}
				if (old == value) {
					continue;
				}
				entityManager.persist(new SystemSettingAudit(now, current.employeeId(), key.name(),
						String.valueOf(old), String.valueOf(value)));
				row.change(value, current.employeeId(), now);
			}
			entityManager.flush();
			settings.invalidate();
			return null;
		});
		return list();
	}

	@Transactional(readOnly = true)
	public PageResponse<SystemSettingAuditDto> history(int page, int size) {
		var result = auditRepository.findAllByOrderByCreatedAtDescIdDesc(Paging.of(page, size,
				org.springframework.data.domain.Sort.unsorted()));
		Map<String, String> names = names(result.getContent().stream().map(SystemSettingAudit::getActorId).toList());
		return Paging.toResponse(result, rows -> rows.stream()
				.map(a -> new SystemSettingAuditDto(a.getId(), a.getCreatedAt(), a.getActorId(),
						names.get(a.getActorId()), a.getKey(), label(a.getKey()), a.getOldValue(), a.getNewValue()))
				.toList());
	}

	static String label(String key) {
		if (key.startsWith(COMPANY_PREFIX)) {
			return "Thông tin doanh nghiệp · "
					+ COMPANY_LABELS.getOrDefault(key.substring(COMPANY_PREFIX.length()), key);
		}
		try {
			return SystemSettingKey.valueOf(key).label();
		} catch (IllegalArgumentException e) {
			return key;
		}
	}

	public CatalogLimitsDto catalogLimits() {
		return new CatalogLimitsDto(settings.maxImagesPerProduct(), settings.maxImageBytes());
	}

	// ---------------------------------------------------------------- thông tin doanh nghiệp

	@Transactional(readOnly = true)
	public CompanyInfoDto company() {
		return companyRepository.findById(CompanyInfo.ID).map(SystemSettingsService::toDto)
				.orElse(CompanyInfoDto.DEFAULT);
	}

	public CompanyInfoDto updateCompany(CurrentEmployee current, CompanyInfoRequest request) {
		return transactionRetry.execute(() -> {
			CompanyInfo info = entityManager.find(CompanyInfo.class, CompanyInfo.ID, LockModeType.PESSIMISTIC_WRITE);
			if (info == null) {
				info = new CompanyInfo(CompanyInfoDto.DEFAULT.name());
				entityManager.persist(info);
			}
			Map<String, String> before = fields(toDto(info));
			CompanyInfoDto next = new CompanyInfoDto(request.name().strip(), clean(request.slogan()),
					clean(request.taxCode()), clean(request.address()), clean(request.hotline()),
					clean(request.website()), clean(request.receiptFooter()));
			Map<String, String> after = fields(next);
			LocalDateTime now = LocalDateTime.now(clock);
			boolean changed = false;
			for (Map.Entry<String, String> entry : after.entrySet()) {
				String old = before.get(entry.getKey());
				if (!Objects.equals(old, entry.getValue())) {
					changed = true;
					entityManager.persist(new SystemSettingAudit(now, current.employeeId(),
							COMPANY_PREFIX + entry.getKey(), old, entry.getValue()));
				}
			}
			if (changed) {
				info.update(next.name(), next.slogan(), next.taxCode(), next.address(), next.hotline(), next.website(),
						next.receiptFooter(), current.employeeId(), now);
				entityManager.flush();
			}
			return toDto(info);
		});
	}

	private static Map<String, String> fields(CompanyInfoDto dto) {
		Map<String, String> map = new LinkedHashMap<>();
		map.put("name", dto.name());
		map.put("slogan", dto.slogan());
		map.put("taxCode", dto.taxCode());
		map.put("address", dto.address());
		map.put("hotline", dto.hotline());
		map.put("website", dto.website());
		map.put("receiptFooter", dto.receiptFooter());
		return map;
	}

	private static CompanyInfoDto toDto(CompanyInfo info) {
		return new CompanyInfoDto(info.getName(), info.getSlogan(), info.getTaxCode(), info.getAddress(),
				info.getHotline(), info.getWebsite(), info.getReceiptFooter());
	}

	private static String clean(String value) {
		return value == null || value.isBlank() ? null : value.strip();
	}

	private Map<String, String> names(List<String> ids) {
		Map<String, String> names = new HashMap<>();
		employeeRepository.findAllById(ids.stream().filter(Objects::nonNull).collect(Collectors.toSet()))
				.forEach(e -> names.put(e.getEmployeeId(), e.getName()));
		return names;
	}
}
