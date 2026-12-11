import { useCallback, useEffect, useState } from 'react';
import { Table, TableBody, TableCell, TableHead, TableHeader, TableRow } from '@/components/ui/table';
import { Switch } from '@/components/ui/switch';
import { Button } from '@/components/ui/button';
import { Badge } from '@/components/ui/badge';
import { api, PluginInfo } from '@/lib/api';

export const PluginMarket = () => {
  const [plugins, setPlugins] = useState<PluginInfo[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [toggling, setToggling] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      setPlugins(await api.plugins.list());
    } catch (e) {
      setError(e instanceof Error ? e.message : '加载插件失败');
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const togglePlugin = async (pluginId: string, enabled: boolean) => {
    setToggling(pluginId);
    setError(null);
    // 先乐观更新，失败再回滚
    setPlugins(current => current.map(p => (p.pluginId === pluginId ? { ...p, enabled } : p)));
    try {
      await api.plugins.setEnabled(pluginId, enabled);
    } catch (e) {
      setPlugins(current => current.map(p => (p.pluginId === pluginId ? { ...p, enabled: !enabled } : p)));
      setError(e instanceof Error ? e.message : '切换插件状态失败');
    } finally {
      setToggling(null);
    }
  };

  return (
    <div>
      <div className="flex items-start justify-between mb-4">
        <div>
          <h1 className="text-2xl font-bold">插件市场</h1>
          <p className="text-gray-600 mt-1">
            数据来自后端已加载的插件（{plugins.length} 个）；启停为运行态开关，重启后复位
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
            <TableHead>插件名称</TableHead>
            <TableHead>插件 ID</TableHead>
            <TableHead>版本</TableHead>
            <TableHead>描述</TableHead>
            <TableHead>状态</TableHead>
          </TableRow>
        </TableHeader>
        <TableBody>
          {loading && (
            <TableRow>
              <TableCell colSpan={5} className="text-center text-gray-500">
                加载中…
              </TableCell>
            </TableRow>
          )}

          {!loading && plugins.length === 0 && (
            <TableRow>
              <TableCell colSpan={5} className="text-center text-gray-500">
                后端尚未加载任何插件
              </TableCell>
            </TableRow>
          )}

          {!loading &&
            plugins.map(plugin => (
              <TableRow key={plugin.pluginId}>
                <TableCell className="font-medium">{plugin.name}</TableCell>
                <TableCell className="font-mono text-xs text-gray-600">{plugin.pluginId}</TableCell>
                <TableCell>v{plugin.version}</TableCell>
                <TableCell className="text-gray-600">{plugin.description}</TableCell>
                <TableCell>
                  <div className="flex items-center gap-2">
                    <Switch
                      checked={plugin.enabled}
                      disabled={toggling === plugin.pluginId}
                      onCheckedChange={(enabled: boolean) => void togglePlugin(plugin.pluginId, enabled)}
                    />
                    <Badge variant={plugin.enabled ? 'default' : 'destructive'}>
                      {plugin.enabled ? '已启用' : '已停用'}
                    </Badge>
                  </div>
                </TableCell>
              </TableRow>
            ))}
        </TableBody>
      </Table>
    </div>
  );
};