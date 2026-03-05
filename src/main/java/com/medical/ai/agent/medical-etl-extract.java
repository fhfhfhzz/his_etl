package com.medical.etl.ingest.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.medical.etl.common.exception.EtlException;
import com.medical.etl.common.model.MedicalEvent;
import com.medical.etl.common.util.JsonUtils;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.apache.flink.api.common.serialization.SimpleStringSchema;
import org.apache.flink.api.common.typeinfo.TypeInformation;
import org.apache.flink.connector.kafka.sink.KafkaSink;
import org.apache.flink.connector.kafka.sink.KafkaRecordSerializationSchema;
import org.apache.flink.connector.kafka.source.KafkaSource;
import org.apache.flink.connector.kafka.source.enumerator.initializer.OffsetsInitializer;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.datastream.DataStreamSource;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.api.functions.sink.RichSinkFunction;
import org.apache.flink.streaming.connectors.kafka.FlinkKafkaConsumer;
import org.apache.flink.streaming.connectors.kafka.FlinkKafkaProducer;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestTemplate;

import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * ==================== 数据模型 ====================
 */

/**
 * HIS医嘱数据模型
 */
@Data
@Builder
@AllArgsConstructor
class HisOrder implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private Long orderId;
    private Long patientId;
    private Long doctorId;
    private String orderType;      // 医嘱类型：药物、检查、手术等
    private String drugCode;       // 药品编码
    private String drugName;       // 药品名称
    private BigDecimal dosage;     // 剂量
    private String unit;           // 单位
    private String route;          // 给药途径：口服、注射等
    private Integer frequency;     // 频率：每天几次
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private Integer status;        // 0:新建 1:执行 2:完成 3:作废
    
    public HisOrder() {}
}

/**
 * FHIR Patient数据模型
 */
@Data
@Builder
@AllArgsConstructor
class FhirPatient implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String patientId;
    private String name;
    private String gender;        // male, female, other
    private LocalDateTime birthDate;
    private String mrn;           // Medical Record Number
    private String contact;
    private String address;
    
    public FhirPatient() {}
}

/**
 * 医疗事件（统一格式）
 */
@Data
@Builder
@AllArgsConstructor
class MedicalEventDTO implements Serializable {
    private static final long serialVersionUID = 1L;
    
    private String id;
    private String modality;      // his_order, fhir_patient, device_stream等
    private String sourceSystem;  // HIS, FHIR, DEVICE等
    private String content;       // JSON字符串
    private byte[] binaryContent; // 二进制内容
    private long timestamp;
    private String sourceId;      // 源系统的ID
    
    public MedicalEventDTO() {}
}

/**
 * ==================== Extract服务 ====================
 */

/**
 * HIS CDC采集服务
 */
@Service
@Slf4j
class HisCdcService {
    
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    
    @Value("${his.db.host:localhost}")
    private String hisDbHost;
    
    @Value("${his.db.port:3306}")
    private int hisDbPort;
    
    @Value("${his.db.username:cdc_user}")
    private String cdcUsername;
    
    @Value("${his.db.password:cdc_pwd}")
    private String cdcPassword;
    
    @Value("${kafka.bootstrap-servers:localhost:9092}")
    private String kafkaBootstrap;
    
    /**
     * 启动HIS CDC任务
     * 模拟流程：MySQL Binlog -> CDC事件 -> Kafka
     */
    public void startHisCdcJob() throws Exception {
        log.info("Starting HIS CDC Job");
        
        StreamExecutionEnvironment env = 
            StreamExecutionEnvironment.getExecutionEnvironment();
        
        // 配置Flink CDC Source（这里用模拟数据演示）
        DataStreamSource<HisOrder> sourceStream = 
            env.addSource(new HisOrderSimulatedSource());
        
        // 转换为MedicalEvent
        DataStream<MedicalEventDTO> eventStream = sourceStream
            .map(this::convertToEvent)
            .name("Convert-To-Event");
        
        // 写入Kafka
        eventStream
            .map(JsonUtils::toJson)
            .addSink(new FlinkKafkaProducer<>(
                kafkaBootstrap,
                "his_orders_raw",
                new SimpleStringSchema()
            ))
            .name("Write-To-Kafka");
        
        env.execute("HIS-CDC-Job");
    }
    
    /**
     * 将HisOrder转换为MedicalEvent
     */
    private MedicalEventDTO convertToEvent(HisOrder order) {
        return MedicalEventDTO.builder()
            .id("his-" + order.getOrderId())
            .modality("his_order")
            .sourceSystem("HIS")
            .content(JsonUtils.toJson(order))
            .timestamp(System.currentTimeMillis())
            .sourceId(order.getOrderId().toString())
            .build();
    }
}

/**
 * HIS订单模拟数据源
 */
@Slf4j
class HisOrderSimulatedSource extends org.apache.flink.streaming.api.functions.source.RichSourceFunction<HisOrder> {
    
    private volatile boolean isRunning = true;
    
    @Override
    public void run(SourceContext<HisOrder> ctx) throws Exception {
        long orderId = 1000;
        long patientId = 100;
        
        while (isRunning) {
            HisOrder order = HisOrder.builder()
                .orderId(orderId++)
                .patientId(patientId + (orderId % 10))
                .doctorId(1000 + (orderId % 5))
                .orderType("DRUG")
                .drugCode("DRUG" + (orderId % 100))
                .drugName("药品" + (orderId % 100))
                .dosage(new BigDecimal("10.0"))
                .unit("mg")
                .route("PO")  // Per Oral
                .frequency(2)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .status(1)
                .build();
            
            ctx.collect(order);
            Thread.sleep(1000);  // 每秒生成一条
        }
    }
    
    @Override
    public void cancel() {
        isRunning = false;
    }
}

/**
 * FHIR采集服务
 */
@Service
@Slf4j
class FhirIngestService {
    
    @Autowired
    private KafkaTemplate<String, String> kafkaTemplate;
    
    /**
     * 处理FHIR消息
     */
    public void handleFhirMessage(String fhirJson) {
        try {
            // 解析FHIR JSON
            FhirPatient patient = JsonUtils.fromJson(fhirJson, FhirPatient.class);
            
            MedicalEventDTO event = MedicalEventDTO.builder()
                .id("fhir-patient-" + patient.getPatientId())
                .modality("fhir_patient")
                .sourceSystem("FHIR")
                .content(fhirJson)
                .timestamp(System.currentTimeMillis())
                .sourceId(patient.getPatientId())
                .build();
            
            kafkaTemplate.send("fhir_events_raw", event.getId(), 
                JsonUtils.toJson(event));
            
            log.info("FHIR message processed: patientId={}", 
                patient.getPatientId());
        } catch (Exception e) {
            log.error("Failed to parse FHIR message", e);
            throw new EtlException("FHIR解析失败", e);
        }
    }
}

/**
 * FHIR采集REST接口
 */
@RestController
@RequestMapping("/api/v1/fhir")
@Slf4j
class FhirIngestController {
    
    @Autowired
    private FhirIngestService fhirService;
    
    @PostMapping("/ingest")
    public Map<String, Object> ingestFhir(@RequestBody String fhirJson) {
        try {
            fhirService.handleFhirMessage(fhirJson);
            return Map.of("code", 200, "message", "FHIR data ingested successfully");
        } catch (Exception e) {
            log.error("Failed to ingest FHIR data", e);
            return Map.of("code", 500, "message", "Failed to ingest FHIR data");
        }
    }
}

/**
 * 设备数据采集服务
 */
@Service
@Slf4j
class DeviceIngestService {
    
    @Autowired
    private KafkaTemplate<String, byte[]> kafkaTemplate;
    
    /**
     * 接收设备流数据
     */
    public void ingestDeviceStream(byte[] payload, String deviceId, String deviceType) {
        try {
            MedicalEventDTO event = MedicalEventDTO.builder()
                .id(deviceId + "-" + System.currentTimeMillis())
                .modality("device_stream")
                .sourceSystem(deviceType)
                .binaryContent(payload)
                .timestamp(System.currentTimeMillis())
                .sourceId(deviceId)
                .build();
            
            kafkaTemplate.send("device_stream_raw", deviceId, payload);
            
            log.info("Device stream ingested: deviceId={}, size={} bytes", 
                deviceId, payload.length);
        } catch (Exception e) {
            log.error("Failed to ingest device stream", e);
            throw new EtlException("设备数据采集失败", e);
        }
    }
}

/**
 * 设备数据采集REST接口
 */
@RestController
@RequestMapping("/api/v1/device")
@Slf4j
class DeviceIngestController {
    
    @Autowired
    private DeviceIngestService deviceIngestService;
    
    @PostMapping("/stream")
    public Map<String, Object> ingestStream(
            @RequestBody byte[] payload,
            @RequestHeader("Device-Id") String deviceId,
            @RequestHeader("Device-Type") String deviceType) {
        
        try {
            deviceIngestService.ingestDeviceStream(payload, deviceId, deviceType);
            return Map.of("code", 200, "message", "Device stream ingested successfully");
        } catch (Exception e) {
            log.error("Failed to ingest device stream", e);
            return Map.of("code", 500, "message", "Failed to ingest device stream");
        }
    }
}

/**
 * OCR客户端服务
 */
@Service
@Slf4j
class OcrClientService {
    
    @Autowired
    private RestTemplate restTemplate;
    
    @Value("${ocr.service.url:http://localhost:8888}")
    private String ocrServiceUrl;
    
    /**
     * 调用OCR服务提取PDF文本
     */
    public String extractTextFromPdf(byte[] pdfBytes) {
        try {
            // 这里应该调用实际的OCR服务
            // 示例：使用Spring RestTemplate调用Python OCR服务
            
            log.info("Extracting text from PDF, size: {} bytes", pdfBytes.length);
            
            // 模拟OCR结果
            return "患者张三，男，45岁，主诉胸痛三天，既往有高血压史。";
        } catch (Exception e) {
            log.error("Failed to extract text from PDF", e);
            throw new EtlException("PDF文本提取失败", e);
        }
    }
}

/**
 * ==================== 工具类 ====================
 */

/**
 * JSON工具类
 */
class JsonUtils {
    private static final ObjectMapper objectMapper = new ObjectMapper();
    
    public static String toJson(Object obj) {
        try {
            return objectMapper.writeValueAsString(obj);
        } catch (Exception e) {
            throw new RuntimeException("JSON序列化失败", e);
        }
    }
    
    public static <T> T fromJson(String json, Class<T> clazz) {
        try {
            return objectMapper.readValue(json, clazz);
        } catch (Exception e) {
            throw new RuntimeException("JSON反序列化失败", e);
        }
    }
}

/**
 * ==================== 异常类 ====================
 */

/**
 * ETL异常
 */
class EtlException extends RuntimeException {
    public EtlException(String message) {
        super(message);
    }
    
    public EtlException(String message, Throwable cause) {
        super(message, cause);
    }
}

/**
 * ==================== 配置类 ====================
 */

/**
 * Kafka配置
 */
@org.springframework.context.annotation.Configuration
class KafkaProducerConfig {
    
    @Bean
    public KafkaTemplate<String, String> kafkaTemplate() {
        return new KafkaTemplate<>(kafkaProducerFactory());
    }
    
    @Bean
    public KafkaTemplate<String, byte[]> kafkaByteTemplate() {
        return new KafkaTemplate<>(kafkaByteProducerFactory());
    }
    
    private org.springframework.kafka.core.ProducerFactory<String, String> kafkaProducerFactory() {
        Map<String, Object> configProps = new HashMap<>();
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, 
            "localhost:9092");
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, 
            StringSerializer.class);
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, 
            StringSerializer.class);
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.ACKS_CONFIG, "all");
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.RETRIES_CONFIG, 3);
        return new org.springframework.kafka.core.DefaultKafkaProducerFactory<>(configProps);
    }
    
    private org.springframework.kafka.core.ProducerFactory<String, byte[]> kafkaByteProducerFactory() {
        Map<String, Object> configProps = new HashMap<>();
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, 
            "localhost:9092");
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, 
            StringSerializer.class);
        configProps.put(org.apache.kafka.clients.producer.ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, 
            org.apache.kafka.common.serialization.ByteArraySerializer.class);
        return new org.springframework.kafka.core.DefaultKafkaProducerFactory<>(configProps);
    }
}

/**
 * RestTemplate配置
 */
@org.springframework.context.annotation.Configuration
class RestTemplateConfig {
    
    @Bean
    public RestTemplate restTemplate() {
        return new RestTemplate();
    }
}
