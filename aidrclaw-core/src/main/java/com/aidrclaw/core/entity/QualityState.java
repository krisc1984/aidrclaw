package com.aidrclaw.core.entity;

import com.aidrclaw.quality.model.QualityReport;

/**
 * 会话质检状态。
 *
 * <p>把「没质检」和「质检不过」分开，避免用 {@code quality_passed=false} 一把兜住，
 * 从而污染通过率统计。</p>
 */
public enum QualityState {
    /** 还没质检 */
    PENDING,
    /** 质检通过 */
    PASSED,
    /** 质检不通过（有明确扣分或违规） */
    FAILED,
    /** 不适用：没有对话/录制等质检前置条件，未产生分数 */
    SKIPPED;

    /**
     * 由质检报告推导状态。报告标记 applicable=false 时归为 SKIPPED，不算不通过。
     */
    public static QualityState fromReport(QualityReport report) {
        if (report == null) {
            return PENDING;
        }
        if (Boolean.FALSE.equals(report.getApplicable())) {
            return SKIPPED;
        }
        return Boolean.TRUE.equals(report.getPassed()) ? PASSED : FAILED;
    }
}
