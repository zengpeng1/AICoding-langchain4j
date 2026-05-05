import React, {useEffect, useMemo, useRef, useState} from "react";
import {createRoot} from "react-dom/client";
import {
  ArrowUp,
  Bot,
  Boxes,
  BrainCircuit,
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
  RefreshCw,
  Search,
  Settings,
  SlidersHorizontal,
  Sparkles,
  TerminalSquare,
  UserRound,
  Workflow,
  Zap
} from "lucide-react";
import "./styles.css";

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

const quickPrompts = [
  "总结知识库里的关键结论",
  "按引用回答这个问题",
  "把资料整理成实施清单"
];

const promptTemplates = [
  {name: "资料问答", desc: "优先引用命中的资料片段"},
  {name: "方案评审", desc: "输出风险、取舍和下一步"},
  {name: "代码助手", desc: "按工程任务拆解回答"}
];

// 后端模型接口不可用时使用的兜底列表；正常情况下会由 /api/chat/models 覆盖。
const fallbackModels: ChatModel[] = [
  {id: "glm-4.7-flash", label: "GLM-4.7 Flash", description: "默认在线模型，适合完整回答"},
  {id: "glm-4-air", label: "GLM-4 Air", description: "更轻量，适合快速问答"},
  {id: "local", label: "本地兜底", description: "不调用外部模型，只基于本地检索回答"}
];

// RAG 模式影响后端是否检索知识库，以及检索数量。
const ragModes = [
  {id: "auto", label: "RAG 自动", desc: "有命中资料时引用"},
  {id: "forced", label: "强制引用", desc: "扩大检索范围，优先资料"},
  {id: "chat", label: "普通聊天", desc: "不检索知识库"}
];

async function requestJson<T>(url: string, options: RequestInit = {}): Promise<T> {
  const response = await fetch(url, {
    headers: {"Content-Type": "application/json"},
    ...options
  });
  if (!response.ok) {
    throw new Error(`请求失败：${response.status}`);
  }
  return response.json() as Promise<T>;
}

function App() {
  const [activeNav, setActiveNav] = useState("chat");
  const [activeTemplate, setActiveTemplate] = useState(promptTemplates[0].name);
  const [ragMode, setRagMode] = useState("auto");
  const [selectedModelId, setSelectedModelId] = useState(fallbackModels[0].id);
  const [models, setModels] = useState<ChatModel[]>(fallbackModels);
  const [docFilter, setDocFilter] = useState("");
  const [notice, setNotice] = useState("工作区已就绪");
  const [documents, setDocuments] = useState<KnowledgeDocument[]>([]);
  const [messages, setMessages] = useState<Message[]>([
    {
      role: "assistant",
      content: "你好，我可以直接聊天，也可以在你添加资料后进行 RAG 引用回答。左侧管理知识库，中间对话，右侧会展示引用和检索状态。"
    }
  ]);
  const [sources, setSources] = useState<RetrievedSource[]>([]);
  const [input, setInput] = useState("");
  const [title, setTitle] = useState("");
  const [content, setContent] = useState("");
  const [loading, setLoading] = useState(false);
  const [savingKnowledge, setSavingKnowledge] = useState(false);
  const [conversationId, setConversationId] = useState(() => crypto.randomUUID());
  const scrollRef = useRef<HTMLDivElement>(null);
  const composerRef = useRef<HTMLTextAreaElement>(null);
  const titleRef = useRef<HTMLInputElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  // 右侧“置信”卡片只展示当前回答命中的来源平均分，不参与后端排序。
  const averageScore = useMemo(() => {
    if (!sources.length) {
      return 0;
    }
    return Math.round((sources.reduce((sum, source) => sum + source.score, 0) / sources.length) * 100);
  }, [sources]);

  const lastDocumentTime = useMemo(() => {
    if (!documents.length) {
      return "暂无资料";
    }
    return new Date(documents[0].createdAt).toLocaleString();
  }, [documents]);

  // 下拉框保存的是 id，这里转成完整对象，方便页面统一显示 label/description。
  const selectedModel = useMemo(() => {
    return models.find(model => model.id === selectedModelId) ?? models[0] ?? fallbackModels[0];
  }, [models, selectedModelId]);

  const selectedRagMode = useMemo(() => {
    return ragModes.find(mode => mode.id === ragMode) ?? ragModes[0];
  }, [ragMode]);

  // 左侧搜索只做本地过滤；真正问答时是否检索由 ragMode 决定。
  const visibleDocuments = useMemo(() => {
    const keyword = docFilter.trim().toLowerCase();
    if (!keyword) {
      return documents;
    }
    return documents.filter(doc => `${doc.title} ${doc.content}`.toLowerCase().includes(keyword));
  }, [docFilter, documents]);

  useEffect(() => {
    void loadDocuments();
    void loadModels();
  }, []);

  useEffect(() => {
    if (models.length > 0 && !models.some(model => model.id === selectedModelId)) {
      setSelectedModelId(models[0].id);
    }
  }, [models, selectedModelId]);

  // 流式输出会不断追加 token，这里保证聊天区始终滚到最新消息。
  useEffect(() => {
    scrollRef.current?.scrollTo({top: scrollRef.current.scrollHeight, behavior: "smooth"});
  }, [messages]);

  // 轻提示只用于解释用户刚刚点击的操作，避免按钮看起来“没反应”。
  useEffect(() => {
    if (!notice) {
      return;
    }
    const timer = window.setTimeout(() => setNotice(""), 2600);
    return () => window.clearTimeout(timer);
  }, [notice]);

  async function loadDocuments() {
    setDocuments(await requestJson<KnowledgeDocument[]>("/api/knowledge"));
    setNotice("知识库已刷新");
  }

  async function loadModels() {
    try {
      const configuredModels = await requestJson<ChatModel[]>("/api/chat/models");
      if (configuredModels.length > 0) {
        setModels(configuredModels);
        setSelectedModelId(configuredModels[0].id);
      }
    } catch {
      setModels(fallbackModels);
      setNotice("模型列表接口不可用，已使用前端兜底模型");
    }
  }

  async function addDocument(event: React.FormEvent) {
    event.preventDefault();
    if (!content.trim()) {
      setNotice("资料内容不能为空");
      return;
    }
    setSavingKnowledge(true);
    try {
      await requestJson<KnowledgeDocument>("/api/knowledge", {
        method: "POST",
        body: JSON.stringify({title, content})
      });
      setTitle("");
      setContent("");
      await loadDocuments();
      setNotice("资料已添加到知识库");
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "添加资料失败");
    } finally {
      setSavingKnowledge(false);
    }
  }

  async function uploadKnowledgeFile(file: File) {
    setSavingKnowledge(true);
    const formData = new FormData();
    formData.append("file", file);
    try {
      const response = await fetch("/api/knowledge/upload", {
        method: "POST",
        body: formData
      });
      if (!response.ok) {
        const error = await response.json().catch(() => ({message: `上传失败：${response.status}`}));
        throw new Error(error.message ?? `上传失败：${response.status}`);
      }
      await loadDocuments();
      setNotice(`已上传 ${file.name} 并加入知识库`);
    } catch (error) {
      setNotice(error instanceof Error ? error.message : "上传失败");
    } finally {
      setSavingKnowledge(false);
      if (fileInputRef.current) {
        fileInputRef.current.value = "";
      }
    }
  }

  // 左侧导航目前混合了真实行为和定位行为：新对话会清空状态，搜索/知识库会聚焦对应输入。
  function activateNav(id: string, label: string) {
    setActiveNav(id);
    if (id === "chat") {
      setConversationId(crypto.randomUUID());
      setMessages([{role: "assistant", content: "新的对话已开始。选择模型和 RAG 模式后，直接输入问题即可。"}]);
      setSources([]);
      setInput("");
      setNotice("已开启新对话");
      return;
    }
    setNotice(`已切换到 ${label}`);
    if (id === "search") {
      composerRef.current?.focus();
    }
    if (id === "knowledge") {
      titleRef.current?.focus();
    }
  }

  function useTemplate(template: {name: string; desc: string}) {
    setActiveTemplate(template.name);
    setInput(`使用「${template.name}」模式：`);
    composerRef.current?.focus();
    setNotice(`已应用 Prompt 模板：${template.name}`);
  }

  function focusComposer(message: string) {
    composerRef.current?.focus();
    setNotice(message);
  }

  // 发送时把模型和 RAG 模式一起传给后端；后端才是真正决定调用哪个模型/是否检索的地方。
  async function sendMessage(customMessage?: string) {
    const message = (customMessage ?? input).trim();
    if (!message || loading) {
      return;
    }

    setInput("");
    setLoading(true);
    setSources([]);
    setMessages(previous => [...previous, {role: "user", content: message}, {role: "assistant", content: ""}]);

    try {
      const response = await fetch("/api/chat/stream", {
        method: "POST",
        headers: {"Content-Type": "application/json"},
        body: JSON.stringify({message, conversationId, modelId: selectedModelId, ragMode})
      });
      if (!response.body) {
        throw new Error("浏览器不支持流式读取");
      }
      await readEventStream(response.body);
    } catch (error) {
      appendToLastAssistant(error instanceof Error ? error.message : "发送失败");
    } finally {
      setLoading(false);
    }
  }

  // 后端使用 SSE 分块返回 token 和 sources，这里把不完整的事件缓存在 buffer 里等待下一段。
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

  // token 事件追加到最后一条 assistant 消息；sources 事件刷新右侧引用面板。
  function handleSseEvent(raw: string) {
    const lines = raw.split("\n");
    const event = lines.find(line => line.startsWith("event:"))?.slice(6).trim();
    const data = lines
      .filter(line => line.startsWith("data:"))
      .map(line => line.slice(5))
      .join("\n");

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
          <button className={`nav-action ${activeNav === "chat" ? "active" : ""}`} onClick={() => activateNav("chat", "新对话")} type="button"><MessageSquarePlus size={17} /> 新对话</button>
          <button className={`nav-action ${activeNav === "search" ? "active" : ""}`} onClick={() => activateNav("search", "搜索")} type="button"><Search size={17} /> 搜索</button>
          <button className={`nav-action ${activeNav === "knowledge" ? "active" : ""}`} onClick={() => activateNav("knowledge", "知识库")} type="button"><Boxes size={17} /> 知识库</button>
          <button className={`nav-action ${activeNav === "automation" ? "active" : ""}`} onClick={() => activateNav("automation", "自动化")} type="button"><Workflow size={17} /> 自动化</button>
        </nav>

        <section className="sidebar-section">
          <div className="section-title">
            <span>项目</span>
            <button type="button" title="刷新资料" onClick={() => void loadDocuments()}><RefreshCw size={15} /></button>
          </div>
          <div className="project-card">
            <Database size={17} />
            <div>
              <strong>AICoding-demo</strong>
              <span>{documents.length} 份资料 · {messages.length} 条消息</span>
            </div>
          </div>
        </section>

        <section className="sidebar-section grow">
          <div className="section-title">
            <span>对话</span>
            <History size={15} />
          </div>
          <div className="conversation-list">
            {messages.filter(message => message.role === "user").slice(-4).reverse().map((message, index) => (
              <button className="conversation-item" type="button" key={`${message.content}-${index}`} onClick={() => {
                setInput(message.content);
                focusComposer("已把这条历史问题放回输入框");
              }}>
                <span>{message.content.slice(0, 34) || "未命名对话"}</span>
                <small>刚刚</small>
              </button>
            ))}
            {!messages.some(message => message.role === "user") && (
              <div className="empty-note">暂无对话，直接在中间输入问题即可开始。</div>
            )}
          </div>
        </section>

        <section className="sidebar-section">
          <div className="section-title">
            <span>知识条目</span>
            <Layers3 size={15} />
          </div>
          <div className="mini-docs">
            {activeNav === "search" && (
              <input className="sidebar-search" value={docFilter} onChange={event => setDocFilter(event.target.value)} placeholder="搜索资料" />
            )}
            {visibleDocuments.slice(0, 4).map(doc => <DocumentMini key={doc.id} doc={doc} />)}
            {!documents.length && <div className="empty-note">添加资料后会显示在这里。</div>}
            {documents.length > 0 && !visibleDocuments.length && <div className="empty-note">没有匹配的资料。</div>}
          </div>
        </section>

        <button className="settings-row" onClick={() => setNotice("设置面板将在后续接入")} type="button"><Settings size={17} /> 设置</button>
      </aside>

      <section className="chat-workspace">
        <header className="workspace-topbar">
          <div>
            <p>AI Coding Workspace</p>
            <h1>自然聊天、知识检索与引用生成</h1>
          </div>
          <div className="topbar-tools">
            <label className="select-tool">
              <BrainCircuit size={16} />
              <select value={selectedModelId} onChange={event => {
                const next = event.target.value;
                setSelectedModelId(next);
                setNotice(`模型已切换为 ${models.find(model => model.id === next)?.label ?? next}`);
              }}>
                {models.map(model => <option key={model.id} value={model.id}>{model.label}</option>)}
              </select>
              <ChevronDown size={14} />
            </label>
            <label className="select-tool">
              <SlidersHorizontal size={16} />
              <select value={ragMode} onChange={event => {
                const next = event.target.value;
                setRagMode(next);
                setNotice(`检索模式已切换为 ${ragModes.find(mode => mode.id === next)?.label ?? next}`);
              }}>
                {ragModes.map(mode => <option key={mode.id} value={mode.id}>{mode.label}</option>)}
              </select>
              <ChevronDown size={14} />
            </label>
            <div className={`run-state ${loading ? "live" : ""}`}>{loading ? "生成中" : "在线"}</div>
          </div>
        </header>

        <div className="message-scroll" ref={scrollRef}>
          {notice && <div className="notice-bar">{notice}</div>}
          <div className="welcome-panel">
            <span className="welcome-kicker"><Zap size={15} /> Workspace Ready</span>
            <h2>要在 AICoding-demo 中构建什么？</h2>
            <div className="quick-grid">
              {quickPrompts.map(prompt => (
                <button key={prompt} type="button" onClick={() => void sendMessage(prompt)}>{prompt}</button>
              ))}
            </div>
          </div>

          <div className="message-column">
            {messages.map((message, index) => (
              <ChatMessage key={`${message.role}-${index}`} message={message} loading={loading && index === messages.length - 1} />
            ))}
          </div>
        </div>

        <div className="composer-dock">
          <div className="composer">
            <textarea
              ref={composerRef}
              value={input}
              onChange={event => setInput(event.target.value)}
              onKeyDown={handleComposerKeyDown}
              placeholder="问任何问题。Enter 发送，Shift + Enter 换行。"
              rows={2}
            />
            <div className="composer-footer">
              <div className="composer-actions">
                <button type="button" title="上传附件到知识库" onClick={() => fileInputRef.current?.click()} disabled={savingKnowledge}><Paperclip size={17} /></button>
                <input
                  ref={fileInputRef}
                  className="visually-hidden"
                  type="file"
                  accept=".txt,.md,.csv,.json,.log,.yml,.yaml,text/*"
                  onChange={event => {
                    const file = event.target.files?.[0];
                    if (file) {
                      void uploadKnowledgeFile(file);
                    }
                  }}
                />
                <button type="button" title="新增资料" onClick={() => {
                  titleRef.current?.focus();
                  setNotice("已定位到右侧快速添加资料");
                }}><FilePlus2 size={17} /></button>
                <span>{selectedModel.label} · {selectedRagMode.label}</span>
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
          <button type="button" title="展开面板" onClick={() => setNotice("右侧控制台已展开在当前视图")}><PanelRight size={17} /></button>
        </div>

        <div className="metric-grid">
          <MetricCard label="资料" value={documents.length.toString()} tone="blue" />
          <MetricCard label="引用" value={sources.length.toString()} tone="green" />
          <MetricCard label="置信" value={averageScore ? `${averageScore}%` : "--"} tone="amber" />
        </div>

        <section className="console-card">
          <div className="console-card-head">
            <h3>命中来源</h3>
            <small>{sources.length ? "自动排序" : "等待检索"}</small>
          </div>
          <div className="source-stack">
            {sources.length > 0
              ? sources.map((source, index) => <SourceCard key={`${source.documentId}-${index}`} source={source} />)
              : <div className="console-empty">普通聊天不会强制引用。命中资料库时，这里会显示来源片段和相关度。</div>}
          </div>
        </section>

        <section className="console-card">
          <div className="console-card-head">
            <h3>检索参数</h3>
            <Gauge size={16} />
          </div>
          <ControlRow label="模型" value={selectedModel.label} />
          <ControlRow label="检索模式" value={selectedRagMode.label} />
          <ControlRow label="策略说明" value={selectedRagMode.desc} />
        </section>

        <section className="console-card">
          <div className="console-card-head">
            <h3>Prompt 模板</h3>
            <TerminalSquare size={16} />
          </div>
          <div className="template-list">
            {promptTemplates.map(template => (
              <button key={template.name} className={activeTemplate === template.name ? "selected" : ""} onClick={() => useTemplate(template)} type="button">
                <strong>{template.name}</strong>
                <span>{template.desc}</span>
              </button>
            ))}
          </div>
        </section>

        <section className="console-card compact">
          <div className="console-card-head">
            <h3>运行状态</h3>
            <Clock3 size={16} />
          </div>
          <div className="status-list">
            <span>最后资料更新：{lastDocumentTime}</span>
            <span>模型状态：{loading ? "正在生成" : "待命"}</span>
            <span>当前模型：{selectedModel.description}</span>
            <span>会话记忆：当前会话内保留最近 6 轮</span>
            <span>降级策略：本地兜底启用</span>
          </div>
        </section>

        <form className="knowledge-form" onSubmit={addDocument}>
          <div className="console-card-head">
            <h3>快速添加资料</h3>
            <FilePlus2 size={16} />
          </div>
          <input ref={titleRef} value={title} onChange={event => setTitle(event.target.value)} placeholder="资料标题" disabled={savingKnowledge} />
          <textarea value={content} onChange={event => setContent(event.target.value)} placeholder="粘贴资料内容，支持中文长段落" rows={4} disabled={savingKnowledge} />
          <div className="knowledge-actions">
            <button type="button" onClick={() => {
              setTitle("");
              setContent("");
              setNotice("已清空资料表单");
            }} disabled={savingKnowledge}>清空</button>
            <button type="submit" disabled={savingKnowledge || !content.trim()}>{savingKnowledge ? "保存中..." : "添加到知识库"}</button>
          </div>
        </form>
      </aside>
    </main>
  );
}

function DocumentMini({doc}: {doc: KnowledgeDocument}) {
  return (
    <article className="mini-doc">
      <strong>{doc.title || "Untitled document"}</strong>
      <span>{doc.content?.slice(0, 42) || "空内容"}</span>
    </article>
  );
}

function ChatMessage({message, loading}: {message: Message; loading: boolean}) {
  const isUser = message.role === "user";
  return (
    <article className={`message ${isUser ? "user" : "assistant"}`}>
      <div className="avatar">{isUser ? <UserRound size={17} /> : <Bot size={17} />}</div>
      <div className="message-bubble">
        {message.content || (loading ? <span className="typing">正在思考</span> : "")}
      </div>
    </article>
  );
}

function SourceCard({source}: {source: RetrievedSource}) {
  const score = useMemo(() => Math.round(source.score * 100), [source.score]);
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

createRoot(document.querySelector("#root")!).render(<App />);
