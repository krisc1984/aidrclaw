import { useCallback, useEffect, useMemo, useState } from 'react';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';
import { Button } from '@/components/ui/button';
import { DialogContent, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { Textarea } from '@/components/ui/textarea';
import { Badge } from '@/components/ui/badge';
import { QUALITY_LABELS, qualityBadgeVariant } from '@/lib/quality';
import { api, SessionInfo, ViolationInfo } from '@/lib/api';

const STATE_LABELS: Record<string, string> = {
  IDLE: '待开始',
  INITIALIZING: '初始化',
  RECORDING: '录制中',
  INSPECTING: '质检中',
  COMPLETED: '已完成',
  ERROR: '异常',
};

/** 复核结论已落库（review_state / review_comment / reviewer / reviewed_at） */
type ReviewDecision = 'approve' | 'reject';

const REVIEW_LABELS: Record<string, string> = {
  PENDING: '待复核',
  APPROVED: '复核通过',
  REJECTED: '复核驳回',
};

export const QualityReview = () => {
  const [sessions, setSessions] = useState<SessionInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [detail, setDetail] = useState<SessionInfo | null>(null);
  const [detailLoading, setDetailLoading] = useState(false);
  const [reviewComment, setReviewComment] = useState('');
  const [reviewer, setReviewer] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [inspecting, setInspecting] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setSessions(await api.sessions.list());
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载质检结果失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const counts = useMemo(() => {
    const total = sessions.length;
    const pending = sessions.filter(s => (s.qualityState ?? 'PENDING') === 'PENDING').length;
    const skipped = sessions.filter(s => s.qualityState === 'SKIPPED').length;
    const passed = sessions.filter(s => s.qualityState === 'PASSED').length;
    const failed = sessions.filter(s => s.qualityState === 'FAILED').length;
    const judged = passed + failed;
    const reviewed = sessions.filter(s => (s.reviewState ?? 'PENDING') !== 'PENDING').length;
    return {
      total,
      pending,
      skipped,
      passed,
      failed,
      judged,
      reviewed,
      passRate: judged > 0 ? Math.round((passed / judged) * 100) : null,
    };
  }, [sessions]);

  const openReview = async (session: SessionInfo) => {
    setReviewComment(session.reviewComment ?? '');
    setReviewer(session.reviewer ?? '');
    setDetailLoading(true);
    setDetail(session);
    try {
      setDetail(await api.sessions.get(session.sessionId));
    } catch {
      // 详情拿不到就退回列表里的数据
    } finally {
      setDetailLoading(false);
    }
  };

  const handleInspect = async (sessionId: string) => {
    setInspecting(sessionId);
    setError(null);
    try {
      await api.sessions.inspect(sessionId);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : '质检失败');
    } finally {
      setInspecting(null);
    }
  };

  const decide = async (sessionId: string, decision: ReviewDecision) => {
    setSubmitting(true);
    setError(null);
    try {
      await api.sessions.review(sessionId, decision, reviewComment || undefined, reviewer || undefined);
      setDetail(null);
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : '提交复核结论失败');
    } finally {
      setSubmitting(false);
    }
  };

  const describeViolation = (violation: ViolationInfo) =>
    violation.word ?? violation.content ?? violation.description ?? JSON.stringify(violation);

  return (
    <div>
      <div className="flex items-start justify-between mb-4">
        <div>
          <h1 className="text-2xl font-bold">质检复核</h1>
          <p className="text-gray-600 mt-1">
            通过 {counts.passed} · 不通过 {counts.failed} · 未质检 {counts.pending} · 不适用{' '}
            {counts.skipped} · 已复核 {counts.reviewed}
            {counts.passRate !== null && ` · 通过率 ${counts.passRate}%（不含不适用）`}
          </p>
        </div>
        <Button variant="outline" size="sm" onClick={() => void load()} disabled={loading}>
          刷新
        </Button>
      </div>

      {error && (
        <div className="mb-4 rounded-md border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700">
          {error}
        </div>
      )}

      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>会话 ID</TableHead>
            <TableHead>客户名称</TableHead>
            <TableHead>流程状态</TableHead>
            <TableHead>质检分数</TableHead>
            <TableHead>结果</TableHead>
            <TableHead>违规数</TableHead>
            <TableHead>质检原因</TableHead>
            <TableHead>复核状态</TableHead>
            <TableHead>操作</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {loading && (
            <TableRow>
              <TableCell colSpan={9} className="text-center text-gray-500">
                加载中…
              </TableCell>
            </TableRow>
          )}

          {!loading && sessions.length === 0 && (
            <TableRow>
              <TableCell colSpan={9} className="text-center text-gray-500">
                还没有会话，先去录制记录页创建并质检
              </TableCell>
            </TableRow>
          )}

          {!loading &&
            sessions.map(session => {
              const state = session.qualityState ?? 'PENDING';
              const review = session.reviewState ?? 'PENDING';
              return (
                <TableRow key={session.sessionId}>
                  <TableCell className="font-mono text-sm">{session.sessionId}</TableCell>
                  <TableCell>{session.customerName ?? '—'}</TableCell>
                  <TableCell>
                    <Badge variant={session.state === 'ERROR' ? 'destructive' : 'default'}>
                      {STATE_LABELS[session.state] ?? session.state}
                    </Badge>
                  </TableCell>
                  <TableCell>
                    {state === 'PASSED' || state === 'FAILED' ? session.qualityScore : '—'}
                  </TableCell>
                  <TableCell>
                    {state === 'PENDING' ? (
                      <span className="text-gray-400">未质检</span>
                    ) : (
                      <Badge variant={qualityBadgeVariant(state)}>{QUALITY_LABELS[state]}</Badge>
                    )}
                  </TableCell>
                  <TableCell>{session.violationCount ?? 0}</TableCell>
                  <TableCell className="max-w-[220px] truncate" title={session.qualityReason ?? ''}>
                    {session.qualityReason ?? '—'}
                  </TableCell>
                  <TableCell>
                    <div className="flex flex-col gap-1">
                      <Badge
                        variant={
                          review === 'APPROVED'
                            ? 'default'
                            : review === 'REJECTED'
                              ? 'destructive'
                              : 'secondary'
                        }
                      >
                        {REVIEW_LABELS[review] ?? review}
                      </Badge>
                      {session.reviewer && (
                        <span className="text-xs text-gray-500" title={session.reviewComment ?? ''}>
                          {session.reviewer}
                        </span>
                      )}
                    </div>
                  </TableCell>
                  <TableCell>
                    <div className="flex gap-2">
                      {(state === 'PASSED' || state === 'FAILED') && (
                        <Button variant="outline" size="sm" onClick={() => void openReview(session)}>
                          复核
                        </Button>
                      )}
                      <Button
                        variant="outline"
                        size="sm"
                        disabled={inspecting === session.sessionId}
                        onClick={() => void handleInspect(session.sessionId)}
                      >
                        {inspecting === session.sessionId ? '质检中…' : '重新质检'}
                      </Button>
                    </div>
                  </TableCell>
                </TableRow>
              );
            })}
        </TableBody>
      </Table>

      {detail && (
        <DialogContent className="max-w-2xl" onClose={() => setDetail(null)}>
          <DialogHeader>
            <DialogTitle>质检复核 - {detail.sessionId}</DialogTitle>
          </DialogHeader>
            <div className="space-y-4">
              <div className="space-y-1 text-sm">
                <div>
                  <span className="font-bold">质检分数：</span>
                  {detail.qualityScore ?? '—'}
                </div>
                <div>
                  <span className="font-bold">结果：</span>
                  {detail.qualityPassed ? '通过' : '不通过'}
                </div>
                <div>
                  <span className="font-bold">原因：</span>
                  {detail.qualityReason ?? '—'}
                </div>
                <div>
                  <span className="font-bold">复核：</span>
                  {REVIEW_LABELS[detail.reviewState ?? 'PENDING'] ?? '待复核'}
                  {detail.reviewer ? ` · ${detail.reviewer}` : ''}
                  {detail.reviewedAt ? ` · ${new Date(detail.reviewedAt).toLocaleString()}` : ''}
                </div>
                {detail.reviewComment && (
                  <div>
                    <span className="font-bold">复核意见：</span>
                    {detail.reviewComment}
                  </div>
                )}
              </div>

              <div className="space-y-1 text-sm">
                <div className="font-bold">违规明细</div>
                {detailLoading ? (
                  <div className="text-gray-500">加载中…</div>
                ) : detail.qualityReport?.violations?.length ? (
                  <ul className="list-disc pl-5">
                    {detail.qualityReport.violations.map((v, index) => (
                      <li key={index}>{describeViolation(v)}</li>
                    ))}
                  </ul>
                ) : (
                  <div className="text-gray-500">无违规记录</div>
                )}
              </div>

              <div className="space-y-2">
                <label className="text-sm font-medium">复核意见</label>
                <Textarea
                  placeholder="请输入复核意见"
                  value={reviewComment}
                  onChange={e => setReviewComment(e.target.value)}
                  rows={3}
                />
                <label className="text-sm font-medium">复核人</label>
                <input
                  className="w-full rounded-md border px-3 py-2 text-sm"
                  placeholder="请输入复核人姓名"
                  value={reviewer}
                  onChange={e => setReviewer(e.target.value)}
                />
              </div>

              <div className="flex items-center gap-2">
                <Button disabled={submitting} onClick={() => void decide(detail.sessionId, 'approve')}>
                  {submitting ? '提交中…' : '通过'}
                </Button>
                <Button
                  variant="destructive"
                  disabled={submitting}
                  onClick={() => void decide(detail.sessionId, 'reject')}
                >
                  拒绝
                </Button>
                <span className="text-xs text-gray-500">复核结论、意见与复核人将写入会话记录</span>
              </div>
            </div>
          </DialogContent>
      )}
    </div>
  );
};
