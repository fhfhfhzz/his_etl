package com.aircraft.marketing.dass.sync;

import com.ververica.cdc.connectors.postgres.PostgreSQLSource;
import com.ververica.cdc.debezium.JsonDebeziumDeserializationSchema;
import lombok.extern.slf4j.Slf4j;
import org.apache.flink.api.common.eventtime.WatermarkStrategy;
import org.apache.flink.streaming.api.datastream.DataStream;
import org.apache.flink.streaming.api.environment.StreamExecutionEnvironment;
import org.apache.flink.streaming.connectors.kafka.FlinkKafkaProducer;
import org.apache.flink.streaming.connectors.kafka.KafkaSerializationSchema;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.annotation.Nullable;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

/**
 * Flink CDC服务：实时同步CRM/ERP数据到Kafka
 * 
 * 核心功能：
 * 1. 使用Flink CDC捕获PostgreSQL数据库的变更（INSERT/UPDATE/DELETE）
 * 2. 将变更数据实时推送到Kafka主题
 * 3. 支持断点续传和容错恢复
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@Service
public class FlinkCDCService {

    @Value("${spring.datasource.url}")
    private String databaseUrl;

    @Value("${spring.datasource.username}")
    private String databaseUsername;

    @Value("${spring.datasource.password}")
    private String databasePassword;

    @Value("${spring.kafka.bootstrap-servers}")
    private String kafkaBootstrapServers;

    @Value("${dass.cdc.checkpoint-interval:60000}")
    private Long checkpointInterval;

    /**
     * 启动CDC同步任务
     * 
     * @param sourceTable 源表名称
     * @param kafkaTopic 目标Kafka主题
     */
    public void startCDCSync(String sourceTable, String kafkaTopic) {
        try {
            log.info("Starting CDC sync for table: {} to Kafka topic: {}", sourceTable, kafkaTopic);

            // 1. 创建Flink流处理环境
            StreamExecutionEnvironment env = StreamExecutionEnvironment.getExecutionEnvironment();
            
            // 2. 启用检查点机制，确保容错
            env.enableCheckpointing(checkpointInterval);
            
            // 3. 配置PostgreSQL CDC Source
            var postgresSource = PostgreSQLSource.<String>builder()
                    .hostname(extractHostname(databaseUrl))
                    .port(extractPort(databaseUrl))
                    .database(extractDatabase(databaseUrl))
                    .schemaList("public")
                    .tableList("public." + sourceTable)
                    .username(databaseUsername)
                    .password(databasePassword)
                    .deserializer(new JsonDebeziumDeserializationSchema())
                    .build();

            // 4. 创建数据流
            DataStream<String> cdcStream = env
                    .fromSource(postgresSource, WatermarkStrategy.noWatermarks(), "PostgreSQL CDC Source")
                    .uid("cdc-source-" + sourceTable);

            // 5. 配置Kafka Producer
            Properties kafkaProps = new Properties();
            kafkaProps.setProperty("bootstrap.servers", kafkaBootstrapServers);
            
            FlinkKafkaProducer<String> kafkaProducer = new FlinkKafkaProducer<>(
                    kafkaTopic,
                    new SimpleKafkaSerializationSchema(kafkaTopic),
                    kafkaProps,
                    FlinkKafkaProducer.Semantic.EXACTLY_ONCE
            );

            // 6. 将CDC数据流写入Kafka
            cdcStream.addSink(kafkaProducer)
                    .name("Kafka Sink - " + kafkaTopic)
                    .uid("kafka-sink-" + kafkaTopic);

            // 7. 执行任务
            env.execute("CDC Sync: " + sourceTable + " -> " + kafkaTopic);
            
            log.info("CDC sync task started successfully");

        } catch (Exception e) {
            log.error("Failed to start CDC sync for table: {}", sourceTable, e);
            throw new RuntimeException("CDC sync failed", e);
        }
    }

    /**
     * 从JDBC URL中提取主机名
     */
    private String extractHostname(String jdbcUrl) {
        // jdbc:postgresql://localhost:5432/aircraft_marketing
        String[] parts = jdbcUrl.split("//")[1].split(":");
        return parts[0];
    }

    /**
     * 从JDBC URL中提取端口号
     */
    private int extractPort(String jdbcUrl) {
        String[] parts = jdbcUrl.split("//")[1].split(":");
        String portPart = parts[1].split("/")[0];
        return Integer.parseInt(portPart);
    }

    /**
     * 从JDBC URL中提取数据库名
     */
    private String extractDatabase(String jdbcUrl) {
        String[] parts = jdbcUrl.split("/");
        return parts[parts.length - 1].split("\\?")[0];
    }

    /**
     * 简单的Kafka序列化Schema
     */
    private static class SimpleKafkaSerializationSchema implements KafkaSerializationSchema<String> {
        private final String topic;

        public SimpleKafkaSerializationSchema(String topic) {
            this.topic = topic;
        }

        @Override
        public ProducerRecord<byte[], byte[]> serialize(String element, @Nullable Long timestamp) {
            return new ProducerRecord<>(
                    topic,
                    element.getBytes(StandardCharsets.UTF_8)
            );
        }
    }
}
