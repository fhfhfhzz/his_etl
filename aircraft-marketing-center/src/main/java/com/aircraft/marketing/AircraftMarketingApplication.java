package com.aircraft.marketing;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.kafka.annotation.EnableKafka;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 飞机营销中心主应用
 * 
 * AI驱动的飞机营销决策支持平台
 * 
 * 核心功能：
 * - DASS平台：数据资产化（ETL、CDC、向量化）
 * - MASS平台：多Agent协同决策（客户选型、飞机估值、市场情报）
 * 
 * @author Your Name
 * @since 1.0.0
 */
@SpringBootApplication
@EnableKafka
@EnableAsync
public class AircraftMarketingApplication {

    public static void main(String[] args) {
        SpringApplication.run(AircraftMarketingApplication.class, args);
        System.out.println("""
                
                ========================================
                Aircraft Marketing Center Started
                ========================================
                DASS Platform: Data Asset Service System
                MASS Platform: Model Asset Service System
                ========================================
                API Endpoint: http://localhost:8080/api
                Health Check: http://localhost:8080/api/marketing/health
                ========================================
                """);
    }
}
