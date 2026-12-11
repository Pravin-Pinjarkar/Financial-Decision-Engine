package com.fdi.banking.service;

import com.fdi.banking.dto.RepaymentHistoryDTO.*;
import com.fdi.banking.model.Customer;
import com.fdi.banking.model.Enums.Role;
import com.fdi.banking.model.Loan;
import com.fdi.banking.model.NegotiationRequest;
import com.fdi.banking.model.RepaymentHistory;
import com.fdi.banking.repository.CustomerRepository;
import com.fdi.banking.repository.LoanRepository;
import com.fdi.banking.repository.NegotiationRequestRepository;
import com.fdi.banking.repository.RepaymentHistoryRepository;
import com.fdi.banking.security.UserPrincipal;
import com.finview.platform.model.FinviewRole;
import com.finview.platform.security.FinviewPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class RepaymentHistoryServiceTest {

    @Mock
    private RepaymentHistoryRepository repaymentHistoryRepository;

    @Mock
    private NegotiationRequestRepository negotiationRequestRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private LoanRepository loanRepository;

    @InjectMocks
    private RepaymentHistoryService repaymentHistoryService;

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    private UserPrincipal customerPrincipal;
    private UserPrincipal otherCustomerPrincipal;
    private UserPrincipal managerPrincipal;
    private UserPrincipal secondManagerPrincipal;

    @BeforeEach
    void setUp() {
        repaymentHistoryService.setCustomerRepository(customerRepository);
        repaymentHistoryService.setLoanRepository(loanRepository);
        customerPrincipal = new UserPrincipal("CUST2001", "$2a$10$dummyHash", Role.CUSTOMER, "CUST2001",
                "Amit Sharma", true);
        otherCustomerPrincipal = new UserPrincipal("CUST2002", "$2a$10$dummyHash", Role.CUSTOMER, "CUST2002",
                "Rohit Verma", true);
        managerPrincipal = new UserPrincipal("CM2001", "$2a$10$dummyHash", Role.CREDIT_MANAGER, null,
                "Priya Deshmukh", true);
        secondManagerPrincipal = new UserPrincipal("CM2002", "$2a$10$dummyHash", Role.CREDIT_MANAGER, null,
                "Rahul Nair", true);
    }

    @Test
    @DisplayName("getRepaymentHistoryForCustomer - Success for matching customer ownership")
    void testCustomerAccess_Success() {
        RepaymentHistory rh = RepaymentHistory.builder()
                .id("RH2001")
                .customerId("CUST2001")
                .loanAccount("LN-4829107")
                .month("Sep")
                .paid(22000)
                .balance(380000)
                .status("Paid")
                .recordedAt(Instant.now())
                .source(null) // legacy NULL
                .build();

        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(List.of(rh));

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST2001", customerPrincipal, 0, 20, null, null, null);

        assertNotNull(response);
        assertEquals(1, response.content().size());
        RepaymentRecordResponse item = response.content().get(0);
        assertEquals("RH2001", item.id());
        assertEquals("CUST2001", item.customerId());
        assertEquals("IMPORTED_LEDGER", item.source());
        assertTrue(item.isLegacyRecord(), "Record with NULL source should be identified as legacy record");
    }

    @Test
    @DisplayName("getRepaymentHistoryForCustomer - Throws AccessDeniedException when Customer A requests Customer B")
    void testCustomerAccess_ForbiddenForOtherCustomer() {
        assertThrows(AccessDeniedException.class, () -> repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST2002", customerPrincipal, 0, 20, null, null, null));
        verify(repaymentHistoryRepository, never()).findByCustomerIdOrderByRecordedAtDesc(anyString());
    }

    @Test
    @DisplayName("getRepaymentHistoryForCustomer - Throws AccessDeniedException when Credit Manager calls customer endpoint")
    void testCustomerAccess_ForbiddenForCreditManager() {
        assertThrows(AccessDeniedException.class, () -> repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST2001", managerPrincipal, 0, 20, null, null, null));
        verify(repaymentHistoryRepository, never()).findByCustomerIdOrderByRecordedAtDesc(anyString());
    }

    @Test
    @DisplayName("getRepaymentHistoryForManager - Shared-pool authorization allows manager access to case assigned to another manager")
    void testManagerAccess_SharedPoolAccessAllowed() {
        NegotiationRequest request = NegotiationRequest.builder()
                .id("REQDOC2001")
                .requestId("REQ2001")
                .customerId("CUST2001")
                .creditManagerId("CM2002")
                .loanAccount("LN-4829107")
                .build();
        when(negotiationRequestRepository.findByRequestId("REQ2001")).thenReturn(Optional.of(request));

        RepaymentHistory rh = RepaymentHistory.builder()
                .id("RH2002")
                .customerId("CUST2001")
                .loanAccount("LN-4829107")
                .month("Aug")
                .paid(22000)
                .balance(402000)
                .status("Paid")
                .recordedAt(Instant.now())
                .source("IMPORTED_LEDGER")
                .build();

        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(List.of(rh));

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ2001", managerPrincipal, 0, 20, null, null, null);

        assertNotNull(response);
        assertEquals(1, response.content().size());
        assertEquals("CUST2001", response.content().get(0).customerId());
        assertFalse(response.content().get(0).isLegacyRecord(), "Record with explicit source is not legacy");
    }

    @Test
    @DisplayName("getRepaymentHistoryForManager - Shared-pool authorization allows manager access to unassigned case")
    void testManagerAccess_UnassignedCaseAllowed() {
        NegotiationRequest request = NegotiationRequest.builder()
                .id("REQDOC2002")
                .requestId("REQ2002")
                .customerId("CUST2001")
                .creditManagerId(null)
                .loanAccount("LN-4829107")
                .build();
        when(negotiationRequestRepository.findByRequestId("REQ2002")).thenReturn(Optional.of(request));

        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(Collections.emptyList());

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ2002", secondManagerPrincipal, 0, 20, null, null, null);

        assertNotNull(response);
        assertTrue(response.empty());
    }

    @Test
    @DisplayName("getRepaymentHistoryForManager - Throws AccessDeniedException when Customer calls manager endpoint")
    void testManagerAccess_ForbiddenForCustomer() {
        assertThrows(AccessDeniedException.class, () -> repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ2001", customerPrincipal, 0, 20, null, null, null));
        verify(negotiationRequestRepository, never()).findByRequestId(anyString());
    }

    @Test
    @DisplayName("getRepaymentHistoryForManager - Throws NoSuchElementException when negotiation case does not exist")
    void testManagerAccess_CaseNotFound() {
        when(negotiationRequestRepository.findByRequestId("REQ_NONEXISTENT")).thenReturn(Optional.empty());
        when(negotiationRequestRepository.findById("REQ_NONEXISTENT")).thenReturn(Optional.empty());

        assertThrows(NoSuchElementException.class, () -> repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ_NONEXISTENT", managerPrincipal, 0, 20, null, null, null));
    }

    @Test
    @DisplayName("Pagination Validation - Rejects negative page and size outside 1..100")
    void testPaginationValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, -1, 20, null, null, null));

        assertThrows(IllegalArgumentException.class, () -> repaymentHistoryService
                .getRepaymentHistoryForCustomer("CUST2001", customerPrincipal, 0, 0, null, null, null));

        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 101, null, null, null));
    }

    @Test
    @DisplayName("Filter Validation - Status and Source Validation")
    void testStatusAndSourceValidation() {
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, null, "INVALID_STATUS", null));

        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, null, "   ", null));

        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, null, null, "FABRICATED_SOURCE"));

        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, null, null, "   "));
    }

    @Test
    @DisplayName("LoanAccount Validation - Accepts legitimate formats")
    void testLoanAccountValidation_LegitimateFormatsAccepted() {
        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(Collections.emptyList());

        assertDoesNotThrow(() -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                customerPrincipal, 0, 20, "LN-4829107", null, null));
        assertDoesNotThrow(() -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                customerPrincipal, 0, 20, "LN-CUST2001", null, null));
        assertDoesNotThrow(() -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                customerPrincipal, 0, 20, "NO-LOAN-CUST2001", null, null));
        assertDoesNotThrow(() -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                customerPrincipal, 0, 20, "LN-1", null, null));

        String maxValidAccount = "LN-" + "A".repeat(47);
        assertDoesNotThrow(() -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                customerPrincipal, 0, 20, maxValidAccount, null, null));
    }

    @Test
    @DisplayName("LoanAccount Validation - Rejects blank, malformed, and boundary-length inputs")
    void testLoanAccountValidation_RejectsMalformedAndInvalid() {
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "   ", null, null));
        assertThrows(IllegalArgumentException.class, () -> repaymentHistoryService
                .getRepaymentHistoryForCustomer("CUST2001", customerPrincipal, 0, 20, "", null, null));

        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "!!@@##$$", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "SELECT * FROM loans", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "<script>alert(1)</script>", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "LN 4829107", null, null));
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, "LN", null, null));

        String tooLongAccount = "LN-" + "A".repeat(48);
        assertThrows(IllegalArgumentException.class,
                () -> repaymentHistoryService.getRepaymentHistoryForCustomer("CUST2001",
                        customerPrincipal, 0, 20, tooLongAccount, null, null));
    }

    @Test
    @DisplayName("Stable Sorting - Sorts recordedAt DESC, id DESC")
    void testStableSorting() {
        Instant now = Instant.now();
        RepaymentHistory older = RepaymentHistory.builder()
                .id("RH2001").customerId("CUST2001").loanAccount("LN-4829107")
                .month("Aug").paid(22000).balance(402000).status("Paid")
                .recordedAt(now.minusSeconds(3600)).build();
        RepaymentHistory newerLowId = RepaymentHistory.builder()
                .id("RH2002").customerId("CUST2001").loanAccount("LN-4829107")
                .month("Sep").paid(22000).balance(380000).status("Paid")
                .recordedAt(now).build();
        RepaymentHistory newerHighId = RepaymentHistory.builder()
                .id("RH2003").customerId("CUST2001").loanAccount("LN-4829107")
                .month("Sep").paid(22000).balance(358000).status("Paid")
                .recordedAt(now).build();

        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(List.of(older, newerLowId, newerHighId));

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST2001", customerPrincipal, 0, 20, null, null, null);

        assertEquals(3, response.content().size());
        assertEquals("RH2003", response.content().get(0).id());
        assertEquals("RH2002", response.content().get(1).id());
        assertEquals("RH2001", response.content().get(2).id());
    }

    @Test
    @DisplayName("Empty History - Returns empty response without errors")
    void testEmptyHistory() {
        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(Collections.emptyList());

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST2001", customerPrincipal, 0, 20, null, null, null);

        assertNotNull(response);
        assertTrue(response.empty());
        assertEquals(0, response.totalElements());
        assertEquals(0, response.content().size());
    }

    @Test
    @DisplayName("getRepaymentHistoryForManager - Filters to case loanAccount when customer has multiple loans")
    void testManagerAccess_MultipleLoanAccounts_ScopedToCaseLoan() {
        NegotiationRequest request = NegotiationRequest.builder()
                .id("REQDOC2001")
                .requestId("REQ2001")
                .customerId("CUST2001")
                .loanAccount("LN-4829107")
                .build();
        when(negotiationRequestRepository.findByRequestId("REQ2001")).thenReturn(Optional.of(request));

        RepaymentHistory matchingLoan = RepaymentHistory.builder()
                .id("RH2001").customerId("CUST2001").loanAccount("LN-4829107")
                .month("Sep").paid(22000).balance(380000).status("Paid")
                .recordedAt(Instant.now()).source("IMPORTED_LEDGER").build();
        RepaymentHistory otherLoan = RepaymentHistory.builder()
                .id("RH2099").customerId("CUST2001").loanAccount("LN-OTHER-999")
                .month("Sep").paid(15000).balance(120000).status("Paid")
                .recordedAt(Instant.now()).source("IMPORTED_LEDGER").build();

        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(List.of(matchingLoan, otherLoan));

        RepaymentHistoryPageResponse response = repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ2001", managerPrincipal, 0, 20, null, null, null);

        assertEquals(1, response.content().size());
        assertEquals("LN-4829107", response.content().get(0).loanAccount());
        assertEquals("RH2001", response.content().get(0).id());
    }

    private void setFinviewBankAuth(String userId, FinviewRole role, String bankId, String customerId) {
        FinviewPrincipal fp = FinviewPrincipal.builder()
                .userId(userId)
                .email(userId + "@fview.website")
                .displayName(userId)
                .role(role)
                .bankId(bankId)
                .bankName(bankId)
                .linkedCustomerId(customerId)
                .build();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(fp, null, List.of()));
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "ledger.csv", "text/csv", content.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    @DisplayName("importHistoricalLedgerCsv - Successful import visible on both Customer and Analyst portals")
    void testCsvImport_SuccessAndVisibleInBothPortals() {
        setFinviewBankAuth("FA-A1", FinviewRole.FINANCIAL_ANALYST, "BANK-A", null);
        Customer cust = Customer.builder().id("CUST-A-8933").bankId("BANK-A").name("Test Customer").build();
        Loan loan = Loan.builder().id("LOAN-A1").bankId("BANK-A").customerId("CUST-A-8933").loanAccount("LN-CUST-A-8933").build();
        when(customerRepository.findById("CUST-A-8933")).thenReturn(Optional.of(cust));
        when(loanRepository.findAllByCustomerIdAndLoanAccount("CUST-A-8933", "LN-CUST-A-8933")).thenReturn(List.of(loan));

        List<RepaymentHistory> savedStore = new ArrayList<>();
        when(repaymentHistoryRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<RepaymentHistory> batch = inv.getArgument(0);
            savedStore.addAll(batch);
            return batch;
        });

        String csv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt,externalReference
                CUST-A-8933,LN-CUST-A-8933,2026-01,18000,282000,PAID,2026-01-05T10:30:00Z,TXN-10001
                CUST-A-8933,LN-CUST-A-8933,2026-02,18000,264000,PAID,2026-02-05T10:30:00Z,TXN-10002
                """;

        // Dry run first
        RepaymentImportSummaryResponse preview = repaymentHistoryService.importHistoricalLedgerCsv(csvFile(csv), managerPrincipal, true);
        assertTrue(preview.dryRun());
        assertFalse(preview.committed());
        assertEquals(2, preview.validRows());
        assertEquals(0, preview.importedRows());
        assertTrue(savedStore.isEmpty());

        // Commit
        RepaymentImportSummaryResponse committed = repaymentHistoryService.importHistoricalLedgerCsv(csvFile(csv), managerPrincipal, false);
        assertFalse(committed.dryRun());
        assertTrue(committed.committed());
        assertEquals(2, committed.importedRows());
        assertEquals(2, savedStore.size());
        assertEquals("IMPORTED_LEDGER", savedStore.get(0).getSource());
        assertEquals("BANK-A", savedStore.get(0).getBankId());

        // Visible via Customer and Analyst retrieval endpoints
        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST-A-8933")).thenReturn(savedStore);
        NegotiationRequest req = NegotiationRequest.builder()
                .id("REQDOC-A1").requestId("REQ-A1").bankId("BANK-A").customerId("CUST-A-8933").loanAccount("LN-CUST-A-8933").build();
        when(negotiationRequestRepository.findByRequestId("REQ-A1")).thenReturn(Optional.of(req));

        RepaymentHistoryPageResponse managerPage = repaymentHistoryService.getRepaymentHistoryForManager(
                "REQ-A1", managerPrincipal, 0, 20, null, null, null);
        assertEquals(2, managerPage.totalElements());

        setFinviewBankAuth("CUST-A-8933", FinviewRole.CUSTOMER, "BANK-A", "CUST-A-8933");
        UserPrincipal custPrincipal = new UserPrincipal("CUST-A-8933", "$2a$10$hash", Role.CUSTOMER, "CUST-A-8933", "Test", true);
        RepaymentHistoryPageResponse customerPage = repaymentHistoryService.getRepaymentHistoryForCustomer(
                "CUST-A-8933", custPrincipal, 0, 20, null, null, null);
        assertEquals(2, customerPage.totalElements());
        assertEquals("IMPORTED_LEDGER", customerPage.content().get(0).source());
    }

    @Test
    @DisplayName("importHistoricalLedgerCsv - Prevents duplicate imports via externalReference, fingerprint, and legacy records")
    void testCsvImport_DuplicatePrevention() {
        setFinviewBankAuth("FA-A1", FinviewRole.FINANCIAL_ANALYST, "BANK-A", null);
        Customer cust = Customer.builder().id("CUST2001").bankId("BANK-A").name("Amit Sharma").build();
        Loan loan = Loan.builder().id("LOAN2001").bankId("BANK-A").customerId("CUST2001").loanAccount("LN-4829107").build();
        when(customerRepository.findById("CUST2001")).thenReturn(Optional.of(cust));
        when(loanRepository.findAllByCustomerIdAndLoanAccount("CUST2001", "LN-4829107")).thenReturn(List.of(loan));

        when(repaymentHistoryRepository.existsByBankIdAndCustomerIdAndExternalReference("BANK-A", "CUST2001", "TXN-DUP"))
                .thenReturn(true);

        Instant legacyTime = Instant.parse("2025-09-05T10:30:00Z");
        RepaymentHistory legacyNullSource = RepaymentHistory.builder()
                .id("RH2006").bankId("BANK-A").customerId("CUST2001").loanAccount("LN-4829107")
                .month("2025-09").paid(18000).balance(380000).status("Partial").recordedAt(legacyTime).source(null).build();
        when(repaymentHistoryRepository.findByCustomerIdOrderByRecordedAtDesc("CUST2001"))
                .thenReturn(List.of(legacyNullSource));

        String csv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt,externalReference
                CUST2001,LN-4829107,2026-01,22000,358000,PAID,2026-01-05T10:30:00Z,TXN-DUP
                CUST2001,LN-4829107,2025-09,18000,380000,PARTIAL,2025-09-05T10:30:00Z,
                CUST2001,LN-4829107,2026-02,22000,336000,PAID,2026-02-05T10:30:00Z,TXN-NEW
                CUST2001,LN-4829107,2026-02,22000,336000,PAID,2026-02-05T10:30:00Z,TXN-NEW
                """;

        RepaymentImportSummaryResponse summary = repaymentHistoryService.importHistoricalLedgerCsv(csvFile(csv), managerPrincipal, false);
        assertEquals(4, summary.totalRows());
        assertEquals(3, summary.duplicateRows());
        assertEquals(1, summary.importedRows());
        assertEquals(0, summary.rejectedRows());
        verify(repaymentHistoryRepository, times(1)).saveAll(argThat(list -> ((List<?>) list).size() == 1));
    }

    @Test
    @DisplayName("importHistoricalLedgerCsv - Rejects invalid headers, malformed rows, invalid status, negative amounts, bad customer/loan")
    void testCsvImport_ValidationRejections() {
        setFinviewBankAuth("FA-A1", FinviewRole.FINANCIAL_ANALYST, "BANK-A", null);

        // Invalid headers
        assertThrows(IllegalArgumentException.class, () ->
                repaymentHistoryService.importHistoricalLedgerCsv(csvFile("customerId,loanAccount\nC1,L1"), managerPrincipal, true));

        Customer cust = Customer.builder().id("CUST-A-8933").bankId("BANK-A").build();
        Loan loan = Loan.builder().id("LOAN-A1").bankId("BANK-A").customerId("CUST-A-8933").loanAccount("LN-CUST-A-8933").build();
        when(customerRepository.findById("CUST-A-8933")).thenReturn(Optional.of(cust));
        when(customerRepository.findById("CUST-UNKNOWN")).thenReturn(Optional.empty());
        when(loanRepository.findAllByCustomerIdAndLoanAccount("CUST-A-8933", "LN-WRONG")).thenReturn(Collections.emptyList());

        String badRowsCsv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt,externalReference
                CUST-A-8933,LN-CUST-A-8933
                CUST-A-8933,LN-CUST-A-8933,2026-01,-500,282000,PAID,2026-01-05T10:30:00Z,TXN-1
                CUST-A-8933,LN-CUST-A-8933,2026-01,18000,282000,BOGUS_STATUS,2026-01-05T10:30:00Z,TXN-2
                CUST-UNKNOWN,LN-CUST-A-8933,2026-01,18000,282000,PAID,2026-01-05T10:30:00Z,TXN-3
                CUST-A-8933,LN-WRONG,2026-01,18000,282000,PAID,2026-01-05T10:30:00Z,TXN-4
                """;

        RepaymentImportSummaryResponse summary = repaymentHistoryService.importHistoricalLedgerCsv(csvFile(badRowsCsv), managerPrincipal, false);
        assertFalse(summary.committed());
        assertEquals(0, summary.importedRows());
        assertEquals(5, summary.rejectedRows());
        assertEquals(5, summary.errors().size());
        verify(repaymentHistoryRepository, never()).saveAll(anyList());
    }

    @Test
    @DisplayName("importHistoricalLedgerCsv - Rejects cross-bank import and unauthorized customer import")
    void testCsvImport_SecurityRejections() {
        // Unauthorized customer
        assertThrows(AccessDeniedException.class, () ->
                repaymentHistoryService.importHistoricalLedgerCsv(csvFile("customerId,loanAccount,month,paidAmount,balance,status,recordedAt\nC,L,2026-01,1,1,PAID,2026-01-05T10:30:00Z"),
                        customerPrincipal, false));

        // Cross-bank import
        setFinviewBankAuth("FA-A1", FinviewRole.FINANCIAL_ANALYST, "BANK-A", null);
        Customer bankBCust = Customer.builder().id("CUST-B001").bankId("BANK-B").build();
        when(customerRepository.findById("CUST-B001")).thenReturn(Optional.of(bankBCust));

        String crossBankCsv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt
                CUST-B001,LN-MB-99102,2026-01,29500,490000,PAID,2026-01-05T10:30:00Z
                """;
        assertThrows(AccessDeniedException.class, () ->
                repaymentHistoryService.importHistoricalLedgerCsv(csvFile(crossBankCsv), managerPrincipal, false));
    }

    @Test
    @DisplayName("importHistoricalLedgerCsv - Enforces selected negotiation case customer/loan scope and YYYY-MM-DD date")
    void testCsvImport_SelectedCaseScopeAndIsoDate() {
        setFinviewBankAuth("FA-CITI", FinviewRole.FINANCIAL_ANALYST, "BANK-CITI-BANK", null);
        Customer citiCust = Customer.builder().id("CUST-CITIBANK-9505").bankId("BANK-CITI-BANK").name("Rohit Sharma").build();
        Loan citiLoan = Loan.builder().id("LOAN-CITI").bankId("BANK-CITI-BANK")
                .customerId("CUST-CITIBANK-9505").loanAccount("LN-CUST-CITIBANK-9505").build();
        NegotiationRequest req1009 = NegotiationRequest.builder()
                .id("REQDOC-1009").requestId("REQ1009").bankId("BANK-CITI-BANK")
                .customerId("CUST-CITIBANK-9505").loanAccount("LN-CUST-CITIBANK-9505").build();

        when(negotiationRequestRepository.findByRequestId("REQ1009")).thenReturn(Optional.of(req1009));
        when(customerRepository.findById("CUST-CITIBANK-9505")).thenReturn(Optional.of(citiCust));
        when(loanRepository.findAllByCustomerIdAndLoanAccount("CUST-CITIBANK-9505", "LN-CUST-CITIBANK-9505"))
                .thenReturn(List.of(citiLoan));

        List<RepaymentHistory> saved = new ArrayList<>();
        when(repaymentHistoryRepository.saveAll(anyList())).thenAnswer(inv -> {
            List<RepaymentHistory> batch = inv.getArgument(0);
            saved.addAll(batch);
            return batch;
        });

        String validDateCsv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt,externalReference
                CUST-CITIBANK-9505,LN-CUST-CITIBANK-9505,2026-01,5000,45000,PAID,2026-01-10,REF-001
                """;
        RepaymentImportSummaryResponse ok = repaymentHistoryService.importHistoricalLedgerCsv(
                csvFile(validDateCsv), managerPrincipal, false, "REQ1009");
        assertTrue(ok.committed());
        assertEquals(1, ok.importedRows());
        assertEquals("BANK-CITI-BANK", saved.get(0).getBankId());
        assertEquals(Instant.parse("2026-01-10T00:00:00Z"), saved.get(0).getRecordedAt());

        String mismatchCsv = """
                customerId,loanAccount,month,paidAmount,balance,status,recordedAt,externalReference
                CUST-CITIBANK-OTHER,LN-CUST-CITIBANK-9505,2026-01,5000,45000,PAID,2026-01-10,REF-002
                CUST-CITIBANK-9505,LN-OTHER-LOAN,2026-01,5000,45000,PAID,2026-01-10,REF-003
                """;
        RepaymentImportSummaryResponse rejected = repaymentHistoryService.importHistoricalLedgerCsv(
                csvFile(mismatchCsv), managerPrincipal, false, "REQ1009");
        assertFalse(rejected.committed());
        assertEquals(2, rejected.rejectedRows());
        assertTrue(rejected.errors().get(0).reason().contains("does not match selected case customer"));
        assertTrue(rejected.errors().get(1).reason().contains("does not match selected case loan"));
    }
}
