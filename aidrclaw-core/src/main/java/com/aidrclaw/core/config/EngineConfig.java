package com.aidrclaw.core.config;

import com.aidrclaw.core.plugin.PluginManager;
import com.aidrclaw.core.process.ProcessDefinitionLoader;
import com.aidrclaw.core.process.ProcessEngine;
import com.aidrclaw.core.rule.RuleEngine;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 流程引擎与规则引擎装配
 *
 * <p>这些组件在 core 里是纯 POJO（便于单测），由本配置类注册为 Spring Bean。
 * 注意：定义为 singleton，流程实例缓存挂在 ProcessEngine 上，重启即清空。
 */
@Configuration
public class EngineConfig {

    @Bean
    public ProcessDefinitionLoader processDefinitionLoader() {
        return new ProcessDefinitionLoader();
    }

    @Bean
    public RuleEngine ruleEngine() {
        return new RuleEngine();
    }

    @Bean
    public ProcessEngine processEngine(ProcessDefinitionLoader definitionLoader,
                                       PluginManager pluginManager,
                                       RuleEngine ruleEngine) {
        return new ProcessEngine(definitionLoader, pluginManager, ruleEngine);
    }
}