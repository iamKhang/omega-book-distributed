package com.omegabook.server.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import com.omegabook.common.enums.SystemSettingKey;
import com.omegabook.server.domain.SystemSetting;

public interface SystemSettingRepository extends JpaRepository<SystemSetting, SystemSettingKey> {
}
