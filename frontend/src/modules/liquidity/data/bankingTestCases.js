// Illustrative banking LP test cases for Simplex (2D/3D) and HiGHS (large-scale).
// Note: These are illustrative treasury optimization scenarios, not regulatory LCR/NSFR compliance models.

export const SIMPLEX_TEST_CASES = [
  {
    id: 'BANK_SIMPLEX_1',
    name: 'Test 1: Basic Treasury Allocation (Optimal Z=74.0)',
    description:
      'Allocate treasury funds among government treasury bills, corporate bonds, and bank deposits.',
    objectiveType: 'MAXIMIZE',
    expectedStatus: 'OPTIMAL',
    expectedObjective: 74.0,
    variables: [
      { name: 'TBill', objectiveCoefficient: 7.0, description: 'Government Treasury Bills', minValue: 0, maxValue: 100 },
      { name: 'CorpBond', objectiveCoefficient: 9.0, description: 'Corporate Bonds', minValue: 0, maxValue: 100 },
      { name: 'Deposit', objectiveCoefficient: 5.0, description: 'Bank Deposits', minValue: 0, maxValue: 100 },
    ],
    constraints: [
      { name: 'Total Portfolio Budget', coefficients: [1, 1, 1], operator: '<=', rhs: 10 },
      { name: 'Treasury Bill Cap', coefficients: [1, 0, 0], operator: '<=', rhs: 6 },
      { name: 'Corporate Bond Cap', coefficients: [0, 1, 0], operator: '<=', rhs: 5 },
      { name: 'Minimum Bank Deposit', coefficients: [0, 0, 1], operator: '>=', rhs: 1 },
      { name: 'Risk-Weighted Mix Limit', coefficients: [1, 2, 0], operator: '<=', rhs: 12 },
    ],
  },
  {
    id: 'BANK_SIMPLEX_2',
    name: 'Test 2: Liquidity Requirement (MIN Optimal Z=12.0)',
    description:
      'Minimize the cost of maintaining the required liquid asset position across Cash, T-Bills, and Repo.',
    objectiveType: 'MINIMIZE',
    expectedStatus: 'OPTIMAL',
    expectedObjective: 12.0,
    variables: [
      { name: 'Cash', objectiveCoefficient: 2.0, description: 'Vault & Central Bank Cash', minValue: 0, maxValue: 100 },
      { name: 'TBill', objectiveCoefficient: 1.0, description: 'Short-Term T-Bills', minValue: 0, maxValue: 100 },
      { name: 'Repo', objectiveCoefficient: 3.0, description: 'Overnight Repo Facility', minValue: 0, maxValue: 100 },
    ],
    constraints: [
      { name: 'Total Liquidity Requirement', coefficients: [1, 1, 1], operator: '>=', rhs: 8 },
      { name: 'Core Cash & T-Bill Floor', coefficients: [1, 1, 0], operator: '>=', rhs: 6 },
      { name: 'Minimum Cash Buffer', coefficients: [1, 0, 0], operator: '>=', rhs: 2 },
      { name: 'Minimum Repo Reserve', coefficients: [0, 0, 1], operator: '>=', rhs: 1 },
      { name: 'T-Bill Concentration Cap', coefficients: [0, 1, 0], operator: '<=', rhs: 5 },
    ],
  },
  {
    id: 'BANK_SIMPLEX_3',
    name: 'Test 3: Infeasible Investment Allocation',
    description:
      'Contradictory treasury investment allocation requirements where minimum floors exceed total budget.',
    objectiveType: 'MAXIMIZE',
    expectedStatus: 'INFEASIBLE',
    expectedObjective: null,
    variables: [
      { name: 'GSec', objectiveCoefficient: 6.5, description: 'Government Securities', minValue: 0, maxValue: 200 },
      { name: 'CorpBond', objectiveCoefficient: 8.0, description: 'Corporate Bonds', minValue: 0, maxValue: 200 },
    ],
    constraints: [
      { name: 'Total Capital Cap', coefficients: [1, 1], operator: '<=', rhs: 100 },
      { name: 'Minimum GSec Mandate', coefficients: [1, 0], operator: '>=', rhs: 70 },
      { name: 'Minimum CorpBond Mandate', coefficients: [0, 1], operator: '>=', rhs: 50 },
      { name: 'Spread Cap', coefficients: [1, -1], operator: '<=', rhs: 30 },
    ],
  },
  {
    id: 'BANK_SIMPLEX_4',
    name: 'Test 4: Unbounded Treasury Return',
    description:
      'Treasury return optimization model without an upper allocation or total budget restriction.',
    objectiveType: 'MAXIMIZE',
    expectedStatus: 'UNBOUNDED',
    expectedObjective: null,
    variables: [
      { name: 'Asset_A', objectiveCoefficient: 5.0, description: 'Unbounded Treasury Asset A', minValue: 0, maxValue: null },
      { name: 'Asset_B', objectiveCoefficient: 8.0, description: 'Unbounded Treasury Asset B', minValue: 0, maxValue: null },
    ],
    constraints: [
      { name: 'Relative Spread Only', coefficients: [1, -1], operator: '<=', rhs: 10 },
    ],
  },
  {
    id: 'BANK_SIMPLEX_5',
    name: 'Test 5: Bank Capital Allocation with Equality (Optimal Z=88.5)',
    description:
      'Allocate a fixed investment budget across government securities, corporate bonds, and cash.',
    objectiveType: 'MAXIMIZE',
    expectedStatus: 'OPTIMAL',
    expectedObjective: 88.5,
    variables: [
      { name: 'GSec', objectiveCoefficient: 8.5, description: 'Government Securities', minValue: 0, maxValue: 100 },
      { name: 'CorpBond', objectiveCoefficient: 11.0, description: 'Corporate Bonds', minValue: 0, maxValue: 100 },
      { name: 'Cash', objectiveCoefficient: 4.0, description: 'Cash Reserves', minValue: 0, maxValue: 100 },
    ],
    constraints: [
      { name: 'Exact Fixed Budget', coefficients: [1, 1, 1], operator: '=', rhs: 10 },
      { name: 'Minimum GSec Holding', coefficients: [1, 0, 0], operator: '>=', rhs: 1 },
      { name: 'Maximum GSec Holding', coefficients: [1, 0, 0], operator: '<=', rhs: 3 },
      { name: 'Minimum Cash Reserve', coefficients: [0, 0, 1], operator: '>=', rhs: 2 },
      { name: 'Corporate Bond Cap', coefficients: [0, 1, 0], operator: '<=', rhs: 5 },
    ],
  },
  {
    id: 'BANK_SIMPLEX_6',
    name: 'Test 6: Contradictory Variable Bounds (Infeasible)',
    description:
      'Treasury investment instrument with contradictory lower (500) and upper (300) allocation limits.',
    objectiveType: 'MAXIMIZE',
    expectedStatus: 'INFEASIBLE',
    expectedObjective: null,
    variables: [
      { name: 'X1', objectiveCoefficient: 7.0, description: 'Contradictory Instrument X1', minValue: 500, maxValue: 300 },
      { name: 'X2', objectiveCoefficient: 5.5, description: 'Instrument X2', minValue: 0, maxValue: 500 },
    ],
    constraints: [
      { name: 'Combined Budget Cap', coefficients: [1, 1], operator: '<=', rhs: 1000 },
    ],
  },
];

// Helper to build sparse constraint rows cleanly
function row(len, entries) {
  const arr = Array(len).fill(0);
  for (const [idx, val] of entries) {
    arr[idx] = val;
  }
  return arr;
}

const PORTFOLIO_VARS = [
  // 0..4: TBill
  'TBill_0_30', 'TBill_31_90', 'TBill_91_180', 'TBill_181_365', 'TBill_1_3Y',
  // 5..9: GSec
  'GSec_0_30', 'GSec_31_90', 'GSec_91_180', 'GSec_181_365', 'GSec_1_3Y',
  // 10..14: CorpBond
  'CorpBond_0_30', 'CorpBond_31_90', 'CorpBond_91_180', 'CorpBond_181_365', 'CorpBond_1_3Y',
  // 15..19: Deposit
  'Deposit_0_30', 'Deposit_31_90', 'Deposit_91_180', 'Deposit_181_365', 'Deposit_1_3Y',
  // 20..24: MoneyMarket
  'MoneyMarket_0_30', 'MoneyMarket_31_90', 'MoneyMarket_91_180', 'MoneyMarket_181_365', 'MoneyMarket_1_3Y',
];

const ALM_VARS = [
  // 0..10: 11 Assets
  'Cash_Vault', 'Cash_CentralBank', 'TBill_Short', 'TBill_Med',
  'GSec_1Y', 'GSec_3Y', 'CorpBond_IG', 'CorpBond_Short',
  'Interbank_Overnight', 'Interbank_Term', 'LongTerm_Infra',
  // 11..21: 11 Liabilities / Funding
  'Retail_Savings', 'Retail_Term_1Y', 'Retail_Term_3Y', 'Corp_Current',
  'Corp_Term_90D', 'Corp_Term_1Y', 'ShortTerm_Repo', 'Interbank_Borrowing',
  'CP_Issuance', 'Senior_Bond_3Y', 'Subordinated_Debt',
];

export const HIGHS_TEST_CASES = [
  {
    id: 'HIGHS_BANK_PORTFOLIO_25',
    name: 'Test 1: Bank-Wide Treasury Portfolio Optimization (25 Vars, 20 Constraints, MAX)',
    description:
      'Illustrative 25-variable treasury portfolio across 5 instrument categories and 5 maturity buckets maximizing annualized return.',
    objective: 'MAX',
    expectedStatus: 'OPTIMAL',
    variables: PORTFOLIO_VARS,
    // Illustrative annualized yield (%)
    coefficients: [
      6.4, 6.6, 6.75, 6.9, 7.1,
      6.7, 6.95, 7.15, 7.35, 7.6,
      7.4, 7.75, 8.05, 8.35, 8.75,
      6.5, 6.8, 7.05, 7.25, 7.45,
      6.6, 6.85, 7.0, 7.15, 7.25,
    ],
    lower_bounds: [
      20, 10, 0, 0, 0,
      10, 10, 10, 0, 0,
      0, 0, 0, 0, 0,
      15, 10, 0, 0, 0,
      15, 10, 0, 0, 0,
    ],
    upper_bounds: Array(25).fill(300),
    constraints: [
      { coefficients: Array(25).fill(1), operator: '<=', rhs: 2000 }, // 1. Total portfolio budget
      { coefficients: row(25, [0,1,2,3,4,5,6,7,8,9].map(i => [i, 1])), operator: '>=', rhs: 700 }, // 2. Min govt securities (TBill + GSec)
      { coefficients: row(25, [10,11,12,13,14].map(i => [i, 1])), operator: '<=', rhs: 450 }, // 3. Max corporate bonds
      { coefficients: row(25, [0,5,10,15,20].map(i => [i, 1])), operator: '>=', rhs: 250 }, // 4. Min 0-30D short-term liquidity
      { coefficients: row(25, [0,1,2,3,4].map(i => [i, 1])), operator: '<=', rhs: 600 }, // 5. Max TBill category
      { coefficients: row(25, [5,6,7,8,9].map(i => [i, 1])), operator: '<=', rhs: 700 }, // 6. Max GSec category
      { coefficients: row(25, [15,16,17,18,19].map(i => [i, 1])), operator: '<=', rhs: 500 }, // 7. Max Deposit category
      { coefficients: row(25, [20,21,22,23,24].map(i => [i, 1])), operator: '<=', rhs: 450 }, // 8. Max Money Market category
      { coefficients: row(25, [1,6,11,16,21].map(i => [i, 1])), operator: '>=', rhs: 200 }, // 9. Min 31-90D bucket
      { coefficients: row(25, [2,7,12,17,22].map(i => [i, 1])), operator: '<=', rhs: 500 }, // 10. Max 91-180D bucket
      { coefficients: row(25, [3,8,13,18,23].map(i => [i, 1])), operator: '<=', rhs: 500 }, // 11. Max 181-365D bucket
      { coefficients: row(25, [4,9,14,19,24].map(i => [i, 1])), operator: '<=', rhs: 450 }, // 12. Max 1-3Y long maturity
      { coefficients: row(25, [0,5,15,20,1,6,16,21].map(i => [i, 1])), operator: '>=', rhs: 600 }, // 13. Min liquid short-end (0-90D)
      { coefficients: row(25, [[13,1],[14,1]]), operator: '<=', rhs: 220 }, // 14. CorpBond long-end concentration
      { coefficients: row(25, [[14,1]]), operator: '<=', rhs: 120 }, // 15. Single-instrument cap CorpBond_1_3Y
      { coefficients: row(25, [[9,1]]), operator: '>=', rhs: 80 }, // 16. Min GSec_1_3Y anchor
      { coefficients: row(25, [[15,1],[16,1]]), operator: '>=', rhs: 100 }, // 17. Min short-term bank deposits
      { coefficients: row(25, [[20,1],[21,1]]), operator: '>=', rhs: 90 }, // 18. Min short-term money market
      { coefficients: row(25, [[4,1],[9,1],[14,1],[19,1],[24,1]]), operator: '>=', rhs: 150 }, // 19. Min 1-3Y duration floor
      { coefficients: Array(25).fill(1), operator: '>=', rhs: 1500 }, // 20. Min total invested capital
    ],
  },
  {
    id: 'HIGHS_BANK_ALM_22',
    name: 'Test 2: Bank Liquidity & Asset-Liability Optimization (22 Vars, 20 Constraints, MIN)',
    description:
      'Illustrative 22-variable ALM model (11 asset + 11 funding variables) minimizing total funding and liquidity carry cost.',
    objective: 'MIN',
    expectedStatus: 'OPTIMAL',
    variables: ALM_VARS,
    // Illustrative carry/funding cost (%)
    coefficients: [
      1.5, 1.2, 0.8, 0.9, 1.0, 1.3, 1.6, 1.1, 0.7, 0.95, 1.8,
      3.5, 5.2, 6.1, 1.8, 4.8, 5.6, 6.2, 6.5, 6.8, 7.2, 8.0,
    ],
    lower_bounds: [
      50, 80, 100, 50, 100, 50, 0, 0, 40, 0, 50,
      200, 100, 50, 100, 50, 0, 0, 0, 0, 50, 50,
    ],
    upper_bounds: [
      300, 400, 500, 400, 600, 500, 350, 300, 300, 250, 400,
      700, 600, 500, 500, 400, 400, 300, 250, 250, 400, 300,
    ],
    constraints: [
      // 1. Asset-Liability Balance: sum(Assets 0..10) - sum(Liabilities 11..21) = 0
      { coefficients: [...Array(11).fill(1), ...Array(11).fill(-1)], operator: '=', rhs: 0 },
      // 2. Minimum total balance sheet size
      { coefficients: [...Array(11).fill(1), ...Array(11).fill(0)], operator: '>=', rhs: 1800 },
      // 3. Maximum total balance sheet size
      { coefficients: [...Array(11).fill(1), ...Array(11).fill(0)], operator: '<=', rhs: 2400 },
      // 4. Minimum cash reserve (Vault + Central Bank)
      { coefficients: row(22, [[0,1],[1,1]]), operator: '>=', rhs: 220 },
      // 5. Minimum liquid assets (Cash + TBill + Overnight Interbank)
      { coefficients: row(22, [[0,1],[1,1],[2,1],[3,1],[8,1]]), operator: '>=', rhs: 650 },
      // 6. Minimum Government Securities (TBill + GSec)
      { coefficients: row(22, [[2,1],[3,1],[4,1],[5,1]]), operator: '>=', rhs: 600 },
      // 7. Maximum Corporate Bond exposure
      { coefficients: row(22, [[6,1],[7,1]]), operator: '<=', rhs: 350 },
      // 8. Minimum short-term interbank placements
      { coefficients: row(22, [[8,1],[9,1]]), operator: '>=', rhs: 120 },
      // 9. Maximum long-term illiquid infrastructure assets
      { coefficients: row(22, [[10,1]]), operator: '<=', rhs: 250 },
      // 10. Minimum stable retail deposits
      { coefficients: row(22, [[11,1],[12,1],[13,1]]), operator: '>=', rhs: 750 },
      // 11. Maximum wholesale short-term borrowing (Repo + Interbank + CP)
      { coefficients: row(22, [[17,1],[18,1],[19,1]]), operator: '<=', rhs: 350 },
      // 12. Minimum long-term funding (Retail 3Y + Senior + Subordinated)
      { coefficients: row(22, [[13,1],[20,1],[21,1]]), operator: '>=', rhs: 350 },
      // 13. Short-term maturity coverage (Liquid assets >= 1.1 * Short-term wholesale)
      { coefficients: row(22, [[0,1],[1,1],[2,1],[8,1],[17,-1.1],[18,-1.1],[19,-1.1]]), operator: '>=', rhs: 0 },
      // 14. Corporate deposit concentration cap
      { coefficients: row(22, [[14,1],[15,1],[16,1]]), operator: '<=', rhs: 650 },
      // 15. Minimum central bank balance ratio
      { coefficients: row(22, [[1,1]]), operator: '>=', rhs: 120 },
      // 16. Cap on subordinated debt
      { coefficients: row(22, [[21,1]]), operator: '<=', rhs: 150 },
      // 17. Cap on commercial paper issuance
      { coefficients: row(22, [[19,1]]), operator: '<=', rhs: 120 },
      // 18. Minimum 1Y+ GSec duration anchor
      { coefficients: row(22, [[4,1],[5,1]]), operator: '>=', rhs: 250 },
      // 19. Maturity mismatch bound (Long assets - Long funding <= 200)
      { coefficients: row(22, [[5,1],[6,1],[10,1],[13,-1],[20,-1],[21,-1]]), operator: '<=', rhs: 200 },
      // 20. Cash + Interbank >= 20% of Corporate Current deposits
      { coefficients: row(22, [[0,1],[1,1],[8,1],[14,-0.2]]), operator: '>=', rhs: 0 },
    ],
  },
  {
    id: 'HIGHS_TREASURY_35C',
    name: 'Test 3: Enterprise Liquidity & SLR Compliance (25 Vars, 35 Constraints, MAX)',
    description:
      'Full 35-constraint enterprise treasury model testing Data Grid pagination, sticky columns, and HiGHS/ojAlgo optimization.',
    objective: 'MAX',
    expectedStatus: 'OPTIMAL',
    variables: PORTFOLIO_VARS,
    coefficients: [
      6.10, 6.45, 6.65, 6.80, 6.95,
      6.70, 7.05, 7.25, 7.45, 7.65,
      7.40, 7.75, 7.95, 8.15, 8.35,
      6.50, 6.90, 7.15, 7.35, 7.55,
      6.25, 6.60, 6.85, 7.00, 7.15,
    ],
    lower_bounds: [
      20, 10, 0, 0, 0,
      10, 10, 10, 0, 0,
      0, 0, 0, 0, 0,
      15, 10, 0, 0, 0,
      15, 10, 0, 0, 0,
    ],
    upper_bounds: Array(25).fill(300),
    constraints: [
      { name: 'Total_Portfolio_Cap', description: 'Total invested treasury capital ceiling', coefficients: Array(25).fill(1), operator: '<=', rhs: 2000 },
      { name: 'Total_Portfolio_Floor', description: 'Minimum deployed treasury capital', coefficients: Array(25).fill(1), operator: '>=', rhs: 1500 },
      { name: 'Min_SLR_Govt_Total', description: 'Minimum statutory SLR sovereign securities', coefficients: row(25, [0,1,2,3,4,5,6,7,8,9].map(i => [i, 1])), operator: '>=', rhs: 700 },
      { name: 'Max_CorpBond_Total', description: 'Aggregate corporate credit exposure cap', coefficients: row(25, [10,11,12,13,14].map(i => [i, 1])), operator: '<=', rhs: 450 },
      { name: 'Min_0_30D_Liquidity', description: 'Minimum 0-30D overnight & ultra-short liquidity', coefficients: row(25, [0,5,10,15,20].map(i => [i, 1])), operator: '>=', rhs: 250 },
      { name: 'Max_TBill_Sleeve', description: 'Maximum T-Bill allocation cap', coefficients: row(25, [0,1,2,3,4].map(i => [i, 1])), operator: '<=', rhs: 600 },
      { name: 'Max_GSec_Sleeve', description: 'Maximum G-Sec allocation cap', coefficients: row(25, [5,6,7,8,9].map(i => [i, 1])), operator: '<=', rhs: 700 },
      { name: 'Max_Deposit_Sleeve', description: 'Maximum bank deposit placement cap', coefficients: row(25, [15,16,17,18,19].map(i => [i, 1])), operator: '<=', rhs: 500 },
      { name: 'Max_MoneyMkt_Sleeve', description: 'Maximum money market placement cap', coefficients: row(25, [20,21,22,23,24].map(i => [i, 1])), operator: '<=', rhs: 450 },
      { name: 'Min_31_90D_Bucket', description: 'Minimum 31-90D maturity ladder', coefficients: row(25, [1,6,11,16,21].map(i => [i, 1])), operator: '>=', rhs: 200 },
      { name: 'Max_91_180D_Bucket', description: 'Maximum 91-180D maturity ladder', coefficients: row(25, [2,7,12,17,22].map(i => [i, 1])), operator: '<=', rhs: 500 },
      { name: 'Max_181_365D_Bucket', description: 'Maximum 181-365D maturity ladder', coefficients: row(25, [3,8,13,18,23].map(i => [i, 1])), operator: '<=', rhs: 500 },
      { name: 'Max_1_3Y_Bucket', description: 'Maximum 1-3Y long duration ladder', coefficients: row(25, [4,9,14,19,24].map(i => [i, 1])), operator: '<=', rhs: 450 },
      { name: 'Min_0_90D_HQLA', description: 'Minimum 0-90D High-Quality Liquid Assets', coefficients: row(25, [0,5,15,20,1,6,16,21].map(i => [i, 1])), operator: '>=', rhs: 600 },
      { name: 'Max_CorpBond_LongEnd', description: 'Corporate bond long-end concentration limit', coefficients: row(25, [[13,1],[14,1]]), operator: '<=', rhs: 220 },
      { name: 'Max_CorpBond_1_3Y', description: 'Single-instrument cap on CorpBond 1-3Y', coefficients: row(25, [[14,1]]), operator: '<=', rhs: 120 },
      { name: 'Min_GSec_1_3Y_Anchor', description: 'Minimum GSec 1-3Y structural anchor', coefficients: row(25, [[9,1]]), operator: '>=', rhs: 80 },
      { name: 'Min_Short_Deposits', description: 'Minimum short-term bank deposits (0-90D)', coefficients: row(25, [[15,1],[16,1]]), operator: '>=', rhs: 100 },
      { name: 'Min_Short_MoneyMkt', description: 'Minimum short-term money market (0-90D)', coefficients: row(25, [[20,1],[21,1]]), operator: '>=', rhs: 90 },
      { name: 'Min_1_3Y_Duration', description: 'Minimum 1-3Y duration floor', coefficients: row(25, [[4,1],[9,1],[14,1],[19,1],[24,1]]), operator: '>=', rhs: 150 },
      { name: 'Max_TBill_0_30D', description: 'Single-bucket cap TBill 0-30D', coefficients: row(25, [[0,1]]), operator: '<=', rhs: 250 },
      { name: 'Max_TBill_31_90D', description: 'Single-bucket cap TBill 31-90D', coefficients: row(25, [[1,1]]), operator: '<=', rhs: 250 },
      { name: 'Max_GSec_0_30D', description: 'Single-bucket cap GSec 0-30D', coefficients: row(25, [[5,1]]), operator: '<=', rhs: 250 },
      { name: 'Max_GSec_31_90D', description: 'Single-bucket cap GSec 31-90D', coefficients: row(25, [[6,1]]), operator: '<=', rhs: 250 },
      { name: 'Max_CorpBond_0_30D', description: 'Single-bucket cap CorpBond 0-30D', coefficients: row(25, [[10,1]]), operator: '<=', rhs: 150 },
      { name: 'Max_CorpBond_31_90D', description: 'Single-bucket cap CorpBond 31-90D', coefficients: row(25, [[11,1]]), operator: '<=', rhs: 150 },
      { name: 'Max_Deposit_0_30D', description: 'Single-bucket cap Deposit 0-30D', coefficients: row(25, [[15,1]]), operator: '<=', rhs: 200 },
      { name: 'Max_Deposit_31_90D', description: 'Single-bucket cap Deposit 31-90D', coefficients: row(25, [[16,1]]), operator: '<=', rhs: 200 },
      { name: 'Max_MoneyMkt_0_30D', description: 'Single-bucket cap MoneyMkt 0-30D', coefficients: row(25, [[20,1]]), operator: '<=', rhs: 200 },
      { name: 'Max_MoneyMkt_31_90D', description: 'Single-bucket cap MoneyMkt 31-90D', coefficients: row(25, [[21,1]]), operator: '<=', rhs: 200 },
      { name: 'Min_TBill_Core', description: 'Minimum core T-Bill allocation', coefficients: row(25, [0,1,2].map(i => [i, 1])), operator: '>=', rhs: 180 },
      { name: 'Min_GSec_Core', description: 'Minimum core G-Sec allocation', coefficients: row(25, [5,6,7].map(i => [i, 1])), operator: '>=', rhs: 200 },
      { name: 'Max_Long_Credit_Risk', description: 'Combined long-term credit & deposit cap', coefficients: row(25, [[13,1],[14,1],[18,1],[19,1]]), operator: '<=', rhs: 400 },
      { name: 'Min_LCR_Buffer_Ratio', description: 'LCR liquid buffer >= 1.05x corporate sleeve', coefficients: row(25, [[0,1],[1,1],[5,1],[6,1],[10,-1.05],[11,-1.05],[12,-1.05]]), operator: '>=', rhs: 0 },
      { name: 'Max_Single_Counterparty_MM', description: 'Money market 181-365D + 1-3Y cap', coefficients: row(25, [[23,1],[24,1]]), operator: '<=', rhs: 220 },
    ],
  },
];

export function inferVariableCategory(name = '') {
  const n = String(name).toLowerCase();
  if (n.includes('tbill') || n.includes('gsec') || n.includes('govt') || n.includes('slr')) return 'Government Securities';
  if (n.includes('corp') || n.includes('bond') || n.includes('cp') || n.includes('infra')) return 'Corporate Credit';
  if (n.includes('deposit') || n.includes('retail') || n.includes('nostro')) return 'Bank Deposits';
  if (n.includes('cash') || n.includes('vault') || n.includes('central')) return 'Cash & Reserves';
  if (n.includes('moneymkt') || n.includes('repo') || n.includes('interbank') || n.includes('call')) return 'Money Market';
  if (n.includes('senior') || n.includes('sub') || n.includes('funding')) return 'Funding & Liabilities';
  return 'Treasury Instrument';
}
