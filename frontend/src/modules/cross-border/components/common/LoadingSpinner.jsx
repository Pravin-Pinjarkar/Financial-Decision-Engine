import React from "react";
import { BankingLoader } from "@/components/BankingLoader";

export function LoadingSpinner({ text = "Loading data...", center = false }) {
  const content = <BankingLoader compact message={text} />;

  if (center) {
    return <div className="loading-spinner-centered">{content}</div>;
  }

  return content;
}

export function EmptyState({ icon: Icon, title, description, action }) {
  return (
    <div className="empty-state">
      {Icon && (
        <div className="empty-state-icon-wrap">
          <Icon size={32} className="empty-state-icon" />
        </div>
      )}
      <h4 className="empty-state-title">{title}</h4>
      {description && <p className="empty-state-description">{description}</p>}
      {action && <div className="empty-state-action">{action}</div>}
    </div>
  );
}
