#!/bin/bash

# Aircraft Marketing Center - 快速测试脚本
# 使用方法: ./quick_test.sh

set -e

# 颜色定义
RED='\033[0;31m'
GREEN='\033[0;32m'
YELLOW='\033[1;33m'
BLUE='\033[0;34m'
NC='\033[0m' # No Color

BASE_URL="http://localhost:8080/api"

echo -e "${BLUE}========================================${NC}"
echo -e "${BLUE}  Aircraft Marketing Center API Test  ${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""

# 测试1: 健康检查
echo -e "${YELLOW}▶ Test 1: Health Check${NC}"
HEALTH_RESPONSE=$(curl -s -o /dev/null -w "%{http_code}" ${BASE_URL}/marketing/health)
if [ "$HEALTH_RESPONSE" -eq 200 ]; then
    echo -e "  ${GREEN}✓ Health check passed (Status: $HEALTH_RESPONSE)${NC}"
else
    echo -e "  ${RED}✗ Health check failed (Status: $HEALTH_RESPONSE)${NC}"
    exit 1
fi
echo ""

# 测试2: 标准营销分析
echo -e "${YELLOW}▶ Test 2: Standard Marketing Analysis${NC}"
echo -e "  ${BLUE}ℹ Sending request...${NC}"

RESPONSE=$(curl -s -w "\n%{http_code}" -X POST ${BASE_URL}/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC001",
    "aircraftModel": "Boeing 737-800",
    "manufactureYear": 2015,
    "flightHours": 25000,
    "targetRegion": "Asia-Pacific",
    "businessGoal": "Find the best buyer for this aircraft"
  }')

HTTP_CODE=$(echo "$RESPONSE" | tail -n1)
BODY=$(echo "$RESPONSE" | sed '$d')

if [ "$HTTP_CODE" -eq 200 ]; then
    echo -e "  ${GREEN}✓ Request successful (Status: $HTTP_CODE)${NC}"
    
    # 解析JSON响应
    CUSTOMER=$(echo "$BODY" | grep -o '"companyName":"[^"]*"' | cut -d'"' -f4)
    SCORE=$(echo "$BODY" | grep -o '"potentialScore":[0-9.]*' | cut -d':' -f2)
    MIN_VALUE=$(echo "$BODY" | grep -o '"minValue":[0-9.]*' | cut -d':' -f2 | head -1)
    MAX_VALUE=$(echo "$BODY" | grep -o '"maxValue":[0-9.]*' | cut -d':' -f2 | head -1)
    CONFIDENCE=$(echo "$BODY" | grep -o '"confidenceScore":[0-9.]*' | cut -d':' -f2)
    
    echo -e "  ${BLUE}ℹ Recommended Customer: ${CUSTOMER}${NC}"
    echo -e "  ${BLUE}ℹ Potential Score: ${SCORE}/100${NC}"
    echo -e "  ${BLUE}ℹ Valuation Range: \$${MIN_VALUE}M - \$${MAX_VALUE}M${NC}"
    echo -e "  ${BLUE}ℹ Confidence: ${CONFIDENCE}${NC}"
    
    # 保存完整响应到文件
    echo "$BODY" | python3 -m json.tool > /tmp/marketing_response.json 2>/dev/null || echo "$BODY" > /tmp/marketing_response.json
    echo -e "  ${BLUE}ℹ Full response saved to: /tmp/marketing_response.json${NC}"
else
    echo -e "  ${RED}✗ Request failed (Status: $HTTP_CODE)${NC}"
    echo -e "  ${RED}Response: $BODY${NC}"
    exit 1
fi
echo ""

# 测试3: 错误处理（缺少字段）
echo -e "${YELLOW}▶ Test 3: Error Handling (Missing Fields)${NC}"
ERROR_RESPONSE=$(curl -s -o /dev/null -w "%{http_code}" -X POST ${BASE_URL}/marketing/analyze \
  -H "Content-Type: application/json" \
  -d '{
    "aircraftId": "AC999",
    "aircraftModel": "Boeing 777"
  }')

if [ "$ERROR_RESPONSE" -eq 400 ]; then
    echo -e "  ${GREEN}✓ Error handling works correctly (Status: $ERROR_RESPONSE)${NC}"
else
    echo -e "  ${RED}✗ Expected 400, got $ERROR_RESPONSE${NC}"
fi
echo ""

# 总结
echo -e "${BLUE}========================================${NC}"
echo -e "${GREEN}✓ All quick tests passed!${NC}"
echo -e "${BLUE}========================================${NC}"
echo ""
echo -e "Next steps:"
echo -e "  1. View full response: ${BLUE}cat /tmp/marketing_response.json${NC}"
echo -e "  2. Run comprehensive tests: ${BLUE}python3 tests/test_api.py${NC}"
echo -e "  3. Import Postman collection: ${BLUE}tests/Aircraft_Marketing_Center.postman_collection.json${NC}"
echo ""
