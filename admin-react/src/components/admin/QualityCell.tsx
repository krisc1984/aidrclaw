import { Badge } from '@/components/ui/badge';
import type { SessionInfo } from '@/lib/api';
import { QUALITY_LABELS, qualityBadgeVariant } from '@/lib/quality';

/**
 * 质检结果单元格。
 *
 * PENDING 显示灰字，SKIPPED 用灰色徽章标"不适用"，都不计入通过率；
 * 只有 PASSED / FAILED 才带分数。
 */
export const QualityCell = ({ session }: { session: SessionInfo }) => {
  const state = session.qualityState ?? 'PENDING';
  if (state === 'PENDING') {
    return <span className="text-gray-400">{QUALITY_LABELS.PENDING}</span>;
  }
  if (state === 'SKIPPED') {
    return <Badge variant="secondary" title={session.qualityReason ?? ''}>{QUALITY_LABELS.SKIPPED}</Badge>;
  }
  return (
    <Badge variant={qualityBadgeVariant(state)}>
      {session.qualityScore ?? 0}分
    </Badge>
  );
};
