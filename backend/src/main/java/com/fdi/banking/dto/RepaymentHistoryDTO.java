package com.fdi.banking.dto;

import com.fdi.banking.model.RepaymentHistory;

import java.time.Instant;
import java.util.List;

public class RepaymentHistoryDTO {

    public record RepaymentRecordResponse(
            String id,
            String customerId,
            String loanAccount,
            String month,
            double paid,
            double balance,
            String status,
            Instant recordedAt,
            String source,
            boolean isLegacyRecord
    ) {
        public static RepaymentRecordResponse fromEntity(RepaymentHistory r) {
            boolean isLegacy = (r.getSource() == null || r.getSource().isBlank());
            String effectiveSource = isLegacy ? "IMPORTED_LEDGER" : r.getSource();
            return new RepaymentRecordResponse(
                    r.getId(),
                    r.getCustomerId(),
                    r.getLoanAccount(),
                    r.getMonth(),
                    r.getPaid(),
                    r.getBalance(),
                    r.getStatus(),
                    r.getRecordedAt(),
                    effectiveSource,
                    isLegacy
            );
        }
    }

    public record RepaymentHistoryPageResponse(
            List<RepaymentRecordResponse> content,
            int page,
            int size,
            long totalElements,
            int totalPages,
            boolean first,
            boolean last,
            boolean empty
    ) {}

    public record ImportRowError(
            int rowNumber,
            String customerId,
            String loanAccount,
            String externalReference,
            String reason
    ) {}

    public record ImportPreviewRow(
            int rowNumber,
            String customerId,
            String loanAccount,
            String month,
            double paidAmount,
            double balance,
            String status,
            Instant recordedAt,
            String externalReference,
            String outcome,
            String reason
    ) {}

    public record RepaymentImportSummaryResponse(
            boolean dryRun,
            boolean committed,
            String bankId,
            int totalRows,
            int validRows,
            int importedRows,
            int duplicateRows,
            int rejectedRows,
            List<ImportPreviewRow> previewRows,
            List<ImportRowError> errors
    ) {}
}

