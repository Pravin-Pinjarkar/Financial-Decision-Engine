package com.liquidex.optimization;

import com.liquidex.dto.HighsOptimizationRequestDto;
import com.liquidex.dto.HighsOptimizationResultDto;
import com.liquidex.simplex.model.LpConstraint;
import com.liquidex.simplex.model.LpModel;
import com.liquidex.simplex.model.LpVariable;
import com.liquidex.simplex.model.SimplexSolution;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Component
public class OptimizationSolutionValidator {

    public static final double BOUND_AND_CONSTRAINT_TOLERANCE = 1e-5;
    public static final double OBJECTIVE_REL_TOLERANCE = 1e-4;
    public static final double OBJECTIVE_ABS_TOLERANCE = 1e-5;

    public record ValidationResult(boolean valid, List<String> errors) {
        public String summary() {
            return errors == null || errors.isEmpty() ? "" : String.join("; ", errors);
        }
    }

    public ValidationResult validateSimplexSolution(LpModel model, SimplexSolution solution) {
        List<String> errors = new ArrayList<>();
        if (model == null || solution == null) {
            errors.add("Model or solution is null.");
            return new ValidationResult(false, errors);
        }
        if (!"OPTIMAL".equalsIgnoreCase(solution.getStatus())) {
            // Non-optimal statuses (INFEASIBLE, UNBOUNDED, ERROR, etc.) are not validated as optimal allocations
            return new ValidationResult(true, errors);
        }

        List<LpVariable> vars = model.getVariables() != null ? model.getVariables() : List.of();
        Map<String, Double> allocations = solution.getVariableAllocations();
        if (allocations == null) {
            errors.add("Missing variable allocations map.");
            return new ValidationResult(false, errors);
        }

        // A & B. Decision variables finiteness + variable bounds
        double recalculatedObj = 0.0;
        for (LpVariable v : vars) {
            Double val = allocations.get(v.getName());
            if (val == null) {
                errors.add("Missing decision variable: " + v.getName());
                continue;
            }
            if (!Double.isFinite(val)) {
                errors.add("Non-finite value for variable " + v.getName() + ": " + val);
                continue;
            }

            double lb = v.getMinValue();
            Double ub = v.getMaxValue();
            if (ub != null && lb > ub + BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Contradictory bounds on variable " + v.getName() + " (" + lb + " > " + ub + ").");
            }
            if (Double.isFinite(lb) && val < lb - BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Variable " + v.getName() + " = " + val + " violates lower bound " + lb);
            }
            if (ub != null && Double.isFinite(ub) && val > ub + BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Variable " + v.getName() + " = " + val + " violates upper bound " + ub);
            }

            recalculatedObj += v.getObjectiveCoefficient() * val;
        }

        // C. Constraints
        List<LpConstraint> constraints = model.getConstraints() != null ? model.getConstraints() : List.of();
        for (int i = 0; i < constraints.size(); i++) {
            LpConstraint c = constraints.get(i);
            String cName = c.getName() != null ? c.getName() : "Constraint_" + (i + 1);
            List<Double> coeffs = c.getCoefficients() != null ? c.getCoefficients() : List.of();
            double lhs = 0.0;
            boolean finiteLhs = true;
            for (int j = 0; j < vars.size(); j++) {
                Double val = allocations.get(vars.get(j).getName());
                if (val == null || !Double.isFinite(val)) {
                    finiteLhs = false;
                    break;
                }
                double coef = j < coeffs.size() && coeffs.get(j) != null ? coeffs.get(j) : 0.0;
                lhs += coef * val;
            }
            if (!finiteLhs) continue;

            double rhs = c.getRhs();
            String op = c.getOperator() != null ? c.getOperator().trim() : "<=";
            if ("<=".equals(op)) {
                if (lhs > rhs + BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Constraint '" + cName + "' violated: " + lhs + " > " + rhs);
                }
            } else if (">=".equals(op)) {
                if (lhs < rhs - BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Constraint '" + cName + "' violated: " + lhs + " < " + rhs);
                }
            } else if ("=".equals(op) || "==".equals(op)) {
                if (Math.abs(lhs - rhs) > BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Equality constraint '" + cName + "' violated: " + lhs + " != " + rhs);
                }
            } else {
                errors.add("Unsupported constraint operator '" + op + "' on '" + cName + "'");
            }
        }

        // D. Objective consistency
        double reportedObj = solution.getObjectiveValue();
        if (!Double.isFinite(reportedObj)) {
            errors.add("Reported objective value is non-finite: " + reportedObj);
        } else if (!objectiveMatches(recalculatedObj, reportedObj)) {
            errors.add("Objective mismatch: reported " + reportedObj + ", recalculated " + recalculatedObj);
        }

        return new ValidationResult(errors.isEmpty(), errors);
    }

    public ValidationResult validateHighsSolution(
            HighsOptimizationRequestDto request,
            HighsOptimizationResultDto result) {
        List<String> errors = new ArrayList<>();
        if (request == null || result == null) {
            errors.add("Request or result is null.");
            return new ValidationResult(false, errors);
        }
        if (!"OPTIMAL".equalsIgnoreCase(result.getStatus())) {
            return new ValidationResult(true, errors);
        }

        List<String> varNames = request.getVariables() != null ? request.getVariables() : List.of();
        List<Double> coeffs = request.getCoefficients() != null ? request.getCoefficients() : List.of();
        List<Double> lowers = request.getLower_bounds() != null ? request.getLower_bounds() : List.of();
        List<Double> uppers = request.getUpper_bounds() != null ? request.getUpper_bounds() : List.of();
        Map<String, Double> allocations = result.getVariables();

        if (allocations == null) {
            errors.add("Missing variable allocations map.");
            return new ValidationResult(false, errors);
        }

        double recalculatedObj = 0.0;
        for (int i = 0; i < varNames.size(); i++) {
            String name = varNames.get(i);
            Double val = allocations.get(name);
            if (val == null) {
                errors.add("Missing decision variable: " + name);
                continue;
            }
            if (!Double.isFinite(val)) {
                errors.add("Non-finite value for variable " + name + ": " + val);
                continue;
            }

            double lb = i < lowers.size() && lowers.get(i) != null ? lowers.get(i) : 0.0;
            Double ub = i < uppers.size() ? uppers.get(i) : null;
            if (ub != null && lb > ub + BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Contradictory bounds on variable " + name + " (" + lb + " > " + ub + ").");
            }
            if (Double.isFinite(lb) && val < lb - BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Variable " + name + " = " + val + " violates lower bound " + lb);
            }
            if (ub != null && Double.isFinite(ub) && val > ub + BOUND_AND_CONSTRAINT_TOLERANCE) {
                errors.add("Variable " + name + " = " + val + " violates upper bound " + ub);
            }

            double objCoef = i < coeffs.size() && coeffs.get(i) != null ? coeffs.get(i) : 0.0;
            recalculatedObj += objCoef * val;
        }

        List<HighsOptimizationRequestDto.HighsConstraintDto> constraints =
                request.getConstraints() != null ? request.getConstraints() : List.of();
        for (int i = 0; i < constraints.size(); i++) {
            HighsOptimizationRequestDto.HighsConstraintDto c = constraints.get(i);
            List<Double> cCoeffs = c.getCoefficients() != null ? c.getCoefficients() : List.of();
            double lhs = 0.0;
            boolean finiteLhs = true;
            for (int j = 0; j < varNames.size(); j++) {
                Double val = allocations.get(varNames.get(j));
                if (val == null || !Double.isFinite(val)) {
                    finiteLhs = false;
                    break;
                }
                double coef = j < cCoeffs.size() && cCoeffs.get(j) != null ? cCoeffs.get(j) : 0.0;
                lhs += coef * val;
            }
            if (!finiteLhs) continue;

            double rhs = c.getRhs() != null ? c.getRhs() : 0.0;
            String op = c.getOperator() != null ? c.getOperator().trim() : "<=";
            if ("<=".equals(op)) {
                if (lhs > rhs + BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Constraint #" + (i + 1) + " violated: " + lhs + " > " + rhs);
                }
            } else if (">=".equals(op)) {
                if (lhs < rhs - BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Constraint #" + (i + 1) + " violated: " + lhs + " < " + rhs);
                }
            } else if ("=".equals(op) || "==".equals(op)) {
                if (Math.abs(lhs - rhs) > BOUND_AND_CONSTRAINT_TOLERANCE) {
                    errors.add("Equality constraint #" + (i + 1) + " violated: " + lhs + " != " + rhs);
                }
            } else {
                errors.add("Unsupported constraint operator '" + op + "' on constraint #" + (i + 1));
            }
        }

        Double reportedObj = result.getObjective_value();
        if (reportedObj == null || !Double.isFinite(reportedObj)) {
            errors.add("Reported objective value is missing or non-finite: " + reportedObj);
        } else if (!objectiveMatches(recalculatedObj, reportedObj)) {
            errors.add("Objective mismatch: reported " + reportedObj + ", recalculated " + recalculatedObj);
        }

        return new ValidationResult(errors.isEmpty(), errors);
    }

    private boolean objectiveMatches(double recalculated, double reported) {
        double diff = Math.abs(recalculated - reported);
        double scale = Math.max(1.0, Math.max(Math.abs(recalculated), Math.abs(reported)));
        return diff <= Math.max(OBJECTIVE_ABS_TOLERANCE, OBJECTIVE_REL_TOLERANCE * scale);
    }
}
