# 四层配置覆盖机制详解

在企业级应用中，配置管理是一个核心挑战。为了支持不同环境（开发、测试、生产）、不同租户、以及运行时动态调整的需求，我们设计了一套**四层配置覆盖机制**。这个机制确保了配置的灵活性、可维护性和安全性。

## 1. 四层配置的定义与优先级

这四层配置按照从低到高的优先级进行覆盖，即**优先级高的配置会覆盖优先级低的同名配置**。

**优先级从低到高**：

```
┌───────────────────────────────────────────────────────────┐
│  第四层：运行时配置 (最高优先级)                           │
│  (环境变量、命令行参数、配置中心)                          │
└───────────────────────────▲─────────────────────────────────┘
                             │ 覆盖
┌───────────────────────────┴─────────────────────────────────┐
│  第三层：租户配置 (中高优先级)                             │
│  (tenant-{tenant_id}.yml)                                  │
└───────────────────────────▲─────────────────────────────────┘
                             │ 覆盖
┌───────────────────────────┴─────────────────────────────────┐
│  第二层：环境配置 (中低优先级)                             │
│  (application-{env}.yml)                                   │
└───────────────────────────▲─────────────────────────────────┘
                             │ 覆盖
┌───────────────────────────┴─────────────────────────────────┐
│  第一层：全局默认配置 (最低优先级)                         │
│  (application.yml)                                         │
└─────────────────────────────────────────────────────────────┘
```

### 1.1. 第一层：全局默认配置 (application.yml)

- **作用**：提供所有配置项的**默认值**。这些值应该是最通用、最安全的配置，通常用于开发环境。
- **特点**：
  - **完整性**：包含所有可配置的参数。
  - **安全性**：不包含任何生产环境的敏感信息（如密码、密钥）。
  - **稳定性**：作为配置的“基线”，轻易不修改。
- **示例**：
  ```yaml
  medical:
    etl:
      load:
        batch-size: 100
  spring:
    datasource:
      url: jdbc:postgresql://localhost:5432/medical_etl_dev
  ```

### 1.2. 第二层：环境配置 (application-{env}.yml)

- **作用**：为特定环境（如`dev`, `test`, `prod`）提供专属配置。通过Spring Profile激活。
- **特点**：
  - **差异性**：只包含与全局默认配置**不同**的配置项。
  - **环境相关**：如数据库地址、日志级别等。
- **示例** (`application-prod.yml`)：
  ```yaml
  medical:
    etl:
      load:
        batch-size: 1000 # 生产环境使用更大的批处理大小
  spring:
    datasource:
      url: jdbc:postgresql://prod-db-host:5432/medical_etl_prod
  ```

### 1.3. 第三层：租户配置 (tenant-{tenant_id}.yml)

- **作用**：为特定租户提供个性化配置。这对于多租户私有化部署至关重要。
- **特点**：
  - **个性化**：满足不同客户的特殊需求，如不同的脱敏规则、不同的数据源。
  - **动态加载**：应用在启动时或租户请求时动态加载。
- **示例** (`tenant-hospital_001.yml`)：
  ```yaml
  medical:
    etl:
      transform:
        deidentification:
          # 某医院要求更严格的脱敏
          level: strict
      load:
        batch-size: 500 # 该医院数据库性能较差，使用较小的批处理大小
  ```

### 1.4. 第四层：运行时配置 (最高优先级)

- **作用**：在应用启动时或运行时动态注入配置，用于覆盖所有文件配置。这是最灵活、最安全的配置方式。
- **来源**：
  1.  **环境变量**：最适合容器化部署（如Docker、Kubernetes）。
  2.  **命令行参数**：用于临时调试或启动脚本。
  3.  **配置中心**（如Nacos、Spring Cloud Config）：支持运行时动态刷新配置，无需重启应用。
- **特点**：
  - **最高优先级**：覆盖所有文件中的同名配置。
  - **安全性**：用于注入密码、API密钥等敏感信息，避免硬编码在代码或配置文件中。
  - **灵活性**：无需修改代码或文件，即可调整应用行为。
- **示例**：
  - **环境变量**：
    ```bash
    export DB_PASSWORD="my-secret-password"
    export MEDICAL_ETL_LOAD_BATCH-SIZE=2000
    ```
  - **命令行参数**：
    ```bash
    java -jar app.jar --medical.etl.load.batch-size=2000
    ```

## 2. 实际配置参数化示例

让我们以`medical.etl.load.batch-size`这个参数为例，看看在不同层次的配置下，最终生效的值是什么。

### 2.1. 配置文件示例

**1. `application.yml` (全局默认)**
```yaml
medical:
  etl:
    load:
      batch-size: 100
```

**2. `application-prod.yml` (生产环境)**
```yaml
medical:
  etl:
    load:
      batch-size: 1000
```

**3. `tenant-hospital_001.yml` (某医院租户)**
```yaml
medical:
  etl:
    load:
      batch-size: 500
```

### 2.2. 不同场景下的最终生效值

| 场景 | 激活的Profile | 租户 | 运行时配置 | 最终生效的batch-size | 来源 |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **1. 本地开发** | `dev` | (无) | (无) | **100** | 全局默认配置 |
| **2. 生产环境-默认** | `prod` | (无) | (无) | **1000** | 环境配置 |
| **3. 生产环境-租户A** | `prod` | `hospital_001` | (无) | **500** | 租户配置 |
| **4. 生产环境-租户A-临时调整** | `prod` | `hospital_001` | `export MEDICAL_ETL_LOAD_BATCH-SIZE=2000` | **2000** | 运行时配置 |

### 2.3. 示例分析

- **场景1**：在本地开发时，没有激活`prod` Profile，也没有租户和运行时配置，因此使用全局默认值`100`。
- **场景2**：在生产环境，激活了`prod` Profile，`application-prod.yml`中的`1000`覆盖了全局默认的`100`。
- **场景3**：在生产环境，且当前请求的租户是`hospital_001`，`tenant-hospital_001.yml`中的`500`覆盖了环境配置的`1000`。
- **场景4**：在场景3的基础上，运维人员通过环境变量临时调整了参数，环境变量的优先级最高，因此最终生效的值是`2000`。

## 3. 在Spring Boot中的实现

Spring Boot天然支持这种分层配置机制。

### 3.1. 激活Profile

在`application.yml`或环境变量中设置：
```yaml
spring:
  profiles:
    active: prod
```

### 3.2. 加载租户配置

需要自定义`PropertySourceLocator`来动态加载租户配置文件。

```java
@Configuration
public class TenantPropertySourceLocator implements PropertySourceLocator {

    @Override
    public PropertySource<?> locate(Environment environment) {
        // 1. 从当前请求上下文中获取tenant_id
        String tenantId = TenantContext.getCurrentTenant();
        
        if (tenantId != null) {
            String configPath = "classpath:/config/tenants/tenant-" + tenantId + ".yml";
            Resource resource = new DefaultResourceLoader().getResource(configPath);
            
            if (resource.exists()) {
                try {
                    YamlPropertySourceLoader loader = new YamlPropertySourceLoader();
                    List<PropertySource<?>> sources = loader.load("tenant-config", resource);
                    // 返回第一个，因为我们只有一个文件
                    return sources.get(0);
                } catch (IOException e) {
                    // log error
                }
            }
        }
        return null;
    }
}
```

### 3.3. 绑定配置

使用`@ConfigurationProperties`注解将配置绑定到Java对象。

```java
@Configuration
@ConfigurationProperties(prefix = "medical.etl.load")
public class EtlLoadProperties {
    private int batchSize = 100; // 默认值
    // getters and setters
}
```

## 4. 总结

四层配置覆盖机制提供了一个强大而灵活的配置管理方案：

- **全局默认配置**：保证了系统的完整性和基础功能。
- **环境配置**：适配了不同环境的差异。
- **租户配置**：满足了客户的个性化需求。
- **运行时配置**：提供了最高的灵活性和安全性。

这种设计是构建可维护、可扩展、安全的企业级应用的关键实践。
