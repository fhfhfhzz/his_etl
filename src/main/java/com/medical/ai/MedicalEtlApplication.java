package com.medical.ai;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Medical HIS-ETL System - Main Application
 * 
 * <p>Enterprise-grade ETL system for medical data processing with AI Agent integration.
 * This application provides:
 * <ul>
 *   <li>Real-time data extraction from multiple sources (CDC, FHIR, OCR, IoT)</li>
 *   <li>Data transformation with deidentification and standardization</li>
 *   <li>Vector storage and knowledge graph loading</li>
 *   <li>AI Agent for differential diagnosis and medical assistance</li>
 * </ul>
 * 
 * @author Medical AI Team
 * @version 1.0.0
 * @since 2024-01-01
 */
@SpringBootApplication
@EnableAsync
@EnableScheduling
public class MedicalEtlApplication {

    public static void main(String[] args) {
        SpringApplication.run(MedicalEtlApplication.class, args);
    }
}
