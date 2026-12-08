package kr.ac.jbnu.ath.webserviceproject202117321.trial;

/** 루틴의 어디까지 하는지. 통계·하트·칭호는 FULL만 센다 */
public enum TrialScope {

    /** 루틴 전체 (따라 하기, 루틴 기간과 같은 교환) */
    FULL,
    /** 앞 N일만 하는 맛보기 (교환 기간이 루틴 기간보다 짧은 교환) */
    TASTE
}
