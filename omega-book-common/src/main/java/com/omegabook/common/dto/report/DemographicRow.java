package com.omegabook.common.dto.report;

import com.omegabook.common.enums.AgeGroup;
import com.omegabook.common.enums.Gender;

/**
 * Khách mua trong kỳ theo giới tính và nhóm tuổi (tuổi tại ngày cuối kỳ).
 *
 * @param ageGroup {@code null}: chưa có ngày sinh
 */
public record DemographicRow(Gender gender, AgeGroup ageGroup, int customers, double netRevenue) {
}
