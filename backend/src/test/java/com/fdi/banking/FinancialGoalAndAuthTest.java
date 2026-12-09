package com.fdi.banking;

import com.fdi.banking.controller.CustomerController;
import com.fdi.banking.dto.Requests;
import com.fdi.banking.model.Customer;
import com.fdi.banking.model.FinancialTwin;
import com.fdi.banking.repository.CustomerRepository;
import com.fdi.banking.repository.FinancialProfileRepository;
import com.fdi.banking.repository.LoanRepository;
import com.fdi.banking.repository.NegotiationRequestRepository;
import com.fdi.banking.repository.RepaymentHistoryRepository;
import com.fdi.banking.security.SecurityAuthorizationService;
import com.fdi.banking.service.DigitalTwinService;
import com.finview.platform.model.FinviewRole;
import com.finview.platform.model.FinviewUserDocument;
import com.finview.platform.repository.FinviewUserRepository;
import com.finview.platform.security.FinviewPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class FinancialGoalAndAuthTest {

    @AfterEach
    void clearSecurity() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void goal1_target150kZeroSavings() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        double monthly = DigitalTwinService.calculateGoalContribution(150000.0, 0.0, "2030-12-31", ref);
        // 4 years + 25/31 months = 48.80645 months -> 150000 / 48.80645 = 3073.36
        assertEquals(3073.36, monthly, 0.05);
    }

    @Test
    void goal2_target100kWith20kSavings() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        double monthly = DigitalTwinService.calculateGoalContribution(100000.0, 20000.0, "2027-12-31", ref);
        // Remaining = 80000; 1 year + 25/31 months = 12.80645 months -> 6246.85
        assertEquals(6246.85, monthly, 0.05);
    }

    @Test
    void goal3_fullyFundedGoalReturnsZero() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        double monthly = DigitalTwinService.calculateGoalContribution(150000.0, 150000.0, "2028-12-31", ref);
        assertEquals(0.0, monthly, 0.001);
    }

    @Test
    void goal4_overFundedGoalReturnsZero() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        double monthly = DigitalTwinService.calculateGoalContribution(100000.0, 120000.0, "2028-12-31", ref);
        assertEquals(0.0, monthly, 0.001);
    }

    @Test
    void goal5_pastTargetDateThrowsValidationError() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        assertThrows(IllegalArgumentException.class,
                () -> DigitalTwinService.calculateGoalContribution(100000.0, 0.0, "2025-01-01", ref));
    }

    @Test
    void goal6_zeroOrNegativeTargetThrowsValidationError() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        assertThrows(IllegalArgumentException.class,
                () -> DigitalTwinService.calculateGoalContribution(0.0, 0.0, "2028-12-31", ref));
        assertThrows(IllegalArgumentException.class,
                () -> DigitalTwinService.calculateGoalContribution(-5000.0, 0.0, "2028-12-31", ref));
    }

    @Test
    void goal7_recalculationOnTargetOrDateUpdate() {
        LocalDate ref = LocalDate.of(2026, 12, 6);
        double initial = DigitalTwinService.calculateGoalContribution(120000.0, 0.0, "2027-12-06", ref);
        double updatedAmount = DigitalTwinService.calculateGoalContribution(240000.0, 0.0, "2027-12-06", ref);
        double extendedDate = DigitalTwinService.calculateGoalContribution(240000.0, 0.0, "2028-12-06", ref);
        assertEquals(10000.0, initial, 0.01);
        assertEquals(20000.0, updatedAmount, 0.01);
        assertEquals(10000.0, extendedDate, 0.01);
    }

    @Test
    void auth_customerCanAccessOwnOnboardingAndTwinButNotOthers() {
        NegotiationRequestRepository negRepo = mock(NegotiationRequestRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        SecurityAuthorizationService authz = new SecurityAuthorizationService(negRepo);
        authz.setCustomers(custRepo);

        Customer own = Customer.builder().id("CUST-101").bankId("BANK-A").build();
        Customer other = Customer.builder().id("CUST-202").bankId("BANK-A").build();
        Customer otherBank = Customer.builder().id("CUST-303").bankId("BANK-B").build();
        when(custRepo.findById("CUST-101")).thenReturn(Optional.of(own));
        when(custRepo.findById("CUST-202")).thenReturn(Optional.of(other));
        when(custRepo.findById("CUST-303")).thenReturn(Optional.of(otherBank));

        FinviewPrincipal customerPrincipal = FinviewPrincipal.builder()
                .userId("u-1")
                .email("cust@banka.in")
                .role(FinviewRole.CUSTOMER)
                .bankId("BANK-A")
                .linkedCustomerId("CUST-101")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(customerPrincipal, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );

        assertTrue(authz.canAccessCustomer("CUST-101"));
        assertFalse(authz.canAccessCustomer("CUST-202"));
        assertFalse(authz.canAccessCustomer("CUST-303"));
    }

    @Test
    void auth_adminBlockedFromCustomerConfidentialData() {
        NegotiationRequestRepository negRepo = mock(NegotiationRequestRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        SecurityAuthorizationService authz = new SecurityAuthorizationService(negRepo);
        authz.setCustomers(custRepo);

        FinviewPrincipal adminPrincipal = FinviewPrincipal.builder()
                .userId("admin-1")
                .email("admin@finview.in")
                .role(FinviewRole.ADMIN)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(adminPrincipal, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
        );

        assertFalse(authz.canAccessCustomer("CUST-101"));
    }

    @Test
    void auth_financialAnalystCanAccessSameBankCustomerButNotCrossBank() {
        NegotiationRequestRepository negRepo = mock(NegotiationRequestRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        SecurityAuthorizationService authz = new SecurityAuthorizationService(negRepo);
        authz.setCustomers(custRepo);

        when(custRepo.findById("CUST-101")).thenReturn(Optional.of(Customer.builder().id("CUST-101").bankId("BANK-A").build()));
        when(custRepo.findById("CUST-303")).thenReturn(Optional.of(Customer.builder().id("CUST-303").bankId("BANK-B").build()));

        FinviewPrincipal analystPrincipal = FinviewPrincipal.builder()
                .userId("analyst-1")
                .email("analyst@banka.in")
                .role(FinviewRole.FINANCIAL_ANALYST)
                .bankId("BANK-A")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(analystPrincipal, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_FINANCIAL_ANALYST")))
        );

        assertTrue(authz.canAccessCustomer("CUST-101"));
        assertFalse(authz.canAccessCustomer("CUST-303"));
    }

    @Test
    void onboardingSelf_resolvesMissingCidFromTrustedUserRecordAndBlocksBankMismatch() {
        CustomerRepository custRepo = mock(CustomerRepository.class);
        LoanRepository loanRepo = mock(LoanRepository.class);
        FinancialProfileRepository profRepo = mock(FinancialProfileRepository.class);
        RepaymentHistoryRepository repRepo = mock(RepaymentHistoryRepository.class);
        DigitalTwinService twinService = mock(DigitalTwinService.class);
        FinviewUserRepository userRepo = mock(FinviewUserRepository.class);

        CustomerController controller = new CustomerController(custRepo, loanRepo, profRepo, repRepo, twinService);
        controller.setFinviewUserDependencies(userRepo, null);

        FinviewUserDocument userDoc = new FinviewUserDocument();
        userDoc.setId("u-missing-cid");
        userDoc.setEmail("cust@banka.in");
        userDoc.setRole(FinviewRole.CUSTOMER);
        userDoc.setBankId("BANK-A");
        userDoc.setLinkedCustomerId("CUST-TRUSTED-1");
        when(userRepo.findById("u-missing-cid")).thenReturn(Optional.of(userDoc));
        when(custRepo.findById("CUST-TRUSTED-1")).thenReturn(Optional.of(Customer.builder().id("CUST-TRUSTED-1").bankId("BANK-A").build()));

        Requests.OnboardingRequest req = new Requests.OnboardingRequest(
                "SPOOFED-OTHER-ID", "Aarav", "cust@banka.in", "9999999999", "1992-05-15",
                "Salaried", "Engineer", "Mumbai",
                75000, 0, "Monthly", "Stable",
                15000, 8000, 3000, 3000, 1500, 0, 2500, 1000,
                false, List.of(), 0, 0, 0, 0, 45000, 100000, 50000, 0, List.of()
        );
        FinancialTwin expectedTwin = FinancialTwin.builder().id("TWIN-1").customerId("CUST-TRUSTED-1").bankId("BANK-A").build();
        when(twinService.saveOnboarding(eq("CUST-TRUSTED-1"), any())).thenReturn(expectedTwin);

        // 1. Missing JWT cid resolves via trusted FinviewUserDocument (ignores spoofed body customerId)
        FinviewPrincipal missingCidPrincipal = FinviewPrincipal.builder()
                .userId("u-missing-cid")
                .email("cust@banka.in")
                .role(FinviewRole.CUSTOMER)
                .bankId("BANK-A")
                .linkedCustomerId(null)
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(missingCidPrincipal, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );

        FinancialTwin result = controller.onboardingSelf(req);
        assertEquals("CUST-TRUSTED-1", result.getCustomerId());
        verify(twinService).saveOnboarding(eq("CUST-TRUSTED-1"), any());

        // 2. Cross-bank mismatch is rejected with AccessDeniedException
        userDoc.setBankId("BANK-B");
        assertThrows(AccessDeniedException.class, () -> controller.onboardingSelf(req));
    }

    @Test
    void emi_standardPositiveInterestLoan() {
        double emi = DigitalTwinService.calculateMonthlyEmi(300000.0, 10.0, 24);
        assertEquals(13843.48, emi, 0.01);
    }

    @Test
    void emi_zeroInterestLoan() {
        double emi = DigitalTwinService.calculateMonthlyEmi(120000.0, 0.0, 12);
        assertEquals(10000.0, emi, 0.01);
    }

    @Test
    void emi_multipleLoansAndInvalidInputs() {
        double emi1 = DigitalTwinService.calculateMonthlyEmi(300000.0, 10.0, 24);
        double emi2 = DigitalTwinService.calculateMonthlyEmi(100000.0, 12.0, 24);
        double total = Math.round((emi1 + emi2) * 100.0) / 100.0;
        assertEquals(13843.48 + 4707.35, total, 0.02);

        assertThrows(IllegalArgumentException.class, () -> DigitalTwinService.calculateMonthlyEmi(0.0, 10.0, 24));
        assertThrows(IllegalArgumentException.class, () -> DigitalTwinService.calculateMonthlyEmi(-1000.0, 10.0, 24));
        assertThrows(IllegalArgumentException.class, () -> DigitalTwinService.calculateMonthlyEmi(100000.0, 10.0, 0));
        assertThrows(IllegalArgumentException.class, () -> DigitalTwinService.calculateMonthlyEmi(100000.0, -1.0, 12));
        assertThrows(IllegalArgumentException.class, () -> DigitalTwinService.calculateMonthlyEmi(100000.0, 105.0, 12));
    }

    @Test
    void auth_citiBankCustomerMatchingAndNullBankRejection() {
        NegotiationRequestRepository negRepo = mock(NegotiationRequestRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        SecurityAuthorizationService authz = new SecurityAuthorizationService(negRepo);
        authz.setCustomers(custRepo);

        when(custRepo.findById("CUST-B-1344")).thenReturn(Optional.of(Customer.builder().id("CUST-B-1344").bankId("BANK-CITI-BANK").build()));
        when(custRepo.findById("CUST-NULL-BANK")).thenReturn(Optional.of(Customer.builder().id("CUST-NULL-BANK").bankId(null).build()));

        FinviewPrincipal citiCustomer = FinviewPrincipal.builder()
                .userId("USR-F6A4F75B")
                .email("citi.cust@example.com")
                .role(FinviewRole.CUSTOMER)
                .bankId("BANK-CITI-BANK")
                .linkedCustomerId("CUST-B-1344")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(citiCustomer, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );

        assertTrue(authz.canAccessCustomer("CUST-B-1344"));

        FinviewPrincipal nullBankCustomer = FinviewPrincipal.builder()
                .userId("USR-NULL")
                .email("null.cust@example.com")
                .role(FinviewRole.CUSTOMER)
                .bankId("BANK-CITI-BANK")
                .linkedCustomerId("CUST-NULL-BANK")
                .build();
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(nullBankCustomer, "tok",
                        List.of(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
        );

        assertFalse(authz.canAccessCustomer("CUST-NULL-BANK"));
    }
}
