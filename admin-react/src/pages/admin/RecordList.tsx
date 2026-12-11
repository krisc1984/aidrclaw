import { useCallback, useEffect, useMemo, useState } from 'react';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';
import { Input } from '@/components/ui/input';
import { Select, SelectContent, SelectItem, SelectTrigger } from '@/components/ui/select';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { api, SessionInfo } from '@/lib/api';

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
      const matchStatus =
        statusFilter === 'all' ||
        (statusFilter === 'passed' ? record.qualityPassed === true : record.qualityPassed === false);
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
            {statusFilter === 'all' ? '全部状态' : statusFilter === 'passed' ? '通过' : '不通过'}
          </SelectTrigger>
          <SelectContent>
            <SelectItem value="all">全部状态</SelectItem>
            <SelectItem value="passed">通过</SelectItem>
            <SelectItem value="failed">不通过</SelectItem>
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
            <TableHead>质检分数</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {loading && (
            <TableRow>
              <TableCell colSpan={7} className="text-center text-gray-500">
                加载中…
              </TableCell>
            </TableRow>
          )}

          {!loading && filtered.length === 0 && (
            <TableRow>
              <TableCell colSpan={7} className="text-center text-gray-500">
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
                  {record.qualityScore === undefined || record.qualityScore === null ? (
                    <span className="text-gray-400">未质检</span>
                  ) : (
                    <Badge variant={record.qualityPassed ? 'default' : 'destructive'}>
                      {record.qualityScore}分
                    </Badge>
                  )}
                </TableCell>
              </TableRow>
            ))}
        </TableBody>
      </Table>
    </div>
  );
};