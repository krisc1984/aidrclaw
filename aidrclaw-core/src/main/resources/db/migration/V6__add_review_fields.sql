-- V6: 质检人工复核结论落库
-- 之前复核结论只存在前端 state 里，刷新即丢。这里把结论、意见、复核人、时间持久化。

ALTER TABLE flow_session ADD COLUMN review_state VARCHAR(16) NOT NULL DEFAULT 'PENDING';
ALTER TABLE flow_session ADD COLUMN review_comment VARCHAR(500);
ALTER TABLE flow_session ADD COLUMN reviewer VARCHAR(64);
ALTER TABLE flow_session ADD COLUMN reviewed_at TIMESTAMP;

COMMENT ON COLUMN flow_session.review_state IS '复核状态：PENDING/APPROVED/REJECTED';
COMMENT ON COLUMN flow_session.review_comment IS '复核意见';
COMMENT ON COLUMN flow_session.reviewer IS '复核人';
COMMENT ON COLUMN flow_session.reviewed_at IS '复核时间';

CREATE INDEX idx_flow_session_review_state ON flow_session(review_state);
