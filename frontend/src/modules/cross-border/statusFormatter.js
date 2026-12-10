/**
 * Centralized user-facing status, timezone (Asia/Kolkata), & timeline formatter
 * for Cross-Border Payments.
 */

const IST_DATE_TIME_FORMATTER = new Intl.DateTimeFormat("en-US", {
  timeZone: "Asia/Kolkata",
  month: "short",
  day: "numeric",
  year: "numeric",
  hour: "2-digit",
  minute: "2-digit",
  hour12: true,
});

/**
 * Formats an ISO timestamp (treating naive LocalDateTime strings without Z/offset as UTC)
 * into India Standard Time (Asia/Kolkata, 12-hour format: "Dec 10, 2026, 05:47 PM").
 */
export function formatIstDateTime(dateInput) {
  if (!dateInput) return "—";
  try {
    let normalized = dateInput;
    if (typeof dateInput === "string") {
      const trimmed = dateInput.trim();
      if (/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(trimmed) && !/(Z|[+-]\d{2}:?\d{2})$/i.test(trimmed)) {
        normalized = `${trimmed}Z`;
      }
    }
    const d = new Date(normalized);
    if (Number.isNaN(d.getTime())) {
      return String(dateInput);
    }
    return IST_DATE_TIME_FORMATTER.format(d);
  } catch {
    return String(dateInput);
  }
}

export function formatPaymentStatus(status) {
  const normalized = String(status || "").trim().toUpperCase();
  switch (normalized) {
    case "PENDING":
      return "PENDING";
    case "PROCESSING":
      return "PROCESSING";
    case "PROCESS_COMPLETED":
      return "Process Completed";
    case "SANDBOX_COMPLETED":
    case "COMPLETED":
    case "SETTLED":
      return "Payment Completed";
    case "FAILED":
    case "SANDBOX_FAILED":
      return "Payment Failed";
    case "BLOCKED":
      return "Payment Blocked";
    case "UNDER_REVIEW":
      return "Under Review";
    case "APPROVED":
      return "Approved";
    case "REJECTED":
      return "Rejected";
    default:
      return status || "PENDING";
  }
}

export function isSuccessStatus(status) {
  const normalized = String(status || "").trim().toUpperCase();
  return (
    normalized === "SANDBOX_COMPLETED" ||
    normalized === "COMPLETED" ||
    normalized === "SETTLED" ||
    normalized === "PROCESS_COMPLETED" ||
    normalized === "APPROVED"
  );
}

export function isFailureStatus(status) {
  const normalized = String(status || "").trim().toUpperCase();
  return (
    normalized === "FAILED" ||
    normalized === "SANDBOX_FAILED" ||
    normalized === "BLOCKED" ||
    normalized === "REJECTED"
  );
}

/**
 * Strips legacy sandbox/mock disclaimers and prefixes from user-facing descriptions/notes
 * while preserving recipient details, masked account info, and purpose.
 */
export function cleanUserFacingText(text) {
  if (!text) return "";
  let cleaned = String(text);

  // Remove [SANDBOX/MOCK], [SANDBOX], [MOCK] prefixes
  cleaned = cleaned.replace(/\[SANDBOX\/MOCK\]\s*/gi, "");
  cleaned = cleaned.replace(/\[SANDBOX\]\s*/gi, "");
  cleaned = cleaned.replace(/\[MOCK\]\s*/gi, "");

  // Remove trailing Mode: MOCK_SIMULATION / EXTERNAL_SANDBOX
  cleaned = cleaned.replace(/\.?\s*Mode:\s*(MOCK_SIMULATION|EXTERNAL_SANDBOX|SANDBOX|MOCK)\b\.?/gi, "");

  // Remove educational / no-real-funds disclaimers
  cleaned = cleaned.replace(/This is an educational demonstration[^.]*\./gi, "");
  cleaned = cleaned.replace(/No real funds were (transferred|moved|debited)[^.]*\./gi, "");
  cleaned = cleaned.replace(/No real funds have been debited[^.]*\./gi, "");
  cleaned = cleaned.replace(/No real debit has occurred[^.]*\./gi, "");
  cleaned = cleaned.replace(/no real bank account has been credited[^.]*\./gi, "");
  cleaned = cleaned.replace(/Illustrative USD credit recorded in demo ledger\./gi, "");
  cleaned = cleaned.replace(/This is a demo (event|failure scenario)\.?/gi, "");

  // Replace raw SANDBOX_COMPLETED / MOCK_SIMULATION tokens if present in text
  cleaned = cleaned.replace(/\bSANDBOX_COMPLETED\b/g, "Payment Completed");
  cleaned = cleaned.replace(/\bSANDBOX_FAILED\b/g, "Payment Failed");
  cleaned = cleaned.replace(/\bMOCK_SIMULATION\b/g, "Standard");

  // Clean up whitespace / trailing punctuation artifacts
  cleaned = cleaned.replace(/\s{2,}/g, " ").trim();
  if (cleaned && !/[.!?]$/.test(cleaned) && /Purpose:/i.test(cleaned)) {
    cleaned = `${cleaned}.`;
  }
  return cleaned;
}

/**
 * Normalizes chronological timeline events for user-facing display:
 * - If a completion event (SANDBOX_COMPLETED/COMPLETED/SETTLED) exists,
 *   a prior PROCESSING event is displayed as "Process Completed" with a green tick.
 * - Otherwise, PROCESSING remains "PROCESSING".
 */
export function formatTimelineEvents(events) {
  if (!Array.isArray(events)) return [];
  const hasCompleted = events.some((e) => {
    const st = String(e?.status || e?.newStatus || "").trim().toUpperCase();
    return st === "SANDBOX_COMPLETED" || st === "COMPLETED" || st === "SETTLED";
  });

  return events.map((evt) => {
    const rawStatus = String(evt?.status || evt?.newStatus || "").trim().toUpperCase();
    const rawMsg = evt?.message || evt?.description || "";

    if (rawStatus === "PROCESSING" && hasCompleted) {
      return {
        ...evt,
        displayStatus: "Process Completed",
        isCompletedStep: true,
        isFailedStep: false,
        displayDescription: "Payment instruction successfully processed.",
      };
    }

    if (rawStatus === "SANDBOX_COMPLETED" || rawStatus === "COMPLETED" || rawStatus === "SETTLED") {
      return {
        ...evt,
        displayStatus: "Payment Completed",
        isCompletedStep: true,
        isFailedStep: false,
        displayDescription: "Payment settlement successfully completed.",
      };
    }

    if (rawStatus === "FAILED" || rawStatus === "SANDBOX_FAILED") {
      return {
        ...evt,
        displayStatus: "Payment Failed",
        isCompletedStep: false,
        isFailedStep: true,
        displayDescription: cleanUserFacingText(rawMsg) || "Payment settlement failed.",
      };
    }

    if (rawStatus === "BLOCKED") {
      return {
        ...evt,
        displayStatus: "Payment Blocked",
        isCompletedStep: false,
        isFailedStep: true,
        displayDescription: cleanUserFacingText(rawMsg),
      };
    }

    return {
      ...evt,
      displayStatus: formatPaymentStatus(rawStatus),
      isCompletedStep: false,
      isFailedStep: false,
      displayDescription: cleanUserFacingText(rawMsg),
    };
  });
}
