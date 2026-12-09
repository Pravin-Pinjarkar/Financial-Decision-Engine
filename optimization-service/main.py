"""FastAPI microservice exposing genuine HiGHS linear programming solver.

Endpoints:
  GET  /health    - health check and solver availability
  POST /optimize  - solve an LP model supplied as JSON using genuine highspy
"""

import logging
import math
from typing import Dict, List, Literal, Optional

from fastapi import FastAPI, HTTPException
from fastapi.responses import JSONResponse
from pydantic import BaseModel, Field, validator

logger = logging.getLogger("highs_service")
logging.basicConfig(level=logging.INFO)

HIGHS_IMPORT_ERROR: Optional[str] = None
try:
    from highspy import Highs, HighsModelStatus, HighsStatus, ObjSense

    HAS_HIGHS = True
except Exception as exc:
    HAS_HIGHS = False
    HIGHS_IMPORT_ERROR = str(exc)
    logger.error("Failed to load genuine highspy solver: %s", exc)
    Highs = None
    HighsStatus = None
    HighsModelStatus = None
    ObjSense = None

app = FastAPI(title="FinView HiGHS LP Optimization Service")


class Constraint(BaseModel):
    coefficients: List[float]
    operator: Literal["<=", ">=", "="]
    rhs: float


class LPModel(BaseModel):
    objective: Literal["MAX", "MAXIMIZE", "MIN", "MINIMIZE"]
    variables: List[str]
    coefficients: List[float]
    constraints: List[Constraint]
    lower_bounds: List[float] = Field(default_factory=list)
    upper_bounds: List[Optional[float]] = Field(default_factory=list)

    @validator("coefficients")
    def coeff_len(cls, v, values):
        vars_ = values.get("variables")
        if vars_ and len(v) != len(vars_):
            raise ValueError("Number of objective coefficients must match number of variables")
        return v


def map_highs_status(model_status) -> str:
    if model_status == HighsModelStatus.kOptimal:
        return "OPTIMAL"
    if model_status == HighsModelStatus.kInfeasible:
        return "INFEASIBLE"
    if model_status == HighsModelStatus.kUnbounded:
        return "UNBOUNDED"
    if model_status == HighsModelStatus.kUnboundedOrInfeasible:
        return "INFEASIBLE_OR_UNBOUNDED"
    if model_status == HighsModelStatus.kTimeLimit:
        return "TIME_LIMIT"
    return "ERROR"


@app.get("/health")
def health_check():
    if not HAS_HIGHS:
        return JSONResponse(
            status_code=503,
            content={
                "status": "SOLVER_UNAVAILABLE",
                "detail": "The genuine HiGHS solver could not be loaded.",
            },
        )
    return {"status": "ok", "solver": "highspy"}


@app.post("/optimize")
def optimize(model: LPModel):
    if not HAS_HIGHS:
        return JSONResponse(
            status_code=503,
            content={
                "status": "SOLVER_UNAVAILABLE",
                "detail": "The genuine HiGHS solver could not be loaded.",
            },
        )

    num_vars = len(model.variables)
    if num_vars == 0:
        raise HTTPException(status_code=400, detail="At least 1 decision variable is required")
    if model.lower_bounds and len(model.lower_bounds) != num_vars:
        raise HTTPException(status_code=400, detail="lower_bounds length must match number of variables")
    if model.upper_bounds and len(model.upper_bounds) != num_vars:
        raise HTTPException(status_code=400, detail="upper_bounds length must match number of variables")
    for c in model.constraints:
        if len(c.coefficients) != num_vars:
            raise HTTPException(status_code=400, detail="Each constraint must match number of variables")
        if not math.isfinite(c.rhs) or any(not math.isfinite(x) for x in c.coefficients):
            raise HTTPException(status_code=400, detail="Constraint coefficients and RHS must be finite")

    if any(not math.isfinite(x) for x in model.coefficients):
        raise HTTPException(status_code=400, detail="Objective coefficients must be finite")

    lower = [float(x) for x in model.lower_bounds] if model.lower_bounds else [0.0] * num_vars
    upper = [
        float(x) if x is not None and math.isfinite(x) else math.inf
        for x in (model.upper_bounds if model.upper_bounds else [math.inf] * num_vars)
    ]

    for i in range(num_vars):
        if math.isnan(lower[i]):
            raise HTTPException(status_code=400, detail=f"Invalid NaN lower bound on {model.variables[i]}")
        if lower[i] > upper[i]:
            return {
                "status": "INFEASIBLE",
                "objective_value": None,
                "variables": {},
                "solver_time_seconds": 0.0,
                "constraint_slacks": [],
                "detail": f"Contradictory bounds on {model.variables[i]}: {lower[i]} > {upper[i]}",
            }

    highs = Highs()
    highs.setOptionValue("output_flag", False)

    sense = ObjSense.kMaximize if model.objective.upper().startswith("MAX") else ObjSense.kMinimize
    highs.changeObjectiveSense(sense)

    for i in range(num_vars):
        st = highs.addCol(float(model.coefficients[i]), float(lower[i]), float(upper[i]), 0, [], [])
        if st != HighsStatus.kOk:
            raise HTTPException(status_code=500, detail=f"Failed to add variable {model.variables[i]}: {st}")

    for cons in model.constraints:
        op = cons.operator
        rhs = float(cons.rhs)
        if op == "<=":
            lhs_bound, rhs_bound = -math.inf, rhs
        elif op == ">=":
            lhs_bound, rhs_bound = rhs, math.inf
        else:
            lhs_bound, rhs_bound = rhs, rhs

        indices = [col for col, coeff in enumerate(cons.coefficients) if coeff != 0]
        values = [float(coeff) for coeff in cons.coefficients if coeff != 0]
        st = highs.addRow(lhs_bound, rhs_bound, len(indices), indices, values)
        if st != HighsStatus.kOk:
            raise HTTPException(status_code=500, detail=f"Failed to add constraint: {st}")

    run_status = highs.run()
    run_time = float(highs.getRunTime())
    if run_status != HighsStatus.kOk:
        return {
            "status": "ERROR",
            "objective_value": None,
            "variables": {},
            "solver_time_seconds": run_time,
            "constraint_slacks": [],
            "detail": f"HiGHS run failed with status: {run_status}",
        }

    model_status = highs.getModelStatus()
    mapped_status = map_highs_status(model_status)
    if mapped_status != "OPTIMAL":
        return {
            "status": mapped_status,
            "objective_value": None,
            "variables": {},
            "solver_time_seconds": run_time,
            "constraint_slacks": [],
            "detail": f"HiGHS terminated with model status: {mapped_status}",
        }

    highs_solution = highs.getSolution()
    col_value = list(highs_solution.col_value)
    info = highs.getInfo()
    obj_val = float(info.objective_function_value)

    var_values: Dict[str, float] = {name: float(val) for name, val in zip(model.variables, col_value)}
    slacks: List[float] = []
    for cons in model.constraints:
        lhs = sum(c * v for c, v in zip(cons.coefficients, col_value))
        if cons.operator == "<=":
            slack = cons.rhs - lhs
        elif cons.operator == ">=":
            slack = lhs - cons.rhs
        else:
            slack = abs(cons.rhs - lhs)
        slacks.append(float(slack))

    return {
        "status": "OPTIMAL",
        "objective_value": obj_val,
        "variables": var_values,
        "solver_time_seconds": run_time,
        "constraint_slacks": slacks,
    }
