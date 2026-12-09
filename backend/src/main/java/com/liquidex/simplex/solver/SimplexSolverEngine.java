package com.liquidex.simplex.solver;

import com.liquidex.simplex.model.*;
import org.ojalgo.optimisation.Expression;
import org.ojalgo.optimisation.ExpressionsBasedModel;
import org.ojalgo.optimisation.Optimisation;
import org.ojalgo.optimisation.Variable;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class SimplexSolverEngine {

    private static final double BINDING_TOLERANCE = 1e-5;

    public SimplexSolution solve(LpModel model) {
        SimplexSolution solution = new SimplexSolution();
        solution.setIterations(Collections.emptyList());
        solution.setTotalIterations(0);
        solution.setSolverLabel("ojAlgo LP Engine (v55.0.0)");

        if (model == null || model.getVariables() == null || model.getVariables().isEmpty()
                || model.getConstraints() == null || model.getConstraints().isEmpty()) {
            solution.setStatus("ERROR");
            solution.setExplanations(Collections.singletonList(
                    "Model requires at least 1 decision variable and 1 constraint."));
            return solution;
        }

        boolean isMinimize = "MINIMIZE".equalsIgnoreCase(model.getObjectiveType())
                || "MIN".equalsIgnoreCase(model.getObjectiveType());
        solution.setObjectiveType(isMinimize ? "MINIMIZE" : "MAXIMIZE");

        List<LpVariable> originalVars = model.getVariables();
        List<LpConstraint> originalConstraints = model.getConstraints();

        // Validate finite coefficients, RHS, and non-contradictory variable bounds before building model
        for (int i = 0; i < originalVars.size(); i++) {
            LpVariable v = originalVars.get(i);
            if (v == null || v.getName() == null || v.getName().isBlank()) {
                solution.setStatus("ERROR");
                solution.setExplanations(Collections.singletonList("Decision variable at index " + i + " has no name."));
                return solution;
            }
            if (!Double.isFinite(v.getObjectiveCoefficient())) {
                solution.setStatus("ERROR");
                solution.setExplanations(Collections.singletonList(
                        "Non-finite objective coefficient for variable " + v.getName()));
                return solution;
            }
            double lb = v.getMinValue();
            Double ubObj = v.getMaxValue();
            if (Double.isNaN(lb) || (ubObj != null && Double.isNaN(ubObj))) {
                solution.setStatus("ERROR");
                solution.setExplanations(Collections.singletonList(
                        "NaN bound detected for variable " + v.getName()));
                return solution;
            }
            if (ubObj != null && lb > ubObj) {
                solution.setStatus("INFEASIBLE");
                solution.setExplanations(Collections.singletonList(
                        "Contradictory bounds on variable " + v.getName()
                                + ": lower bound (" + lb + ") exceeds upper bound (" + ubObj + ")."));
                return solution;
            }
        }

        for (int i = 0; i < originalConstraints.size(); i++) {
            LpConstraint c = originalConstraints.get(i);
            if (c == null || !Double.isFinite(c.getRhs())) {
                solution.setStatus("ERROR");
                solution.setExplanations(Collections.singletonList(
                        "Constraint at index " + i + " has a non-finite RHS value."));
                return solution;
            }
            if (c.getCoefficients() != null) {
                for (Double coef : c.getCoefficients()) {
                    if (coef == null || !Double.isFinite(coef)) {
                        solution.setStatus("ERROR");
                        solution.setExplanations(Collections.singletonList(
                                "Constraint '" + c.getName() + "' contains a non-finite coefficient."));
                        return solution;
                    }
                }
            }
        }

        try {
            ExpressionsBasedModel ojModel = buildOjModel(originalVars, originalConstraints, Double.NaN, solution);
            if (ojModel == null) {
                return solution;
            }

            Optimisation.Result result = isMinimize ? ojModel.minimise() : ojModel.maximise();
            String mappedStatus = mapState(result.getState());
            if ("ERROR".equals(mappedStatus)) {
                mappedStatus = classifyFailedState(originalVars, originalConstraints, isMinimize);
            }
            solution.setStatus(mappedStatus);

            if ("OPTIMAL".equals(mappedStatus) || "FEASIBLE".equals(mappedStatus) || "APPROXIMATE".equals(mappedStatus)) {
                Map<String, Double> allocations = new LinkedHashMap<>();
                for (int j = 0; j < originalVars.size(); j++) {
                    double val = result.get(j) != null ? result.get(j).doubleValue() : 0.0;
                    allocations.put(originalVars.get(j).getName(), val);
                }
                solution.setVariableAllocations(allocations);
                solution.setObjectiveValue(result.getValue());
                populateConstraintUtilizations(originalVars, originalConstraints, allocations, solution);
            } else {
                solution.setVariableAllocations(new LinkedHashMap<>());
                solution.setObjectiveValue(0.0);
                solution.setExplanations(Collections.singletonList(
                        "Solver terminated with status: " + mappedStatus + " (ojAlgo state: " + result.getState() + ")."));
            }

            return solution;
        } catch (Exception ex) {
            String classified = "ERROR";
            try {
                classified = classifyFailedState(originalVars, originalConstraints, isMinimize);
            } catch (Exception ignored) {
                classified = "ERROR";
            }
            solution.setStatus(classified);
            solution.setVariableAllocations(new LinkedHashMap<>());
            solution.setObjectiveValue(0.0);
            if ("UNBOUNDED".equals(classified) || "INFEASIBLE".equals(classified)) {
                solution.setExplanations(Collections.singletonList(
                        "Model is " + classified + " (ojAlgo detail: " + ex.getMessage() + ")."));
            } else {
                solution.setExplanations(Collections.singletonList("ojAlgo solver error: " + ex.getMessage()));
            }
            return solution;
        }
    }

    private ExpressionsBasedModel buildOjModel(
            List<LpVariable> originalVars,
            List<LpConstraint> originalConstraints,
            double artificialBound,
            SimplexSolution errorTarget) {
        ExpressionsBasedModel ojModel = new ExpressionsBasedModel();
        List<Variable> ojVars = new ArrayList<>(originalVars.size());

        for (LpVariable v : originalVars) {
            Variable ojVar = ojModel.newVariable(v.getName());
            ojVar.weight(v.getObjectiveCoefficient());

            double lb = v.getMinValue();
            if (Double.isFinite(lb)) {
                ojVar.lower(lb);
            } else if (Double.isFinite(artificialBound)) {
                ojVar.lower(-artificialBound);
            }

            Double ubObj = v.getMaxValue();
            if (ubObj != null && Double.isFinite(ubObj)) {
                ojVar.upper(ubObj);
            } else if (Double.isFinite(artificialBound)) {
                ojVar.upper(artificialBound);
            }
            ojVars.add(ojVar);
        }

        for (int i = 0; i < originalConstraints.size(); i++) {
            LpConstraint c = originalConstraints.get(i);
            String cName = (c.getName() != null && !c.getName().isBlank())
                    ? c.getName()
                    : "Constraint_" + (i + 1);
            Expression expr = ojModel.newExpression(cName);

            List<Double> coeffs = c.getCoefficients() != null ? c.getCoefficients() : Collections.emptyList();
            for (int j = 0; j < ojVars.size(); j++) {
                double coef = j < coeffs.size() && coeffs.get(j) != null ? coeffs.get(j) : 0.0;
                if (coef != 0.0) {
                    expr.set(ojVars.get(j), coef);
                }
            }

            String op = c.getOperator() != null ? c.getOperator().trim() : "<=";
            double rhs = c.getRhs();
            if ("<=".equals(op)) {
                expr.upper(rhs);
            } else if (">=".equals(op)) {
                expr.lower(rhs);
            } else if ("=".equals(op) || "==".equals(op)) {
                expr.level(rhs);
            } else {
                if (errorTarget != null) {
                    errorTarget.setStatus("ERROR");
                    errorTarget.setExplanations(Collections.singletonList(
                            "Unsupported constraint operator '" + op + "' on " + cName));
                }
                return null;
            }
        }
        return ojModel;
    }

    private String classifyFailedState(
            List<LpVariable> originalVars,
            List<LpConstraint> originalConstraints,
            boolean isMinimize) {
        ExpressionsBasedModel probe1 = buildOjModel(originalVars, originalConstraints, 1.0e5, null);
        ExpressionsBasedModel probe2 = buildOjModel(originalVars, originalConstraints, 2.0e5, null);
        if (probe1 == null || probe2 == null) {
            return "ERROR";
        }
        Optimisation.Result r1 = isMinimize ? probe1.minimise() : probe1.maximise();
        if (r1.getState() == Optimisation.State.INFEASIBLE) {
            return "INFEASIBLE";
        }
        Optimisation.Result r2 = isMinimize ? probe2.minimise() : probe2.maximise();
        if (r1.getState().isFeasible() && r2.getState().isFeasible()) {
            double v1 = r1.getValue();
            double v2 = r2.getValue();
            boolean improved = isMinimize ? (v2 < v1 - 1.0) : (v2 > v1 + 1.0);
            if (improved) {
                return "UNBOUNDED";
            }
        }
        return "ERROR";
    }

    private String mapState(Optimisation.State state) {
        if (state == null) {
            return "ERROR";
        }
        if (state == Optimisation.State.OPTIMAL) return "OPTIMAL";
        if (state == Optimisation.State.INFEASIBLE) return "INFEASIBLE";
        if (state == Optimisation.State.UNBOUNDED) return "UNBOUNDED";
        if (state == Optimisation.State.FEASIBLE) return "FEASIBLE";
        if (state == Optimisation.State.APPROXIMATE) return "APPROXIMATE";
        return "ERROR";
    }

    private void populateConstraintUtilizations(
            List<LpVariable> vars,
            List<LpConstraint> constraints,
            Map<String, Double> allocations,
            SimplexSolution solution) {
        List<SimplexSolution.ConstraintUtilization> utilizations = new ArrayList<>();
        List<String> binding = new ArrayList<>();
        List<String> nonBinding = new ArrayList<>();

        for (int i = 0; i < constraints.size(); i++) {
            LpConstraint c = constraints.get(i);
            String cName = (c.getName() != null && !c.getName().isBlank())
                    ? c.getName()
                    : "Constraint_" + (i + 1);
            List<Double> coeffs = c.getCoefficients() != null ? c.getCoefficients() : Collections.emptyList();
            double used = 0.0;
            for (int j = 0; j < vars.size(); j++) {
                double coef = j < coeffs.size() && coeffs.get(j) != null ? coeffs.get(j) : 0.0;
                double varVal = allocations.getOrDefault(vars.get(j).getName(), 0.0);
                used += coef * varVal;
            }
            double rhs = c.getRhs();
            String op = c.getOperator() != null ? c.getOperator().trim() : "<=";
            double slack = ">=".equals(op) ? (used - rhs) : ("=".equals(op) ? Math.abs(rhs - used) : (rhs - used));
            boolean isBinding = Math.abs(slack) <= BINDING_TOLERANCE;

            utilizations.add(new SimplexSolution.ConstraintUtilization(cName, used, rhs, slack, isBinding));
            if (isBinding) {
                binding.add(cName);
            } else {
                nonBinding.add(cName);
            }
        }

        solution.setConstraintUtilizations(utilizations);
        solution.setBindingConstraints(binding);
        solution.setNonBindingConstraints(nonBinding);
    }
}
