package com.omegabook.common.dto.report;

import com.omegabook.common.enums.CustomerRank;

/** Khách mua trong kỳ theo hạng thành viên hiện tại. */
public record RankRow(CustomerRank rank, int customers, int billCount, double netRevenue) {
}
