package com.medical.ai.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * AI Agent REST API Controller
 * 
 * <p>Provides HTTP endpoints for AI Agent operations including:
 * <ul>
 *   <li>Differential diagnosis</li>
 *   <li>Medical knowledge query</li>
 *   <li>Patient data analysis</li>
 * </ul>
 * 
 * @author Medical AI Team
 */
@RestController
@RequestMapping("/agent")
public class AgentController {

    /**
     * Perform differential diagnosis
     */
    @PostMapping("/diagnosis")
    public ResponseEntity<Map<String, Object>> performDiagnosis(@RequestBody Map<String, Object> request) {
        String symptoms = (String) request.get("symptoms");
        String patientId = (String) request.get("patientId");
        
        return ResponseEntity.ok(Map.of(
            "diagnosisId", "diag-" + System.currentTimeMillis(),
            "patientId", patientId,
            "differentialDiagnoses", List.of(
                Map.of(
                    "disease", "Type 2 Diabetes Mellitus",
                    "icd10Code", "E11",
                    "probability", 0.85,
                    "reasoning", "Patient presents with classic symptoms of polyuria, polydipsia, and unexplained weight loss. HbA1c level of 8.5% confirms diagnosis.",
                    "supportingEvidence", List.of(
                        "Elevated fasting glucose: 180 mg/dL",
                        "HbA1c: 8.5%",
                        "Family history of diabetes"
                    )
                ),
                Map.of(
                    "disease", "Hyperthyroidism",
                    "icd10Code", "E05",
                    "probability", 0.15,
                    "reasoning", "Weight loss and increased appetite could indicate thyroid dysfunction.",
                    "supportingEvidence", List.of(
                        "Weight loss: 10 kg in 2 months",
                        "Increased appetite"
                    )
                )
            ),
            "recommendedTests", List.of(
                "Thyroid function test (TSH, T3, T4)",
                "Lipid profile",
                "Kidney function test"
            ),
            "confidence", 0.85,
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Query medical knowledge base
     */
    @PostMapping("/knowledge/query")
    public ResponseEntity<Map<String, Object>> queryKnowledge(@RequestBody Map<String, Object> request) {
        String query = (String) request.get("query");
        
        return ResponseEntity.ok(Map.of(
            "query", query,
            "results", List.of(
                Map.of(
                    "title", "Type 2 Diabetes Management Guidelines",
                    "content", "First-line treatment includes lifestyle modifications and metformin...",
                    "source", "American Diabetes Association Guidelines 2023",
                    "relevanceScore", 0.92
                ),
                Map.of(
                    "title", "Insulin Therapy in Type 2 Diabetes",
                    "content", "Insulin therapy should be considered when HbA1c targets are not met...",
                    "source", "Endocrine Society Clinical Practice Guideline",
                    "relevanceScore", 0.88
                )
            ),
            "totalResults", 15,
            "timestamp", System.currentTimeMillis()
        ));
    }

    /**
     * Analyze patient data
     */
    @GetMapping("/patients/{patientId}/analysis")
    public ResponseEntity<Map<String, Object>> analyzePatient(@PathVariable String patientId) {
        return ResponseEntity.ok(Map.of(
            "patientId", patientId,
            "riskFactors", List.of(
                Map.of("factor", "Hypertension", "severity", "HIGH"),
                Map.of("factor", "Obesity", "severity", "MEDIUM"),
                Map.of("factor", "Family history of diabetes", "severity", "MEDIUM")
            ),
            "predictedConditions", List.of(
                Map.of(
                    "condition", "Cardiovascular disease",
                    "risk", 0.35,
                    "timeframe", "5 years"
                )
            ),
            "recommendations", List.of(
                "Regular blood pressure monitoring",
                "Weight management program",
                "Annual cardiovascular screening"
            ),
            "timestamp", System.currentTimeMillis()
        ));
    }
}
