# API测试指南

本目录包含Aircraft Marketing Center的完整API测试套件。

## 测试文件

| 文件 | 说明 | 使用场景 |
|------|------|----------|
| `quick_test.sh` | Shell快速测试脚本 | 快速验证API是否正常工作 |
| `test_api.py` | Python自动化测试脚本 | 完整的自动化测试套件 |
| `Aircraft_Marketing_Center.postman_collection.json` | Postman测试集合 | 使用Postman进行交互式测试 |

## 快速开始

### 方法1：使用Shell脚本（最快）

```bash
cd /home/ubuntu/his_etl_project/aircraft-marketing-center/tests
./quick_test.sh
```

**优点**：
- 无需安装额外依赖
- 执行速度快
- 输出简洁清晰

### 方法2：使用Python脚本（推荐）

```bash
# 安装依赖
pip3 install requests colorama

# 运行测试
cd /home/ubuntu/his_etl_project/aircraft-marketing-center/tests
python3 test_api.py
```

**优点**：
- 完整的测试覆盖
- 详细的测试报告
- 彩色输出，易于阅读

### 方法3：使用Postman

1. 打开Postman
2. 导入集合：`File` → `Import` → 选择 `Aircraft_Marketing_Center.postman_collection.json`
3. 设置环境变量：`base_url = http://localhost:8080/api`
4. 运行测试：点击 `Run Collection`

**优点**：
- 可视化界面
- 支持交互式调试
- 可以保存测试历史

## 测试用例说明

### Test 1: Health Check
- **目的**：验证服务是否正常运行
- **预期**：返回200状态码

### Test 2: Standard Boeing 737-800 Analysis
- **目的**：测试标准营销分析流程
- **输入**：2015年波音737-800，25000飞行小时
- **预期**：返回完整的营销策略报告

### Test 3: Premium Airbus A350 Analysis
- **目的**：测试高端机型分析
- **输入**：2020年空客A350，8000飞行小时
- **预期**：估值应高于100M美元

### Test 4: Old Aircraft Analysis
- **目的**：测试老旧机型分析
- **输入**：2005年波音737-700，65000飞行小时
- **预期**：估值应低于20M美元

### Test 5: Missing Required Fields
- **目的**：测试错误处理
- **输入**：缺少必填字段
- **预期**：返回400错误

### Test 6: Invalid Data Types
- **目的**：测试数据验证
- **输入**：错误的数据类型
- **预期**：返回400错误

## 查看测试结果

### Shell脚本输出

```
========================================
  Aircraft Marketing Center API Test  
========================================

▶ Test 1: Health Check
  ✓ Health check passed (Status: 200)

▶ Test 2: Standard Marketing Analysis
  ℹ Sending request...
  ✓ Request successful (Status: 200)
  ℹ Recommended Customer: 南方航空
  ℹ Potential Score: 89.5/100
  ℹ Valuation Range: $40.5M - $49.5M
  ℹ Confidence: 0.87
  ℹ Full response saved to: /tmp/marketing_response.json

▶ Test 3: Error Handling (Missing Fields)
  ✓ Error handling works correctly (Status: 400)

========================================
✓ All quick tests passed!
========================================
```

### Python脚本输出

```
================================================================================
              Aircraft Marketing Center - API Automated Tests                 
================================================================================

ℹ Base URL: http://localhost:8080/api
ℹ Timeout: 30s

▶ Test 1: Health Check
  ✓ Status code is 200 (响应时间: 0.05s)
  ✓ Response contains 'running'

▶ Test 2: Standard Boeing 737-800 Analysis
  ℹ Response time: 4.23s
  ✓ Status code is 200
  ✓ Field 'aircraftId' exists
  ✓ Field 'recommendedCustomer' exists
  ✓ Customer potential score is valid: 89.5
  ✓ Valuation range is valid: $40.5M - $49.5M
  ✓ Confidence score is valid: 0.87
  ℹ Recommended: 南方航空
  ℹ Score: 89.5/100

================================================================================
                                 Test Summary                                  
================================================================================
Total Tests:  18
Passed:       18
Failed:       0
Pass Rate:    100.0%

                          🎉 All tests passed! 🎉                             
```

## 故障排查

### 问题1：连接被拒绝

```
curl: (7) Failed to connect to localhost port 8080: Connection refused
```

**解决方案**：
```bash
# 检查服务是否运行
docker ps | grep aircraft-marketing-app

# 启动服务
cd ../deploy
docker-compose up -d
```

### 问题2：超时

```
Error: Request timeout after 30s
```

**可能原因**：
- OpenAI API响应慢
- 数据库连接问题
- 系统资源不足

**解决方案**：
```bash
# 查看日志
docker logs -f aircraft-marketing-app

# 检查资源使用
docker stats
```

### 问题3：Python依赖缺失

```
ModuleNotFoundError: No module named 'requests'
```

**解决方案**：
```bash
pip3 install requests colorama
```

## 性能基准

| 测试项 | 预期值 |
|--------|--------|
| 健康检查响应时间 | < 100ms |
| 标准分析响应时间 | < 10s |
| 并发处理能力 | > 2 req/s |
| 成功率 | > 99% |

## 集成到CI/CD

### GitHub Actions示例

```yaml
name: API Tests

on: [push, pull_request]

jobs:
  test:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v2
      - name: Start services
        run: docker-compose up -d
      - name: Wait for service
        run: sleep 30
      - name: Run tests
        run: python3 tests/test_api.py
```

## 下一步

- [ ] 添加更多边界条件测试
- [ ] 实现压力测试
- [ ] 添加性能监控
- [ ] 集成到CI/CD流程
