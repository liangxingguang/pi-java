package com.pijava.coding.agent.extension.dsml;

import java.util.List;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

import com.pijava.coding.agent.core.Settings;
import com.pijava.coding.agent.core.SettingsManager;

/**
 * B312 L3（docs/34 §4.3）：{@code dsmlRecovery} 配置，对齐第三方包 {@code pi-dsml} 的四键。
 *
 * <table>
 *   <tr><th>键</th><th>默认</th><th>含义</th></tr>
 *   <tr><td>{@code enabled}</td><td>{@code true}</td><td>关掉即整体停用（回退开关）</td></tr>
 *   <tr><td>{@code models}</td><td>未设置</td>
 *       <td>模型 id 的正则片段（忽略大小写）；未设置 ⇒ 对所有模型生效</td></tr>
 *   <tr><td>{@code hideWhileStreaming}</td><td>{@code true}</td><td>注册流式显示变换器</td></tr>
 *   <tr><td>{@code debug}</td><td>{@code false}</td><td>输出恢复/清理计数</td></tr>
 * </table>
 */
public record DsmlRecoveryOptions(boolean enabled, List<String> models,
                                  boolean hideWhileStreaming, boolean debug) {

    /** 全缺省形态（{@code pi-dsml} 的默认配置）。 */
    public static final DsmlRecoveryOptions DEFAULT =
        new DsmlRecoveryOptions(true, List.of(), true, false);

    public DsmlRecoveryOptions {
        models = models == null ? List.of() : List.copyOf(models);
    }

    /** 从会话设置读配置；缺失的键取默认值。 */
    public static DsmlRecoveryOptions from(SettingsManager manager) {
        if (manager == null) {
            return DEFAULT;
        }
        return from(manager.effective().dsmlRecovery);
    }

    /** 从原始设置节读配置；{@code null} ⇒ 默认值。 */
    public static DsmlRecoveryOptions from(Settings.DsmlRecovery raw) {
        if (raw == null) {
            return DEFAULT;
        }
        return new DsmlRecoveryOptions(
            raw.enabled() == null || raw.enabled(),
            raw.models() == null ? List.of() : raw.models(),
            raw.hideWhileStreaming() == null || raw.hideWhileStreaming(),
            raw.debug() != null && raw.debug());
    }

    /**
     * 模型门：未配置 {@code models} ⇒ 全部命中；否则按正则片段（find 语义、
     * 忽略大小写）匹配 {@code provider/model}。片段非法时放行，避免配置错误静默禁用。
     */
    public boolean matches(String provider, String model) {
        if (models.isEmpty()) {
            return true;
        }
        String id = (provider == null ? "" : provider + "/") + (model == null ? "" : model);
        for (String fragment : models) {
            if (fragment == null || fragment.isBlank()) {
                continue;
            }
            try {
                if (Pattern.compile(fragment, Pattern.CASE_INSENSITIVE).matcher(id).find()) {
                    return true;
                }
            } catch (PatternSyntaxException e) {
                return true;
            }
        }
        return false;
    }
}
