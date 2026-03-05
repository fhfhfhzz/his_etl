package com.medical.ai.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * 租户拦截器
 * 
 * 该拦截器在每个HTTP请求进入时，从请求头中提取租户ID并设置到TenantContext中。
 * 在请求结束后，清理TenantContext，避免内存泄漏。
 * 
 * 租户ID的传递方式：
 * 1. HTTP Header: X-Tenant-ID
 * 2. 查询参数: tenantId
 * 3. JWT Token中的claim（需要额外解析）
 * 
 * @author Medical ETL Team
 */
@Component
public class TenantInterceptor implements HandlerInterceptor {

    private static final String TENANT_HEADER = "X-Tenant-ID";
    private static final String TENANT_PARAM = "tenantId";
    
    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 1. 从HTTP Header中获取租户ID
        String tenantId = request.getHeader(TENANT_HEADER);
        
        // 2. 如果Header中没有，尝试从查询参数中获取
        if (tenantId == null || tenantId.isEmpty()) {
            tenantId = request.getParameter(TENANT_PARAM);
        }
        
        // 3. 如果找到了租户ID，设置到TenantContext中
        if (tenantId != null && !tenantId.isEmpty()) {
            TenantContext.setCurrentTenant(tenantId);
            // 可选：将租户ID添加到MDC中，用于日志记录
            // MDC.put("tenantId", tenantId);
        }
        
        // 继续处理请求
        return true;
    }
    
    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        // 请求结束后，清理TenantContext
        TenantContext.clear();
        // 如果使用了MDC，也需要清理
        // MDC.remove("tenantId");
    }
}
