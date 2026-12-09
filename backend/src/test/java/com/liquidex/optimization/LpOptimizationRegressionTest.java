package com.liquidex.optimization;

import com.liquidex.dto.HighsOptimizationRequestDto;
import com.liquidex.dto.HighsOptimizationResultDto;
import com.liquidex.service.HighsOptimizationClientService;
import com.liquidex.simplex.model.LpConstraint;
import com.liquidex.simplex.model.LpModel;
import com.liquidex.simplex.model.LpVariable;
import com.liquidex.simplex.model.SimplexSolution;
import com.liquidex.simplex.solver.SimplexSolverEngine;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

class LpOptimizationRegressionTest {

    private SimplexSolverEngine engine;
    private OptimizationSolutionValidator validator;
    private HighsOptimizationClientService highsClient;

    @BeforeEach
    void setUp() {
        engine = new SimplexSolverEngine();
        validator = new OptimizationSolutionValidator();
        highsClient = new HighsOptimizationClientService(engine, validator);
    }

    // ══════════════════ 10 MATHEMATICAL REGRESSION TESTS ══════════════════

    @Test
    @DisplayName("1. Basic maximization")
    void test01_basicMaximization() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 3.0, "", 0.0, null),
                        new LpVariable("X2", 5.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("C1", List.of(1.0, 0.0), "<=", 4.0),
                        new LpConstraint("C2", List.of(0.0, 2.0), "<=", 12.0),
                        new LpConstraint("C3", List.of(3.0, 2.0), "<=", 18.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        assertEquals(36.0, sol.getObjectiveValue(), 1e-5);
        assertEquals(2.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(6.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("2. Infeasible constraints")
    void test02_infeasibleConstraints() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 5.0, "", 0.0, null),
                        new LpVariable("X2", 4.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("Cap", List.of(1.0, 1.0), "<=", 10.0),
                        new LpConstraint("Floor", List.of(1.0, 1.0), ">=", 20.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("INFEASIBLE", sol.getStatus());
    }

    @Test
    @DisplayName("3. Unbounded LP")
    void test03_unboundedLp() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 5.0, "", 0.0, null),
                        new LpVariable("X2", 8.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("Spread", List.of(1.0, -1.0), "<=", 10.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("UNBOUNDED", sol.getStatus(), () -> "Explanations: " + sol.getExplanations());
    }

    @Test
    @DisplayName("4. Variable upper bound")
    void test04_variableUpperBound() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 10.0, "", 0.0, 5.0),
                        new LpVariable("X2", 4.0, "", 0.0, 10.0)
                ),
                List.of(
                        new LpConstraint("Budget", List.of(1.0, 1.0), "<=", 12.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        assertEquals(5.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(7.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertEquals(78.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("5. Contradictory variable bounds")
    void test05_contradictoryVariableBounds() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 5.0, "", 500.0, 300.0),
                        new LpVariable("X2", 4.0, "", 0.0, 500.0)
                ),
                List.of(
                        new LpConstraint("Cap", List.of(1.0, 1.0), "<=", 1000.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("INFEASIBLE", sol.getStatus());
    }

    @Test
    @DisplayName("6. Equality constraint")
    void test06_equalityConstraint() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 8.0, "", 0.0, 6.0),
                        new LpVariable("X2", 5.0, "", 0.0, 10.0)
                ),
                List.of(
                        new LpConstraint("ExactBudget", List.of(1.0, 1.0), "=", 10.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        assertEquals(6.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(4.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertEquals(68.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("7. Minimization")
    void test07_minimization() {
        LpModel model = new LpModel(
                "MINIMIZE",
                List.of(
                        new LpVariable("X1", 4.0, "", 0.0, null),
                        new LpVariable("X2", 6.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("Demand1", List.of(1.0, 1.0), ">=", 10.0),
                        new LpConstraint("Demand2", List.of(2.0, 1.0), ">=", 14.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        assertEquals(40.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("8. Negative RHS")
    void test08_negativeRhs() {
        // -X1 + X2 <= -2  (equivalent to X1 - X2 >= 2) and X1 + X2 <= 10
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 3.0, "", 0.0, null),
                        new LpVariable("X2", 5.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("DiffBound", List.of(-1.0, 1.0), "<=", -2.0),
                        new LpConstraint("SumBound", List.of(1.0, 1.0), "<=", 10.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        // Optimal at X1=6, X2=4 -> 3*6 + 5*4 = 38
        assertEquals(6.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(4.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertEquals(38.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("9. Non-zero lower bounds")
    void test09_nonZeroLowerBounds() {
        LpModel model = new LpModel(
                "MINIMIZE",
                List.of(
                        new LpVariable("X1", 2.0, "", 20.0, 100.0),
                        new LpVariable("X2", 5.0, "", 30.0, 100.0)
                ),
                List.of(
                        new LpConstraint("Total", List.of(1.0, 1.0), ">=", 70.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        assertEquals(40.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(30.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertEquals(230.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    @Test
    @DisplayName("10. Mixed equality and inequality constraints")
    void test10_mixedEqualityAndInequality() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 6.0, "", 0.0, null),
                        new LpVariable("X2", 9.0, "", 0.0, null),
                        new LpVariable("X3", 4.0, "", 0.0, null)
                ),
                List.of(
                        new LpConstraint("EqTotal", List.of(1.0, 1.0, 1.0), "=", 100.0),
                        new LpConstraint("MinX1", List.of(1.0, 0.0, 0.0), ">=", 20.0),
                        new LpConstraint("MaxX2", List.of(0.0, 1.0, 0.0), "<=", 50.0)
                )
        );

        SimplexSolution sol = engine.solve(model);
        assertEquals("OPTIMAL", sol.getStatus());
        // X2=50 (highest coeff), X1=20 (min), wait: X1 coeff 6 > X3 coeff 4, so X1=50, X2=50, X3=0 -> 6*50 + 9*50 = 750
        assertEquals(50.0, sol.getVariableAllocations().get("X1"), 1e-5);
        assertEquals(50.0, sol.getVariableAllocations().get("X2"), 1e-5);
        assertEquals(0.0, sol.getVariableAllocations().get("X3"), 1e-5);
        assertEquals(750.0, sol.getObjectiveValue(), 1e-5);
        assertTrue(validator.validateSimplexSolution(model, sol).valid());
    }

    // ══════════════════ VALIDATOR UNIT TESTS ══════════════════

    @Test
    @DisplayName("Validator accepts valid optimal solution and rejects invalid ones")
    void validatorTests() {
        LpModel model = new LpModel(
                "MAXIMIZE",
                List.of(
                        new LpVariable("X1", 3.0, "", 0.0, 10.0),
                        new LpVariable("X2", 5.0, "", 0.0, 10.0)
                ),
                List.of(
                        new LpConstraint("Budget", List.of(1.0, 1.0), "<=", 12.0)
                )
        );

        // 1. Valid optimal solution
        SimplexSolution validSol = new SimplexSolution();
        validSol.setStatus("OPTIMAL");
        validSol.setVariableAllocations(Map.of("X1", 2.0, "X2", 10.0));
        validSol.setObjectiveValue(56.0);
        assertTrue(validator.validateSimplexSolution(model, validSol).valid());

        // 2. Constraint-violating solution marked OPTIMAL
        SimplexSolution badConstraint = new SimplexSolution();
        badConstraint.setStatus("OPTIMAL");
        badConstraint.setVariableAllocations(Map.of("X1", 10.0, "X2", 10.0));
        badConstraint.setObjectiveValue(80.0);
        assertFalse(validator.validateSimplexSolution(model, badConstraint).valid());

        // 3. Bound-violating solution marked OPTIMAL
        SimplexSolution badBound = new SimplexSolution();
        badBound.setStatus("OPTIMAL");
        badBound.setVariableAllocations(Map.of("X1", -1.0, "X2", 10.0));
        badBound.setObjectiveValue(47.0);
        assertFalse(validator.validateSimplexSolution(model, badBound).valid());

        // 4. Objective-value mismatch
        SimplexSolution badObj = new SimplexSolution();
        badObj.setStatus("OPTIMAL");
        badObj.setVariableAllocations(Map.of("X1", 2.0, "X2", 10.0));
        badObj.setObjectiveValue(999.0);
        assertFalse(validator.validateSimplexSolution(model, badObj).valid());

        // 5. NaN / Infinity in solution
        SimplexSolution nanSol = new SimplexSolution();
        nanSol.setStatus("OPTIMAL");
        nanSol.setVariableAllocations(Map.of("X1", Double.NaN, "X2", 5.0));
        nanSol.setObjectiveValue(25.0);
        assertFalse(validator.validateSimplexSolution(model, nanSol).valid());

        SimplexSolution infSol = new SimplexSolution();
        infSol.setStatus("OPTIMAL");
        infSol.setVariableAllocations(Map.of("X1", Double.POSITIVE_INFINITY, "X2", 5.0));
        infSol.setObjectiveValue(25.0);
        assertFalse(validator.validateSimplexSolution(model, infSol).valid());

        // 6. Missing decision variable
        SimplexSolution missingVar = new SimplexSolution();
        missingVar.setStatus("OPTIMAL");
        missingVar.setVariableAllocations(Map.of("X1", 2.0));
        missingVar.setObjectiveValue(6.0);
        assertFalse(validator.validateSimplexSolution(model, missingVar).valid());
    }

    // ══════════════════ 6 SIMPLEX BANKING TEST CASES ══════════════════

    @Test
    @DisplayName("Execute all 6 Simplex Banking Test Cases")
    void sixSimplexBankingTestCases() {
        // Test 1: Basic Treasury Allocation -> OPTIMAL Z=74.0
        LpModel t1 = new LpModel("MAXIMIZE",
                List.of(new LpVariable("TBill", 7.0, "", 0.0, 100.0),
                        new LpVariable("CorpBond", 9.0, "", 0.0, 100.0),
                        new LpVariable("Deposit", 5.0, "", 0.0, 100.0)),
                List.of(new LpConstraint("Total Portfolio Budget", List.of(1.0, 1.0, 1.0), "<=", 10.0),
                        new LpConstraint("Treasury Bill Cap", List.of(1.0, 0.0, 0.0), "<=", 6.0),
                        new LpConstraint("Corporate Bond Cap", List.of(0.0, 1.0, 0.0), "<=", 5.0),
                        new LpConstraint("Minimum Bank Deposit", List.of(0.0, 0.0, 1.0), ">=", 1.0),
                        new LpConstraint("Risk-Weighted Mix Limit", List.of(1.0, 2.0, 0.0), "<=", 12.0)));
        SimplexSolution s1 = engine.solve(t1);
        assertEquals("OPTIMAL", s1.getStatus());
        assertEquals(74.0, s1.getObjectiveValue(), 1e-4);
        assertTrue(validator.validateSimplexSolution(t1, s1).valid());

        // Test 2: Liquidity Requirement -> MIN OPTIMAL Z=12.0
        LpModel t2 = new LpModel("MINIMIZE",
                List.of(new LpVariable("Cash", 2.0, "", 0.0, 100.0),
                        new LpVariable("TBill", 1.0, "", 0.0, 100.0),
                        new LpVariable("Repo", 3.0, "", 0.0, 100.0)),
                List.of(new LpConstraint("Total Liquidity Requirement", List.of(1.0, 1.0, 1.0), ">=", 8.0),
                        new LpConstraint("Core Cash & T-Bill Floor", List.of(1.0, 1.0, 0.0), ">=", 6.0),
                        new LpConstraint("Minimum Cash Buffer", List.of(1.0, 0.0, 0.0), ">=", 2.0),
                        new LpConstraint("Minimum Repo Reserve", List.of(0.0, 0.0, 1.0), ">=", 1.0),
                        new LpConstraint("T-Bill Concentration Cap", List.of(0.0, 1.0, 0.0), "<=", 5.0)));
        SimplexSolution s2 = engine.solve(t2);
        assertEquals("OPTIMAL", s2.getStatus());
        assertEquals(12.0, s2.getObjectiveValue(), 1e-4);
        assertTrue(validator.validateSimplexSolution(t2, s2).valid());

        // Test 3: Infeasible Investment Allocation -> INFEASIBLE
        LpModel t3 = new LpModel("MAXIMIZE",
                List.of(new LpVariable("GSec", 6.5, "", 0.0, 200.0),
                        new LpVariable("CorpBond", 8.0, "", 0.0, 200.0)),
                List.of(new LpConstraint("Total Capital Cap", List.of(1.0, 1.0), "<=", 100.0),
                        new LpConstraint("Minimum GSec Mandate", List.of(1.0, 0.0), ">=", 70.0),
                        new LpConstraint("Minimum CorpBond Mandate", List.of(0.0, 1.0), ">=", 50.0),
                        new LpConstraint("Spread Cap", List.of(1.0, -1.0), "<=", 30.0)));
        assertEquals("INFEASIBLE", engine.solve(t3).getStatus());

        // Test 4: Unbounded Treasury Return -> UNBOUNDED
        LpModel t4 = new LpModel("MAXIMIZE",
                List.of(new LpVariable("Asset_A", 5.0, "", 0.0, null),
                        new LpVariable("Asset_B", 8.0, "", 0.0, null)),
                List.of(new LpConstraint("Relative Spread Only", List.of(1.0, -1.0), "<=", 10.0)));
        assertEquals("UNBOUNDED", engine.solve(t4).getStatus());

        // Test 5: Bank Capital Allocation with Equality -> OPTIMAL Z=88.5
        LpModel t5 = new LpModel("MAXIMIZE",
                List.of(new LpVariable("GSec", 8.5, "", 0.0, 100.0),
                        new LpVariable("CorpBond", 11.0, "", 0.0, 100.0),
                        new LpVariable("Cash", 4.0, "", 0.0, 100.0)),
                List.of(new LpConstraint("Exact Fixed Budget", List.of(1.0, 1.0, 1.0), "=", 10.0),
                        new LpConstraint("Minimum GSec Holding", List.of(1.0, 0.0, 0.0), ">=", 1.0),
                        new LpConstraint("Maximum GSec Holding", List.of(1.0, 0.0, 0.0), "<=", 3.0),
                        new LpConstraint("Minimum Cash Reserve", List.of(0.0, 0.0, 1.0), ">=", 2.0),
                        new LpConstraint("Corporate Bond Cap", List.of(0.0, 1.0, 0.0), "<=", 5.0)));
        SimplexSolution s5 = engine.solve(t5);
        assertEquals("OPTIMAL", s5.getStatus());
        assertEquals(88.5, s5.getObjectiveValue(), 1e-4);
        assertTrue(validator.validateSimplexSolution(t5, s5).valid());

        // Test 6: Contradictory Variable Bounds -> INFEASIBLE
        LpModel t6 = new LpModel("MAXIMIZE",
                List.of(new LpVariable("X1", 7.0, "", 500.0, 300.0),
                        new LpVariable("X2", 5.5, "", 0.0, 500.0)),
                List.of(new LpConstraint("Combined Budget Cap", List.of(1.0, 1.0), "<=", 1000.0)));
        assertEquals("INFEASIBLE", engine.solve(t6).getStatus());
    }

    // ══════════════════ 2 LARGE HIGHS BANKING TEST CASES ══════════════════

    @Test
    @DisplayName("Execute 2 Large HiGHS Banking Test Cases (25-var Portfolio & 22-var ALM)")
    void twoLargeHighsBankingTestCases() {
        // Case 1: 25-variable Bank-Wide Treasury Portfolio (MAX)
        HighsOptimizationRequestDto portfolioReq = buildPortfolio25Request();
        HighsOptimizationResultDto portfolioRes = highsClient.solveWithHighs(portfolioReq);
        assertEquals("OPTIMAL", portfolioRes.getStatus());
        assertNotNull(portfolioRes.getObjective_value());
        assertEquals(25, portfolioRes.getVariables().size());
        assertTrue(validator.validateHighsSolution(portfolioReq, portfolioRes).valid());
        System.out.println("[HiGHS-Test-1] solver=" + portfolioRes.getSolver_used()
                + " status=" + portfolioRes.getStatus()
                + " objective=" + portfolioRes.getObjective_value());

        // Case 2: 22-variable Bank Liquidity & ALM (MIN)
        HighsOptimizationRequestDto almReq = buildAlm22Request();
        HighsOptimizationResultDto almRes = highsClient.solveWithHighs(almReq);
        assertEquals("OPTIMAL", almRes.getStatus());
        assertNotNull(almRes.getObjective_value());
        assertEquals(22, almRes.getVariables().size());
        assertTrue(validator.validateHighsSolution(almReq, almRes).valid());
        System.out.println("[HiGHS-Test-2] solver=" + almRes.getSolver_used()
                + " status=" + almRes.getStatus()
                + " objective=" + almRes.getObjective_value());
    }

    private HighsOptimizationRequestDto buildPortfolio25Request() {
        HighsOptimizationRequestDto req = new HighsOptimizationRequestDto();
        req.setObjective("MAX");
        List<String> vars = new ArrayList<>();
        for (int i = 0; i < 25; i++) vars.add("V_" + i);
        req.setVariables(vars);
        req.setCoefficients(List.of(
                6.4, 6.6, 6.75, 6.9, 7.1,
                6.7, 6.95, 7.15, 7.35, 7.6,
                7.4, 7.75, 8.05, 8.35, 8.75,
                6.5, 6.8, 7.05, 7.25, 7.45,
                6.6, 6.85, 7.0, 7.15, 7.25
        ));
        req.setLower_bounds(List.of(
                20.0, 10.0, 0.0, 0.0, 0.0,
                10.0, 10.0, 10.0, 0.0, 0.0,
                0.0, 0.0, 0.0, 0.0, 0.0,
                15.0, 10.0, 0.0, 0.0, 0.0,
                15.0, 10.0, 0.0, 0.0, 0.0
        ));
        req.setUpper_bounds(Collections.nCopies(25, 300.0));

        List<HighsOptimizationRequestDto.HighsConstraintDto> cons = new ArrayList<>();
        cons.add(c(Collections.nCopies(25, 1.0), "<=", 2000.0));
        cons.add(c(sparse(25, 0,1,2,3,4,5,6,7,8,9), ">=", 700.0));
        cons.add(c(sparse(25, 10,11,12,13,14), "<=", 450.0));
        cons.add(c(sparse(25, 0,5,10,15,20), ">=", 250.0));
        cons.add(c(sparse(25, 0,1,2,3,4), "<=", 600.0));
        cons.add(c(sparse(25, 5,6,7,8,9), "<=", 700.0));
        cons.add(c(sparse(25, 15,16,17,18,19), "<=", 500.0));
        cons.add(c(sparse(25, 20,21,22,23,24), "<=", 450.0));
        cons.add(c(sparse(25, 1,6,11,16,21), ">=", 200.0));
        cons.add(c(sparse(25, 2,7,12,17,22), "<=", 500.0));
        cons.add(c(sparse(25, 3,8,13,18,23), "<=", 500.0));
        cons.add(c(sparse(25, 4,9,14,19,24), "<=", 450.0));
        cons.add(c(sparse(25, 0,5,15,20,1,6,16,21), ">=", 600.0));
        cons.add(c(sparse(25, 13,14), "<=", 220.0));
        cons.add(c(sparse(25, 14), "<=", 120.0));
        cons.add(c(sparse(25, 9), ">=", 80.0));
        cons.add(c(sparse(25, 15,16), ">=", 100.0));
        cons.add(c(sparse(25, 20,21), ">=", 90.0));
        cons.add(c(sparse(25, 4,9,14,19,24), ">=", 150.0));
        cons.add(c(Collections.nCopies(25, 1.0), ">=", 1500.0));
        req.setConstraints(cons);
        return req;
    }

    private HighsOptimizationRequestDto buildAlm22Request() {
        HighsOptimizationRequestDto req = new HighsOptimizationRequestDto();
        req.setObjective("MIN");
        List<String> vars = new ArrayList<>();
        for (int i = 0; i < 22; i++) vars.add("ALM_" + i);
        req.setVariables(vars);
        req.setCoefficients(List.of(
                1.5, 1.2, 0.8, 0.9, 1.0, 1.3, 1.6, 1.1, 0.7, 0.95, 1.8,
                3.5, 5.2, 6.1, 1.8, 4.8, 5.6, 6.2, 6.5, 6.8, 7.2, 8.0
        ));
        req.setLower_bounds(List.of(
                50.0, 80.0, 100.0, 50.0, 100.0, 50.0, 0.0, 0.0, 40.0, 0.0, 50.0,
                200.0, 100.0, 50.0, 100.0, 50.0, 0.0, 0.0, 0.0, 0.0, 50.0, 50.0
        ));
        req.setUpper_bounds(List.of(
                300.0, 400.0, 500.0, 400.0, 600.0, 500.0, 350.0, 300.0, 300.0, 250.0, 400.0,
                700.0, 600.0, 500.0, 500.0, 400.0, 400.0, 300.0, 250.0, 250.0, 400.0, 300.0
        ));

        List<HighsOptimizationRequestDto.HighsConstraintDto> cons = new ArrayList<>();
        List<Double> bal = new ArrayList<>();
        for (int i = 0; i < 11; i++) bal.add(1.0);
        for (int i = 0; i < 11; i++) bal.add(-1.0);
        cons.add(c(bal, "=", 0.0));

        List<Double> assetsOnly = new ArrayList<>();
        for (int i = 0; i < 11; i++) assetsOnly.add(1.0);
        for (int i = 0; i < 11; i++) assetsOnly.add(0.0);
        cons.add(c(assetsOnly, ">=", 1800.0));
        cons.add(c(assetsOnly, "<=", 2400.0));
        cons.add(c(sparse(22, 0,1), ">=", 220.0));
        cons.add(c(sparse(22, 0,1,2,3,8), ">=", 650.0));
        cons.add(c(sparse(22, 2,3,4,5), ">=", 600.0));
        cons.add(c(sparse(22, 6,7), "<=", 350.0));
        cons.add(c(sparse(22, 8,9), ">=", 120.0));
        cons.add(c(sparse(22, 10), "<=", 250.0));
        cons.add(c(sparse(22, 11,12,13), ">=", 750.0));
        cons.add(c(sparse(22, 17,18,19), "<=", 350.0));
        cons.add(c(sparse(22, 13,20,21), ">=", 350.0));

        List<Double> stCov = new ArrayList<>(Collections.nCopies(22, 0.0));
        stCov.set(0, 1.0); stCov.set(1, 1.0); stCov.set(2, 1.0); stCov.set(8, 1.0);
        stCov.set(17, -1.1); stCov.set(18, -1.1); stCov.set(19, -1.1);
        cons.add(c(stCov, ">=", 0.0));

        cons.add(c(sparse(22, 14,15,16), "<=", 650.0));
        cons.add(c(sparse(22, 1), ">=", 120.0));
        cons.add(c(sparse(22, 21), "<=", 150.0));
        cons.add(c(sparse(22, 19), "<=", 120.0));
        cons.add(c(sparse(22, 4,5), ">=", 250.0));

        List<Double> mismatch = new ArrayList<>(Collections.nCopies(22, 0.0));
        mismatch.set(5, 1.0); mismatch.set(6, 1.0); mismatch.set(10, 1.0);
        mismatch.set(13, -1.0); mismatch.set(20, -1.0); mismatch.set(21, -1.0);
        cons.add(c(mismatch, "<=", 200.0));

        List<Double> corpCash = new ArrayList<>(Collections.nCopies(22, 0.0));
        corpCash.set(0, 1.0); corpCash.set(1, 1.0); corpCash.set(8, 1.0); corpCash.set(14, -0.2);
        cons.add(c(corpCash, ">=", 0.0));

        req.setConstraints(cons);
        return req;
    }

    private HighsOptimizationRequestDto.HighsConstraintDto c(List<Double> coeffs, String op, double rhs) {
        HighsOptimizationRequestDto.HighsConstraintDto dto = new HighsOptimizationRequestDto.HighsConstraintDto();
        dto.setCoefficients(coeffs);
        dto.setOperator(op);
        dto.setRhs(rhs);
        return dto;
    }

    private List<Double> sparse(int len, int... ones) {
        List<Double> list = new ArrayList<>(Collections.nCopies(len, 0.0));
        for (int idx : ones) list.set(idx, 1.0);
        return list;
    }
}
