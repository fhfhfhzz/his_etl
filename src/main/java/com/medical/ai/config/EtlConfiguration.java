package com.medical.ai.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * ETL System Configuration
 * 
 * <p>Configures the core components of the ETL system including:
 * <ul>
 *   <li>Thread pools for async processing</li>
 *   <li>Extract, Transform, Load configurations</li>
 *   <li>Data quality validation rules</li>
 * </ul>
 * 
 * @author Medical AI Team
 */
@Configuration
public class EtlConfiguration {

    /**
     * Configure async executor for ETL tasks
     */
    @Bean(name = "etlTaskExecutor")
    public Executor etlTaskExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(10);
        executor.setMaxPoolSize(50);
        executor.setQueueCapacity(500);
        executor.setThreadNamePrefix("etl-task-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(60);
        executor.initialize();
        return executor;
    }

    /**
     * Extract configuration properties
     */
    @Bean
    @ConfigurationProperties(prefix = "medical.etl.extract")
    public ExtractConfig extractConfig() {
        return new ExtractConfig();
    }

    /**
     * Transform configuration properties
     */
    @Bean
    @ConfigurationProperties(prefix = "medical.etl.transform")
    public TransformConfig transformConfig() {
        return new TransformConfig();
    }

    /**
     * Load configuration properties
     */
    @Bean
    @ConfigurationProperties(prefix = "medical.etl.load")
    public LoadConfig loadConfig() {
        return new LoadConfig();
    }

    /**
     * Extract Configuration Properties
     */
    public static class ExtractConfig {
        private FlinkConfig flink = new FlinkConfig();
        private CdcConfig cdc = new CdcConfig();
        private FhirConfig fhir = new FhirConfig();

        // Getters and setters
        public FlinkConfig getFlink() { return flink; }
        public void setFlink(FlinkConfig flink) { this.flink = flink; }
        public CdcConfig getCdc() { return cdc; }
        public void setCdc(CdcConfig cdc) { this.cdc = cdc; }
        public FhirConfig getFhir() { return fhir; }
        public void setFhir(FhirConfig fhir) { this.fhir = fhir; }

        public static class FlinkConfig {
            private long checkpointInterval = 60000;
            private long checkpointTimeout = 600000;
            private int maxConcurrentCheckpoints = 1;

            public long getCheckpointInterval() { return checkpointInterval; }
            public void setCheckpointInterval(long checkpointInterval) { 
                this.checkpointInterval = checkpointInterval; 
            }
            public long getCheckpointTimeout() { return checkpointTimeout; }
            public void setCheckpointTimeout(long checkpointTimeout) { 
                this.checkpointTimeout = checkpointTimeout; 
            }
            public int getMaxConcurrentCheckpoints() { return maxConcurrentCheckpoints; }
            public void setMaxConcurrentCheckpoints(int maxConcurrentCheckpoints) { 
                this.maxConcurrentCheckpoints = maxConcurrentCheckpoints; 
            }
        }

        public static class CdcConfig {
            private String databaseList;
            private String tableList;
            private String snapshotMode = "initial";

            public String getDatabaseList() { return databaseList; }
            public void setDatabaseList(String databaseList) { this.databaseList = databaseList; }
            public String getTableList() { return tableList; }
            public void setTableList(String tableList) { this.tableList = tableList; }
            public String getSnapshotMode() { return snapshotMode; }
            public void setSnapshotMode(String snapshotMode) { this.snapshotMode = snapshotMode; }
        }

        public static class FhirConfig {
            private String serverUrl;
            private int connectionTimeout = 30000;
            private int socketTimeout = 60000;

            public String getServerUrl() { return serverUrl; }
            public void setServerUrl(String serverUrl) { this.serverUrl = serverUrl; }
            public int getConnectionTimeout() { return connectionTimeout; }
            public void setConnectionTimeout(int connectionTimeout) { 
                this.connectionTimeout = connectionTimeout; 
            }
            public int getSocketTimeout() { return socketTimeout; }
            public void setSocketTimeout(int socketTimeout) { this.socketTimeout = socketTimeout; }
        }
    }

    /**
     * Transform Configuration Properties
     */
    public static class TransformConfig {
        private DeidentificationConfig deidentification = new DeidentificationConfig();
        private Icd10Config icd10 = new Icd10Config();
        private ChunkingConfig chunking = new ChunkingConfig();
        private EmbeddingConfig embedding = new EmbeddingConfig();

        // Getters and setters
        public DeidentificationConfig getDeidentification() { return deidentification; }
        public void setDeidentification(DeidentificationConfig deidentification) { 
            this.deidentification = deidentification; 
        }
        public Icd10Config getIcd10() { return icd10; }
        public void setIcd10(Icd10Config icd10) { this.icd10 = icd10; }
        public ChunkingConfig getChunking() { return chunking; }
        public void setChunking(ChunkingConfig chunking) { this.chunking = chunking; }
        public EmbeddingConfig getEmbedding() { return embedding; }
        public void setEmbedding(EmbeddingConfig embedding) { this.embedding = embedding; }

        public static class DeidentificationConfig {
            private boolean enabled = true;
            private String standard = "YD/T 6184-2024";
            private String hashAlgorithm = "SHA-256";
            private String salt;

            public boolean isEnabled() { return enabled; }
            public void setEnabled(boolean enabled) { this.enabled = enabled; }
            public String getStandard() { return standard; }
            public void setStandard(String standard) { this.standard = standard; }
            public String getHashAlgorithm() { return hashAlgorithm; }
            public void setHashAlgorithm(String hashAlgorithm) { this.hashAlgorithm = hashAlgorithm; }
            public String getSalt() { return salt; }
            public void setSalt(String salt) { this.salt = salt; }
        }

        public static class Icd10Config {
            private String dictionaryPath;
            private double fuzzyMatchThreshold = 0.85;

            public String getDictionaryPath() { return dictionaryPath; }
            public void setDictionaryPath(String dictionaryPath) { 
                this.dictionaryPath = dictionaryPath; 
            }
            public double getFuzzyMatchThreshold() { return fuzzyMatchThreshold; }
            public void setFuzzyMatchThreshold(double fuzzyMatchThreshold) { 
                this.fuzzyMatchThreshold = fuzzyMatchThreshold; 
            }
        }

        public static class ChunkingConfig {
            private String strategy = "semantic";
            private int maxChunkSize = 512;
            private int overlap = 50;

            public String getStrategy() { return strategy; }
            public void setStrategy(String strategy) { this.strategy = strategy; }
            public int getMaxChunkSize() { return maxChunkSize; }
            public void setMaxChunkSize(int maxChunkSize) { this.maxChunkSize = maxChunkSize; }
            public int getOverlap() { return overlap; }
            public void setOverlap(int overlap) { this.overlap = overlap; }
        }

        public static class EmbeddingConfig {
            private String model = "text-embedding-ada-002";
            private int dimension = 768;
            private int batchSize = 100;

            public String getModel() { return model; }
            public void setModel(String model) { this.model = model; }
            public int getDimension() { return dimension; }
            public void setDimension(int dimension) { this.dimension = dimension; }
            public int getBatchSize() { return batchSize; }
            public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        }
    }

    /**
     * Load Configuration Properties
     */
    public static class LoadConfig {
        private PgvectorConfig pgvector = new PgvectorConfig();
        private Neo4jConfig neo4j = new Neo4jConfig();
        private int batchSize = 1000;
        private int retryAttempts = 3;
        private long retryDelay = 1000;

        // Getters and setters
        public PgvectorConfig getPgvector() { return pgvector; }
        public void setPgvector(PgvectorConfig pgvector) { this.pgvector = pgvector; }
        public Neo4jConfig getNeo4j() { return neo4j; }
        public void setNeo4j(Neo4jConfig neo4j) { this.neo4j = neo4j; }
        public int getBatchSize() { return batchSize; }
        public void setBatchSize(int batchSize) { this.batchSize = batchSize; }
        public int getRetryAttempts() { return retryAttempts; }
        public void setRetryAttempts(int retryAttempts) { this.retryAttempts = retryAttempts; }
        public long getRetryDelay() { return retryDelay; }
        public void setRetryDelay(long retryDelay) { this.retryDelay = retryDelay; }

        public static class PgvectorConfig {
            private String indexType = "ivfflat";
            private int lists = 100;
            private String distanceMetric = "cosine";

            public String getIndexType() { return indexType; }
            public void setIndexType(String indexType) { this.indexType = indexType; }
            public int getLists() { return lists; }
            public void setLists(int lists) { this.lists = lists; }
            public String getDistanceMetric() { return distanceMetric; }
            public void setDistanceMetric(String distanceMetric) { 
                this.distanceMetric = distanceMetric; 
            }
        }

        public static class Neo4jConfig {
            private String uri;
            private String username;
            private String password;

            public String getUri() { return uri; }
            public void setUri(String uri) { this.uri = uri; }
            public String getUsername() { return username; }
            public void setUsername(String username) { this.username = username; }
            public String getPassword() { return password; }
            public void setPassword(String password) { this.password = password; }
        }
    }
}
