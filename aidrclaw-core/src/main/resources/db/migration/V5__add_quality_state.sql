-- V5: 质检状态拆分
-- 原先只用 quality_passed 表示结果，导致「没质检」和「质检不过」都落到 false，
-- 通过率统计会被污染。这里单独加 quality_state 并把历史数据回填。

ALTER TABLE flow_session ADD COLUMN quality_state VARCHAR(16) NOT NULL DEFAULT 'PENDING';

COMMENT ON COLUMN flow_session.quality_state IS '质检状态：PENDING/PASSED/FAILED/SKIPPED';

-- 历史数据：有分数的按通过与否回填
UPDATE flow_session
   SET quality_state = CASE WHEN quality_passed THEN 'PASSED' ELSE 'FAILED' END
 WHERE quality_score IS NOT NULL;

-- 历史数据：因缺对话状态被判 0 分的，归为 SKIPPED（不适用），并清掉伪分数
UPDATE flow_session
   SET quality_state = 'SKIPPED',
       quality_score = NULL,
       quality_passed = NULL
 WHERE quality_report LIKE '%未找到对话状态%';

CREATE INDEX idx_flow_session_quality_state ON flow_session(quality_state);
