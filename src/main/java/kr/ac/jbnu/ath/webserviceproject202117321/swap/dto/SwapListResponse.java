package kr.ac.jbnu.ath.webserviceproject202117321.swap.dto;

import java.util.List;

/** 내 교환 목록 (최근 신청 순) */
public record SwapListResponse(List<SwapResponse> items) {
}
