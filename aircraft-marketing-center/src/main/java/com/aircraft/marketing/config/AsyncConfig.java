package com.aircraft.marketing.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;
import java.util.concurrent.ThreadPoolExecutor;

/**
 * 异步执行配置：为多Agent并行执行提供线程池
 * 
 * 配置说明：
 * - 核心线程数：3（对应3个专家Agent）
 * - 最大线程数：10（支持多个并发请求）
 * - 队列容量：100（缓冲待处理任务）
 * - 拒绝策略：CallerRuns（主线程执行，避免丢失任务）
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Configuration
@EnableAsync
public class AsyncConfig {

    /**
     * Agent执行器线程池
     */
    @Bean(name = "agentExecutor")
    public Executor agentExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        
        // 核心线程数：3个专家Agent
        executor.setCorePoolSize(3);
        
        // 最大线程数：支持多个并发请求
        executor.setMaxPoolSize(10);
        
        // 队列容量：缓冲待处理任务
        executor.setQueueCapacity(100);
        
        // 线程名称前缀
        executor.setThreadNamePrefix("Agent-Executor-");
        
        // 拒绝策略：主线程执行，避免丢失任务
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        
        // 等待所有任务完成后再关闭线程池
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        
        // 初始化
        executor.initialize();
        
        log.info("Agent executor thread pool initialized: corePoolSize=3, maxPoolSize=10");
        
        return executor;
    }
}
