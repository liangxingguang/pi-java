package com.pijava.web;

import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import com.pijava.agent.harness.QueueMode;
import com.pijava.coding.agent.cli.Args;
import com.pijava.coding.agent.cli.ThinkingLevels;
import com.pijava.coding.agent.core.AgentSession;

/**
 * 服务端共享的当前会话（批 31，会话单写者收口）。
 *
 * <p>此前 {@code PiWebServer.onOpen} 为<b>每个 WS 连接</b>各建一个
 * {@code AgentSession.createWeb}——每个实例各自 resume 同一份会话文件、各自持有
 * 独立的内存 leaf/seq，追加时互不协调。两个客户端并发（第二个标签页、页面重载、
 * 探针）就会写出分叉链：实测一份会话文件的用户消息 {@code parentId} 落在两轮
 * run 之前的旧叶子上，resume 校验 {@code does not chain to the lane leaf} 直接
 * 拒读，会话彻底打不开。</p>
 *
 * <p>pi 的形态是<b>服务端持有单一会话，多客户端都是它的视图</b>——本类即此收口：
 * 惰性建一个会话，所有 dispatcher 共享同一实例；{@code newSession} /
 * {@code fork} 等替换会话时经 {@link #swap} 广播给全部在线 dispatcher（换订阅＋
 * 回推 {@code SessionChanged}/{@code stateSync}），保证所有客户端视图一致。</p>
 */
final class WebSessionState {

    private final Args args;
    private final SessionInsightsService insights;
    final WorkspaceRegistry workspaces = new WorkspaceRegistry();
    private volatile String currentWorkspaceId;
    private volatile AgentSession session;
    private final List<WebDispatcher> dispatchers = new CopyOnWriteArrayList<>();

    WebSessionState(Args args) {
        this.args = args;
        this.insights = new SessionInsightsService(args);
        // 首次使用：把启动目录登记为默认工作区（对齐 dsh 的 defaultWorkspace）。
        var startup = Path.of(System.getProperty("user.dir")).toString();
        var base = workspaces.ensureDefault(startup);
        var current = base == null ? workspaces.defaultId() : base.id();
        // 默认登记被删但 id 保留时，不回退到进程启动目录，改选首个登记。
        if (current == null || workspaces.find(current) == null) {
            var first = workspaces.list().stream().findFirst().orElse(null);
            current = first == null ? null : first.id();
        }
        this.currentWorkspaceId = current;
    }

    /** 测试缝：直接种入已建会话（不走 {@link #ensure} 的 createWeb）。 */
    WebSessionState(Args args, AgentSession existing) {
        this.args = args;
        this.insights = new SessionInsightsService(args);
        this.session = existing;
        // 测试缝：不落盘默认工作区，避免污染真实 ~/.pi-java。
        this.currentWorkspaceId = null;
    }

    /** 跨会话洞察扫描器（进程内缓存，随服务端共享）。 */
    SessionInsightsService insights() {
        return insights;
    }

    /** 惰性创建共享会话（首个客户端连接时）；失败由调用方回 {@code error} 帧。 */
    synchronized AgentSession ensure() {
        if (session == null) {
            session = AgentSession.createWeb(args);
        }
        return session;
    }

    /** 当前共享会话（权威读点；dispatcher 内部视图由 {@link #swap} 同步）。 */
    AgentSession session() {
        return session;
    }

    /** 当前工作区 id（null = 默认启动目录）。 */
    String currentWorkspaceId() {
        return currentWorkspaceId;
    }

    void currentWorkspaceId(String id) {
        this.currentWorkspaceId = id;
    }

    void attach(WebDispatcher dispatcher) {
        dispatchers.add(dispatcher);
    }

    void detach(WebDispatcher dispatcher) {
        dispatchers.remove(dispatcher);
    }

    /**
     * 替换当前会话：所有在线 dispatcher 同步换视图、重订阅，并向各自客户端
     * 回推 {@code SessionChanged} ＋ {@code stateSync}。调用方先处理旧会话的
     * 收尾（{@code closeForReplacement} / fork 内部关闭）。
     */
    void swap(AgentSession next) {
        session = next;
        for (var d : dispatchers) {
            d.onSessionSwapped(next);
        }
    }

    /**
     * 原地切换（{@code switchTo}）后的广播：会话对象不变但内部上下文已换，
     * 全部 dispatcher 重订阅并回推当前状态。
     */
    void rebroadcast() {
        for (var d : dispatchers) {
            d.onSessionSwapped(session);
        }
    }

    /** General 设置写入后的运行时生效与全客户端广播。 */
    void broadcastSettingApplied(String key) {
        var a = session.services().settings().accessors();
        if ("defaultThinkingLevel".equals(key)) {
            session.setThinkingLevel(ThinkingLevels.parse(a.getDefaultThinkingLevel()));
        }
        if ("steeringMode".equals(key) || "followUpMode".equals(key)) {
            session.harness().setQueueModes(
                queueMode(a.getSteeringMode()), queueMode(a.getFollowUpMode()));
        }
        for (var d : dispatchers) {
            d.onSettingsApplied();
        }
    }

    private static QueueMode queueMode(String value) {
        return "all".equals(value) ? new QueueMode.All() : new QueueMode.OneAtATime();
    }
}
