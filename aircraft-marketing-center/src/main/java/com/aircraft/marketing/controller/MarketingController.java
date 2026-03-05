package com.aircraft.marketing.controller;

import com.aircraft.marketing.mass.model.MarketingDecisionRequest;
import com.aircraft.marketing.mass.model.MarketingStrategyReport;
import com.aircraft.marketing.mass.orchestrator.ChiefMarketingAgent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * 营销决策API控制器
 * 
 * 提供RESTful API接口，供前端或其他系统调用
 * 
 * @author Your Name
 * @since 1.0.0
 */
@Slf4j
@RestController
@RequestMapping("/marketing")
@RequiredArgsConstructor
public class MarketingController {

    private final ChiefMarketingAgent chiefAgent;

    /**
     * 执行营销决策分析
     * 
     * POST /api/marketing/analyze
     * 
     * Request Body:
     * {
     *   "aircraftId": "AC001",
     *   "aircraftModel": "Boeing 737-800",
     *   "manufactureYear": 2015,
     *   "flightHours": 25000,
     *   "targetRegion": "Asia-Pacific",
     *   "businessGoal": "Find best buyer for this aircraft"
     * }
     * 
     * @param request 营销决策请求
     * @return 营销策略报告
     */
    @PostMapping("/analyze")
    public ResponseEntity<MarketingStrategyReport> analyzeMarketingStrategy(
            @RequestBody MarketingDecisionRequest request) {
        
        log.info("Received marketing analysis request for aircraft: {}", request.getAircraftId());

        try {
            // 调用主Agent执行完整的决策流程
            MarketingStrategyReport report = chiefAgent.executeMarketingStrategy(request);
            
            log.info("Marketing analysis completed successfully for aircraft: {}", 
                    request.getAircraftId());
            
            return ResponseEntity.ok(report);

        } catch (Exception e) {
            log.error("Failed to analyze marketing strategy", e);
            return ResponseEntity.internalServerError().build();
        }
    }

    /**
     * 健康检查接口
     * 
     * GET /api/marketing/health
     */
    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Aircraft Marketing Center is running");
    }
}
