package com.liquidex.service;

import com.liquidex.dto.HighsOptimizationRequestDto;
import com.liquidex.dto.HighsOptimizationResultDto;
import com.liquidex.optimization.OptimizationSolutionValidator;
import com.liquidex.simplex.model.LpConstraint;
import com.liquidex.simplex.model.LpModel;
import com.liquidex.simplex.model.LpVariable;
import com.liquidex.simplex.model.SimplexSolution;
import com.liquidex.simplex.solver.SimplexSolverEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
public class HighsOptimizationClientService {

    private static final Logger log = LoggerFactory.getLogger(HighsOptimizationClientService.class);

    private final RestTemplate restTemplate;
    private final SimplexSolverEngine ojAlgoSolverEngine;
    private final OptimizationSolutionValidator solutionValidator;

    @Value("${highs.service.url:http://localhost:8000}")
    private String highsServiceUrl = "http://localhost:8000";

    public HighsOptimizationClientService(
            SimplexSolverEngine ojAlgoSolverEngine,
            OptimizationSolutionValidator solutionValidator) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000);
        factory.setReadTimeout(10000);
        this.restTemplate = new RestTemplate(factory);
        this.ojAlgoSolverEngine = ojAlgoSolverEngine;
        this.solutionValidator = solutionValidator;
    }

    public HighsOptimizationResultDto solveWithHighs(HighsOptimizationRequestDto request) {
        if (highsServiceUrl == null || highsServiceUrl.isBlank()) {
            return solveWithOjAlgoFallback(request);
        }
        try {
            String url = highsServiceUrl.replaceAll("/+$", "") + "/optimize";
            ResponseEntity<HighsOptimizationResultDto> response =
                    restTemplate.postForEntity(url, request, HighsOptimizationResultDto.class);
            HighsOptimizationResultDto body = response.getBody();
            if (body != null) {
                if ("SOLVER_UNAVAILABLE".equalsIgnoreCase(body.getStatus())) {
                    log.warn("Python HiGHS returned SOLVER_UNAVAILABLE. Executing genuine ojAlgo in-process fallback.");
                    return solveWithOjAlgoFallback(request);
                }
                body.setSolver_used("PYTHON_HIGHS");
                return validateIfOptimal(request, body);
            }
        } catch (HttpClientErrorException clientEx) {
            // 4xx indicates invalid mathematical input / bad request — surface directly, do not conceal
            log.warn("Python HiGHS rejected request with {}: {}", clientEx.getStatusCode(), clientEx.getResponseBodyAsString());
            HighsOptimizationResultDto err = new HighsOptimizationResultDto(
                    "ERROR", null, Collections.emptyMap(), 0.0, Collections.emptyList());
            err.setDetail("Invalid optimization model: " + clientEx.getResponseBodyAsString());
            err.setSolver_used("PYTHON_HIGHS");
            return err;
        } catch (HttpServerErrorException serverEx) {
            if (serverEx.getStatusCode().value() == 503
                    || serverEx.getResponseBodyAsString().contains("SOLVER_UNAVAILABLE")) {
                log.warn("Python HiGHS returned 503 SOLVER_UNAVAILABLE. Executing genuine ojAlgo in-process fallback.");
                return solveWithOjAlgoFallback(request);
            }
            log.error("Python HiGHS returned server error {}: {}", serverEx.getStatusCode(), serverEx.getMessage());
            HighsOptimizationResultDto err = new HighsOptimizationResultDto(
                    "ERROR", null, Collections.emptyMap(), 0.0, Collections.emptyList());
            err.setDetail("HiGHS microservice error: " + serverEx.getMessage());
            err.setSolver_used("PYTHON_HIGHS");
            return err;
        } catch (ResourceAccessException connEx) {
            log.warn("Python HiGHS microservice unreachable ({}). Executing genuine ojAlgo in-process fallback.",
                    connEx.getMessage());
            return solveWithOjAlgoFallback(request);
        } catch (Exception ex) {
            log.error("Unexpected error calling Python HiGHS: {}", ex.getMessage());
            HighsOptimizationResultDto err = new HighsOptimizationResultDto(
                    "ERROR", null, Collections.emptyMap(), 0.0, Collections.emptyList());
            err.setDetail("HiGHS client error: " + ex.getMessage());
            err.setSolver_used("PYTHON_HIGHS");
            return err;
        }

        return solveWithOjAlgoFallback(request);
    }

    private HighsOptimizationResultDto solveWithOjAlgoFallback(HighsOptimizationRequestDto req) {
        long startNs = System.nanoTime();
        String obj = req.getObjective() != null && req.getObjective().toUpperCase().startsWith("MIN")
                ? "MINIMIZE"
                : "MAXIMIZE";

        List<String> varNames = req.getVariables() != null ? req.getVariables() : List.of();
        List<Double> coeffs = req.getCoefficients() != null ? req.getCoefficients() : List.of();
        List<Double> lowers = req.getLower_bounds() != null ? req.getLower_bounds() : List.of();
        List<Double> uppers = req.getUpper_bounds() != null ? req.getUpper_bounds() : List.of();

        List<LpVariable> lpVars = new ArrayList<>();
        for (int i = 0; i < varNames.size(); i++) {
            double c = i < coeffs.size() && coeffs.get(i) != null ? coeffs.get(i) : 0.0;
            double lb = i < lowers.size() && lowers.get(i) != null ? lowers.get(i) : 0.0;
            Double ub = i < uppers.size() ? uppers.get(i) : null;
            lpVars.add(new LpVariable(varNames.get(i), c, "", lb, ub));
        }

        List<LpConstraint> lpConstraints = new ArrayList<>();
        if (req.getConstraints() != null) {
            int idx = 1;
            for (HighsOptimizationRequestDto.HighsConstraintDto c : req.getConstraints()) {
                lpConstraints.add(new LpConstraint(
                        "Constraint_" + (idx++),
                        c.getCoefficients(),
                        c.getOperator() != null ? c.getOperator() : "<=",
                        c.getRhs() != null ? c.getRhs() : 0.0));
            }
        }

        SimplexSolution sol = ojAlgoSolverEngine.solve(new LpModel(obj, lpVars, lpConstraints));
        double elapsedSec = (System.nanoTime() - startNs) / 1_000_000_000.0;

        List<Double> slacks = new ArrayList<>();
        if (sol.getConstraintUtilizations() != null) {
            for (SimplexSolution.ConstraintUtilization cu : sol.getConstraintUtilizations()) {
                slacks.add(cu.getSlack());
            }
        }

        HighsOptimizationResultDto result = new HighsOptimizationResultDto(
                sol.getStatus() != null ? sol.getStatus() : "ERROR",
                "OPTIMAL".equalsIgnoreCase(sol.getStatus()) ? sol.getObjectiveValue() : null,
                sol.getVariableAllocations() != null ? sol.getVariableAllocations() : Collections.emptyMap(),
                elapsedSec,
                slacks);
        result.setSolver_used("OJALGO_IN_PROCESS_FALLBACK");
        if (!"OPTIMAL".equalsIgnoreCase(result.getStatus())
                && sol.getExplanations() != null && !sol.getExplanations().isEmpty()) {
            result.setDetail(String.join("; ", sol.getExplanations()));
        }

        return validateIfOptimal(req, result);
    }

    private HighsOptimizationResultDto validateIfOptimal(
            HighsOptimizationRequestDto request,
            HighsOptimizationResultDto result) {
        if (result == null || !"OPTIMAL".equalsIgnoreCase(result.getStatus())) {
            return result;
        }
        OptimizationSolutionValidator.ValidationResult validation =
                solutionValidator.validateHighsSolution(request, result);
        if (!validation.valid()) {
            log.error("Independent validation failed for HiGHS solution ({}): {}",
                    result.getSolver_used(), validation.summary());
            HighsOptimizationResultDto failed = new HighsOptimizationResultDto(
                    "VALIDATION_FAILED",
                    null,
                    Collections.emptyMap(),
                    result.getSolver_time_seconds(),
                    Collections.emptyList());
            failed.setSolver_used(result.getSolver_used());
            failed.setDetail("Independent solution validation failed: " + validation.summary());
            return failed;
        }
        return result;
    }
}
