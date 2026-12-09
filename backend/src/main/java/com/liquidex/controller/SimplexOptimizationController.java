package com.liquidex.controller;

import com.liquidex.service.DecisionHistoryService;
import com.liquidex.simplex.model.LpModel;
import com.liquidex.simplex.model.SimplexSolution;
import com.liquidex.simplex.service.SimplexOptimizationService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/optimization/simplex")
public class SimplexOptimizationController {

    private final SimplexOptimizationService simplexService;
    private final DecisionHistoryService decisionHistoryService;

    public SimplexOptimizationController(SimplexOptimizationService simplexService,
                                         DecisionHistoryService decisionHistoryService) {
        this.simplexService = simplexService;
        this.decisionHistoryService = decisionHistoryService;
    }

    @PostMapping("/solve")
    public ResponseEntity<SimplexSolution> solve(@RequestBody(required = false) LpModel model) {
        SimplexSolution solution = simplexService.solve(model);
        int varCount = model != null && model.getVariables() != null ? model.getVariables().size() : 0;
        int conCount = model != null && model.getConstraints() != null ? model.getConstraints().size() : 0;
        String summary = String.format("%s | %d vars, %d constraints | Status: %s",
                solution.getObjectiveType() != null ? solution.getObjectiveType() : "LP",
                varCount, conCount, solution.getStatus());
        decisionHistoryService.recordLpDecision(
                "SIMPLEX_LP",
                solution.getSolverLabel() != null ? solution.getSolverLabel() : "ojAlgo LP Engine",
                solution.getStatus(),
                "OPTIMAL".equals(solution.getStatus()) || "FEASIBLE".equals(solution.getStatus()) ? solution.getObjectiveValue() : null,
                "Simplex Treasury Model (" + varCount + "V × " + conCount + "C)",
                summary
        );
        return ResponseEntity.ok(solution);
    }

    @GetMapping("/default-model")
    public ResponseEntity<LpModel> getDefaultModel() {
        LpModel defaultModel = simplexService.buildDefaultLpModel();
        return ResponseEntity.ok(defaultModel);
    }
}
