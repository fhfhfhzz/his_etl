package com.aircraft.marketing.dass.etl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * ETL数据转换处理器
 * 
 * 核心功能：
 * 1. 监听Kafka中的原始CDC数据
 * 2. 执行数据清洗、标准化、脱敏
 * 3. 将处理后的数据发送到下游服务（向量化、存储）
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DataTransformProcessor {

    private final ObjectMapper objectMapper;
    private final VectorEmbeddingService vectorEmbeddingService;
    
    // 敏感信息脱敏正则表达式
    private static final Pattern EMAIL_PATTERN = Pattern.compile("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}");
    private static final Pattern PHONE_PATTERN = Pattern.compile("\\d{3}-\\d{4}-\\d{4}");
    private static final Pattern ID_CARD_PATTERN = Pattern.compile("\\d{17}[0-9X]");

    /**
     * 监听Kafka主题，处理CRM客户数据
     */
    @KafkaListener(topics = "cdc.crm.customers", groupId = "etl-transform-group")
    public void processCustomerData(String message) {
        try {
            log.debug("Processing customer CDC message: {}", message);

            // 1. 解析CDC消息
            JsonNode cdcEvent = objectMapper.readTree(message);
            String operation = cdcEvent.get("op").asText(); // c=create, u=update, d=delete
            JsonNode afterData = cdcEvent.get("after");

            if (afterData == null || "d".equals(operation)) {
                log.info("Skipping delete operation or null data");
                return;
            }

            // 2. 提取关键字段
            String customerId = afterData.get("customer_id").asText();
            String companyName = afterData.get("company_name").asText();
            String contactEmail = afterData.get("contact_email").asText();
            String contactPhone = afterData.get("contact_phone").asText();
            String businessDescription = afterData.get("business_description").asText();

            // 3. 数据清洗
            companyName = cleanCompanyName(companyName);
            businessDescription = cleanText(businessDescription);

            // 4. 数据脱敏（符合数据保护规范）
            String maskedEmail = maskEmail(contactEmail);
            String maskedPhone = maskPhone(contactPhone);

            // 5. 构建转换后的数据对象
            TransformedCustomerData transformedData = TransformedCustomerData.builder()
                    .customerId(customerId)
                    .companyName(companyName)
                    .contactEmail(maskedEmail)
                    .contactPhone(maskedPhone)
                    .businessDescription(businessDescription)
                    .build();

            // 6. 向量化处理（用于语义检索）
            String textForEmbedding = String.format("%s %s", companyName, businessDescription);
            vectorEmbeddingService.generateAndStoreEmbedding(customerId, textForEmbedding);

            // 7. 存储到数据库
            storeTransformedData(transformedData);

            log.info("Successfully processed customer data: {}", customerId);

        } catch (Exception e) {
            log.error("Failed to process customer CDC message", e);
            // 在生产环境中，这里应该将失败消息发送到死信队列
        }
    }

    /**
     * 监听Kafka主题，处理飞机数据
     */
    @KafkaListener(topics = "cdc.aircraft.inventory", groupId = "etl-transform-group")
    public void processAircraftData(String message) {
        try {
            log.debug("Processing aircraft CDC message: {}", message);

            JsonNode cdcEvent = objectMapper.readTree(message);
            JsonNode afterData = cdcEvent.get("after");

            if (afterData == null) {
                return;
            }

            // 提取飞机关键信息
            String aircraftId = afterData.get("aircraft_id").asText();
            String model = afterData.get("model").asText();
            int manufactureYear = afterData.get("manufacture_year").asInt();
            double flightHours = afterData.get("flight_hours").asDouble();
            String maintenanceHistory = afterData.get("maintenance_history").asText();

            // 构建文本用于向量化
            String textForEmbedding = String.format(
                    "Aircraft Model: %s, Year: %d, Flight Hours: %.2f, Maintenance: %s",
                    model, manufactureYear, flightHours, maintenanceHistory
            );

            // 向量化并存储
            vectorEmbeddingService.generateAndStoreEmbedding(aircraftId, textForEmbedding);

            log.info("Successfully processed aircraft data: {}", aircraftId);

        } catch (Exception e) {
            log.error("Failed to process aircraft CDC message", e);
        }
    }

    /**
     * 清洗公司名称
     */
    private String cleanCompanyName(String name) {
        if (name == null) return "";
        // 移除特殊字符，统一格式
        return name.trim()
                .replaceAll("\\s+", " ")
                .replaceAll("[^a-zA-Z0-9\\s\\u4e00-\\u9fa5]", "");
    }

    /**
     * 清洗文本内容
     */
    private String cleanText(String text) {
        if (text == null) return "";
        return text.trim()
                .replaceAll("\\s+", " ")
                .replaceAll("[\\r\\n]+", " ");
    }

    /**
     * 邮箱脱敏：保留前3位和域名，中间用***替代
     * 例如：john.doe@example.com -> joh***@example.com
     */
    private String maskEmail(String email) {
        if (email == null || email.length() < 5) return "***";
        
        String[] parts = email.split("@");
        if (parts.length != 2) return "***";
        
        String localPart = parts[0];
        String domain = parts[1];
        
        if (localPart.length() <= 3) {
            return "***@" + domain;
        }
        
        return localPart.substring(0, 3) + "***@" + domain;
    }

    /**
     * 电话号码脱敏：保留前3位和后4位，中间用****替代
     * 例如：138-1234-5678 -> 138-****-5678
     */
    private String maskPhone(String phone) {
        if (phone == null || phone.length() < 8) return "***-****-****";
        
        String digitsOnly = phone.replaceAll("[^0-9]", "");
        if (digitsOnly.length() != 11) return "***-****-****";
        
        return digitsOnly.substring(0, 3) + "-****-" + digitsOnly.substring(7);
    }

    /**
     * 存储转换后的数据（简化实现，实际应注入Repository）
     */
    private void storeTransformedData(TransformedCustomerData data) {
        // 这里应该调用Repository保存到PostgreSQL
        log.debug("Storing transformed data: {}", data);
    }

    /**
     * 转换后的客户数据模型
     */
    @lombok.Builder
    @lombok.Data
    private static class TransformedCustomerData {
        private String customerId;
        private String companyName;
        private String contactEmail;
        private String contactPhone;
        private String businessDescription;
    }
}
