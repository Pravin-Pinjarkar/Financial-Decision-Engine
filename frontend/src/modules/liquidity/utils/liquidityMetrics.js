/**
 * Pure database-only aggregation helpers for the Liquidity module.
 * All totals are computed strictly from MongoDB records returned by
 * /api/summary, /api/branches, /api/constraints, /api/forecast, and /api/history.
 */

export function computeDatabaseLiquidityMetrics({ summary, branches = [], constraints = [] }) {
  const safeBranches = Array.isArray(branches) ? branches : [];
  const hasRecords = safeBranches.length > 0 || (summary && Number(summary.totalCash) > 0);

  const branchCashSum = safeBranches.reduce((sum, b) => sum + Number(b.cash ?? 0), 0);
  const branchMinSum = safeBranches.reduce((sum, b) => sum + Number(b.minimum ?? 0), 0);

  const availableLiquidity =
    safeBranches.length > 0
      ? branchCashSum
      : summary && summary.totalCash != null
        ? Number(summary.totalCash)
        : 0;

  const requiredLiquidity =
    safeBranches.length > 0
      ? branchMinSum
      : summary && summary.totalMinimumLiquidity != null
        ? Number(summary.totalMinimumLiquidity)
        : 0;

  const liquidityBuffer = availableLiquidity - requiredLiquidity;
  const utilizationPct = availableLiquidity > 0 ? (requiredLiquidity / availableLiquidity) * 100 : 0;

  const branchBreakdown = safeBranches.map((b) => {
    const cash = Number(b.cash ?? 0);
    const minimum = Number(b.minimum ?? 0);
    const contributionPct = availableLiquidity > 0 ? (cash / availableLiquidity) * 100 : 0;
    const status = cash < minimum ? 'Critical' : cash < minimum * 1.15 ? 'Watch' : 'Healthy';
    return {
      ...b,
      cash,
      minimum,
      surplus: cash - minimum,
      contributionPct,
      status,
    };
  });

  // Alerts strictly derived from persisted branch cash vs configured minimum threshold
  const alerts = [];
  branchBreakdown.forEach((b) => {
    if (b.status === 'Critical') {
      alerts.push({
        severity: 'Critical',
        title: `${b.name} below minimum buffer`,
        detail: `Available ₹${b.cash.toLocaleString('en-IN')} Cr < Required ₹${b.minimum.toLocaleString('en-IN')} Cr.`,
      });
    } else if (b.status === 'Watch') {
      alerts.push({
        severity: 'Watch',
        title: `${b.name} within 15% of minimum`,
        detail: `Buffer headroom is ₹${b.surplus.toLocaleString('en-IN', { maximumFractionDigits: 2 })} Cr.`,
      });
    }
  });

  let overallStatus = 'No Data';
  if (hasRecords) {
    if (alerts.some((a) => a.severity === 'Critical') || utilizationPct >= 90) {
      overallStatus = 'Critical';
    } else if (alerts.some((a) => a.severity === 'Watch') || utilizationPct >= 75) {
      overallStatus = 'Watch';
    } else {
      overallStatus = 'Healthy';
    }
  }

  return {
    hasRecords,
    availableLiquidity,
    requiredLiquidity,
    liquidityBuffer,
    utilizationPct,
    activeConstraintsCount: Array.isArray(constraints) ? constraints.length : summary?.activeConstraints || 0,
    branchBreakdown,
    alerts,
    overallStatus,
  };
}
