import React from "react";
import { formatPaymentStatus, isFailureStatus, isSuccessStatus } from "../../statusFormatter";

export function Badge({ children, variant = "neutral", size = "md", icon: Icon }) {
  const variantClass = `badge-${variant}`;
  const sizeClass = `badge-${size}`;

  return (
    <span className={`badge ${variantClass} ${sizeClass}`}>
      {Icon && <Icon className="badge-icon" size={size === "sm" ? 12 : 14} />}
      <span>{children}</span>
    </span>
  );
}

export function RiskBadge({ level }) {
  const normalized = (level || "").toLowerCase();
  if (normalized === "low") {
    return <Badge variant="success">Low Risk</Badge>;
  }
  if (normalized === "medium") {
    return <Badge variant="warning">Medium Risk</Badge>;
  }
  if (normalized === "high") {
    return <Badge variant="danger">High Risk</Badge>;
  }
  return <Badge variant="neutral">{level || "Unknown"}</Badge>;
}

export function StatusBadge({ status }) {
  const normalized = (status || "").toUpperCase();
  const label = formatPaymentStatus(status);
  if (isSuccessStatus(normalized) || normalized === "CONFIRMED" || normalized === "OPERATIONAL" || normalized === "FEASIBLE") {
    return <Badge variant="success">{label}</Badge>;
  }
  if (normalized === "PROCESSING" || normalized === "OPTIMIZED_FEASIBLE") {
    return <Badge variant="info">{normalized === "OPTIMIZED_FEASIBLE" ? "Optimized" : label}</Badge>;
  }
  if (normalized === "DELAYED" || normalized === "UNDER_REVIEW") {
    return <Badge variant="warning">{label}</Badge>;
  }
  if (isFailureStatus(normalized) || normalized === "INFEASIBLE") {
    return <Badge variant="danger">{label}</Badge>;
  }
  return <Badge variant="neutral">{label || "PENDING"}</Badge>;
}
