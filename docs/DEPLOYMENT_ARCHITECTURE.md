# 医疗ETL系统企业级部署架构设计

本文档详细阐述了医疗ETL系统的企业级部署架构，包括多租户设计、私有化部署方案、配置参数化、自动化部署和监控告警等关键内容。

## 1. 多租户架构设计

医疗行业的私有化部署通常面临多家医院、多个科室的隔离需求。我们采用**混合隔离模型**，在数据层和应用层实现多租户支持。

### 1.1. 租户隔离策略

我们提供三种隔离级别，客户可根据需求选择：

| 隔离级别 | 数据库 | 应用实例 | 适用场景 | 成本 |
| :--- | :--- | :--- | :--- | :--- |
| **L1: 共享数据库** | 共享（Schema隔离） | 共享 | 小型医院、科室级 | 低 |
| **L2: 独立数据库** | 独立 | 共享 | 中型医院、集团内部 | 中 |
| **L3: 完全隔离** | 独立 | 独立 | 大型医院、监管要求高 | 高 |

### 1.2. 租户识别与路由

#### 1.2.1. 租户标识设计

每个租户拥有唯一的`tenant_id`，通过以下方式传递：

- **HTTP Header**: `X-Tenant-ID: hospital_001`
- **JWT Token**: 在认证令牌中嵌入租户信息
- **数据库字段**: 所有业务表增加`tenant_id`字段

#### 1.2.2. 数据隔离实现

**方案一：Schema隔离（L1级别）**

```sql
-- 为每个租户创建独立Schema
CREATE SCHEMA hospital_001;
CREATE SCHEMA hospital_002;

-- 应用层动态切换Schema
SET search_path TO hospital_001;
```

**方案二：数据库隔离（L2级别）**

```yaml
# 租户数据源配置
tenants:
  - id: hospital_001
    datasource:
      url: jdbc:postgresql://localhost:5432/hospital_001_db
      username: hospital_001_user
      password: ${HOSPITAL_001_DB_PASSWORD}
  - id: hospital_002
    datasource:
      url: jdbc:postgresql://localhost:5432/hospital_002_db
      username: hospital_002_user
      password: ${HOSPITAL_002_DB_PASSWORD}
```

**方案三：完全隔离（L3级别）**

每个租户独立部署一套完整的系统，包括应用、数据库、中间件。

### 1.3. 租户管理API

系统提供租户管理接口，支持动态增加、删除租户：

```java
@RestController
@RequestMapping("/admin/tenants")
public class TenantManagementController {
    
    @PostMapping
    public ResponseEntity<Tenant> createTenant(@RequestBody TenantCreateRequest request) {
        // 1. 创建租户记录
        // 2. 初始化租户数据库/Schema
        // 3. 配置租户专属资源（Kafka Topic、Redis DB等）
        // 4. 返回租户信息和访问凭证
    }
    
    @DeleteMapping("/{tenantId}")
    public ResponseEntity<Void> deleteTenant(@PathVariable String tenantId) {
        // 1. 归档租户数据
        // 2. 清理租户资源
        // 3. 删除租户记录
    }
}
```

## 2. 私有化部署架构

医疗行业的私有化部署需要考虑客户的网络环境、安全要求和运维能力。我们提供三种部署模式。

### 2.1. 部署模式对比

| 部署模式 | 部署位置 | 网络要求 | 运维责任 | 适用场景 |
| :--- | :--- | :--- | :--- | :--- |
| **云端SaaS** | 公有云 | 互联网访问 | 我方 | 小型医院、快速上线 |
| **混合云** | 公有云+客户机房 | VPN/专线 | 共同 | 中型医院、数据敏感 |
| **纯私有化** | 客户机房 | 内网隔离 | 客户 | 大型医院、三甲医院 |

### 2.2. 纯私有化部署架构

这是最常见的医疗行业部署模式，系统完全部署在客户的内网环境中。

#### 2.2.1. 物理架构

```
┌─────────────────────────────────────────────────────────────┐
│                      客户数据中心                            │
│  ┌───────────────────────────────────────────────────────┐  │
│  │  DMZ区（对外服务）                                     │  │
│  │  ┌─────────┐  ┌─────────┐  ┌─────────┐               │  │
│  │  │ Nginx   │  │ Nginx   │  │ Nginx   │               │  │
│  │  │ (LB)    │  │ (LB)    │  │ (LB)    │               │  │
│  │  └────┬────┘  └────┬────┘  └────┬────┘               │  │
│  └───────┼───────────┼────────────┼──────────────────────┘  │
│          │           │            │                          │
│  ┌───────┼───────────┼────────────┼──────────────────────┐  │
│  │  应用区（核心业务）│            │                       │  │
│  │  ┌───▼────┐  ┌───▼────┐  ┌───▼────┐                  │  │
│  │  │ App    │  │ App    │  │ App    │                  │  │
│  │  │ Node 1 │  │ Node 2 │  │ Node 3 │                  │  │
│  │  └───┬────┘  └───┬────┘  └───┬────┘                  │  │
│  └──────┼───────────┼────────────┼──────────────────────┘  │
│         │           │            │                          │
│  ┌──────┼───────────┼────────────┼──────────────────────┐  │
│  │  数据区（存储与中间件）         │                       │  │
│  │  ┌──▼───┐  ┌────▼───┐  ┌─────▼──┐  ┌──────────┐     │  │
│  │  │ PG   │  │ Redis  │  │ Kafka  │  │  Neo4j   │     │  │
│  │  │Master│  │Sentinel│  │Cluster │  │  Cluster │     │  │
│  │  └──┬───┘  └────────┘  └────────┘  └──────────┘     │  │
│  │  ┌──▼───┐                                            │  │
│  │  │ PG   │                                            │  │
│  │  │Slave │                                            │  │
│  │  └──────┘                                            │  │
│  └─────────────────────────────────────────────────────┘  │
│                                                             │
│  ┌─────────────────────────────────────────────────────┐  │
│  │  监控区（可观测性）                                  │  │
│  │  ┌──────────┐  ┌──────────┐  ┌──────────┐          │  │
│  │  │Prometheus│  │ Grafana  │  │   ELK    │          │  │
│  │  └──────────┘  └──────────┘  └──────────┘          │  │
│  └─────────────────────────────────────────────────────┘  │
└─────────────────────────────────────────────────────────────┘
```

#### 2.2.2. 高可用设计

- **应用层**：至少3个节点，通过Nginx负载均衡
- **数据库**：PostgreSQL主从复制，PgPool-II实现读写分离和故障切换
- **缓存**：Redis Sentinel模式，3个Sentinel节点监控
- **消息队列**：Kafka集群，3个Broker节点
- **图数据库**：Neo4j集群（企业版），主从复制

### 2.3. 资源规格建议

| 组件 | 最小配置 | 推荐配置 | 高负载配置 |
| :--- | :--- | :--- | :--- |
| **应用节点** | 4C8G | 8C16G | 16C32G |
| **PostgreSQL** | 8C16G | 16C32G | 32C64G |
| **Redis** | 2C4G | 4C8G | 8C16G |
| **Kafka** | 4C8G | 8C16G | 16C32G |
| **Neo4j** | 4C8G | 8C16G | 16C32G |

## 3. 配置参数化设计

为了支持不同客户的个性化需求，系统采用多层次的配置参数化策略。

### 3.1. 配置层次结构

```
全局默认配置 (application.yml)
    ↓ 覆盖
环境配置 (application-{env}.yml)
    ↓ 覆盖
租户配置 (tenant-{tenant_id}.yml)
    ↓ 覆盖
运行时配置 (配置中心/环境变量)
```

### 3.2. 关键配置项

#### 3.2.1. 数据源配置

```yaml
# 支持环境变量覆盖
spring:
  datasource:
    url: ${DB_URL:jdbc:postgresql://localhost:5432/medical_etl}
    username: ${DB_USERNAME:postgres}
    password: ${DB_PASSWORD}
    hikari:
      maximum-pool-size: ${DB_POOL_MAX_SIZE:20}
      minimum-idle: ${DB_POOL_MIN_IDLE:5}
```

#### 3.2.2. ETL配置

```yaml
medical:
  etl:
    extract:
      cdc:
        database-list: ${CDC_DATABASE_LIST:his_db}
        table-list: ${CDC_TABLE_LIST:patient,diagnosis,treatment}
        snapshot-mode: ${CDC_SNAPSHOT_MODE:initial}
    transform:
      deidentification:
        enabled: ${DEIDENTIFICATION_ENABLED:true}
        salt: ${DEIDENTIFICATION_SALT}
      chunking:
        max-chunk-size: ${CHUNKING_MAX_SIZE:512}
    load:
      batch-size: ${LOAD_BATCH_SIZE:1000}
```

### 3.3. 配置中心集成（可选）

对于大规模部署，建议集成配置中心（如Spring Cloud Config、Nacos）：

```yaml
spring:
  cloud:
    config:
      uri: ${CONFIG_SERVER_URI:http://localhost:8888}
      name: medical-etl
      profile: ${SPRING_PROFILES_ACTIVE:prod}
```

## 4. 自动化部署方案

我们提供基于Ansible和Kubernetes两种自动化部署方案。

### 4.1. 方案对比

| 方案 | 适用场景 | 复杂度 | 运维要求 |
| :--- | :--- | :--- | :--- |
| **Ansible** | 传统虚拟机/物理机 | 低 | 低 |
| **Kubernetes** | 容器化环境 | 高 | 高 |

### 4.2. Ansible部署方案（推荐用于私有化）

详见`deploy/ansible/README.md`和相关Playbook。

### 4.3. Kubernetes部署方案（推荐用于云端）

详见`deploy/kubernetes/README.md`和相关Helm Charts。

## 5. 监控告警设计

完善的监控告警是生产环境稳定运行的保障。

### 5.1. 监控指标体系

#### 5.1.1. 基础设施监控

- **主机监控**：CPU、内存、磁盘、网络（通过Node Exporter）
- **容器监控**：容器资源使用、重启次数（通过cAdvisor）

#### 5.1.2. 中间件监控

- **PostgreSQL**：连接数、QPS、慢查询、主从延迟
- **Redis**：命中率、内存使用、连接数
- **Kafka**：消息积压、消费延迟、分区状态
- **Neo4j**：查询性能、存储使用

#### 5.1.3. 应用监控

- **业务指标**：
  - ETL吞吐量（records/sec）
  - 数据处理延迟（P50/P95/P99）
  - 任务成功率
  - AI Agent响应时间
  
- **技术指标**：
  - JVM堆内存、GC时间
  - HTTP请求QPS、错误率
  - 数据库连接池状态
  - 线程池队列长度

### 5.2. 告警规则

#### 5.2.1. 告警级别

| 级别 | 含义 | 响应时间 | 通知方式 |
| :--- | :--- | :--- | :--- |
| **P0-致命** | 服务不可用 | 立即 | 电话+短信+邮件 |
| **P1-严重** | 核心功能异常 | 15分钟内 | 短信+邮件 |
| **P2-警告** | 性能下降 | 1小时内 | 邮件 |
| **P3-提示** | 资源预警 | 工作时间处理 | 邮件 |

#### 5.2.2. 关键告警规则示例

```yaml
# Prometheus告警规则
groups:
  - name: medical_etl_alerts
    rules:
      # P0: 应用不可用
      - alert: ApplicationDown
        expr: up{job="medical-etl"} == 0
        for: 1m
        labels:
          severity: critical
        annotations:
          summary: "Medical ETL application is down"
      
      # P1: ETL任务失败率过高
      - alert: HighETLFailureRate
        expr: rate(etl_job_failed_total[5m]) / rate(etl_job_total[5m]) > 0.05
        for: 5m
        labels:
          severity: warning
        annotations:
          summary: "ETL job failure rate > 5%"
      
      # P1: Kafka消息积压
      - alert: KafkaConsumerLag
        expr: kafka_consumer_lag > 10000
        for: 10m
        labels:
          severity: warning
        annotations:
          summary: "Kafka consumer lag > 10000 messages"
      
      # P2: 数据库连接池不足
      - alert: DatabaseConnectionPoolLow
        expr: hikaricp_connections_active / hikaricp_connections_max > 0.8
        for: 5m
        labels:
          severity: info
        annotations:
          summary: "Database connection pool usage > 80%"
```

### 5.3. 监控工具栈

- **Prometheus**: 指标采集和存储
- **Grafana**: 可视化仪表盘
- **Alertmanager**: 告警路由和通知
- **ELK Stack**: 日志聚合和分析
- **Jaeger**: 分布式链路追踪

详细配置见`deploy/monitoring/`目录。

## 6. 部署检查清单

在正式上线前，请确保完成以下检查：

### 6.1. 环境检查

- [ ] 服务器资源满足最低要求
- [ ] 网络连通性测试通过
- [ ] 防火墙规则已配置
- [ ] 时间同步服务（NTP）已配置

### 6.2. 中间件检查

- [ ] PostgreSQL主从复制正常
- [ ] Redis Sentinel模式正常
- [ ] Kafka集群状态健康
- [ ] Neo4j集群状态健康

### 6.3. 应用检查

- [ ] 应用健康检查接口返回正常
- [ ] 数据库连接池正常
- [ ] Kafka生产者和消费者正常
- [ ] 日志输出正常

### 6.4. 监控检查

- [ ] Prometheus能采集到所有指标
- [ ] Grafana仪表盘显示正常
- [ ] 告警规则已配置并测试
- [ ] 告警通知渠道已验证

### 6.5. 安全检查

- [ ] 所有默认密码已修改
- [ ] SSL/TLS证书已配置
- [ ] 敏感配置已加密存储
- [ ] 访问控制策略已配置

## 7. 总结

本文档提供了医疗ETL系统的完整企业级部署方案。通过多租户架构、灵活的私有化部署模式、全面的配置参数化、自动化部署脚本和完善的监控告警，系统能够满足不同规模医疗机构的部署需求，并确保生产环境的稳定运行。

详细的部署脚本和配置文件请参考`deploy/`目录。
