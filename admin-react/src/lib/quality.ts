import type { QualityState } from '@/lib/api';

export const QUALITY_LABELS: Record<QualityState, string> = {
  PENDING: '未质检',
  PASSED: '通过',
  FAILED: '不通过',
  SKIPPED: '不适用',
};

/** 质检状态对应的徽章样式：PENDING/SKIPPED 都是灰的，不能算不通过 */
export function qualityBadgeVariant(state: QualityState): 'default' | 'destructive' | 'secondary' {
  switch (state) {
    case 'PASSED':
      return 'default';
    case 'FAILED':
      return 'destructive';
    default:
      return 'secondary';
  }
}
