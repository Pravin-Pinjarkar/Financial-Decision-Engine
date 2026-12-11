package com.fdi.banking.service;

import com.fdi.banking.dto.RepaymentHistoryDTO.*;
import com.fdi.banking.model.Customer;
import com.fdi.banking.model.Loan;
import com.fdi.banking.model.NegotiationRequest;
import com.fdi.banking.model.RepaymentHistory;
import com.fdi.banking.repository.CustomerRepository;
import com.fdi.banking.repository.LoanRepository;
import com.fdi.banking.repository.NegotiationRequestRepository;
import com.fdi.banking.repository.RepaymentHistoryRepository;
import com.fdi.banking.security.UserPrincipal;
import com.finview.platform.security.BankContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.regex.Pattern;

@Service
public class RepaymentHistoryService {

    private static final Pattern LOAN_ACCOUNT_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9\\-_]{2,49}$");
    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final Pattern EXTERNAL_REF_PATTERN = Pattern.compile("^[A-Za-z0-9][A-Za-z0-9\\-_.:]{1,79}$");
    private static final long MAX_CSV_BYTES = 2L * 1024L * 1024L;
    private static final int MAX_CSV_ROWS = 5000;
    private static final String IMPORTED_LEDGER_SOURCE = "IMPORTED_LEDGER";

    private static final List<String> REQUIRED_HEADERS = List.of(
            "customerid", "loanaccount", "month", "paidamount", "balance", "status", "recordedat");

    private static final Set<String> ALLOWED_STATUSES = Set.of(
            "PAID", "PARTIAL", "OVERDUE", "PENDING", "DEFAULTED", "MISSED");

    private static final Set<String> ALLOWED_SOURCES = Set.of(
            IMPORTED_LEDGER_SOURCE);

    private final RepaymentHistoryRepository repaymentHistoryRepository;
    private final NegotiationRequestRepository negotiationRequestRepository;
    private CustomerRepository customerRepository;
    private LoanRepository loanRepository;

    @Autowired
    public RepaymentHistoryService(
            RepaymentHistoryRepository repaymentHistoryRepository,
            NegotiationRequestRepository negotiationRequestRepository) {
        this.repaymentHistoryRepository = repaymentHistoryRepository;
        this.negotiationRequestRepository = negotiationRequestRepository;
    }

    @Autowired(required = false)
    public void setCustomerRepository(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Autowired(required = false)
    public void setLoanRepository(LoanRepository loanRepository) {
        this.loanRepository = loanRepository;
    }

    public RepaymentHistoryPageResponse getRepaymentHistoryForCustomer(
            String customerId,
            UserPrincipal principal,
            Integer page,
            Integer size,
            String loanAccount,
            String status,
            String source) {

        if (principal == null || !principal.isCustomer() || !Objects.equals(principal.getCustomerId(), customerId)) {
            throw new AccessDeniedException("Access denied: You can only view your own repayment history");
        }

        return fetchPaginatedHistory(customerId, page, size, loanAccount, status, source);
    }

    public RepaymentHistoryPageResponse getRepaymentHistoryForManager(
            String negotiationCaseId,
            UserPrincipal principal,
            Integer page,
            Integer size,
            String loanAccount,
            String status,
            String source) {

        if (principal == null || !principal.isCreditManager()) {
            throw new AccessDeniedException(
                    "Access denied: Only credit managers can view repayment history for negotiation cases");
        }

        NegotiationRequest request = negotiationRequestRepository.findByRequestId(negotiationCaseId)
                .or(() -> negotiationRequestRepository.findById(negotiationCaseId))
                .orElseThrow(() -> new NoSuchElementException("Negotiation case not found: " + negotiationCaseId));

        BankContext.assertResourceBelongsToCurrentBank(request.getBankId(), "negotiation case");
        String customerId = request.getCustomerId();
        String effectiveLoanAccount = (loanAccount != null)
                ? loanAccount
                : (request.getLoanAccount() != null && !request.getLoanAccount().isBlank()
                        ? request.getLoanAccount()
                        : null);

        return fetchPaginatedHistory(customerId, page, size, effectiveLoanAccount, status, source);
    }

    private RepaymentHistoryPageResponse fetchPaginatedHistory(
            String customerId,
            Integer page,
            Integer size,
            String loanAccount,
            String status,
            String source) {

        int resolvedPage = page != null ? page : 0;
        int resolvedSize = size != null ? size : 20;

        if (resolvedPage < 0) {
            throw new IllegalArgumentException("Page index must not be negative");
        }
        if (resolvedSize < 1 || resolvedSize > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }

        String validatedLoanAccount = null;
        if (loanAccount != null) {
            String trimmed = loanAccount.trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("Loan account filter must not be blank");
            }
            if (!LOAN_ACCOUNT_PATTERN.matcher(trimmed).matches()) {
                throw new IllegalArgumentException("Invalid loan account format: " + loanAccount);
            }
            validatedLoanAccount = trimmed;
        }

        String normalizedStatus = null;
        if (status != null) {
            if (status.isBlank()) {
                throw new IllegalArgumentException("Payment status filter must not be blank");
            }
            normalizedStatus = status.trim().toUpperCase();
            if (!ALLOWED_STATUSES.contains(normalizedStatus)) {
                throw new IllegalArgumentException("Invalid payment status filter: " + status);
            }
        }

        String normalizedSource = null;
        if (source != null) {
            if (source.isBlank()) {
                throw new IllegalArgumentException("Record source filter must not be blank");
            }
            normalizedSource = source.trim().toUpperCase();
            if (!ALLOWED_SOURCES.contains(normalizedSource)) {
                throw new IllegalArgumentException("Invalid record source filter: " + source);
            }
        }

        final String finalLoanAccount = validatedLoanAccount;
        final String finalStatus = normalizedStatus;
        final String finalSource = normalizedSource;

        List<RepaymentHistory> all = repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc(customerId);
        List<RepaymentHistory> filtered = all.stream()
                .filter(rh -> BankContext.matchesCurrentBank(rh.getBankId()))
                .filter(rh -> finalLoanAccount == null || Objects.equals(rh.getLoanAccount(), finalLoanAccount))
                .filter(rh -> finalStatus == null || (rh.getStatus() != null && rh.getStatus().equalsIgnoreCase(finalStatus)))
                .filter(rh -> {
                    if (finalSource == null) return true;
                    if ("IMPORTED_LEDGER".equals(finalSource)) {
                        return rh.getSource() == null || rh.getSource().isEmpty() || "IMPORTED_LEDGER".equals(rh.getSource());
                    }
                    return Objects.equals(rh.getSource(), finalSource);
                })
                .sorted(Comparator.comparing(RepaymentHistory::getRecordedAt, Comparator.nullsLast(Comparator.reverseOrder()))
                        .thenComparing(RepaymentHistory::getId, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();

        long totalElements = filtered.size();
        int totalPages = totalElements == 0 ? 0 : (int) Math.ceil((double) totalElements / resolvedSize);
        int fromIndex = Math.min(resolvedPage * resolvedSize, filtered.size());
        int toIndex = Math.min(fromIndex + resolvedSize, filtered.size());

        List<RepaymentRecordResponse> records = filtered.subList(fromIndex, toIndex).stream()
                .map(RepaymentRecordResponse::fromEntity)
                .toList();

        return new RepaymentHistoryPageResponse(
                records,
                resolvedPage,
                resolvedSize,
                totalElements,
                totalPages,
                resolvedPage == 0,
                totalPages == 0 || resolvedPage >= totalPages - 1,
                records.isEmpty());
    }

    public RepaymentImportSummaryResponse importHistoricalLedgerCsv(
            MultipartFile file,
            UserPrincipal principal,
            boolean dryRun) {
        return importHistoricalLedgerCsv(file, principal, dryRun, null);
    }

    public RepaymentImportSummaryResponse importHistoricalLedgerCsv(
            MultipartFile file,
            UserPrincipal principal,
            boolean dryRun,
            String negotiationCaseId) {

        if (principal == null || !principal.isCreditManager()) {
            throw new AccessDeniedException(
                    "Access denied: Only authorized credit managers or financial analysts can import repayment history");
        }

        String authenticatedBankId = BankContext.getCurrentPrincipal() != null
                ? BankContext.requireBankIdForConfidentialAccess()
                : BankContext.DEFAULT_BANK_ID;

        NegotiationRequest selectedCase = null;
        if (negotiationCaseId != null && !negotiationCaseId.isBlank()) {
            String trimmedCaseId = negotiationCaseId.trim();
            selectedCase = negotiationRequestRepository.findByRequestId(trimmedCaseId)
                    .or(() -> negotiationRequestRepository.findById(trimmedCaseId))
                    .orElseThrow(() -> new NoSuchElementException("Negotiation case not found: " + trimmedCaseId));
            BankContext.assertResourceBelongsToCurrentBank(selectedCase.getBankId(), "negotiation case");
        }

        validateCsvFile(file);

        List<String> lines = readLines(file);
        if (lines.isEmpty()) {
            throw new IllegalArgumentException("CSV file is empty.");
        }

        List<String> headerCells = parseCsvLine(stripUtf8Bom(lines.get(0)));
        Map<String, Integer> headerIndex = buildAndValidateHeaderMap(headerCells);

        List<ImportPreviewRow> previewRows = new ArrayList<>();
        List<ImportRowError> errors = new ArrayList<>();
        List<RepaymentHistory> recordsToPersist = new ArrayList<>();

        Set<String> seenExternalRefsInFile = new HashSet<>();
        Set<String> seenFingerprintsInFile = new HashSet<>();
        Map<String, Customer> customerCache = new HashMap<>();
        Map<String, List<Loan>> loanCache = new HashMap<>();
        Map<String, List<RepaymentHistory>> legacyHistoryCache = new HashMap<>();

        int totalRows = 0;
        int validRows = 0;
        int duplicateRows = 0;
        int rejectedRows = 0;

        for (int i = 1; i < lines.size(); i++) {
            String rawLine = lines.get(i);
            if (rawLine == null || rawLine.trim().isEmpty()) {
                continue;
            }
            totalRows++;
            if (totalRows > MAX_CSV_ROWS) {
                throw new IllegalArgumentException("CSV exceeds maximum allowed row limit of " + MAX_CSV_ROWS + ".");
            }

            int rowNum = i + 1;
            List<String> cells = parseCsvLine(rawLine);
            if (cells.size() < headerIndex.size() && cells.size() < REQUIRED_HEADERS.size()) {
                String msg = "Malformed row: expected at least " + REQUIRED_HEADERS.size() + " columns, found " + cells.size();
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, "", "", "", msg));
                previewRows.add(new ImportPreviewRow(rowNum, "", "", "", 0, 0, "", null, "", "REJECTED", msg));
                continue;
            }

            String customerId = getCell(cells, headerIndex, "customerid");
            String loanAccount = getCell(cells, headerIndex, "loanaccount");
            String month = getCell(cells, headerIndex, "month");
            String paidRaw = getCell(cells, headerIndex, "paidamount");
            String balanceRaw = getCell(cells, headerIndex, "balance");
            String statusRaw = getCell(cells, headerIndex, "status");
            String recordedAtRaw = getCell(cells, headerIndex, "recordedat");
            String externalRef = getCell(cells, headerIndex, "externalreference");

            if (customerId.isEmpty() || loanAccount.isEmpty() || month.isEmpty()
                    || paidRaw.isEmpty() || balanceRaw.isEmpty() || statusRaw.isEmpty() || recordedAtRaw.isEmpty()) {
                String msg = "Missing required column value(s)";
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, 0, 0, statusRaw, null, externalRef, "REJECTED", msg));
                continue;
            }

            if (!LOAN_ACCOUNT_PATTERN.matcher(loanAccount).matches()) {
                String msg = "Invalid loanAccount format: " + loanAccount;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, 0, 0, statusRaw, null, externalRef, "REJECTED", msg));
                continue;
            }

            if (!MONTH_PATTERN.matcher(month).matches()) {
                String msg = "Invalid month format (expected YYYY-MM): " + month;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, 0, 0, statusRaw, null, externalRef, "REJECTED", msg));
                continue;
            }

            BigDecimal paidAmount;
            BigDecimal balanceAmount;
            try {
                paidAmount = parseNonNegativeAmount(paidRaw, "paidAmount");
                balanceAmount = parseNonNegativeAmount(balanceRaw, "balance");
            } catch (IllegalArgumentException ex) {
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, ex.getMessage()));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, 0, 0, statusRaw, null, externalRef, "REJECTED", ex.getMessage()));
                continue;
            }

            String normalizedStatus = statusRaw.trim().toUpperCase(Locale.ROOT);
            if (!ALLOWED_STATUSES.contains(normalizedStatus)) {
                String msg = "Unsupported repayment status: " + statusRaw + " (allowed: " + String.join(", ", ALLOWED_STATUSES) + ")";
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), statusRaw, null, externalRef, "REJECTED", msg));
                continue;
            }

            Instant recordedAt;
            try {
                recordedAt = parseRecordedAt(recordedAtRaw);
            } catch (DateTimeParseException ex) {
                String msg = "Invalid recordedAt date/timestamp (expected YYYY-MM-DD or ISO-8601 UTC e.g. 2026-01-10T10:30:00Z): " + recordedAtRaw;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, null, externalRef, "REJECTED", msg));
                continue;
            }

            if (selectedCase != null) {
                if (!Objects.equals(customerId, selectedCase.getCustomerId())) {
                    String msg = "Row customerId (" + customerId + ") does not match selected case customer (" + selectedCase.getCustomerId() + ")";
                    rejectedRows++;
                    errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                    previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt, externalRef, "REJECTED", msg));
                    continue;
                }
                if (selectedCase.getLoanAccount() != null && !selectedCase.getLoanAccount().isBlank()
                        && !Objects.equals(loanAccount, selectedCase.getLoanAccount())) {
                    String msg = "Row loanAccount (" + loanAccount + ") does not match selected case loan (" + selectedCase.getLoanAccount() + ")";
                    rejectedRows++;
                    errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                    previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt, externalRef, "REJECTED", msg));
                    continue;
                }
            }

            if (!externalRef.isEmpty() && !EXTERNAL_REF_PATTERN.matcher(externalRef).matches()) {
                String msg = "Invalid externalReference format: " + externalRef;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt, externalRef, "REJECTED", msg));
                continue;
            }

            // Validate customer & bank ownership (cross-bank throws AccessDeniedException)
            Customer customer = resolveAndValidateCustomer(customerId, authenticatedBankId, customerCache);
            if (customer == null) {
                String msg = "Customer not found: " + customerId;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt, externalRef, "REJECTED", msg));
                continue;
            }

            // Validate loan ownership for this customer & bank
            if (!hasMatchingLoanForCustomer(customerId, loanAccount, authenticatedBankId, loanCache)) {
                String msg = "Loan account " + loanAccount + " does not belong to customer " + customerId + " in bank " + authenticatedBankId;
                rejectedRows++;
                errors.add(new ImportRowError(rowNum, customerId, loanAccount, externalRef, msg));
                previewRows.add(new ImportPreviewRow(rowNum, customerId, loanAccount, month, paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt, externalRef, "REJECTED", msg));
                continue;
            }

            String fingerprint = computeFingerprint(
                    authenticatedBankId, customerId, loanAccount, month,
                    paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt);

            boolean isDuplicate = isDuplicateRecord(
                    authenticatedBankId, customerId, loanAccount, month,
                    paidAmount.doubleValue(), balanceAmount.doubleValue(), normalizedStatus, recordedAt,
                    externalRef, fingerprint,
                    seenExternalRefsInFile, seenFingerprintsInFile, legacyHistoryCache);

            if (isDuplicate) {
                duplicateRows++;
                String dupMsg = !externalRef.isEmpty()
                        ? "Duplicate transaction (externalReference: " + externalRef + ")"
                        : "Duplicate transaction matching existing ledger fingerprint";
                previewRows.add(new ImportPreviewRow(
                        rowNum, customerId, loanAccount, month,
                        paidAmount.doubleValue(), balanceAmount.doubleValue(),
                        normalizedStatus, recordedAt, externalRef, "DUPLICATE", dupMsg));
                continue;
            }

            if (!externalRef.isEmpty()) {
                seenExternalRefsInFile.add(customerId + "|" + externalRef);
            }
            seenFingerprintsInFile.add(fingerprint);

            validRows++;
            previewRows.add(new ImportPreviewRow(
                    rowNum, customerId, loanAccount, month,
                    paidAmount.doubleValue(), balanceAmount.doubleValue(),
                    normalizedStatus, recordedAt, externalRef, "VALID", null));

            recordsToPersist.add(RepaymentHistory.builder()
                    .id("RH-" + UUID.randomUUID().toString().substring(0, 12).toUpperCase(Locale.ROOT))
                    .bankId(authenticatedBankId)
                    .customerId(customerId)
                    .loanAccount(loanAccount)
                    .month(month)
                    .paid(paidAmount.doubleValue())
                    .balance(balanceAmount.doubleValue())
                    .status(normalizedStatus)
                    .recordedAt(recordedAt)
                    .source(IMPORTED_LEDGER_SOURCE)
                    .externalReference(externalRef.isEmpty() ? null : externalRef)
                    .transactionFingerprint(fingerprint)
                    .build());
        }

        if (totalRows == 0) {
            throw new IllegalArgumentException("CSV file contains headers but no data rows.");
        }

        boolean committed = false;
        int importedRows = 0;
        if (!dryRun && rejectedRows == 0 && !recordsToPersist.isEmpty()) {
            repaymentHistoryRepository.saveAll(recordsToPersist);
            committed = true;
            importedRows = recordsToPersist.size();
        }

        return new RepaymentImportSummaryResponse(
                dryRun,
                committed,
                authenticatedBankId,
                totalRows,
                validRows,
                importedRows,
                duplicateRows,
                rejectedRows,
                previewRows,
                errors);
    }

    private void validateCsvFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Please select a non-empty CSV file to import.");
        }
        if (file.getSize() > MAX_CSV_BYTES) {
            throw new IllegalArgumentException("CSV file exceeds maximum allowed size of 2 MB.");
        }
        String name = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        String contentType = file.getContentType() != null ? file.getContentType().toLowerCase(Locale.ROOT) : "";
        boolean validExt = name.endsWith(".csv");
        boolean validType = contentType.isEmpty()
                || contentType.contains("csv")
                || contentType.equals("text/plain")
                || contentType.equals("application/vnd.ms-excel")
                || contentType.equals("application/octet-stream");
        if (!validExt && !contentType.contains("csv")) {
            throw new IllegalArgumentException("Unsupported file format. Only .csv files are accepted.");
        }
        if (!validType) {
            throw new IllegalArgumentException("Unsupported content type: " + contentType);
        }
    }

    private List<String> readLines(MultipartFile file) {
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            List<String> lines = new ArrayList<>();
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
            return lines;
        } catch (IOException ex) {
            throw new IllegalArgumentException("Unable to read uploaded CSV file.", ex);
        }
    }

    private Map<String, Integer> buildAndValidateHeaderMap(List<String> headerCells) {
        Map<String, Integer> map = new HashMap<>();
        for (int i = 0; i < headerCells.size(); i++) {
            String normalized = headerCells.get(i).trim().toLowerCase(Locale.ROOT);
            if (!normalized.isEmpty()) {
                if (map.containsKey(normalized)) {
                    throw new IllegalArgumentException("Duplicate CSV header column: " + headerCells.get(i));
                }
                map.put(normalized, i);
            }
        }
        List<String> missing = REQUIRED_HEADERS.stream()
                .filter(req -> !map.containsKey(req))
                .toList();
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException(
                    "Missing required CSV header(s): " + String.join(", ", missing)
                            + ". Expected: customerId, loanAccount, month, paidAmount, balance, status, recordedAt");
        }
        return map;
    }

    private Customer resolveAndValidateCustomer(
            String customerId,
            String authenticatedBankId,
            Map<String, Customer> cache) {
        if (customerRepository == null) {
            return null;
        }
        Customer customer = cache.computeIfAbsent(customerId, id -> customerRepository.findById(id).orElse(null));
        if (customer == null) {
            return null;
        }
        String customerBank = (customer.getBankId() == null || customer.getBankId().isBlank())
                ? BankContext.DEFAULT_BANK_ID
                : customer.getBankId();
        if (!Objects.equals(authenticatedBankId, customerBank)) {
            throw new AccessDeniedException("Cross-bank import denied for customer " + customerId + ".");
        }
        return customer;
    }

    private boolean hasMatchingLoanForCustomer(
            String customerId,
            String loanAccount,
            String authenticatedBankId,
            Map<String, List<Loan>> loanCache) {
        if (loanRepository == null) {
            return false;
        }
        List<Loan> customerLoans = loanCache.computeIfAbsent(customerId, id -> {
            List<Loan> found = new ArrayList<>(loanRepository.findAllByCustomerIdAndLoanAccount(id, loanAccount));
            loanRepository.findByCustomerId(id).ifPresent(found::add);
            return found;
        });
        for (Loan loan : customerLoans) {
            String loanBank = (loan.getBankId() == null || loan.getBankId().isBlank())
                    ? BankContext.DEFAULT_BANK_ID
                    : loan.getBankId();
            if (!Objects.equals(authenticatedBankId, loanBank)) {
                throw new AccessDeniedException("Cross-bank import denied for loan account " + loanAccount + ".");
            }
            if (Objects.equals(loan.getLoanAccount(), loanAccount)) {
                return true;
            }
        }
        return false;
    }

    private boolean isDuplicateRecord(
            String bankId,
            String customerId,
            String loanAccount,
            String month,
            double paid,
            double balance,
            String status,
            Instant recordedAt,
            String externalRef,
            String fingerprint,
            Set<String> seenExternalRefsInFile,
            Set<String> seenFingerprintsInFile,
            Map<String, List<RepaymentHistory>> legacyHistoryCache) {

        if (!externalRef.isEmpty()) {
            if (seenExternalRefsInFile.contains(customerId + "|" + externalRef)) {
                return true;
            }
            if (repaymentHistoryRepository.existsByBankIdAndCustomerIdAndExternalReference(bankId, customerId, externalRef)) {
                return true;
            }
        }
        if (seenFingerprintsInFile.contains(fingerprint)) {
            return true;
        }
        if (repaymentHistoryRepository.existsByBankIdAndTransactionFingerprint(bankId, fingerprint)) {
            return true;
        }

        List<RepaymentHistory> existing = legacyHistoryCache.computeIfAbsent(
                customerId, repaymentHistoryRepository::findByCustomerIdOrderByRecordedAtDesc);
        for (RepaymentHistory rh : existing) {
            String existingBank = (rh.getBankId() == null || rh.getBankId().isBlank())
                    ? BankContext.DEFAULT_BANK_ID
                    : rh.getBankId();
            if (!Objects.equals(bankId, existingBank)) {
                continue;
            }
            if (!externalRef.isEmpty() && Objects.equals(externalRef, rh.getExternalReference())) {
                return true;
            }
            if (Objects.equals(loanAccount, rh.getLoanAccount())
                    && Objects.equals(month, rh.getMonth())
                    && Double.compare(paid, rh.getPaid()) == 0
                    && Double.compare(balance, rh.getBalance()) == 0
                    && rh.getStatus() != null && rh.getStatus().equalsIgnoreCase(status)
                    && Objects.equals(recordedAt, rh.getRecordedAt())) {
                return true;
            }
        }
        return false;
    }

    private static Instant parseRecordedAt(String raw) {
        String trimmed = raw.trim();
        try {
            return Instant.parse(trimmed);
        } catch (DateTimeParseException ignored) {
            return LocalDate.parse(trimmed).atStartOfDay(ZoneOffset.UTC).toInstant();
        }
    }

    private static BigDecimal parseNonNegativeAmount(String raw, String fieldName) {
        try {
            BigDecimal val = new BigDecimal(raw.trim());
            if (val.compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(fieldName + " must not be negative: " + raw);
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Invalid numeric value for " + fieldName + ": " + raw);
        }
    }

    private static String computeFingerprint(
            String bankId,
            String customerId,
            String loanAccount,
            String month,
            double paid,
            double balance,
            String status,
            Instant recordedAt) {
        String canonical = String.join("|",
                bankId, customerId, loanAccount, month,
                BigDecimal.valueOf(paid).stripTrailingZeros().toPlainString(),
                BigDecimal.valueOf(balance).stripTrailingZeros().toPlainString(),
                status, recordedAt.toString());
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] digest = md.digest(canonical.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                hex.append(String.format("%02x", b));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    private static String stripUtf8Bom(String line) {
        if (line != null && !line.isEmpty() && line.charAt(0) == '\uFEFF') {
            return line.substring(1);
        }
        return line;
    }

    private static String getCell(List<String> cells, Map<String, Integer> headerIndex, String key) {
        Integer idx = headerIndex.get(key);
        if (idx == null || idx >= cells.size()) {
            return "";
        }
        return cells.get(idx).trim();
    }

    private static List<String> parseCsvLine(String line) {
        List<String> result = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (ch == '"') {
                if (inQuotes && i + 1 < line.length() && line.charAt(i + 1) == '"') {
                    current.append('"');
                    i++;
                } else {
                    inQuotes = !inQuotes;
                }
            } else if (ch == ',' && !inQuotes) {
                result.add(current.toString());
                current.setLength(0);
            } else {
                current.append(ch);
            }
        }
        result.add(current.toString());
        return result;
    }
}
