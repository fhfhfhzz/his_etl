package com.medical.ai.config;

/**
 * 租户上下文管理类
 * 
 * 该类使用ThreadLocal来存储当前线程的租户ID，确保在多租户环境中
 * 每个请求都能正确地识别和隔离租户数据。
 * 
 * 工作原理：
 * 1. 在请求进入时，通过拦截器或过滤器从HTTP Header或JWT Token中提取tenant_id
 * 2. 将tenant_id存储到ThreadLocal中
 * 3. 在业务逻辑中，通过TenantContext.getCurrentTenant()获取当前租户ID
 * 4. 在请求结束时，清理ThreadLocal，避免内存泄漏
 * 
 * 使用场景：
 * - 数据库查询时添加租户过滤条件
 * - 动态切换数据源
 * - 加载租户专属配置
 * - 日志记录租户信息
 * 
 * @author Medical ETL Team
 */
public class TenantContext {

    private static final ThreadLocal<String> CURRENT_TENANT = new ThreadLocal<>();
    
    /**
     * 设置当前线程的租户ID
     * 
     * @param tenantId 租户ID
     */
    public static void setCurrentTenant(String tenantId) {
        CURRENT_TENANT.set(tenantId);
    }
    
    /**
     * 获取当前线程的租户ID
     * 
     * @return 租户ID，如果未设置则返回null
     */
    public static String getCurrentTenant() {
        return CURRENT_TENANT.get();
    }
    
    /**
     * 清除当前线程的租户ID
     * 
     * 注意：必须在请求结束时调用此方法，否则会导致内存泄漏
     */
    public static void clear() {
        CURRENT_TENANT.remove();
    }
    
    /**
     * 检查当前线程是否已设置租户ID
     * 
     * @return 如果已设置返回true，否则返回false
     */
    public static boolean hasTenant() {
        return CURRENT_TENANT.get() != null;
    }
}
