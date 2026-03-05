#!/usr/bin/env python3
"""
Aircraft Marketing Center - API自动化测试脚本

使用方法：
    python3 test_api.py

要求：
    pip install requests colorama
"""

import requests
import json
import time
from typing import Dict, Any, Tuple
from colorama import init, Fore, Style

# 初始化colorama
init(autoreset=True)

# 配置
BASE_URL = "http://localhost:8080/api"
TIMEOUT = 30  # 秒

# 测试统计
test_results = {
    "passed": 0,
    "failed": 0,
    "total": 0
}


def print_header(text: str):
    """打印测试标题"""
    print(f"\n{Fore.CYAN}{'=' * 80}")
    print(f"{Fore.CYAN}{text:^80}")
    print(f"{Fore.CYAN}{'=' * 80}{Style.RESET_ALL}\n")


def print_test_case(name: str):
    """打印测试用例名称"""
    print(f"{Fore.YELLOW}▶ {name}{Style.RESET_ALL}")


def print_success(message: str):
    """打印成功消息"""
    print(f"  {Fore.GREEN}✓ {message}{Style.RESET_ALL}")


def print_error(message: str):
    """打印错误消息"""
    print(f"  {Fore.RED}✗ {message}{Style.RESET_ALL}")


def print_info(message: str):
    """打印信息"""
    print(f"  {Fore.BLUE}ℹ {message}{Style.RESET_ALL}")


def assert_test(condition: bool, success_msg: str, error_msg: str):
    """断言测试结果"""
    test_results["total"] += 1
    if condition:
        test_results["passed"] += 1
        print_success(success_msg)
    else:
        test_results["failed"] += 1
        print_error(error_msg)


def test_health_check():
    """测试1：健康检查"""
    print_test_case("Test 1: Health Check")
    
    try:
        start_time = time.time()
        response = requests.get(f"{BASE_URL}/marketing/health", timeout=5)
        elapsed_time = time.time() - start_time
        
        assert_test(
            response.status_code == 200,
            f"Status code is 200 (响应时间: {elapsed_time:.2f}s)",
            f"Expected status 200, got {response.status_code}"
        )
        
        assert_test(
            "running" in response.text.lower(),
            "Response contains 'running'",
            "Response does not contain expected text"
        )
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def test_standard_analysis():
    """测试2：标准营销分析"""
    print_test_case("Test 2: Standard Boeing 737-800 Analysis")
    
    payload = {
        "aircraftId": "AC001",
        "aircraftModel": "Boeing 737-800",
        "manufactureYear": 2015,
        "flightHours": 25000,
        "targetRegion": "Asia-Pacific",
        "businessGoal": "Find the best buyer for this aircraft"
    }
    
    try:
        start_time = time.time()
        response = requests.post(
            f"{BASE_URL}/marketing/analyze",
            json=payload,
            headers={"Content-Type": "application/json"},
            timeout=TIMEOUT
        )
        elapsed_time = time.time() - start_time
        
        print_info(f"Response time: {elapsed_time:.2f}s")
        
        assert_test(
            response.status_code == 200,
            "Status code is 200",
            f"Expected status 200, got {response.status_code}"
        )
        
        if response.status_code == 200:
            data = response.json()
            
            # 验证必需字段
            required_fields = [
                "aircraftId", "recommendedCustomer", "valuationRange",
                "marketTrend", "strategyRecommendation", "confidenceScore"
            ]
            
            for field in required_fields:
                assert_test(
                    field in data,
                    f"Field '{field}' exists",
                    f"Missing required field: {field}"
                )
            
            # 验证客户评分
            if "recommendedCustomer" in data:
                score = data["recommendedCustomer"].get("potentialScore", 0)
                assert_test(
                    0 < score <= 100,
                    f"Customer potential score is valid: {score:.1f}",
                    f"Invalid customer score: {score}"
                )
            
            # 验证估值区间
            if "valuationRange" in data:
                min_val = data["valuationRange"].get("minValue", 0)
                max_val = data["valuationRange"].get("maxValue", 0)
                assert_test(
                    min_val > 0 and max_val > min_val,
                    f"Valuation range is valid: ${min_val:.1f}M - ${max_val:.1f}M",
                    f"Invalid valuation range: {min_val} - {max_val}"
                )
            
            # 验证置信度
            confidence = data.get("confidenceScore", -1)
            assert_test(
                0 <= confidence <= 1,
                f"Confidence score is valid: {confidence:.2f}",
                f"Invalid confidence score: {confidence}"
            )
            
            # 打印推荐客户信息
            if "recommendedCustomer" in data:
                customer = data["recommendedCustomer"]
                print_info(f"Recommended: {customer.get('companyName', 'N/A')}")
                print_info(f"Score: {customer.get('potentialScore', 0):.1f}/100")
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def test_premium_aircraft():
    """测试3：高端机型分析"""
    print_test_case("Test 3: Premium Airbus A350 Analysis")
    
    payload = {
        "aircraftId": "AC002",
        "aircraftModel": "Airbus A350-900",
        "manufactureYear": 2020,
        "flightHours": 8000,
        "targetRegion": "Europe",
        "businessGoal": "Identify premium buyers"
    }
    
    try:
        start_time = time.time()
        response = requests.post(
            f"{BASE_URL}/marketing/analyze",
            json=payload,
            headers={"Content-Type": "application/json"},
            timeout=TIMEOUT
        )
        elapsed_time = time.time() - start_time
        
        print_info(f"Response time: {elapsed_time:.2f}s")
        
        assert_test(
            response.status_code == 200,
            "Status code is 200",
            f"Expected status 200, got {response.status_code}"
        )
        
        if response.status_code == 200:
            data = response.json()
            
            # 验证高端机型的估值应该更高
            if "valuationRange" in data:
                min_val = data["valuationRange"].get("minValue", 0)
                assert_test(
                    min_val > 100,
                    f"Premium aircraft valuation is high: ${min_val:.1f}M+",
                    f"Valuation too low for premium aircraft: ${min_val:.1f}M"
                )
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def test_old_aircraft():
    """测试4：老旧机型分析"""
    print_test_case("Test 4: Old Aircraft Analysis")
    
    payload = {
        "aircraftId": "AC003",
        "aircraftModel": "Boeing 737-700",
        "manufactureYear": 2005,
        "flightHours": 65000,
        "targetRegion": "Latin America",
        "businessGoal": "Find value-oriented buyers"
    }
    
    try:
        response = requests.post(
            f"{BASE_URL}/marketing/analyze",
            json=payload,
            headers={"Content-Type": "application/json"},
            timeout=TIMEOUT
        )
        
        assert_test(
            response.status_code == 200,
            "Status code is 200",
            f"Expected status 200, got {response.status_code}"
        )
        
        if response.status_code == 200:
            data = response.json()
            
            # 验证老旧机型的估值应该较低
            if "valuationRange" in data:
                max_val = data["valuationRange"].get("maxValue", 0)
                assert_test(
                    max_val < 20,
                    f"Old aircraft valuation is appropriate: ${max_val:.1f}M",
                    f"Valuation too high for old aircraft: ${max_val:.1f}M"
                )
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def test_missing_fields():
    """测试5：缺少必填字段"""
    print_test_case("Test 5: Missing Required Fields")
    
    payload = {
        "aircraftId": "AC004",
        "aircraftModel": "Boeing 777-300ER"
        # 缺少其他必填字段
    }
    
    try:
        response = requests.post(
            f"{BASE_URL}/marketing/analyze",
            json=payload,
            headers={"Content-Type": "application/json"},
            timeout=TIMEOUT
        )
        
        assert_test(
            response.status_code == 400,
            "Status code is 400 for invalid request",
            f"Expected status 400, got {response.status_code}"
        )
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def test_invalid_data_types():
    """测试6：无效的数据类型"""
    print_test_case("Test 6: Invalid Data Types")
    
    payload = {
        "aircraftId": "AC005",
        "aircraftModel": "Boeing 787-9",
        "manufactureYear": "twenty-twenty",  # 应该是整数
        "flightHours": "many",  # 应该是数字
        "targetRegion": "Asia-Pacific",
        "businessGoal": "Find buyer"
    }
    
    try:
        response = requests.post(
            f"{BASE_URL}/marketing/analyze",
            json=payload,
            headers={"Content-Type": "application/json"},
            timeout=TIMEOUT
        )
        
        assert_test(
            response.status_code == 400,
            "Status code is 400 for invalid data types",
            f"Expected status 400, got {response.status_code}"
        )
        
    except Exception as e:
        print_error(f"Test failed with exception: {str(e)}")
        test_results["total"] += 1
        test_results["failed"] += 1


def print_summary():
    """打印测试摘要"""
    print_header("Test Summary")
    
    total = test_results["total"]
    passed = test_results["passed"]
    failed = test_results["failed"]
    pass_rate = (passed / total * 100) if total > 0 else 0
    
    print(f"Total Tests:  {total}")
    print(f"{Fore.GREEN}Passed:       {passed}{Style.RESET_ALL}")
    print(f"{Fore.RED}Failed:       {failed}{Style.RESET_ALL}")
    print(f"Pass Rate:    {pass_rate:.1f}%\n")
    
    if failed == 0:
        print(f"{Fore.GREEN}{'🎉 All tests passed! 🎉':^80}{Style.RESET_ALL}\n")
    else:
        print(f"{Fore.RED}{'⚠️  Some tests failed  ⚠️':^80}{Style.RESET_ALL}\n")


def main():
    """主函数"""
    print_header("Aircraft Marketing Center - API Automated Tests")
    
    print_info(f"Base URL: {BASE_URL}")
    print_info(f"Timeout: {TIMEOUT}s\n")
    
    # 运行所有测试
    test_health_check()
    test_standard_analysis()
    test_premium_aircraft()
    test_old_aircraft()
    test_missing_fields()
    test_invalid_data_types()
    
    # 打印摘要
    print_summary()
    
    # 返回退出码
    return 0 if test_results["failed"] == 0 else 1


if __name__ == "__main__":
    exit(main())
