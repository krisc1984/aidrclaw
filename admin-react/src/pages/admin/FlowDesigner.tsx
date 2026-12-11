import { useState, useCallback, useRef, useEffect } from 'react';
import ReactFlow, { 
  Node, 
  Edge, 
  Controls, 
  Background,
  BackgroundVariant,
  addEdge,
  Connection,
  useNodesState,
  useEdgesState,
  useReactFlow,
  ReactFlowProvider,
} from 'reactflow';
import 'reactflow/dist/style.css';

import { IdentityNode, RiskNode, ProductNode, ConfirmationNode } from '@/components/admin/FlowNode';
import { Button } from '@/components/ui/button';
import { Select, SelectContent, SelectItem, SelectTrigger } from '@/components/ui/select';
import { api, FlowSummary } from '@/lib/api';

/** 后端节点类型 -> 画布节点类型，未命中的用默认节点渲染 */
const typeOf = (nodeType: string): string | undefined => {
  switch (nodeType) {
    case 'AI_NODE':
      return 'identity';
    case 'CONDITION_NODE':
      return 'risk';
    case 'HUMAN_NODE':
      return 'confirmation';
    default:
      return undefined;
  }
};

const nodeTypes = {
  identity: IdentityNode,
  risk: RiskNode,
  product: ProductNode,
  confirmation: ConfirmationNode,
};

const initialNodes: Node[] = [
  { id: '1', type: 'identity', position: { x: 250, y: 0 }, data: { label: '身份核验' } },
  { id: '2', type: 'risk', position: { x: 250, y: 150 }, data: { label: '风险揭示' } },
  { id: '3', type: 'product', position: { x: 250, y: 300 }, data: { label: '产品介绍' } },
  { id: '4', type: 'confirmation', position: { x: 250, y: 450 }, data: { label: '确认签字' } },
];

const initialEdges: Edge[] = [
  { id: 'e1-2', source: '1', target: '2' },
  { id: 'e2-3', source: '2', target: '3' },
  { id: 'e3-4', source: '3', target: '4' },
];

// 节点类型选项
const nodeTypeOptions = [
  { type: 'identity', label: '身份核验', icon: '👤', color: 'blue' },
  { type: 'risk', label: '风险揭示', icon: '⚠️', color: 'orange' },
  { type: 'product', label: '产品介绍', icon: '📊', color: 'green' },
  { type: 'confirmation', label: '确认签字', icon: '✅', color: 'purple' },
];

// 工具栏组件
const FlowToolbar = ({ onAddNode, onDeleteSelected, hasSelection }: { 
  onAddNode: (type: string, label: string) => void;
  onDeleteSelected: () => void;
  hasSelection: boolean;
}) => {
  return (
    <div className="bg-white border-b px-6 py-3 flex items-center gap-4">
      <div className="flex items-center gap-2">
        <span className="text-sm font-medium text-gray-700">添加节点:</span>
        {nodeTypeOptions.map(option => (
          <Button
            key={option.type}
            variant="outline"
            size="sm"
            onClick={() => onAddNode(option.type, option.label)}
            className="text-sm"
          >
            <span className="mr-1">{option.icon}</span>
            {option.label}
          </Button>
        ))}
      </div>
      <div className="flex-1" />
      <Button
        variant="destructive"
        size="sm"
        onClick={onDeleteSelected}
        disabled={!hasSelection}
      >
        删除选中节点
      </Button>
    </div>
  );
};

// 内部组件 - 使用 useReactFlow hook
const FlowContent = ({ 
  nodes, 
  setNodes, 
  edges, 
  setEdges,
  selectedNodes,
  setSelectedNodes,
}: {
  nodes: Node[];
  setNodes: (nodes: Node[] | ((nds: Node[]) => Node[])) => void;
  edges: Edge[];
  setEdges: (edges: Edge[] | ((eds: Edge[]) => Edge[])) => void;
  selectedNodes: Set<string>;
  setSelectedNodes: React.Dispatch<React.SetStateAction<Set<string>>>;
}) => {
  const { fitView } = useReactFlow();
  
  const onConnect = useCallback((params: Connection) => setEdges(eds => addEdge(params, eds)), [setEdges]);
  
  const onNodeDragStart = useCallback((event: React.MouseEvent, node: Node) => {
    console.log('Node drag start:', node.id);
  }, []);
  
  const onNodeDragStop = useCallback((event: React.MouseEvent, node: Node) => {
    console.log('Node drag stop:', node.id, 'New position:', node.position);
    setNodes(nds => nds.map(n => n.id === node.id ? node : n));
  }, [setNodes]);
  
  const onNodesChange = useCallback((changes: any[]) => {
    setNodes((nds) =>
      nds.map((node) => {
        const change = changes.find((c) => c.id === node.id);
        if (change?.type === 'position' && change.position) {
          return { ...node, position: change.position };
        }
        return node;
      })
    );
    
    // 单独处理选中状态变化 - 单选模式
    changes.forEach((change) => {
      if (change.type === 'select') {
        setSelectedNodes((prev) => {
          if (change.selected) {
            // 选中新节点 - 清空之前的选择（单选模式）
            return new Set([change.id]);
          } else {
            // 取消选择
            const next = new Set(prev);
            next.delete(change.id);
            return next;
          }
        });
      }
    });
  }, [setNodes]);
  
  const handleReset = useCallback(() => {
    setNodes(initialNodes);
    setEdges(initialEdges);
    setSelectedNodes(new Set());
    setTimeout(() => fitView(), 100);
  }, [setNodes, setEdges, setSelectedNodes, fitView]);
  
  const handleClearCanvas = useCallback(() => {
    setNodes([]);
    setEdges([]);
    setSelectedNodes(new Set());
  }, [setNodes, setEdges, setSelectedNodes]);
  
  const handleAddNode = useCallback((type: string, label: string) => {
    const newNode: Node = {
      id: `node-${Date.now()}`,
      type,
      position: { x: Math.random() * 400 + 100, y: Math.random() * 200 + 100 },
      data: { label },
    };
    setNodes((nds) => [...nds, newNode]);
  }, [setNodes]);
  
  const handleDeleteSelected = useCallback(() => {
    if (selectedNodes.size === 0) return;
    
    // 获取选中的节点 ID（单选模式下只有一个）
    const nodeIdToDelete = Array.from(selectedNodes)[0];
    
    console.log('删除节点:', nodeIdToDelete);
    
    setNodes((nds) => nds.filter((node) => node.id !== nodeIdToDelete));
    setEdges((eds) =>
      eds.filter(
        (edge) => edge.source !== nodeIdToDelete && edge.target !== nodeIdToDelete
      )
    );
    setSelectedNodes(new Set());
  }, [setNodes, setEdges, selectedNodes]);
  
  return (
    <>
      <FlowToolbar 
        onAddNode={handleAddNode}
        onDeleteSelected={handleDeleteSelected}
        hasSelection={selectedNodes.size > 0}
      />
      
      <div className="flex-1 border rounded-lg m-6 overflow-hidden" style={{ height: 'calc(100vh - 280px)' }}>
        <ReactFlow
          nodes={nodes}
          edges={edges}
          nodeTypes={nodeTypes}
          onNodesChange={onNodesChange}
          onNodeDragStart={onNodeDragStart}
          onNodeDragStop={onNodeDragStop}
          onConnect={onConnect}
          onSelectionChange={(selection) => {
            if (selection?.nodes && selection.nodes.length > 0) {
              const nodeId = selection.nodes[0]?.id;
              if (nodeId) {
                setSelectedNodes(new Set([nodeId]));
              }
            } else {
              setSelectedNodes(new Set());
            }
          }}
          fitView
          snapToGrid
          snapGrid={[15, 15]}
          nodesDraggable={true}
          nodesConnectable={true}
          elementsSelectable={true}
          selectNodesOnDrag={true}
          deleteKeyCode={['Backspace', 'Delete']}
        >
          <Controls />
          <Background variant={BackgroundVariant.Dots} gap={12} size={1} />
        </ReactFlow>
      </div>
      
      <div className="px-6 py-3 bg-white border-t flex items-center gap-4">
        <Button variant="outline" size="sm" onClick={handleReset}>
          重置为默认流程
        </Button>
        <Button variant="outline" size="sm" onClick={handleClearCanvas}>
          清空画布
        </Button>
        <span className="text-sm text-gray-500">
          已选择 {selectedNodes.size} 个节点 · 共 {nodes.length} 个节点 · {edges.length} 条连接
        </span>
      </div>
    </>
  );
};

// 主组件 - 使用 ReactFlowProvider 包裹
export const FlowDesigner = () => {
  const [nodes, setNodes] = useNodesState(initialNodes);
  const [edges, setEdges] = useEdgesState(initialEdges);
  const [selectedNodes, setSelectedNodes] = useState<Set<string>>(new Set());

  const [flows, setFlows] = useState<FlowSummary[]>([]);
  const [selectedProcessId, setSelectedProcessId] = useState('');
  const [loadError, setLoadError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  useEffect(() => {
    api.flows
      .list()
      .then(list => {
        setFlows(list);
        if (list.length > 0) {
          setSelectedProcessId(list[0].processId);
        }
      })
      .catch(e => setLoadError(e instanceof Error ? e.message : '加载流程定义失败'));
  }, []);

  // 选中流程后把后端真实节点渲染到画布
  useEffect(() => {
    if (!selectedProcessId) {
      return;
    }
    setLoading(true);
    setLoadError(null);
    api.flows
      .detail(selectedProcessId)
      .then(detail => {
        const mapped: Node[] = detail.nodes.map((node, index) => ({
          id: node.nodeId,
          type: typeOf(node.nodeType),
          position: { x: 250, y: index * 150 },
          data: { label: node.name },
        }));
        const links: Edge[] = mapped.slice(0, -1).map((node, index) => ({
          id: `e-${node.id}-${mapped[index + 1].id}`,
          source: node.id,
          target: mapped[index + 1].id,
        }));
        setNodes(mapped);
        setEdges(links);
        setSelectedNodes(new Set());
      })
      .catch(e => setLoadError(e instanceof Error ? e.message : '加载流程节点失败'))
      .finally(() => setLoading(false));
  }, [selectedProcessId, setNodes, setEdges]);

  return (
    <div className="flex flex-col h-screen">
      <div className="mb-4 px-6 py-4 bg-white border-b">
        <h1 className="text-2xl font-bold mb-2">流程设计器</h1>
        <p className="text-gray-600 mb-3">
          节点来自后端 classpath:processes 的流程定义；画布可继续拖拽编辑，但尚未回写保存
        </p>
        <div className="flex items-center gap-3">
          <span className="text-sm text-gray-700">流程定义:</span>
          <Select value={selectedProcessId} onValueChange={setSelectedProcessId}>
            <SelectTrigger className="w-[320px]">
              {flows.find(f => f.processId === selectedProcessId)?.name ?? (loading ? '加载中…' : '暂无流程')}
            </SelectTrigger>
            <SelectContent>
              {flows.map(flow => (
                <SelectItem key={flow.processId} value={flow.processId}>
                  {flow.name}（{flow.nodeCount} 个节点）
                </SelectItem>
              ))}
            </SelectContent>
          </Select>
          {loadError && <span className="text-sm text-red-600">{loadError}</span>}
        </div>
      </div>

      <ReactFlowProvider>
        <FlowContent
          nodes={nodes}
          setNodes={setNodes}
          edges={edges}
          setEdges={setEdges}
          selectedNodes={selectedNodes}
          setSelectedNodes={setSelectedNodes}
        />
      </ReactFlowProvider>
    </div>
  );
};
