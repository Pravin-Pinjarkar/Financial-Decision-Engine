package com.liquidex.dto;

public class ForecastDto {
    private String day;
    private String date;
    private Long projected;
    private Long minimum;
    private Double openingBalance;
    private Double inflows;
    private Double outflows;
    private Double netCashflow;
    private Double closingBalance;

    public ForecastDto() {}

    public ForecastDto(String day, Long projected, Long minimum) {
        this.day = day;
        this.projected = projected;
        this.minimum = minimum;
    }

    public ForecastDto(String day, String date, Long projected, Long minimum,
                       Double openingBalance, Double inflows, Double outflows,
                       Double netCashflow, Double closingBalance) {
        this.day = day;
        this.date = date;
        this.projected = projected;
        this.minimum = minimum;
        this.openingBalance = openingBalance;
        this.inflows = inflows;
        this.outflows = outflows;
        this.netCashflow = netCashflow;
        this.closingBalance = closingBalance;
    }

    public String getDay() { return day; }
    public void setDay(String day) { this.day = day; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public Long getProjected() { return projected; }
    public void setProjected(Long projected) { this.projected = projected; }

    public Long getMinimum() { return minimum; }
    public void setMinimum(Long minimum) { this.minimum = minimum; }

    public Double getOpeningBalance() { return openingBalance; }
    public void setOpeningBalance(Double openingBalance) { this.openingBalance = openingBalance; }

    public Double getInflows() { return inflows; }
    public void setInflows(Double inflows) { this.inflows = inflows; }

    public Double getOutflows() { return outflows; }
    public void setOutflows(Double outflows) { this.outflows = outflows; }

    public Double getNetCashflow() { return netCashflow; }
    public void setNetCashflow(Double netCashflow) { this.netCashflow = netCashflow; }

    public Double getClosingBalance() { return closingBalance; }
    public void setClosingBalance(Double closingBalance) { this.closingBalance = closingBalance; }
}
