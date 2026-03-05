# 医疗ETL系统中间件配置与使用指南

本文档提供了医疗ETL系统所需的所有中间件的详细配置和使用说明。为了简化部署，我们强烈建议使用提供的`docker-compose.yml`文件一键启动所有服务。

## 1. 快速开始：使用Docker Compose一键启动

这是最简单、最推荐的启动方式。它能确保所有中间件的版本和配置都与项目兼容。

### 1.1. 前提条件

- 已安装[Docker](https://docs.docker.com/get-docker/)
- 已安装[Docker Compose](https://docs.docker.com/compose/install/)

### 1.2. 启动步骤

1.  **进入项目根目录**：

    ```bash
    cd /path/to/your/his_etl_project
    ```

2.  **启动所有服务**：

    ```bash
    docker-compose up -d
    ```

    `-d`参数表示在后台运行。首次启动会下载所有镜像，可能需要一些时间。

3.  **检查服务状态**：

    ```bash
    docker-compose ps
    ```

    您应该能看到以下5个服务都处于`Up`状态：

    - `medical_postgres`
    - `medical_redis`
    - `medical_zookeeper`
    - `medical_kafka`
    - `medical_neo4j`

4.  **停止所有服务**：

    ```bash
    docker-compose down
    ```

    这会停止并移除所有容器。数据卷（`postgres_data`, `redis_data`, `neo4j_data`）会保留，下次启动时数据不会丢失。

## 2. 中间件详细配置

以下是每个中间件的详细配置说明，这些配置已在`docker-compose.yml`和`application.yml`中预设好。

### 2.1. PostgreSQL + pgvector

- **用途**：存储结构化数据、向量数据，实现单库闭环的RAG。
- **Docker镜像**：`pgvector/pgvector:pg16`
- **端口**：`5432`
- **数据库名**：`medical_etl`
- **用户名**：`postgres`
- **密码**：`postgres`

#### 2.1.1. 初始化pgvector扩展

使用Docker Compose启动后，pgvector扩展会自动启用。如果手动安装，需要连接到数据库后执行：

```sql
CREATE EXTENSION vector;
```

#### 2.1.2. 应用配置 (`application.yml`)

```yaml
spring:
  datasource:
    url: jdbc:postgresql://localhost:5432/medical_etl
    username: postgres
    password: postgres
```

### 2.2. Redis

- **用途**：缓存热点数据、字典数据、会话信息。
- **Docker镜像**：`redis:7.2-alpine`
- **端口**：`6379`

#### 2.2.1. 应用配置 (`application.yml`)

```yaml
spring:
  redis:
    host: localhost
    port: 6379
```

### 2.3. Apache Kafka

- **用途**：作为系统的数据总线，解耦Extract、Transform、Load三个阶段。
- **Docker镜像**：`confluentinc/cp-kafka:7.5.3` (依赖`confluentinc/cp-zookeeper:7.5.3`)
- **端口**：`9092`

#### 2.3.1. 核心Topic

- `his-cdc-events`：从HIS数据库CDC采集的原始数据
- `fhir-resources`：从FHIR服务器获取的资源
- `unstructured-text`：从OCR、文档解析出的文本
- `transformed-data`：经过脱敏、标准化、向量化后的数据

#### 2.3.2. 应用配置 (`application.yml`)

```yaml
spring:
  kafka:
    bootstrap-servers: localhost:9092
```

### 2.4. Neo4j

- **用途**：构建医疗知识图谱，支持GraphRAG。
- **Docker镜像**：`neo4j:5.15.0`
- **端口**：
  - `7474` (HTTP，用于浏览器访问)
  - `7687` (Bolt，用于驱动连接)
- **用户名**：`neo4j`
- **密码**：`password`

#### 2.4.1. 访问Neo4j浏览器

在浏览器中打开 `http://localhost:7474/`，使用上述用户名和密码登录。

#### 2.4.2. 应用配置 (`application.yml`)

```yaml
medical:
  etl:
    load:
      neo4j:
        uri: bolt://localhost:7687
        username: neo4j
        password: password
```

## 3. 手动安装与配置（不推荐）

如果无法使用Docker，可以参考以下链接手动安装各个中间件：

- **PostgreSQL**: [官方安装指南](https://www.postgresql.org/download/)
- **pgvector**: [GitHub安装指南](https://github.com/pgvector/pgvector)
- **Redis**: [官方安装指南](https://redis.io/docs/getting-started/installation/)
- **Kafka**: [官方快速入门](https://kafka.apache.org/quickstart)
- **Neo4j**: [官方安装指南](https://neo4j.com/docs/operations-manual/current/installation/)

**注意**：手动安装需要确保版本兼容性，并自行修改`application.yml`中的连接信息。

## 4. 总结

| 中间件 | 主要用途 | 端口 | 默认用户名/密码 |
| :--- | :--- | :--- | :--- |
| **PostgreSQL** | 结构化数据、向量存储 | `5432` | `postgres` / `postgres` |
| **Redis** | 缓存 | `6379` | (无) |
| **Kafka** | 数据总线、解耦 | `9092` | (无) |
| **Neo4j** | 知识图谱 | `7474`/`7687` | `neo4j` / `password` |

通过`docker-compose.yml`，您可以快速搭建一个完整的、与本项目完全兼容的开发和测试环境。
