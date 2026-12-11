-- V3: 会话业务字段（客户、产品、质检结果）
-- 供管理后台「录制记录」列表展示，避免前端只能显示会话 ID

ALTER TABLE flow_session ADD COLUMN customer_name VARCHAR(64);
ALTER TABLE flow_session ADD COLUMN product_code VARCHAR(32);
ALTER TABLE flow_session ADD COLUMN quality_score INTEGER;
ALTER TABLE flow_session ADD COLUMN quality_passed BOOLEAN;

COMMENT ON COLUMN flow_session.customer_name IS '客户姓名';
COMMENT ON COLUMN flow_session.product_code IS '产品类型：fund|insurance|wealth';
COMMENT ON COLUMN flow_session.quality_score IS '质检得分 0-100';
COMMENT ON COLUMN flow_session.quality_passed IS '质检是否通过';

CREATE INDEX idx_flow_session_customer ON flow_session(customer_name);
CREATE INDEX idx_flow_session_product ON flow_session(product_code);