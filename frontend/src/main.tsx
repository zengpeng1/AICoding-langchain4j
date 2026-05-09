import React, {useEffect, useMemo, useRef, useState} from "react";
import {createRoot} from "react-dom/client";
import {
  ArrowUp,
  Bot,
  Boxes,
  BrainCircuit,
  CheckCircle2,
  ChevronDown,
  Clock3,
  Database,
  FilePlus2,
  Gauge,
  History,
  Layers3,
  MessageSquarePlus,
  PanelRight,
  Paperclip,
  Play,
  RefreshCw,
  Search,
  Settings,
  SlidersHorizontal,
  Sparkles,
  TerminalSquare,
  Trash2,
  UserRound,
  Workflow,
  Zap
} from "lucide-react";
import "./styles.css";

type NavId = "chat" | "search" | "knowledge" | "automation" | "settings";

type KnowledgeDocument = {
  id: string;
  title: string;
  content: string;
  createdAt: string;
};

type RetrievedSource = {
  documentId: string;
  title: string;
  excerpt: string;
  score: number;
};

type Message = {
  role: "user" | "assistant";
  content: string;
};

type ChatModel = {
  id: string;
  label: string;
  description: string;
};

type WorkspaceSettings = {
  modelId: string;
  ragMode: string;
  retrievalLimit: number;
  temperature: number;
  streamingEnabled: boolean;
};

type WorkspaceStatus = {
  documentCount: number;
  conversationCount: number;
  modelId: string;
  ragMode: string;
  lastDocumentAt: string | null;
  status: string;
};

type PromptTemplate = {
  id: string;
  name: string;
  description: string;
  instruction: string;
};

type AutomationTask = {
  id: string;
  name: string;
  type: string;
  enabled: boolean;
  updatedAt: string;
};

type ConversationSummary = {
  conversationId: string;
  title: string;
  messageCount: number;
  updatedAt: string;
};

type ConversationMessage = Message;

const fallbackModels: ChatModel[] = [
  {id: "glm-4-flash", label: "GLM-4 Flash", description: "智谱轻量高速模型"},
  {id: "glm-4-air", label: "GLM-4 Air", description: "适合快速问答"},
  {id: "local", label: "本地兜底", description: "不调用外部模型，只基于本地检索回答"}
];

const fallbackSettings: WorkspaceSettings = {
  modelId: "glm-4-flash",
  ragMode: "auto",
  retrievalLimit: 4,
  temperature: 1,
  streamingEnabled: true
};

const ragModes = [
  {id: "auto", label: "RAG 自动", desc: "有命中资料时引用"},
  {id: "forced", label: "强制引用", desc: "扩大检索范围，优先资料"},
  {id: "chat", label: "普通聊天", desc: "不检索知识库"}
];

async function requestJson<T>(url: string, options: RequestInit = {}): Promise<T> {
  const headers = options.body instanceof FormData ? undefined : {"Content-Type": "application/json"};
  const response = await fetch(url, {...options, headers: {...headers, ...options.headers}});
  if (!response.ok) {
    const error = await response.json().catch(() => ({message: `请求失败：${response.status}`}));
    throw new Error(error.message ?? `请求失败：${response.status}`);
  }
  if (response.status === 204) {
    return undefined as T;
  }
  return response.json() as Promise<T>;
}

function App() {
  const [activeNav, setActiveNav] = useState<NavId>("chat");
  const [models, setModels] = useState<ChatModel[]>(fallbackModels);
  const [settings, setSettings] = useState<WorkspaceSettings>(fallbackSettings);
  const [status, setStatus] = useState<WorkspaceStatus | null>(null);
  const [prompts, setPrompts] = useState<PromptTemplate[]>([]);
  const [activePromptId, setActivePromptId] = useState<string | null>(null);
  const [automations, setAutomations] = useState<AutomationTask[]>([]);
  const [conversations, setConversations] = useState<ConversationSummary[]>([]);
  const [documents, setDocuments] = useState<KnowledgeDocument[]>([]);
  const [sources, setSources] = useState<RetrievedSource[]>([]);
  const [searchQuery, setSearchQuery] = useState("");
  const [searchResults, setSearchResults] = useState<RetrievedSource[]>([]);
  const [selectedDocument, setSelectedDocument] = useState<KnowledgeDocument | null>(null);
  const [messages, setMessages] = useState<Message[]>([
    {role: "assistant", content: "你好，我可以直接聊天，也可以在你添加资料后进行 RAG 引用回答。左侧功能现在会连接真实后端接口。"}
  ]);
  const [input, setInput] = useState("");
  const [title, setTitle] = useState("");
  const [content, setContent] = useState("");
  const [automationName, setAutomationName] = useState("");
  const [notice, setNotice] = useState("工作区已就绪");
  const [loading, setLoading] = useState(false);
  const [saving, setSaving] = useState(false);
  const [conversationId, setConversationId] = useState<string>(() => crypto.randomUUID());

  const scrollRef = useRef<HTMLDivElement>(null);
  const composerRef = useRef<HTMLTextAreaElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const selectedModel = useMemo(
    () => models.find(model => model.id === settings.modelId) ?? models[0] ?? fallbackModels[0],
    [models, settings.modelId]
  );

  const selectedRagMode = useMemo(
    () => ragModes.find(mode => mode.id === settings.ragMode) ?? ragModes[0],
    [settings.ragMode]
  );

  const activePrompt = useMemo(
    () => prompts.find(prompt => prompt.id === activePromptId) ?? null,
    [prompts, activePromptId]
  );

  const averageScore = useMemo(() => {
    if (!sources.length) {
      return 0;
    }
    return Math.round((sources.reduce((sum, source) => sum + source.score, 0) / sources.length) * 100);
  }, [sources]);

  useEffect(() => {
    void refreshWorkspace();
  }, []);

  useEffect(() => {
    scrollRef.current?.scrollTo({top: scrollRef.current.scrollHeight, behavior: "smooth"});
  }, [messages]);

  useEffect(() => {
    if (!notice) {
      return;
    }
    const timer = window.setTimeout(() => setNotice(""), 2600);
    return () => window.clearTimeout(timer);
  }, [notice]);

  async function refreshWorkspace() {
    await Promise.all([
      loadModels(),
      loadSettings(),
      loadStatus(),
      loadPrompts(),
      loadDocuments(),
      loadAutomations(),
      loadConversations()
    ]);
    setNotice("工作区状态已刷新");
  }

  async function loadModels() {
    try {
      const data = await requestJson<ChatModel[]>("/api/chat/models");
      setModels(data.length ? data : fallbackModels);
    } catch {
      setModels(fallbackModels);
    }
  }

  async function loadSettings() {
    try {
      setSettings(await requestJson<WorkspaceSettings>("/api/settings"));
    } catch {
      setSettings(fallbackSettings);
    }
  }

  async function loadStatus() {
    try {
      setStatus(await requestJson<WorkspaceStatus>("/api/workspace/status"));
    } catch {
      setStatus(null);
    }
  }

  async function loadPrompts() {
    const data = await requestJson<PromptTemplate[]>("/api/prompts").catch(() => []);
    setPrompts(data);
    if (activePromptId && !data.some(prompt => prompt.id === activePromptId)) {
      setActivePromptId(null);
    }
  }

  async function loadDocuments() {
    const data = await requestJson<KnowledgeDocument[]>("/api/knowledge").catch(() => []);
    setDocuments(data);
    setSelectedDocument(previous => previous ?? data[0] ?? null);
  }

  async function loadAutomations() {
    setAutomations(await requestJson<AutomationTask[]>("/api/automations").catch(() => []));
  }

  async function loadConversations() {
    setConversations(await requestJson<ConversationSummary[]>("/api/conversations").catch(() => []));
  }

  async function openConversation(conversation: ConversationSummary) {
    try {
      const history = await requestJson<ConversationMessage[]>(`/api/conversations/${conversation.conversationId}`);
      setConversationId(conversation.conversationId);
      setMessages(history.length ? history : [{role: "assistant", content: "这个会话暂无可展示消息。"}]);
      setSources([]);
      setActiveNav("chat");
      setNotice(`已切换到会话 ${conversation.title}`);
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "加载会话失败");
    }
  }

  async function updateSettings(next: WorkspaceSettings) {
    const saved = await requestJson<WorkspaceSettings>("/api/settings", {
      method: "PUT",
      body: JSON.stringify(next)
    });
    setSettings(saved);
    await loadStatus();
    setNotice("设置已保存");
  }

  async function addDocument(event: React.FormEvent) {
    event.preventDefault();
    if (!content.trim()) {
      setNotice("资料内容不能为空");
      return;
    }
    setSaving(true);
    try {
      const doc = await requestJson<KnowledgeDocument>("/api/knowledge", {
        method: "POST",
        body: JSON.stringify({title, content})
      });
      setTitle("");
      setContent("");
      setSelectedDocument(doc);
      await Promise.all([loadDocuments(), loadStatus()]);
      setNotice("资料已添加到知识库");
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "添加资料失败");
    } finally {
      setSaving(false);
    }
  }

  async function uploadKnowledgeFile(file: File) {
    setSaving(true);
    const formData = new FormData();
    formData.append("file", file);
    try {
      const doc = await requestJson<KnowledgeDocument>("/api/knowledge/upload", {method: "POST", body: formData});
      setSelectedDocument(doc);
      await Promise.all([loadDocuments(), loadStatus()]);
      setNotice(`已上传 ${file.name}`);
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "上传失败");
    } finally {
      setSaving(false);
      if (fileInputRef.current) {
        fileInputRef.current.value = "";
      }
    }
  }

  async function deleteDocument(id: string) {
    await requestJson<void>(`/api/knowledge/${id}`, {method: "DELETE"});
    setSelectedDocument(null);
    await Promise.all([loadDocuments(), loadStatus()]);
    setNotice("资料已删除");
  }

  async function runSearch(query = searchQuery) {
    const keyword = query.trim();
    if (!keyword) {
      setSearchResults([]);
      setNotice("请输入搜索关键词");
      return;
    }
    const results = await requestJson<RetrievedSource[]>(`/api/knowledge/search?q=${encodeURIComponent(keyword)}&limit=${settings.retrievalLimit}`);
    setSearchResults(results);
    setNotice(`检索到 ${results.length} 条片段`);
  }

  async function sendMessage(customMessage?: string) {
    const message = (customMessage ?? input).trim();
    if (!message || loading) {
      return;
    }

    setInput("");
    setLoading(true);
    setSources([]);
    setMessages(previous => [...previous, {role: "user", content: message}, {role: "assistant", content: ""}]);

    const payload = {
      message,
      conversationId,
      modelId: settings.modelId,
      ragMode: settings.ragMode,
      promptTemplateId: activePromptId ?? undefined,
      retrievalLimit: settings.retrievalLimit
    };

    try {
      if (!settings.streamingEnabled) {
        const response = await requestJson<{answer: string; sources: RetrievedSource[]}>("/api/chat", {
          method: "POST",
          body: JSON.stringify(payload)
        });
        appendToLastAssistant(response.answer);
        setSources(response.sources);
        return;
      }

      const response = await fetch("/api/chat/stream", {
        method: "POST",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify(payload)
      });
      if (!response.ok || !response.body) {
        throw new Error(`流式请求失败：${response.status}`);
      }
      await readEventStream(response.body);
    } catch (error) {
      appendToLastAssistant(error instanceof Error ? error.message : "发送失败");
    } finally {
      setLoading(false);
      await Promise.all([loadStatus(), loadConversations()]);
    }
  }

  async function readEventStream(body: ReadableStream<Uint8Array>) {
    const reader = body.getReader();
    const decoder = new TextDecoder("utf-8");
    let buffer = "";

    while (true) {
      const {done, value} = await reader.read();
      if (done) {
        break;
      }
      buffer += decoder.decode(value, {stream: true});
      const events = buffer.split("\n\n");
      buffer = events.pop() ?? "";
      events.forEach(handleSseEvent);
    }
  }

  function handleSseEvent(raw: string) {
    const lines = raw.split("\n");
    const event = lines.find(line => line.startsWith("event:"))?.slice(6).trim();
    const data = lines.filter(line => line.startsWith("data:")).map(line => line.slice(5)).join("\n");
    if (event === "token") {
      appendToLastAssistant(data);
    }
    if (event === "sources" && data) {
      setSources(JSON.parse(data) as RetrievedSource[]);
    }
    if (event === "error") {
      appendToLastAssistant(data || "流式响应失败");
    }
  }

  function appendToLastAssistant(token: string) {
    setMessages(previous => {
      const next = [...previous];
      const last = next[next.length - 1];
      next[next.length - 1] = {...last, content: `${last.content}${token}`};
      return next;
    });
  }

  function startNewChat() {
    setActiveNav("chat");
    setConversationId(crypto.randomUUID());
    setMessages([{role: "assistant", content: "新的对话已开始。选择模型和 RAG 模式后，直接输入问题即可。"}]);
    setSources([]);
    setInput("");
    setNotice("已开启新对话");
  }

  async function createAutomation(event: React.FormEvent) {
    event.preventDefault();
    const task = await requestJson<AutomationTask>("/api/automations", {
      method: "POST",
      body: JSON.stringify({name: automationName || "资料检查", type: "knowledge-refresh", enabled: true})
    });
    setAutomationName("");
    setAutomations(previous => [task, ...previous]);
    setNotice("自动化任务已创建");
  }

  async function toggleAutomation(task: AutomationTask) {
    const updated = await requestJson<AutomationTask>(`/api/automations/${task.id}`, {
      method: "PATCH",
      body: JSON.stringify({enabled: !task.enabled})
    });
    setAutomations(previous => previous.map(item => item.id === updated.id ? updated : item));
  }

  async function deleteAutomation(id: string) {
    await requestJson<void>(`/api/automations/${id}`, {method: "DELETE"});
    setAutomations(previous => previous.filter(item => item.id !== id));
    setNotice("自动化任务已删除");
  }

  async function deleteConversation(id: string) {
    await requestJson<void>(`/api/conversations/${id}`, {method: "DELETE"});
    await loadConversations();
    setNotice("会话记录已清理");
  }

  function handleComposerKeyDown(event: React.KeyboardEvent<HTMLTextAreaElement>) {
    if (event.key === "Enter" && !event.shiftKey) {
      event.preventDefault();
      void sendMessage();
    }
  }

  return (
    <main className="workspace-shell">
      <aside className="nav-rail" aria-label="工作区导航">
        <div className="brand-block">
          <div className="brand-mark"><Sparkles size={18} /></div>
          <div>
            <strong>RAG AI</strong>
            <span>{selectedModel.label}</span>
          </div>
        </div>

        <nav className="primary-actions" aria-label="主要操作">
          <button className={`nav-action ${activeNav === "chat" ? "active" : ""}`} onClick={startNewChat} type="button"><MessageSquarePlus size={17} /> 新对话</button>
          <button className={`nav-action ${activeNav === "search" ? "active" : ""}`} onClick={() => setActiveNav("search")} type="button"><Search size={17} /> 搜索</button>
          <button className={`nav-action ${activeNav === "knowledge" ? "active" : ""}`} onClick={() => setActiveNav("knowledge")} type="button"><Boxes size={17} /> 知识库</button>
          <button className={`nav-action ${activeNav === "automation" ? "active" : ""}`} onClick={() => setActiveNav("automation")} type="button"><Workflow size={17} /> 自动化</button>
        </nav>

        <section className="sidebar-section">
          <div className="section-title">
            <span>项目</span>
            <button type="button" title="刷新工作区" onClick={() => void refreshWorkspace()}><RefreshCw size={15} /></button>
          </div>
          <button className="project-card project-button" type="button" onClick={() => {
            setActiveNav("knowledge");
            setNotice("已打开项目知识库");
          }}>
            <Database size={17} />
            <div>
              <strong>AICoding-demo</strong>
              <span>{status?.documentCount ?? documents.length} 份资料 · {status?.conversationCount ?? conversations.length} 个会话</span>
            </div>
          </button>
        </section>

        <section className="sidebar-section grow">
          <div className="section-title">
            <span>对话</span>
            <History size={15} />
          </div>
          <div className="conversation-list">
            {conversations.slice(0, 4).map(conversation => (
              <button className={`conversation-item ${conversationId === conversation.conversationId ? "selected" : ""}`} type="button" key={conversation.conversationId} onClick={() => void openConversation(conversation)}>
                <span>{conversation.title}</span>
                <small>{conversation.messageCount} 条消息</small>
              </button>
            ))}
            {!conversations.length && <div className="empty-note">暂无持久化会话，发送问题后会出现在这里。</div>}
          </div>
        </section>

        <section className="sidebar-section">
          <div className="section-title">
            <span>知识条目</span>
            <Layers3 size={15} />
          </div>
          <div className="mini-docs">
            {documents.slice(0, 4).map(doc => (
              <button className="mini-doc doc-button" type="button" key={doc.id} onClick={() => {
                setSelectedDocument(doc);
                setActiveNav("knowledge");
              }}>
                <strong>{doc.title || "Untitled document"}</strong>
                <span>{doc.content?.slice(0, 42) || "空内容"}</span>
              </button>
            ))}
            {!documents.length && <div className="empty-note">添加资料后会显示在这里。</div>}
          </div>
        </section>

        <button className={`settings-row ${activeNav === "settings" ? "active" : ""}`} onClick={() => setActiveNav("settings")} type="button"><Settings size={17} /> 设置</button>
      </aside>

      <section className="chat-workspace">
        <header className="workspace-topbar">
          <div>
            <p>AI Coding Workspace</p>
            <h1>{pageTitle(activeNav)}</h1>
          </div>
          <div className="topbar-tools">
            <label className="select-tool">
              <BrainCircuit size={16} />
              <select value={settings.modelId} onChange={event => void updateSettings({...settings, modelId: event.target.value})}>
                {models.map(model => <option key={model.id} value={model.id}>{model.label}</option>)}
              </select>
              <ChevronDown size={14} />
            </label>
            <label className="select-tool">
              <SlidersHorizontal size={16} />
              <select value={settings.ragMode} onChange={event => void updateSettings({...settings, ragMode: event.target.value})}>
                {ragModes.map(mode => <option key={mode.id} value={mode.id}>{mode.label}</option>)}
              </select>
              <ChevronDown size={14} />
            </label>
            <div className={`run-state ${loading ? "live" : ""}`}>{loading ? "生成中" : status?.status === "ready" ? "在线" : "离线"}</div>
          </div>
        </header>

        <div className="message-scroll" ref={scrollRef}>
          {notice && <div className="notice-bar">{notice}</div>}
          {activeNav === "chat" && (
            <>
              <div className="welcome-panel">
                <span className="welcome-kicker"><Zap size={15} /> Workspace Ready</span>
                <h2>要在 AICoding-demo 中构建什么？</h2>
                <div className="quick-grid">
                  {["总结知识库里的关键结论", "按引用回答这个问题", "把资料整理成实施清单"].map(prompt => (
                    <button key={prompt} type="button" onClick={() => void sendMessage(prompt)}>{prompt}</button>
                  ))}
                </div>
              </div>
              <div className="message-column">
                {messages.map((message, index) => <ChatMessage key={`${message.role}-${index}`} message={message} loading={loading && index === messages.length - 1} />)}
              </div>
            </>
          )}

          {activeNav === "search" && <SearchView query={searchQuery} setQuery={setSearchQuery} results={searchResults} runSearch={() => void runSearch()} />}
          {activeNav === "knowledge" && <KnowledgeView documents={documents} selected={selectedDocument} setSelected={setSelectedDocument} deleteDocument={id => void deleteDocument(id)} />}
          {activeNav === "automation" && (
            <AutomationView
              tasks={automations}
              name={automationName}
              setName={setAutomationName}
              create={createAutomation}
              toggle={task => void toggleAutomation(task)}
              remove={id => void deleteAutomation(id)}
            />
          )}
          {activeNav === "settings" && <SettingsView settings={settings} save={next => void updateSettings(next)} />}
        </div>

        <div className="composer-dock">
          <div className="composer">
            <textarea ref={composerRef} value={input} onChange={event => setInput(event.target.value)} onKeyDown={handleComposerKeyDown} placeholder="问任何问题。Enter 发送，Shift + Enter 换行。" rows={2} />
            <div className="composer-footer">
              <div className="composer-actions">
                <button type="button" title="上传附件到知识库" onClick={() => fileInputRef.current?.click()} disabled={saving}><Paperclip size={17} /></button>
                <input ref={fileInputRef} className="visually-hidden" type="file" accept=".txt,.md,.csv,.json,.log,.yml,.yaml,text/*" onChange={event => {
                  const file = event.target.files?.[0];
                  if (file) void uploadKnowledgeFile(file);
                }} />
                <button type="button" title="新增资料" onClick={() => setActiveNav("knowledge")}><FilePlus2 size={17} /></button>
                <span>{selectedModel.label} · {selectedRagMode.label} · {activePrompt?.name ?? "不使用模板"}</span>
              </div>
              <button className="send-button" onClick={() => void sendMessage()} disabled={loading || !input.trim()} title="发送" type="button">
                {loading ? "..." : <ArrowUp size={20} />}
              </button>
            </div>
          </div>
        </div>
      </section>

      <aside className="rag-console" aria-label="RAG 控制台">
        <div className="console-head">
          <div>
            <span>Command Center</span>
            <h2>引用与检索</h2>
          </div>
          <button type="button" title="刷新状态" onClick={() => void refreshWorkspace()}><PanelRight size={17} /></button>
        </div>

        <div className="metric-grid">
          <MetricCard label="资料" value={(status?.documentCount ?? documents.length).toString()} tone="blue" />
          <MetricCard label="引用" value={sources.length.toString()} tone="green" />
          <MetricCard label="置信" value={averageScore ? `${averageScore}%` : "--"} tone="amber" />
        </div>

        <section className="console-card">
          <div className="console-card-head">
            <h3>命中来源</h3>
            <small>{sources.length ? "自动排序" : "等待检索"}</small>
          </div>
          <div className="source-stack">
            {sources.length ? sources.map((source, index) => <SourceCard key={`${source.documentId}-${index}`} source={source} />) : <div className="console-empty">命中资料库时，这里会显示来源片段和相关度。</div>}
          </div>
        </section>

        <section className="console-card">
          <div className="console-card-head">
            <h3>检索参数</h3>
            <Gauge size={16} />
          </div>
          <ControlRow label="模型" value={selectedModel.label} />
          <ControlRow label="检索模式" value={selectedRagMode.label} />
          <div className="control-row interactive">
            <span>检索数量</span>
            <div className="stepper">
              <button type="button" onClick={() => void updateSettings({...settings, retrievalLimit: Math.max(1, settings.retrievalLimit - 1)})}>-</button>
              <strong>{settings.retrievalLimit}</strong>
              <button type="button" onClick={() => void updateSettings({...settings, retrievalLimit: Math.min(12, settings.retrievalLimit + 1)})}>+</button>
            </div>
          </div>
          <div className="control-row interactive">
            <span>流式输出</span>
            <button className={`toggle-chip ${settings.streamingEnabled ? "enabled" : ""}`} type="button" onClick={() => void updateSettings({...settings, streamingEnabled: !settings.streamingEnabled})}>
              {settings.streamingEnabled ? "启用" : "关闭"}
            </button>
          </div>
          <ControlRow label="策略说明" value={selectedRagMode.desc} />
        </section>

        <section className="console-card">
          <div className="console-card-head">
            <h3>Prompt 模板</h3>
            <TerminalSquare size={16} />
          </div>
          <div className="template-list">
            <button className={activePromptId === null ? "selected" : ""} onClick={() => {
              setActivePromptId(null);
              setNotice("已切换为不使用 Prompt 模板");
              composerRef.current?.focus();
            }} type="button">
              <strong>默认 / 不使用模板</strong>
              <span>直接按当前模型和 RAG 模式回答</span>
            </button>
            {prompts.map(prompt => (
              <button key={prompt.id} className={activePromptId === prompt.id ? "selected" : ""} onClick={() => {
                const nextPromptId = activePromptId === prompt.id ? null : prompt.id;
                setActivePromptId(nextPromptId);
                setNotice(nextPromptId ? `已启用 Prompt 模板：${prompt.name}` : "已取消 Prompt 模板");
                composerRef.current?.focus();
              }} type="button">
                <strong>{prompt.name}</strong>
                <span>{prompt.description}</span>
              </button>
            ))}
            {!prompts.length && <div className="console-empty">Prompt 模板接口暂无数据。</div>}
          </div>
        </section>

        <section className="console-card compact">
          <div className="console-card-head">
            <h3>运行状态</h3>
            <button type="button" title="刷新运行状态" onClick={() => void refreshWorkspace()}><Clock3 size={16} /></button>
          </div>
          <div className="status-list">
            <span>最后资料更新：{formatDate(status?.lastDocumentAt)}</span>
            <span>模型状态：{loading ? "正在生成" : status?.status ?? "未知"}</span>
            <span>当前模型：{selectedModel.description}</span>
            <span>会话记忆：{status?.conversationCount ?? conversations.length} 个会话</span>
            <span>流式输出：{settings.streamingEnabled ? "启用" : "关闭"}</span>
          </div>
        </section>

        <form className="knowledge-form" onSubmit={addDocument}>
          <div className="console-card-head">
            <h3>快速添加资料</h3>
            <FilePlus2 size={16} />
          </div>
          <input value={title} onChange={event => setTitle(event.target.value)} placeholder="资料标题" disabled={saving} />
          <textarea value={content} onChange={event => setContent(event.target.value)} placeholder="粘贴资料内容，支持中文长段落" rows={4} disabled={saving} />
          <div className="knowledge-actions">
            <button type="button" onClick={() => { setTitle(""); setContent(""); }} disabled={saving}>清空</button>
            <button type="submit" disabled={saving || !content.trim()}>{saving ? "保存中..." : "添加到知识库"}</button>
          </div>
        </form>
      </aside>
    </main>
  );
}

function pageTitle(activeNav: NavId) {
  const titles: Record<NavId, string> = {
    chat: "自然聊天、知识检索与引用生成",
    search: "资料搜索",
    knowledge: "知识库管理",
    automation: "自动化任务",
    settings: "工作区设置"
  };
  return titles[activeNav];
}

function SearchView({query, setQuery, results, runSearch}: {query: string; setQuery: (value: string) => void; results: RetrievedSource[]; runSearch: () => void}) {
  return (
    <section className="view-panel">
      <div className="view-head">
        <h2>搜索知识库</h2>
        <button type="button" onClick={runSearch}><Search size={16} /> 搜索</button>
      </div>
      <input className="wide-input" value={query} onChange={event => setQuery(event.target.value)} onKeyDown={event => { if (event.key === "Enter") runSearch(); }} placeholder="输入关键词，后端会返回命中的资料片段" />
      <div className="result-grid">
        {results.map((source, index) => <SourceCard key={`${source.documentId}-${index}`} source={source} />)}
        {!results.length && <div className="empty-note">输入关键词后会调用 `/api/knowledge/search`。</div>}
      </div>
    </section>
  );
}

function KnowledgeView({documents, selected, setSelected, deleteDocument}: {documents: KnowledgeDocument[]; selected: KnowledgeDocument | null; setSelected: (doc: KnowledgeDocument) => void; deleteDocument: (id: string) => void}) {
  return (
    <section className="view-panel split-view">
      <div className="document-list">
        {documents.map(doc => (
          <button className={`mini-doc doc-button ${selected?.id === doc.id ? "selected" : ""}`} key={doc.id} type="button" onClick={() => setSelected(doc)}>
            <strong>{doc.title}</strong>
            <span>{doc.content.slice(0, 64)}</span>
          </button>
        ))}
        {!documents.length && <div className="empty-note">右侧快速添加资料后会显示在这里。</div>}
      </div>
      <article className="document-detail">
        {selected ? (
          <>
            <div className="view-head">
              <h2>{selected.title}</h2>
              <button type="button" className="danger-button" onClick={() => deleteDocument(selected.id)}><Trash2 size={16} /> 删除</button>
            </div>
            <p>{selected.content}</p>
          </>
        ) : <div className="empty-note">选择一份资料查看详情。</div>}
      </article>
    </section>
  );
}

function AutomationView({tasks, name, setName, create, toggle, remove}: {tasks: AutomationTask[]; name: string; setName: (value: string) => void; create: (event: React.FormEvent) => void; toggle: (task: AutomationTask) => void; remove: (id: string) => void}) {
  return (
    <section className="view-panel">
      <form className="inline-form" onSubmit={create}>
        <input className="wide-input" value={name} onChange={event => setName(event.target.value)} placeholder="自动化名称，例如：每日资料检查" />
        <button type="submit"><Play size={16} /> 创建</button>
      </form>
      <div className="result-grid">
        {tasks.map(task => (
          <article className="source-card automation-card" key={task.id}>
            <div>
              <strong>{task.name}</strong>
              <small>{task.enabled ? "启用" : "停用"}</small>
            </div>
            <p>类型：{task.type} · 更新：{formatDate(task.updatedAt)}</p>
            <div className="row-actions">
              <button type="button" onClick={() => toggle(task)}><CheckCircle2 size={15} /> {task.enabled ? "停用" : "启用"}</button>
              <button type="button" onClick={() => remove(task.id)}><Trash2 size={15} /> 删除</button>
            </div>
          </article>
        ))}
        {!tasks.length && <div className="empty-note">暂无自动化任务。这里现在会调用 `/api/automations` 创建和管理记录。</div>}
      </div>
    </section>
  );
}

function SettingsView({settings, save}: {settings: WorkspaceSettings; save: (settings: WorkspaceSettings) => void}) {
  const [draft, setDraft] = useState(settings);

  useEffect(() => setDraft(settings), [settings]);

  return (
    <section className="view-panel">
      <div className="view-head">
        <h2>默认设置</h2>
        <button type="button" onClick={() => save(draft)}><Settings size={16} /> 保存</button>
      </div>
      <div className="settings-grid">
        <label>默认模型<input value={draft.modelId} onChange={event => setDraft({...draft, modelId: event.target.value})} /></label>
        <label>RAG 模式<select value={draft.ragMode} onChange={event => setDraft({...draft, ragMode: event.target.value})}>{ragModes.map(mode => <option key={mode.id} value={mode.id}>{mode.label}</option>)}</select></label>
        <label>检索数量<input type="number" min={1} max={12} value={draft.retrievalLimit} onChange={event => setDraft({...draft, retrievalLimit: Number(event.target.value)})} /></label>
        <label>温度<input type="number" min={0} max={2} step={0.1} value={draft.temperature} onChange={event => setDraft({...draft, temperature: Number(event.target.value)})} /></label>
        <label className="checkbox-row"><input type="checkbox" checked={draft.streamingEnabled} onChange={event => setDraft({...draft, streamingEnabled: event.target.checked})} /> 启用流式输出</label>
      </div>
    </section>
  );
}

function ChatMessage({message, loading}: {message: Message; loading: boolean}) {
  const isUser = message.role === "user";
  return (
    <article className={`message ${isUser ? "user" : "assistant"}`}>
      <div className="avatar">{isUser ? <UserRound size={17} /> : <Bot size={17} />}</div>
      <div className="message-bubble">{message.content || (loading ? <span className="typing">正在思考</span> : "")}</div>
    </article>
  );
}

function SourceCard({source}: {source: RetrievedSource}) {
  const score = Math.round(source.score * 100);
  return (
    <article className="source-card">
      <div>
        <strong>{source.title}</strong>
        <small>{score}% match</small>
      </div>
      <p>{source.excerpt}</p>
    </article>
  );
}

function MetricCard({label, value, tone}: {label: string; value: string; tone: "blue" | "green" | "amber"}) {
  return (
    <article className={`metric-card ${tone}`}>
      <span>{label}</span>
      <strong>{value}</strong>
    </article>
  );
}

function ControlRow({label, value}: {label: string; value: string}) {
  return (
    <div className="control-row">
      <span>{label}</span>
      <strong>{value}</strong>
    </div>
  );
}

function formatDate(value: string | null | undefined) {
  return value ? new Date(value).toLocaleString() : "暂无";
}

createRoot(document.querySelector("#root")!).render(<App />);
