# Aircraft Marketing Center - API测试指南

## 目录

1. [快速测试](#快速测试)
2. [完整测试用例](#完整测试用例)
3. [预期响应示例](#预期响应示例)
4. [错误处理测试](#错误处理测试)
5. [性能测试](#性能测试)

---

## 快速测试

### 1. 健康检查

**请求**：
```bash
curl -X GET http://localhost:8080/api/marketing/health
```

**预期响应**：
```
Aircraft Marketing Center is running
```

**HTTP状态码**：`200 OK`

---

## 完整测试用例

### 测试用例 1：标准营销决策分析

#### 场景描述
为一架2015年的波音737-800寻找亚太地区的最佳买家

#### 请求

**HTTP方法**：`POST`  
**URL**：`http://localhost:8080/api/marketing/analyze`  
**Content-Type**：`application/json`

**请求体**：
```json
{
  "aircraftId": "AC001",
  "aircraftModel": "Boeing 737-800",
  "manufactureYear": 2015,
  "flightHours": 25000,
  "targetRegion": "Asia-Pacific",
  "businessGoal": "Find the best buyer for this aircraft with optimal pricing strategy"
}
```

**curl命令**：
```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC001",
    "aircraftModel": "Boeing 737-800",
    "manufactureYear": 2015,
    "flightHours": 25000,
    "targetRegion": "Asia-Pacific",
    "businessGoal": "Find the best buyer for this aircraft with optimal pricing strategy"
  }'
```

#### 预期响应

**HTTP状态码**：`200 OK`

**响应体**：
```json
{
  "aircraftId": "AC001",
  "recommendedCustomer": {
    "customerId": "CUST002",
    "companyName": "南方航空",
    "region": "Asia-Pacific",
    "fleetSize": 420,
    "annualRevenue": 18000.0,
    "currentFleet": [
      "Boeing 737",
      "Boeing 787"
    ],
    "recentActivity": "Recently retired 10 older aircraft",
    "financialHealth": "Strong",
    "potentialScore": 89.5,
    "reasoning": "评分依据：财务实力雄厚；大型航空公司，机队规模大；已有同类机型，维护成本低；近期表现出购买意向。"
  },
  "valuationRange": {
    "minValue": 40.5,
    "maxValue": 49.5
  },
  "marketTrend": "Growing - 市场增长中",
  "strategyRecommendation": "Based on comprehensive analysis from our expert agents:\n\n**Recommended Strategy**: Strongly pursue this deal. The target aircraft is well-positioned in a growing market with strong buyer demand.\n\n**Target Customer**: 南方航空 (China Southern Airlines) is the optimal buyer with a potential score of 89.5/100. They have:\n- Strong financial health with $18B annual revenue\n- Large fleet of 420 aircraft showing scale and purchasing power\n- Existing Boeing 737 fleet ensuring operational compatibility\n- Recent retirement of 10 older aircraft indicating fleet renewal plans\n\n**Pricing Strategy**: \n- Recommended asking price: $45M (mid-range)\n- Negotiation range: $40.5M - $49.5M\n- Market position: Premium pricing justified by aircraft condition and market demand\n\n**Risk Assessment**:\n- Low risk: Strong buyer financials and market fundamentals\n- Moderate risk: Global economic uncertainty may affect timeline\n- Mitigation: Prepare alternative buyers (东方航空, 春秋航空) as backup options\n\n**Action Plan**:\n1. Initiate contact with 南方航空 procurement team within 48 hours\n2. Prepare detailed aircraft dossier including maintenance records and valuation report\n3. Schedule site inspection within 2 weeks\n4. Target LOI (Letter of Intent) within 30 days\n5. Projected deal closure: 90-120 days",
  "confidenceScore": 0.87,
  "generatedAt": "2026-01-21T15:30:45"
}
```

---

### 测试用例 2：新机型营销分析

#### 场景描述
为一架2020年的空客A350寻找欧洲地区的买家

#### 请求

```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC002",
    "aircraftModel": "Airbus A350-900",
    "manufactureYear": 2020,
    "flightHours": 8000,
    "targetRegion": "Europe",
    "businessGoal": "Identify premium buyers for this nearly-new wide-body aircraft"
  }'
```

#### 预期响应

```json
{
  "aircraftId": "AC002",
  "recommendedCustomer": {
    "customerId": "CUST101",
    "companyName": "Lufthansa",
    "region": "Europe",
    "fleetSize": 280,
    "annualRevenue": 32000.0,
    "currentFleet": [
      "Airbus A350",
      "Boeing 747",
      "Airbus A380"
    ],
    "recentActivity": "Expanding long-haul routes to Asia",
    "financialHealth": "Strong",
    "potentialScore": 92.3,
    "reasoning": "评分依据：欧洲顶级航空公司；财务实力极强；已有A350机队，运营经验丰富；正在扩展长途航线。"
  },
  "valuationRange": {
    "minValue": 135.0,
    "maxValue": 165.0
  },
  "marketTrend": "Growing - 市场增长中",
  "strategyRecommendation": "Premium aircraft with excellent market positioning...",
  "confidenceScore": 0.92,
  "generatedAt": "2026-01-21T15:35:20"
}
```

---

### 测试用例 3：老旧机型处置

#### 场景描述
为一架2005年的波音737-700寻找买家（高飞行小时数）

#### 请求

```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC003",
    "aircraftModel": "Boeing 737-700",
    "manufactureYear": 2005,
    "flightHours": 65000,
    "targetRegion": "Latin America",
    "businessGoal": "Find value-oriented buyers or consider part-out options"
  }'
```

#### 预期响应

```json
{
  "aircraftId": "AC003",
  "recommendedCustomer": {
    "customerId": "CUST201",
    "companyName": "Gol Linhas Aéreas",
    "region": "Latin America",
    "fleetSize": 135,
    "annualRevenue": 3200.0,
    "currentFleet": [
      "Boeing 737-700",
      "Boeing 737-800"
    ],
    "recentActivity": "Seeking cost-effective fleet expansion",
    "financialHealth": "Moderate",
    "potentialScore": 68.5,
    "reasoning": "评分依据：区域性航空公司；已有同类机型；成本敏感型买家；适合老旧机型。"
  },
  "valuationRange": {
    "minValue": 8.5,
    "maxValue": 12.5
  },
  "marketTrend": "Stable - 市场稳定",
  "strategyRecommendation": "Mature aircraft with limited market appeal. Recommend value-based pricing strategy...",
  "confidenceScore": 0.68,
  "generatedAt": "2026-01-21T15:40:10"
}
```

---

## 错误处理测试

### 测试用例 4：缺少必填字段

#### 请求

```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC004",
    "aircraftModel": "Boeing 777-300ER"
  }'
```

#### 预期响应

**HTTP状态码**：`400 Bad Request`

```json
{
  "timestamp": "2026-01-21T15:45:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Required fields missing: manufactureYear, flightHours, targetRegion, businessGoal",
  "path": "/api/marketing/analyze"
}
```

---

### 测试用例 5：无效的数据类型

#### 请求

```bash
curl -X POST http://localhost:8080/api/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC005",
    "aircraftModel": "Boeing 787-9",
    "manufactureYear": "twenty-twenty",
    "flightHours": "many",
    "targetRegion": "Asia-Pacific",
    "businessGoal": "Find buyer"
  }'
```

#### 预期响应

**HTTP状态码**：`400 Bad Request`

```json
{
  "timestamp": "2026-01-21T15:50:00",
  "status": 400,
  "error": "Bad Request",
  "message": "Invalid data type for field 'manufactureYear': expected integer, got string",
  "path": "/api/marketing/analyze"
}
```

---

### 测试用例 6：服务不可用

#### 场景描述
当依赖服务（如OpenAI API）不可用时

#### 预期响应

**HTTP状态码**：`500 Internal Server Error`

```json
{
  "timestamp": "2026-01-21T15:55:00",
  "status": 500,
  "error": "Internal Server Error",
  "message": "Marketing strategy execution failed: Unable to connect to AI service",
  "path": "/api/marketing/analyze"
}
```

---

## 性能测试

### 测试用例 7：并发请求测试

使用Apache Bench进行并发测试：

```bash
# 安装Apache Bench
sudo apt-get install apache2-utils

# 创建测试数据文件
cat > test-payload.json << EOF
{
  "aircraftId": "AC_PERF_TEST",
  "aircraftModel": "Boeing 737-800",
  "manufactureYear": 2015,
  "flightHours": 25000,
  "targetRegion": "Asia-Pacific",
  "businessGoal": "Performance testing"
}
EOF

# 执行并发测试：100个请求，10个并发
ab -n 100 -c 10 -p test-payload.json -T application/json \
   http://localhost:8080/api/marketing/analyze
```

**预期性能指标**：
- 平均响应时间：< 5秒
- 95%请求响应时间：< 8秒
- 成功率：> 99%
- 吞吐量：> 2 requests/second

---

## 响应字段说明

| 字段 | 类型 | 说明 |
|------|------|------|
| `aircraftId` | String | 飞机唯一标识符 |
| `recommendedCustomer` | Object | 推荐的目标客户 |
| `recommendedCustomer.customerId` | String | 客户ID |
| `recommendedCustomer.companyName` | String | 公司名称 |
| `recommendedCustomer.potentialScore` | Double | 潜力评分（0-100） |
| `recommendedCustomer.reasoning` | String | 评分推理依据 |
| `valuationRange` | Object | 估值区间 |
| `valuationRange.minValue` | Double | 最低估值（百万美元） |
| `valuationRange.maxValue` | Double | 最高估值（百万美元） |
| `marketTrend` | String | 市场趋势 |
| `strategyRecommendation` | String | 综合策略建议 |
| `confidenceScore` | Double | 置信度分数（0-1） |
| `generatedAt` | DateTime | 报告生成时间 |

---

## 测试检查清单

- [ ] 健康检查接口正常响应
- [ ] 标准请求返回完整的营销策略报告
- [ ] 所有必填字段都被正确处理
- [ ] 不同机型和区域的请求都能正确处理
- [ ] 缺少必填字段时返回400错误
- [ ] 无效数据类型时返回400错误
- [ ] 服务异常时返回500错误
- [ ] 响应时间在可接受范围内（< 10秒）
- [ ] 并发请求处理正常
- [ ] 响应JSON格式正确且完整

---

## 故障排查

### 问题1：连接被拒绝

**错误信息**：`curl: (7) Failed to connect to localhost port 8080: Connection refused`

**解决方案**：
```bash
# 检查服务是否运行
docker ps | grep aircraft-marketing-app

# 如果服务未运行，启动服务
cd /home/ubuntu/his_etl_project/aircraft-marketing-center/deploy
docker-compose up -d app
```

### 问题2：500错误 - OpenAI API Key未配置

**错误信息**：`"message": "Unable to connect to AI service"`

**解决方案**：
```bash
# 设置环境变量
export OPENAI_API_KEY="your-actual-api-key"

# 重启服务
docker-compose restart app
```

### 问题3：响应时间过长

**可能原因**：
- 数据库连接池耗尽
- OpenAI API响应慢
- 网络延迟

**解决方案**：
```bash
# 查看日志
docker logs -f aircraft-marketing-app

# 检查数据库连接
docker exec -it aircraft-postgres psql -U postgres -d aircraft_marketing -c "SELECT count(*) FROM pg_stat_activity;"
```

---

## 下一步

完成API测试后，建议：
1. 使用Postman Collection进行更系统的测试
2. 集成到CI/CD流程中进行自动化测试
3. 配置监控告警，实时跟踪API性能
4. 定期进行压力测试，验证系统扩展性
