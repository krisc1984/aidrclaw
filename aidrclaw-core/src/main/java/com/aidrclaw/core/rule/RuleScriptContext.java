package com.aidrclaw.core.rule;

import javax.script.Bindings;
import javax.script.SimpleBindings;
import java.util.HashMap;
import java.util.Map;

/**
 * 规则脚本上下文
 *
 * 为 JavaScript 脚本提供变量绑定。
 * 绑定容器固定使用 {@link SimpleBindings}（底层 HashMap），
 * 这样脚本执行后的变量赋值可以直接反映回上下文。
 *
 * @author aidrclaw
 * @since 1.0.0
 */
public class RuleScriptContext {

    /**
     * 脚本变量绑定
     */
    private final Bindings bindings;

    public RuleScriptContext() {
        this.bindings = new SimpleBindings(new HashMap<>());
    }
    
    /**
     * 设置变量绑定
     */
    public void setBinding(String name, Object value) {
        bindings.put(name, value);
    }
    
    /**
     * 获取变量绑定
     */
    public Object getBinding(String name) {
        return bindings.get(name);
    }
    
    /**
     * 获取所有绑定
     */
    public Map<String, Object> getBindings() {
        return bindings;
    }
    
    /**
     * 移除绑定
     */
    public void removeBinding(String name) {
        bindings.remove(name);
    }
    
    /**
     * 清除所有绑定
     */
    public void clear() {
        bindings.clear();
    }
}
