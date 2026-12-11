package com.aidrclaw.core.entity;

/**
 * 质检人工复核状态。
 *
 * <p>只有质检给出明确结论（{@link QualityState#PASSED} / {@link QualityState#FAILED}）的会话
 * 才需要人工复核；{@code SKIPPED} 表示质检不适用，没东西可复核。</p>
 */
public enum ReviewState {
    /** 待复核 */
    PENDING,
    /** 复核通过 */
    APPROVED,
    /** 复核驳回 */
    REJECTED;

    /**
     * 由前端提交的 decision 解析状态。
     *
     * <p>同时接受 {@code approve/approved} 与 {@code reject/rejected}，大小写不敏感。</p>
     */
    public static ReviewState fromDecision(String decision) {
        if (decision == null) {
            throw new IllegalArgumentException("缺少 decision 参数（approve / reject）");
        }
        return switch (decision.trim().toLowerCase()) {
            case "approve", "approved", "pass" -> APPROVED;
            case "reject", "rejected", "refuse" -> REJECTED;
            default -> throw new IllegalArgumentException("非法 decision：" + decision + "（可选 approve / reject）");
        };
    }
}
