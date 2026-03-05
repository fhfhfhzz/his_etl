package com.medical.ai.config;

import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.cloud.bootstrap.config.PropertySourceLocator;
import org.springframework.core.env.Environment;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.util.List;

/**
 * 租户配置动态加载器
 * 
 * 该类实现了Spring Cloud的PropertySourceLocator接口，用于在应用启动时
 * 动态加载租户专属的配置文件。这是实现"四层配置覆盖机制"中第三层（租户配置）的关键。
 * 
 * 工作原理：
 * 1. 从当前请求上下文或启动参数中获取tenant_id
 * 2. 根据tenant_id加载对应的配置文件：config/tenants/tenant-{tenant_id}.yml
 * 3. 将加载的配置注入到Spring Environment中，优先级高于环境配置
 * 
 * 使用场景：
 * - 多租户私有化部署
 * - 不同客户有不同的配置需求
 * - 需要在运行时动态切换配置
 * 
 * @author Medical ETL Team
 */
@Component
public class TenantPropertySourceLocator implements PropertySourceLocator {

    private static final String TENANT_CONFIG_PATH_PREFIX = "classpath:/config/tenants/tenant-";
    private static final String TENANT_CONFIG_PATH_SUFFIX = ".yml";
    
    @Override
    public PropertySource<?> locate(Environment environment) {
        // 1. 获取租户ID
        String tenantId = getTenantId(environment);
        
        if (tenantId == null || tenantId.isEmpty()) {
            // 没有指定租户，不加载租户配置
            return null;
        }
        
        // 2. 构建租户配置文件路径
        String configPath = TENANT_CONFIG_PATH_PREFIX + tenantId + TENANT_CONFIG_PATH_SUFFIX;
        Resource resource = new DefaultResourceLoader().getResource(configPath);
        
        // 3. 检查配置文件是否存在
        if (!resource.exists()) {
            System.err.println("Tenant configuration not found: " + configPath);
            return null;
        }
        
        // 4. 加载YAML配置文件
        try {
            YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
            List<PropertySource<?>> sources = loader.load("tenant-" + tenantId, resource);
            
            if (sources != null && !sources.isEmpty()) {
                System.out.println("✅ Loaded tenant configuration for: " + tenantId);
                // 返回第一个PropertySource（通常YAML文件只会生成一个）
                return sources.get(0);
            }
        } catch (IOException e) {
            System.err.println("Failed to load tenant configuration: " + configPath);
            e.printStackTrace();
        }
        
        return null;
    }
    
    /**
     * 从多个来源获取租户ID，优先级从高到低：
     * 1. 环境变量 TENANT_ID
     * 2. 系统属性 tenant.id
     * 3. Spring Environment中的tenant.id配置
     * 4. 请求上下文（通过TenantContext获取，在Web请求中设置）
     */
    private String getTenantId(Environment environment) {
        // 1. 从环境变量获取
        String tenantId = System.getenv("TENANT_ID");
        if (tenantId != null && !tenantId.isEmpty()) {
            return tenantId;
        }
        
        // 2. 从系统属性获取
        tenantId = System.getProperty("tenant.id");
        if (tenantId != null && !tenantId.isEmpty()) {
            return tenantId;
        }
        
        // 3. 从Spring Environment获取
        tenantId = environment.getProperty("tenant.id");
        if (tenantId != null && !tenantId.isEmpty()) {
            return tenantId;
        }
        
        // 4. 从请求上下文获取（如果在Web请求中）
        try {
            tenantId = TenantContext.getCurrentTenant();
            if (tenantId != null && !tenantId.isEmpty()) {
                return tenantId;
            }
        } catch (Exception e) {
            // TenantContext可能还未初始化，忽略异常
        }
        
        return null;
    }
}
