import { useCallback, useEffect, useMemo, useState } from 'react';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';
import { Input } from '@/components/ui/input';
import { Select, SelectContent, SelectItem, SelectTrigger } from '@/components/ui/select';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { DialogContent, DialogHeader, DialogTitle } from '@/components/ui/dialog';
import { QualityCell } from '@/components/admin/QualityCell';
import { QUALITY_LABELS } from '@/lib/quality';
import { api, QualityState, SessionInfo } from '@/lib/api';

const PRODUCT_LABELS: Record<string, string> = {
  fund: '基金',
  insurance: '保险',
  wealth: '理财',
};

const STATE_LABELS: Record<string, string> = {
  IDLE: '待开始',
  INITIALIZING: '初始化',
  RECORDING: '录制中',
  INSPECTING: '质检中',
  COMPLETED: '已完成',
  ERROR: '异常',
};

export const RecordList = () => {
  const [records, setRecords] = useState<SessionInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [searchTerm, setSearchTerm] = useState('');
  const [productFilter, setProductFilter] = useState('all');
  const [statusFilter, setStatusFilter] = useState('all');
  const [playing, setPlaying] = useState<SessionInfo | null>(null);
  const [inspecting, setInspecting] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setRecords(await api.sessions.list());
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载录制记录失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const filtered = useMemo(() => {
    const keyword = searchTerm.trim().toLowerCase();
    return records.filter(record => {
      const matchKeyword =
        !keyword ||
        record.sessionId.toLowerCase().includes(keyword) ||
        (record.customerName ?? '').toLowerCase().includes(keyword);
      const matchProduct = productFilter === 'all' || record.productCode === productFilter;
      const qualityState = record.qualityState ?? 'PENDING';
      const matchStatus = statusFilter === 'all' || qualityState === statusFilter;
      return matchKeyword && matchProduct && matchStatus;
    });
  }, [records, searchTerm, productFilter, statusFilter]);

  const formatDuration = (seconds?: number) => {
    if (seconds === undefined || seconds === null) {
      return '—';
    }
    const mins = Math.floor(seconds / 60);
    const secs = seconds % 60;
    return `${mins}:${secs.toString().padStart(2, '0')}`;
  };

  const formatTime = (value?: string) => {
    if (!value) {
      return '—';
    }
    return value.replace('T', ' ').slice(0, 19);
  };

  const formatSize = (bytes?: number) => {
    if (bytes === undefined || bytes === null) {
      return '—';
    }
    if (bytes < 1024) {
      return `${bytes} B`;
    }
    if (bytes < 1024 * 1024) {
      return `${(bytes / 1024).toFixed(1)} KB`;
    }
    return `${(bytes / 1024 / 1024).toFixed(1)} MB`;
  };

  const handleInspect = async (sessionId: string) => {
    setInspecting(sessionId);
    setNotice(null);
    setError(null);
    try {
      const result = await api.sessions.inspect(sessionId);
      if (result.qualityState === 'SKIPPED') {
        setNotice(`会话 ${sessionId} 不适用质检：${result.reason ?? '缺少对话/录制'}（不计入通过率）`);
      } else {
        setNotice(
          `会话 ${sessionId} 质检完成：${result.score ?? 0} 分，${result.passed ? '通过' : '不通过'}` +
            (result.reason ? `（${result.reason}）` : ''),
        );
      }
      await load();
    } catch (e) {
      setError(e instanceof Error ? e.message : '质检失败');
    } finally {
      setInspecting(null);
    }
  };

  return (
    <div>
      <div className="flex items-start justify-between mb-4">
        <div>
          <h1 className="text-2xl font-bold">录制记录</h1>
          <p className="text-gray-600 mt-1">数据来自 flow_session 表（{records.length} 条）</p>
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

      {notice && (
        <div className="mb-4 rounded-md border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-700">
          {notice}
        </div>
      )}

      <div className="flex gap-4 mb-4">
        <Input
          placeholder="搜索客户名称或会话 ID"
          value={searchTerm}
          onChange={e => setSearchTerm(e.target.value)}
          className="max-w-sm"
        />
        <Select value={productFilter} onValueChange={setProductFilter}>
          <SelectTrigger className="w-[180px]">
            {productFilter === 'all' ? '全部产品' : PRODUCT_LABELS[productFilter] ?? productFilter}
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">全部产品</SelectItem>
            <SelectItem value="fund">基金</SelectItem>
            <SelectItem value="insurance">保险</SelectItem>
            <SelectItem value="wealth">理财</SelectItem>
          </SelectContent>
        </Select>
        <Select value={statusFilter} onValueChange={setStatusFilter}>
          <SelectTrigger className="w-[180px]">
            {statusFilter === 'all'
              ? '全部质检状态'
              : QUALITY_LABELS[statusFilter as QualityState] ?? statusFilter}
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">全部质检状态</SelectItem>
            <SelectItem value="PASSED">通过</SelectItem>
            <SelectItem value="FAILED">不通过</SelectItem>
            <SelectItem value="PENDING">未质检</SelectItem>
            <SelectItem value="SKIPPED">不适用</SelectItem>
          </SelectContent>
        </Select>
      </div>

      <Table>
        <TableHeader>
          <TableRow>
            <TableHead>会话 ID</TableHead>
            <TableHead>客户名称</TableHead>
            <TableHead>产品</TableHead>
            <TableHead>开始时间</TableHead>
            <TableHead>时长</TableHead>
            <TableHead>流程状态</TableHead>
            <TableHead>录制文件</TableHead>
            <TableHead>质检分数</TableHead>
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

          {!loading && filtered.length === 0 && (
            <TableRow>
              <TableCell colSpan={9} className="text-center text-gray-500">
                {records.length === 0 ? '暂无录制记录，先创建一条会话试试' : '没有匹配的记录'}
              </TableCell>
            </TableRow>
          )}

          {!loading &&
            filtered.map(record => (
              <TableRow key={record.sessionId}>
                <TableCell className="font-mono text-sm">{record.sessionId}</TableCell>
                <TableCell>{record.customerName ?? '—'}</TableCell>
                <TableCell>
                  {record.productCode ? PRODUCT_LABELS[record.productCode] ?? record.productCode : '—'}
                </TableCell>
                <TableCell>{formatTime(record.startTime)}</TableCell>
                <TableCell>{formatDuration(record.durationSeconds)}</TableCell>
                <TableCell>
                  <Badge variant={record.state === 'ERROR' ? 'destructive' : 'default'}>
                    {STATE_LABELS[record.state] ?? record.state}
                  </Badge>
                </TableCell>
                <TableCell>
                  {record.hasRecording ? (
                    <span className="text-sm">{formatSize(record.recordingSize)}</span>
                  ) : (
                    <span className="text-gray-400">无</span>
                  )}
                </TableCell>
                <TableCell>
                  <QualityCell session={record} />
                </TableCell>
                <TableCell>
                  <div className="flex gap-2">
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={!record.hasRecording}
                      onClick={() => setPlaying(record)}
                    >
                      回放
                    </Button>
                    <Button
                      variant="outline"
                      size="sm"
                      disabled={inspecting === record.sessionId}
                      onClick={() => void handleInspect(record.sessionId)}
                    >
                      {inspecting === record.sessionId ? '质检中…' : '质检'}
                    </Button>
                  </div>
                </TableCell>
              </TableRow>
            ))}
        </TableBody>
      </Table>

      {playing && (
        <DialogContent className="max-w-3xl" onClose={() => setPlaying(null)}>
          <DialogHeader>
            <DialogTitle>录制回放 - {playing.sessionId}</DialogTitle>
          </DialogHeader>
          <video
            key={playing.sessionId}
            className="w-full rounded-md bg-black"
            controls
            autoPlay
            src={api.sessions.recordingUrl(playing.sessionId)}
          />
          <div className="text-sm text-gray-600">
            客户：{playing.customerName ?? '—'}　文件大小：{formatSize(playing.recordingSize)}
          </div>
        </DialogContent>
      )}
    </div>
  );
};